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

    static final String AVISO = "Este buzón no es para emergencias y puede tardar. Si tú o alguien corre peligro, "
        + "llama al número de emergencias de tu país o busca a un adulto de confianza.";
    private static final String TEMA = "Cómo me siento";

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
        m.pulsar("Por atender");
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
        m.pulsar("Empezar en blanco");
        m.rellenar("texto", texto);
        m.si();
        e.esperar();
    }

    @Test
    void elAvisoDeEmergenciaSaleAlEntrarYAntesDeEnviar() {
        Player ana = e.entra("Ana");
        e.jugador.principal(ana);
        e.esperar();
        assertTrue(m.cuerpo().contains(AVISO), "menú principal");

        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertEquals(6, m.botones().stream().filter(b -> !b.contains("Volver") && !b.contains("Otro")).count());
        m.pulsar("Familia");
        assertEquals("familia", ((Campo.Opcion) m.formulario().campos().getFirst()).enPosicion(-1), "ya elegido");
        assertTrue(m.cuerpo().contains("quien administra la base de datos podría identificarte"));
        assertTrue(m.cuerpo().contains("No incluyas datos personales"));

        m.rellenar("texto", "");
        assertTrue(m.cuerpo().contains("Escribe algo"));

        m.rellenar("texto", "hola");
        assertEquals("¿Enviar este mensaje?", m.titulo());
        assertTrue(m.cuerpo().contains(AVISO), "confirmación");
        assertTrue(m.cuerpo().contains("Apareces como: Anónimo"), "anónimo por defecto");

        m.si();
        e.esperar();
        assertTrue(m.cuerpo().contains("Gracias por contarlo"));
        assertFalse(m.cuerpo().contains("800 911"), "sin saber el país no se da una línea concreta");
    }

    @Test
    void laLineaDeMexicoSoloSaleAQuienJuegaEnEseIdioma() {
        Player ana = e.entra("Ana");
        when(ana.locale()).thenReturn(java.util.Locale.of("es", "MX"));
        e.jugador.principal(ana);
        e.esperar();
        assertTrue(m.cuerpo().contains("En México: Línea de la Vida 800 911 2000 · Emergencias 911"));
        m.pulsar("Líneas de ayuda");
        assertEquals("México", m.botones().getFirst());

        // Ecuador se ordena primero, pero no tiene renglón de fábrica.
        when(ana.locale()).thenReturn(java.util.Locale.of("es", "EC"));
        m.pulsar("Volver");
        e.esperar();
        assertFalse(m.cuerpo().contains("Emergencias 911"));
        m.pulsar("Líneas de ayuda");
        assertEquals("Ecuador", m.botones().getFirst());

        when(ana.locale()).thenReturn(java.util.Locale.of("es", "MX"));
        e.config.set("emergencia.linea-segun-idioma", false);
        m.pulsar("Volver");
        e.esperar();
        assertFalse(m.cuerpo().contains("Línea de la Vida"));
        assertTrue(m.cuerpo().contains(AVISO), "el aviso general sigue");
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
        assertTrue(m.botones().toString().contains("Líneas de ayuda"));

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
        m.pulsar(TEMA);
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
        assertEquals("Ana: Buzón » Tienes novedades en tu buzón. Escribe /buzon", e.chat.getLast());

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
        m.pulsar("Agradecer y escuchar");
        assertTrue(((Campo.Texto) m.formulario().campos().getLast()).inicial().leer().startsWith("Gracias por confiar"));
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
        m.pulsar("Te quedan 2");
        assertTrue(m.cuerpo().contains("No incluyas datos personales"));
        m.rellenar("texto", "algo más");
        assertTrue(m.cuerpo().contains(AVISO));
        m.si();
        e.esperar();
        m.pulsar("Volver");
        e.esperar();
        assertTrue(m.botones().contains("Añadir un mensaje [Te quedan 1]"));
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
        m.pulsar("Retirar la respuesta");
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
        assertTrue(e.chat.getLast().startsWith("Eva: Buzón » No tienes permiso"));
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
        e.avisos.alEntrar(ana.getUniqueId());
        e.esperar();
        assertEquals(java.util.List.of("Ana: Buzón » Tienes novedades en tu buzón. Escribe /buzon"), e.chat);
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
    void decirSiAyudoYCerrarElCaso() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        String codigo = e.escribe(ana, "mi mensaje");
        responder(eva, codigo, "respuesta");
        e.jugador.misMensajes(ana);
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        m.pulsar("¿Te ayudó?");
        m.pulsar("Sí");
        e.esperar();
        assertTrue(m.cuerpo().contains("Gracias por decirlo"));
        m.pulsar("Volver");
        e.esperar();
        assertFalse(m.botones().toString().contains("¿Te ayudó?"), "solo se pregunta una vez");
        m.pulsar("Cerrar este caso");
        m.si();
        e.esperar();
        assertTrue(m.cuerpo().contains("Caso cerrado"));

        abrirCaso(eva, codigo);
        assertTrue(m.cuerpo().contains("le ayudó"));
        assertTrue(m.cuerpo().contains("Estado: Cerrado"));

        e.escucha.panel(eva);
        e.esperar();
        m.pulsar("Cómo va el buzón");
        e.esperar();
        assertTrue(m.cuerpo().contains("Cerrados: 1"));
        assertTrue(m.cuerpo().contains("Dijeron que les ayudó: 1"));
    }

    @Test
    void loUrgenteSeVeEnLaBandeja() {
        Player eva = e.entra("Eva", "buzon.escucha");
        String codigo = e.escribe(e.entra("Ana"), "mi mensaje", "prisa", "pronto");
        abrirCaso(eva, codigo);
        assertTrue(m.cuerpo().contains("Pidió que lo lean pronto"));
        m.pulsar("Volver");
        e.esperar();
        assertTrue(m.botones().getFirst().contains("Pronto · "));
    }

    @Test
    void loQueSeApagaDesaparece() {
        for (String funcion : e.config.getConfigurationSection("funciones").getKeys(false)) {
            e.config.set("funciones." + funcion, false);
        }
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        e.jugador.principal(ana);
        e.esperar();
        assertFalse(m.botones().toString().contains("respiro"));
        String codigo = e.escribe(ana, "mi mensaje", "firma", "nombre", "prisa", "pronto");
        abrirCaso(eva, codigo);
        assertTrue(m.cuerpo().contains("De: Anónimo"));
        assertFalse(m.cuerpo().contains("pronto"));
        m.pulsar("Tomar");
        e.esperar();
        m.pulsar("Responder");
        m.rellenar("texto", "respuesta");
        m.si();
        e.esperar();
        e.jugador.misMensajes(ana);
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        assertFalse(m.botones().toString().contains("¿Te ayudó?"));
    }

    @Test
    void elHorarioSaleCuandoNoHayNadie() {
        e.config.set("equipo.horario", "de 18:00 a 21:00");
        e.jugador.principal(e.entra("Ana"));
        e.esperar();
        m.pulsar("Escribir un mensaje");
        e.esperar();
        assertTrue(m.cuerpo().contains("Suele haber alguien: de 18:00 a 21:00"));
    }

    @Test
    void laPausaParaRespirarAvanzaYSePuedeCortar() {
        e.config.set("respirar.vueltas", 1);
        Player ana = e.entra("Ana");
        e.jugador.respirar().abrir(ana);
        assertTrue(m.cuerpo().contains("12 segundos"));
        m.si();
        assertTrue(m.vacio(), "sin nada delante");
        for (int i = 0; i < 12; i++) {
            e.pasaUnRato();
        }
        assertEquals(java.util.List.of("Inhala", "Sostén", "Suelta el aire", "Bien hecho"), e.titulos);

        e.titulos.clear();
        e.jugador.respirar().abrir(ana);
        m.si();
        e.jugador.principal(ana);
        e.esperar();
        for (int i = 0; i < 12; i++) {
            e.pasaUnRato();
        }
        assertEquals(java.util.List.of("Inhala"), e.titulos, "abrir el buzón la termina");
    }

    @Test
    void quienEstaEnPausaNoVeCasos() {
        Player ana = e.entra("Ana");
        Player eva = e.entra("Eva", "buzon.escucha");
        Player sol = e.entra("Sol", "buzon.supervisor");
        String codigo = e.escribe(ana, "mi mensaje");
        responder(eva, codigo, "respuesta dudosa");
        e.equipo.marcar(eva, true);
        e.jugador.misMensajes(ana);
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        m.pulsar("Reportar");
        m.rellenar();
        m.si();
        e.esperar();
        e.supervision.panel(sol);
        e.esperar();
        m.pulsar(codigo);
        e.esperar();
        m.pulsar("dar una pausa");
        assertTrue(m.cuerpo().contains("durante 7 días"));
        m.si();
        e.esperar();

        assertTrue(e.chat.toString().contains("Eva: Buzón » Supervisión te apartó"));
        assertFalse(e.equipo.disponible(eva));
        e.escucha.panel(eva);
        e.esperar();
        assertTrue(m.cuerpo().contains("te dio una pausa hasta el"));
        assertEquals(java.util.List.of("Volver"), m.botones());
    }

    @Test
    void elFormatoEscritoPorUnJugadorNoSeInterpreta() {
        Player ana = e.entra("Ana");
        String codigo = e.escribe(ana, "<red>hola</red> §cchao <click:run_command:/op Ana>clic");
        abrirCaso(e.entra("Eva", "buzon.escucha"), codigo);
        assertTrue(m.cuerpo().contains("<red>hola</red> cchao <click:run_command:/op Ana>clic"));
    }
}
