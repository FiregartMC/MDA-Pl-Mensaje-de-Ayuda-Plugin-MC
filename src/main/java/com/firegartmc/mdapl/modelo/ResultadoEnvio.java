package com.firegartmc.mdapl.modelo;

/**
 * Resultado de comprobar o hacer un envío.
 *
 * @param codigo código del caso si se envió, o null
 * @param dato   segundos de espera o límite alcanzado, según el estado
 */
public record ResultadoEnvio(Estado estado, String codigo, long dato) {

    public enum Estado {
        OK,
        BLOQUEADO,
        ESPERA,
        LIMITE_DIARIO,
        CASOS_ABIERTOS,
        SIN_SEGUIMIENTOS,
        NO_DISPONIBLE;

        /** Nombre que se usa en messages.yml. */
        public String clave() {
            return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        }
    }

    public static ResultadoEnvio ok(String codigo) {
        return new ResultadoEnvio(Estado.OK, codigo, 0);
    }

    public static ResultadoEnvio no(Estado estado, long dato) {
        return new ResultadoEnvio(estado, null, dato);
    }

    public boolean correcto() {
        return estado == Estado.OK;
    }
}
