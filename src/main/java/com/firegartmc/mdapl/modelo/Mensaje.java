package com.firegartmc.mdapl.modelo;

import com.firegartmc.mdapl.util.TextoPrivado;

/**
 * Un mensaje de la conversación.
 *
 * @param delEquipo true si lo escribió el equipo de escucha; no dice qué persona
 * @param revision  situación del reporte, si el jugador reportó esta respuesta
 */
public record Mensaje(long id, boolean delEquipo, TextoPrivado texto, boolean retirado, Revision revision) {

    public enum Revision {
        SIN_REPORTE,
        PENDIENTE,
        REVISADO
    }

    public boolean sePuedeReportar() {
        return delEquipo && !retirado && revision == Revision.SIN_REPORTE;
    }
}
