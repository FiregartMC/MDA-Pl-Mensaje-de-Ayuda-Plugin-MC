package com.firegartmc.mdapl.modelo;

import java.util.List;

/** Una página de resultados. La numeración empieza en 1. */
public record Pagina<T>(List<T> elementos, int numero, int total) {

    public Pagina {
        elementos = List.copyOf(elementos);
    }

    public boolean hayAnterior() {
        return numero > 1;
    }

    public boolean haySiguiente() {
        return numero < total;
    }
}
