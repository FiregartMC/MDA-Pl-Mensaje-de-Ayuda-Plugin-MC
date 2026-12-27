package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.firegartmc.mdapl.menu.Campo;
import java.nio.file.Path;
import java.time.Duration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Recorre las pantallas como lo haría cada persona. */
class FlujosTest {

    private static final String AVISO = "Este buzón no es para emergencias y puede tardar. En México: Línea de la "
        + "Vida 800 911 2000, gratis, 24 horas. Peligro inmediato: 911";

    @TempDir
    Path carpeta;

    private Escenario e;
    private MenuFalso m;

    @BeforeEach
    void preparar() {
        e = new Escenario(carpeta);
        m = e.menus;
    }

    @AfterEach
    void terminar() {
        e.close();
        assertEquals("", e.consola.toString(), "nada debe fallar ni escribirse en la consola");
    }

    private void abrirCaso(Player escucha, String codigo) {
        e.escucha.panel(escucha);
        e.esperar();
        m.pulsar("Bandeja");
        e.esperar();
        m.pulsar("Filtrar");
        m.pulsar("Todos");
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
    }

    private void responder(Player escucha, String codigo, String texto) {
        abrirCaso(escucha, codigo);
        m.pulsar("Tomar");
        e.esperar();
        m.pulsar("Responder");
        m.rellenar("texto", texto);
        m.si();
        e.esperar();
    }

    @Test
    void elAvisoDeEmergenciaApareceEnCadaPasoDelEnvio() {
        Player ana = e.entra("Ana");
        e.jugador.principal(ana);
        e.esperar();
        assertTrue(m.cuerpo().contains(AVISO), "menú principal");

        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertTrue(m.cuerpo().contains(AVISO), "formulario");
        assertTrue(m.cuerpo().contains("quien administra la base de datos podría identificarte"));
        assertTrue(m.cuerpo().contains("No incluyas datos personales"));

        m.rellenar("texto", "");
        assertTrue(m.cuerpo().contains("Escribe algo"));
        assertTrue(m.cuerpo().contains(AVISO), "formulario con error");

        m.rellenar("texto", "hola");
        assertEquals("¿Enviar este mensaje?", m.titulo());
        assertTrue(m.cuerpo().contains(AVISO), "confirmación");
        assertTrue(m.cuerpo().contains("Apareces como: Anónimo"), "anónimo por defecto");

        m.si();
        e.esperar();
        assertTrue(m.cuerpo().contains(AVISO), "enviado");
    }

    @Test
    void ningunLimiteOcultaLosNumerosDeAyuda() {
        Player ana = e.entra("Ana");
        String codigo = e.escribe(ana, "uno");
        e.reloj.avanzar(Duration.ofSeconds(-30));
        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertTrue(m.cuerpo().contains("Espera"));
        assertTrue(m.cuerpo().contains(AVISO));
        assertTrue(m.botones().contains("Líneas de ayuda por país"));

        Player eva = e.entra("Eva", "buzon.escucha");
        e.servicio.bloquear(eva.getUniqueId(), codigo).join();
        e.jugador.principal(ana);
        e.esperar();
        assertTrue(m.cuerpo().contains(AVISO));
        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertTrue(m.cuerpo().contains("en pausa"));
        assertTrue(m.cuerpo().contains(AVISO));
    }

    @Test
    void siLaBaseDeDatosFallaSeVenLosNumerosDeAyuda() {
        Player ana = e.entra("Ana");
        e.base.transaccion(c -> com.firegartmc.mdapl.datos.Sql.ejecutar(c, "DROP TABLE casos")).join();
        e.jugador.principal(ana);
        e.esperar();
        assertEquals("Algo falló", m.titulo());
        assertTrue(m.cuerpo().contains(AVISO));
        assertTrue(e.consola.toString().contains("Error interno al abrir el menú principal"));
        e.consola.setLength(0);
    }

    @Test
    void editarONoCaberNoPierdeElTexto() {
        Player ana = e.entra("Ana");
        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Escribir un mensaje");
        e.esperar();
        String largo = "a".repeat(1_501);
        m.rellenar("texto", largo, "tema", "familia");
        assertTrue(m.cuerpo().contains("1501"));
        Campo.Texto campo = (Campo.Texto) m.formulario().campos().getLast();
        assertEquals(largo, campo.inicial().leer());

        m.rellenar("texto", "más corto");
        m.no();
        assertEquals("más corto", ((Campo.Texto) m.formulario().campos().getLast()).inicial().leer());
        assertEquals("familia", ((Campo.Opcion) m.formulario().campos().getFirst()).enPosicion(-1));
    }

    @Test
    void avisaSiNoHayNadieDisponible() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertTrue(m.cuerpo().contains("no hay nadie de escucha"));

        e.escucha.panel(eva);
        e.esperar();
        m.pulsar("Marcarme disponible");
        e.esperar();
        assertTrue(m.cuerpo().contains("Estás disponible"));

        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertFalse(m.cuerpo().contains("no hay nadie de escucha"));

        // Al salir deja de contar.
        e.equipo.salio(eva.getUniqueId());
        assertFalse(e.equipo.hayAlguienPara(ana));
    }

    @Test
    void laRespuestaLlegaFirmadaPorElEquipo() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        String codigo = e.escribe(ana, "mi mensaje");
        responder(eva, codigo, "gracias por contarlo");
        assertEquals("Ana: [Buzón] Tienes novedades en tu buzón. Escribe /buzon", e.chat.getLast());

        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Mis mensajes");
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        assertTrue(m.cuerpo().contains("Equipo de escucha\ngracias por contarlo"));
        assertFalse(m.todo().contains("Eva"));
    }

    @Test
    void laVistaPreviaDeLaRespuestaPermiteCorregir() {
        String codigo = e.escribe(e.entra("Ana"), "mi mensaje");
        Player eva = e.entra("Eva", "buzon.escucha");
        abrirCaso(eva, codigo);
        m.pulsar("Tomar");
        e.esperar();
        m.pulsar("Responder");
        assertTrue(m.cuerpo().contains("adulto de confianza"));
        m.rellenar("texto", "borrador");
        assertEquals("Vista previa", m.titulo());
        assertTrue(m.cuerpo().contains("Equipo de escucha\nborrador"));
        assertFalse(m.cuerpo().contains("Eva"));
        m.no();
        assertTrue(m.todo().contains("borrador"));
        assertEquals(1, e.servicio.abrirPropio(e.persona("Ana").getUniqueId(), codigo).join().orElseThrow()
            .mensajes().size(), "aún no se ha enviado nada");
    }

    @Test
    void elEquipoNoVeQuienEscribio() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        String codigo = e.escribe(ana, "mi mensaje");
        abrirCaso(eva, codigo);
        assertTrue(m.cuerpo().contains("De: Anónimo"));
        assertFalse(m.todo().contains("Ana"));
        assertFalse(m.todo().contains(ana.getUniqueId().toString()));

        String firmado = e.escribe(ana, "con mi nombre", "firma", "nombre");
        abrirCaso(eva, firmado);
        assertTrue(m.cuerpo().contains("De: Ana"));
    }

    @Test
    void pasarElCasoAOtraPersona() {
        String codigo = e.escribe(e.entra("Ana"), "mi mensaje");
        Player eva = e.entra("Eva", "buzon.escucha");
        Player leo = e.entra("Leo", "buzon.escucha");
        abrirCaso(eva, codigo);
        m.pulsar("Tomar");
        e.esperar();
        m.pulsar("Pasar");
        assertFalse(m.todo().contains("Ana"), "solo se ofrecen personas del equipo");
        m.pulsar("Leo");
        e.esperar();
        abrirCaso(leo, codigo);
        assertTrue(m.cuerpo().contains("Lo atiende: Tú"));
    }

    @Test
    void seguimientoReporteYSupervision() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha", "buzon.supervisor");
        Player sol = e.entra("Sol", "buzon.supervisor");
        String codigo = e.escribe(ana, "mi mensaje", "firma", "nombre");
        responder(eva, codigo, "respuesta dudosa");

        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Mis mensajes");
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        m.pulsar("Añadir un mensaje (quedan 2)");
        assertTrue(m.cuerpo().contains(AVISO));
        m.rellenar("texto", "algo más");
        assertTrue(m.cuerpo().contains(AVISO));
        m.si();
        e.esperar();
        m.pulsar("Volver");
        e.esperar();
        assertTrue(m.botones().contains("Añadir un mensaje (quedan 1)"));
        m.pulsar("Reportar");
        m.rellenar("motivo", "datos");
        m.si();
        e.esperar();
        assertTrue(m.cuerpo().contains("Reporte enviado"));

        // Quien respondió no ve el reporte aunque también supervise.
        e.supervision.panel(eva);
        e.esperar();
        assertTrue(m.cuerpo().contains("No hay reportes"));

        e.supervision.panel(sol);
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        assertTrue(m.cuerpo().contains("Respuesta reportada\nrespuesta dudosa"));
        assertFalse(m.todo().contains("Ana"), "supervisión no ve el nombre ni en casos firmados");
        assertFalse(m.todo().contains("Eva"));
        m.pulsar("Retirar");
        m.si();
        e.esperar();
        assertTrue(m.cuerpo().contains("Reporte resuelto"));
    }

    @Test
    void borrarElCaso() {
        Player ana = e.entra("Ana");
        String codigo = e.escribe(ana, "mi mensaje");
        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Mis mensajes");
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        m.pulsar("Borrar");
        m.si();
        e.esperar();
        m.pulsar("Volver");
        e.esperar();
        assertTrue(m.cuerpo().contains("Aún no has enviado"));
    }

    @Test
    void sinPermisoNoSeAbreNadaAunqueElMenuSiguieraAbierto() {
        Player ana = e.entra("Ana");
        e.escucha.panel(ana);
        e.supervision.panel(ana);
        e.esperar();
        assertTrue(m.vacio());
        assertEquals(2, e.chat.size());

        String codigo = e.escribe(ana, "mi mensaje");
        Player eva = e.entra("Eva", "buzon.escucha");
        abrirCaso(eva, codigo);
        when(eva.hasPermission("buzon.escucha")).thenReturn(false);
        m.pulsar("Tomar");
        e.esperar();
        assertTrue(e.chat.getLast().startsWith("Eva: No tienes permiso"));
        assertEquals(com.firegartmc.mdapl.modelo.EstadoCaso.LEIDO,
            e.servicio.abrirPropio(ana.getUniqueId(), codigo).join().orElseThrow().resumen().estado());
    }

    @Test
    void alJugadorDesconectadoSeLeAvisaAlEntrar() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        String codigo = e.escribe(ana, "CANARIO");
        e.conectados.remove(ana);
        responder(eva, codigo, "RESPUESTA-CANARIO");
        assertTrue(e.chat.isEmpty(), "no está conectado");

        e.conectados.add(ana);
        e.avisos.alEntrar(e.servicio, ana.getUniqueId());
        e.esperar();
        assertEquals(java.util.List.of("Ana: [Buzón] Tienes novedades en tu buzón. Escribe /buzon"), e.chat);
    }

    @Test
    void siElServidorRegistraLosDialogosNoSePuedeEscribir() {
        m.seguro = false;
        Player ana = e.entra("Ana");
        e.jugador.principal(ana);
        e.esperar();
        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertTrue(m.cuerpo().contains("no se puede escribir"));
        assertTrue(m.cuerpo().contains(AVISO));
    }

    @Test
    void lasLineasDeAyudaPorPais() {
        Player ana = e.entra("Ana");
        e.jugador.lineas(ana);
        for (String pais : new String[] {"México", "Ecuador", "Cuba", "Perú", "Chile", "Venezuela", "Colombia"}) {
            assertTrue(m.botones().contains(pais), pais);
        }
        m.pulsar("Chile");
        assertTrue(m.cuerpo().contains("*4141"));
    }

    @Test
    void elFormatoEscritoPorUnJugadorNoSeInterpreta() {
        Player ana = e.entra("Ana");
        String codigo = e.escribe(ana, "<red>hola</red> §cchao <click:run_command:/op Ana>clic");
        abrirCaso(e.entra("Eva", "buzon.escucha"), codigo);
        assertTrue(m.cuerpo().contains("<red>hola</red> cchao <click:run_command:/op Ana>clic"));
    }
}
