package com.firegartmc.mdapl.modelo;

/** Qué hace supervisión con una respuesta reportada. */
public enum Resolucion {
    /** Se oculta la respuesta y el caso vuelve a la bandeja, donde lo verá otra persona. */
    RETIRAR,
    /** Además, quien respondió deja de atender casos unos días. Supervisión no sabe quién es. */
    PAUSAR,
    /** La respuesta se queda como está. */
    DESCARTAR;

    /** Nombre que se usa en messages.yml. */
    public String clave() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
