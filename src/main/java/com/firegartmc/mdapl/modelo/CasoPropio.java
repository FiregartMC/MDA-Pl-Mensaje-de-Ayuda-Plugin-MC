package com.firegartmc.mdapl.modelo;

import java.util.List;

/** Un caso visto por quien lo escribió. */
public record CasoPropio(ResumenCaso resumen, boolean anonimo, int seguimientosRestantes, Valoracion valoracion,
                         List<Mensaje> mensajes) {

    public CasoPropio {
        mensajes = List.copyOf(mensajes);
    }

    public boolean abierto() {
        return resumen.estado() != EstadoCaso.CERRADO;
    }

    /** Se puede decir si ayudó mientras haya una respuesta visible y no se haya dicho ya. */
    public boolean sePuedeValorar() {
        return valoracion == Valoracion.SIN_DECIR && mensajes.stream().anyMatch(m -> m.delEquipo() && !m.retirado());
    }

    public boolean admiteSeguimiento() {
        return abierto() && seguimientosRestantes > 0;
    }
}
