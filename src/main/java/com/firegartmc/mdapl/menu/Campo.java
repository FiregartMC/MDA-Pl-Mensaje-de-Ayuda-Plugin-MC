package com.firegartmc.mdapl.menu;

import com.firegartmc.mdapl.util.TextoPrivado;
import java.util.List;
import net.kyori.adventure.text.Component;

/** Campo de un formulario. La clave solo puede llevar letras, números y guion bajo. */
public sealed interface Campo {

    String clave();

    Component etiqueta();

    /** Cuadro de texto. El máximo es orientativo: quien recibe la respuesta debe comprobarlo. */
    record Texto(String clave, Component etiqueta, Component pista, TextoPrivado inicial, int maximo)
        implements Campo {
    }

    /** Una opción a elegir. */
    record Opcion(String clave, Component etiqueta, List<Valor> valores, int inicial) implements Campo {

        public Opcion {
            valores = List.copyOf(valores);
        }

        /** Convierte lo que envió el cliente en un valor válido. */
        public String validar(String id) {
            for (Valor valor : valores) {
                if (valor.id().equals(id)) {
                    return id;
                }
            }
            return valores.get(inicial).id();
        }

        /** Igual que {@link #validar}, para clientes que envían la posición. */
        public String enPosicion(int posicion) {
            return valores.get(posicion >= 0 && posicion < valores.size() ? posicion : inicial).id();
        }
    }

    /** Algo que se enciende o se apaga. */
    record Interruptor(String clave, Component etiqueta, boolean inicial) implements Campo {
    }

    record Valor(String id, Component etiqueta) {
    }
}
