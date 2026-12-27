package com.firegartmc.mdapl.util;

import java.util.regex.Pattern;

/**
 * Texto escrito por una persona (testimonio o respuesta).
 *
 * <p>Es una clase aparte, y no un String, para que un registro o una excepción que lo concatene
 * por descuido escriba "[texto privado]" y no el contenido. Solo {@link #leer()} lo entrega.
 */
public final class TextoPrivado {

    public static final TextoPrivado VACIO = new TextoPrivado("");

    /** Caracteres de control, salvo el salto de línea, y el signo de formato de Minecraft. */
    private static final Pattern NO_IMPRIMIBLES = Pattern.compile("[\\p{Cc}§&&[^\\n]]");
    private static final Pattern SALTOS_DE_MAS = Pattern.compile("\\n{3,}");

    private final String valor;

    private TextoPrivado(String valor) {
        this.valor = valor;
    }

    /** Limpia solo el formato; nunca rechaza ni modifica el contenido. */
    public static TextoPrivado de(String crudo) {
        if (crudo == null) {
            return VACIO;
        }
        String limpio = crudo.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
        limpio = NO_IMPRIMIBLES.matcher(limpio).replaceAll("");
        limpio = SALTOS_DE_MAS.matcher(limpio).replaceAll("\n\n");
        return new TextoPrivado(limpio.strip());
    }

    public String leer() {
        return valor;
    }

    public int longitud() {
        return valor.length();
    }

    public boolean vacio() {
        return valor.isEmpty();
    }

    @Override
    public boolean equals(Object otro) {
        return otro instanceof TextoPrivado t && t.valor.equals(valor);
    }

    @Override
    public int hashCode() {
        return valor.hashCode();
    }

    @Override
    public String toString() {
        return "[texto privado]";
    }
}
