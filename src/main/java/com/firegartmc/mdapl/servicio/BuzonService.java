package com.firegartmc.mdapl.servicio;

import com.firegartmc.mdapl.datos.BaseDatos;
import com.firegartmc.mdapl.datos.Sql;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.Bloqueo;
import com.firegartmc.mdapl.modelo.CasoEscucha;
import com.firegartmc.mdapl.modelo.CasoPropio;
import com.firegartmc.mdapl.modelo.CasoReportado;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.Estadisticas;
import com.firegartmc.mdapl.modelo.Filtro;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.Pagina;
import com.firegartmc.mdapl.modelo.Preferencias;
import com.firegartmc.mdapl.modelo.Resolucion;
import com.firegartmc.mdapl.modelo.ResultadoAccion;
import com.firegartmc.mdapl.modelo.ResultadoEnvio;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.ResumenReporte;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.modelo.Valoracion;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Reglas del buzón, sin nada de Bukkit ni de menús.
 *
 * <p>Los UUID entran como parámetro y no salen: ningún objeto que devuelve esta clase dice quién
 * escribió un caso anónimo. La única excepción son los avisos internos de {@link Avisador}, que se
 * usan para entregar respuestas.
 */
public final class BuzonService {

    /** Sin vocales ni caracteres que se confundan, para poder dictarlo y no formar palabras. */
    private static final String ALFABETO = "BCDFGHJKMNPQRSTVWXYZ23456789";
    private static final int LARGO_CODIGO = 5;

    /**
     * Casos que una persona del equipo puede ver: no los suyos, ni aquellos en los que
     * supervisión retiró una respuesta suya, ni ninguno mientras esté en pausa. Sus parámetros
     * los pone {@link #con}.
     */
    private static final String VISIBLE = """
        c.autor_uuid <> ? AND NOT EXISTS (
            SELECT 1 FROM mensajes r WHERE r.caso_id = c.id AND r.retirado = 1 AND r.equipo_uuid = ?)
        AND NOT EXISTS (SELECT 1 FROM pausas p WHERE p.uuid = ? AND p.vence > ?)""";

    /**
     * Casos visibles que esperan a esa persona: los que nadie lleva y aún necesitan algo, y los
     * suyos sin responder. Haber abierto un caso no basta para que deje de esperar. Lleva un
     * parámetro más que VISIBLE, su UUID.
     */
    private static final String POR_ATENDER = VISIBLE + """
         AND ((c.asignado_uuid IS NULL AND (c.estado = 'NUEVO' OR (c.estado = 'LEIDO' AND c.tipo = 'CONSEJO')))
            OR (c.asignado_uuid = ? AND c.estado = 'TOMADO'))""";

    /**
     * Reportes que una persona puede revisar: ni sobre respuestas suyas ni de casos que ella
     * misma escribió. Lleva dos parámetros, ambos su UUID.
     */
    private static final String REPORTES = """
        FROM reportes r JOIN mensajes m ON m.id = r.mensaje_id JOIN casos c ON c.id = m.caso_id
        WHERE r.abierto = 1 AND m.equipo_uuid <> ? AND c.autor_uuid <> ?""";

    private final BaseDatos base;
    private final Supplier<Limites> limites;
    private final Clock reloj;
    private final Avisador avisador;
    private final SecureRandom azar = new SecureRandom();

    public BuzonService(BaseDatos base, Supplier<Limites> limites, Clock reloj, Avisador avisador) {
        this.base = base;
        this.limites = limites;
        this.reloj = reloj;
        this.avisador = avisador;
    }

    // ---------------------------------------------------------------- Jugador

    /** Comprueba los límites sin enviar nada. */
    public CompletableFuture<ResultadoEnvio> puedeEnviar(UUID autor) {
        return base.transaccion(c -> comprobarEnvio(c, autor, true));
    }

    /**
     * @param nombre nombre que se mostrará al equipo, o null para un caso anónimo
     * @param pronto si pide que le lean pronto; el caso sale antes en la bandeja
     */
    public CompletableFuture<ResultadoEnvio> crear(UUID autor, String nombre, String tema, TipoAyuda tipo,
                                                   boolean pronto, TextoPrivado texto) {
        return base.transaccion(c -> {
            ResultadoEnvio permiso = comprobarEnvio(c, autor, true);
            if (!permiso.correcto()) {
                return permiso;
            }
            String codigo = codigoLibre(c);
            Sql.ejecutar(c, """
                INSERT INTO casos (codigo, autor_uuid, autor_nombre, tema, tipo, pronto, estado, creado)
                VALUES (?, ?, ?, ?, ?, ?, 'NUEVO', ?)""",
                codigo, autor.toString(), nombre, tema, tipo.name(), pronto ? 1 : 0, ahora());
            long caso = Sql.uno(c, "SELECT id FROM casos WHERE codigo = ?", fila -> fila.getLong(1), codigo)
                .orElseThrow();
            guardarMensaje(c, caso, null, texto);
            anotarEnvio(c, autor, true);
            avisador.equipo(codigo);
            return ResultadoEnvio.ok(codigo);
        });
    }

    public CompletableFuture<Pagina<ResumenCaso>> propios(UUID autor, int pagina) {
        return base.transaccion(c -> paginar(c, pagina,
            "FROM casos c WHERE c.autor_uuid = ?", "SELECT c.*, c.novedad_autor AS novedad",
            "ORDER BY c.novedad_autor DESC, c.creado DESC, c.id DESC", this::resumen, autor.toString()));
    }

    /** Abre un caso propio y marca sus novedades como vistas. */
    public CompletableFuture<Optional<CasoPropio>> abrirPropio(UUID autor, String codigo) {
        return base.transaccion(c -> {
            Optional<Fila> caso = propio(c, autor, codigo);
            if (caso.isEmpty()) {
                return Optional.empty();
            }
            Fila f = caso.get();
            Sql.ejecutar(c, "UPDATE casos SET novedad_autor = 0 WHERE id = ?", f.id);
            int restantes = Math.max(0, limites.get().seguimientos() - f.seguimientos);
            return Optional.of(new CasoPropio(f.resumen, f.nombre == null, restantes, f.valoracion,
                mensajes(c, f.id)));
        });
    }

    public CompletableFuture<ResultadoEnvio> seguimiento(UUID autor, String codigo, TextoPrivado texto) {
        return base.transaccion(c -> {
            Optional<Fila> caso = propio(c, autor, codigo);
            if (caso.isEmpty() || caso.get().resumen.estado() == EstadoCaso.CERRADO) {
                return ResultadoEnvio.no(ResultadoEnvio.Estado.NO_DISPONIBLE, 0);
            }
            Fila f = caso.get();
            int maximo = limites.get().seguimientos();
            if (f.seguimientos >= maximo) {
                return ResultadoEnvio.no(ResultadoEnvio.Estado.SIN_SEGUIMIENTOS, maximo);
            }
            ResultadoEnvio permiso = comprobarEnvio(c, autor, false);
            if (!permiso.correcto()) {
                return permiso;
            }
            guardarMensaje(c, f.id, null, texto);
            Sql.ejecutar(c, """
                UPDATE casos SET seguimientos = seguimientos + 1, novedad_equipo = 1, tomado_en = ?,
                    estado = CASE WHEN asignado_uuid IS NULL THEN 'NUEVO' ELSE 'TOMADO' END
                WHERE id = ?""", ahora(), f.id);
            anotarEnvio(c, autor, false);
            avisador.equipo(codigo);
            return ResultadoEnvio.ok(codigo);
        });
    }

    /** Quien escribió dice si le ayudó. No cambia el estado; el equipo lo verá al abrir el caso. */
    public CompletableFuture<Boolean> valorar(UUID autor, String codigo, boolean ayudo) {
        return base.transaccion(c -> Sql.ejecutar(c, """
            UPDATE casos SET ayudo = ?, novedad_equipo = 1 WHERE autor_uuid = ? AND codigo = ? AND EXISTS (
                SELECT 1 FROM mensajes m WHERE m.caso_id = casos.id AND m.equipo_uuid IS NOT NULL AND m.retirado = 0)""",
            ayudo ? 1 : 0, autor.toString(), codigo) > 0);
    }

    /** Quien escribió da su caso por terminado, sin borrarlo. */
    public CompletableFuture<Boolean> cerrarPropio(UUID autor, String codigo) {
        return base.transaccion(c -> Sql.ejecutar(c, """
            UPDATE casos SET estado = 'CERRADO', novedad_autor = 0, novedad_equipo = 0
            WHERE autor_uuid = ? AND codigo = ? AND estado <> 'CERRADO'""", autor.toString(), codigo) > 0);
    }

    /** Borra el caso con sus mensajes y reportes. Los límites de envío no se reinician. */
    public CompletableFuture<Boolean> borrar(UUID autor, String codigo) {
        return base.transaccion(c -> Sql.ejecutar(c,
            "DELETE FROM casos WHERE autor_uuid = ? AND codigo = ?", autor.toString(), codigo) > 0);
    }

    public CompletableFuture<Boolean> reportar(UUID autor, String codigo, long mensaje, String motivo) {
        return base.transaccion(c -> {
            boolean hecho = Sql.ejecutar(c, """
                INSERT OR IGNORE INTO reportes (mensaje_id, motivo, creado)
                SELECT m.id, ?, ? FROM mensajes m JOIN casos c ON c.id = m.caso_id
                WHERE m.id = ? AND m.equipo_uuid IS NOT NULL AND m.retirado = 0
                    AND c.autor_uuid = ? AND c.codigo = ?""",
                motivo, ahora(), mensaje, autor.toString(), codigo) > 0;
            if (hecho) {
                avisador.supervision();
            }
            return hecho;
        });
    }

    public CompletableFuture<Integer> novedades(UUID autor) {
        return base.transaccion(c -> Sql.contar(c,
            "SELECT COUNT(*) FROM casos WHERE autor_uuid = ? AND novedad_autor = 1", autor.toString()));
    }

    // ---------------------------------------------------------------- Preferencias

    public CompletableFuture<Preferencias> preferencias(UUID persona) {
        return base.transaccion(c -> Sql.uno(c, "SELECT avisos, equipo, sonido FROM preferencias WHERE uuid = ?",
            fila -> new Preferencias(fila.getInt(1) == 1, fila.getInt(2) == 1, fila.getInt(3) == 1),
            persona.toString()).orElse(Preferencias.INICIALES));
    }

    /** Guarda las preferencias. Si son las iniciales no hace falta guardar nada de esa persona. */
    public CompletableFuture<Boolean> guardar(UUID persona, Preferencias p) {
        return base.transaccion(c -> {
            Sql.ejecutar(c, "DELETE FROM preferencias WHERE uuid = ?", persona.toString());
            if (!p.equals(Preferencias.INICIALES)) {
                Sql.ejecutar(c, "INSERT INTO preferencias (uuid, avisos, equipo, sonido) VALUES (?, ?, ?, ?)",
                    persona.toString(), p.avisos() ? 1 : 0, p.equipo() ? 1 : 0, p.sonido() ? 1 : 0);
            }
            return true;
        });
    }

    // ---------------------------------------------------------------- Escucha

    /** Casos que esperan a esta persona. */
    public CompletableFuture<Integer> pendientes(UUID lector) {
        return base.transaccion(c -> contarPendientes(c, lector));
    }

    /** Casos que esperan a esta persona, o 0 si ninguno de los indicados la espera. */
    public CompletableFuture<Integer> pendientesSi(UUID lector, Collection<String> codigos) {
        List<String> buscados = List.copyOf(codigos);
        return base.transaccion(c -> {
            for (String codigo : buscados) {
                if (Sql.contar(c, "SELECT COUNT(*) FROM casos c WHERE " + POR_ATENDER + " AND c.codigo = ?",
                    con(lector, lector.toString(), codigo)) > 0) {
                    return contarPendientes(c, lector);
                }
            }
            return 0;
        });
    }

    /** Último día en que esta persona está apartada del equipo, si lo está. */
    public CompletableFuture<Optional<LocalDate>> pausa(UUID persona) {
        return base.transaccion(c -> Sql.uno(c, "SELECT vence FROM pausas WHERE uuid = ? AND vence > ?",
            fila -> dia(fila.getLong(1)), persona.toString(), ahora()));
    }

    /** Totales de lo que hay guardado ahora. */
    public CompletableFuture<Estadisticas> estadisticas() {
        return base.transaccion(c -> {
            List<Long> tiempos = Sql.listar(c, """
                SELECT MIN(m.creado) - c.creado FROM casos c JOIN mensajes m ON m.caso_id = c.id
                WHERE m.equipo_uuid IS NOT NULL AND m.retirado = 0 GROUP BY c.id ORDER BY 1""",
                fila -> fila.getLong(1));
            return Sql.uno(c, """
                SELECT COUNT(*) FILTER (WHERE estado IN ('NUEVO', 'LEIDO')), COUNT(*) FILTER (WHERE estado = 'TOMADO'),
                    COUNT(*) FILTER (WHERE estado = 'RESPONDIDO'), COUNT(*) FILTER (WHERE estado = 'CERRADO'),
                    COUNT(*) FILTER (WHERE ayudo = 1), COUNT(*) FILTER (WHERE ayudo = 0) FROM casos""",
                fila -> new Estadisticas(fila.getInt(1), fila.getInt(2), fila.getInt(3), fila.getInt(4),
                    fila.getInt(5), fila.getInt(6),
                    tiempos.isEmpty() ? null : Duration.ofMillis(tiempos.get((tiempos.size() - 1) / 2))))
                .orElseThrow();
        });
    }

    public CompletableFuture<Pagina<ResumenCaso>> bandeja(UUID lector, Filtro filtro, int pagina) {
        String yo = lector.toString();
        String columnas = "SELECT c.*, c.novedad_equipo AS novedad";
        String orden = "ORDER BY c.estado = 'CERRADO', c.pronto DESC, c.creado, c.id";
        return base.transaccion(c -> switch (filtro) {
            case POR_ATENDER -> paginar(c, pagina, "FROM casos c WHERE " + POR_ATENDER, columnas, orden, this::resumen,
                con(lector, yo));
            case MIOS -> paginar(c, pagina,
                "FROM casos c WHERE " + VISIBLE + " AND c.asignado_uuid = ? AND c.estado <> 'CERRADO'", columnas,
                "ORDER BY c.novedad_equipo DESC, c.pronto DESC, c.creado, c.id", this::resumen, con(lector, yo));
            case TODOS -> paginar(c, pagina, "FROM casos c WHERE " + VISIBLE, columnas, orden, this::resumen,
                con(lector));
            default -> paginar(c, pagina, "FROM casos c WHERE " + VISIBLE + " AND c.estado = ?", columnas, orden,
                this::resumen, con(lector, filtro.estado().name()));
        });
    }

    /** Abre un caso para el equipo. Si era nuevo pasa a leído. */
    public CompletableFuture<Optional<CasoEscucha>> abrir(UUID lector, String codigo) {
        return base.transaccion(c -> {
            Optional<Fila> caso = visible(c, lector, codigo);
            if (caso.isEmpty()) {
                return Optional.empty();
            }
            Fila f = caso.get();
            if (f.resumen.estado() == EstadoCaso.NUEVO) {
                // Quien solo pidió que le leyeran se entera de que ya pasó.
                int avisar = f.resumen.tipo() == TipoAyuda.LEER ? 1 : 0;
                Sql.ejecutar(c, "UPDATE casos SET estado = 'LEIDO', novedad_autor = MAX(novedad_autor, ?) WHERE id = ?",
                    avisar, f.id);
                if (avisar == 1) {
                    avisador.autor(f.autor);
                }
            }
            if (f.asignado == null || f.asignado.equals(lector)) {
                Sql.ejecutar(c, "UPDATE casos SET novedad_equipo = 0 WHERE id = ?", f.id);
            }
            f = visible(c, lector, codigo).orElseThrow();
            boolean bloqueado = Sql.contar(c, """
                SELECT COUNT(*) FROM bloqueos WHERE codigo = ? AND (vence IS NULL OR vence > ?)""",
                codigo, ahora()) > 0;
            Asignacion asignacion = f.asignado == null ? Asignacion.NADIE
                : f.asignado.equals(lector) ? Asignacion.MIA : Asignacion.OTRA;
            return Optional.of(new CasoEscucha(f.resumen, f.nombre, asignacion, bloqueado, f.valoracion,
                mensajes(c, f.id)));
        });
    }

    public CompletableFuture<ResultadoAccion> tomar(UUID lector, String codigo) {
        return sobreCaso(lector, codigo, (c, f) -> {
            if (f.asignado != null) {
                return f.asignado.equals(lector) ? ResultadoAccion.OK : ResultadoAccion.YA_TOMADO;
            }
            Sql.ejecutar(c, "UPDATE casos SET asignado_uuid = ?, estado = 'TOMADO', tomado_en = ? WHERE id = ?",
                lector.toString(), ahora(), f.id);
            return ResultadoAccion.OK;
        });
    }

    public CompletableFuture<ResultadoAccion> soltar(UUID lector, String codigo) {
        return sobreCasoMio(lector, codigo, (c, f) -> {
            liberar(c, f.id);
            return ResultadoAccion.OK;
        });
    }

    /**
     * Pasa el caso a otra persona del equipo.
     *
     * <p>Si esa persona no puede llevarlo (por ejemplo, porque lo escribió), el caso vuelve a la
     * bandeja y se responde igual que siempre: un aviso distinto delataría a quien lo escribió.
     */
    public CompletableFuture<ResultadoAccion> pasar(UUID lector, String codigo, UUID destino) {
        return sobreCasoMio(lector, codigo, (c, f) -> {
            if (visible(c, destino, codigo).isPresent()) {
                Sql.ejecutar(c, """
                    UPDATE casos SET asignado_uuid = ?, estado = 'TOMADO', novedad_equipo = 1, tomado_en = ?
                    WHERE id = ?""", destino.toString(), ahora(), f.id);
                avisador.pasado(destino);
            } else {
                // Sin avisar al equipo: un aviso justo ahora diría que esa persona no pudo llevarlo.
                liberar(c, f.id);
            }
            return ResultadoAccion.OK;
        });
    }

    public CompletableFuture<ResultadoAccion> responder(UUID lector, String codigo, TextoPrivado texto) {
        return sobreCasoMio(lector, codigo, (c, f) -> {
            guardarMensaje(c, f.id, lector, texto);
            Sql.ejecutar(c, """
                UPDATE casos SET estado = 'RESPONDIDO', novedad_autor = 1, novedad_equipo = 0, ayudo = NULL
                WHERE id = ?""", f.id);
            avisador.autor(f.autor);
            return ResultadoAccion.OK;
        });
    }

    /** Cierra un caso propio o uno que nadie lleva. */
    public CompletableFuture<ResultadoAccion> cerrar(UUID lector, String codigo) {
        return sobreCaso(lector, codigo, (c, f) -> {
            if (f.asignado != null && !f.asignado.equals(lector)) {
                return ResultadoAccion.NO_ES_TUYO;
            }
            Sql.ejecutar(c, """
                UPDATE casos SET estado = 'CERRADO', novedad_autor = 1, novedad_equipo = 0 WHERE id = ?""", f.id);
            avisador.autor(f.autor);
            return ResultadoAccion.OK;
        });
    }

    /** Impide nuevos envíos a quien escribió el caso, sin decir quién es. */
    public CompletableFuture<ResultadoAccion> bloquear(UUID lector, String codigo) {
        return base.transaccion(c -> {
            Optional<Fila> caso = visible(c, lector, codigo);
            if (caso.isEmpty()) {
                return ResultadoAccion.NO_EXISTE;
            }
            int dias = limites.get().diasBloqueo();
            Long vence = dias <= 0 ? null : ahora() + Duration.ofDays(dias).toMillis();
            Sql.ejecutar(c, "INSERT OR REPLACE INTO bloqueos (uuid, codigo, vence) VALUES (?, ?, ?)",
                caso.get().autor.toString(), codigo, vence);
            return ResultadoAccion.OK;
        });
    }

    public CompletableFuture<ResultadoAccion> desbloquear(UUID lector, String codigo) {
        return base.transaccion(c -> Sql.ejecutar(c, "DELETE FROM bloqueos WHERE codigo = ? AND uuid <> ?",
            codigo, lector.toString()) > 0 ? ResultadoAccion.OK : ResultadoAccion.NO_EXISTE);
    }

    public CompletableFuture<Pagina<Bloqueo>> bloqueos(UUID lector, int pagina) {
        return base.transaccion(c -> paginar(c, pagina,
            "FROM bloqueos WHERE uuid <> ? AND (vence IS NULL OR vence > ?)", "SELECT codigo, vence",
            "ORDER BY codigo", fila -> {
                long vence = fila.getLong("vence");
                return new Bloqueo(fila.getString("codigo"), fila.wasNull() ? null : dia(vence));
            }, lector.toString(), ahora()));
    }

    // ---------------------------------------------------------------- Supervisión

    public CompletableFuture<Integer> reportesPendientes(UUID supervisor) {
        return base.transaccion(c -> Sql.contar(c, "SELECT COUNT(*) " + REPORTES,
            supervisor.toString(), supervisor.toString()));
    }

    public CompletableFuture<Pagina<ResumenReporte>> reportes(UUID supervisor, int pagina) {
        return base.transaccion(c -> paginar(c, pagina, REPORTES,
            "SELECT r.id AS reporte, r.motivo, r.creado AS reportado, c.codigo", "ORDER BY r.creado, r.id",
            fila -> new ResumenReporte(fila.getLong("reporte"), fila.getString("codigo"), fila.getString("motivo"),
                dia(fila.getLong("reportado"))),
            supervisor.toString(), supervisor.toString()));
    }

    public CompletableFuture<Optional<CasoReportado>> abrirReporte(UUID supervisor, long reporte) {
        return base.transaccion(c -> {
            Optional<Reporte> encontrado = reporte(c, supervisor, reporte);
            if (encontrado.isEmpty()) {
                return Optional.empty();
            }
            Reporte r = encontrado.get();
            return Optional.of(new CasoReportado(reporte, r.motivo, r.mensaje, r.caso.resumen, mensajes(c, r.caso.id)));
        });
    }

    public CompletableFuture<Boolean> resolver(UUID supervisor, long reporte, Resolucion resolucion) {
        return base.transaccion(c -> {
            Optional<Reporte> encontrado = reporte(c, supervisor, reporte);
            if (encontrado.isEmpty()) {
                return false;
            }
            Reporte r = encontrado.get();
            Sql.ejecutar(c, "UPDATE reportes SET abierto = 0 WHERE id = ?", reporte);
            if (resolucion != Resolucion.DESCARTAR) {
                retirar(c, r);
            }
            if (resolucion == Resolucion.PAUSAR) {
                pausar(c, r.respondio);
            }
            Sql.ejecutar(c, "UPDATE casos SET novedad_autor = 1 WHERE id = ?", r.caso.id);
            avisador.autor(r.caso.autor);
            return true;
        });
    }

    private void retirar(Connection c, Reporte r) throws SQLException {
        Sql.ejecutar(c, "UPDATE mensajes SET retirado = 1 WHERE id = ?", r.mensaje);
        if (Sql.ejecutar(c, """
            UPDATE casos SET estado = 'NUEVO', novedad_equipo = 1, asignado_uuid = NULL
            WHERE id = ? AND estado <> 'CERRADO' AND (asignado_uuid IS NULL OR asignado_uuid = ?)""",
            r.caso.id, r.respondio.toString()) > 0) {
            avisador.equipo(r.caso.resumen.codigo());
        }
    }

    /** Aparta a alguien del equipo y devuelve a la bandeja lo que tenía sin responder. */
    private void pausar(Connection c, UUID persona) throws SQLException {
        Sql.ejecutar(c, "INSERT OR REPLACE INTO pausas (uuid, vence) VALUES (?, ?)", persona.toString(),
            ahora() + Duration.ofDays(Math.max(1, limites.get().diasPausa())).toMillis());
        devolver(c, "asignado_uuid = ?", persona.toString());
        Sql.ejecutar(c, "UPDATE casos SET asignado_uuid = NULL WHERE asignado_uuid = ? AND estado <> 'CERRADO'",
            persona.toString());
        avisador.pausada(persona);
    }

    /** Devuelve a la bandeja, como nuevos, los casos tomados y sin responder que cumplan la condición. */
    private int devolver(Connection c, String condicion, Object valor) throws SQLException {
        List<String> codigos = Sql.listar(c, "SELECT codigo FROM casos WHERE estado = 'TOMADO' AND " + condicion,
            fila -> fila.getString(1), valor);
        for (String codigo : codigos) {
            Sql.ejecutar(c, """
                UPDATE casos SET estado = 'NUEVO', asignado_uuid = NULL, novedad_equipo = 1 WHERE codigo = ?""", codigo);
            avisador.equipo(codigo);
        }
        return codigos.size();
    }

    // ---------------------------------------------------------------- Mantenimiento

    /**
     * Devuelve a la bandeja los casos que alguien tomó y lleva demasiado tiempo sin responder,
     * para que nadie se quede esperando a una persona que ya no entra.
     */
    public CompletableFuture<Integer> liberarAbandonados() {
        int horas = limites.get().horasAbandono();
        return horas <= 0 ? CompletableFuture.completedFuture(0)
            : base.transaccion(c -> devolver(c, "tomado_en <= ?", ahora() - Duration.ofHours(horas).toMillis()));
    }

    /** Borra lo que ya cumplió su plazo y devuelve cuántos casos se borraron. */
    public CompletableFuture<Integer> purgar() {
        return base.transaccion(c -> {
            long ahora = ahora();
            Sql.ejecutar(c, "DELETE FROM envios WHERE creado < ?", ahora - Duration.ofDays(1).toMillis());
            Sql.ejecutar(c, "DELETE FROM bloqueos WHERE vence IS NOT NULL AND vence <= ?", ahora);
            Sql.ejecutar(c, "DELETE FROM pausas WHERE vence <= ?", ahora);
            return Sql.ejecutar(c, "DELETE FROM casos WHERE creado <= ?",
                ahora - Duration.ofDays(limites.get().diasRetencion()).toMillis());
        });
    }

    // ---------------------------------------------------------------- Interno

    private record Fila(long id, UUID autor, String nombre, UUID asignado, int seguimientos, Valoracion valoracion,
                        ResumenCaso resumen) {
    }

    private record Reporte(long mensaje, UUID respondio, String motivo, Fila caso) {
    }

    @FunctionalInterface
    private interface Accion {
        ResultadoAccion aplicar(Connection conexion, Fila caso) throws SQLException;
    }

    /** Los parámetros de VISIBLE, seguidos de los que se indiquen. */
    private Object[] con(UUID lector, Object... mas) {
        String yo = lector.toString();
        return Stream.concat(Stream.of(yo, yo, yo, ahora()), Stream.of(mas)).toArray();
    }

    private int contarPendientes(Connection c, UUID lector) throws SQLException {
        return Sql.contar(c, "SELECT COUNT(*) FROM casos c WHERE " + POR_ATENDER, con(lector, lector.toString()));
    }

    private CompletableFuture<ResultadoAccion> sobreCaso(UUID lector, String codigo, Accion accion) {
        return base.transaccion(c -> {
            Optional<Fila> caso = visible(c, lector, codigo);
            if (caso.isEmpty()) {
                return ResultadoAccion.NO_EXISTE;
            }
            if (caso.get().resumen.estado() == EstadoCaso.CERRADO) {
                return ResultadoAccion.CERRADO;
            }
            return accion.aplicar(c, caso.get());
        });
    }

    private CompletableFuture<ResultadoAccion> sobreCasoMio(UUID lector, String codigo, Accion accion) {
        return sobreCaso(lector, codigo,
            (c, f) -> lector.equals(f.asignado) ? accion.aplicar(c, f) : ResultadoAccion.NO_ES_TUYO);
    }

    private ResultadoEnvio comprobarEnvio(Connection c, UUID autor, boolean casoNuevo) throws SQLException {
        Limites l = limites.get();
        String yo = autor.toString();
        long ahora = ahora();
        if (Sql.contar(c, "SELECT COUNT(*) FROM bloqueos WHERE uuid = ? AND (vence IS NULL OR vence > ?)",
            yo, ahora) > 0) {
            return ResultadoEnvio.no(ResultadoEnvio.Estado.BLOQUEADO, 0);
        }
        long ultimo = Sql.uno(c, "SELECT COALESCE(MAX(creado), 0) FROM envios WHERE uuid = ?",
            fila -> fila.getLong(1), yo).orElse(0L);
        long espera = ultimo + l.esperaSegundos() * 1_000L - ahora;
        if (espera > 0) {
            return ResultadoEnvio.no(ResultadoEnvio.Estado.ESPERA, Math.ceilDiv(espera, 1_000L));
        }
        if (casoNuevo) {
            if (l.casosPorDia() > 0 && Sql.contar(c,
                "SELECT COUNT(*) FROM envios WHERE uuid = ? AND es_caso = 1 AND creado > ?",
                yo, ahora - Duration.ofDays(1).toMillis()) >= l.casosPorDia()) {
                return ResultadoEnvio.no(ResultadoEnvio.Estado.LIMITE_DIARIO, l.casosPorDia());
            }
            if (l.casosAbiertos() > 0 && Sql.contar(c,
                "SELECT COUNT(*) FROM casos WHERE autor_uuid = ? AND estado <> 'CERRADO'",
                yo) >= l.casosAbiertos()) {
                return ResultadoEnvio.no(ResultadoEnvio.Estado.CASOS_ABIERTOS, l.casosAbiertos());
            }
        }
        return ResultadoEnvio.ok(null);
    }

    private void anotarEnvio(Connection c, UUID autor, boolean casoNuevo) throws SQLException {
        Sql.ejecutar(c, "INSERT INTO envios (uuid, es_caso, creado) VALUES (?, ?, ?)",
            autor.toString(), casoNuevo ? 1 : 0, ahora());
    }

    /** @param equipo quién responde, o null si escribe el autor del caso */
    private void guardarMensaje(Connection c, long caso, UUID equipo, TextoPrivado texto) throws SQLException {
        Sql.ejecutar(c, "INSERT INTO mensajes (caso_id, equipo_uuid, texto, creado) VALUES (?, ?, ?, ?)",
            caso, equipo == null ? null : equipo.toString(), texto.leer(), ahora());
    }

    /** Deja el caso sin asignar. Sigue como respondido si lo último que tiene es una respuesta. */
    private void liberar(Connection c, long caso) throws SQLException {
        Sql.ejecutar(c, """
            UPDATE casos SET asignado_uuid = NULL, estado = CASE WHEN EXISTS (
                SELECT 1 FROM mensajes m WHERE m.id = (SELECT MAX(id) FROM mensajes WHERE caso_id = casos.id)
                    AND m.equipo_uuid IS NOT NULL AND m.retirado = 0) THEN 'RESPONDIDO' ELSE 'LEIDO' END
            WHERE id = ?""", caso);
    }

    private Optional<Fila> propio(Connection c, UUID autor, String codigo) throws SQLException {
        return Sql.uno(c, "SELECT c.*, c.novedad_autor AS novedad FROM casos c WHERE c.autor_uuid = ? AND c.codigo = ?",
            this::fila, autor.toString(), codigo);
    }

    private Optional<Fila> visible(Connection c, UUID lector, String codigo) throws SQLException {
        return Sql.uno(c, "SELECT c.*, c.novedad_equipo AS novedad FROM casos c WHERE " + VISIBLE + " AND c.codigo = ?",
            this::fila, con(lector, codigo));
    }

    private Optional<Reporte> reporte(Connection c, UUID supervisor, long id) throws SQLException {
        return Sql.uno(c, "SELECT c.*, 0 AS novedad, m.id AS mensaje, m.equipo_uuid, r.motivo " + REPORTES + " AND r.id = ?",
            fila -> new Reporte(fila.getLong("mensaje"), UUID.fromString(fila.getString("equipo_uuid")),
                fila.getString("motivo"), fila(fila)),
            supervisor.toString(), supervisor.toString(), id);
    }

    private List<Mensaje> mensajes(Connection c, long caso) throws SQLException {
        return Sql.listar(c, """
            SELECT m.id, m.equipo_uuid IS NOT NULL AS del_equipo, m.texto, m.retirado, r.abierto
            FROM mensajes m LEFT JOIN reportes r ON r.mensaje_id = m.id WHERE m.caso_id = ? ORDER BY m.id""",
            fila -> {
                int abierto = fila.getInt("abierto");
                Mensaje.Revision revision = fila.wasNull() ? Mensaje.Revision.SIN_REPORTE
                    : abierto == 1 ? Mensaje.Revision.PENDIENTE : Mensaje.Revision.REVISADO;
                boolean retirado = fila.getInt("retirado") == 1;
                return new Mensaje(fila.getLong("id"), fila.getInt("del_equipo") == 1,
                    retirado ? TextoPrivado.VACIO : TextoPrivado.de(fila.getString("texto")), retirado, revision);
            }, caso);
    }

    private Fila fila(ResultSet fila) throws SQLException {
        String asignado = fila.getString("asignado_uuid");
        int ayudo = fila.getInt("ayudo");
        Valoracion valoracion = fila.wasNull() ? Valoracion.SIN_DECIR
            : ayudo == 1 ? Valoracion.AYUDO : Valoracion.NO_AYUDO;
        return new Fila(fila.getLong("id"), UUID.fromString(fila.getString("autor_uuid")),
            fila.getString("autor_nombre"), asignado == null ? null : UUID.fromString(asignado),
            fila.getInt("seguimientos"), valoracion, resumen(fila));
    }

    private ResumenCaso resumen(ResultSet fila) throws SQLException {
        return new ResumenCaso(fila.getString("codigo"), fila.getString("tema"),
            TipoAyuda.valueOf(fila.getString("tipo")), EstadoCaso.valueOf(fila.getString("estado")),
            fila.getInt("novedad") == 1, dia(fila.getLong("creado")), fila.getInt("pronto") == 1);
    }

    private <T> Pagina<T> paginar(Connection c, int pedida, String desde, String columnas, String orden,
                                  Sql.Lector<T> lector, Object... valores) throws SQLException {
        int tamano = Math.max(1, limites.get().porPagina());
        int filas = Sql.contar(c, "SELECT COUNT(*) " + desde, valores);
        int total = Math.max(1, Math.ceilDiv(filas, tamano));
        int numero = Math.clamp(pedida, 1, total);
        Object[] todos = java.util.Arrays.copyOf(valores, valores.length + 2);
        todos[valores.length] = tamano;
        todos[valores.length + 1] = (numero - 1) * tamano;
        return new Pagina<>(Sql.listar(c, columnas + " " + desde + " " + orden + " LIMIT ? OFFSET ?", lector, todos),
            numero, total);
    }

    private String codigoLibre(Connection c) throws SQLException {
        while (true) {
            StringBuilder codigo = new StringBuilder(LARGO_CODIGO);
            for (int i = 0; i < LARGO_CODIGO; i++) {
                codigo.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
            }
            // Un código de un bloqueo vigente tampoco se reutiliza: señalaría a otra persona.
            if (Sql.contar(c, "SELECT (SELECT COUNT(*) FROM casos WHERE codigo = ?1) + "
                + "(SELECT COUNT(*) FROM bloqueos WHERE codigo = ?1)", codigo.toString()) == 0) {
                return codigo.toString();
            }
        }
    }

    private long ahora() {
        return reloj.millis();
    }

    private LocalDate dia(long milis) {
        return LocalDate.ofInstant(Instant.ofEpochMilli(milis), reloj.getZone());
    }
}
