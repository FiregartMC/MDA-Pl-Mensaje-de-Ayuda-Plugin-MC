package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.Filtro;
import com.firegartmc.mdapl.modelo.ResultadoAccion;
import com.firegartmc.mdapl.modelo.ResultadoEnvio;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** plugin.yml, config.yml y messages.yml. */
class RecursosTest {

    private final YamlConfiguration mensajes = Escenario.recurso("messages.yml");

    @Test
    void losPermisosDelicadosNoSeDanSolos() {
        YamlConfiguration plugin = Escenario.recurso("plugin.yml");
        // Los puntos separan rutas en YAML de Bukkit, así que se lee la sección como mapa.
        String permisos = plugin.getConfigurationSection("permissions").getValues(true).toString();
        assertTrue(permisos.contains("buzon.escucha.default=false"), permisos);
        assertTrue(permisos.contains("buzon.supervisor.default=false"), permisos);
        assertEquals(List.of("floodgate"), plugin.getStringList("softdepend"));
        assertTrue(plugin.getStringList("depend").isEmpty());
        assertTrue(plugin.getStringList("libraries").getFirst().matches("org\\.xerial:sqlite-jdbc:\\d.*"));
        assertEquals("26.1", plugin.getString("api-version"));
    }

    @Test
    void existenTodosLosTextosQueUsaElCodigo() throws IOException {
        List<String> claves = new ArrayList<>();
        Pattern fija = Pattern.compile("\"([a-z-]+(?:\\.[a-z-]+)+)\"");
        List<String> secciones = List.copyOf(mensajes.getKeys(false));
        try (Stream<Path> archivos = Files.walk(Path.of("src/main/java"))) {
            for (Path archivo : archivos.filter(a -> a.toString().endsWith(".java")).toList()) {
                Matcher encontrada = fija.matcher(Files.readString(archivo));
                while (encontrada.find()) {
                    String clave = encontrada.group(1);
                    if (secciones.contains(clave.substring(0, clave.indexOf('.'))) && !archivo.endsWith("Ajustes.java")) {
                        claves.add(clave);
                    }
                }
            }
        }
        for (EstadoCaso estado : EstadoCaso.values()) {
            claves.add("estados." + estado.clave());
            claves.add("estados-jugador." + estado.clave());
        }
        for (TipoAyuda tipo : TipoAyuda.values()) {
            claves.add("tipos." + tipo.clave());
        }
        for (Filtro filtro : Filtro.values()) {
            claves.add("bandeja.filtros." + filtro.clave());
        }
        for (Asignacion asignacion : Asignacion.values()) {
            claves.add("caso.asignado." + asignacion.clave());
        }
        for (ResultadoAccion resultado : ResultadoAccion.values()) {
            claves.add("acciones." + resultado.clave());
        }
        for (ResultadoEnvio.Estado estado : ResultadoEnvio.Estado.values()) {
            if (estado != ResultadoEnvio.Estado.OK) {
                claves.add("limites." + estado.clave());
            }
        }
        for (String seccion : List.of("cerrar-caso", "bloquear")) {
            claves.addAll(List.of(seccion + ".titulo", seccion + ".texto", seccion + ".si"));
        }
        for (String accion : List.of("retirar", "descartar")) {
            claves.addAll(List.of("supervision." + accion + "-titulo", "supervision." + accion + "-texto"));
        }
        assertTrue(claves.size() > 100, "se encontraron " + claves.size());
        for (String clave : claves) {
            assertTrue(mensajes.isString(clave) || mensajes.isList(clave) || mensajes.isConfigurationSection(clave),
                "falta " + clave);
        }
    }

    @Test
    void elAvisoDeEmergenciaNoSePuedeQuitar() {
        RegistroSeguro registro = new RegistroSeguro(Logger.getAnonymousLogger());
        Textos textos = new Textos(mensajes, registro);
        String original = MenuFalso.plano(textos.emergencia(Ajustes.leer(Escenario.recurso("config.yml"))));
        assertTrue(original.endsWith("Este buzón no es para emergencias y puede tardar. En México: Línea de la Vida "
            + "800 911 2000, gratis, 24 horas. Peligro inmediato: 911"));

        YamlConfiguration vacia = new YamlConfiguration();
        vacia.set("emergencia.mensaje", "  ");
        assertEquals(original, MenuFalso.plano(textos.emergencia(Ajustes.leer(vacia))));

        YamlConfiguration otra = new YamlConfiguration();
        otra.set("emergencia.mensaje", "Llama a <linea> o <emergencias>");
        otra.set("emergencia.linea", "171");
        otra.set("emergencia.emergencias", "112");
        assertTrue(MenuFalso.plano(textos.emergencia(Ajustes.leer(otra))).endsWith("Llama a 171 o 112"));

        // Ni un formato equivocado puede ocultar los números.
        otra.set("emergencia.mensaje", "§cLlama a §l<linea></rojo> o <red>§<emergencias>");
        String roto = MenuFalso.plano(textos.emergencia(Ajustes.leer(otra)));
        assertTrue(roto.contains("171") && roto.contains("112"), roto);
    }

    @Test
    void losAjustesFueraDeRangoSeCorrigen() {
        YamlConfiguration rara = new YamlConfiguration();
        rara.set("limites.longitud-mensaje", 999_999);
        rara.set("privacidad.dias-retencion", 0);
        rara.set("menus.elementos-por-pagina", -3);
        Ajustes ajustes = Ajustes.leer(rara);
        assertEquals(4_000, ajustes.longitudMensaje());
        assertEquals(1, ajustes.limites().diasRetencion());
        assertEquals(1, ajustes.limites().porPagina());
        assertFalse(ajustes.temas().isEmpty());
    }

    @Test
    void cadaPaisTieneEmergenciasYAlgunaLinea() {
        for (var pais : Ajustes.leer(Escenario.recurso("config.yml")).paises()) {
            assertFalse(pais.emergencias().isBlank(), pais.nombre());
            assertFalse(pais.lineas().isEmpty(), pais.nombre());
        }
    }
}
