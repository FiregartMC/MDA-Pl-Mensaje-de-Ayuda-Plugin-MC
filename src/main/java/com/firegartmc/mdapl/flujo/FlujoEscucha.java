package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.Bloqueo;
import com.firegartmc.mdapl.modelo.CasoEscucha;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.Filtro;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.ResultadoAccion;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.servicio.Permisos;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Pantallas del equipo de escucha. */
public final class FlujoEscucha extends Flujo {

    private final Consumer<Player> volverAlBuzon;

    public FlujoEscucha(Contexto contexto, Consumer<Player> volverAlBuzon) {
        super(contexto);
        this.volverAlBuzon = volverAlBuzon;
    }

    // ---------------------------------------------------------------- Panel

    public void panel(Player persona) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, "abrir el panel de escucha", servicio().pendientes(persona.getUniqueId()), pendientes -> {
            boolean disponible = contexto.equipo().disponible(persona);
            List<Component> cuerpo = List.of(
                texto(disponible ? "escucha.disponible" : "escucha.ausente"),
                texto("escucha.pendientes", dato("cantidad", pendientes)),
                texto("escucha.recordatorio"));
            List<Boton> botones = List.of(
                boton("escucha.bandeja", () -> bandeja(persona, Filtro.NUEVO, 1)),
                boton("escucha.mis-casos", () -> bandeja(persona, Filtro.MIOS, 1)),
                boton(disponible ? "escucha.marcar-ausente" : "escucha.marcar-disponible", () -> {
                    if (!sinPermiso(persona)) {
                        contexto.equipo().marcar(persona, !disponible);
                        panel(persona);
                    }
                }),
                boton("escucha.guia", () -> guia(persona)),
                boton("escucha.bloqueos", () -> bloqueos(persona, 1)),
                boton("general.volver", () -> volverAlBuzon.accept(persona)));
            menus().menu(persona, new MenuView(texto("escucha.titulo"), cuerpo, botones, 1));
        });
    }

    private void guia(Player persona) {
        List<Component> cuerpo = new ArrayList<>(textos().parrafos("guia.texto"));
        cuerpo.add(emergencia());
        mensaje(persona, texto("guia.titulo"), cuerpo, () -> panel(persona));
    }

    // ---------------------------------------------------------------- Bandeja

    private void bandeja(Player persona, Filtro filtro, int pagina) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, "listar la bandeja", servicio().bandeja(persona.getUniqueId(), filtro, pagina), lista -> {
            Component nombre = texto("bandeja.filtros." + filtro.clave());
            List<Component> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            if (lista.elementos().isEmpty()) {
                cuerpo.add(texto("bandeja.vacio"));
            }
            for (ResumenCaso caso : lista.elementos()) {
                Component renglon = texto("bandeja.renglon", dato("codigo", caso.codigo()),
                    dato("tema", tema(caso.tema())), dato("estado", texto("estados." + caso.estado().clave())),
                    dato("fecha", fecha(caso.fecha())));
                botones.add(new Boton(caso.novedad() ? texto("general.novedad").append(renglon) : renglon,
                    () -> caso(persona, caso.codigo(), () -> bandeja(persona, filtro, lista.numero()))));
            }
            paginar(lista, cuerpo, botones, "bandeja.pagina", numero -> bandeja(persona, filtro, numero));
            botones.add(new Boton(texto("bandeja.cambiar-filtro", dato("filtro", nombre)), () -> filtros(persona)));
            botones.add(boton("general.volver", () -> panel(persona)));
            menus().menu(persona, new MenuView(texto("bandeja.titulo", dato("filtro", nombre)), cuerpo, botones, 1));
        });
    }

    private void filtros(Player persona) {
        List<Boton> botones = new ArrayList<>();
        for (Filtro filtro : Filtro.values()) {
            botones.add(boton("bandeja.filtros." + filtro.clave(), () -> bandeja(persona, filtro, 1)));
        }
        menus().menu(persona, new MenuView(texto("bandeja.filtros-titulo"), List.of(texto("bandeja.filtros-texto")),
            botones, 1));
    }

    // ---------------------------------------------------------------- Caso

    private void caso(Player persona, String codigo, Runnable volver) {
        if (sinPermiso(persona)) {
            return;
        }
        UUID yo = persona.getUniqueId();
        esperar(persona, "abrir un caso", servicio().abrir(yo, codigo), encontrado -> {
            if (encontrado.isEmpty()) {
                mensaje(persona, texto("escucha.titulo"), List.of(texto("acciones.no-existe")), volver);
                return;
            }
            CasoEscucha caso = encontrado.get();
            ResumenCaso resumen = caso.resumen();
            Component autor = caso.nombre() == null ? texto("general.anonimo") : Component.text(caso.nombre());
            List<Component> cuerpo = new ArrayList<>();
            cuerpo.add(texto("caso.datos", dato("tema", tema(resumen.tema())),
                dato("tipo", texto("tipos." + resumen.tipo().clave())), dato("autor", autor),
                dato("estado", texto("estados." + resumen.estado().clave())),
                dato("asignado", texto("caso.asignado." + caso.asignacion().clave())),
                dato("fecha", fecha(resumen.fecha()))));
            if (resumen.tipo() == TipoAyuda.LEER) {
                cuerpo.add(texto("caso.solo-leer"));
            }
            if (caso.enviosBloqueados()) {
                cuerpo.add(texto("caso.bloqueado"));
            }
            cuerpo.addAll(conversacion(caso.mensajes()));
            Runnable reabrir = () -> caso(persona, codigo, volver);
            menus().menu(persona, new MenuView(texto("caso.titulo", dato("codigo", codigo)), cuerpo,
                acciones(persona, caso, reabrir, volver), 2));
        });
    }

    private List<Component> conversacion(List<Mensaje> mensajes) {
        return mensajes.stream().filter(m -> !m.retirado()).map(m -> m.delEquipo()
            ? burbuja(firmaEquipo("caso.equipo"), privado(m.texto()))
            : burbuja(texto("caso.jugador"), privado(m.texto()))).toList();
    }

    private List<Boton> acciones(Player persona, CasoEscucha caso, Runnable reabrir, Runnable volver) {
        UUID yo = persona.getUniqueId();
        String codigo = caso.resumen().codigo();
        boolean abierto = caso.resumen().estado() != EstadoCaso.CERRADO;
        List<Boton> botones = new ArrayList<>();
        if (abierto && caso.asignacion() == Asignacion.NADIE) {
            botones.add(boton("caso.tomar",
                () -> actuar(persona, "tomar un caso", () -> servicio().tomar(yo, codigo), reabrir)));
        }
        if (abierto && caso.asignacion() == Asignacion.MIA) {
            botones.add(boton("caso.responder", () -> responder(persona, caso, TextoPrivado.VACIO, null, reabrir)));
            botones.add(boton("caso.pasar", () -> pasar(persona, codigo, reabrir, volver)));
            botones.add(boton("caso.soltar",
                () -> actuar(persona, "soltar un caso", () -> servicio().soltar(yo, codigo), reabrir)));
        }
        if (abierto && caso.asignacion() != Asignacion.OTRA) {
            botones.add(boton("caso.cerrar", () -> preguntar(persona, "cerrar-caso", codigo,
                () -> actuar(persona, "cerrar un caso", () -> servicio().cerrar(yo, codigo), reabrir), reabrir)));
        }
        if (caso.enviosBloqueados()) {
            botones.add(boton("caso.desbloquear", () -> actuar(persona, "permitir envíos",
                () -> servicio().desbloquear(yo, codigo), reabrir)));
        } else {
            botones.add(boton("caso.bloquear", () -> preguntar(persona, "bloquear", codigo,
                () -> actuar(persona, "bloquear envíos", () -> servicio().bloquear(yo, codigo), reabrir), reabrir)));
        }
        botones.add(boton("general.volver", volver));
        return botones;
    }

    private void preguntar(Player persona, String seccion, String codigo, Runnable si, Runnable no) {
        menus().confirmar(persona, new ConfirmView(texto(seccion + ".titulo", dato("codigo", codigo)),
            List.of(texto(seccion + ".texto", dato("codigo", codigo))), texto(seccion + ".si"),
            texto("general.cancelar"), si, no));
    }

    /** Hace una acción y sigue; si no se pudo, explica por qué. */
    private void actuar(Player persona, String operacion,
                        java.util.function.Supplier<CompletableFuture<ResultadoAccion>> accion, Runnable seguir) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, operacion, accion.get(), resultado -> {
            if (resultado == ResultadoAccion.OK) {
                seguir.run();
            } else {
                mensaje(persona, texto("escucha.titulo"), List.of(texto("acciones." + resultado.clave())), seguir);
            }
        });
    }

    // ---------------------------------------------------------------- Responder y pasar

    private void responder(Player persona, CasoEscucha caso, TextoPrivado borrador, Component error, Runnable volver) {
        if (sinPermiso(persona)) {
            return;
        }
        if (!menus().escrituraSegura(persona)) {
            mensaje(persona, texto("escucha.titulo"), List.of(texto("escribir.no-seguro")), volver);
            return;
        }
        int maximo = ajustes().longitudRespuesta();
        List<Component> cuerpo = new ArrayList<>();
        if (error != null) {
            cuerpo.add(error);
        }
        cuerpo.addAll(conversacion(caso.mensajes()));
        cuerpo.add(texto("responder.recordatorio"));
        cuerpo.add(emergencia());
        String codigo = caso.resumen().codigo();
        menus().formulario(persona, new FormView(texto("responder.titulo", dato("codigo", codigo)), cuerpo,
            List.of(new Campo.Texto("texto", texto("responder.campo-texto", dato("maximo", maximo)),
                texto("responder.pista"), borrador, maximo)),
            texto("responder.revisar"), texto("general.cancelar"), respuestas -> {
                TextoPrivado nuevo = respuestas.texto("texto");
                if (nuevo.vacio()) {
                    responder(persona, caso, nuevo, texto("escribir.vacio"), volver);
                } else if (nuevo.longitud() > maximo) {
                    responder(persona, caso, nuevo, texto("escribir.largo", dato("actual", nuevo.longitud()),
                        dato("maximo", maximo)), volver);
                } else {
                    vistaPrevia(persona, caso, nuevo, volver);
                }
            }, volver));
    }

    private void vistaPrevia(Player persona, CasoEscucha caso, TextoPrivado borrador, Runnable volver) {
        menus().confirmar(persona, new ConfirmView(texto("responder.confirmar-titulo"),
            List.of(texto("responder.confirmar"), burbuja(firmaEquipo("caso-propio.equipo"), privado(borrador))),
            texto("responder.enviar"), texto("escribir.editar"),
            () -> actuar(persona, "guardar una respuesta",
                () -> servicio().responder(persona.getUniqueId(), caso.resumen().codigo(), borrador),
                () -> mensaje(persona, texto("escucha.titulo"), List.of(texto("responder.hecho")), volver)),
            () -> responder(persona, caso, borrador, null, volver)));
    }

    private void pasar(Player persona, String codigo, Runnable reabrir, Runnable volver) {
        List<Player> companeros = contexto.equipo().conectadas(persona);
        List<Boton> botones = new ArrayList<>();
        for (Player otra : companeros) {
            UUID destino = otra.getUniqueId();
            botones.add(new Boton(texto(contexto.equipo().disponible(otra) ? "pasar.disponible" : "pasar.ausente",
                dato("nombre", otra.getName())), () -> actuar(persona, "pasar un caso",
                () -> servicio().pasar(persona.getUniqueId(), codigo, destino), volver)));
        }
        botones.add(boton("general.volver", reabrir));
        menus().menu(persona, new MenuView(texto("pasar.titulo", dato("codigo", codigo)),
            List.of(texto(companeros.isEmpty() ? "pasar.nadie" : "pasar.texto")), botones, 1));
    }

    // ---------------------------------------------------------------- Bloqueos

    private void bloqueos(Player persona, int pagina) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, "listar los bloqueos", servicio().bloqueos(persona.getUniqueId(), pagina), lista -> {
            List<Component> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            cuerpo.add(texto(lista.elementos().isEmpty() ? "bloqueos.vacio" : "bloqueos.texto"));
            for (Bloqueo bloqueo : lista.elementos()) {
                Component renglon = bloqueo.vence() == null
                    ? texto("bloqueos.renglon-sin-fecha", dato("codigo", bloqueo.codigo()))
                    : texto("bloqueos.renglon", dato("codigo", bloqueo.codigo()),
                        dato("fecha", fecha(bloqueo.vence())));
                Runnable volver = () -> bloqueos(persona, lista.numero());
                botones.add(new Boton(renglon, () -> menus().confirmar(persona, new ConfirmView(
                    texto("bloqueos.confirmar-titulo"),
                    List.of(texto("bloqueos.confirmar", dato("codigo", bloqueo.codigo()))), texto("bloqueos.si"),
                    texto("general.cancelar"), () -> actuar(persona, "permitir envíos",
                    () -> servicio().desbloquear(persona.getUniqueId(), bloqueo.codigo()), volver), volver))));
            }
            paginar(lista, cuerpo, botones, "bandeja.pagina", numero -> bloqueos(persona, numero));
            botones.add(boton("general.volver", () -> panel(persona)));
            menus().menu(persona, new MenuView(texto("bloqueos.titulo"), cuerpo, botones, 1));
        });
    }

    private boolean sinPermiso(Player persona) {
        return sinPermiso(persona, Permisos.ESCUCHA);
    }
}
