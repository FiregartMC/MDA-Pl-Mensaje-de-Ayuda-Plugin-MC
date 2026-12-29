package com.firegartmc.mdapl.datos;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

/**
 * Conexión a SQLite.
 *
 * <p>Todo pasa por un único hilo propio, así que ninguna consulta toca el hilo del servidor y
 * cada transacción ve los datos completos, sin carreras entre dos personas que toman un caso.
 */
public final class BaseDatos implements AutoCloseable {

    @FunctionalInterface
    public interface Operacion<T> {
        T ejecutar(Connection conexion) throws SQLException;
    }

    /** Cambios del esquema, uno por versión. Los ya publicados no se modifican: se añade otro al final. */
    private static final String[][] VERSIONES = {{
        """
        CREATE TABLE casos (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            codigo TEXT NOT NULL UNIQUE,
            autor_uuid TEXT NOT NULL,
            autor_nombre TEXT,
            tema TEXT NOT NULL,
            tipo TEXT NOT NULL,
            estado TEXT NOT NULL,
            asignado_uuid TEXT,
            seguimientos INTEGER NOT NULL DEFAULT 0,
            novedad_autor INTEGER NOT NULL DEFAULT 0,
            novedad_equipo INTEGER NOT NULL DEFAULT 1,
            creado INTEGER NOT NULL
        )""",
        "CREATE INDEX casos_autor ON casos (autor_uuid)",
        "CREATE INDEX casos_estado ON casos (estado, creado)",
        """
        CREATE TABLE mensajes (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            caso_id INTEGER NOT NULL REFERENCES casos (id) ON DELETE CASCADE,
            equipo_uuid TEXT,
            texto TEXT NOT NULL,
            retirado INTEGER NOT NULL DEFAULT 0,
            creado INTEGER NOT NULL
        )""",
        "CREATE INDEX mensajes_caso ON mensajes (caso_id)",
        """
        CREATE TABLE reportes (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            mensaje_id INTEGER NOT NULL UNIQUE REFERENCES mensajes (id) ON DELETE CASCADE,
            motivo TEXT NOT NULL,
            abierto INTEGER NOT NULL DEFAULT 1,
            creado INTEGER NOT NULL
        )""",
        """
        CREATE TABLE bloqueos (
            uuid TEXT NOT NULL,
            codigo TEXT NOT NULL,
            vence INTEGER,
            PRIMARY KEY (uuid, codigo)
        )""",
        """
        CREATE TABLE envios (
            uuid TEXT NOT NULL,
            es_caso INTEGER NOT NULL,
            creado INTEGER NOT NULL
        )""",
        "CREATE INDEX envios_uuid ON envios (uuid, creado)",
    }, {
        "ALTER TABLE casos ADD COLUMN pronto INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE casos ADD COLUMN ayudo INTEGER",
        "ALTER TABLE casos ADD COLUMN tomado_en INTEGER",
        // Los casos que ya estaban tomados cuentan desde ahora.
        "UPDATE casos SET tomado_en = CAST(strftime('%s', 'now') AS INTEGER) * 1000 WHERE asignado_uuid IS NOT NULL",
        """
        CREATE TABLE preferencias (
            uuid TEXT PRIMARY KEY,
            avisos INTEGER NOT NULL,
            equipo INTEGER NOT NULL,
            sonido INTEGER NOT NULL
        )""",
        """
        CREATE TABLE pausas (
            uuid TEXT PRIMARY KEY,
            vence INTEGER NOT NULL
        )""",
    }};

    private final ExecutorService hilo = Executors.newSingleThreadExecutor(
        tarea -> Thread.ofPlatform().name("MDA-Pl base de datos").daemon().unstarted(tarea));
    private final Path archivo;
    private Connection conexion;

    public BaseDatos(Path archivo) {
        this.archivo = archivo;
    }

    /** Abre el archivo y crea o pone al día las tablas si hace falta. */
    public CompletableFuture<Void> abrir() {
        return CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(archivo.toAbsolutePath().getParent());
                protegerArchivo();
                SQLiteConfig config = new SQLiteConfig();
                config.enforceForeignKeys(true);
                config.setBusyTimeout(5_000);
                SQLiteDataSource origen = new SQLiteDataSource(config);
                origen.setUrl("jdbc:sqlite:" + archivo.toAbsolutePath());
                conexion = origen.getConnection();
                // Lo borrado se sobrescribe con ceros en el archivo, no solo se marca como libre.
                Sql.ejecutar(conexion, "PRAGMA secure_delete = ON");
                migrar();
            } catch (SQLException | IOException error) {
                throw new CompletionException(error);
            }
        }, hilo);
    }

    /** Ejecuta la operación fuera del hilo del servidor; si falla, deshace todos sus cambios. */
    public <T> CompletableFuture<T> transaccion(Operacion<T> operacion) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return enTransaccion(operacion);
            } catch (SQLException error) {
                throw new CompletionException(error);
            }
        }, hilo);
    }

    private <T> T enTransaccion(Operacion<T> operacion) throws SQLException {
        conexion.setAutoCommit(false);
        try {
            T resultado = operacion.ejecutar(conexion);
            conexion.commit();
            return resultado;
        } catch (Throwable error) {
            conexion.rollback();
            throw error;
        } finally {
            conexion.setAutoCommit(true);
        }
    }

    private void migrar() throws SQLException {
        int version = Sql.uno(conexion, "PRAGMA user_version", fila -> fila.getInt(1)).orElse(0);
        if (version > VERSIONES.length) {
            throw new SQLException("La base de datos es de una versión más nueva del plugin");
        }
        for (int i = version; i < VERSIONES.length; i++) {
            String[] cambios = VERSIONES[i];
            int nueva = i + 1;
            enTransaccion(c -> {
                for (String sentencia : cambios) {
                    Sql.ejecutar(c, sentencia);
                }
                return Sql.ejecutar(c, "PRAGMA user_version = " + nueva);
            });
        }
    }

    /** En Linux y macOS, solo la cuenta que ejecuta el servidor puede leer el archivo. */
    private void protegerArchivo() throws IOException {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        if (Files.notExists(archivo)) {
            Files.createFile(archivo);
        }
        Files.setPosixFilePermissions(archivo, PosixFilePermissions.fromString("rw-------"));
    }

    /** Termina lo pendiente y cierra. */
    @Override
    public void close() {
        hilo.execute(() -> {
            try {
                if (conexion != null) {
                    conexion.close();
                }
            } catch (SQLException ignorado) {
                // El proceso termina; SQLite recupera el archivo al abrirlo de nuevo.
            }
        });
        hilo.shutdown();
        try {
            hilo.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }
}
