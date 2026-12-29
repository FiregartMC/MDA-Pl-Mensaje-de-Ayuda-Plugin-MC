package com.firegartmc.mdapl.config;

import java.util.List;
import java.util.Locale;

/**
 * Números de ayuda de un país, tal como están en config.yml.
 *
 * @param idiomas idiomas del juego que se usan en ese país, como es_mx
 * @param breve   la línea principal en pocas palabras, o vacío
 */
public record PaisAyuda(String nombre, String emergencias, List<String> idiomas, String breve, List<String> lineas) {

    public PaisAyuda {
        idiomas = List.copyOf(idiomas);
        lineas = List.copyOf(lineas);
    }

    public boolean corresponde(Locale idioma) {
        return idioma != null && idiomas.stream().anyMatch(idioma.toString()::equalsIgnoreCase);
    }
}
