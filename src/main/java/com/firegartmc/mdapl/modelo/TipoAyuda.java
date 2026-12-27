package com.firegartmc.mdapl.modelo;

public enum TipoAyuda {
    LEER,
    CONSEJO;

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
