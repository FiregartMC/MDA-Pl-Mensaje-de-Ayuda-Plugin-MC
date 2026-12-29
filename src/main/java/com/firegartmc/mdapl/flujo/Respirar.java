package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.config.Ajustes;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.util.Hilo;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

/**
 * Una pausa guiada para respirar, con títulos en la pantalla. No escribe nada en ninguna parte ni
 * deja constancia de quién la usa.
 */
public final class Respirar extends Flujo {

    private static final Duration FUNDIDO = Duration.ofMillis(300);

    private final Consumer<Player> volverAlBuzon;
    /** El número de la última pausa de cada jugador; las anteriores dejan de avanzar. */
    private final Map<UUID, Integer> turnos = new HashMap<>();
    private int siguiente;

    public Respirar(Contexto contexto, Consumer<Player> volverAlBuzon) {
        super(contexto);
        this.volverAlBuzon = volverAlBuzon;
    }

    public void abrir(Player jugador) {
        if (!ajustes().funciones().respirar()) {
            jugador.sendMessage(texto("chat.uso"));
            return;
        }
        parar(jugador);
        menus().confirmar(jugador, new ConfirmView(texto("respirar.titulo"), parrafos("respirar.texto",
            dato("segundos", segundos())),
            texto("respirar.empezar"), texto("general.volver"), () -> empezar(jugador),
            () -> volverAlBuzon.accept(jugador)));
    }

    private void empezar(Player jugador) {
        menus().cerrar(jugador);
        int turno = ++siguiente;
        turnos.put(jugador.getUniqueId(), turno);
        paso(jugador, turno, 0);
    }

    /** Si hay una pausa en marcha, la termina. */
    public void parar(Player jugador) {
        if (turnos.remove(jugador.getUniqueId()) != null) {
            jugador.clearTitle();
            jugador.sendActionBar(Component.empty());
        }
    }

    public void salio(UUID jugador) {
        turnos.remove(jugador);
    }

    private int segundos() {
        Ajustes.Respiracion r = ajustes().respiracion();
        return r.vueltas() * (r.inhalar() + r.sostener() + r.soltar());
    }

    private void paso(Player jugador, int turno, int segundo) {
        UUID id = jugador.getUniqueId();
        if (!jugador.isConnected() || !Integer.valueOf(turno).equals(turnos.get(id))) {
            return;
        }
        Ajustes.Respiracion r = ajustes().respiracion();
        int ciclo = r.inhalar() + r.sostener() + r.soltar();
        if (segundo >= segundos()) {
            turnos.remove(id);
            jugador.sendActionBar(Component.empty());
            titulo(jugador, texto("respirar.fin"), texto("respirar.fin-detalle"), 4);
            return;
        }
        int vuelta = segundo / ciclo;
        int resto = segundo % ciclo;
        if (resto < r.inhalar()) {
            fase(jugador, "respirar.inhala", resto, r.inhalar(), vuelta + 1);
        } else if (resto < r.inhalar() + r.sostener()) {
            fase(jugador, "respirar.sosten", resto - r.inhalar(), r.sostener(), vuelta + 1);
        } else {
            fase(jugador, "respirar.suelta", resto - r.inhalar() - r.sostener(), r.soltar(), vuelta + 1);
        }
        contexto.hilo().despues("seguir la pausa para respirar", Hilo.TICKS_POR_SEGUNDO,
            () -> paso(jugador, turno, segundo + 1));
    }

    private void fase(Player jugador, String clave, int van, int segundos, int vuelta) {
        if (van == 0) {
            titulo(jugador, texto(clave), texto("respirar.vuelta", dato("numero", vuelta),
                dato("total", ajustes().respiracion().vueltas())), segundos);
        }
        jugador.sendActionBar(texto("respirar.barra", dato("lleno", "■".repeat(van + 1)),
            dato("vacio", "■".repeat(segundos - van - 1))));
    }

    private static void titulo(Player jugador, Component titulo, Component detalle, int segundos) {
        jugador.showTitle(Title.title(titulo, detalle,
            Title.Times.times(FUNDIDO, Duration.ofSeconds(segundos), FUNDIDO)));
    }
}
