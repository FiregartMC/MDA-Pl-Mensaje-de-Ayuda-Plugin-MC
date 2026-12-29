package com.firegartmc.mdapl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Iconos;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.datos.BaseDatos;
import com.firegartmc.mdapl.flujo.Contexto;
import com.firegartmc.mdapl.flujo.FlujoEscucha;
import com.firegartmc.mdapl.flujo.FlujoJugador;
import com.firegartmc.mdapl.flujo.FlujoSupervision;
import com.firegartmc.mdapl.servicio.Avisos;
import com.firegartmc.mdapl.servicio.BuzonService;
import com.firegartmc.mdapl.servicio.Equipo;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** El plugin completo salvo Paper: base de datos real, menús falsos y jugadores simulados. */
final class Escenario implements AutoCloseable {

    final RelojFalso reloj = new RelojFalso();
    final MenuFalso menus = new MenuFalso();
    final List<String> chat = Collections.synchronizedList(new ArrayList<>());
    final List<String> barra = Collections.synchronizedList(new ArrayList<>());
    final List<String> sonidos = Collections.synchronizedList(new ArrayList<>());
    final List<String> titulos = Collections.synchronizedList(new ArrayList<>());
    /** Lo que está programado para más tarde. */
    private final List<Runnable> aplazadas = Collections.synchronizedList(new ArrayList<>());
    final StringBuffer consola = new StringBuffer();
    final List<Player> conectados = new ArrayList<>();
    final YamlConfiguration config = recurso("config.yml");
    final RegistroSeguro registro;
    final BaseDatos base;
    final BuzonService servicio;
    final Equipo equipo;
    final Avisos avisos;
    final FlujoJugador jugador;
    final FlujoEscucha escucha;
    final FlujoSupervision supervision;

    Escenario(Path carpeta) {
        Logger salida = Logger.getAnonymousLogger();
        salida.setUseParentHandlers(false);
        salida.setLevel(Level.ALL);
        salida.addHandler(new Handler() {
            @Override
            public void publish(LogRecord dato) {
                StringWriter traza = new StringWriter();
                if (dato.getThrown() != null) {
                    dato.getThrown().printStackTrace(new PrintWriter(traza));
                }
                consola.append(dato.getMessage()).append(traza).append('\n');
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        registro = new RegistroSeguro(salida);
        Server servidor = mock(Server.class);
        doAnswer(llamada -> conectados).when(servidor).getOnlinePlayers();
        when(servidor.getPlayer(any(UUID.class))).thenAnswer(llamada -> conectados.stream()
            .filter(p -> p.getUniqueId().equals(llamada.getArgument(0))).findFirst().orElse(null));

        Hilo hilo = (operacion, ticks, tarea) -> {
            if (ticks <= 0) {
                registro.proteger(operacion, tarea);
            } else {
                aplazadas.add(() -> registro.proteger(operacion, tarea));
            }
        };
        Textos textos = new Textos(recurso("messages.yml"), registro);
        equipo = new Equipo(servidor);
        avisos = new Avisos(servidor, hilo, registro, this::ajustes, () -> textos, equipo);
        base = new BaseDatos(carpeta.resolve("buzon.db"));
        base.abrir().join();
        servicio = new BuzonService(base, () -> ajustes().limites(), reloj, avisos);
        avisos.enlazar(servicio);
        Iconos iconos = new Iconos(recurso("iconos.yml"));
        Contexto contexto = new Contexto(servicio, menus, equipo, hilo, registro, this::ajustes, () -> textos,
            () -> iconos);
        jugador = new FlujoJugador(contexto);
        escucha = new FlujoEscucha(contexto, jugador::principal);
        supervision = new FlujoSupervision(contexto, jugador::principal);
        jugador.enlazar(escucha::panel, supervision::panel);
    }

    Ajustes ajustes() {
        return Ajustes.leer(config);
    }

    Player entra(String nombre, String... permisos) {
        Player persona = persona(nombre, permisos);
        conectados.add(persona);
        return persona;
    }

    Player persona(String nombre, String... permisos) {
        UUID id = UUID.nameUUIDFromBytes(nombre.getBytes(StandardCharsets.UTF_8));
        Set<String> tiene = Set.of(permisos);
        Player persona = mock(Player.class);
        when(persona.getUniqueId()).thenReturn(id);
        when(persona.getName()).thenReturn(nombre);
        when(persona.isConnected()).thenReturn(true);
        when(persona.hasPermission(anyString())).thenAnswer(
            llamada -> llamada.getArgument(0).equals("buzon.usar") || tiene.contains(llamada.<String>getArgument(0)));
        doAnswer(llamada -> chat.add(nombre + ": " + MenuFalso.plano(llamada.getArgument(0))))
            .when(persona).sendMessage(any(Component.class));
        doAnswer(llamada -> barra.add(nombre + ": " + MenuFalso.plano(llamada.getArgument(0))))
            .when(persona).sendActionBar(any(Component.class));
        doAnswer(llamada -> sonidos.add(nombre + ": " + llamada.<Sound>getArgument(0).name().asString()))
            .when(persona).playSound(any(Sound.class));
        doAnswer(llamada -> titulos.add(MenuFalso.plano(llamada.<Title>getArgument(0).title())))
            .when(persona).showTitle(any(Title.class));
        return persona;
    }

    /** Espera a que terminen las consultas pendientes y las que estas provoquen. */
    void esperar() {
        for (int i = 0; i < 5; i++) {
            base.transaccion(c -> 0).join();
        }
    }

    /** Deja pasar el tiempo: hace lo aplazado, una vez. */
    void pasaUnRato() {
        List<Runnable> ahora = List.copyOf(aplazadas);
        aplazadas.clear();
        ahora.forEach(Runnable::run);
        esperar();
    }

    /** Escribe y envía un mensaje anónimo pasando por todas las pantallas; devuelve el código. */
    String escribe(Player persona, String texto, String... cambios) {
        jugador.principal(persona);
        esperar();
        menus.pulsar("Escribir un mensaje");
        esperar();
        menus.pulsar("Cómo me siento");
        String[] todos = java.util.Arrays.copyOf(cambios, cambios.length + 2);
        todos[cambios.length] = "texto";
        todos[cambios.length + 1] = texto;
        menus.rellenar(todos);
        menus.si();
        esperar();
        reloj.avanzar(java.time.Duration.ofSeconds(61));
        String cuerpo = menus.cuerpo();
        return cuerpo.replaceAll("(?s).*Tu caso es (\\w+)\\..*", "$1");
    }

    static YamlConfiguration recurso(String nombre) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
            Escenario.class.getResourceAsStream("/" + nombre), StandardCharsets.UTF_8));
    }

    @Override
    public void close() {
        base.close();
    }
}
