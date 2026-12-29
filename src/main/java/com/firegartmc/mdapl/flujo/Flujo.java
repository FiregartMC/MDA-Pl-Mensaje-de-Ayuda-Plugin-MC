package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.menu.Icono;
import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.menu.Parrafo;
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

    protected Icono icono(String clave) {
        return contexto.iconos().get().de(clave);
    }

    /** Un texto como párrafo. */
    protected Parrafo parrafo(String clave, TagResolver... datos) {
        return Parrafo.de(texto(clave, datos));
    }

    /** Un texto como párrafo, con un objeto al lado en Java. */
    protected Parrafo parrafoCon(String icono, String clave, TagResolver... datos) {
        return new Parrafo(icono(icono), texto(clave, datos));
    }

    /** Los renglones de una lista como párrafos aparte. */
    protected List<Parrafo> parrafos(String clave, TagResolver... datos) {
        return textos().parrafos(clave, datos).stream().map(Parrafo::de).toList();
    }

    /** El aviso de que esto no es para emergencias. */
    protected Parrafo emergencia() {
        return Parrafo.de(textos().emergencia(ajustes()));
    }

    /** El aviso y, si el idioma del juego dice de qué país es, un renglón con su línea de ayuda. */
    protected List<Parrafo> emergenciaCon(Player jugador) {
        List<Parrafo> partes = new ArrayList<>();
        partes.add(emergencia());
        ajustes().paisSegun(jugador.locale()).ifPresent(pais -> partes.add(parrafo("general.linea-del-pais",
            dato("pais", pais.nombre()), dato("linea", pais.breve()), dato("emergencias", pais.emergencias()))));
        return partes;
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

    /** Botón cuya explicación, si la tiene, está en la misma clave terminada en "-detalle". */
    protected Boton boton(String icono, String clave, Runnable accion, TagResolver... datos) {
        String detalle = clave + "-detalle";
        return new Boton(icono(icono), texto(clave, datos), textos().existe(detalle) ? texto(detalle, datos) : null,
            accion);
    }

    protected Boton volver(Runnable accion) {
        return boton("volver", "general.volver", accion);
    }

    /** Marca lo que tiene algo sin ver. */
    protected Component conNovedad(boolean novedad, Component etiqueta) {
        return novedad ? texto("general.novedad").append(etiqueta) : etiqueta;
    }

    /** Un mensaje de la conversación: quién lo escribió, dibujado y firmado, y el texto. */
    protected Parrafo burbuja(String icono, Component firma, Component contenido) {
        return new Parrafo(icono(icono),
            Component.text().append(firma).append(Component.newline()).append(contenido).build());
    }

    protected Component firmaEquipo(String clave) {
        return texto(clave, dato("firma", texto("general.firma-equipo")));
    }

    /** Añade "página X de Y" y los botones para moverse. */
    protected void paginar(Pagina<?> pagina, List<Parrafo> cuerpo, List<Boton> botones, String textoPagina,
                           IntConsumer ir) {
        if (pagina.total() > 1) {
            cuerpo.add(parrafo(textoPagina, dato("numero", pagina.numero()), dato("total", pagina.total())));
        }
        if (pagina.hayAnterior()) {
            botones.add(boton("anterior", "general.anterior", () -> ir.accept(pagina.numero() - 1)));
        }
        if (pagina.haySiguiente()) {
            botones.add(boton("siguiente", "general.siguiente", () -> ir.accept(pagina.numero() + 1)));
        }
    }

    /** Pantalla corta con un botón para seguir. */
    protected void mensaje(Player jugador, Component titulo, List<Parrafo> cuerpo, Runnable volver) {
        menus().menu(jugador, new MenuView(titulo, cuerpo, List.of(volver(volver)), 1));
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
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(parrafo("general.error"));
        cuerpo.addAll(emergenciaCon(jugador));
        menus().menu(jugador, new MenuView(texto("general.error-titulo"), cuerpo, List.of(), 1));
    }

    /** Vuelve a comprobar el permiso en cada paso: pudo perderlo con el menú abierto. */
    protected boolean sinPermiso(Player persona, String permiso) {
        if (persona.hasPermission(permiso)) {
            return false;
        }
        menus().cerrar(persona);
        persona.sendMessage(texto("chat.sin-permiso"));
        return true;
    }
}
