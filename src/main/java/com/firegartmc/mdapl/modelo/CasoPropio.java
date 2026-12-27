package com.firegartmc.mdapl.modelo;

import java.util.List;

/** Un caso visto por quien lo escribió. */
public record CasoPropio(ResumenCaso resumen, boolean anonimo, int seguimientosRestantes, List<Mensaje> mensajes) {

    public CasoPropio {
        mensajes = List.copyOf(mensajes);
    }

    public boolean admiteSeguimiento() {
        return resumen.estado() != EstadoCaso.CERRADO && seguimientosRestantes > 0;
    }
}
