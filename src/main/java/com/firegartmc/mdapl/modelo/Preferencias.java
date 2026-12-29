package com.firegartmc.mdapl.modelo;

/**
 * Qué avisos quiere recibir una persona.
 *
 * @param avisos novedades de sus propios mensajes
 * @param equipo mensajes por atender, para quien escucha o supervisa
 * @param sonido si los avisos suenan
 */
public record Preferencias(boolean avisos, boolean equipo, boolean sonido) {

    public static final Preferencias INICIALES = new Preferencias(true, true, true);
}
