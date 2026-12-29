package com.firegartmc.mdapl.servicio;

/**
 * Límites que aplica el servicio. Un valor 0 desactiva ese límite.
 *
 * @param horasAbandono horas que puede estar un caso tomado sin respuesta antes de volver a la bandeja
 * @param diasPausa     días que supervisión aparta a quien dio una respuesta que hubo que retirar
 */
public record Limites(int casosPorDia, int esperaSegundos, int casosAbiertos, int seguimientos, int diasBloqueo,
                      int diasRetencion, int porPagina, int horasAbandono, int diasPausa) {
}
