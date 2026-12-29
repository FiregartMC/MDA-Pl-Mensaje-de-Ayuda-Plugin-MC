package com.firegartmc.mdapl;

import com.firegartmc.mdapl.comando.BuzonCommand;
import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Archivos;
import com.firegartmc.mdapl.config.Iconos;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.datos.BaseDatos;
import com.firegartmc.mdapl.flujo.Contexto;
import com.firegartmc.mdapl.flujo.FlujoEscucha;
import com.firegartmc.mdapl.flujo.FlujoJugador;
import com.firegartmc.mdapl.flujo.FlujoSupervision;
import com.firegartmc.mdapl.menu.Icono;
import com.firegartmc.mdapl.menu.MenuPlataforma;
import com.firegartmc.mdapl.menu.MenuSelector;
import com.firegartmc.mdapl.menu.MenuService;
import com.firegartmc.mdapl.menu.bedrock.BedrockMenuService;
import com.firegartmc.mdapl.menu.java.JavaMenuService;
import com.firegartmc.mdapl.servicio.Avisos;
import com.firegartmc.mdapl.servicio.BuzonService;
import com.firegartmc.mdapl.servicio.Equipo;
import com.firegartmc.mdapl.servicio.Permisos;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.slf4j.LoggerFactory;

/** Arranque: crea las piezas y las conecta. */
public final class MdaPlugin extends JavaPlugin {

    private static final long TICKS_POR_MINUTO = 60 * Hilo.TICKS_POR_SEGUNDO;
    private static final long TICKS_POR_HORA = 60 * TICKS_POR_MINUTO;

    /** Con este registro en nivel DEBUG, el servidor escribe lo que envía cada diálogo. */
    private static final String REGISTRO_DE_DIALOGOS = "net.minecraft.server.MinecraftServer";

    private RegistroSeguro registro;
    private volatile Ajustes ajustes;
    private volatile Textos textos;
    private volatile Iconos iconos;
    private Archivos archivos;
    private final Set<String> objetosAvisados = new HashSet<>();
    private BaseDatos base;
    private Avisos avisos;
    private int minutosDesdeRecordatorio;

    @Override
    public void onEnable() {
        registro = new RegistroSeguro(getLogger());
        archivos = new Archivos(getDataPath(), this::getResource, registro);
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
        avisos = new Avisos(getServer(), hilo, registro, () -> ajustes, () -> textos, equipo);
        BuzonService servicio = new BuzonService(base, () -> ajustes.limites(), Clock.systemDefaultZone(),
            avisos);
        avisos.enlazar(servicio);

        MenuService menus = crearMenus(hilo);
        Contexto contexto = new Contexto(servicio, menus, equipo, hilo, registro, () -> ajustes, () -> textos,
            () -> iconos);
        FlujoJugador jugador = new FlujoJugador(contexto);
        FlujoEscucha escucha = new FlujoEscucha(contexto, jugador::principal);
        FlujoSupervision supervision = new FlujoSupervision(contexto, jugador::principal);
        jugador.enlazar(escucha::panel, supervision::panel);

        Map<String, BuzonCommand.Seccion> secciones = new LinkedHashMap<>();
        secciones.put("mensajes", new BuzonCommand.Seccion(Permisos.USAR, jugador::misMensajes));
        secciones.put("respirar", new BuzonCommand.Seccion(null, jugador.respirar()::abrir));
        secciones.put("lineas", new BuzonCommand.Seccion(null, jugador::lineas));
        secciones.put("ajustes", new BuzonCommand.Seccion(Permisos.USAR, jugador::ajustes));
        secciones.put("escucha", new BuzonCommand.Seccion(Permisos.ESCUCHA, escucha::panel));
        secciones.put("supervision", new BuzonCommand.Seccion(Permisos.SUPERVISOR, supervision::panel));
        BuzonCommand comando = new BuzonCommand(() -> textos, jugador::principal, secciones, this::recargar);
        PluginCommand buzon = getCommand("buzon");
        buzon.setExecutor(comando);
        buzon.setTabCompleter(comando);

        getServer().getPluginManager().registerEvents(new ConexionListener(menus, equipo, this::alEntrar,
            jugador.respirar()::salio), this);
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
            this::objeto, MdaPlugin::servidorRegistraDialogos, alFallar);
        getServer().getPluginManager().registerEvents(java, this);
        plataformas.add(java);
        return new MenuSelector(plataformas);
    }

    /** El objeto que dibuja un icono en Java, o null si no tiene. */
    private ItemStack objeto(Icono icono) {
        if (icono.java().isBlank()) {
            return null;
        }
        Material material = Material.matchMaterial(icono.java());
        if (material == null || !material.isItem() || material.isAir()) {
            if (objetosAvisados.add(icono.java())) {
                registro.aviso("Un objeto de iconos.yml no existe en esta versión de Minecraft y no se muestra: "
                    + icono.java());
            }
            return null;
        }
        return ItemStack.of(material);
    }

    private void alEntrar(UUID jugador) {
        getServer().getScheduler().runTaskLater(this,
            () -> registro.proteger("avisar al entrar", () -> avisos.alEntrar(jugador)),
            Math.max(1, ajustes.avisos().segundosTrasEntrar() * Hilo.TICKS_POR_SEGUNDO));
    }

    private void programar(BuzonService servicio) {
        getServer().getScheduler().runTaskTimer(this, () -> registro.proteger("revisar los plazos", () -> {
            revisar("borrar casos vencidos", servicio.purgar());
            revisar("devolver casos abandonados", servicio.liberarAbandonados());
        }), 1, TICKS_POR_HORA);
        getServer().getScheduler().runTaskTimer(this, () -> registro.proteger("recordar pendientes", () -> {
            int cada = ajustes.avisos().recordatorioMinutos();
            if (cada > 0 && ++minutosDesdeRecordatorio >= cada) {
                minutosDesdeRecordatorio = 0;
                avisos.recordarEquipo();
            }
        }), TICKS_POR_MINUTO, TICKS_POR_MINUTO);
    }

    private void revisar(String operacion, CompletableFuture<?> tarea) {
        tarea.whenComplete((resultado, error) -> {
            if (error != null) {
                registro.error(operacion, error);
            }
        });
    }

    private void recargar() {
        archivos.actualizar("config.yml");
        archivos.actualizar("messages.yml");
        ajustes = Ajustes.leer(archivos.leer("config.yml"));
        iconos = new Iconos(archivos.leer("iconos.yml"));
        textos = new Textos(archivos.leer("messages.yml"), registro);
        objetosAvisados.clear();
        if (!ajustes.avisos().sonido().isBlank() && !ajustes.avisos().suena()) {
            registro.aviso("El sonido de los avisos en config.yml no tiene un nombre válido; los avisos no sonarán.");
        }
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
