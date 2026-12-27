package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.modelo.Pagina;
import com.firegartmc.mdapl.servicio.BuzonService;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

/** Base de los flujos de pantallas. */
abstract class Flujo {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    protected final Contexto contexto;

    protected Flujo(Contexto contexto) {
        this.contexto = contexto;
    }

    protected BuzonService servicio() {
        return contexto.servicio();
    }

    protected MenuService menus() {
        return contexto.menus();
    }

    protected Ajustes ajustes() {
        return contexto.ajustes().get();
    }

    protected Textos textos() {
        return contexto.textos().get();
    }

    protected Component texto(String clave, TagResolver... datos) {
        return textos().de(clave, datos);
    }

    /** El aviso con los números de ayuda. Encabeza todo lo que tenga que ver con enviar. */
    protected Component emergencia() {
        return textos().emergencia(ajustes());
    }

    protected Component tema(String clave) {
        String nombre = ajustes().temas().get(clave);
        return nombre == null ? texto("general.tema-desconocido") : Component.text(nombre);
    }

    protected static Component privado(TextoPrivado texto) {
        return Component.text(texto.leer());
    }

    protected static String fecha(LocalDate dia) {
        return FECHA.format(dia);
    }

    protected Boton boton(String clave, Runnable accion) {
        return new Boton(texto(clave), accion);
    }

    /** Un mensaje de la conversación: firma y texto. */
    protected Component burbuja(Component firma, Component contenido) {
        return Component.text().append(firma).append(Component.newline()).append(contenido).build();
    }

    protected Component firmaEquipo(String clave) {
        return texto(clave, dato("firma", texto("general.firma-equipo")));
    }

    /** Añade "página X de Y" y los botones para moverse. */
    protected void paginar(Pagina<?> pagina, List<Component> cuerpo, List<Boton> botones, String textoPagina,
                           IntConsumer ir) {
        if (pagina.total() > 1) {
            cuerpo.add(texto(textoPagina, dato("numero", pagina.numero()), dato("total", pagina.total())));
        }
        if (pagina.hayAnterior()) {
            botones.add(boton("general.anterior", () -> ir.accept(pagina.numero() - 1)));
        }
        if (pagina.haySiguiente()) {
            botones.add(boton("general.siguiente", () -> ir.accept(pagina.numero() + 1)));
        }
    }

    /** Pantalla corta con un botón para seguir. */
    protected void mensaje(Player jugador, Component titulo, List<Component> cuerpo, Runnable volver) {
        menus().menu(jugador, new MenuView(titulo, cuerpo, List.of(boton("general.volver", volver)), 1));
    }

    /**
     * Espera una consulta y sigue en el hilo principal. Si falla, muestra un error que también
     * lleva los números de ayuda.
     */
    protected <T> void esperar(Player jugador, String operacion, CompletableFuture<T> consulta, Consumer<T> seguir) {
        consulta.whenComplete((resultado, error) -> contexto.hilo().principal(operacion, () -> {
            if (!jugador.isConnected()) {
                return;
            }
            if (error != null) {
                contexto.registro().error(operacion, error);
                error(jugador);
            } else if (!contexto.registro().proteger(operacion, () -> seguir.accept(resultado))) {
                error(jugador);
            }
        }));
    }

    private void error(Player jugador) {
        List<Component> cuerpo = new ArrayList<>();
        cuerpo.add(texto("general.error"));
        cuerpo.add(emergencia());
        menus().menu(jugador, new MenuView(texto("general.error-titulo"), cuerpo, List.of(), 1));
    }

    /** Vuelve a comprobar el permiso en cada paso: pudo perderlo con el menú abierto. */
    protected boolean sinPermiso(Player persona, String permiso) {
        if (persona.hasPermission(permiso)) {
            return false;
        }
        persona.sendMessage(texto("chat.sin-permiso"));
        return true;
    }
}
