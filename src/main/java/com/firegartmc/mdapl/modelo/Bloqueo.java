package com.firegartmc.mdapl.modelo;

import java.time.LocalDate;

/**
 * Bloqueo de envíos, identificado solo por el caso que lo originó.
 *
 * @param vence null si no tiene fecha de fin
 */
public record Bloqueo(String codigo, LocalDate vence) {
}
