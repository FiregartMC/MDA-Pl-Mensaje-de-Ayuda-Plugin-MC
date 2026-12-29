package com.firegartmc.mdapl.menu;

/**
 * Dibujo de un botón o un párrafo. Todo es del juego sin modificar, sin paquete de recursos.
 *
 * @param simbolo se ve en los botones de Java
 * @param java    objeto que acompaña a un párrafo en Java, como writable_book
 * @param bedrock textura del juego para los botones de Bedrock, como textures/items/paper
 */
public record Icono(String simbolo, String java, String bedrock) {

    public static final Icono NINGUNO = new Icono("", "", "");
}
