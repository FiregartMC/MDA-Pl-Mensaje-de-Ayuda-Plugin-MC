package com.firegartmc.mdapl.servicio;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.modelo.Preferencias;
import com.firegartmc.mdapl.util.Hilo;
import com.firegartmc.mdapl.util.RegistroSeguro;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Server;
import org.bukkit.entity.Player;

/**
 * Avisos por chat, barra de acción y sonido. Solo dicen que hay algo que ver, nunca qué ni de
 * quién.
 */
public final class Avisos implements Avisador {

    private final Server servidor;
    private final Hilo hilo;
    private final RegistroSeguro registro;
    private final Supplier<Ajustes> ajustes;
    private final Supplier<Textos> textos;
    private final Equipo equipo;
    private BuzonService servicio;

    /** Casos con algo nuevo de los que aún no se avisó. Solo se toca en el hilo principal. */
    private final Set<String> casosNuevos = new HashSet<>();
    private boolean reportesNuevos;

    public Avisos(Server servidor, Hilo hilo, RegistroSeguro registro, Supplier<Ajustes> ajustes,
                  Supplier<Textos> textos, Equipo equipo) {
        this.servidor = servidor;
        this.hilo = hilo;
        this.registro = registro;
        this.ajustes = ajustes;
        this.textos = textos;
        this.equipo = equipo;
    }

    /** El servicio necesita los avisos para crearse, así que se conecta después. */
    public void enlazar(BuzonService servicio) {
        this.servicio = servicio;
    }

    // ---------------------------------------------------------------- Al momento

    @Override
    public void autor(UUID autor) {
        hilo.principal("avisar de novedades", () -> conectado(autor, jugador -> preferencias(autor,
            Preferencias::avisos, elegidas -> enviar(autor, "novedades", elegidas.sonido()))));
    }

    /**
     * Reúne lo que llega en unos segundos y avisa una sola vez, tras una espera al azar: un aviso
     * instantáneo dejaría deducir quién acaba de escribir.
     */
    @Override
    public void equipo(String codigo) {
        hilo.principal("preparar un aviso al equipo", () -> {
            if (ajustes.get().avisos().mensajeNuevo() && casosNuevos.add(codigo) && casosNuevos.size() == 1) {
                hilo.despues("avisar al equipo", espera(), this::avisarEquipo);
            }
        });
    }

    @Override
    public void pasado(UUID persona) {
        hilo.principal("avisar de un caso pasado", () -> conectado(persona, jugador -> preferencias(persona,
            Preferencias::equipo, elegidas -> enviar(persona, "equipo-pasado", elegidas.sonido()))));
    }

    @Override
    public void supervision() {
        hilo.principal("preparar un aviso a supervisión", () -> {
            if (ajustes.get().avisos().mensajeNuevo() && !reportesNuevos) {
                reportesNuevos = true;
                hilo.despues("avisar a supervisión", espera(), () -> {
                    reportesNuevos = false;
                    servidor.getOnlinePlayers().forEach(persona -> avisarReportes(persona, true));
                });
            }
        });
    }

    @Override
    public void pausada(UUID persona) {
        hilo.principal("avisar de una pausa", () -> {
            equipo.salio(persona);
            enviar(persona, "equipo-en-pausa", false);
        });
    }

    private long espera() {
        return ThreadLocalRandom.current()
            .nextLong(ajustes.get().avisos().retrasoSegundos() * Hilo.TICKS_POR_SEGUNDO + 1);
    }

    private void avisarEquipo() {
        Set<String> codigos = Set.copyOf(casosNuevos);
        casosNuevos.clear();
        for (Player persona : servidor.getOnlinePlayers()) {
            if (recibeAvisos(persona)) {
                UUID id = persona.getUniqueId();
                cuando(servicio.pendientesSi(id, codigos), id, "equipo-nuevo", true);
            }
        }
    }

    // ---------------------------------------------------------------- Al entrar y cada cierto tiempo

    /** Avisos para quien acaba de entrar. */
    public void alEntrar(UUID id) {
        conectado(id, jugador -> {
            preferencias(id, Preferencias::avisos, elegidas -> servicio.novedades(id).whenComplete((cantidad, error) -> {
                if (error != null) {
                    registro.error("consultar avisos", error);
                } else if (cantidad > 0) {
                    enviar(id, "novedades", elegidas.sonido());
                }
            }));
            if (ajustes.get().avisos().mensajeNuevo()) {
                avisarPendientes(jugador);
            }
        });
    }

    /** Recordatorio periódico para el equipo, sin sonido. */
    public void recordarEquipo() {
        servidor.getOnlinePlayers().forEach(this::avisarPendientes);
    }

    private void avisarPendientes(Player persona) {
        UUID id = persona.getUniqueId();
        if (recibeAvisos(persona)) {
            cuando(servicio.pendientes(id), id, "equipo-pendientes", false);
        }
        avisarReportes(persona, false);
    }

    private void avisarReportes(Player persona, boolean sonido) {
        if (persona.hasPermission(Permisos.SUPERVISOR)) {
            UUID id = persona.getUniqueId();
            cuando(servicio.reportesPendientes(id), id, "supervision-pendientes", sonido);
        }
    }

    private boolean recibeAvisos(Player persona) {
        return ajustes.get().avisos().soloDisponibles() ? equipo.disponible(persona)
            : persona.hasPermission(Permisos.ESCUCHA);
    }

    // ---------------------------------------------------------------- Comunes

    /** Si hay algo pendiente y la persona quiere avisos del equipo, se lo dice. */
    private void cuando(CompletableFuture<Integer> consulta, UUID persona, String clave, boolean sonido) {
        consulta.whenComplete((cantidad, error) -> {
            if (error != null) {
                registro.error("consultar avisos", error);
            } else if (cantidad > 0) {
                preferencias(persona, Preferencias::equipo, elegidas -> enviar(persona, clave,
                    sonido && elegidas.sonido(), Textos.dato("cantidad", cantidad)));
            }
        });
    }

    private void preferencias(UUID persona, Predicate<Preferencias> quiere,
                              Consumer<Preferencias> seguir) {
        servicio.preferencias(persona).whenComplete((elegidas, error) -> {
            if (error != null) {
                registro.error("consultar avisos", error);
            } else if (quiere.test(elegidas)) {
                seguir.accept(elegidas);
            }
        });
    }

    private void conectado(UUID persona, Consumer<Player> seguir) {
        Optional.ofNullable(servidor.getPlayer(persona)).ifPresent(seguir);
    }

    private void enviar(UUID persona, String clave, boolean sonido, TagResolver... datos) {
        hilo.principal("mostrar un aviso", () -> conectado(persona, jugador -> {
            Ajustes.Avisos como = ajustes.get().avisos();
            jugador.sendMessage(textos.get().de("chat." + clave, datos));
            if (como.barra()) {
                jugador.sendActionBar(textos.get().de("barra." + clave, datos));
            }
            if (sonido && como.suena()) {
                jugador.playSound(Sound.sound(Key.key(como.sonido()), Sound.Source.MASTER, como.volumen(), como.tono()));
            }
        }));
    }
}
