package com.firegartmc.mdapl.config;

import com.firegartmc.mdapl.util.RegistroSeguro;
import java.util.List;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Textos de messages.yml.
 *
 * <p>Los datos variables entran con {@link #dato}, que no interpreta formato: así nadie puede
 * meter etiquetas de MiniMessage en un nombre o un mensaje.
 */
public final class Textos {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern CODIGOS_ANTIGUOS = Pattern.compile("§[0-9a-fk-orxA-FK-ORX]?");

    private final ConfigurationSection archivo;
    private final RegistroSeguro registro;

    public Textos(ConfigurationSection archivo, RegistroSeguro registro) {
        this.archivo = archivo;
        this.registro = registro;
    }

    public static TagResolver dato(String nombre, String valor) {
        return Placeholder.unparsed(nombre, valor);
    }

    public static TagResolver dato(String nombre, long valor) {
        return Placeholder.unparsed(nombre, Long.toString(valor));
    }

    /** Texto ya formado, por ejemplo otro de messages.yml. */
    public static TagResolver dato(String nombre, Component valor) {
        return Placeholder.component(nombre, valor);
    }

    /** Un texto; si en el archivo es una lista, sus renglones se unen. */
    public Component de(String clave, TagResolver... datos) {
        String crudo = archivo.isList(clave) ? String.join("\n", archivo.getStringList(clave))
            : archivo.getString(clave);
        return crudo == null ? Component.text(clave) : formatear(crudo, clave, datos);
    }

    /** Los renglones de una lista, cada uno como párrafo aparte. */
    public List<Component> parrafos(String clave, TagResolver... datos) {
        if (!archivo.isList(clave)) {
            return List.of(de(clave, datos));
        }
        return archivo.getStringList(clave).stream().map(linea -> formatear(linea, clave, datos)).toList();
    }

    /** Subclaves de una sección, en el orden del archivo. */
    public List<String> claves(String seccion) {
        ConfigurationSection encontrada = archivo.getConfigurationSection(seccion);
        return encontrada == null ? List.of() : List.copyOf(encontrada.getKeys(false));
    }

    public Component emergencia(Ajustes ajustes) {
        Component mensaje = formatear(ajustes.emergenciaMensaje(), "emergencia.mensaje",
            dato("linea", ajustes.emergenciaLinea()), dato("emergencias", ajustes.emergenciaNumero()));
        return de("general.aviso-emergencia", dato("mensaje", mensaje));
    }

    private Component formatear(String crudo, String clave, TagResolver... datos) {
        try {
            return MINI.deserialize(crudo, datos);
        } catch (RuntimeException error) {
            // MiniMessage rechaza los códigos antiguos con §. Se quitan solo esos: los datos, como
            // los números de ayuda, tienen que seguir viéndose.
            registro.aviso("El texto '" + clave + "' usa códigos con §, que no son válidos; se muestra sin ellos.");
            return MINI.deserialize(CODIGOS_ANTIGUOS.matcher(crudo).replaceAll(""), datos);
        }
    }
}
