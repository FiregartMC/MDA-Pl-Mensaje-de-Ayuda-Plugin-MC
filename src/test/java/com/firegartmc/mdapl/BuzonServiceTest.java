package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.firegartmc.mdapl.datos.BaseDatos;
import com.firegartmc.mdapl.datos.Sql;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.CasoEscucha;
import com.firegartmc.mdapl.modelo.CasoPropio;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.Filtro;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.Preferencias;
import com.firegartmc.mdapl.modelo.Resolucion;
import com.firegartmc.mdapl.modelo.ResultadoAccion;
import com.firegartmc.mdapl.modelo.ResultadoEnvio;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.modelo.Valoracion;
import com.firegartmc.mdapl.servicio.Avisador;
import com.firegartmc.mdapl.servicio.BuzonService;
import com.firegartmc.mdapl.servicio.Limites;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuzonServiceTest {

    private static final UUID ANA = UUID.randomUUID();
    private static final UUID BETO = UUID.randomUUID();
    private static final UUID ESCUCHA = UUID.randomUUID();
    private static final UUID OTRA_ESCUCHA = UUID.randomUUID();
    private static final UUID SUPERVISOR = UUID.randomUUID();

    @TempDir
    Path carpeta;

    private final RelojFalso reloj = new RelojFalso();
    private final List<UUID> avisados = Collections.synchronizedList(new ArrayList<>());
    private final List<String> alEquipo = Collections.synchronizedList(new ArrayList<>());
    private Limites limites = new Limites(3, 60, 3, 2, 7, 30, 5, 48, 7);
    private BaseDatos base;
    private BuzonService servicio;

    @BeforeEach
    void abrir() {
        base = new BaseDatos(carpeta.resolve("buzon.db"));
        base.abrir().join();
        servicio = new BuzonService(base, () -> limites, reloj, new Avisador() {
            @Override
            public void autor(UUID autor) {
                avisados.add(autor);
            }

            @Override
            public void equipo(String codigo) {
                alEquipo.add(codigo);
            }

            @Override
            public void pasado(UUID persona) {
                avisados.add(persona);
            }

            @Override
            public void supervision() {
                alEquipo.add("supervisión");
            }

            @Override
            public void pausada(UUID persona) {
                avisados.add(persona);
            }
        });
    }

    @AfterEach
    void cerrar() {
        base.close();
    }

    private String crear(UUID autor, String texto) {
        ResultadoEnvio resultado = servicio.crear(autor, null, "animo", TipoAyuda.CONSEJO, false, TextoPrivado.de(texto)).join();
        assertEquals(ResultadoEnvio.Estado.OK, resultado.estado());
        reloj.avanzar(Duration.ofSeconds(61));
        return resultado.codigo();
    }

    private void responder(UUID escucha, String codigo, String texto) {
        assertEquals(ResultadoAccion.OK, servicio.tomar(escucha, codigo).join());
        assertEquals(ResultadoAccion.OK, servicio.responder(escucha, codigo, TextoPrivado.de(texto)).join());
    }

    private EstadoCaso estado(UUID autor, String codigo) {
        return servicio.abrirPropio(autor, codigo).join().orElseThrow().resumen().estado();
    }

    private long unicaRespuesta(UUID autor, String codigo) {
        return servicio.abrirPropio(autor, codigo).join().orElseThrow().mensajes().stream()
            .filter(Mensaje::delEquipo).findFirst().orElseThrow().id();
    }

    @Test
    void recorreTodosLosEstados() {
        String codigo = crear(ANA, "hola");
        assertEquals(EstadoCaso.NUEVO, estado(ANA, codigo));

        servicio.abrir(ESCUCHA, codigo).join().orElseThrow();
        assertEquals(EstadoCaso.LEIDO, estado(ANA, codigo));

        assertEquals(ResultadoAccion.OK, servicio.tomar(ESCUCHA, codigo).join());
        assertEquals(EstadoCaso.TOMADO, estado(ANA, codigo));

        assertEquals(ResultadoAccion.OK, servicio.responder(ESCUCHA, codigo, TextoPrivado.de("aquí estoy")).join());
        assertEquals(EstadoCaso.RESPONDIDO, estado(ANA, codigo));
        assertTrue(avisados.contains(ANA));

        assertEquals(ResultadoAccion.OK, servicio.cerrar(ESCUCHA, codigo).join());
        assertEquals(EstadoCaso.CERRADO, estado(ANA, codigo));
        assertEquals(ResultadoAccion.CERRADO, servicio.tomar(ESCUCHA, codigo).join());
    }

    @Test
    void lasNovedadesDuranHastaQueSeAbreElCaso() {
        String codigo = crear(ANA, "hola");
        assertEquals(0, servicio.novedades(ANA).join());
        responder(ESCUCHA, codigo, "respuesta");
        assertEquals(1, servicio.novedades(ANA).join());
        servicio.abrirPropio(ANA, codigo).join();
        assertEquals(0, servicio.novedades(ANA).join());
    }

    @Test
    void quienSoloQuiereSerLeidoSeEnteraDeQueLeLeyeron() {
        String codigo = servicio.crear(ANA, null, "animo", TipoAyuda.LEER, false, TextoPrivado.de("hola")).join().codigo();
        servicio.abrir(ESCUCHA, codigo).join();
        assertEquals(1, servicio.novedades(ANA).join());
        assertEquals(List.of(ANA), avisados);
    }

    @Test
    void unCasoAnonimoNoEntregaElNombreYUnoConNombreSi() {
        String anonimo = crear(ANA, "hola");
        assertNull(servicio.abrir(ESCUCHA, anonimo).join().orElseThrow().nombre());

        String conNombre = servicio.crear(BETO, "Beto", "animo", TipoAyuda.LEER, false, TextoPrivado.de("hola")).join().codigo();
        assertEquals("Beto", servicio.abrir(ESCUCHA, conNombre).join().orElseThrow().nombre());
    }

    @Test
    void siDosPersonasTomanALaVezSoloUnaGana() {
        String codigo = crear(ANA, "hola");
        List<CompletableFuture<ResultadoAccion>> intentos = Stream.of(ESCUCHA, OTRA_ESCUCHA).parallel()
            .map(persona -> servicio.tomar(persona, codigo)).toList();
        List<ResultadoAccion> resultados = intentos.stream().map(CompletableFuture::join).sorted().toList();
        assertEquals(List.of(ResultadoAccion.OK, ResultadoAccion.YA_TOMADO), resultados);
    }

    @Test
    void soloQuienLlevaElCasoPuedeResponderSoltarloOPasarlo() {
        String codigo = crear(ANA, "hola");
        servicio.tomar(ESCUCHA, codigo).join();
        assertEquals(ResultadoAccion.NO_ES_TUYO,
            servicio.responder(OTRA_ESCUCHA, codigo, TextoPrivado.de("x")).join());
        assertEquals(ResultadoAccion.NO_ES_TUYO, servicio.soltar(OTRA_ESCUCHA, codigo).join());
        assertEquals(ResultadoAccion.NO_ES_TUYO, servicio.pasar(OTRA_ESCUCHA, codigo, OTRA_ESCUCHA).join());
        assertEquals(ResultadoAccion.NO_ES_TUYO, servicio.cerrar(OTRA_ESCUCHA, codigo).join());

        assertEquals(ResultadoAccion.OK, servicio.pasar(ESCUCHA, codigo, OTRA_ESCUCHA).join());
        assertEquals(Asignacion.MIA, servicio.abrir(OTRA_ESCUCHA, codigo).join().orElseThrow().asignacion());
        assertEquals(Asignacion.OTRA, servicio.abrir(ESCUCHA, codigo).join().orElseThrow().asignacion());

        assertEquals(ResultadoAccion.OK, servicio.soltar(OTRA_ESCUCHA, codigo).join());
        assertEquals(EstadoCaso.LEIDO, estado(ANA, codigo));
    }

    @Test
    void nadieAtiendeSuPropioCasoYPasarseloNoLoDelata() {
        String codigo = crear(OTRA_ESCUCHA, "soy del equipo y también necesito hablar");
        assertTrue(servicio.bandeja(OTRA_ESCUCHA, Filtro.TODOS, 1).join().elementos().isEmpty());
        assertTrue(servicio.abrir(OTRA_ESCUCHA, codigo).join().isEmpty());
        assertEquals(ResultadoAccion.NO_EXISTE, servicio.tomar(OTRA_ESCUCHA, codigo).join());

        servicio.tomar(ESCUCHA, codigo).join();
        // Mismo resultado que con cualquier otra persona; el caso solo vuelve a la bandeja.
        assertEquals(ResultadoAccion.OK, servicio.pasar(ESCUCHA, codigo, OTRA_ESCUCHA).join());
        assertEquals(Asignacion.NADIE, servicio.abrir(ESCUCHA, codigo).join().orElseThrow().asignacion());
    }

    @Test
    void losSeguimientosTienenLimiteYDevuelvenElCasoAlEquipo() {
        String codigo = crear(ANA, "hola");
        responder(ESCUCHA, codigo, "respuesta");
        for (int i = 0; i < 2; i++) {
            assertTrue(servicio.seguimiento(ANA, codigo, TextoPrivado.de("sigo aquí")).join().correcto());
            reloj.avanzar(Duration.ofSeconds(61));
        }
        assertEquals(EstadoCaso.TOMADO, estado(ANA, codigo));
        assertEquals(1, servicio.pendientes(ESCUCHA).join());
        assertEquals(ResultadoEnvio.Estado.SIN_SEGUIMIENTOS,
            servicio.seguimiento(ANA, codigo, TextoPrivado.de("otro")).join().estado());
        assertEquals(ResultadoEnvio.Estado.NO_DISPONIBLE,
            servicio.seguimiento(BETO, codigo, TextoPrivado.de("no es mío")).join().estado());
    }

    @Test
    void aplicaEsperaLimiteDiarioYCasosAbiertos() {
        limites = new Limites(2, 60, 0, 2, 7, 30, 5, 48, 7);
        servicio.crear(ANA, null, "animo", TipoAyuda.LEER, false, TextoPrivado.de("uno")).join();
        ResultadoEnvio pronto = servicio.puedeEnviar(ANA).join();
        assertEquals(ResultadoEnvio.Estado.ESPERA, pronto.estado());
        assertEquals(60, pronto.dato());
        assertTrue(servicio.puedeEnviar(BETO).join().correcto());

        reloj.avanzar(Duration.ofSeconds(61));
        String segundo = crear(ANA, "dos");
        assertEquals(ResultadoEnvio.Estado.LIMITE_DIARIO, servicio.puedeEnviar(ANA).join().estado());
        // Borrar no sirve para saltarse el límite.
        servicio.borrar(ANA, segundo).join();
        assertEquals(ResultadoEnvio.Estado.LIMITE_DIARIO, servicio.puedeEnviar(ANA).join().estado());

        reloj.avanzar(Duration.ofDays(1));
        assertTrue(servicio.puedeEnviar(ANA).join().correcto());

        limites = new Limites(0, 0, 1, 2, 7, 30, 5, 48, 7);
        assertEquals(ResultadoEnvio.Estado.CASOS_ABIERTOS, servicio.puedeEnviar(ANA).join().estado());
    }

    @Test
    void elBloqueoNoRevelaQueDosCasosSonDeLaMismaPersona() {
        String primero = crear(ANA, "uno");
        String segundo = crear(ANA, "dos");
        assertEquals(ResultadoAccion.OK, servicio.bloquear(ESCUCHA, primero).join());

        assertTrue(servicio.abrir(ESCUCHA, primero).join().orElseThrow().enviosBloqueados());
        assertFalse(servicio.abrir(ESCUCHA, segundo).join().orElseThrow().enviosBloqueados());
        assertEquals(ResultadoEnvio.Estado.BLOQUEADO, servicio.puedeEnviar(ANA).join().estado());
        assertEquals(ResultadoEnvio.Estado.BLOQUEADO,
            servicio.seguimiento(ANA, segundo, TextoPrivado.de("x")).join().estado());
        assertEquals(primero, servicio.bloqueos(ESCUCHA, 1).join().elementos().getFirst().codigo());

        // El bloqueo se puede quitar aunque el caso ya no exista.
        servicio.borrar(ANA, primero).join();
        assertEquals(ResultadoAccion.OK, servicio.desbloquear(ESCUCHA, primero).join());
        assertTrue(servicio.puedeEnviar(ANA).join().correcto());
    }

    @Test
    void elBloqueoVenceSolo() {
        servicio.bloquear(ESCUCHA, crear(ANA, "uno")).join();
        reloj.avanzar(Duration.ofDays(7));
        assertTrue(servicio.puedeEnviar(ANA).join().correcto());
        assertTrue(servicio.bloqueos(ESCUCHA, 1).join().elementos().isEmpty());
    }

    @Test
    void supervisionSoloVeReportesAjenos() {
        String codigo = crear(ANA, "hola");
        responder(SUPERVISOR, codigo, "respuesta de quien también supervisa");
        assertEquals(0, servicio.reportesPendientes(UUID.randomUUID()).join());

        long respuesta = unicaRespuesta(ANA, codigo);
        assertFalse(servicio.reportar(BETO, codigo, respuesta, "juzga").join());
        assertTrue(servicio.reportar(ANA, codigo, respuesta, "juzga").join());
        assertFalse(servicio.reportar(ANA, codigo, respuesta, "juzga").join());

        // Quien respondió no ve el reporte, ni puede abrirlo ni resolverlo por su número.
        assertTrue(servicio.reportes(SUPERVISOR, 1).join().elementos().isEmpty());
        UUID otraSupervision = UUID.randomUUID();
        long reporte = servicio.reportes(otraSupervision, 1).join().elementos().getFirst().id();
        assertTrue(servicio.abrirReporte(SUPERVISOR, reporte).join().isEmpty());
        assertFalse(servicio.resolver(SUPERVISOR, reporte, Resolucion.DESCARTAR).join());
        // Tampoco quien escribió el caso.
        assertTrue(servicio.reportes(ANA, 1).join().elementos().isEmpty());

        assertEquals(respuesta, servicio.abrirReporte(otraSupervision, reporte).join().orElseThrow().mensajeReportado());
        assertTrue(servicio.resolver(otraSupervision, reporte, Resolucion.DESCARTAR).join());
        assertEquals(0, servicio.reportesPendientes(otraSupervision).join());
        assertEquals(Mensaje.Revision.REVISADO, servicio.abrirPropio(ANA, codigo).join().orElseThrow()
            .mensajes().getLast().revision());
    }

    @Test
    void retirarUnaRespuestaLaOcultaYDevuelveElCasoAOtraPersona() {
        String codigo = crear(ANA, "hola");
        responder(ESCUCHA, codigo, "respuesta mala");
        servicio.reportar(ANA, codigo, unicaRespuesta(ANA, codigo), "juzga").join();
        long reporte = servicio.reportes(SUPERVISOR, 1).join().elementos().getFirst().id();
        assertTrue(servicio.resolver(SUPERVISOR, reporte, Resolucion.RETIRAR).join());

        CasoPropio caso = servicio.abrirPropio(ANA, codigo).join().orElseThrow();
        assertEquals(EstadoCaso.NUEVO, caso.resumen().estado());
        assertTrue(caso.mensajes().getLast().retirado());
        assertTrue(caso.mensajes().getLast().texto().vacio());
        assertTrue(servicio.abrir(ESCUCHA, codigo).join().isEmpty());
        assertEquals(ResultadoAccion.OK, servicio.tomar(OTRA_ESCUCHA, codigo).join());
    }

    @Test
    void filtraYPagina() {
        limites = new Limites(0, 0, 0, 2, 7, 30, 2, 48, 7);
        List<String> codigos = Stream.of("a", "b", "c").map(texto -> crear(ANA, texto)).toList();
        servicio.tomar(ESCUCHA, codigos.getFirst()).join();

        assertEquals(2, servicio.bandeja(ESCUCHA, Filtro.TODOS, 1).join().total());
        assertEquals(1, servicio.bandeja(ESCUCHA, Filtro.TODOS, 99).join().elementos().size());
        assertEquals(2, servicio.bandeja(ESCUCHA, Filtro.NUEVO, 1).join().elementos().size());
        assertEquals(1, servicio.bandeja(ESCUCHA, Filtro.TOMADO, 1).join().elementos().size());
        assertEquals(1, servicio.bandeja(ESCUCHA, Filtro.MIOS, 1).join().elementos().size());
        assertTrue(servicio.bandeja(OTRA_ESCUCHA, Filtro.MIOS, 1).join().elementos().isEmpty());
        assertTrue(servicio.bandeja(ESCUCHA, Filtro.CERRADO, 1).join().elementos().isEmpty());
        assertEquals(2, servicio.propios(ANA, 1).join().total());
    }

    @Test
    void borraLosCasosVencidosYSoloEsos() {
        String viejo = crear(ANA, "viejo");
        reloj.avanzar(Duration.ofDays(29));
        String reciente = crear(ANA, "reciente");
        assertEquals(0, servicio.purgar().join());
        reloj.avanzar(Duration.ofDays(1));
        assertEquals(1, servicio.purgar().join());
        assertTrue(servicio.abrirPropio(ANA, viejo).join().isEmpty());
        assertTrue(servicio.abrirPropio(ANA, reciente).join().isPresent());
    }

    @Test
    void todoSigueAhiDespuesDeReiniciar() {
        String codigo = crear(ANA, "sobrevivo al reinicio");
        responder(ESCUCHA, codigo, "respuesta");
        servicio.bloquear(ESCUCHA, codigo).join();
        base.close();
        abrir();

        assertEquals(1, servicio.novedades(ANA).join());
        CasoEscucha caso = servicio.abrir(ESCUCHA, codigo).join().orElseThrow();
        assertEquals("sobrevivo al reinicio", caso.mensajes().getFirst().texto().leer());
        assertEquals(Asignacion.MIA, caso.asignacion());
        assertEquals(ResultadoEnvio.Estado.BLOQUEADO, servicio.puedeEnviar(ANA).join().estado());
    }

    @Test
    void borrarQuitaElTextoTambienDelArchivo() throws Exception {
        String codigo = crear(ANA, "CANARIO-EN-DISCO");
        responder(ESCUCHA, codigo, "RESPUESTA-EN-DISCO");
        assertTrue(contenidoEnDisco().contains("CANARIO-EN-DISCO"));
        assertFalse(servicio.borrar(BETO, codigo).join());
        assertTrue(servicio.borrar(ANA, codigo).join());
        assertFalse(contenidoEnDisco().contains("EN-DISCO"));
        assertEquals(0, base.transaccion(c -> Sql.contar(c, "SELECT COUNT(*) FROM mensajes")).join());
    }

    @Test
    void elTextoViajaComoParametroYNoComoSql() {
        String ataque = "'); DROP TABLE casos; --";
        String codigo = crear(ANA, ataque);
        assertEquals(ataque, servicio.abrir(ESCUCHA, codigo).join().orElseThrow().mensajes().getFirst().texto().leer());
        assertTrue(servicio.abrir(ESCUCHA, "x' OR '1'='1").join().isEmpty());
    }

    @Test
    void unCasoEsperaHastaQueAlguienLoAtiende() {
        String codigo = crear(ANA, "hola");
        assertEquals(List.of(codigo), alEquipo);
        assertEquals(1, servicio.pendientes(ESCUCHA).join());
        assertEquals(1, servicio.pendientesSi(ESCUCHA, List.of("OTRO", codigo)).join());
        assertEquals(0, servicio.pendientesSi(ESCUCHA, List.of("OTRO")).join());
        assertEquals(0, servicio.pendientes(ANA).join(), "nadie atiende lo suyo");

        servicio.abrir(ESCUCHA, codigo).join();
        assertEquals(1, servicio.pendientes(OTRA_ESCUCHA).join(), "que alguien lo abra no basta");
        servicio.tomar(ESCUCHA, codigo).join();
        assertEquals(1, servicio.pendientes(ESCUCHA).join(), "falta responder");
        assertEquals(0, servicio.pendientes(OTRA_ESCUCHA).join(), "ya lo lleva otra persona");
        assertEquals(codigo, servicio.bandeja(ESCUCHA, Filtro.POR_ATENDER, 1).join().elementos().getFirst().codigo());

        servicio.soltar(ESCUCHA, codigo).join();
        assertEquals(1, servicio.pendientes(OTRA_ESCUCHA).join(), "volvió a la bandeja");
        responder(OTRA_ESCUCHA, codigo, "respuesta");
        assertEquals(0, servicio.pendientes(OTRA_ESCUCHA).join());
        assertEquals(0, servicio.pendientes(ESCUCHA).join());
    }

    @Test
    void loUrgenteSalePrimero() {
        String uno = crear(ANA, "uno");
        String dos = servicio.crear(BETO, null, "animo", TipoAyuda.CONSEJO, true, TextoPrivado.de("dos")).join().codigo();
        List<ResumenCaso> lista = servicio.bandeja(ESCUCHA, Filtro.TODOS, 1).join().elementos();
        assertEquals(List.of(dos, uno), lista.stream().map(ResumenCaso::codigo).toList());
        assertTrue(lista.getFirst().pronto());
    }

    @Test
    void quienEscribioDiceSiLeAyudoYPuedeCerrar() {
        String codigo = crear(ANA, "hola");
        assertFalse(servicio.valorar(ANA, codigo, true).join(), "aún no hay respuesta");
        responder(ESCUCHA, codigo, "respuesta");
        assertTrue(servicio.abrirPropio(ANA, codigo).join().orElseThrow().sePuedeValorar());
        assertFalse(servicio.valorar(BETO, codigo, true).join(), "no es suyo");
        assertTrue(servicio.valorar(ANA, codigo, true).join());
        assertFalse(servicio.abrirPropio(ANA, codigo).join().orElseThrow().sePuedeValorar());
        assertEquals(Valoracion.AYUDO, servicio.abrir(ESCUCHA, codigo).join().orElseThrow().valoracion());
        assertEquals(1, servicio.estadisticas().join().ayudo());

        assertFalse(servicio.cerrarPropio(BETO, codigo).join());
        assertTrue(servicio.cerrarPropio(ANA, codigo).join());
        assertFalse(servicio.cerrarPropio(ANA, codigo).join());
        assertEquals(EstadoCaso.CERRADO, estado(ANA, codigo));
        assertEquals(ResultadoEnvio.Estado.NO_DISPONIBLE,
            servicio.seguimiento(ANA, codigo, TextoPrivado.de("x")).join().estado());
    }

    @Test
    void unCasoAbandonadoVuelveALaBandeja() {
        String codigo = crear(ANA, "hola");
        String respondido = crear(BETO, "hola");
        servicio.tomar(ESCUCHA, codigo).join();
        responder(ESCUCHA, respondido, "respuesta");
        alEquipo.clear();
        reloj.avanzar(Duration.ofHours(47));
        assertEquals(0, servicio.liberarAbandonados().join());
        reloj.avanzar(Duration.ofHours(1));
        assertEquals(1, servicio.liberarAbandonados().join(), "el respondido se queda con quien lo lleva");
        assertEquals(List.of(codigo), alEquipo);
        assertEquals(EstadoCaso.NUEVO, estado(ANA, codigo));
        assertEquals(ResultadoAccion.OK, servicio.tomar(OTRA_ESCUCHA, codigo).join());

        limites = new Limites(3, 60, 3, 2, 7, 30, 5, 0, 7);
        reloj.avanzar(Duration.ofDays(5));
        assertEquals(0, servicio.liberarAbandonados().join(), "0 lo desactiva");
    }

    @Test
    void supervisionPuedeDarUnaPausaAQuienRespondio() {
        String codigo = crear(ANA, "hola");
        String tomado = crear(BETO, "hola");
        String suyo = crear(ESCUCHA, "también necesito hablar");
        responder(ESCUCHA, codigo, "respuesta mala");
        servicio.tomar(ESCUCHA, tomado).join();
        servicio.reportar(ANA, codigo, unicaRespuesta(ANA, codigo), "juzga").join();
        long reporte = servicio.reportes(SUPERVISOR, 1).join().elementos().getFirst().id();
        avisados.clear();
        alEquipo.clear();
        assertTrue(servicio.resolver(SUPERVISOR, reporte, Resolucion.PAUSAR).join());

        assertEquals(List.of(ESCUCHA, ANA), avisados);
        assertEquals(List.of(codigo, tomado), alEquipo);
        assertTrue(servicio.pausa(ESCUCHA).join().isPresent());
        assertTrue(servicio.pausa(OTRA_ESCUCHA).join().isEmpty());
        assertTrue(servicio.bandeja(ESCUCHA, Filtro.TODOS, 1).join().elementos().isEmpty());
        assertEquals(ResultadoAccion.NO_EXISTE, servicio.tomar(ESCUCHA, tomado).join());
        assertEquals(EstadoCaso.NUEVO, estado(BETO, tomado));
        assertTrue(servicio.abrirPropio(ESCUCHA, suyo).join().isPresent(), "sigue pudiendo usar el buzón");

        reloj.avanzar(Duration.ofDays(7));
        servicio.purgar().join();
        assertTrue(servicio.pausa(ESCUCHA).join().isEmpty());
        assertEquals(ResultadoAccion.OK, servicio.tomar(ESCUCHA, tomado).join());
    }

    @Test
    void lasPreferenciasSoloSeGuardanSiCambian() {
        assertEquals(Preferencias.INICIALES, servicio.preferencias(ANA).join());
        Preferencias calladas = new Preferencias(true, false, false);
        servicio.guardar(ANA, calladas).join();
        assertEquals(calladas, servicio.preferencias(ANA).join());
        assertEquals(Preferencias.INICIALES, servicio.preferencias(BETO).join());
        servicio.guardar(ANA, Preferencias.INICIALES).join();
        assertEquals(0, base.transaccion(c -> Sql.contar(c, "SELECT COUNT(*) FROM preferencias")).join());
    }

    @Test
    void cuentaSinSenalarANadie() {
        assertNull(servicio.estadisticas().join().primeraRespuesta());
        String codigo = crear(ANA, "hola");
        crear(BETO, "hola");
        reloj.avanzar(Duration.ofMinutes(28));
        responder(ESCUCHA, codigo, "respuesta");
        var totales = servicio.estadisticas().join();
        assertEquals(1, totales.esperando());
        assertEquals(1, totales.respondidos());
        assertEquals(30, totales.primeraRespuesta().toMinutes());
    }

    private String contenidoEnDisco() throws Exception {
        StringBuilder todo = new StringBuilder();
        try (Stream<Path> archivos = Files.list(carpeta)) {
            for (Path archivo : archivos.toList()) {
                todo.append(new String(Files.readAllBytes(archivo), StandardCharsets.ISO_8859_1));
            }
        }
        return todo.toString();
    }
}
