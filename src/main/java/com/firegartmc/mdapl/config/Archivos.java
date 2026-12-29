package com.firegartmc.mdapl.config;

import com.firegartmc.mdapl.util.RegistroSeguro;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import org.bukkit.configuration.file.YamlConfiguration;

/** Lee los archivos .yml de la carpeta del plugin. Crea los que falten y pone al día los antiguos. */
public final class Archivos {

    /** Para que los textos largos queden en un solo renglón al guardar. */
    private static final int SIN_CORTAR = 10_000;

    private final Path carpeta;
    private final Function<String, InputStream> recursos;
    private final RegistroSeguro registro;

    /** @param recursos abre un archivo de los que trae el plugin */
    public Archivos(Path carpeta, Function<String, InputStream> recursos, RegistroSeguro registro) {
        this.carpeta = carpeta;
        this.recursos = recursos;
        this.registro = registro;
    }

    /** El archivo del servidor; lo que le falte se toma del original. */
    public YamlConfiguration leer(String nombre) {
        Path archivo = carpeta.resolve(nombre);
        try {
            if (Files.notExists(archivo)) {
                copiarOriginal(nombre, archivo);
            }
            YamlConfiguration leido = YamlConfiguration.loadConfiguration(archivo.toFile());
            leido.setDefaults(original(nombre));
            return leido;
        } catch (IOException | UncheckedIOException error) {
            registro.error("leer la configuración; se usa la original", error);
            return original(nombre);
        }
    }

    /**
     * Si el archivo es de una versión anterior del plugin, lo pone al día sin perder lo que haya
     * cambiado el dueño del servidor. Antes guarda una copia.
     */
    public void actualizar(String nombre) {
        Path archivo = carpeta.resolve(nombre);
        if (Files.notExists(archivo)) {
            return;
        }
        YamlConfiguration usuario = YamlConfiguration.loadConfiguration(archivo.toFile());
        if (!Actualizador.haceFalta(usuario)) {
            return;
        }
        try {
            String base = nombre.replace(".yml", "");
            Path copia = copiaLibre(base);
            Files.createDirectories(copia.getParent());
            Files.copy(archivo, copia);
            YamlConfiguration nuevo = original(nombre);
            if (Actualizador.fusionar(usuario, original("anteriores/" + base + "-1.yml"), nuevo)) {
                nuevo.options().width(SIN_CORTAR);
                nuevo.save(archivo.toFile());
            } else {
                copiarOriginal(nombre, archivo);
            }
            registro.info("Se actualizó " + nombre + " conservando tus cambios. La copia del anterior está en "
                + "la carpeta copias.");
        } catch (IOException | UncheckedIOException error) {
            registro.error("actualizar la configuración; se usa la que había", error);
        }
    }

    private Path copiaLibre(String base) {
        for (int i = 1; ; i++) {
            Path copia = carpeta.resolve("copias").resolve(base + "-" + i + ".yml");
            if (Files.notExists(copia)) {
                return copia;
            }
        }
    }

    private YamlConfiguration original(String nombre) {
        try (Reader lector = new InputStreamReader(recursos.apply(nombre), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(lector);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void copiarOriginal(String nombre, Path destino) throws IOException {
        Files.createDirectories(carpeta);
        try (InputStream original = recursos.apply(nombre)) {
            Files.write(destino, original.readAllBytes());
        }
    }
}
