package com.firegartmc.mdapl.config;

import com.firegartmc.mdapl.menu.Icono;
import org.bukkit.configuration.ConfigurationSection;

/** Contenido de iconos.yml. Lo que falte o esté apagado se ve sin dibujo. */
public final class Iconos {

    private final ConfigurationSection archivo;

    public Iconos(ConfigurationSection archivo) {
        this.archivo = archivo;
    }

    public Icono de(String clave) {
        return leer("menus." + clave);
    }

    public Icono tema(String clave) {
        Icono propio = leer("temas." + clave);
        return propio.equals(Icono.NINGUNO) ? leer("temas.otro") : propio;
    }

    private Icono leer(String ruta) {
        return archivo.getBoolean("activados", true)
            ? new Icono(valor(ruta + ".simbolo"), valor(ruta + ".java"), valor(ruta + ".bedrock")) : Icono.NINGUNO;
    }

    private String valor(String ruta) {
        String valor = archivo.getString(ruta);
        return valor == null ? "" : valor.strip();
    }
}
