package com.firegartmc.mdapl.flujo;

import static com.firegartmc.mdapl.config.Textos.dato;

import com.firegartmc.mdapl.config.PaisAyuda;
import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.ConfirmView;
import com.firegartmc.mdapl.menu.FormView;
import com.firegartmc.mdapl.menu.MenuView;
import com.firegartmc.mdapl.menu.MenuView.Boton;
import com.firegartmc.mdapl.menu.Parrafo;
import com.firegartmc.mdapl.modelo.CasoPropio;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.Preferencias;
import com.firegartmc.mdapl.modelo.ResultadoEnvio;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.servicio.Permisos;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

/** Pantallas de quien escribe. */
public final class FlujoJugador extends Flujo {

    private static final String ANONIMO = "anonimo";
    private static final String CON_NOMBRE = "nombre";
    private static final String CON_CALMA = "calma";
    private static final String PRONTO = "pronto";

    /** Lo que se lleva escrito. Vive solo en memoria mientras el menú está abierto. */
    private record Borrador(String tema, TipoAyuda tipo, boolean pronto, boolean anonimo, TextoPrivado texto) {

        static Borrador sobre(String tema) {
            return new Borrador(tema, TipoAyuda.LEER, false, true, TextoPrivado.VACIO);
        }
    }

    private Consumer<Player> abrirEscucha = jugador -> { };
    private Consumer<Player> abrirSupervision = jugador -> { };
    private final Respirar respirar;

    public FlujoJugador(Contexto contexto) {
        super(contexto);
        this.respirar = new Respirar(contexto, this::principal);
    }

    public Respirar respirar() {
        return respirar;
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
        respirar.parar(jugador);
        boolean escucha = jugador.hasPermission(Permisos.ESCUCHA);
        CompletableFuture<int[]> cuentas = servicio().novedades(jugador.getUniqueId()).thenCombine(
            escucha ? servicio().pendientes(jugador.getUniqueId()) : CompletableFuture.completedFuture(0),
            (novedades, pendientes) -> new int[] {novedades, pendientes});
        esperar(jugador, "abrir el menú principal", cuentas, cantidades -> {
            int novedades = cantidades[0];
            List<Parrafo> cuerpo = new ArrayList<>();
            cuerpo.add(parrafoCon("buzon", "principal.texto"));
            if (novedades > 0) {
                cuerpo.add(parrafo("principal.novedades", dato("cantidad", novedades)));
            }
            cuerpo.addAll(emergenciaCon(jugador));
            List<Boton> botones = new ArrayList<>();
            botones.add(boton("escribir", "principal.escribir", () -> escribir(jugador)));
            Boton mios = boton("mensajes", "principal.mis-mensajes", () -> misMensajes(jugador, 1));
            botones.add(new Boton(mios.icono(), conNovedad(novedades > 0, mios.etiqueta()), mios.detalle(),
                mios.accion()));
            if (ajustes().funciones().respirar()) {
                botones.add(boton("respirar", "principal.respirar", () -> respirar.abrir(jugador)));
            }
            botones.add(boton("lineas", "principal.lineas", () -> lineas(jugador)));
            botones.add(boton("privacidad", "principal.privacidad", () -> privacidad(jugador)));
            botones.add(boton("ajustes", "principal.ajustes", () -> ajustes(jugador)));
            if (escucha) {
                Boton panel = boton("escucha", "principal.escucha", () -> abrirEscucha.accept(jugador),
                    dato("cantidad", cantidades[1]));
                botones.add(new Boton(panel.icono(), conNovedad(cantidades[1] > 0, panel.etiqueta()), panel.detalle(),
                    panel.accion()));
            }
            if (jugador.hasPermission(Permisos.SUPERVISOR)) {
                botones.add(boton("supervision", "principal.supervision", () -> abrirSupervision.accept(jugador)));
            }
            menus().menu(jugador, new MenuView(texto("principal.titulo"), cuerpo, botones, 2));
        });
    }

    public void lineas(Player jugador) {
        List<Boton> botones = new ArrayList<>();
        for (PaisAyuda pais : ajustes().paises()) {
            Boton boton = new Boton(icono("pais"), Component.text(pais.nombre()), null, () -> pais(jugador, pais));
            // El país del jugador, si se puede saber por su idioma, va primero.
            botones.add(pais.corresponde(jugador.locale()) ? 0 : botones.size(), boton);
        }
        botones.add(volver(() -> principal(jugador)));
        menus().menu(jugador, new MenuView(texto("lineas.titulo"),
            List.of(parrafoCon("lineas", "lineas.texto")), botones, 3));
    }

    private void pais(Player jugador, PaisAyuda pais) {
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(parrafoCon("lineas", "lineas.emergencias", dato("numero", pais.emergencias())));
        for (String linea : pais.lineas()) {
            cuerpo.add(parrafo("lineas.linea", dato("linea", linea)));
        }
        mensaje(jugador, texto("lineas.titulo-pais", dato("pais", pais.nombre())), cuerpo, () -> lineas(jugador));
    }

    private void privacidad(Player jugador) {
        mensaje(jugador, texto("privacidad.titulo"),
            parrafos("privacidad.texto", dato("dias", ajustes().limites().diasRetencion())),
            () -> principal(jugador));
    }

    /** Qué avisos quiere recibir. */
    public void ajustes(Player jugador) {
        if (sinPermiso(jugador, Permisos.USAR)) {
            return;
        }
        boolean delEquipo = jugador.hasPermission(Permisos.ESCUCHA) || jugador.hasPermission(Permisos.SUPERVISOR);
        esperar(jugador, "leer las preferencias", servicio().preferencias(jugador.getUniqueId()), actuales -> {
            List<Campo> campos = new ArrayList<>();
            campos.add(new Campo.Interruptor("avisos", texto("ajustes.avisos"), actuales.avisos()));
            if (delEquipo) {
                campos.add(new Campo.Interruptor("equipo", texto("ajustes.equipo"), actuales.equipo()));
            }
            campos.add(new Campo.Interruptor("sonido", texto("ajustes.sonido"), actuales.sonido()));
            menus().formulario(jugador, new FormView(texto("ajustes.titulo"),
                List.of(parrafoCon("ajustes", "ajustes.texto")), campos, texto("ajustes.guardar"),
                texto("general.volver"), respuestas -> {
                    Preferencias nuevas = new Preferencias(respuestas.encendido("avisos"),
                        delEquipo ? respuestas.encendido("equipo") : actuales.equipo(), respuestas.encendido("sonido"));
                    esperar(jugador, "guardar las preferencias", servicio().guardar(jugador.getUniqueId(), nuevas),
                        hecho -> mensaje(jugador, texto("ajustes.titulo"), List.of(parrafo("ajustes.hecho")),
                            () -> principal(jugador)));
                }, () -> principal(jugador)));
        });
    }

    // ---------------------------------------------------------------- Escribir

    private void escribir(Player jugador) {
        esperar(jugador, "comprobar los límites", servicio().puedeEnviar(jugador.getUniqueId()), permiso -> {
            if (permiso.correcto()) {
                elegirTema(jugador);
            } else {
                limite(jugador, permiso, null, () -> principal(jugador));
            }
        });
    }

    private void elegirTema(Player jugador) {
        if (noSeguro(jugador, () -> principal(jugador))) {
            return;
        }
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(parrafoCon("escribir", "escribir.elegir-tema"));
        sinEquipo(jugador, cuerpo);
        List<Boton> botones = new ArrayList<>();
        ajustes().temas().forEach((clave, nombre) -> botones.add(new Boton(contexto.iconos().get().tema(clave),
            Component.text(nombre), null, () -> formulario(jugador, Borrador.sobre(clave), null))));
        botones.add(volver(() -> principal(jugador)));
        menus().menu(jugador, new MenuView(texto("escribir.titulo"), cuerpo, botones, 2));
    }

    private void formulario(Player jugador, Borrador borrador, Component error) {
        if (noSeguro(jugador, () -> principal(jugador))) {
            return;
        }
        int maximo = ajustes().longitudMensaje();
        List<Parrafo> cuerpo = new ArrayList<>();
        if (error != null) {
            cuerpo.add(Parrafo.de(error));
        }
        cuerpo.addAll(parrafos("escribir.privacidad"));

        List<Campo.Valor> temas = new ArrayList<>();
        ajustes().temas().forEach((clave, nombre) -> temas.add(new Campo.Valor(clave, Component.text(nombre))));
        int temaElegido = Math.max(0, List.copyOf(ajustes().temas().keySet()).indexOf(borrador.tema));
        List<Campo.Valor> tipos = new ArrayList<>();
        for (TipoAyuda tipo : TipoAyuda.values()) {
            tipos.add(new Campo.Valor(tipo.clave(), texto("tipos." + tipo.clave())));
        }

        List<Campo> campos = new ArrayList<>();
        campos.add(new Campo.Opcion("tema", texto("escribir.campo-tema"), temas, temaElegido));
        campos.add(new Campo.Opcion("tipo", texto("escribir.campo-tipo"), tipos, borrador.tipo.ordinal()));
        if (ajustes().funciones().prioridad()) {
            campos.add(new Campo.Opcion("prisa", texto("escribir.campo-prisa"), List.of(
                new Campo.Valor(CON_CALMA, prisa(false)), new Campo.Valor(PRONTO, prisa(true))),
                borrador.pronto ? 1 : 0));
        }
        if (ajustes().funciones().firmar()) {
            campos.add(new Campo.Opcion("firma", texto("escribir.campo-firma"), List.of(
                new Campo.Valor(ANONIMO, texto("escribir.firma-anonimo")),
                new Campo.Valor(CON_NOMBRE, firma(jugador, false))), borrador.anonimo ? 0 : 1));
        }
        campos.add(new Campo.Texto("texto", texto("escribir.campo-texto", dato("maximo", maximo)),
            texto("escribir.pista"), borrador.texto, maximo));

        menus().formulario(jugador, new FormView(texto("escribir.titulo"), cuerpo, campos, texto("escribir.revisar"),
            texto("general.cancelar"), respuestas -> {
                Borrador nuevo = new Borrador(respuestas.opcion("tema"),
                    TipoAyuda.valueOf(respuestas.opcion("tipo").toUpperCase(java.util.Locale.ROOT)),
                    PRONTO.equals(respuestas.opcion("prisa")), !CON_NOMBRE.equals(respuestas.opcion("firma")),
                    respuestas.texto("texto"));
                Component fallo = revisar(nuevo.texto, maximo);
                if (fallo != null) {
                    formulario(jugador, nuevo, fallo);
                } else {
                    confirmar(jugador, nuevo);
                }
            }, () -> principal(jugador)));
    }

    private void confirmar(Player jugador, Borrador borrador) {
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(new Parrafo(contexto.iconos().get().tema(borrador.tema), texto("escribir.resumen",
            dato("tema", tema(borrador.tema)), dato("tipo", texto("tipos." + borrador.tipo.clave())),
            dato("firma", firma(jugador, borrador.anonimo)))));
        if (borrador.pronto) {
            cuerpo.add(parrafo("escribir.resumen-pronto"));
        }
        cuerpo.add(burbuja("autor", texto("caso-propio.tu"), privado(borrador.texto)));
        sinEquipo(jugador, cuerpo);
        cuerpo.addAll(parrafos("escribir.privacidad"));
        cuerpo.add(emergencia());
        menus().confirmar(jugador, new ConfirmView(texto("escribir.confirmar-titulo"), cuerpo,
            texto("escribir.enviar"), texto("escribir.editar"), () -> enviar(jugador, borrador),
            () -> formulario(jugador, borrador, null)));
    }

    private void enviar(Player jugador, Borrador borrador) {
        String nombre = borrador.anonimo ? null : jugador.getName();
        esperar(jugador, "guardar un mensaje",
            servicio().crear(jugador.getUniqueId(), nombre, borrador.tema, borrador.tipo, borrador.pronto,
                borrador.texto),
            resultado -> {
                if (!resultado.correcto()) {
                    limite(jugador, resultado, () -> confirmar(jugador, borrador), () -> principal(jugador));
                    return;
                }
                enviado(jugador, List.of(
                    parrafoCon("enviado", "escribir.enviado", dato("codigo", resultado.codigo())),
                    parrafo("escribir.enviado-detalle")), () -> principal(jugador));
            });
    }

    /** Después de enviar: gracias, y algo que hacer mientras llega la respuesta. */
    private void enviado(Player jugador, List<Parrafo> cuerpo, Runnable volver) {
        List<Boton> botones = new ArrayList<>();
        if (ajustes().funciones().respirar()) {
            botones.add(boton("respirar", "principal.respirar", () -> respirar.abrir(jugador)));
        }
        botones.add(volver(volver));
        menus().menu(jugador, new MenuView(texto("escribir.enviado-titulo"), cuerpo, botones, 1));
    }

    /** Explica por qué no se puede enviar. Siempre lleva el aviso y el camino a los números de ayuda. */
    private void limite(Player jugador, ResultadoEnvio resultado, Runnable borrador, Runnable volver) {
        List<Boton> botones = new ArrayList<>();
        if (borrador != null) {
            botones.add(boton("escribir", "limites.borrador", borrador));
        }
        botones.add(boton("lineas", "principal.lineas", () -> lineas(jugador)));
        botones.add(volver(volver));
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(parrafoCon("espera", "limites." + resultado.estado().clave(), dato("dato", resultado.dato())));
        cuerpo.add(parrafo("limites.ayuda"));
        cuerpo.addAll(emergenciaCon(jugador));
        menus().menu(jugador, new MenuView(texto("limites.titulo"), cuerpo, botones, 1));
    }

    // ---------------------------------------------------------------- Mis mensajes

    public void misMensajes(Player jugador) {
        if (!sinPermiso(jugador, Permisos.USAR)) {
            misMensajes(jugador, 1);
        }
    }

    private void misMensajes(Player jugador, int pagina) {
        esperar(jugador, "listar los mensajes propios", servicio().propios(jugador.getUniqueId(), pagina), lista -> {
            List<Parrafo> cuerpo = new ArrayList<>();
            List<Boton> botones = new ArrayList<>();
            cuerpo.add(parrafoCon("mensajes", lista.elementos().isEmpty() ? "mis-mensajes.vacio" : "mis-mensajes.texto"));
            for (ResumenCaso caso : lista.elementos()) {
                TagResolver datos = TagResolver.resolver(dato("codigo", caso.codigo()),
                    dato("tema", tema(caso.tema())), dato("estado", texto("estados-jugador." + caso.estado().clave())),
                    dato("fecha", fecha(caso.fecha())));
                botones.add(new Boton(contexto.iconos().get().tema(caso.tema()),
                    conNovedad(caso.novedad(), texto("mis-mensajes.renglon", datos)),
                    texto("mis-mensajes.renglon-detalle", datos),
                    () -> caso(jugador, caso.codigo(), lista.numero())));
            }
            paginar(lista, cuerpo, botones, "mis-mensajes.pagina", numero -> misMensajes(jugador, numero));
            botones.add(volver(() -> principal(jugador)));
            menus().menu(jugador, new MenuView(texto("mis-mensajes.titulo"), cuerpo, botones, 1));
        });
    }

    private void caso(Player jugador, String codigo, int pagina) {
        Runnable volver = () -> misMensajes(jugador, pagina);
        esperar(jugador, "abrir un caso propio", servicio().abrirPropio(jugador.getUniqueId(), codigo), encontrado -> {
            if (encontrado.isEmpty()) {
                mensaje(jugador, texto("mis-mensajes.titulo"), List.of(parrafo("caso-propio.no-existe")), volver);
                return;
            }
            CasoPropio caso = encontrado.get();
            List<Parrafo> cuerpo = new ArrayList<>();
            cuerpo.add(new Parrafo(contexto.iconos().get().tema(caso.resumen().tema()), texto("caso-propio.datos",
                dato("tema", tema(caso.resumen().tema())),
                dato("estado", texto("estados-jugador." + caso.resumen().estado().clave())),
                dato("firma", firma(jugador, caso.anonimo())))));
            for (Mensaje mensaje : caso.mensajes()) {
                cuerpo.add(burbuja(mensaje));
            }
            Runnable reabrir = () -> caso(jugador, codigo, pagina);
            List<Boton> botones = new ArrayList<>();
            if (caso.sePuedeValorar() && ajustes().funciones().valorar()) {
                botones.add(boton("ayudo", "caso-propio.valorar", () -> valorar(jugador, codigo, reabrir)));
            }
            if (caso.admiteSeguimiento()) {
                botones.add(boton("seguimiento", "caso-propio.seguimiento",
                    () -> seguimiento(jugador, codigo, TextoPrivado.VACIO, null, reabrir),
                    dato("cantidad", caso.seguimientosRestantes())));
            }
            List<Mensaje> reportables = caso.mensajes().stream().filter(Mensaje::sePuedeReportar).toList();
            if (!reportables.isEmpty()) {
                botones.add(boton("reportar", "caso-propio.reportar",
                    () -> reportar(jugador, caso, reportables, reabrir)));
            }
            if (caso.abierto()) {
                botones.add(boton("cerrar-caso", "caso-propio.cerrar", () -> cerrar(jugador, codigo, reabrir)));
            }
            botones.add(boton("borrar", "caso-propio.borrar", () -> borrar(jugador, codigo, reabrir)));
            botones.add(volver(volver));
            menus().menu(jugador, new MenuView(texto("caso-propio.titulo", dato("codigo", codigo)), cuerpo, botones,
                2));
        });
    }

    private Parrafo burbuja(Mensaje mensaje) {
        if (!mensaje.delEquipo()) {
            return burbuja("autor", texto("caso-propio.tu"), privado(mensaje.texto()));
        }
        Component firma = firmaEquipo("caso-propio.equipo");
        if (mensaje.retirado()) {
            return burbuja("equipo", firma, texto("caso-propio.retirado"));
        }
        Component contenido = privado(mensaje.texto());
        return burbuja("equipo", firma, switch (mensaje.revision()) {
            case SIN_REPORTE -> contenido;
            case PENDIENTE -> contenido.appendNewline().append(texto("caso-propio.reporte-pendiente"));
            case REVISADO -> contenido.appendNewline().append(texto("caso-propio.reporte-revisado"));
        });
    }

    /** Un menú y no una pregunta de sí o no: así cerrarlo no cuenta como "no". */
    private void valorar(Player jugador, String codigo, Runnable volver) {
        menus().menu(jugador, new MenuView(texto("valorar.titulo"), List.of(parrafoCon("ayudo", "valorar.texto")),
            List.of(boton("ayudo", "valorar.si", () -> valorar(jugador, codigo, true, volver)),
                boton("no-ayudo", "valorar.poco", () -> valorar(jugador, codigo, false, volver)),
                volver(volver)), 1));
    }

    private void valorar(Player jugador, String codigo, boolean ayudo, Runnable volver) {
        esperar(jugador, "guardar una valoración", servicio().valorar(jugador.getUniqueId(), codigo, ayudo),
            hecho -> mensaje(jugador, texto("valorar.titulo"), List.of(parrafo(!hecho ? "caso-propio.no-existe"
                : ayudo ? "valorar.gracias" : "valorar.gracias-no")), volver));
    }

    private void cerrar(Player jugador, String codigo, Runnable volver) {
        menus().confirmar(jugador, new ConfirmView(texto("cerrar-propio.titulo", dato("codigo", codigo)),
            List.of(parrafoCon("cerrar-caso", "cerrar-propio.texto")), texto("cerrar-propio.si"),
            texto("general.cancelar"), () -> esperar(jugador, "cerrar un caso propio",
                servicio().cerrarPropio(jugador.getUniqueId(), codigo), hecho -> mensaje(jugador,
                    texto("mis-mensajes.titulo"),
                    List.of(parrafo(hecho ? "cerrar-propio.hecho" : "caso-propio.no-existe")), volver)),
            volver));
    }

    // ---------------------------------------------------------------- Seguimiento

    private void seguimiento(Player jugador, String codigo, TextoPrivado borrador, Component error, Runnable volver) {
        if (noSeguro(jugador, volver)) {
            return;
        }
        int maximo = ajustes().longitudMensaje();
        List<Parrafo> cuerpo = new ArrayList<>();
        if (error != null) {
            cuerpo.add(Parrafo.de(error));
        }
        cuerpo.addAll(parrafos("escribir.privacidad"));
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
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(burbuja("autor", texto("caso-propio.tu"), privado(borrador)));
        sinEquipo(jugador, cuerpo);
        cuerpo.addAll(parrafos("escribir.privacidad"));
        cuerpo.add(emergencia());
        menus().confirmar(jugador, new ConfirmView(texto("seguimiento.confirmar-titulo"), cuerpo,
            texto("escribir.enviar"), texto("escribir.editar"),
            () -> esperar(jugador, "guardar un seguimiento",
                servicio().seguimiento(jugador.getUniqueId(), codigo, borrador), resultado -> {
                    if (resultado.correcto()) {
                        enviado(jugador, List.of(parrafoCon("enviado", "seguimiento.enviado",
                            dato("codigo", codigo))), volver);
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
        List<String> motivos = textos().claves("reportar.motivos");
        campos.add(new Campo.Opcion("motivo", texto("reportar.campo-motivo"),
            (motivos.isEmpty() ? List.of("otro") : motivos).stream()
                .map(clave -> new Campo.Valor(clave, texto("reportar.motivos." + clave))).toList(), 0));
        menus().formulario(jugador, new FormView(texto("reportar.titulo"),
            List.of(parrafoCon("reportar", "reportar.texto")), campos,
            texto("general.continuar"), texto("general.cancelar"), respuestas -> {
                long mensaje = reportables.size() > 1 ? Long.parseLong(respuestas.opcion("respuesta"))
                    : reportables.getFirst().id();
                String motivo = respuestas.opcion("motivo");
                Parrafo elegida = reportables.stream().filter(m -> m.id() == mensaje).findFirst()
                    .map(m -> burbuja("equipo", firmaEquipo("caso-propio.equipo"), privado(m.texto()))).orElseThrow();
                menus().confirmar(jugador, new ConfirmView(texto("reportar.confirmar-titulo"),
                    List.of(parrafo("reportar.confirmar", dato("motivo", texto("reportar.motivos." + motivo))), elegida),
                    texto("reportar.enviar"), texto("general.cancelar"),
                    () -> esperar(jugador, "guardar un reporte", servicio().reportar(jugador.getUniqueId(),
                        caso.resumen().codigo(), mensaje, motivo), hecho -> mensaje(jugador, texto("reportar.titulo"),
                        List.of(parrafo(hecho ? "reportar.hecho" : "reportar.imposible")), volver)),
                    volver));
            }, volver));
    }

    private void borrar(Player jugador, String codigo, Runnable volver) {
        menus().confirmar(jugador, new ConfirmView(texto("borrar.titulo", dato("codigo", codigo)),
            List.of(parrafoCon("borrar", "borrar.texto")), texto("borrar.si"), texto("general.cancelar"),
            () -> esperar(jugador, "borrar un caso", servicio().borrar(jugador.getUniqueId(), codigo),
                hecho -> mensaje(jugador, texto("mis-mensajes.titulo"),
                    List.of(parrafo(hecho ? "borrar.hecho" : "caso-propio.no-existe")),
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

    private Component prisa(boolean pronto) {
        return texto(pronto ? "escribir.prisa-pronto" : "escribir.prisa-calma");
    }

    private void sinEquipo(Player jugador, List<Parrafo> cuerpo) {
        if (!contexto.equipo().hayAlguienPara(jugador)) {
            cuerpo.add(parrafo("escribir.sin-equipo"));
            if (!ajustes().horario().isEmpty()) {
                cuerpo.add(parrafo("escribir.horario", dato("horario", ajustes().horario())));
            }
        }
    }

    private boolean noSeguro(Player jugador, Runnable volver) {
        if (menus().escrituraSegura(jugador)) {
            return false;
        }
        List<Parrafo> cuerpo = new ArrayList<>();
        cuerpo.add(parrafo("escribir.no-seguro"));
        cuerpo.addAll(emergenciaCon(jugador));
        mensaje(jugador, texto("limites.titulo"), cuerpo, volver);
        return true;
    }
}
