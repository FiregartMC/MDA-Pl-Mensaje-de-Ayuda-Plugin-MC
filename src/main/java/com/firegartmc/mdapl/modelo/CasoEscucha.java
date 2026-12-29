package com.firegartmc.mdapl.modelo;

import java.util.List;

/**
 * Un caso visto por el equipo de escucha. No contiene el UUID de nadie.
 *
 * @param nombre         nombre que la persona decidió mostrar, o null si el caso es anónimo
 * @param enviosBloqueados si se bloquearon envíos desde este mismo caso; no se indica si el
 *                       bloqueo vino de otro caso, porque revelaría que comparten autor
 */
public record CasoEscucha(ResumenCaso resumen, String nombre, Asignacion asignacion, boolean enviosBloqueados,
                          Valoracion valoracion, List<Mensaje> mensajes) {

    public CasoEscucha {
        mensajes = List.copyOf(mensajes);
    }

    @Override
    public String toString() {
        return "CasoEscucha[" + resumen.codigo() + "]";
    }
}
