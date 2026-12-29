package com.firegartmc.mdapl.menu;

import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * Muestra pantallas sin que el resto del plugin sepa si el jugador usa Java o Bedrock.
 *
 * <p>Los flujos describen cada pantalla una sola vez y las dos implementaciones la dibujan, de
 * modo que ambas plataformas tienen siempre las mismas funciones. Los métodos se llaman desde
 * el hilo principal, y las acciones de las pantallas también se ejecutan en él.
 */
public interface MenuService {

    /** Texto con botones. */
    void menu(Player jugador, MenuView vista);

    /** Pregunta con dos respuestas. */
    void confirmar(Player jugador, ConfirmView vista);

    /** Cuadros de texto y opciones. */
    void formulario(Player jugador, FormView vista);

    /** false si lo que escriba el jugador podría acabar en los registros del servidor. */
    boolean escrituraSegura(Player jugador);

    /** Quita la pantalla que tenga abierta, si la hay, sin mostrar otra. */
    void cerrar(Player jugador);

    /** Olvida lo que estuviera abierto, incluido cualquier borrador. */
    void olvidar(UUID jugador);
}
