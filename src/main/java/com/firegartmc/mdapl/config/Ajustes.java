package com.firegartmc.mdapl.config;

import com.firegartmc.mdapl.servicio.Limites;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.key.Key;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Contenido de config.yml ya comprobado.
 *
 * @param temas de clave a texto visible, en el orden del archivo
 */
public record Ajustes(Limites limites, int longitudMensaje, int longitudRespuesta, Avisos avisos, Funciones funciones,
                      Respiracion respiracion, String horario, Map<String, String> temas, String emergenciaMensaje,
                      String emergenciaLinea, String emergenciaNumero, boolean lineaSegunIdioma,
                      List<PaisAyuda> paises) {

    /**
     * Cuándo y cómo se avisa.
     *
     * @param retrasoSegundos se espera al azar hasta este tiempo antes de avisar al equipo
     * @param sonido          sonido de Minecraft, o vacío para que no suene
     */
    public record Avisos(int segundosTrasEntrar, int recordatorioMinutos, boolean mensajeNuevo, int retrasoSegundos,
                         boolean soloDisponibles, boolean barra, String sonido, float volumen, float tono) {

        /** Si hay un sonido elegido y su nombre es válido. */
        public boolean suena() {
            return !sonido.isBlank() && Key.parseable(sonido);
        }
    }

    /** Partes del buzón que se pueden apagar. */
    public record Funciones(boolean firmar, boolean prioridad, boolean valorar, boolean plantillas, boolean respirar) {
    }

    /** Segundos de cada paso de la pausa para respirar. */
    public record Respiracion(int vueltas, int inhalar, int sostener, int soltar) {
    }

    /** Texto original, que se usa si el del archivo está vacío: el aviso nunca puede faltar. */
    static final String MENSAJE_ORIGINAL = "Este buzón no es para emergencias y puede tardar. Si tú o alguien corre "
        + "peligro, llama al número de emergencias de tu país o busca a un adulto de confianza.";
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
            entero(config, "menus.elementos-por-pagina", 8, 1, 30),
            entero(config, "equipo.horas-para-devolver-caso", 48, 0, 8_760),
            entero(config, "equipo.dias-pausa", 7, 1, 365));
        Avisos avisos = new Avisos(
            entero(config, "avisos.segundos-tras-entrar", 5, 0, 600),
            entero(config, "avisos.recordatorio-equipo-minutos", 30, 0, 1_440),
            config.getBoolean("avisos.mensaje-nuevo", true),
            entero(config, "avisos.retraso-segundos", 10, 0, 600),
            config.getBoolean("avisos.solo-disponibles", false),
            config.getBoolean("avisos.barra-de-accion", true),
            config.getString("avisos.sonido", "block.note_block.chime"),
            Math.clamp((float) config.getDouble("avisos.volumen", 0.6), 0f, 1f),
            Math.clamp((float) config.getDouble("avisos.tono", 1.2), 0.5f, 2f));
        Funciones funciones = new Funciones(
            config.getBoolean("funciones.firmar-con-nombre", true),
            config.getBoolean("funciones.pedir-lectura-pronto", true),
            config.getBoolean("funciones.decir-si-ayudo", true),
            config.getBoolean("funciones.plantillas", true),
            config.getBoolean("funciones.respirar", true));
        Respiracion respiracion = new Respiracion(
            entero(config, "respirar.vueltas", 4, 1, 20),
            entero(config, "respirar.inhalar", 4, 1, 10),
            entero(config, "respirar.sostener", 2, 0, 10),
            entero(config, "respirar.soltar", 6, 1, 15));

        return new Ajustes(limites,
            entero(config, "limites.longitud-mensaje", 1_500, 1, LONGITUD_TOPE),
            entero(config, "limites.longitud-respuesta", 1_500, 1, LONGITUD_TOPE),
            avisos, funciones, respiracion,
            config.getString("equipo.horario", "").strip(),
            temas(config.getConfigurationSection("temas")),
            texto(config, "emergencia.mensaje", MENSAJE_ORIGINAL),
            texto(config, "emergencia.linea", LINEA_ORIGINAL),
            texto(config, "emergencia.emergencias", EMERGENCIAS_ORIGINAL),
            config.getBoolean("emergencia.linea-segun-idioma", true),
            paises(config.getConfigurationSection("emergencia.paises")));
    }

    /** El país que corresponde al idioma del juego, si hay uno con línea breve y no está apagado. */
    public Optional<PaisAyuda> paisSegun(Locale idioma) {
        return !lineaSegunIdioma ? Optional.empty()
            : paises.stream().filter(pais -> !pais.breve().isBlank() && pais.corresponde(idioma)).findFirst();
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
                        pais.getString("emergencias", EMERGENCIAS_ORIGINAL), pais.getStringList("idiomas"),
                        pais.getString("breve", ""), pais.getStringList("lineas")));
                }
            }
        }
        return List.copyOf(paises);
    }
}
