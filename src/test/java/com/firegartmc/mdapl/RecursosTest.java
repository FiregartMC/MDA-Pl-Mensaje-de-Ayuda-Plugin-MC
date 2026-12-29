package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Iconos;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.menu.Icono;
import com.firegartmc.mdapl.modelo.Asignacion;
import com.firegartmc.mdapl.modelo.EstadoCaso;
import com.firegartmc.mdapl.modelo.Filtro;
import com.firegartmc.mdapl.modelo.Resolucion;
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
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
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
        for (Resolucion resolucion : Resolucion.values()) {
            String accion = resolucion.clave();
            claves.addAll(List.of("supervision." + accion, "supervision." + accion + "-titulo", "supervision." + accion + "-texto"));
        }
        for (String aviso : mensajes.getConfigurationSection("barra").getKeys(false)) {
            claves.add("chat." + aviso);
        }
        claves.addAll(List.of("caso.ayudo", "caso.no-ayudo"));
        assertTrue(claves.size() > 100, "se encontraron " + claves.size());
        for (String clave : claves) {
            assertTrue(mensajes.isString(clave) || mensajes.isList(clave) || mensajes.isConfigurationSection(clave),
                "falta " + clave);
        }
    }

    @Test
    void existenTodosLosDibujosQueUsaElCodigo() throws IOException {
        YamlConfiguration iconos = Escenario.recurso("iconos.yml");
        List<String> claves = new ArrayList<>();
        Pattern uso = Pattern.compile("(?:boton|parrafoCon|burbuja|icono)\\(\\s*(?:\\w+ \\? )?\"([a-z-]+)\"(?: : \"([a-z-]+)\")?[,)]");
        try (Stream<Path> archivos = Files.walk(Path.of("src/main/java/com/firegartmc/mdapl/flujo"))) {
            for (Path archivo : archivos.filter(a -> a.toString().endsWith(".java")).toList()) {
                Matcher encontrada = uso.matcher(Files.readString(archivo));
                while (encontrada.find()) {
                    claves.add(encontrada.group(1));
                    if (encontrada.group(2) != null) {
                        claves.add(encontrada.group(2));
                    }
                }
            }
        }
        for (Filtro filtro : Filtro.values()) {
            claves.add("filtro-" + filtro.clave());
        }
        for (Resolucion resolucion : Resolucion.values()) {
            claves.add(resolucion.clave());
        }
        claves.addAll(List.of("cerrar-caso", "bloquear"));
        assertTrue(claves.size() > 60, "se encontraron " + claves.size());
        for (String clave : claves) {
            assertTrue(iconos.isConfigurationSection("menus." + clave), "falta " + clave);
        }
        assertEquals(Escenario.recurso("config.yml").getConfigurationSection("temas").getKeys(false),
            iconos.getConfigurationSection("temas").getKeys(false));
        for (String seccion : List.of("menus", "temas")) {
            for (String clave : iconos.getConfigurationSection(seccion).getKeys(false)) {
                String ruta = seccion + "." + clave;
                String java = iconos.getString(ruta + ".java");
                assertTrue(java.isEmpty() || Material.matchMaterial(java) != null, ruta);
                assertTrue(iconos.getString(ruta + ".simbolo").length() <= 1, ruta);
                assertTrue(iconos.getString(ruta + ".bedrock").matches("|textures/(ui|items|blocks)/\\w+"), ruta);
            }
        }
    }

    @Test
    void losIconosSePuedenApagarYLosTemasNuevosTienenUno() {
        YamlConfiguration archivo = new YamlConfiguration();
        archivo.setDefaults(Escenario.recurso("iconos.yml"));
        archivo.set("menus.escribir.simbolo", "");
        Iconos iconos = new Iconos(archivo);
        assertEquals("", iconos.de("escribir").simbolo());
        assertEquals("writable_book", iconos.de("escribir").java(), "lo que falta sale del original");
        assertEquals(iconos.tema("otro"), iconos.tema("tema-del-servidor"));
        archivo.set("activados", false);
        assertEquals(Icono.NINGUNO, iconos.de("escribir"));
        assertEquals(Icono.NINGUNO, iconos.tema("familia"));
    }

    @Test
    void elPrefijoYLosColoresSeCambian() {
        List<String> avisos = new ArrayList<>();
        Logger salida = Logger.getAnonymousLogger();
        salida.setUseParentHandlers(false);
        salida.addHandler(new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord dato) {
                avisos.add(dato.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        YamlConfiguration archivo = new YamlConfiguration();
        archivo.setDefaults(mensajes);
        archivo.set("prefijo", "<rainbow>[Ayuda]</rainbow> <mio>»</mio> ");
        archivo.set("paleta.mio", "#123456");
        archivo.set("paleta.acento", "gold");
        archivo.set("prueba", "<prefijo><principal>a</principal><acento>b</acento>");
        Textos textos = new Textos(archivo, new RegistroSeguro(salida));
        String serializado = MiniMessage.miniMessage().serialize(textos.de("prueba"));
        assertEquals("[Ayuda] » ab", MenuFalso.plano(textos.de("prueba")));
        assertTrue(serializado.contains("#123456"), serializado);
        assertTrue(serializado.toLowerCase().contains("<#d8a7ff>a"), serializado);
        assertTrue(serializado.contains("<gold>b"), serializado);
        assertEquals("[Ayuda] » Configuración recargada.", MenuFalso.plano(textos.de("chat.recargado")));
        assertTrue(avisos.isEmpty(), avisos.toString());

        archivo.set("prefijo", "");
        archivo.set("paleta.acento", "no es un color");
        archivo.set("paleta.Mal Nombre", "red");
        textos = new Textos(archivo, new RegistroSeguro(salida));
        assertEquals("ab", MenuFalso.plano(textos.de("prueba")));
        assertEquals(2, avisos.size(), avisos.toString());
    }

    @Test
    void losColoresTambienSeLeenEnBedrock() {
        // Sus formularios solo tienen los colores clásicos, y los oscuros no se leen sobre su fondo.
        for (var color : mensajes.getConfigurationSection("paleta").getValues(false).entrySet()) {
            NamedTextColor cercano = NamedTextColor.nearestTo(TextColor.fromHexString((String) color.getValue()));
            assertFalse(cercano == NamedTextColor.BLUE || cercano == NamedTextColor.BLACK
                || cercano.toString().startsWith("dark_"), color.getKey() + " se vería " + cercano);
        }
    }

    @Test
    void loQueSeQuitaDeUnaListaNoVuelve() {
        YamlConfiguration archivo = new YamlConfiguration();
        archivo.setDefaults(mensajes);
        Textos textos = new Textos(archivo, new RegistroSeguro(Logger.getAnonymousLogger()));
        assertEquals(mensajes.getConfigurationSection("plantillas").getKeys(false).size(),
            textos.claves("plantillas").size(), "si falta la sección entera, la original");
        archivo.set("plantillas.mia.nombre", "Mía");
        assertEquals(List.of("mia"), textos.claves("plantillas"));
        assertFalse(textos.existe("plantillas.mia.nombre-detalle"));
    }

    @Test
    void elAvisoDeEmergenciaNoSePuedeQuitar() {
        RegistroSeguro registro = new RegistroSeguro(Logger.getAnonymousLogger());
        Textos textos = new Textos(mensajes, registro);
        String original = MenuFalso.plano(textos.emergencia(Ajustes.leer(Escenario.recurso("config.yml"))));
        assertEquals(FlujosTest.AVISO, original);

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
