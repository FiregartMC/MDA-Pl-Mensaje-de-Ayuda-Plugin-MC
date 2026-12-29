package com.firegartmc.mdapl.modelo;

import java.time.LocalDate;

/**
 * Renglón de una lista de casos.
 *
 * <p>La fecha va sin hora a propósito: la hora exacta ayudaría a deducir quién escribió.
 *
 * @param novedad hay algo sin ver para quien consulta la lista
 * @param pronto  quien escribió pidió que le lean pronto
 */
public record ResumenCaso(String codigo, String tema, TipoAyuda tipo, EstadoCaso estado, boolean novedad,
                          LocalDate fecha, boolean pronto) {
}
