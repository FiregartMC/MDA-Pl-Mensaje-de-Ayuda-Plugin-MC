package com.firegartmc.mdapl.util;

import org.bukkit.plugin.Plugin;

/** Lleva tareas al hilo principal del servidor, donde se puede usar la API de Bukkit. */
@FunctionalInterface
public interface Hilo {

    /** @param operacion descripción fija, por si falla */
    void principal(String operacion, Runnable tarea);

    static Hilo de(Plugin plugin, RegistroSeguro registro) {
        return (operacion, tarea) -> {
            Runnable protegida = () -> registro.proteger(operacion, tarea);
            // Con el plugin apagado el programador rechaza tareas, y ya no hay a quién mostrar nada.
            if (plugin.isEnabled()) {
                registro.proteger(operacion, () -> plugin.getServer().getScheduler().runTask(plugin, protegida));
            }
        };
    }
}
