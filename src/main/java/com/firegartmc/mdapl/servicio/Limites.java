package com.firegartmc.mdapl.servicio;

/** Límites que aplica el servicio. Un valor 0 desactiva ese límite. */
public record Limites(int casosPorDia, int esperaSegundos, int casosAbiertos, int seguimientos, int diasBloqueo,
                      int diasRetencion, int porPagina) {
}
