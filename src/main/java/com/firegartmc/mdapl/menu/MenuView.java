package com.firegartmc.mdapl.menu;

import java.util.List;
import net.kyori.adventure.text.Component;

/** Pantalla con texto y una lista de botones. Cada elemento del cuerpo es un párrafo. */
public record MenuView(Component titulo, List<Parrafo> cuerpo, List<Boton> botones, int columnas) {

    /** @param detalle explicación corta, o null: en Java sale al pasar el ratón y en Bedrock, debajo */
    public record Boton(Icono icono, Component etiqueta, Component detalle, Runnable accion) {
    }

    public MenuView {
        cuerpo = List.copyOf(cuerpo);
        botones = List.copyOf(botones);
    }

    /** Sin contenido: el cuerpo puede llevar mensajes privados. */
    @Override
    public String toString() {
        return "MenuView[botones=" + botones.size() + "]";
    }
}
