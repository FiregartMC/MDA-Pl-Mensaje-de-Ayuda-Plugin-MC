package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Archivos;
import com.firegartmc.mdapl.datos.BaseDatos;
import com.firegartmc.mdapl.datos.Sql;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.util.RegistroSeguro;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Un servidor que ya tenía la versión 1.0.0. */
class ActualizacionTest {

    @TempDir
    Path carpeta;

    private Archivos archivos;

    @BeforeEach
    void preparar() {
        Logger salida = Logger.getAnonymousLogger();
        salida.setUseParentHandlers(false);
        archivos = new Archivos(carpeta, nombre -> getClass().getResourceAsStream("/" + nombre),
            new RegistroSeguro(salida));
    }

    private static String original(String nombre) throws IOException {
        try (var recurso = ActualizacionTest.class.getResourceAsStream("/" + nombre)) {
            return new String(recurso.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private void antiguo(String nombre, String... cambios) throws IOException {
        String texto = original("anteriores/" + nombre.replace(".yml", "-1.yml"));
        for (int i = 0; i < cambios.length; i += 2) {
            assertTrue(texto.contains(cambios[i]), cambios[i]);
            texto = texto.replace(cambios[i], cambios[i + 1]);
        }
        Files.writeString(carpeta.resolve(nombre), texto);
    }

    private YamlConfiguration actualizado(String nombre) {
        archivos.actualizar(nombre);
        return YamlConfiguration.loadConfiguration(carpeta.resolve(nombre).toFile());
    }

    @Test
    void sinCambiosPropiosQuedaElArchivoNuevo() throws IOException {
        for (String nombre : List.of("config.yml", "messages.yml")) {
            antiguo(nombre);
            actualizado(nombre);
            assertEquals(original(nombre), Files.readString(carpeta.resolve(nombre)));
            Path copia = carpeta.resolve("copias").resolve(nombre.replace(".yml", "-1.yml"));
            assertEquals(original("anteriores/" + nombre.replace(".yml", "-1.yml")), Files.readString(copia));
        }
        archivos.actualizar("config.yml");
        assertFalse(Files.exists(carpeta.resolve("copias/config-2.yml")), "solo una vez");
    }

    @Test
    void loQueCambioElDuenoSeConserva() throws IOException {
        antiguo("config.yml", "casos-por-dia: 3", "casos-por-dia: 9",
            "  escuela: \"Escuela o trabajo\"\n", "  juego: \"Problemas en el servidor\"\n",
            "    cuba:\n      nombre: \"Cuba\"", "    espana:\n      nombre: \"España\"",
            "Línea 106 de salud mental: 106 (gratis, 24 horas)", "Otra línea");
        YamlConfiguration nuevo = actualizado("config.yml");
        assertEquals(9, nuevo.getInt("limites.casos-por-dia"));
        assertEquals(List.of("animo", "familia", "amistades", "juego", "pareja", "acoso", "otro"),
            List.copyOf(nuevo.getConfigurationSection("temas").getKeys(false)));
        assertFalse(nuevo.contains("emergencia.paises.cuba"));
        assertEquals("España", nuevo.getString("emergencia.paises.espana.nombre"));
        assertEquals(List.of("Otra línea"), nuevo.getStringList("emergencia.paises.colombia.lineas"));
        assertEquals("Línea de la Vida 800 911 2000", nuevo.getString("emergencia.paises.mexico.breve"));
        assertEquals(Ajustes.leer(Escenario.recurso("config.yml")).emergenciaMensaje(),
            Ajustes.leer(nuevo).emergenciaMensaje());
        assertTrue(nuevo.getBoolean("avisos.mensaje-nuevo"));
        assertEquals(2, nuevo.getInt("version"));
        String texto = Files.readString(carpeta.resolve("config.yml"));
        assertTrue(texto.contains("# El aviso sale en un momento al azar"), "conserva las explicaciones");
    }

    @Test
    void siHabiaPuestoSusNumerosSigueElMensajeQueLosMuestra() throws IOException {
        antiguo("config.yml", "  linea: \"800 911 2000\"", "  linea: \"171\"");
        Ajustes ajustes = Ajustes.leer(actualizado("config.yml"));
        assertTrue(ajustes.emergenciaMensaje().contains("<linea>"));
        assertEquals("171", ajustes.emergenciaLinea());
    }

    @Test
    void losTextosPropiosSiguenYLosDemasSeRenuevan() throws IOException {
        antiguo("messages.yml", "Buzón de escucha", "Rincón seguro",
            "    inapropiado: \"Es inapropiada o insultante\"\n", "");
        YamlConfiguration nuevo = actualizado("messages.yml");
        assertEquals("Rincón seguro", nuevo.getString("principal.titulo"));
        assertFalse(nuevo.contains("reportar.motivos.inapropiado"));
        assertTrue(nuevo.getString("chat.novedades").startsWith("<prefijo>"));
        assertTrue(nuevo.getString("prefijo").endsWith(" "), "el espacio del final cuenta");
    }

    @Test
    void ningunaClaveCambioDeTextoASeccion() {
        for (String nombre : List.of("config", "messages")) {
            YamlConfiguration antes = Escenario.recurso("anteriores/" + nombre + "-1.yml");
            YamlConfiguration ahora = Escenario.recurso(nombre + ".yml");
            for (String clave : antes.getKeys(true)) {
                if (ahora.contains(clave)) {
                    assertEquals(antes.get(clave) instanceof ConfigurationSection,
                        ahora.get(clave) instanceof ConfigurationSection, clave);
                }
            }
        }
    }

    @Test
    void faltantesYArchivosRotosUsanElOriginal() throws IOException {
        archivos.actualizar("config.yml");
        assertFalse(Files.exists(carpeta.resolve("config.yml")));
        assertEquals(3, archivos.leer("config.yml").getInt("limites.casos-por-dia"));
        assertEquals(original("config.yml"), Files.readString(carpeta.resolve("config.yml")));

        Files.writeString(carpeta.resolve("messages.yml"), "version: 2\nchat:\n  uso: \"hola\"\n");
        archivos.actualizar("messages.yml");
        YamlConfiguration leido = archivos.leer("messages.yml");
        assertEquals("hola", leido.getString("chat.uso"));
        assertEquals("Volver", MenuFalso.plano(new com.firegartmc.mdapl.config.Textos(leido,
            new RegistroSeguro(Logger.getAnonymousLogger())).de("general.volver")));
    }

    /** Las tablas de 1.0.0, tal como se publicaron. */
    private static final String[] TABLAS_1 = {
        "CREATE TABLE casos (id INTEGER PRIMARY KEY AUTOINCREMENT, codigo TEXT NOT NULL UNIQUE, autor_uuid TEXT NOT NULL,"
            + " autor_nombre TEXT, tema TEXT NOT NULL, tipo TEXT NOT NULL, estado TEXT NOT NULL, asignado_uuid TEXT,"
            + " seguimientos INTEGER NOT NULL DEFAULT 0, novedad_autor INTEGER NOT NULL DEFAULT 0,"
            + " novedad_equipo INTEGER NOT NULL DEFAULT 1, creado INTEGER NOT NULL)",
        "CREATE INDEX casos_autor ON casos (autor_uuid)",
        "CREATE INDEX casos_estado ON casos (estado, creado)",
        "CREATE TABLE mensajes (id INTEGER PRIMARY KEY AUTOINCREMENT, caso_id INTEGER NOT NULL REFERENCES casos (id)"
            + " ON DELETE CASCADE, equipo_uuid TEXT, texto TEXT NOT NULL, retirado INTEGER NOT NULL DEFAULT 0,"
            + " creado INTEGER NOT NULL)",
        "CREATE INDEX mensajes_caso ON mensajes (caso_id)",
        "CREATE TABLE reportes (id INTEGER PRIMARY KEY AUTOINCREMENT, mensaje_id INTEGER NOT NULL UNIQUE REFERENCES"
            + " mensajes (id) ON DELETE CASCADE, motivo TEXT NOT NULL, abierto INTEGER NOT NULL DEFAULT 1,"
            + " creado INTEGER NOT NULL)",
        "CREATE TABLE bloqueos (uuid TEXT NOT NULL, codigo TEXT NOT NULL, vence INTEGER, PRIMARY KEY (uuid, codigo))",
        "CREATE TABLE envios (uuid TEXT NOT NULL, es_caso INTEGER NOT NULL, creado INTEGER NOT NULL)",
        "CREATE INDEX envios_uuid ON envios (uuid, creado)",
        "PRAGMA user_version = 1",
    };

    @Test
    void laBaseDeDatosDeUnoCeroConservaSusCasos() throws Exception {
        UUID ana = UUID.nameUUIDFromBytes("Ana".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UUID eva = UUID.nameUUIDFromBytes("Eva".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        long ahora = new RelojFalso().millis();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + carpeta.resolve("buzon.db"));
             Statement s = c.createStatement()) {
            for (String sentencia : TABLAS_1) {
                s.execute(sentencia);
            }
            s.execute("INSERT INTO casos (codigo, autor_uuid, tema, tipo, estado, asignado_uuid, creado) VALUES "
                + "('VIEJO', '" + ana + "', 'animo', 'CONSEJO', 'TOMADO', '" + eva + "', " + ahora + ")");
            s.execute("INSERT INTO mensajes (caso_id, texto, creado) VALUES (1, 'sigo aquí', " + ahora + ")");
        }
        try (Escenario e = new Escenario(carpeta)) {
            var caso = e.servicio.abrir(eva, "VIEJO").join().orElseThrow();
            assertEquals("sigo aquí", caso.mensajes().getFirst().texto().leer());
            assertEquals(Asignacion.MIA, caso.asignacion());
            assertEquals(EstadoCaso.TOMADO, caso.resumen().estado());
            assertFalse(caso.resumen().pronto());
            assertEquals(1, e.base.transaccion(c -> Sql.contar(c,
                "SELECT COUNT(*) FROM casos WHERE tomado_en IS NOT NULL")).join());
            assertTrue(e.servicio.crear(ana, null, "animo", TipoAyuda.LEER, true, TextoPrivado.de("nuevo")).join()
                .correcto());
        }
        // Y al volver a abrirla no se repite nada.
        try (BaseDatos base = new BaseDatos(carpeta.resolve("buzon.db"))) {
            base.abrir().join();
            assertEquals(2, base.transaccion(c -> Sql.contar(c, "SELECT COUNT(*) FROM casos")).join());
            assertEquals(2, base.transaccion(c -> Sql.contar(c, "PRAGMA user_version")).join());
        }
        List<String> sobrantes = new ArrayList<>();
        try (var lista = Files.list(carpeta)) {
            lista.map(p -> p.getFileName().toString()).filter(n -> !n.startsWith("buzon.db")).forEach(sobrantes::add);
        }
        assertEquals(List.of(), sobrantes, "sin copias de los testimonios");
    }
}
