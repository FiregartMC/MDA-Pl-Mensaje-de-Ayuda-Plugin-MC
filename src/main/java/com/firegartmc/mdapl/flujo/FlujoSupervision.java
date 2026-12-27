package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.modelo.CasoReportado;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.ResumenReporte;
import com.firegartmc.mdapl.servicio.Permisos;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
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
            List<Component> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            cuerpo.add(texto("supervision.texto"));
            if (lista.elementos().isEmpty()) {
                cuerpo.add(texto("supervision.vacio"));
            }
            for (ResumenReporte reporte : lista.elementos()) {
                botones.add(new Boton(texto("supervision.renglon", dato("codigo", reporte.codigo()),
                    dato("motivo", motivo(reporte.motivo())), dato("fecha", fecha(reporte.fecha()))),
                    () -> reporte(persona, reporte.id(), lista.numero())));
            }
            paginar(lista, cuerpo, botones, "bandeja.pagina", numero -> lista(persona, numero));
            botones.add(boton("general.volver", () -> volverAlBuzon.accept(persona)));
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
                mensaje(persona, texto("supervision.titulo"), List.of(texto("supervision.no-existe")), volver);
                return;
            }
            CasoReportado reporte = encontrado.get();
            List<Component> cuerpo = new ArrayList<>();
            cuerpo.add(texto("supervision.datos", dato("motivo", motivo(reporte.motivo())),
                dato("tema", tema(reporte.resumen().tema())),
                dato("tipo", texto("tipos." + reporte.resumen().tipo().clave()))));
            for (Mensaje mensaje : reporte.mensajes()) {
                if (mensaje.retirado()) {
                    continue;
                }
                Component firma = mensaje.id() == reporte.mensajeReportado() ? texto("supervision.reportada")
                    : mensaje.delEquipo() ? firmaEquipo("caso.equipo") : texto("caso.jugador");
                cuerpo.add(burbuja(firma, privado(mensaje.texto())));
            }
            Runnable reabrir = () -> reporte(persona, id, pagina);
            menus().menu(persona, new MenuView(
                texto("supervision.caso-titulo", dato("codigo", reporte.resumen().codigo())), cuerpo, List.of(
                boton("supervision.retirar", () -> resolver(persona, id, true, volver, reabrir)),
                boton("supervision.descartar", () -> resolver(persona, id, false, volver, reabrir)),
                boton("general.volver", volver)), 1));
        });
    }

    private void resolver(Player persona, long id, boolean retirar, Runnable alTerminar, Runnable cancelar) {
        String accion = retirar ? "supervision.retirar" : "supervision.descartar";
        menus().confirmar(persona, new ConfirmView(texto(accion + "-titulo"), List.of(texto(accion + "-texto")),
            texto("supervision.confirmar"), texto("general.cancelar"), () -> {
                if (!sinPermiso(persona, Permisos.SUPERVISOR)) {
                    esperar(persona, "resolver un reporte",
                        servicio().resolver(persona.getUniqueId(), id, retirar), hecho -> mensaje(persona,
                            texto("supervision.titulo"),
                            List.of(texto(hecho ? "supervision.hecho" : "supervision.no-existe")), alTerminar));
                }
            }, cancelar));
    }

    private Component motivo(String clave) {
        return textos().claves("reportar.motivos").contains(clave) ? texto("reportar.motivos." + clave)
            : texto("reportar.motivos.otro");
    }
}
