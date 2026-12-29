package com.firegartmc.mdapl.menu;

import com.firegartmc.mdapl.util.TextoPrivado;
import java.util.HashMap;
import java.util.Map;

/** Lo que el jugador puso en un formulario, ya limpio y validado. */
public final class Respuestas {

    private final Map<String, TextoPrivado> textos = new HashMap<>();
    private final Map<String, String> opciones = new HashMap<>();

    public Respuestas conTexto(String clave, String crudo) {
        textos.put(clave, TextoPrivado.de(crudo));
        return this;
    }

    public Respuestas conOpcion(String clave, String id) {
        opciones.put(clave, id);
        return this;
    }

    public Respuestas conInterruptor(String clave, boolean encendido) {
        return conOpcion(clave, Boolean.toString(encendido));
    }

    public boolean encendido(String clave) {
        return Boolean.parseBoolean(opciones.get(clave));
    }

    public TextoPrivado texto(String clave) {
        return textos.getOrDefault(clave, TextoPrivado.VACIO);
    }

    public String opcion(String clave) {
        return opciones.get(clave);
    }

    @Override
    public String toString() {
        return "Respuestas[]";
    }
}
