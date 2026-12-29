package com.firegartmc.mdapl.util;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;

/** Lleva tareas al hilo principal del servidor, donde se puede usar la API de Bukkit. */
public interface Hilo {

    long TICKS_POR_SEGUNDO = 20;

    /** @param operacion descripción fija, por si falla */
    default void principal(String operacion, Runnable tarea) {
        despues(operacion, 0, tarea);
    }

    /** Lo mismo, pasados unos ticks. */
    void despues(String operacion, long ticks, Runnable tarea);

    static Hilo de(Plugin plugin, RegistroSeguro registro) {
        return (operacion, ticks, tarea) -> {
            Runnable protegida = () -> registro.proteger(operacion, tarea);
            // Con el plugin apagado el programador rechaza tareas, y ya no hay a quién mostrar nada.
            if (plugin.isEnabled()) {
                registro.proteger(operacion, () -> {
                    BukkitScheduler programador = plugin.getServer().getScheduler();
                    if (ticks <= 0) {
                        programador.runTask(plugin, protegida);
                    } else {
                        programador.runTaskLater(plugin, protegida, ticks);
                    }
                });
            }
        };
    }
}
