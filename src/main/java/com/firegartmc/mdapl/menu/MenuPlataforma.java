package com.firegartmc.mdapl.menu;

import org.bukkit.entity.Player;

/** Un MenuService que solo sirve para algunos jugadores. */
public interface MenuPlataforma extends MenuService {

    boolean admite(Player jugador);
}
