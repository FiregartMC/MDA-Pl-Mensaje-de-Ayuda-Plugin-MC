package com.firegartmc.mdapl.servicio;

import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.bukkit.Server;
import org.bukkit.entity.Player;

/** Avisos por chat. Solo dicen que hay algo que ver, nunca qué. */
public final class Avisos {

    private final Server servidor;
    private final Hilo hilo;
    private final RegistroSeguro registro;
    private final Supplier<Textos> textos;
    private final Equipo equipo;

    public Avisos(Server servidor, Hilo hilo, RegistroSeguro registro, Supplier<Textos> textos, Equipo equipo) {
        this.servidor = servidor;
        this.hilo = hilo;
        this.registro = registro;
        this.textos = textos;
        this.equipo = equipo;
    }

    /** Hay novedades para alguien. Si no está conectado, se le avisará al entrar. */
    public void novedades(UUID autor) {
        hilo.principal("avisar de novedades", () -> {
            Player jugador = servidor.getPlayer(autor);
            if (jugador != null) {
                jugador.sendMessage(textos.get().de("chat.novedades"));
            }
        });
    }

    /** Aviso para quien acaba de entrar. */
    public void alEntrar(BuzonService servicio, UUID jugador) {
        cuando(servicio.novedades(jugador), cantidad -> novedades(jugador));
    }

    /** Recordatorio periódico para el equipo. */
    public void recordarEquipo(BuzonService servicio) {
        for (Player persona : servidor.getOnlinePlayers()) {
            UUID id = persona.getUniqueId();
            if (equipo.disponible(persona)) {
                cuando(servicio.pendientes(id), cantidad -> recordar(id, "chat.equipo-pendientes", cantidad));
            }
            if (persona.hasPermission(Permisos.SUPERVISOR)) {
                cuando(servicio.reportesPendientes(id),
                    cantidad -> recordar(id, "chat.supervision-pendientes", cantidad));
            }
        }
    }

    private void recordar(UUID persona, String texto, int cantidad) {
        hilo.principal("recordar pendientes", () -> {
            Player conectada = servidor.getPlayer(persona);
            if (conectada != null) {
                conectada.sendMessage(textos.get().de(texto, Textos.dato("cantidad", cantidad)));
            }
        });
    }

    private void cuando(CompletableFuture<Integer> consulta, java.util.function.IntConsumer siHay) {
        consulta.whenComplete((cantidad, error) -> {
            if (error != null) {
                registro.error("consultar avisos", error);
            } else if (cantidad > 0) {
                siHay.accept(cantidad);
            }
        });
    }
}
