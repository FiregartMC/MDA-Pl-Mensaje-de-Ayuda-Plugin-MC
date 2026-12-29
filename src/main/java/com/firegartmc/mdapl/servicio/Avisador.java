package com.firegartmc.mdapl.servicio;

import java.util.UUID;

/** A quién hay que avisar de qué. El servicio llama a estos métodos en el hilo de la base de datos. */
public interface Avisador {

    /** Hay algo nuevo en los mensajes de quien escribió. */
    void autor(UUID autor);

    /** Un caso espera a alguien del equipo. */
    void equipo(String codigo);

    /** A esta persona del equipo le pasaron un caso. */
    void pasado(UUID persona);

    /** Hay una respuesta reportada. */
    void supervision();

    /** Supervisión apartó a esta persona del equipo por unos días. */
    void pausada(UUID persona);
}
