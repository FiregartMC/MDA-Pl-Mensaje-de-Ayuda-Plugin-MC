package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.java.JavaMenuService;
import com.firegartmc.mdapl.util.RegistroSeguro;
import com.firegartmc.mdapl.util.TextoPrivado;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.data.dialog.DialogInstancesProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/**
 * Comprueba qué hace el plugin con lo que responde un diálogo de Java.
 *
 * <p>Fuera de un servidor no se pueden construir diálogos reales, así que esa parte se simula.
 */
class JavaMenuServiceTest {

    private static final Pattern DATOS = Pattern.compile("mdapl_clave:\"([^\"]+)\",mdapl_boton:\"(\\d+)\"");

    private final List<AutoCloseable> simulados = new ArrayList<>();
    /** Lo que lleva cada botón, en el orden en que se crearon. */
    private final List<String> botones = new ArrayList<>();
    private final List<String> hechos = new ArrayList<>();
    private final List<Player> fallos = new ArrayList<>();
    private final Player jugador = jugador();
    private boolean registraDialogos;
    private JavaMenuService menus;

    @BeforeEach
    void simularServidor() {
        RegistryAccess registros = mock(RegistryAccess.class, llamada ->
            llamada.getMethod().getReturnType() == Registry.class ? mock(Registry.class) : null);
        MockedStatic<RegistryAccess> accesos = mockStatic(RegistryAccess.class);
        simulados.add(accesos);
        accesos.when(RegistryAccess::registryAccess).thenReturn(registros);

        DialogInstancesProvider piezas = mock(DialogInstancesProvider.class, llamada -> {
            if (llamada.getMethod().getName().equals("customClick")) {
                botones.add(llamada.<BinaryTagHolder>getArgument(1).string());
            }
            Class<?> tipo = llamada.getMethod().getReturnType();
            return tipo.getSimpleName().equals("Builder") ? mock(tipo, RETURNS_SELF) : null;
        });
        MockedStatic<DialogInstancesProvider> proveedor = mockStatic(DialogInstancesProvider.class);
        simulados.add(proveedor);
        proveedor.when(DialogInstancesProvider::instance).thenReturn(piezas);

        // Dialog.create devuelve null; al jugador simulado le da igual.
        simulados.add(mockStatic(Dialog.class));

        menus = new JavaMenuService(new RegistroSeguro(Logger.getAnonymousLogger()), () -> Component.text("Cerrar"),
            () -> registraDialogos, fallos::add);
    }

    @AfterEach
    void terminar() throws Exception {
        for (AutoCloseable simulado : simulados) {
            simulado.close();
        }
    }

    private static Player jugador() {
        Player persona = mock(Player.class);
        when(persona.getUniqueId()).thenReturn(UUID.randomUUID());
        return persona;
    }

    private void abrirMenu() {
        botones.clear();
        menus.menu(jugador, new MenuView(Component.text("Título"), List.of(Component.text("cuerpo")),
            List.of(new MenuView.Boton(Component.text("A"), () -> hechos.add("A")),
                new MenuView.Boton(Component.text("B"), () -> hechos.add("B"))), 1));
        assertEquals(2, botones.size());
    }

    private void pulsar(Player quien, String datos, Map<String, String> campos) {
        Matcher partes = DATOS.matcher(datos);
        assertTrue(partes.find(), datos);
        enviar(quien, Key.key("mdapl", "menu"), partes.group(1), partes.group(2), campos);
    }

    private void enviar(Player quien, Key id, String clave, String boton, Map<String, String> campos) {
        DialogResponseView respuesta = mock(DialogResponseView.class);
        when(respuesta.getText(any())).thenAnswer(llamada -> campos.get(llamada.<String>getArgument(0)));
        when(respuesta.getText("mdapl_clave")).thenReturn(clave);
        when(respuesta.getText("mdapl_boton")).thenReturn(boton);
        PlayerGameConnection conexion = mock(PlayerGameConnection.class);
        when(conexion.getPlayer()).thenReturn(quien);
        PlayerCustomClickEvent evento = mock(PlayerCustomClickEvent.class);
        when(evento.getIdentifier()).thenReturn(id);
        when(evento.getCommonConnection()).thenReturn(conexion);
        when(evento.getDialogResponseView()).thenReturn(respuesta);
        menus.alPulsar(evento);
    }

    @Test
    void cadaBotonHaceLoSuyoYSoloUnaVez() {
        abrirMenu();
        String segundo = botones.get(1);
        pulsar(jugador, segundo, Map.of());
        assertEquals(List.of("B"), hechos);
        pulsar(jugador, segundo, Map.of());
        assertEquals(List.of("B"), hechos, "la clave solo sirve una vez");
    }

    @Test
    void unDialogoAnteriorDejaDeServir() {
        abrirMenu();
        String viejo = botones.getFirst();
        abrirMenu();
        pulsar(jugador, viejo, Map.of());
        assertTrue(hechos.isEmpty());
        pulsar(jugador, botones.getFirst(), Map.of());
        assertEquals(List.of("A"), hechos);
    }

    @Test
    void ignoraClavesInventadasYAOtrosJugadores() {
        abrirMenu();
        enviar(jugador, Key.key("mdapl", "menu"), "inventada", "0", Map.of());
        enviar(jugador, Key.key("mdapl", "menu"), null, null, Map.of());
        pulsar(jugador(), botones.getFirst(), Map.of());
        enviar(jugador, Key.key("otro", "plugin"), "x", "0", Map.of());
        assertTrue(hechos.isEmpty());
        assertTrue(fallos.isEmpty());

        menus.olvidar(jugador.getUniqueId());
        pulsar(jugador, botones.getFirst(), Map.of());
        assertTrue(hechos.isEmpty(), "al salir se olvida el diálogo");
    }

    @Test
    void unBotonInexistenteNoRompeNada() {
        abrirMenu();
        Matcher partes = DATOS.matcher(botones.getFirst());
        assertTrue(partes.find());
        enviar(jugador, Key.key("mdapl", "menu"), partes.group(1), "99", Map.of());
        assertTrue(hechos.isEmpty());
        assertEquals(List.of(jugador), fallos);
    }

    @Test
    void confirmarTieneSiYNo() {
        ConfirmView vista = new ConfirmView(Component.text("¿?"), List.of(), Component.text("sí"),
            Component.text("no"), () -> hechos.add("sí"), () -> hechos.add("no"));
        menus.confirmar(jugador, vista);
        pulsar(jugador, botones.get(0), Map.of());
        menus.confirmar(jugador, vista);
        pulsar(jugador, botones.get(3), Map.of());
        assertEquals(List.of("sí", "no"), hechos);
    }

    @Test
    void leeLosCamposYCorrigeOpcionesInventadas() {
        List<Campo.Valor> valores = List.of(new Campo.Valor("x", Component.text("X")),
            new Campo.Valor("y", Component.text("Y")));
        FormView vista = new FormView(Component.text("F"), List.of(),
            List.of(new Campo.Opcion("opcion", Component.text("o"), valores, 0),
                new Campo.Texto("texto", Component.text("t"), Component.empty(), TextoPrivado.VACIO, 10)),
            Component.text("enviar"), Component.text("cancelar"),
            respuestas -> hechos.add(respuestas.opcion("opcion") + "|" + respuestas.texto("texto").leer()),
            () -> hechos.add("cancelado"));
        menus.formulario(jugador, vista);
        pulsar(jugador, botones.get(0), Map.of("opcion", "y", "texto", "hola\nmundo"));
        menus.formulario(jugador, vista);
        pulsar(jugador, botones.get(2), Map.of("opcion", "inventada"));
        menus.formulario(jugador, vista);
        pulsar(jugador, botones.get(5), Map.of("texto", "no se envía"));
        assertEquals(List.of("y|hola\nmundo", "x|", "cancelado"), hechos);
    }

    @Test
    void sabeSiElServidorEscribeLosDialogosEnSuRegistro() {
        assertTrue(menus.escrituraSegura(jugador));
        registraDialogos = true;
        assertFalse(menus.escrituraSegura(jugador));
    }
}
