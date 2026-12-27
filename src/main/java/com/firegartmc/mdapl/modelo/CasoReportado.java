package com.firegartmc.mdapl.modelo;

import java.util.List;

/** Un caso reportado, visto por supervisión. No dice quién escribió ni quién respondió. */
public record CasoReportado(long reporteId, String motivo, long mensajeReportado, ResumenCaso resumen,
                            List<Mensaje> mensajes) {

    public CasoReportado {
        mensajes = List.copyOf(mensajes);
    }
}
