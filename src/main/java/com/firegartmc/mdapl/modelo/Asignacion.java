package com.firegartmc.mdapl.modelo;

/** Quién lleva un caso, visto por quien lo consulta. No identifica a la otra persona. */
public enum Asignacion {
    NADIE,
    MIA,
    OTRA;

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
