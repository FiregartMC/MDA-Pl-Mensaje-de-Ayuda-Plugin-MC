package com.firegartmc.mdapl.modelo;

public enum EstadoCaso {
    NUEVO,
    LEIDO,
    TOMADO,
    RESPONDIDO,
    CERRADO;

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
