package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.config.PaisAyuda;
import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.modelo.CasoPropio;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.ResultadoEnvio;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.servicio.Permisos;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Pantallas de quien escribe. */
public final class FlujoJugador extends Flujo {

    private static final String ANONIMO = "anonimo";
    private static final String CON_NOMBRE = "nombre";

    /** Lo que se lleva escrito. Vive solo en memoria mientras el menú está abierto. */
    private record Borrador(String tema, TipoAyuda tipo, boolean anonimo, TextoPrivado texto) {
    }

    private Consumer<Player> abrirEscucha = jugador -> { };
    private Consumer<Player> abrirSupervision = jugador -> { };

    public FlujoJugador(Contexto contexto) {
        super(contexto);
    }

    /** Conecta los botones que llevan a los otros paneles. */
    public void enlazar(Consumer<Player> escucha, Consumer<Player> supervision) {
        this.abrirEscucha = escucha;
        this.abrirSupervision = supervision;
    }

    // ---------------------------------------------------------------- Menú principal

    public void principal(Player jugador) {
        if (sinPermiso(jugador, Permisos.USAR)) {
            return;
        }
        esperar(jugador, "abrir el menú principal", servicio().novedades(jugador.getUniqueId()), novedades -> {
            List<Component> cuerpo = new ArrayList<>();
            cuerpo.add(emergencia());
            cuerpo.addAll(textos().parrafos("principal.texto"));
            if (novedades > 0) {
                cuerpo.add(texto("principal.novedades", dato("cantidad", novedades)));
            }
            List<Boton> botones = new ArrayList<>();
            botones.add(boton("principal.escribir", () -> escribir(jugador)));
            botones.add(boton("principal.mis-mensajes", () -> misMensajes(jugador, 1)));
            botones.add(boton("principal.lineas", () -> lineas(jugador)));
            botones.add(boton("principal.privacidad", () -> privacidad(jugador)));
            if (jugador.hasPermission(Permisos.ESCUCHA)) {
                botones.add(boton("principal.escucha", () -> abrirEscucha.accept(jugador)));
            }
            if (jugador.hasPermission(Permisos.SUPERVISOR)) {
                botones.add(boton("principal.supervision", () -> abrirSupervision.accept(jugador)));
            }
            menus().menu(jugador, new MenuView(texto("principal.titulo"), cuerpo, botones, 1));
        });
    }

    public void lineas(Player jugador) {
        List<Boton> botones = new ArrayList<>();
        for (PaisAyuda pais : ajustes().paises()) {
            botones.add(new Boton(Component.text(pais.nombre()), () -> pais(jugador, pais)));
        }
        botones.add(boton("general.volver", () -> principal(jugador)));
        menus().menu(jugador, new MenuView(texto("lineas.titulo"), List.of(emergencia(), texto("lineas.texto")),
            botones, 2));
    }

    private void pais(Player jugador, PaisAyuda pais) {
        List<Component> cuerpo = new ArrayList<>();
        cuerpo.add(texto("lineas.emergencias", dato("numero", pais.emergencias())));
        for (String linea : pais.lineas()) {
            cuerpo.add(texto("lineas.linea", dato("linea", linea)));
        }
        mensaje(jugador, texto("lineas.titulo-pais", dato("pais", pais.nombre())), cuerpo, () -> lineas(jugador));
    }

    private void privacidad(Player jugador) {
        mensaje(jugador, texto("privacidad.titulo"),
            textos().parrafos("privacidad.texto", dato("dias", ajustes().limites().diasRetencion())),
            () -> principal(jugador));
    }

    // ---------------------------------------------------------------- Escribir

    private void escribir(Player jugador) {
        esperar(jugador, "comprobar los límites", servicio().puedeEnviar(jugador.getUniqueId()), permiso -> {
            if (permiso.correcto()) {
                formulario(jugador, new Borrador(ajustes().temas().keySet().iterator().next(), TipoAyuda.LEER, true,
                    TextoPrivado.VACIO), null);
            } else {
                limite(jugador, permiso, null, () -> principal(jugador));
            }
        });
    }

    private void formulario(Player jugador, Borrador borrador, Component error) {
        if (noSeguro(jugador, () -> principal(jugador))) {
            return;
        }
        int maximo = ajustes().longitudMensaje();
        List<Component> cuerpo = new ArrayList<>();
        if (error != null) {
            cuerpo.add(error);
        }
        cuerpo.add(emergencia());
        cuerpo.addAll(textos().parrafos("escribir.privacidad"));
        sinEquipo(jugador, cuerpo);

        List<Campo.Valor> temas = new ArrayList<>();
        ajustes().temas().forEach((clave, nombre) -> temas.add(new Campo.Valor(clave, Component.text(nombre))));
        int temaElegido = Math.max(0, List.copyOf(ajustes().temas().keySet()).indexOf(borrador.tema));
        List<Campo.Valor> tipos = new ArrayList<>();
        for (TipoAyuda tipo : TipoAyuda.values()) {
            tipos.add(new Campo.Valor(tipo.clave(), texto("tipos." + tipo.clave())));
        }

        List<Campo> campos = List.of(
            new Campo.Opcion("tema", texto("escribir.campo-tema"), temas, temaElegido),
            new Campo.Opcion("tipo", texto("escribir.campo-tipo"), tipos, borrador.tipo.ordinal()),
            new Campo.Opcion("firma", texto("escribir.campo-firma"), List.of(
                new Campo.Valor(ANONIMO, texto("escribir.firma-anonimo")),
                new Campo.Valor(CON_NOMBRE, firma(jugador, false))), borrador.anonimo ? 0 : 1),
            new Campo.Texto("texto", texto("escribir.campo-texto", dato("maximo", maximo)), texto("escribir.pista"),
                borrador.texto, maximo));

        menus().formulario(jugador, new FormView(texto("escribir.titulo"), cuerpo, campos, texto("escribir.revisar"),
            texto("general.cancelar"), respuestas -> {
                Borrador nuevo = new Borrador(respuestas.opcion("tema"),
                    TipoAyuda.valueOf(respuestas.opcion("tipo").toUpperCase(java.util.Locale.ROOT)),
                    !CON_NOMBRE.equals(respuestas.opcion("firma")), respuestas.texto("texto"));
                Component fallo = revisar(nuevo.texto, maximo);
                if (fallo != null) {
                    formulario(jugador, nuevo, fallo);
                } else {
                    confirmar(jugador, nuevo);
                }
            }, () -> principal(jugador)));
    }

    private void confirmar(Player jugador, Borrador borrador) {
        List<Component> cuerpo = new ArrayList<>();
        cuerpo.add(emergencia());
        cuerpo.addAll(textos().parrafos("escribir.privacidad"));
        sinEquipo(jugador, cuerpo);
        cuerpo.add(texto("escribir.resumen", dato("tema", tema(borrador.tema)),
            dato("tipo", texto("tipos." + borrador.tipo.clave())), dato("firma", firma(jugador, borrador.anonimo))));
        cuerpo.add(privado(borrador.texto));
        menus().confirmar(jugador, new ConfirmView(texto("escribir.confirmar-titulo"), cuerpo,
            texto("escribir.enviar"), texto("escribir.editar"), () -> enviar(jugador, borrador),
            () -> formulario(jugador, borrador, null)));
    }

    private void enviar(Player jugador, Borrador borrador) {
        String nombre = borrador.anonimo ? null : jugador.getName();
        esperar(jugador, "guardar un mensaje",
            servicio().crear(jugador.getUniqueId(), nombre, borrador.tema, borrador.tipo, borrador.texto),
            resultado -> {
                if (!resultado.correcto()) {
                    limite(jugador, resultado, () -> confirmar(jugador, borrador), () -> principal(jugador));
                    return;
                }
                mensaje(jugador, texto("escribir.enviado-titulo"),
                    List.of(texto("escribir.enviado", dato("codigo", resultado.codigo())),
                        texto("escribir.enviado-detalle"), emergencia()),
                    () -> principal(jugador));
            });
    }

    /** Explica por qué no se puede enviar. Siempre lleva los números de ayuda. */
    private void limite(Player jugador, ResultadoEnvio resultado, Runnable borrador, Runnable volver) {
        List<Boton> botones = new ArrayList<>();
        if (borrador != null) {
            botones.add(boton("limites.borrador", borrador));
        }
        botones.add(boton("principal.lineas", () -> lineas(jugador)));
        botones.add(boton("general.volver", volver));
        menus().menu(jugador, new MenuView(texto("limites.titulo"),
            List.of(texto("limites." + resultado.estado().clave(), dato("dato", resultado.dato())), emergencia(),
                texto("limites.ayuda")), botones, 1));
    }

    // ---------------------------------------------------------------- Mis mensajes

    private void misMensajes(Player jugador, int pagina) {
        esperar(jugador, "listar los mensajes propios", servicio().propios(jugador.getUniqueId(), pagina), lista -> {
            List<Component> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            if (lista.elementos().isEmpty()) {
                cuerpo.add(texto("mis-mensajes.vacio"));
            }
            for (ResumenCaso caso : lista.elementos()) {
                Component renglon = texto("mis-mensajes.renglon", dato("codigo", caso.codigo()),
                    dato("tema", tema(caso.tema())), dato("estado", texto("estados-jugador." + caso.estado().clave())));
                botones.add(new Boton(caso.novedad() ? texto("general.novedad").append(renglon) : renglon,
                    () -> caso(jugador, caso.codigo(), lista.numero())));
            }
            paginar(lista, cuerpo, botones, "mis-mensajes.pagina", numero -> misMensajes(jugador, numero));
            botones.add(boton("general.volver", () -> principal(jugador)));
            menus().menu(jugador, new MenuView(texto("mis-mensajes.titulo"), cuerpo, botones, 1));
        });
    }

    private void caso(Player jugador, String codigo, int pagina) {
        Runnable volver = () -> misMensajes(jugador, pagina);
        esperar(jugador, "abrir un caso propio", servicio().abrirPropio(jugador.getUniqueId(), codigo), encontrado -> {
            if (encontrado.isEmpty()) {
                mensaje(jugador, texto("mis-mensajes.titulo"), List.of(texto("caso-propio.no-existe")), volver);
                return;
            }
            CasoPropio caso = encontrado.get();
            List<Component> cuerpo = new ArrayList<>();
            cuerpo.add(texto("caso-propio.datos", dato("tema", tema(caso.resumen().tema())),
                dato("estado", texto("estados-jugador." + caso.resumen().estado().clave())),
                dato("firma", firma(jugador, caso.anonimo()))));
            for (Mensaje mensaje : caso.mensajes()) {
                cuerpo.add(burbuja(mensaje));
            }
            Runnable reabrir = () -> caso(jugador, codigo, pagina);
            List<Boton> botones = new ArrayList<>();
            if (caso.admiteSeguimiento()) {
                botones.add(new Boton(texto("caso-propio.seguimiento",
                    dato("cantidad", caso.seguimientosRestantes())),
                    () -> seguimiento(jugador, codigo, TextoPrivado.VACIO, null, reabrir)));
            }
            List<Mensaje> reportables = caso.mensajes().stream().filter(Mensaje::sePuedeReportar).toList();
            if (!reportables.isEmpty()) {
                botones.add(boton("caso-propio.reportar", () -> reportar(jugador, caso, reportables, reabrir)));
            }
            botones.add(boton("caso-propio.borrar", () -> borrar(jugador, codigo, reabrir)));
            botones.add(boton("general.volver", volver));
            menus().menu(jugador, new MenuView(texto("caso-propio.titulo", dato("codigo", codigo)), cuerpo, botones,
                1));
        });
    }

    private Component burbuja(Mensaje mensaje) {
        if (!mensaje.delEquipo()) {
            return burbuja(texto("caso-propio.tu"), privado(mensaje.texto()));
        }
        Component firma = firmaEquipo("caso-propio.equipo");
        if (mensaje.retirado()) {
            return burbuja(firma, texto("caso-propio.retirado"));
        }
        Component contenido = privado(mensaje.texto());
        return burbuja(firma, switch (mensaje.revision()) {
            case SIN_REPORTE -> contenido;
            case PENDIENTE -> contenido.appendNewline().append(texto("caso-propio.reporte-pendiente"));
            case REVISADO -> contenido.appendNewline().append(texto("caso-propio.reporte-revisado"));
        });
    }

    // ---------------------------------------------------------------- Seguimiento

    private void seguimiento(Player jugador, String codigo, TextoPrivado borrador, Component error, Runnable volver) {
        if (noSeguro(jugador, volver)) {
            return;
        }
        int maximo = ajustes().longitudMensaje();
        List<Component> cuerpo = new ArrayList<>();
        if (error != null) {
            cuerpo.add(error);
        }
        cuerpo.add(emergencia());
        cuerpo.addAll(textos().parrafos("escribir.privacidad"));
        menus().formulario(jugador, new FormView(texto("seguimiento.titulo"), cuerpo,
            List.of(new Campo.Texto("texto", texto("escribir.campo-texto", dato("maximo", maximo)),
                texto("escribir.pista"), borrador, maximo)),
            texto("escribir.revisar"), texto("general.cancelar"), respuestas -> {
                TextoPrivado nuevo = respuestas.texto("texto");
                Component fallo = revisar(nuevo, maximo);
                if (fallo != null) {
                    seguimiento(jugador, codigo, nuevo, fallo, volver);
                } else {
                    confirmarSeguimiento(jugador, codigo, nuevo, volver);
                }
            }, volver));
    }

    private void confirmarSeguimiento(Player jugador, String codigo, TextoPrivado borrador, Runnable volver) {
        List<Component> cuerpo = new ArrayList<>();
        cuerpo.add(emergencia());
        cuerpo.addAll(textos().parrafos("escribir.privacidad"));
        sinEquipo(jugador, cuerpo);
        cuerpo.add(privado(borrador));
        menus().confirmar(jugador, new ConfirmView(texto("seguimiento.confirmar-titulo"), cuerpo,
            texto("escribir.enviar"), texto("escribir.editar"),
            () -> esperar(jugador, "guardar un seguimiento",
                servicio().seguimiento(jugador.getUniqueId(), codigo, borrador), resultado -> {
                    if (resultado.correcto()) {
                        mensaje(jugador, texto("escribir.enviado-titulo"),
                            List.of(texto("seguimiento.enviado", dato("codigo", codigo)), emergencia()), volver);
                    } else {
                        limite(jugador, resultado,
                            () -> confirmarSeguimiento(jugador, codigo, borrador, volver), volver);
                    }
                }),
            () -> seguimiento(jugador, codigo, borrador, null, volver)));
    }

    // ---------------------------------------------------------------- Reportar y borrar

    private void reportar(Player jugador, CasoPropio caso, List<Mensaje> reportables, Runnable volver) {
        List<Campo> campos = new ArrayList<>();
        if (reportables.size() > 1) {
            List<Mensaje> respuestas = caso.mensajes().stream().filter(Mensaje::delEquipo).toList();
            campos.add(new Campo.Opcion("respuesta", texto("reportar.campo-respuesta"), reportables.stream()
                .map(m -> new Campo.Valor(Long.toString(m.id()), texto("reportar.opcion-respuesta",
                    dato("numero", respuestas.indexOf(m) + 1)))).toList(), reportables.size() - 1));
        }
        campos.add(new Campo.Opcion("motivo", texto("reportar.campo-motivo"),
            textos().claves("reportar.motivos").stream()
                .map(clave -> new Campo.Valor(clave, texto("reportar.motivos." + clave))).toList(), 0));
        menus().formulario(jugador, new FormView(texto("reportar.titulo"), List.of(texto("reportar.texto")), campos,
            texto("general.continuar"), texto("general.cancelar"), respuestas -> {
                long mensaje = reportables.size() > 1 ? Long.parseLong(respuestas.opcion("respuesta"))
                    : reportables.getFirst().id();
                String motivo = respuestas.opcion("motivo");
                Component elegida = reportables.stream().filter(m -> m.id() == mensaje).findFirst()
                    .map(m -> burbuja(firmaEquipo("caso-propio.equipo"), privado(m.texto()))).orElseThrow();
                menus().confirmar(jugador, new ConfirmView(texto("reportar.confirmar-titulo"),
                    List.of(texto("reportar.confirmar", dato("motivo", texto("reportar.motivos." + motivo))), elegida),
                    texto("reportar.enviar"), texto("general.cancelar"),
                    () -> esperar(jugador, "guardar un reporte", servicio().reportar(jugador.getUniqueId(),
                        caso.resumen().codigo(), mensaje, motivo), hecho -> mensaje(jugador, texto("reportar.titulo"),
                        List.of(texto(hecho ? "reportar.hecho" : "reportar.imposible")), volver)),
                    volver));
            }, volver));
    }

    private void borrar(Player jugador, String codigo, Runnable volver) {
        menus().confirmar(jugador, new ConfirmView(texto("borrar.titulo", dato("codigo", codigo)),
            List.of(texto("borrar.texto")), texto("borrar.si"), texto("general.cancelar"),
            () -> esperar(jugador, "borrar un caso", servicio().borrar(jugador.getUniqueId(), codigo),
                hecho -> mensaje(jugador, texto("mis-mensajes.titulo"),
                    List.of(texto(hecho ? "borrar.hecho" : "caso-propio.no-existe")),
                    () -> misMensajes(jugador, 1))),
            volver));
    }

    // ---------------------------------------------------------------- Comunes

    /** Lo que falta por corregir, o null si se puede enviar. Solo mira la longitud, nunca el contenido. */
    private Component revisar(TextoPrivado texto, int maximo) {
        if (texto.vacio()) {
            return texto("escribir.vacio");
        }
        return texto.longitud() <= maximo ? null
            : texto("escribir.largo", dato("actual", texto.longitud()), dato("maximo", maximo));
    }

    private Component firma(Player jugador, boolean anonimo) {
        return anonimo ? texto("escribir.firma-anonimo")
            : texto("escribir.firma-nombre", dato("nombre", jugador.getName()));
    }

    private void sinEquipo(Player jugador, List<Component> cuerpo) {
        if (!contexto.equipo().hayAlguienPara(jugador)) {
            cuerpo.add(texto("escribir.sin-equipo"));
        }
    }

    private boolean noSeguro(Player jugador, Runnable volver) {
        if (menus().escrituraSegura(jugador)) {
            return false;
        }
        mensaje(jugador, texto("limites.titulo"),
            List.of(texto("escribir.no-seguro"), emergencia()), volver);
        return true;
    }
}
