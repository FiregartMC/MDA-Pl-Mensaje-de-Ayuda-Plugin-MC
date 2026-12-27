package com.firegartmc.mdapl.menu;

import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;

/** Pantalla con campos para rellenar. */
public record FormView(Component titulo, List<Component> cuerpo, List<Campo> campos, Component enviar,
                       Component cancelar, Consumer<Respuestas> alEnviar, Runnable alCancelar) {

    public FormView {
        cuerpo = List.copyOf(cuerpo);
        campos = List.copyOf(campos);
    }

    /** Sin contenido: los campos pueden llevar un borrador. */
    @Override
    public String toString() {
        return "FormView[campos=" + campos.size() + "]";
    }
}
