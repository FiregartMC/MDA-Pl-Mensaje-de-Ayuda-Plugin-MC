package com.firegartmc.mdapl.modelo;

import java.time.Duration;

/**
 * Totales del buzón, sin nada que señale a una persona o un caso.
 *
 * @param primeraRespuesta tiempo habitual (mediana) hasta la primera respuesta, o null si no hay ninguna
 */
public record Estadisticas(int esperando, int enAtencion, int respondidos, int cerrados, int ayudo, int noAyudo,
                           Duration primeraRespuesta) {
}
