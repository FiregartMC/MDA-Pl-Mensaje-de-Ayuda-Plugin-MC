package com.firegartmc.mdapl;

import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.Respuestas;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

/** Guarda la última pantalla y permite usarla como lo haría una persona. */
final class MenuFalso implements MenuService {

    boolean seguro = true;
    private MenuView menu;
    private ConfirmView pregunta;
    private FormView formulario;

    @Override
    public void menu(Player jugador, MenuView vista) {
        limpiar();
        menu = vista;
    }

    @Override
    public void confirmar(Player jugador, ConfirmView vista) {
        limpiar();
        pregunta = vista;
    }

    @Override
    public void formulario(Player jugador, FormView vista) {
        limpiar();
        formulario = vista;
    }

    @Override
    public boolean escrituraSegura(Player jugador) {
        return seguro;
    }

    @Override
    public void olvidar(UUID jugador) {
        limpiar();
    }

    void limpiar() {
        menu = null;
        pregunta = null;
        formulario = null;
    }

    boolean vacio() {
        return menu == null && pregunta == null && formulario == null;
    }

    FormView formulario() {
        return formulario;
    }

    String titulo() {
        return plano(menu != null ? menu.titulo() : pregunta != null ? pregunta.titulo() : formulario.titulo());
    }

    String cuerpo() {
        List<Component> cuerpo = menu != null ? menu.cuerpo() : pregunta != null ? pregunta.cuerpo()
            : formulario.cuerpo();
        return cuerpo.stream().map(MenuFalso::plano).collect(Collectors.joining("\n"));
    }

    List<String> botones() {
        return menu.botones().stream().map(boton -> plano(boton.etiqueta())).toList();
    }

    /** Todo lo que se ve en la pantalla. */
    String todo() {
        String extra = menu != null ? String.join("\n", botones()) : formulario != null
            ? formulario.campos().stream().map(campo -> plano(campo.etiqueta()) + switch (campo) {
                case Campo.Texto t -> t.inicial().leer();
                case Campo.Opcion o -> o.valores().stream().map(v -> plano(v.etiqueta())).toList().toString();
            }).collect(Collectors.joining("\n")) : "";
        return titulo() + "\n" + cuerpo() + "\n" + extra;
    }

    void pulsar(String parte) {
        menu.botones().stream().filter(boton -> plano(boton.etiqueta()).contains(parte)).findFirst()
            .orElseThrow(() -> new AssertionError("No hay botón '" + parte + "' en " + botones())).accion().run();
    }

    void si() {
        pregunta.alAceptar().run();
    }

    void no() {
        pregunta.alRechazar().run();
    }

    /** Envía el formulario con sus valores iniciales, salvo los que se indiquen (clave, valor, ...). */
    void rellenar(String... cambios) {
        Respuestas respuestas = new Respuestas();
        for (Campo campo : formulario.campos()) {
            String nuevo = null;
            for (int i = 0; i < cambios.length; i += 2) {
                if (cambios[i].equals(campo.clave())) {
                    nuevo = cambios[i + 1];
                }
            }
            switch (campo) {
                case Campo.Texto t -> respuestas.conTexto(t.clave(), nuevo == null ? t.inicial().leer() : nuevo);
                case Campo.Opcion o -> respuestas.conOpcion(o.clave(), o.validar(nuevo));
            }
        }
        formulario.alEnviar().accept(respuestas);
    }

    static String plano(Component texto) {
        return PlainTextComponentSerializer.plainText().serialize(texto);
    }
}
