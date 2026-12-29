package com.firegartmc.mdapl.modelo;

/** Lo que dijo quien escribió sobre las respuestas que recibió. */
public enum Valoracion {
    SIN_DECIR,
    AYUDO,
    NO_AYUDO;

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
