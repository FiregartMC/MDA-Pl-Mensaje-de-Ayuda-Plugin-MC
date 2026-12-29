package com.firegartmc.mdapl.flujo;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Iconos;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.servicio.BuzonService;
import com.firegartmc.mdapl.servicio.Equipo;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.util.function.Supplier;

/** Lo que comparten los flujos. Los ajustes y textos se piden cada vez porque se pueden recargar. */
public record Contexto(BuzonService servicio, MenuService menus, Equipo equipo, Hilo hilo, RegistroSeguro registro,
                       Supplier<Ajustes> ajustes, Supplier<Textos> textos, Supplier<Iconos> iconos) {
}
