package com.firegartmc.mdapl.modelo;

/** Filtros de la bandeja de escucha. */
public enum Filtro {
    /** Lo que espera a alguien: lo mismo que cuentan los avisos. */
    POR_ATENDER(null),
    TODOS(null),
    NUEVO(EstadoCaso.NUEVO),
    LEIDO(EstadoCaso.LEIDO),
    TOMADO(EstadoCaso.TOMADO),
    RESPONDIDO(EstadoCaso.RESPONDIDO),
    CERRADO(EstadoCaso.CERRADO),
    MIOS(null);

    private final EstadoCaso estado;

    Filtro(EstadoCaso estado) {
        this.estado = estado;
    }

    /** Estado que exige el filtro, o null si no filtra por estado. */
    public EstadoCaso estado() {
        return estado;
    }

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
