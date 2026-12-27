package com.firegartmc.mdapl.menu;

import java.util.List;
import net.kyori.adventure.text.Component;

/** Pantalla con texto y una lista de botones. Cada elemento del cuerpo es un párrafo. */
public record MenuView(Component titulo, List<Component> cuerpo, List<Boton> botones, int columnas) {

    public record Boton(Component etiqueta, Runnable accion) {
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
