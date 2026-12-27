package com.firegartmc.mdapl.servicio;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Server;
import org.bukkit.entity.Player;

/**
 * Quién del equipo está conectado y disponible. Se usa solo desde el hilo principal.
 *
 * <p>La disponibilidad no se guarda: al salir o reiniciar, todos vuelven a estar ausentes. Así
 * nadie aparece disponible un día que entró solo a jugar.
 */
public final class Equipo {

    private final Server servidor;
    private final Set<UUID> disponibles = new HashSet<>();

    public Equipo(Server servidor) {
        this.servidor = servidor;
    }

    public boolean disponible(Player persona) {
        return disponibles.contains(persona.getUniqueId()) && persona.hasPermission(Permisos.ESCUCHA);
    }

    public void marcar(Player persona, boolean disponible) {
        if (disponible) {
            disponibles.add(persona.getUniqueId());
        } else {
            disponibles.remove(persona.getUniqueId());
        }
    }

    public void salio(UUID persona) {
        disponibles.remove(persona);
    }

    /** Si hay alguien, sin contar a quien pregunta, que pueda leer un mensaje ahora. */
    public boolean hayAlguienPara(Player jugador) {
        return conectadas(jugador).stream().anyMatch(this::disponible);
    }

    /** Personas de escucha conectadas, sin contar a la indicada. */
    public List<Player> conectadas(Player excepto) {
        return servidor.getOnlinePlayers().stream()
            .filter(persona -> persona.hasPermission(Permisos.ESCUCHA))
            .filter(persona -> !persona.getUniqueId().equals(excepto.getUniqueId()))
            .map(Player.class::cast)
            .sorted(Comparator.comparing(Player::getName))
            .toList();
    }
}
