package com.firegartmc.mdapl.menu.bedrock;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuPlataforma;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.Parrafo;
import com.firegartmc.mdapl.menu.Respuestas;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.form.util.FormBuilder;
import org.geysermc.cumulus.response.CustomFormResponse;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

/**
 * Menús para Bedrock Edition con los formularios de Cumulus.
 *
 * <p>Se usa siempre la variante de {@code closedOrInvalidResultHandler} que recibe el resultado: en
 * Cumulus 1.1.2 la que no recibe nada no se ejecuta cuando la respuesta es inválida.
 *
 * <p>Solo se carga si Floodgate está instalado; fuera de este paquete nada menciona sus clases.
 */
public final class BedrockMenuService implements MenuPlataforma {

    private static final LegacyComponentSerializer CON_COLOR = LegacyComponentSerializer.legacySection();
    private static final PlainTextComponentSerializer SIN_COLOR = PlainTextComponentSerializer.plainText();

    private final FloodgateApi floodgate;
    private final Hilo hilo;
    private final RegistroSeguro registro;
    private final Consumer<Player> alFallar;

    public BedrockMenuService(FloodgateApi floodgate, Hilo hilo, RegistroSeguro registro, Consumer<Player> alFallar) {
        this.floodgate = floodgate;
        this.hilo = hilo;
        this.registro = registro;
        this.alFallar = alFallar;
    }

    /** Punto de entrada que evita nombrar FloodgateApi desde la clase principal. */
    public static MenuPlataforma crear(Hilo hilo, RegistroSeguro registro, Consumer<Player> alFallar) {
        return new BedrockMenuService(FloodgateApi.getInstance(), hilo, registro, alFallar);
    }

    @Override
    public boolean admite(Player jugador) {
        return floodgate.isFloodgatePlayer(jugador.getUniqueId());
    }

    /** Floodgate no registra las respuestas de los formularios. */
    @Override
    public boolean escrituraSegura(Player jugador) {
        return true;
    }

    /** En Bedrock un formulario se cierra solo al pulsar cualquier botón. */
    @Override
    public void cerrar(Player jugador) {
    }

    /** Floodgate descarta los formularios pendientes cuando el jugador se va. */
    @Override
    public void olvidar(UUID jugador) {
    }

    @Override
    public void menu(Player jugador, MenuView vista) {
        SimpleForm.Builder formulario = SimpleForm.builder()
            .title(simple(vista.titulo()))
            .content(cuerpo(vista.cuerpo()));
        for (MenuView.Boton boton : vista.botones()) {
            String imagen = boton.icono().bedrock();
            if (imagen.isEmpty()) {
                formulario.button(etiqueta(boton));
            } else {
                formulario.button(etiqueta(boton), FormImage.Type.PATH, imagen);
            }
        }
        formulario.validResultHandler(respuesta -> responder(jugador,
            () -> vista.botones().get(respuesta.clickedButtonId()).accion().run()));
        enviar(jugador, formulario);
    }

    @Override
    public void confirmar(Player jugador, ConfirmView vista) {
        enviar(jugador, ModalForm.builder()
            .title(simple(vista.titulo()))
            .content(cuerpo(vista.cuerpo()))
            .button1(simple(vista.si()))
            .button2(simple(vista.no()))
            .validResultHandler(respuesta -> responder(jugador,
                respuesta.clickedFirst() ? vista.alAceptar() : vista.alRechazar()))
            // Cerrar con la X equivale a "no", para volver al borrador en vez de perderlo.
            .closedOrInvalidResultHandler(resultado -> responder(jugador, vista.alRechazar())));
    }

    @Override
    public void formulario(Player jugador, FormView vista) {
        CustomForm.Builder formulario = CustomForm.builder().title(simple(vista.titulo()));
        for (Parrafo parrafo : vista.cuerpo()) {
            formulario.label(CON_COLOR.serialize(parrafo.texto()) + "\n");
        }
        for (Campo campo : vista.campos()) {
            switch (campo) {
                // En Bedrock el cuadro es de un solo renglón: los saltos de un borrador se cambian por espacios.
                case Campo.Texto t -> formulario.input(simple(t.etiqueta()), simple(t.pista()),
                    t.inicial().leer().replace('\n', ' '));
                case Campo.Interruptor i -> formulario.toggle(simple(i.etiqueta()), i.inicial());
                case Campo.Opcion o -> formulario.dropdown(simple(o.etiqueta()),
                    o.valores().stream().map(valor -> simple(valor.etiqueta())).toList(), o.inicial());
            }
        }
        formulario.validResultHandler(respuesta -> responder(jugador,
            () -> vista.alEnviar().accept(leer(vista.campos(), respuesta))));
        formulario.closedOrInvalidResultHandler(resultado -> responder(jugador, vista.alCancelar()));
        enviar(jugador, formulario);
    }

    private void enviar(Player jugador, FormBuilder<?, ?, ?> formulario) {
        boolean[] enviado = {false};
        registro.proteger("mostrar un formulario",
            () -> enviado[0] = floodgate.sendForm(jugador.getUniqueId(), formulario));
        if (!enviado[0]) {
            alFallar.accept(jugador);
        }
    }

    /** Las respuestas pueden llegar en otro hilo, y también cuando el jugador ya se fue. */
    private void responder(Player jugador, Runnable accion) {
        hilo.principal("usar un formulario", () -> {
            if (!jugador.isConnected()) {
                return;
            }
            if (!registro.proteger("usar un formulario", accion)) {
                alFallar.accept(jugador);
            }
        });
    }

    private static Respuestas leer(List<Campo> campos, CustomFormResponse respuesta) {
        Respuestas leidas = new Respuestas();
        respuesta.reset();
        for (Campo campo : campos) {
            // next() salta los párrafos, que no tienen respuesta.
            Object valor = respuesta.next();
            switch (campo) {
                case Campo.Texto t -> leidas.conTexto(t.clave(), valor instanceof String texto ? texto : "");
                case Campo.Interruptor i -> leidas.conInterruptor(i.clave(), Boolean.TRUE.equals(valor));
                case Campo.Opcion o -> leidas.conOpcion(o.clave(),
                    o.enPosicion(valor instanceof Number posicion ? posicion.intValue() : -1));
            }
        }
        return leidas;
    }

    /** El nombre en negrita y, debajo, la explicación. Los colores del menú no se leen sobre un botón claro. */
    private static String etiqueta(MenuView.Boton boton) {
        return boton.detalle() == null ? simple(boton.etiqueta())
            : "§l" + simple(boton.etiqueta()) + "§r\n§8" + simple(boton.detalle());
    }

    private static String cuerpo(List<Parrafo> parrafos) {
        return parrafos.stream().map(parrafo -> CON_COLOR.serialize(parrafo.texto())).collect(Collectors.joining("§r\n\n"));
    }

    private static String simple(Component texto) {
        return SIN_COLOR.serialize(texto);
    }
}
