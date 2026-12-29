package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.Icono;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.Parrafo;
import com.firegartmc.mdapl.menu.bedrock.BedrockMenuService;
import com.firegartmc.mdapl.util.RegistroSeguro;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.form.impl.FormDefinitions;
import org.geysermc.cumulus.form.util.FormBuilder;
import org.geysermc.floodgate.api.FloodgateApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Usa los formularios reales de Cumulus con las respuestas que enviaría un cliente de Bedrock. */
class BedrockMenuServiceTest {

    private final FloodgateApi floodgate = mock(FloodgateApi.class);
    private final Player jugador = mock(Player.class);
    private final List<String> hechos = new ArrayList<>();
    private final List<Player> fallos = new ArrayList<>();
    private BedrockMenuService menus;
    private Form enviado;

    @BeforeEach
    void preparar() {
        RegistroSeguro registro = new RegistroSeguro(Logger.getAnonymousLogger());
        when(jugador.getUniqueId()).thenReturn(UUID.randomUUID());
        when(jugador.isConnected()).thenReturn(true);
        when(floodgate.sendForm(any(UUID.class), any(FormBuilder.class))).thenAnswer(llamada -> {
            enviado = llamada.<FormBuilder<?, ?, ?>>getArgument(1).build();
            return true;
        });
        menus = new BedrockMenuService(floodgate, (operacion, ticks, tarea) -> registro.proteger(operacion, tarea), registro,
            fallos::add);
    }

    private void contesta(String datos) throws Exception {
        FormDefinitions.instance().definitionFor(enviado).handleFormResponse(enviado, datos);
    }

    @Test
    void soloAdmiteJugadoresDeFloodgate() {
        assertFalse(menus.admite(jugador));
        when(floodgate.isFloodgatePlayer(jugador.getUniqueId())).thenReturn(true);
        assertTrue(menus.admite(jugador));
    }

    @Test
    void unMenuEsUnSimpleForm() throws Exception {
        menus.menu(jugador, new MenuView(Component.text("Título"),
            List.of(Parrafo.de(Component.text("uno", NamedTextColor.RED)), Parrafo.de(Component.text("dos"))),
            List.of(new MenuView.Boton(Icono.NINGUNO, Component.text("A", NamedTextColor.RED), null,
                    () -> hechos.add("A")),
                new MenuView.Boton(new Icono("✉", "paper", "textures/items/paper"), Component.text("B"),
                    Component.text("detalle"), () -> hechos.add("B"))), 1));
        SimpleForm formulario = (SimpleForm) enviado;
        assertEquals("§cuno§r\n\ndos", formulario.content());
        assertEquals("A", formulario.buttons().getFirst().text());
        assertNull(formulario.buttons().getFirst().image());
        assertEquals("§lB§r\n§8detalle", formulario.buttons().getLast().text());
        assertEquals("textures/items/paper", formulario.buttons().getLast().image().data());
        contesta("1");
        assertEquals(List.of("B"), hechos);
        contesta("");
        contesta("99");
        assertEquals(List.of("B"), hechos, "cerrar o responder mal no hace nada");
    }

    @Test
    void unaPreguntaEsUnModalForm() throws Exception {
        menus.confirmar(jugador, new ConfirmView(Component.text("¿?"), List.of(), Component.text("sí"),
            Component.text("no"), () -> hechos.add("sí"), () -> hechos.add("no")));
        assertEquals("sí", ((ModalForm) enviado).button1());
        contesta("true");
        contesta("false");
        contesta("");
        assertEquals(List.of("sí", "no", "no"), hechos);
    }

    @Test
    void unFormularioEsUnCustomForm() throws Exception {
        List<Campo.Valor> valores = List.of(new Campo.Valor("x", Component.text("X")),
            new Campo.Valor("y", Component.text("Y")));
        menus.formulario(jugador, new FormView(Component.text("F"),
            List.of(Parrafo.de(Component.text("párrafo 1")), Parrafo.de(Component.text("párrafo 2"))),
            List.of(new Campo.Interruptor("si", Component.text("i"), true),
                new Campo.Opcion("opcion", Component.text("o"), valores, 0),
                new Campo.Texto("texto", Component.text("t"), Component.empty(), TextoPrivado.de("a\nb"), 10)),
            Component.text("enviar"), Component.text("cancelar"),
            respuestas -> hechos.add(respuestas.encendido("si") + "|" + respuestas.opcion("opcion") + "|" + respuestas.texto("texto").leer()),
            () -> hechos.add("cancelado")));
        assertEquals(5, ((CustomForm) enviado).content().size());
        contesta("[null,null,true,1,\"hola\"]");
        contesta("[null,null,false,57,\"hola\"]");
        contesta("[\"mal\"]");
        contesta("");
        assertEquals(List.of("true|y|hola", "false|x|hola", "cancelado", "cancelado"), hechos);
    }

    @Test
    void siElJugadorSeFueNoSeHaceNada() throws Exception {
        menus.confirmar(jugador, new ConfirmView(Component.empty(), List.of(), Component.empty(), Component.empty(),
            () -> hechos.add("sí"), () -> hechos.add("no")));
        when(jugador.isConnected()).thenReturn(false);
        contesta("true");
        assertTrue(hechos.isEmpty());
    }

    @Test
    void unFalloSeAvisaSinLanzarse() throws Exception {
        menus.confirmar(jugador, new ConfirmView(Component.empty(), List.of(), Component.empty(), Component.empty(),
            () -> {
                throw new IllegalStateException("texto privado");
            }, () -> { }));
        contesta("true");
        assertEquals(List.of(jugador), fallos);

        when(floodgate.sendForm(any(UUID.class), any(FormBuilder.class))).thenReturn(false);
        menus.menu(jugador, new MenuView(Component.empty(), List.of(), List.of(), 1));
        assertEquals(2, fallos.size());
    }
}
