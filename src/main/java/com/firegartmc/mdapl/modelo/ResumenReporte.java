package com.firegartmc.mdapl.modelo;

import java.time.LocalDate;

public record ResumenReporte(long id, String codigo, String motivo, LocalDate fecha) {
}
