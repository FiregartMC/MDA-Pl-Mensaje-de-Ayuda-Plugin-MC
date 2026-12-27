package com.firegartmc.mdapl.menu;

import java.util.List;
import net.kyori.adventure.text.Component;

/** Pantalla con dos respuestas. */
public record ConfirmView(Component titulo, List<Component> cuerpo, Component si, Component no, Runnable alAceptar,
                          Runnable alRechazar) {

    public ConfirmView {
        cuerpo = List.copyOf(cuerpo);
    }

    /** Sin contenido: el cuerpo puede llevar mensajes privados. */
    @Override
    public String toString() {
        return "ConfirmView[]";
    }
}
