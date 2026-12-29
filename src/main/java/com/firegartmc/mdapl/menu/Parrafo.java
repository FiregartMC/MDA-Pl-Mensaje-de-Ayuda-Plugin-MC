package com.firegartmc.mdapl.menu;

import net.kyori.adventure.text.Component;

/** Un párrafo del cuerpo de una pantalla. */
public record Parrafo(Icono icono, Component texto) {

    public static Parrafo de(Component texto) {
        return new Parrafo(Icono.NINGUNO, texto);
    }

    /** Sin contenido: puede ser un mensaje privado. */
    @Override
    public String toString() {
        return "Parrafo[]";
    }
}
