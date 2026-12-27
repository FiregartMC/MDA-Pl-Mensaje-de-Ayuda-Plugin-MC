package com.firegartmc.mdapl.config;

import java.util.List;

/** Números de ayuda de un país, tal como están en config.yml. */
public record PaisAyuda(String nombre, String emergencias, List<String> lineas) {

    public PaisAyuda {
        lineas = List.copyOf(lineas);
    }
}
