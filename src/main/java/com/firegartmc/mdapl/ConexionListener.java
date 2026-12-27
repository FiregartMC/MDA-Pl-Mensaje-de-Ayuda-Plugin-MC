package com.firegartmc.mdapl;

import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.servicio.Equipo;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Entradas y salidas de jugadores. */
final class ConexionListener implements Listener {

    private final MenuService menus;
    private final Equipo equipo;
    private final Consumer<UUID> alEntrar;

    ConexionListener(MenuService menus, Equipo equipo, Consumer<UUID> alEntrar) {
        this.menus = menus;
        this.equipo = equipo;
        this.alEntrar = alEntrar;
    }

    @EventHandler
    void alEntrar(PlayerJoinEvent evento) {
        alEntrar.accept(evento.getPlayer().getUniqueId());
    }

    @EventHandler
    void alSalir(PlayerQuitEvent evento) {
        UUID jugador = evento.getPlayer().getUniqueId();
        menus.olvidar(jugador);
        equipo.salio(jugador);
    }
}
