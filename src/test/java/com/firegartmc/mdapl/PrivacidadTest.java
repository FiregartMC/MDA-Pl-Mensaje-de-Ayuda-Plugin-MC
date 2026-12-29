package com.firegartmc.mdapl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.firegartmc.mdapl.datos.Sql;
import com.firegartmc.mdapl.menu.Campo;
import com.firegartmc.mdapl.menu.Parrafo;
import com.firegartmc.mdapl.menu.Respuestas;
import com.firegartmc.mdapl.modelo.Bloqueo;
import com.firegartmc.mdapl.modelo.CasoEscucha;
import com.firegartmc.mdapl.modelo.CasoPropio;
import com.firegartmc.mdapl.modelo.CasoReportado;
import com.firegartmc.mdapl.modelo.Estadisticas;
import com.firegartmc.mdapl.modelo.Mensaje;
import com.firegartmc.mdapl.modelo.ResumenCaso;
import com.firegartmc.mdapl.modelo.ResumenReporte;
import com.firegartmc.mdapl.modelo.TipoAyuda;
import com.firegartmc.mdapl.modelo.Valoracion;
import com.firegartmc.mdapl.util.TextoPrivado;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Comprueba que ni los textos ni las identidades se filtren. */
class PrivacidadTest {

    private static final String CANARIO = "CANARIO-7391";

    @TempDir
    Path carpeta;

    @Test
    void nadaLlegaALaConsolaNiAlChat() {
        PrintStream salida = System.out;
        PrintStream errores = System.err;
        ByteArrayOutputStream capturado = new ByteArrayOutputStream();
        PrintStream captura = new PrintStream(capturado, true, StandardCharsets.UTF_8);
        System.setOut(captura);
        System.setErr(captura);
        try (Escenario e = new Escenario(carpeta)) {
            Player ana = e.entra("Ana");
            Player eva = e.entra("Eva", "buzon.escucha", "buzon.supervisor");
            String codigo = e.escribe(ana, CANARIO + " testimonio");
            UUID id = eva.getUniqueId();
            e.servicio.tomar(id, codigo).join();
            e.servicio.responder(id, codigo, TextoPrivado.de(CANARIO + " respuesta")).join();
            e.equipo.marcar(eva, true);
            e.servicio.seguimiento(ana.getUniqueId(), codigo, TextoPrivado.de(CANARIO + " seguimiento")).join();
            e.pasaUnRato();
            e.avisos.recordarEquipo();
            e.esperar();

            // Un fallo en mitad de un envío, con el texto dentro de la operación.
            e.base.transaccion(c -> Sql.ejecutar(c, "DROP TABLE mensajes")).join();
            e.reloj.avanzar(java.time.Duration.ofMinutes(5));
            e.jugador.principal(ana);
            e.esperar();
            e.menus.pulsar("Escribir un mensaje");
            e.esperar();
            e.menus.pulsar("Familia");
            e.menus.rellenar("texto", CANARIO + " que no se pudo guardar");
            e.menus.si();
            e.esperar();
            assertEquals("Algo falló", e.menus.titulo());

            // Y un error ajeno que lleva el texto en su mensaje.
            e.registro.error("prueba", new IllegalStateException("got " + CANARIO, new RuntimeException(CANARIO)));

            String todo = e.consola + String.join("\n", e.chat) + String.join("\n", e.barra) + capturado.toString(StandardCharsets.UTF_8);
            assertTrue(e.consola.toString().contains("Error interno"), "los fallos sí se anotan");
            assertFalse(e.chat.isEmpty(), "los avisos sí se envían");
            assertFalse(todo.contains(CANARIO), todo);
            assertFalse(e.consola.toString().contains("Ana"));
            assertFalse(e.consola.toString().contains(ana.getUniqueId().toString()));
        } finally {
            System.setOut(salida);
            System.setErr(errores);
        }
    }

    @Test
    void imprimirCualquierObjetoNoMuestraElTexto() {
        TextoPrivado texto = TextoPrivado.de(CANARIO);
        Mensaje mensaje = new Mensaje(1, false, texto, false, Mensaje.Revision.SIN_REPORTE);
        ResumenCaso resumen = new ResumenCaso("ABCDE", "animo", TipoAyuda.LEER,
            com.firegartmc.mdapl.modelo.EstadoCaso.NUEVO, false, java.time.LocalDate.EPOCH, false);
        Component visible = Component.text(CANARIO);
        for (Object objeto : new Object[] {
            texto, mensaje, new CasoPropio(resumen, true, 1, Valoracion.SIN_DECIR, List.of(mensaje)),
            new CasoEscucha(resumen, CANARIO, com.firegartmc.mdapl.modelo.Asignacion.NADIE, false,
                Valoracion.SIN_DECIR, List.of(mensaje)),
            new CasoReportado(1, "otro", 1, resumen, List.of(mensaje)),
            new Campo.Texto("texto", Component.empty(), Component.empty(), texto, 10),
            new Respuestas().conTexto("texto", CANARIO),
            new com.firegartmc.mdapl.menu.MenuView(visible, List.of(Parrafo.de(visible)), List.of(), 1),
            new com.firegartmc.mdapl.menu.ConfirmView(visible, List.of(Parrafo.de(visible)), visible, visible, () -> { }, () -> { }),
        }) {
            assertFalse(objeto.toString().contains(CANARIO), objeto.getClass().getName());
        }
    }

    @Test
    void loQueRecibenLosMenusNoLlevaUuid() {
        for (Class<?> tipo : List.of(CasoEscucha.class, CasoPropio.class, CasoReportado.class, ResumenCaso.class,
            ResumenReporte.class, Mensaje.class, Bloqueo.class, Estadisticas.class)) {
            for (RecordComponent parte : tipo.getRecordComponents()) {
                assertFalse(parte.getType().equals(UUID.class) || parte.getGenericType().getTypeName().contains("UUID"),
                    tipo + "." + parte.getName());
            }
        }
        // Supervisión no recibe siquiera el nombre que la persona decidió mostrar.
        assertTrue(Arrays.stream(CasoReportado.class.getRecordComponents())
            .noneMatch(parte -> parte.getName().contains("nombre")));
    }

    @Test
    void nadieEscribeEnLaConsolaPorSuCuenta() throws IOException {
        try (Stream<Path> archivos = Files.walk(Path.of("src/main/java"))) {
            for (Path archivo : archivos.filter(a -> a.toString().endsWith(".java")).toList()) {
                String codigo = Files.readString(archivo);
                for (String prohibido : new String[] {"System.out", "System.err", "printStackTrace", "broadcast"}) {
                    assertFalse(codigo.contains(prohibido), archivo + " usa " + prohibido);
                }
                if (!archivo.endsWith("RegistroSeguro.java")) {
                    assertFalse(codigo.contains("Logger;") && !archivo.endsWith("MdaPlugin.java"),
                        archivo + " no debe usar un registro propio");
                }
            }
        }
    }
}
