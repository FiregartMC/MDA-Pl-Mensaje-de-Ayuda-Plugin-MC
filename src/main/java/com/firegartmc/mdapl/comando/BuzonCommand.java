package com.firegartmc.mdapl.comando;

import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.servicio.Permisos;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * /buzon [mensajes|respirar|lineas|ajustes|escucha|supervision|recargar].
 *
 * <p>Nunca recibe mensajes como argumento: el servidor registra los comandos en la consola.
 */
public final class BuzonCommand implements TabExecutor {

    private static final String RECARGAR = "recargar";

    /**
     * Una parte del buzón que se puede abrir directamente. Cada pantalla vuelve a comprobar el permiso.
     *
     * @param permiso el que hace falta para que se sugiera, o null si se sugiere a todos
     */
    public record Seccion(String permiso, Consumer<Player> abrir) {
    }

    private final Supplier<Textos> textos;
    private final Consumer<Player> principal;
    private final Map<String, Seccion> secciones;
    private final Runnable recargar;

    public BuzonCommand(Supplier<Textos> textos, Consumer<Player> principal, Map<String, Seccion> secciones,
                        Runnable recargar) {
        this.textos = textos;
        this.principal = principal;
        this.secciones = secciones;
        this.recargar = recargar;
    }

    @Override
    public boolean onCommand(CommandSender emisor, Command comando, String alias, String[] argumentos) {
        String elegida = argumentos.length == 0 ? "" : argumentos[0].toLowerCase(Locale.ROOT);
        if (argumentos.length > 1) {
            responder(emisor, "chat.uso");
        } else if (elegida.equals(RECARGAR)) {
            if (emisor.hasPermission(Permisos.ADMIN)) {
                recargar.run();
                responder(emisor, "chat.recargado");
            } else {
                responder(emisor, "chat.sin-permiso");
            }
        } else if (!(emisor instanceof Player jugador)) {
            responder(emisor, "chat.solo-jugadores");
        } else if (elegida.isEmpty()) {
            principal.accept(jugador);
        } else if (secciones.containsKey(elegida)) {
            secciones.get(elegida).abrir.accept(jugador);
        } else {
            responder(emisor, "chat.uso");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender emisor, Command comando, String alias, String[] argumentos) {
        if (argumentos.length != 1) {
            return List.of();
        }
        String escrito = argumentos[0].toLowerCase(Locale.ROOT);
        Stream<String> permitidas = secciones.entrySet().stream()
            .filter(seccion -> seccion.getValue().permiso == null || emisor.hasPermission(seccion.getValue().permiso))
            .map(Map.Entry::getKey);
        return Stream.concat(permitidas, emisor.hasPermission(Permisos.ADMIN) ? Stream.of(RECARGAR) : Stream.empty())
            .filter(opcion -> opcion.startsWith(escrito))
            .toList();
    }

    private void responder(CommandSender emisor, String clave) {
        emisor.sendMessage(textos.get().de(clave));
    }
}
