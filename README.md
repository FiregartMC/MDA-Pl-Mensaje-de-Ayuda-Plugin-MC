# MDA Pl · Mensaje de Ayuda

Plugin de Paper que añade un **buzón de escucha entre jugadores**: alguien escribe cómo se siente, de forma anónima si quiere, y una persona del equipo de escucha del servidor lo lee y le responde.

> **Esto no es un servicio de emergencia ni sustituye a profesionales.** Quienes responden son jugadores, y pueden tardar.
> En México: Línea de la Vida **800 911 2000**, gratis, 24 horas. Peligro inmediato: **911**.
> El plugin muestra este aviso en el menú principal, antes de enviar y también cuando se alcanza un límite. Incluye líneas de 20 países, que puedes cambiar en `config.yml`.

## Qué necesitas

| | |
|---|---|
| Servidor | Paper 26.1 o posterior |
| Java | 25 |
| Jugadores de Bedrock (opcional) | Geyser y Floodgate |

Sin Floodgate el plugin funciona igual para Java Edition.

## Instalar

1. Compila el plugin (abajo) y copia `build/libs/MDA-Pl-1.0.0.jar` en la carpeta `plugins` del servidor.
2. Inicia el servidor. Se crean `plugins/MDA-Pl/config.yml`, `messages.yml` y `buzon.db`.
3. **Revisa los números de ayuda** de `config.yml`. Cambian con el tiempo; los que dicen "confirma" tenían fuentes antiguas o que no coincidían.
4. Da los permisos de escucha y supervisión a quien corresponda. Con LuckPerms:
   ```
   /lp user NOMBRE permission set buzon.escucha true
   /lp user NOMBRE permission set buzon.supervisor true
   ```
5. Aplica los [ajustes de registro](#registros-del-servidor) del servidor.

## Compilar

Con un JDK 25 instalado:

```
./gradlew build          # Linux y macOS
gradlew.bat build        # Windows
```

`build` también ejecuta las pruebas. Para compilar contra otra versión de Paper:

```
./gradlew build -PpaperVersion=26.3.build.+
```

## Comandos

| Comando | Qué hace | Permiso |
|---|---|---|
| `/buzon` | Escribir, ver tus mensajes y leer respuestas | `buzon.usar` |
| `/buzon lineas` | Líneas de ayuda por país | ninguno |
| `/buzon escucha` | Bandeja del equipo de escucha | `buzon.escucha` |
| `/buzon supervision` | Respuestas reportadas | `buzon.supervisor` |
| `/buzon recargar` | Recargar `config.yml` y `messages.yml` | `buzon.admin` |

Ningún comando acepta mensajes como argumento, porque el servidor registra los comandos.

## Permisos

| Permiso | Por defecto | |
|---|---|---|
| `buzon.usar` | todos | |
| `buzon.escucha` | **nadie, ni los OP** | Lee y responde casos |
| `buzon.supervisor` | **nadie, ni los OP** | Solo ve casos reportados, sin nombres |
| `buzon.admin` | OP | No permite leer mensajes |

Un comodín como `*` en LuckPerms concede **todos** los permisos, también los de escucha. Si lo usas, niega `buzon.escucha` y `buzon.supervisor` a quien no deba tenerlos.

## Cómo funciona

**Quien escribe** elige tema, si solo quiere que le lean o también un consejo, y si firma o no (anónimo por defecto). Después puede ver el estado, leer la respuesta, añadir hasta 2 mensajes, reportar una respuesta o borrar el caso. Si no está conectado cuando le responden, se le avisa al entrar, sin mostrar contenido.

**Quien escucha** filtra la bandeja, toma un caso, lo responde con vista previa, lo suelta, lo pasa o lo cierra. También puede pausar los envíos de quien escribió un caso, sin saber quién es. Las respuestas se firman siempre como "Equipo de escucha". Nadie ve en la bandeja sus propios casos.

**Quien supervisa** solo ve casos reportados y puede retirar la respuesta o descartar el reporte. No puede revisar los reportes de sus propias respuestas ni de sus propios casos. Al retirar una respuesta, el caso vuelve a la bandeja para otra persona.

## Privacidad

- El equipo no ve el nombre, el UUID, la IP ni la plataforma en los casos anónimos.
- La base de datos guarda el UUID para entregar respuestas y aplicar límites. **Quien administra el servidor y abre `buzon.db` podría identificar a la persona**, y el plugin lo explica antes de enviar.
- `buzon.db` no está cifrada. Limita quién tiene acceso a la carpeta y a las copias de seguridad: borrar un caso no lo borra de una copia anterior.
- Los casos se borran solos a los 30 días de crearse (configurable).
- Los textos nunca se escriben en el chat, los comandos, la consola ni los errores. Si algo falla, se anota solo la operación, el tipo de error y la línea del código.

### Registros del servidor

Esto lo controla el servidor y no el plugin:

- **Comandos.** El servidor anota `Nombre issued server command: /buzon`. No se ve ningún mensaje, pero sí quién abrió el buzón y a qué hora. Para que no se anote **ningún** comando:
  - Hasta Paper 26.3: `commands.log: false` en `spigot.yml`.
  - Desde Paper 26.4.1: `logging.command-execution: false` en `config/paper-global.yml`.
- **Nivel DEBUG.** En ese nivel, el servidor escribe lo que se envía en los diálogos de Java. No viene activado. Si lo está, el plugin lo avisa en la consola y no deja escribir desde Java hasta que se quite.
- **Otros plugins.** Un plugin que inspeccione paquetes podría leer lo que se escribe.

## Límites conocidos

- La Dialog API de Paper está marcada como **experimental en 26.1**. Desde 26.2 ya no, pero parte de ella sigue marcada como dependiente de la versión de Minecraft y podría cambiar.
- Los diálogos existen desde Minecraft 1.21.6. Un cliente más antiguo que entre con ViaVersion no verá los menús.
- En Bedrock los cuadros de texto son de un solo renglón.
- La disponibilidad del equipo no se guarda: al salir o reiniciar, todas las personas quedan ausentes.
- Requiere Paper; Folia no está soportado.

## Más información

- [Arquitectura](docs/ARQUITECTURA.md)
- [Plan de pruebas](docs/PRUEBAS.md)

## Créditos

- Autor: FiregartMC
- Apoyo en traducción y textos: Claude, de Anthropic
