package com.firegartmc.mdapl.menu;

import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Player;

/** Entrega cada pantalla a la primera plataforma que admite al jugador. */
public final class MenuSelector implements MenuService {

    private final List<MenuPlataforma> plataformas;

    /** @param plataformas en orden de preferencia; la última debe admitir a cualquiera */
    public MenuSelector(List<MenuPlataforma> plataformas) {
        this.plataformas = List.copyOf(plataformas);
    }

    @Override
    public void menu(Player jugador, MenuView vista) {
        para(jugador).menu(jugador, vista);
    }

    @Override
    public void confirmar(Player jugador, ConfirmView vista) {
        para(jugador).confirmar(jugador, vista);
    }

    @Override
    public void formulario(Player jugador, FormView vista) {
        para(jugador).formulario(jugador, vista);
    }

    @Override
    public boolean escrituraSegura(Player jugador) {
        return para(jugador).escrituraSegura(jugador);
    }

    @Override
    public void cerrar(Player jugador) {
        para(jugador).cerrar(jugador);
    }

    @Override
    public void olvidar(UUID jugador) {
        plataformas.forEach(plataforma -> plataforma.olvidar(jugador));
    }

    private MenuService para(Player jugador) {
        for (MenuPlataforma plataforma : plataformas) {
            if (plataforma.admite(jugador)) {
                return plataforma;
            }
        }
        return plataformas.getLast();
    }
}
