package com.firegartmc.mdapl.modelo;

/** Resultado de una acción del equipo sobre un caso. */
public enum ResultadoAccion {
    OK,
    NO_EXISTE,
    YA_TOMADO,
    NO_ES_TUYO,
    CERRADO;

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
