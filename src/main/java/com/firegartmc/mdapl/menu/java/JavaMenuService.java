package com.firegartmc.mdapl.menu.java;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.Icono;
import com.firegartmc.mdapl.menu.MenuPlataforma;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.Parrafo;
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
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

/**
 * Menús para Java Edition con la Dialog API de Paper.
 *
 * <p>Esa API está marcada como experimental en Paper 26.1. Desde 26.2 ya no, pero la construcción de
 * diálogos sigue marcada como dependiente de la versión de Minecraft, así que podría cambiar en una
 * versión futura. Todo su uso está en esta clase.
 *
 * <p>Cada diálogo lleva una clave al azar que solo sirve una vez y para el último diálogo que se
 * mostró a ese jugador, así que un cliente modificado no puede pulsar botones que no ve.
 *
 * <p>Al pulsar un botón el diálogo no se cierra: espera a que el siguiente lo reemplace. Cerrarlo
 * y abrir otro haría parpadear la pantalla y devolvería el ratón al centro en cada paso.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaMenuService implements MenuPlataforma, Listener {

    static final Key PULSACION = Key.key("mdapl", "menu");
    private static final String CAMPO_CLAVE = "mdapl_clave";
    private static final String CAMPO_BOTON = "mdapl_boton";

    private static final int ANCHO_TEXTO = 320;
    private static final int ANCHO_CON_ICONO = 290;
    private static final int ANCHO_CAMPO = 300;
    private static final int ALTO_CAMPO = 100;
    private static final int ANCHO_CERRAR = 150;
    /** Según cuántas columnas haya: una, dos o tres. */
    private static final int[] ANCHO_BOTON = {260, 155, 120};
    private static final int LADO_ICONO = 20;

    /** Si tras este tiempo un botón no llevó a ninguna pantalla, el diálogo se puede dar por perdido. */
    private static final long NANOS_DE_ESPERA = 3_000_000_000L;

    /** Un diálogo abierto y lo que hace cada botón. */
    private record Abierto(String clave, List<Consumer<DialogResponseView>> botones) {
    }

    private final Map<UUID, Abierto> abiertos = new HashMap<>();
    /** Cuándo pulsó cada jugador por última vez un botón que aún no llevó a otra pantalla. */
    private final Map<UUID, Long> esperando = new HashMap<>();
    private final RegistroSeguro registro;
    private final Supplier<Component> textoCerrar;
    private final Function<Icono, ItemStack> objetos;
    private final BooleanSupplier registraDialogos;
    private final Consumer<Player> alFallar;

    /**
     * @param objetos          el objeto que dibuja un icono, o null si no tiene
     * @param registraDialogos si el servidor está escribiendo en su registro lo que envían los diálogos
     * @param alFallar         qué hacer si una pantalla o un botón falla
     */
    public JavaMenuService(RegistroSeguro registro, Supplier<Component> textoCerrar,
                           Function<Icono, ItemStack> objetos, BooleanSupplier registraDialogos,
                           Consumer<Player> alFallar) {
        this.registro = registro;
        this.textoCerrar = textoCerrar;
        this.objetos = objetos;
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
    public void cerrar(Player jugador) {
        olvidar(jugador.getUniqueId());
        jugador.closeDialog();
    }

    @Override
    public void olvidar(UUID jugador) {
        abiertos.remove(jugador);
        esperando.remove(jugador);
    }

    @Override
    public void menu(Player jugador, MenuView vista) {
        mostrar(jugador, abierto -> dialogoMenu(jugador, abierto, vista));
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
            registro.proteger("avisar de un fallo", () -> fallo(jugador));
        }
    }

    private void pulsar(Player jugador, DialogResponseView respuesta) {
        UUID id = jugador.getUniqueId();
        Abierto abierto = abiertos.get(id);
        if (abierto == null && esperando.containsKey(id) && System.nanoTime() - esperando.get(id) > NANOS_DE_ESPERA) {
            // Sigue viendo un diálogo cuyos botones ya no responden: se le quita para que no quede atrapado.
            cerrar(jugador);
            return;
        }
        if (abierto == null || respuesta == null || !abierto.clave.equals(respuesta.getText(CAMPO_CLAVE))) {
            return;
        }
        abiertos.remove(id);
        esperando.put(id, System.nanoTime());
        abierto.botones.get(Integer.parseInt(respuesta.getText(CAMPO_BOTON))).accept(respuesta);
    }

    private void mostrar(Player jugador, Function<Abierto, Dialog> construir) {
        boolean mostrado = registro.proteger("mostrar un diálogo", () -> {
            Abierto abierto = new Abierto(UUID.randomUUID().toString(), new ArrayList<>());
            Dialog dialogo = construir.apply(abierto);
            olvidar(jugador.getUniqueId());
            abiertos.put(jugador.getUniqueId(), abierto);
            jugador.showDialog(dialogo);
        });
        if (!mostrado) {
            fallo(jugador);
        }
    }

    private void fallo(Player jugador) {
        cerrar(jugador);
        alFallar.accept(jugador);
    }

    private Dialog dialogoMenu(Player jugador, Abierto abierto, MenuView vista) {
        int columnas = Math.clamp(vista.columnas(), 1, ANCHO_BOTON.length);
        List<ActionButton> botones = new ArrayList<>();
        for (MenuView.Boton boton : vista.botones()) {
            botones.add(boton(abierto, conSimbolo(boton), boton.detalle(), ANCHO_BOTON[columnas - 1],
                respuesta -> boton.accion().run()));
        }
        // Es también lo que envía la tecla Esc.
        ActionButton cerrar = boton(abierto, textoCerrar.get(), null, ANCHO_CERRAR,
            respuesta -> cerrar(jugador));
        DialogBase base = base(vista.titulo(), vista.cuerpo()).build();
        DialogType tipo = botones.isEmpty() ? DialogType.notice(cerrar)
            : DialogType.multiAction(botones).columns(columnas).exitAction(cerrar).build();
        return Dialog.create(fabrica -> fabrica.empty().base(base).type(tipo));
    }

    private Dialog dialogoConfirmar(Abierto abierto, ConfirmView vista) {
        DialogBase base = base(vista.titulo(), vista.cuerpo()).build();
        DialogType tipo = DialogType.confirmation(
            boton(abierto, vista.si(), null, ANCHO_BOTON[1], respuesta -> vista.alAceptar().run()),
            boton(abierto, vista.no(), null, ANCHO_BOTON[1], respuesta -> vista.alRechazar().run()));
        return Dialog.create(fabrica -> fabrica.empty().base(base).type(tipo));
    }

    private Dialog dialogoFormulario(Abierto abierto, FormView vista) {
        // Con Esc desactivado no se pierde un texto largo por accidente; queda el botón Cancelar.
        DialogBase base = base(vista.titulo(), vista.cuerpo()).canCloseWithEscape(false)
            .inputs(vista.campos().stream().map(JavaMenuService::entrada).toList()).build();
        DialogType tipo = DialogType.confirmation(
            boton(abierto, vista.enviar(), null, ANCHO_BOTON[1],
                respuesta -> vista.alEnviar().accept(leer(vista.campos(), respuesta))),
            boton(abierto, vista.cancelar(), null, ANCHO_BOTON[1], respuesta -> vista.alCancelar().run()));
        return Dialog.create(fabrica -> fabrica.empty().base(base).type(tipo));
    }

    private DialogBase.Builder base(Component titulo, List<Parrafo> cuerpo) {
        return DialogBase.builder(titulo)
            .canCloseWithEscape(true)
            .pause(false)
            .afterAction(DialogBase.DialogAfterAction.NONE)
            .body(cuerpo.stream().map(this::parrafo).toList());
    }

    private DialogBody parrafo(Parrafo parrafo) {
        ItemStack objeto = objetos.apply(parrafo.icono());
        return objeto == null ? DialogBody.plainMessage(parrafo.texto(), ANCHO_TEXTO)
            : DialogBody.item(objeto).description(DialogBody.plainMessage(parrafo.texto(), ANCHO_CON_ICONO))
                .showDecorations(false).showTooltip(false).width(LADO_ICONO).height(LADO_ICONO).build();
    }

    private static Component conSimbolo(MenuView.Boton boton) {
        String simbolo = boton.icono().simbolo();
        return simbolo.isEmpty() ? boton.etiqueta()
            : Component.text().color(boton.etiqueta().color()).content(simbolo + " ").append(boton.etiqueta()).build();
    }

    private static ActionButton boton(Abierto abierto, Component etiqueta, Component detalle, int ancho,
                                      Consumer<DialogResponseView> accion) {
        int numero = abierto.botones.size();
        abierto.botones.add(accion);
        // El cliente devuelve estos dos datos junto con los campos del formulario.
        BinaryTagHolder datos = BinaryTagHolder.binaryTagHolder(
            "{" + CAMPO_CLAVE + ":\"" + abierto.clave + "\"," + CAMPO_BOTON + ":\"" + numero + "\"}");
        return ActionButton.builder(etiqueta).tooltip(detalle).width(ancho)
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
            case Campo.Interruptor i -> DialogInput.bool(i.clave(), i.etiqueta()).initial(i.inicial())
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
            String clave = campo.clave();
            switch (campo) {
                case Campo.Texto t -> leidas.conTexto(clave, respuesta.getText(clave));
                case Campo.Opcion o -> leidas.conOpcion(clave, o.validar(respuesta.getText(clave)));
                case Campo.Interruptor i -> leidas.conInterruptor(clave,
                    Boolean.TRUE.equals(respuesta.getBoolean(clave)));
            }
        }
        return leidas;
    }
}
