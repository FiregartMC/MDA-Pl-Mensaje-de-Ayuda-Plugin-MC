package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.menu.Parrafo;
import com.firegartmc.mdapl.modelo.CasoReportado;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.Resolucion;
import com.firegartmc.mdapl.modelo.ResumenReporte;
import com.firegartmc.mdapl.servicio.Permisos;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

/** Pantallas de supervisión: solo respuestas reportadas. */
public final class FlujoSupervision extends Flujo {

    private final Consumer<Player> volverAlBuzon;

    public FlujoSupervision(Contexto contexto, Consumer<Player> volverAlBuzon) {
        super(contexto);
        this.volverAlBuzon = volverAlBuzon;
    }

    public void panel(Player persona) {
        lista(persona, 1);
    }

    private void lista(Player persona, int pagina) {
        if (sinPermiso(persona, Permisos.SUPERVISOR)) {
            return;
        }
        esperar(persona, "listar los reportes", servicio().reportes(persona.getUniqueId(), pagina), lista -> {
            List<Parrafo> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            cuerpo.add(parrafoCon("supervision", "supervision.texto"));
            if (lista.elementos().isEmpty()) {
                cuerpo.add(parrafo("supervision.vacio"));
            }
            for (ResumenReporte reporte : lista.elementos()) {
                botones.add(boton("reporte", "supervision.renglon",
                    () -> reporte(persona, reporte.id(), lista.numero()), dato("codigo", reporte.codigo()),
                    dato("motivo", motivo(reporte.motivo())), dato("fecha", fecha(reporte.fecha()))));
            }
            paginar(lista, cuerpo, botones, "bandeja.pagina", numero -> lista(persona, numero));
            botones.add(volver(() -> volverAlBuzon.accept(persona)));
            menus().menu(persona, new MenuView(texto("supervision.titulo"), cuerpo, botones, 1));
        });
    }

    private void reporte(Player persona, long id, int pagina) {
        if (sinPermiso(persona, Permisos.SUPERVISOR)) {
            return;
        }
        Runnable volver = () -> lista(persona, pagina);
        esperar(persona, "abrir un reporte", servicio().abrirReporte(persona.getUniqueId(), id), encontrado -> {
            if (encontrado.isEmpty()) {
                mensaje(persona, texto("supervision.titulo"), List.of(parrafo("supervision.no-existe")), volver);
                return;
            }
            CasoReportado reporte = encontrado.get();
            List<Parrafo> cuerpo = new ArrayList<>();
            cuerpo.add(parrafoCon("reporte", "supervision.datos", dato("motivo", motivo(reporte.motivo())),
                dato("tema", tema(reporte.resumen().tema())),
                dato("tipo", texto("tipos." + reporte.resumen().tipo().clave()))));
            for (Mensaje mensaje : reporte.mensajes()) {
                if (mensaje.retirado()) {
                    continue;
                }
                Component firma = mensaje.id() == reporte.mensajeReportado() ? texto("supervision.reportada")
                    : mensaje.delEquipo() ? firmaEquipo("caso.equipo") : texto("caso.jugador");
                cuerpo.add(burbuja(mensaje.delEquipo() ? "equipo" : "autor", firma, privado(mensaje.texto())));
            }
            Runnable reabrir = () -> reporte(persona, id, pagina);
            menus().menu(persona, new MenuView(
                texto("supervision.caso-titulo", dato("codigo", reporte.resumen().codigo())), cuerpo, List.of(
                resolver(persona, id, Resolucion.RETIRAR, volver, reabrir),
                resolver(persona, id, Resolucion.PAUSAR, volver, reabrir),
                resolver(persona, id, Resolucion.DESCARTAR, volver, reabrir),
                volver(volver)), 1));
        });
    }

    private Boton resolver(Player persona, long id, Resolucion resolucion, Runnable alTerminar, Runnable cancelar) {
        String accion = "supervision." + resolucion.clave();
        TagResolver dias = dato("dias", ajustes().limites().diasPausa());
        return boton(resolucion.clave(), accion, () -> menus().confirmar(persona, new ConfirmView(
            texto(accion + "-titulo", dias), List.of(parrafoCon(resolucion.clave(), accion + "-texto", dias)),
            texto("supervision.confirmar"), texto("general.cancelar"), () -> {
                if (!sinPermiso(persona, Permisos.SUPERVISOR)) {
                    esperar(persona, "resolver un reporte",
                        servicio().resolver(persona.getUniqueId(), id, resolucion), hecho -> mensaje(persona,
                            texto("supervision.titulo"),
                            List.of(parrafo(hecho ? "supervision.hecho" : "supervision.no-existe")), alTerminar));
                }
            }, cancelar)), dias);
    }

    private Component motivo(String clave) {
        return textos().claves("reportar.motivos").contains(clave) ? texto("reportar.motivos." + clave)
            : texto("reportar.motivos.otro");
    }
}
