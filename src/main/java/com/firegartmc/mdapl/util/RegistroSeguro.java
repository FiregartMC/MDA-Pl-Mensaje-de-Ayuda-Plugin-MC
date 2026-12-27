package com.firegartmc.mdapl.util;

import java.sql.SQLException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.logging.Logger;

/**
 * Única salida a consola del plugin.
 *
 * <p>De un error escribe la operación, el tipo y la línea, pero nunca su mensaje ni su traza
 * completa: el mensaje de una excepción ajena puede incluir lo que escribió una persona.
 */
public final class RegistroSeguro {

    private static final String PAQUETE = "com.firegartmc.mdapl";

    private final Logger salida;

    public RegistroSeguro(Logger salida) {
        this.salida = salida;
    }

    /** Para textos fijos del plugin. No pasar aquí datos de jugadores. */
    public void info(String textoFijo) {
        salida.info(textoFijo);
    }

    /** Para textos fijos del plugin. No pasar aquí datos de jugadores. */
    public void aviso(String textoFijo) {
        salida.warning(textoFijo);
    }

    public void error(String operacion, Throwable error) {
        Throwable causa = desenvolver(error);
        StringBuilder linea = new StringBuilder("Error interno al ").append(operacion)
            .append(" [").append(causa.getClass().getName());
        if (causa instanceof SQLException sql) {
            linea.append(", código ").append(sql.getErrorCode());
        }
        for (StackTraceElement paso : causa.getStackTrace()) {
            if (paso.getClassName().startsWith(PAQUETE)) {
                linea.append(", en ").append(paso.getFileName()).append(':').append(paso.getLineNumber());
                break;
            }
        }
        salida.severe(linea.append("]. El detalle se omite por privacidad.").toString());
    }

    /**
     * Ejecuta sin dejar escapar ningún error.
     *
     * <p>Si un error saliera de aquí, Paper o Floodgate lo registrarían completo, y algunas
     * versiones de Paper añaden el paquete recibido, que contiene el texto del jugador.
     *
     * @return false si falló
     */
    public boolean proteger(String operacion, Runnable tarea) {
        try {
            tarea.run();
            return true;
        } catch (Throwable error) {
            error(operacion, error);
            return false;
        }
    }

    private static Throwable desenvolver(Throwable error) {
        Throwable actual = error;
        while ((actual instanceof CompletionException || actual instanceof ExecutionException)
            && actual.getCause() != null) {
            actual = actual.getCause();
        }
        return actual;
    }
}
