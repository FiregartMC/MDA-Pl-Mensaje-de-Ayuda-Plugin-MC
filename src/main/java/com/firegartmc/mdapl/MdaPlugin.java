package com.firegartmc.mdapl;

import com.firegartmc.mdapl.comando.BuzonCommand;
import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.datos.BaseDatos;
import com.firegartmc.mdapl.flujo.Contexto;
import com.firegartmc.mdapl.flujo.FlujoEscucha;
import com.firegartmc.mdapl.flujo.FlujoJugador;
import com.firegartmc.mdapl.flujo.FlujoSupervision;
import com.firegartmc.mdapl.menu.MenuPlataforma;
import com.firegartmc.mdapl.menu.MenuSelector;
import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.menu.bedrock.BedrockMenuService;
import com.firegartmc.mdapl.menu.java.JavaMenuService;
import com.firegartmc.mdapl.servicio.Avisos;
import com.firegartmc.mdapl.servicio.BuzonService;
import com.firegartmc.mdapl.servicio.Equipo;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.slf4j.LoggerFactory;

/** Arranque: crea las piezas y las conecta. */
public final class MdaPlugin extends JavaPlugin {

    private static final long TICKS_POR_SEGUNDO = 20L;
    private static final long TICKS_POR_MINUTO = 60 * TICKS_POR_SEGUNDO;
    private static final long TICKS_POR_HORA = 60 * TICKS_POR_MINUTO;

    /** Con este registro en nivel DEBUG, el servidor escribe lo que envía cada diálogo. */
    private static final String REGISTRO_DE_DIALOGOS = "net.minecraft.server.MinecraftServer";

    private RegistroSeguro registro;
    private volatile Ajustes ajustes;
    private volatile Textos textos;
    private BaseDatos base;
    private Avisos avisos;
    private int minutosDesdeRecordatorio;

    @Override
    public void onEnable() {
        registro = new RegistroSeguro(getLogger());
        recargar();

        base = new BaseDatos(getDataPath().resolve("buzon.db"));
        try {
            base.abrir().get(30, TimeUnit.SECONDS);
        } catch (Exception error) {
            registro.error("abrir la base de datos", error);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Hilo hilo = Hilo.de(this, registro);
        Equipo equipo = new Equipo(getServer());
        avisos = new Avisos(getServer(), hilo, registro, () -> textos, equipo);
        BuzonService servicio = new BuzonService(base, () -> ajustes.limites(), Clock.systemDefaultZone(),
            avisos::novedades);

        MenuService menus = crearMenus(hilo);
        Contexto contexto = new Contexto(servicio, menus, equipo, hilo, registro, () -> ajustes, () -> textos);
        FlujoJugador jugador = new FlujoJugador(contexto);
        FlujoEscucha escucha = new FlujoEscucha(contexto, jugador::principal);
        FlujoSupervision supervision = new FlujoSupervision(contexto, jugador::principal);
        jugador.enlazar(escucha::panel, supervision::panel);

        BuzonCommand comando = new BuzonCommand(() -> textos, jugador::principal, escucha::panel, supervision::panel,
            jugador::lineas, this::recargar);
        PluginCommand buzon = getCommand("buzon");
        buzon.setExecutor(comando);
        buzon.setTabCompleter(comando);

        getServer().getPluginManager().registerEvents(new ConexionListener(menus, equipo, id -> alEntrar(servicio, id)),
            this);
        programar(servicio);
        avisarSobreRegistros();
    }

    @Override
    public void onDisable() {
        if (base != null) {
            base.close();
        }
    }

    private MenuService crearMenus(Hilo hilo) {
        Consumer<Player> alFallar = jugador -> jugador.sendMessage(textos.de("chat.fallo-menu"));
        List<MenuPlataforma> plataformas = new ArrayList<>();
        if (getServer().getPluginManager().isPluginEnabled("floodgate")) {
            try {
                plataformas.add(BedrockMenuService.crear(hilo, registro, alFallar));
                registro.info("Floodgate encontrado: los jugadores de Bedrock verán formularios.");
            } catch (LinkageError | RuntimeException error) {
                registro.error("conectar con Floodgate; se usarán solo los menús de Java", error);
            }
        }
        JavaMenuService java = new JavaMenuService(registro, () -> textos.de("general.cerrar"),
            MdaPlugin::servidorRegistraDialogos, alFallar);
        getServer().getPluginManager().registerEvents(java, this);
        plataformas.add(java);
        return new MenuSelector(plataformas);
    }

    private void alEntrar(BuzonService servicio, UUID jugador) {
        getServer().getScheduler().runTaskLater(this,
            () -> registro.proteger("avisar al entrar", () -> avisos.alEntrar(servicio, jugador)),
            Math.max(1, ajustes.segundosTrasEntrar() * TICKS_POR_SEGUNDO));
    }

    private void programar(BuzonService servicio) {
        getServer().getScheduler().runTaskTimer(this, () -> registro.proteger("borrar casos vencidos",
            () -> servicio.purgar().whenComplete((borrados, error) -> {
                if (error != null) {
                    registro.error("borrar casos vencidos", error);
                }
            })), 1, TICKS_POR_HORA);
        getServer().getScheduler().runTaskTimer(this, () -> registro.proteger("recordar pendientes", () -> {
            int cada = ajustes.recordatorioMinutos();
            if (cada > 0 && ++minutosDesdeRecordatorio >= cada) {
                minutosDesdeRecordatorio = 0;
                avisos.recordarEquipo(servicio);
            }
        }), TICKS_POR_MINUTO, TICKS_POR_MINUTO);
    }

    private void recargar() {
        saveDefaultConfig();
        reloadConfig();
        ajustes = Ajustes.leer(getConfig());

        File archivo = new File(getDataFolder(), "messages.yml");
        if (!archivo.exists()) {
            saveResource("messages.yml", false);
        }
        YamlConfiguration mensajes = YamlConfiguration.loadConfiguration(archivo);
        try (Reader originales = new InputStreamReader(getResource("messages.yml"), StandardCharsets.UTF_8)) {
            mensajes.setDefaults(YamlConfiguration.loadConfiguration(originales));
            // Para que también se vean los textos originales de las secciones que falten.
            mensajes.options().copyDefaults(true);
        } catch (java.io.IOException error) {
            registro.error("leer los textos originales", error);
        }
        textos = new Textos(mensajes, registro);
    }

    private void avisarSobreRegistros() {
        if (servidorRegistraDialogos()) {
            registro.aviso("El servidor tiene activado el nivel DEBUG y escribiría en sus registros lo que se envía "
                + "en los diálogos. Escribir en el buzón queda desactivado en Java hasta que lo quites.");
        }
    }

    private static boolean servidorRegistraDialogos() {
        return LoggerFactory.getLogger(REGISTRO_DE_DIALOGOS).isDebugEnabled();
    }
}
