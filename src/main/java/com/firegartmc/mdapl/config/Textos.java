package com.firegartmc.mdapl.config;

import com.firegartmc.mdapl.util.RegistroSeguro;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Textos de messages.yml.
 *
 * <p>Los datos variables entran con {@link #dato}, que no interpreta formato: así nadie puede
 * meter etiquetas de MiniMessage en un nombre o un mensaje.
 *
 * <p>En todos los textos valen {@code <prefijo>} y los colores de la paleta, como
 * {@code <principal>}.
 */
public final class Textos {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern CODIGOS_ANTIGUOS = Pattern.compile("§[0-9a-fk-orxA-FK-ORX]?");
    private static final Pattern NOMBRE_DE_COLOR = Pattern.compile("[a-z0-9_-]+");

    private final ConfigurationSection archivo;
    private final RegistroSeguro registro;
    private final TagResolver comunes;

    public Textos(ConfigurationSection archivo, RegistroSeguro registro) {
        this.archivo = archivo;
        this.registro = registro;
        TagResolver colores = paleta();
        this.comunes = TagResolver.resolver(colores, dato("prefijo", formatear(crudo("prefijo"), "prefijo", colores)));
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

    public boolean existe(String clave) {
        return archivo.isString(clave) || archivo.isList(clave);
    }

    /** Un texto; si en el archivo es una lista, sus renglones se unen. */
    public Component de(String clave, TagResolver... datos) {
        String crudo = archivo.isList(clave) ? String.join("\n", archivo.getStringList(clave))
            : archivo.getString(clave);
        return crudo == null ? Component.text(clave) : conComunes(crudo, clave, datos);
    }

    /** Los renglones de una lista, cada uno como párrafo aparte. */
    public List<Component> parrafos(String clave, TagResolver... datos) {
        if (!archivo.isList(clave)) {
            return List.of(de(clave, datos));
        }
        return archivo.getStringList(clave).stream().map(linea -> conComunes(linea, clave, datos)).toList();
    }

    /** Un texto tal como está en el archivo, para lo que se va a editar y no a mostrar. */
    public String crudo(String clave) {
        String valor = archivo.getString(clave);
        return valor == null ? "" : valor;
    }

    /** Subclaves de una sección, en el orden del archivo. Si la sección entera falta, las del original. */
    public List<String> claves(String seccion) {
        return List.copyOf(archivo.isSet(seccion) ? subclaves(archivo, seccion) : originales(seccion));
    }

    private Set<String> originales(String seccion) {
        Configuration raiz = archivo.getRoot();
        return raiz == null || raiz.getDefaults() == null ? Set.of() : subclaves(raiz.getDefaults(), seccion);
    }

    private static Set<String> subclaves(ConfigurationSection archivo, String seccion) {
        ConfigurationSection encontrada = archivo.getConfigurationSection(seccion);
        return encontrada == null ? Set.of() : encontrada.getKeys(false);
    }

    public Component emergencia(Ajustes ajustes) {
        Component mensaje = conComunes(ajustes.emergenciaMensaje(), "emergencia.mensaje",
            dato("linea", ajustes.emergenciaLinea()), dato("emergencias", ajustes.emergenciaNumero()));
        return de("general.aviso-emergencia", dato("mensaje", mensaje));
    }

    private TagResolver paleta() {
        TagResolver.Builder colores = TagResolver.builder();
        // Los originales siempre están: los usan los demás textos.
        Set<String> nombres = new LinkedHashSet<>(originales("paleta"));
        nombres.addAll(claves("paleta"));
        for (String nombre : nombres) {
            String valor = crudo("paleta." + nombre);
            TextColor color = valor.startsWith("#") ? TextColor.fromHexString(valor) : NamedTextColor.NAMES.value(valor);
            if (!NOMBRE_DE_COLOR.matcher(nombre).matches()) {
                registro.aviso("Un color de la paleta de messages.yml tiene un nombre no válido y se ignora. "
                    + "Usa solo minúsculas, números y guiones.");
                continue;
            }
            if (color == null) {
                registro.aviso("El color '" + nombre + "' de messages.yml no es válido; se usa blanco. "
                    + "Escríbelo como #8ec5ff o con su nombre en inglés.");
                color = NamedTextColor.WHITE;
            }
            colores.resolver(Placeholder.styling(nombre, color));
        }
        return colores.build();
    }

    private Component conComunes(String crudo, String clave, TagResolver... datos) {
        return formatear(crudo, clave, TagResolver.resolver(comunes, TagResolver.resolver(datos)));
    }

    private Component formatear(String crudo, String clave, TagResolver datos) {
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
