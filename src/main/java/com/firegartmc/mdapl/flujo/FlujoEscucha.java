package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.menu.Parrafo;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.Bloqueo;
import com.firegartmc.mdapl.modelo.CasoEscucha;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.Estadisticas;
import com.firegartmc.mdapl.modelo.Filtro;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.ResultadoAccion;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.modelo.Valoracion;
import com.firegartmc.mdapl.servicio.Permisos;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

/** Pantallas del equipo de escucha. */
public final class FlujoEscucha extends Flujo {

    private final Consumer<Player> volverAlBuzon;

    /** @param pausa último día en que la persona está apartada del equipo, si lo está */
    private record Panel(int pendientes, Optional<LocalDate> pausa) {
    }

    public FlujoEscucha(Contexto contexto, Consumer<Player> volverAlBuzon) {
        super(contexto);
        this.volverAlBuzon = volverAlBuzon;
    }

    // ---------------------------------------------------------------- Panel

    public void panel(Player persona) {
        if (sinPermiso(persona)) {
            return;
        }
        UUID yo = persona.getUniqueId();
        CompletableFuture<Panel> panel = servicio().pendientes(yo).thenCombine(servicio().pausa(yo), Panel::new);
        esperar(persona, "abrir el panel de escucha", panel, datos -> {
            if (datos.pausa.isPresent()) {
                contexto.equipo().marcar(persona, false);
                mensaje(persona, texto("escucha.titulo"), List.of(parrafoCon("pausar", "escucha.en-pausa",
                    dato("fecha", fecha(datos.pausa.get())))), () -> volverAlBuzon.accept(persona));
                return;
            }
            boolean disponible = contexto.equipo().disponible(persona);
            List<Parrafo> cuerpo = List.of(
                parrafoCon(disponible ? "disponible" : "ausente", disponible ? "escucha.disponible" : "escucha.ausente"),
                parrafoCon("bandeja", datos.pendientes == 0 ? "escucha.al-dia" : "escucha.pendientes",
                    dato("cantidad", datos.pendientes)),
                parrafo("escucha.recordatorio"));
            Boton bandeja = boton("bandeja", "escucha.bandeja", () -> bandeja(persona, Filtro.POR_ATENDER, 1),
                dato("cantidad", datos.pendientes));
            List<Boton> botones = List.of(
                new Boton(bandeja.icono(), conNovedad(datos.pendientes > 0, bandeja.etiqueta()), bandeja.detalle(),
                    bandeja.accion()),
                boton("mis-casos", "escucha.mis-casos", () -> bandeja(persona, Filtro.MIOS, 1)),
                boton(disponible ? "ausente" : "disponible",
                    disponible ? "escucha.marcar-ausente" : "escucha.marcar-disponible", () -> {
                        if (!sinPermiso(persona)) {
                            contexto.equipo().marcar(persona, !disponible);
                            panel(persona);
                        }
                    }),
                boton("guia", "escucha.guia", () -> guia(persona)),
                boton("estadisticas", "escucha.estadisticas", () -> estadisticas(persona)),
                boton("bloqueos", "escucha.bloqueos", () -> bloqueos(persona, 1)),
                volver(() -> volverAlBuzon.accept(persona)));
            menus().menu(persona, new MenuView(texto("escucha.titulo"), cuerpo, botones, 2));
        });
    }

    private void guia(Player persona) {
        mensaje(persona, texto("guia.titulo"), parrafos("guia.texto"), () -> panel(persona));
    }

    private void estadisticas(Player persona) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, "contar los casos", servicio().estadisticas(), e -> mensaje(persona,
            texto("estadisticas.titulo"), List.of(
                parrafoCon("estadisticas", "estadisticas.casos", dato("esperando", e.esperando()),
                    dato("atencion", e.enAtencion()), dato("respondidos", e.respondidos()),
                    dato("cerrados", e.cerrados())),
                parrafoCon("espera", "estadisticas.tiempo", dato("tiempo", tiempo(e))),
                parrafoCon("ayudo", "estadisticas.ayudo", dato("si", e.ayudo()), dato("no", e.noAyudo())),
                parrafo("estadisticas.nota", dato("dias", ajustes().limites().diasRetencion()))),
            () -> panel(persona)));
    }

    private Component tiempo(Estadisticas e) {
        Duration tiempo = e.primeraRespuesta();
        if (tiempo == null) {
            return texto("estadisticas.sin-tiempo");
        }
        return tiempo.toHours() < 1 ? texto("estadisticas.minutos", dato("cantidad", Math.max(1, tiempo.toMinutes())))
            : tiempo.toDays() < 2 ? texto("estadisticas.horas", dato("cantidad", tiempo.toHours()))
            : texto("estadisticas.dias", dato("cantidad", tiempo.toDays()));
    }

    // ---------------------------------------------------------------- Bandeja

    private void bandeja(Player persona, Filtro filtro, int pagina) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, "listar la bandeja", servicio().bandeja(persona.getUniqueId(), filtro, pagina), lista -> {
            Component nombre = texto("bandeja.filtros." + filtro.clave());
            List<Parrafo> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            cuerpo.add(parrafoCon("bandeja", lista.elementos().isEmpty() ? "bandeja.vacio" : "bandeja.texto",
                dato("filtro", nombre)));
            for (ResumenCaso caso : lista.elementos()) {
                TagResolver datos = TagResolver.resolver(dato("codigo", caso.codigo()),
                    dato("tema", tema(caso.tema())), dato("estado", texto("estados." + caso.estado().clave())),
                    dato("tipo", texto("tipos." + caso.tipo().clave())), dato("fecha", fecha(caso.fecha())));
                Component renglon = texto("bandeja.renglon", datos);
                botones.add(new Boton(contexto.iconos().get().tema(caso.tema()),
                    conNovedad(caso.novedad(), caso.pronto() ? texto("bandeja.pronto").append(renglon) : renglon),
                    texto("bandeja.renglon-detalle", datos),
                    () -> caso(persona, caso.codigo(), () -> bandeja(persona, filtro, lista.numero()))));
            }
            paginar(lista, cuerpo, botones, "bandeja.pagina", numero -> bandeja(persona, filtro, numero));
            botones.add(boton("filtro", "bandeja.cambiar-filtro", () -> filtros(persona), dato("filtro", nombre)));
            botones.add(volver(() -> panel(persona)));
            menus().menu(persona, new MenuView(texto("bandeja.titulo", dato("filtro", nombre)), cuerpo, botones, 1));
        });
    }

    private void filtros(Player persona) {
        List<Boton> botones = new ArrayList<>();
        for (Filtro filtro : Filtro.values()) {
            botones.add(boton("filtro-" + filtro.clave(), "bandeja.filtros." + filtro.clave(),
                () -> bandeja(persona, filtro, 1)));
        }
        botones.add(volver(() -> panel(persona)));
        menus().menu(persona, new MenuView(texto("bandeja.filtros-titulo"),
            List.of(parrafoCon("filtro", "bandeja.filtros-texto")), botones, 2));
    }

    // ---------------------------------------------------------------- Caso

    private void caso(Player persona, String codigo, Runnable volver) {
        if (sinPermiso(persona)) {
            return;
        }
        UUID yo = persona.getUniqueId();
        esperar(persona, "abrir un caso", servicio().abrir(yo, codigo), encontrado -> {
            if (encontrado.isEmpty()) {
                mensaje(persona, texto("escucha.titulo"), List.of(parrafo("acciones.no-existe")), volver);
                return;
            }
            CasoEscucha caso = encontrado.get();
            ResumenCaso resumen = caso.resumen();
            Component autor = caso.nombre() == null ? texto("general.anonimo") : Component.text(caso.nombre());
            List<Parrafo> cuerpo = new ArrayList<>();
            cuerpo.add(new Parrafo(contexto.iconos().get().tema(resumen.tema()), texto("caso.datos",
                dato("tema", tema(resumen.tema())),
                dato("tipo", texto("tipos." + resumen.tipo().clave())), dato("autor", autor),
                dato("estado", texto("estados." + resumen.estado().clave())),
                dato("asignado", texto("caso.asignado." + caso.asignacion().clave())),
                dato("fecha", fecha(resumen.fecha())))));
            if (resumen.pronto() && resumen.estado() != EstadoCaso.CERRADO) {
                cuerpo.add(parrafo("caso.pronto"));
            }
            if (resumen.tipo() == TipoAyuda.LEER) {
                cuerpo.add(parrafo("caso.solo-leer"));
            }
            if (caso.enviosBloqueados()) {
                cuerpo.add(parrafo("caso.bloqueado"));
            }
            if (caso.valoracion() != Valoracion.SIN_DECIR) {
                cuerpo.add(parrafo("caso." + caso.valoracion().clave()));
            }
            cuerpo.addAll(conversacion(caso.mensajes()));
            Runnable reabrir = () -> caso(persona, codigo, volver);
            menus().menu(persona, new MenuView(texto("caso.titulo", dato("codigo", codigo)), cuerpo,
                acciones(persona, caso, reabrir, volver), 2));
        });
    }

    private List<Parrafo> conversacion(List<Mensaje> mensajes) {
        return mensajes.stream().filter(m -> !m.retirado()).map(m -> m.delEquipo()
            ? burbuja("equipo", firmaEquipo("caso.equipo"), privado(m.texto()))
            : burbuja("autor", texto("caso.jugador"), privado(m.texto()))).toList();
    }

    private List<Boton> acciones(Player persona, CasoEscucha caso, Runnable reabrir, Runnable volver) {
        UUID yo = persona.getUniqueId();
        String codigo = caso.resumen().codigo();
        boolean abierto = caso.resumen().estado() != EstadoCaso.CERRADO;
        List<Boton> botones = new ArrayList<>();
        if (abierto && caso.asignacion() == Asignacion.NADIE) {
            botones.add(boton("tomar", "caso.tomar",
                () -> actuar(persona, "tomar un caso", () -> servicio().tomar(yo, codigo), reabrir)));
        }
        if (abierto && caso.asignacion() == Asignacion.MIA) {
            botones.add(boton("responder", "caso.responder", () -> empezarRespuesta(persona, caso, reabrir)));
            botones.add(boton("pasar", "caso.pasar", () -> pasar(persona, codigo, reabrir, volver)));
            botones.add(boton("soltar", "caso.soltar",
                () -> actuar(persona, "soltar un caso", () -> servicio().soltar(yo, codigo), reabrir)));
        }
        if (abierto && caso.asignacion() != Asignacion.OTRA) {
            botones.add(boton("cerrar-caso", "caso.cerrar", () -> preguntar(persona, "cerrar-caso", codigo,
                () -> actuar(persona, "cerrar un caso", () -> servicio().cerrar(yo, codigo), reabrir), reabrir)));
        }
        if (caso.enviosBloqueados()) {
            botones.add(boton("desbloquear", "caso.desbloquear", () -> actuar(persona, "permitir envíos",
                () -> servicio().desbloquear(yo, codigo), reabrir)));
        } else {
            botones.add(boton("bloquear", "caso.bloquear", () -> preguntar(persona, "bloquear", codigo,
                () -> actuar(persona, "bloquear envíos", () -> servicio().bloquear(yo, codigo), reabrir), reabrir)));
        }
        botones.add(volver(volver));
        return botones;
    }

    private void preguntar(Player persona, String seccion, String codigo, Runnable si, Runnable no) {
        menus().confirmar(persona, new ConfirmView(texto(seccion + ".titulo", dato("codigo", codigo)),
            List.of(parrafoCon(seccion, seccion + ".texto", dato("codigo", codigo))), texto(seccion + ".si"),
            texto("general.cancelar"), si, no));
    }

    /** Hace una acción y sigue; si no se pudo, explica por qué. */
    private void actuar(Player persona, String operacion,
                        Supplier<CompletableFuture<ResultadoAccion>> accion, Runnable seguir) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, operacion, accion.get(), resultado -> {
            if (resultado == ResultadoAccion.OK) {
                seguir.run();
            } else {
                mensaje(persona, texto("escucha.titulo"), List.of(parrafo("acciones." + resultado.clave())), seguir);
            }
        });
    }

    // ---------------------------------------------------------------- Responder y pasar

    /** Ofrece las plantillas de messages.yml como punto de partida. Sin ninguna, va directo al cuadro de texto. */
    private void empezarRespuesta(Player persona, CasoEscucha caso, Runnable volver) {
        List<String> plantillas = ajustes().funciones().plantillas() ? textos().claves("plantillas") : List.of();
        if (plantillas.isEmpty() || !menus().escrituraSegura(persona)) {
            responder(persona, caso, TextoPrivado.VACIO, null, volver);
            return;
        }
        List<Boton> botones = new ArrayList<>();
        botones.add(boton("escribir", "responder.en-blanco",
            () -> responder(persona, caso, TextoPrivado.VACIO, null, volver)));
        for (String plantilla : plantillas) {
            botones.add(boton("plantilla", "plantillas." + plantilla + ".nombre", () -> responder(persona, caso,
                TextoPrivado.de(textos().crudo("plantillas." + plantilla + ".texto")), null, volver)));
        }
        botones.add(volver(volver));
        menus().menu(persona, new MenuView(texto("responder.titulo", dato("codigo", caso.resumen().codigo())),
            List.of(parrafoCon("plantilla", "responder.plantillas")), botones, 1));
    }

    private void responder(Player persona, CasoEscucha caso, TextoPrivado borrador, Component error, Runnable volver) {
        if (sinPermiso(persona)) {
            return;
        }
        if (!menus().escrituraSegura(persona)) {
            mensaje(persona, texto("escucha.titulo"), List.of(parrafo("escribir.no-seguro")), volver);
            return;
        }
        int maximo = ajustes().longitudRespuesta();
        List<Parrafo> cuerpo = new ArrayList<>();
        if (error != null) {
            cuerpo.add(Parrafo.de(error));
        }
        cuerpo.addAll(conversacion(caso.mensajes()));
        cuerpo.add(parrafo("responder.recordatorio"));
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
            List.of(parrafo("responder.confirmar"),
                burbuja("equipo", firmaEquipo("caso-propio.equipo"), privado(borrador))),
            texto("responder.enviar"), texto("escribir.editar"),
            () -> actuar(persona, "guardar una respuesta",
                () -> servicio().responder(persona.getUniqueId(), caso.resumen().codigo(), borrador),
                () -> mensaje(persona, texto("escucha.titulo"), List.of(parrafoCon("enviado", "responder.hecho")), volver)),
            () -> responder(persona, caso, borrador, null, volver)));
    }

    private void pasar(Player persona, String codigo, Runnable reabrir, Runnable volver) {
        List<Player> companeros = contexto.equipo().conectadas(persona);
        List<Boton> botones = new ArrayList<>();
        for (Player otra : companeros) {
            UUID destino = otra.getUniqueId();
            boolean disponible = contexto.equipo().disponible(otra);
            botones.add(boton(disponible ? "disponible" : "ausente", disponible ? "pasar.disponible" : "pasar.ausente",
                () -> actuar(persona, "pasar un caso",
                    () -> servicio().pasar(persona.getUniqueId(), codigo, destino), volver),
                dato("nombre", otra.getName())));
        }
        botones.add(volver(reabrir));
        menus().menu(persona, new MenuView(texto("pasar.titulo", dato("codigo", codigo)),
            List.of(parrafoCon("pasar", companeros.isEmpty() ? "pasar.nadie" : "pasar.texto")), botones, 1));
    }

    // ---------------------------------------------------------------- Bloqueos

    private void bloqueos(Player persona, int pagina) {
        if (sinPermiso(persona)) {
            return;
        }
        esperar(persona, "listar los bloqueos", servicio().bloqueos(persona.getUniqueId(), pagina), lista -> {
            List<Parrafo> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            cuerpo.add(parrafoCon("bloqueos", lista.elementos().isEmpty() ? "bloqueos.vacio" : "bloqueos.texto"));
            for (Bloqueo bloqueo : lista.elementos()) {
                Component renglon = bloqueo.vence() == null
                    ? texto("bloqueos.renglon-sin-fecha", dato("codigo", bloqueo.codigo()))
                    : texto("bloqueos.renglon", dato("codigo", bloqueo.codigo()),
                        dato("fecha", fecha(bloqueo.vence())));
                Runnable volver = () -> bloqueos(persona, lista.numero());
                botones.add(new Boton(icono("desbloquear"), renglon, null, () -> menus().confirmar(persona, new ConfirmView(
                    texto("bloqueos.confirmar-titulo"),
                    List.of(parrafo("bloqueos.confirmar", dato("codigo", bloqueo.codigo()))), texto("bloqueos.si"),
                    texto("general.cancelar"), () -> actuar(persona, "permitir envíos",
                    () -> servicio().desbloquear(persona.getUniqueId(), bloqueo.codigo()), volver), volver))));
            }
            paginar(lista, cuerpo, botones, "bandeja.pagina", numero -> bloqueos(persona, numero));
            botones.add(volver(() -> panel(persona)));
            menus().menu(persona, new MenuView(texto("bloqueos.titulo"), cuerpo, botones, 1));
        });
    }

    private boolean sinPermiso(Player persona) {
        return sinPermiso(persona, Permisos.ESCUCHA);
    }
}
