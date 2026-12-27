package com.firegartmc.mdapl.menu.java;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuPlataforma;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.Respuestas;
import com.firegartmc.mdapl.util.RegistroSeguro;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/**
 * Menús para Java Edition con la Dialog API de Paper.
 *
 * <p>Esa API está marcada como experimental en Paper 26.1. Desde 26.2 ya no, pero la construcción de
 * diálogos sigue marcada como dependiente de la versión de Minecraft, así que podría cambiar en una
 * versión futura. Todo su uso está en esta clase.
 *
 * <p>Cada diálogo lleva una clave al azar que solo sirve una vez y para el último diálogo que se
 * mostró a ese jugador, así que un cliente modificado no puede pulsar botones que no ve.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaMenuService implements MenuPlataforma, Listener {

    static final Key PULSACION = Key.key("mdapl", "menu");
    private static final String CAMPO_CLAVE = "mdapl_clave";
    private static final String CAMPO_BOTON = "mdapl_boton";

    private static final int ANCHO_TEXTO = 320;
    private static final int ANCHO_CAMPO = 300;
    private static final int ALTO_CAMPO = 100;
    private static final int ANCHO_BOTON = 200;
    private static final int ANCHO_BOTON_DOBLE = 155;

    /** Un diálogo abierto y lo que hace cada botón. */
    private record Abierto(String clave, List<Consumer<DialogResponseView>> botones) {
    }

    private final Map<UUID, Abierto> abiertos = new HashMap<>();
    private final RegistroSeguro registro;
    private final Supplier<Component> textoCerrar;
    private final BooleanSupplier registraDialogos;
    private final Consumer<Player> alFallar;

    /**
     * @param registraDialogos si el servidor está escribiendo en su registro lo que envían los diálogos
     * @param alFallar         qué hacer si una pantalla o un botón falla
     */
    public JavaMenuService(RegistroSeguro registro, Supplier<Component> textoCerrar,
                           BooleanSupplier registraDialogos, Consumer<Player> alFallar) {
        this.registro = registro;
        this.textoCerrar = textoCerrar;
        this.registraDialogos = registraDialogos;
        this.alFallar = alFallar;
    }

    @Override
    public boolean admite(Player jugador) {
        return true;
    }

    @Override
    public boolean escrituraSegura(Player jugador) {
        return !registraDialogos.getAsBoolean();
    }

    @Override
    public void olvidar(UUID jugador) {
        abiertos.remove(jugador);
    }

    @Override
    public void menu(Player jugador, MenuView vista) {
        mostrar(jugador, abierto -> dialogoMenu(abierto, vista));
    }

    @Override
    public void confirmar(Player jugador, ConfirmView vista) {
        mostrar(jugador, abierto -> dialogoConfirmar(abierto, vista));
    }

    @Override
    public void formulario(Player jugador, FormView vista) {
        mostrar(jugador, abierto -> dialogoFormulario(abierto, vista));
    }

    @EventHandler
    public void alPulsar(PlayerCustomClickEvent evento) {
        if (!PULSACION.equals(evento.getIdentifier())
            || !(evento.getCommonConnection() instanceof PlayerGameConnection conexion)) {
            return;
        }
        Player jugador = conexion.getPlayer();
        if (!registro.proteger("usar un diálogo", () -> pulsar(jugador, evento.getDialogResponseView()))) {
            registro.proteger("avisar de un fallo", () -> alFallar.accept(jugador));
        }
    }

    private void pulsar(Player jugador, DialogResponseView respuesta) {
        Abierto abierto = abiertos.get(jugador.getUniqueId());
        if (abierto == null || respuesta == null || !abierto.clave.equals(respuesta.getText(CAMPO_CLAVE))) {
            return;
        }
        abiertos.remove(jugador.getUniqueId());
        abierto.botones.get(Integer.parseInt(respuesta.getText(CAMPO_BOTON))).accept(respuesta);
    }

    private void mostrar(Player jugador, java.util.function.Function<Abierto, Dialog> construir) {
        boolean mostrado = registro.proteger("mostrar un diálogo", () -> {
            Abierto abierto = new Abierto(UUID.randomUUID().toString(), new ArrayList<>());
            Dialog dialogo = construir.apply(abierto);
            abiertos.put(jugador.getUniqueId(), abierto);
            jugador.showDialog(dialogo);
        });
        if (!mostrado) {
            alFallar.accept(jugador);
        }
    }

    private Dialog dialogoMenu(Abierto abierto, MenuView vista) {
        int ancho = vista.columnas() > 1 ? ANCHO_BOTON_DOBLE : ANCHO_BOTON;
        List<ActionButton> botones = new ArrayList<>();
        for (MenuView.Boton boton : vista.botones()) {
            botones.add(boton(abierto, boton.etiqueta(), ancho, respuesta -> boton.accion().run()));
        }
        // Sin acción: el cliente solo cierra el diálogo.
        ActionButton cerrar = ActionButton.builder(textoCerrar.get()).width(ANCHO_BOTON).build();
        DialogBase base = base(vista.titulo(), vista.cuerpo()).build();
        DialogType tipo = botones.isEmpty() ? DialogType.notice(cerrar)
            : DialogType.multiAction(botones).columns(vista.columnas()).exitAction(cerrar).build();
        return Dialog.create(fabrica -> fabrica.empty().base(base).type(tipo));
    }

    private Dialog dialogoConfirmar(Abierto abierto, ConfirmView vista) {
        DialogBase base = base(vista.titulo(), vista.cuerpo()).build();
        DialogType tipo = DialogType.confirmation(
            boton(abierto, vista.si(), ANCHO_BOTON_DOBLE, respuesta -> vista.alAceptar().run()),
            boton(abierto, vista.no(), ANCHO_BOTON_DOBLE, respuesta -> vista.alRechazar().run()));
        return Dialog.create(fabrica -> fabrica.empty().base(base).type(tipo));
    }

    private Dialog dialogoFormulario(Abierto abierto, FormView vista) {
        // Con Esc desactivado no se pierde un texto largo por accidente; queda el botón Cancelar.
        DialogBase base = base(vista.titulo(), vista.cuerpo()).canCloseWithEscape(false)
            .inputs(vista.campos().stream().map(JavaMenuService::entrada).toList()).build();
        DialogType tipo = DialogType.confirmation(
            boton(abierto, vista.enviar(), ANCHO_BOTON_DOBLE,
                respuesta -> vista.alEnviar().accept(leer(vista.campos(), respuesta))),
            boton(abierto, vista.cancelar(), ANCHO_BOTON_DOBLE, respuesta -> vista.alCancelar().run()));
        return Dialog.create(fabrica -> fabrica.empty().base(base).type(tipo));
    }

    private static DialogBase.Builder base(Component titulo, List<Component> cuerpo) {
        return DialogBase.builder(titulo)
            .canCloseWithEscape(true)
            .pause(false)
            .afterAction(DialogBase.DialogAfterAction.CLOSE)
            .body(cuerpo.stream().map(parrafo -> DialogBody.plainMessage(parrafo, ANCHO_TEXTO)).toList());
    }

    private static ActionButton boton(Abierto abierto, Component etiqueta, int ancho,
                                      Consumer<DialogResponseView> accion) {
        int numero = abierto.botones.size();
        abierto.botones.add(accion);
        // El cliente devuelve estos dos datos junto con los campos del formulario.
        BinaryTagHolder datos = BinaryTagHolder.binaryTagHolder(
            "{" + CAMPO_CLAVE + ":\"" + abierto.clave + "\"," + CAMPO_BOTON + ":\"" + numero + "\"}");
        return ActionButton.builder(etiqueta).width(ancho)
            .action(DialogAction.customClick(PULSACION, datos)).build();
    }

    private static DialogInput entrada(Campo campo) {
        return switch (campo) {
            case Campo.Texto t -> DialogInput.text(t.clave(), t.etiqueta())
                .width(ANCHO_CAMPO)
                .initial(t.inicial().leer())
                .maxLength(Math.max(t.maximo(), t.inicial().longitud()))
                .multiline(TextDialogInput.MultilineOptions.create(null, ALTO_CAMPO))
                .build();
            case Campo.Opcion o -> {
                List<SingleOptionDialogInput.OptionEntry> valores = new ArrayList<>();
                for (int i = 0; i < o.valores().size(); i++) {
                    Campo.Valor valor = o.valores().get(i);
                    valores.add(SingleOptionDialogInput.OptionEntry.create(valor.id(), valor.etiqueta(),
                        i == o.inicial()));
                }
                yield DialogInput.singleOption(o.clave(), o.etiqueta(), valores).width(ANCHO_CAMPO).build();
            }
        };
    }

    private static Respuestas leer(List<Campo> campos, DialogResponseView respuesta) {
        Respuestas leidas = new Respuestas();
        for (Campo campo : campos) {
            String valor = respuesta.getText(campo.clave());
            switch (campo) {
                case Campo.Texto t -> leidas.conTexto(t.clave(), valor);
                case Campo.Opcion o -> leidas.conOpcion(o.clave(), o.validar(valor));
            }
        }
        return leidas;
    }
}
