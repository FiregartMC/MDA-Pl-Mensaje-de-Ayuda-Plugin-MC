package com.firegartmc.mdapl.config;

import java.util.List;
import java.util.Objects;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Pone al día config.yml y messages.yml cuando cambian los originales del plugin.
 *
 * <p>Compara el archivo del servidor con el original de su versión: lo que nadie tocó pasa a ser
 * lo nuevo y lo que alguien cambió se queda como estaba.
 */
public final class Actualizador {

    /** Versión de los archivos que trae el plugin. Los de 1.0.0 no llevaban número. */
    public static final int VERSION = 2;

    /** Listas sencillas que el dueño del servidor amplía, recorta u ordena a su gusto. */
    private static final List<String> LISTAS = List.of("temas", "reportar.motivos");
    private static final String PAISES = "emergencia.paises";

    private Actualizador() {
    }

    public static boolean haceFalta(ConfigurationSection usuario) {
        return !usuario.getKeys(false).isEmpty() && usuario.getInt("version", 1) < VERSION;
    }

    /**
     * Pasa a {@code nuevo} lo que el dueño cambió.
     *
     * @param usuario  el archivo del servidor
     * @param anterior el original de la versión que tenía
     * @param nuevo    el original de esta versión; queda como resultado, con sus comentarios
     * @return si había algún cambio que conservar
     */
    public static boolean fusionar(ConfigurationSection usuario, ConfigurationSection anterior,
                                   ConfigurationSection nuevo) {
        boolean cambios = false;
        for (String clave : usuario.getKeys(true)) {
            Object valor = usuario.get(clave);
            if (!(valor instanceof ConfigurationSection) && !clave.equals("version")
                && !Objects.equals(valor, anterior.get(clave))) {
                nuevo.set(clave, valor);
                cambios = true;
            }
        }
        for (String lista : LISTAS) {
            cambios |= copiarLista(usuario.getConfigurationSection(lista), anterior.getConfigurationSection(lista),
                nuevo.getConfigurationSection(lista));
        }
        ConfigurationSection paises = usuario.getConfigurationSection(PAISES);
        ConfigurationSection originales = anterior.getConfigurationSection(PAISES);
        if (paises != null && originales != null) {
            for (String pais : originales.getKeys(false)) {
                if (!paises.contains(pais)) {
                    nuevo.set(PAISES + "." + pais, null);
                    cambios = true;
                }
            }
        }
        // El aviso nuevo no lleva números. Si el dueño puso los suyos, sigue el texto que los muestra.
        for (String numero : List.of("emergencia.linea", "emergencia.emergencias")) {
            if (usuario.isSet(numero) && usuario.isSet("emergencia.mensaje")
                && !Objects.equals(usuario.get(numero), anterior.get(numero))) {
                nuevo.set("emergencia.mensaje", usuario.get("emergencia.mensaje"));
            }
        }
        return cambios;
    }

    /** Si el dueño cambió la lista, queda exactamente como la tenía, también en el orden. */
    private static boolean copiarLista(ConfigurationSection suya, ConfigurationSection original,
                                       ConfigurationSection nueva) {
        if (suya == null || original == null || nueva == null
            || List.copyOf(suya.getValues(false).entrySet()).equals(List.copyOf(original.getValues(false).entrySet()))) {
            return false;
        }
        for (String clave : nueva.getKeys(false)) {
            nueva.set(clave, null);
        }
        suya.getValues(false).forEach(nueva::set);
        return true;
    }
}
