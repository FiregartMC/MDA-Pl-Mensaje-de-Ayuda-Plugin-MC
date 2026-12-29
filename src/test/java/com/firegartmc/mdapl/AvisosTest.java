package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.firegartmc.mdapl.modelo.Preferencias;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A quién se avisa, de qué y cuándo. */
class AvisosTest {

    private static final String NUEVO = "Buzón » Hay un mensaje nuevo por atender. En espera: ";
    private static final String SONIDO = "minecraft:block.note_block.chime";

    @TempDir
    Path carpeta;

    private Escenario e;
    private Player ana;
    private Player eva;

    @BeforeEach
    void preparar() {
        e = new Escenario(carpeta);
        // Que la espera al azar nunca sea cero, para poder comprobar que existe.
        e.config.set("avisos.retraso-segundos", 600);
        ana = e.entra("Ana");
        eva = e.entra("Eva", "buzon.escucha");
    }

    @AfterEach
    void terminar() {
        e.close();
        assertEquals("", e.consola.toString());
    }

    private String crear(Player autor) {
        String codigo = e.servicio.crear(autor.getUniqueId(), null, "animo", TipoAyuda.CONSEJO, false,
            TextoPrivado.de("CANARIO")).join().codigo();
        e.reloj.avanzar(Duration.ofSeconds(61));
        e.esperar();
        return codigo;
    }

    @Test
    void quienEscuchaSeEnteraDeUnMensajeNuevoAunqueEsteAusente() {
        e.entra("Beto");
        crear(ana);
        assertTrue(e.chat.isEmpty(), "no al instante: delataría quién acaba de escribir");
        e.pasaUnRato();
        assertEquals(List.of("Eva: " + NUEVO + "1. Escribe /buzon escucha"), e.chat);
        assertEquals(List.of("Eva: Mensaje nuevo por atender · /buzon escucha"), e.barra);
        assertEquals(List.of("Eva: " + SONIDO), e.sonidos);
        e.pasaUnRato();
        assertEquals(1, e.chat.size(), "una sola vez");
    }

    @Test
    void variosMensajesSeguidosSonUnSoloAviso() {
        crear(ana);
        crear(e.entra("Beto"));
        e.pasaUnRato();
        assertEquals(List.of("Eva: " + NUEVO + "2. Escribe /buzon escucha"), e.chat);
    }

    @Test
    void noSeAvisaDeLoPropioNiDeLoQueYaLlevaOtraPersona() {
        Player leo = e.entra("Leo", "buzon.escucha");
        String codigo = crear(eva);
        e.pasaUnRato();
        assertEquals(1, e.chat.size());
        assertTrue(e.chat.getFirst().startsWith("Leo: "), "a quien lo escribió no");

        UUID deLeo = leo.getUniqueId();
        e.servicio.tomar(deLeo, codigo).join();
        e.servicio.responder(deLeo, codigo, TextoPrivado.de("CANARIO")).join();
        e.esperar();
        Player sol = e.entra("Sol", "buzon.escucha");
        e.chat.clear();
        e.servicio.seguimiento(eva.getUniqueId(), codigo, TextoPrivado.de("CANARIO")).join();
        e.esperar();
        e.pasaUnRato();
        assertEquals(List.of("Leo: " + NUEVO + "1. Escribe /buzon escucha"), e.chat, "solo a quien lo lleva");
        assertTrue(sol.isConnected());
    }

    @Test
    void siAlguienLoAtendioAntesNoSeAvisa() {
        Player leo = e.entra("Leo", "buzon.escucha");
        String codigo = crear(ana);
        e.servicio.tomar(leo.getUniqueId(), codigo).join();
        e.servicio.responder(leo.getUniqueId(), codigo, TextoPrivado.de("x")).join();
        e.esperar();
        e.chat.clear();
        e.pasaUnRato();
        assertTrue(e.chat.isEmpty(), e.chat.toString());
    }

    @Test
    void alEntrarSeCuentaLoQueEspera() {
        crear(ana);
        Player leo = e.entra("Leo", "buzon.escucha", "buzon.supervisor");
        e.pasaUnRato();
        e.chat.clear();
        e.sonidos.clear();
        e.avisos.alEntrar(leo.getUniqueId());
        e.esperar();
        assertEquals(List.of("Leo: Buzón » Mensajes por atender: 1. Escribe /buzon escucha"), e.chat);
        assertTrue(e.sonidos.isEmpty());

        e.chat.clear();
        e.avisos.recordarEquipo();
        e.esperar();
        assertEquals(2, e.chat.size(), "Eva y Leo");
    }

    @Test
    void aQuienLePasanUnCasoSeEnteraSalvoQueLoHayaEscrito() {
        Player leo = e.entra("Leo", "buzon.escucha");
        String codigo = crear(ana);
        String deLeo = crear(leo);
        e.pasaUnRato();
        e.chat.clear();
        for (String caso : List.of(codigo, deLeo)) {
            e.servicio.tomar(eva.getUniqueId(), caso).join();
            e.servicio.pasar(eva.getUniqueId(), caso, leo.getUniqueId()).join();
        }
        e.esperar();
        e.pasaUnRato();
        assertEquals(List.of("Leo: Buzón » Alguien del equipo te pasó un caso. Escribe /buzon escucha"), e.chat);
    }

    @Test
    void supervisionSeEnteraDeUnReporteYQuienRespondioNo() {
        e.entra("Sol", "buzon.supervisor");
        Player leo = e.entra("Leo", "buzon.escucha", "buzon.supervisor");
        String codigo = crear(ana);
        e.servicio.tomar(leo.getUniqueId(), codigo).join();
        e.servicio.responder(leo.getUniqueId(), codigo, TextoPrivado.de("x")).join();
        long respuesta = e.servicio.abrirPropio(ana.getUniqueId(), codigo).join().orElseThrow().mensajes().getLast().id();
        e.pasaUnRato();
        e.chat.clear();
        e.servicio.reportar(ana.getUniqueId(), codigo, respuesta, "juzga").join();
        e.esperar();
        assertTrue(e.chat.isEmpty());
        e.pasaUnRato();
        assertEquals(List.of("Sol: Buzón » Reportes por revisar: 1. Escribe /buzon supervision"), e.chat);
    }

    @Test
    void cadaPersonaEligeQueAvisosRecibe() {
        e.servicio.guardar(eva.getUniqueId(), new Preferencias(true, false, true)).join();
        crear(ana);
        e.pasaUnRato();
        assertTrue(e.chat.isEmpty(), "sin avisos del equipo");

        e.servicio.guardar(eva.getUniqueId(), new Preferencias(true, true, false)).join();
        crear(ana);
        e.pasaUnRato();
        assertEquals(1, e.chat.size());
        assertTrue(e.sonidos.isEmpty(), "sin sonido");
    }

    @Test
    void lasPreferenciasSeCambianEnElMenu() {
        e.jugador.ajustes(eva);
        e.esperar();
        assertTrue(e.menus.todo().contains("Mensajes y reportes por atender"));
        e.menus.rellenar("sonido", "false");
        e.esperar();
        assertTrue(e.menus.cuerpo().contains("guardado"));
        assertEquals(new Preferencias(true, true, false), e.servicio.preferencias(eva.getUniqueId()).join());

        e.jugador.ajustes(ana);
        e.esperar();
        assertFalse(e.menus.todo().contains("por atender"), "solo para el equipo");
    }

    @Test
    void losAjustesDelServidorMandan() {
        e.config.set("avisos.solo-disponibles", true);
        crear(ana);
        e.pasaUnRato();
        assertTrue(e.chat.isEmpty(), "está ausente");

        e.equipo.marcar(eva, true);
        e.config.set("avisos.barra-de-accion", false);
        e.config.set("avisos.sonido", "esto no es un sonido");
        crear(ana);
        e.pasaUnRato();
        assertEquals(1, e.chat.size());
        assertTrue(e.barra.isEmpty());
        assertTrue(e.sonidos.isEmpty());

        e.config.set("avisos.mensaje-nuevo", false);
        crear(ana);
        e.pasaUnRato();
        assertEquals(1, e.chat.size());
    }
}
