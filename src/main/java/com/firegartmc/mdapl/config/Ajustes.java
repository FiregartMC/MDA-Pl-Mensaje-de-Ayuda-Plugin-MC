package com.firegartmc.mdapl.config;

import com.firegartmc.mdapl.servicio.Limites;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Contenido de config.yml ya comprobado.
 *
 * @param temas de clave a texto visible, en el orden del archivo
 */
public record Ajustes(Limites limites, int longitudMensaje, int longitudRespuesta, int segundosTrasEntrar,
                      int recordatorioMinutos, Map<String, String> temas, String emergenciaMensaje,
                      String emergenciaLinea, String emergenciaNumero, List<PaisAyuda> paises) {

    /** Texto original, que se usa si el del archivo está vacío: el aviso nunca puede faltar. */
    static final String MENSAJE_ORIGINAL = "Este buzón no es para emergencias y puede tardar. En México: "
        + "Línea de la Vida <linea>, gratis, 24 horas. Peligro inmediato: <emergencias>";
    static final String LINEA_ORIGINAL = "800 911 2000";
    static final String EMERGENCIAS_ORIGINAL = "911";

    /** Tope para que el texto quepa en la respuesta de un diálogo (32 KB). */
    private static final int LONGITUD_TOPE = 4_000;

    public static Ajustes leer(ConfigurationSection config) {
        Limites limites = new Limites(
            entero(config, "limites.casos-por-dia", 3, 0, 1_000),
            entero(config, "limites.espera-segundos", 60, 0, 86_400),
            entero(config, "limites.casos-abiertos", 3, 0, 1_000),
            entero(config, "limites.seguimientos-por-caso", 2, 0, 100),
            entero(config, "bloqueos.dias", 7, 0, 3_650),
            entero(config, "privacidad.dias-retencion", 30, 1, 3_650),
            entero(config, "menus.elementos-por-pagina", 8, 1, 30));

        return new Ajustes(limites,
            entero(config, "limites.longitud-mensaje", 1_500, 1, LONGITUD_TOPE),
            entero(config, "limites.longitud-respuesta", 1_500, 1, LONGITUD_TOPE),
            entero(config, "avisos.segundos-tras-entrar", 5, 0, 600),
            entero(config, "avisos.recordatorio-equipo-minutos", 15, 0, 1_440),
            temas(config.getConfigurationSection("temas")),
            texto(config, "emergencia.mensaje", MENSAJE_ORIGINAL),
            texto(config, "emergencia.linea", LINEA_ORIGINAL),
            texto(config, "emergencia.emergencias", EMERGENCIAS_ORIGINAL),
            paises(config.getConfigurationSection("emergencia.paises")));
    }

    private static int entero(ConfigurationSection config, String ruta, int original, int minimo, int maximo) {
        return Math.clamp(config.getInt(ruta, original), minimo, maximo);
    }

    private static String texto(ConfigurationSection config, String ruta, String original) {
        String valor = config.getString(ruta);
        return valor == null || valor.isBlank() ? original : valor;
    }

    private static Map<String, String> temas(ConfigurationSection seccion) {
        Map<String, String> temas = new LinkedHashMap<>();
        if (seccion != null) {
            for (String clave : seccion.getKeys(false)) {
                temas.put(clave, seccion.getString(clave, clave));
            }
        }
        if (temas.isEmpty()) {
            temas.put("otro", "Otro tema");
        }
        return Collections.unmodifiableMap(temas);
    }

    private static List<PaisAyuda> paises(ConfigurationSection seccion) {
        List<PaisAyuda> paises = new ArrayList<>();
        if (seccion != null) {
            for (String clave : seccion.getKeys(false)) {
                ConfigurationSection pais = seccion.getConfigurationSection(clave);
                if (pais != null) {
                    paises.add(new PaisAyuda(pais.getString("nombre", clave),
                        pais.getString("emergencias", EMERGENCIAS_ORIGINAL), pais.getStringList("lineas")));
                }
            }
        }
        return List.copyOf(paises);
    }
}
