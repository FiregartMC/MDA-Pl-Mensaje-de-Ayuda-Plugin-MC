package com.firegartmc.mdapl.comando;

import com.firegartmc.mdapl.config.Textos;
import com.firegartmc.mdapl.servicio.Permisos;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * /buzon [escucha|supervision|lineas|recargar].
 *
 * <p>Nunca recibe mensajes como argumento: el servidor registra los comandos en la consola.
 */
public final class BuzonCommand implements TabExecutor {

    private final Supplier<Textos> textos;
    private final Consumer<Player> principal;
    private final Consumer<Player> escucha;
    private final Consumer<Player> supervision;
    private final Consumer<Player> lineas;
    private final Runnable recargar;

    public BuzonCommand(Supplier<Textos> textos, Consumer<Player> principal, Consumer<Player> escucha,
                        Consumer<Player> supervision, Consumer<Player> lineas, Runnable recargar) {
        this.textos = textos;
        this.principal = principal;
        this.escucha = escucha;
        this.supervision = supervision;
        this.lineas = lineas;
        this.recargar = recargar;
    }

    @Override
    public boolean onCommand(CommandSender emisor, Command comando, String alias, String[] argumentos) {
        String seccion = argumentos.length == 0 ? "" : argumentos[0].toLowerCase(Locale.ROOT);
        if (argumentos.length > 1) {
            responder(emisor, "chat.uso");
        } else if (seccion.equals("recargar")) {
            if (emisor.hasPermission(Permisos.ADMIN)) {
                recargar.run();
                responder(emisor, "chat.recargado");
            } else {
                responder(emisor, "chat.sin-permiso");
            }
        } else if (!(emisor instanceof Player jugador)) {
            responder(emisor, "chat.solo-jugadores");
        } else {
            switch (seccion) {
                case "" -> principal.accept(jugador);
                case "escucha" -> escucha.accept(jugador);
                case "supervision" -> supervision.accept(jugador);
                case "lineas" -> lineas.accept(jugador);
                default -> responder(emisor, "chat.uso");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender emisor, Command comando, String alias, String[] argumentos) {
        if (argumentos.length != 1) {
            return List.of();
        }
        String escrito = argumentos[0].toLowerCase(Locale.ROOT);
        return List.of("lineas", "escucha", "supervision", "recargar").stream()
            .filter(opcion -> opcion.startsWith(escrito))
            .filter(opcion -> switch (opcion) {
                case "escucha" -> emisor.hasPermission(Permisos.ESCUCHA);
                case "supervision" -> emisor.hasPermission(Permisos.SUPERVISOR);
                case "recargar" -> emisor.hasPermission(Permisos.ADMIN);
                default -> true;
            })
            .toList();
    }

    private void responder(CommandSender emisor, String clave) {
        emisor.sendMessage(textos.get().de(clave));
    }
}
