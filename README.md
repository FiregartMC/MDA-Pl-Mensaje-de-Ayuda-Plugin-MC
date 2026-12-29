<div align="center">

<p><img src="docs/img/banner.svg" alt="MDA Pl, Mensaje de Ayuda: un buzón de escucha entre jugadores" width="100%"></p>

![Paper 26.1 o posterior](https://img.shields.io/badge/Paper-26.1_o_posterior-3f7fd1?style=for-the-badge)
![Java 25](https://img.shields.io/badge/Java-25-ff8a5c?style=for-the-badge)
![Compatible con Java y Bedrock](https://img.shields.io/badge/Juego-Java_y_Bedrock-69b041?style=for-the-badge)
![Textos en español](https://img.shields.io/badge/Textos-Español-ff5d7d?style=for-the-badge)

**A veces solo hace falta que alguien te lea.**<br>
Un jugador escribe cómo se siente, de forma anónima si quiere,<br>
y una persona del equipo de escucha del servidor lo lee y le responde.

[Novedades](#-novedades) · [Cómo funciona](#-cómo-funciona) · [Instalar](#-instalar) · [Personalizar](#-personalizar) · [Comandos](#-comandos-y-permisos) · [Privacidad](#-privacidad) · [Compilar](#-compilar)

</div>

> [!NOTE]
> Es un espacio de apoyo entre jugadores: **no es un servicio de emergencia ni sustituye a profesionales**, y las respuestas pueden tardar. Si tú o alguien corre peligro, llama al número de emergencias de tu país o busca a un adulto de confianza.

<p align="center"><img src="docs/img/menus.png" alt="El menú principal en Java, con botones en dos columnas, y en Bedrock, con un dibujo en cada botón" width="100%"><br>
<sub>Ilustración de los menús. Usan solo cosas del juego, sin paquete de recursos.</sub></p>

## 🎉 Novedades

**Versión 1.1.0**

- 🔔 **El equipo se entera** cuando llega un mensaje: chat, barra de acción y sonido.
- 🎨 **Prefijo y colores a tu gusto**, con todo MiniMessage.
- 🖼️ **Pantallas nuevas** en Java y en Bedrock, con dibujos del propio juego.
- 🌬️ **Un respiro**: una pausa guiada para respirar.
- 💬 **Plantillas de respuesta**, "¿Te ayudó?", totales del buzón y más.

La lista completa y cómo actualizar desde 1.0.0 están en [CHANGELOG.md](CHANGELOG.md).

## ✨ Qué ofrece

| Rol | Qué puede hacer |
|:--|:--|
| 💌 **Quien escribe** | Es anónimo por defecto y elige el tema, si quiere un consejo o solo que le lean, y si es con calma o pronto. Ve el estado y las respuestas, dice si le ayudaron, añade hasta 2 mensajes por caso, reporta una respuesta y cierra o borra su caso. |
| 🎧 **Quien escucha** | Recibe un aviso cuando hay algo por atender. Toma, suelta, pasa o cierra casos, responde desde cero o con una plantilla y ve cómo quedará antes de enviar. Firma siempre como "Equipo de escucha" y tiene una guía breve. |
| 🔎 **Quien supervisa** | Solo ve los casos reportados y nunca los nombres. Retira la respuesta, la deja como está o da una pausa a quien la escribió. No puede revisar sus propias respuestas. |

- **Java y Bedrock por igual.** Diálogos de Paper en Java y formularios de Floodgate en Bedrock, con las mismas funciones.
- **Avisos discretos.** Solo dicen que hay algo que ver, nunca qué ni de quién. Cada persona elige cuáles recibe y si suenan.
- **Líneas de ayuda de 20 países**, siempre a un botón. Se cambian en `config.yml`, igual que el aviso.
- **Nada por comandos.** Se escribe en un cuadro de texto, así que el mensaje no pasa por el chat ni por la consola.

## 💬 Cómo funciona

```mermaid
flowchart LR
    A["💌 Escribe<br>su mensaje"] --> B["🔔 El equipo<br>recibe un aviso"]
    B --> C["🎧 Alguien<br>toma el caso"]
    C --> D["👀 Vista previa<br>y respuesta"]
    D --> E["🔔 Aviso al jugador<br>sin contenido"]
    E --> F["💙 Lee la<br>respuesta"]
    F -. "seguimiento" .-> C
    F -. "reporte" .-> G["🔎 Supervisión"]
    G -. "si retira la respuesta" .-> B
```

- Si el jugador no está conectado cuando le responden, se le avisa al entrar.
- El aviso al equipo sale unos segundos después, en un momento al azar, para que no se deduzca quién acaba de escribir.
- Quien escucha puede pausar los envíos de quien escribió un caso, sin saber quién es.
- Nadie ve en la bandeja sus propios casos.

## 📦 Instalar

| Necesitas | Versión |
|---|---|
| Paper | 26.1 o posterior |
| Java | 25 |
| Geyser y Floodgate | opcionales, para jugadores de Bedrock |

1. [Compila el plugin](#-compilar) y copia `build/libs/MDA-Pl-1.1.0.jar` en la carpeta `plugins`.
2. Inicia el servidor. Se crean `config.yml`, `messages.yml`, `iconos.yml` y `buzon.db` en `plugins/MDA-Pl`.
3. **Revisa los números de ayuda** de `config.yml`, porque cambian con el tiempo. Los que dicen "confirma" tenían fuentes antiguas o que no coincidían, y de Guatemala no se encontró una línea nacional.
4. Da los permisos a tu equipo. Con LuckPerms:
   ```
   /lp user NOMBRE permission set buzon.escucha true
   /lp user NOMBRE permission set buzon.supervisor true
   ```
5. Aplica los [ajustes de registro](#registros-del-servidor) del servidor.

¿Vienes de la versión 1.0.0? Sigue los [pasos para actualizar](CHANGELOG.md#-actualizar-desde-100). Se conservan los mensajes y tus cambios.

## 🎨 Personalizar

Después de cambiar un archivo usa `/buzon recargar`.

**El prefijo y los colores**, en `messages.yml`. Admiten todo [MiniMessage](https://docs.papermc.io/adventure/minimessage/format):

```yaml
prefijo: "<gradient:#ff7eb3:#7afcff><b>MiServidor</b></gradient> <dark_gray>»</dark_gray> "

paleta:
  principal: "#d8a7ff"   # cambia aquí y cambia en todas las pantallas
  acento: "#8fd3ff"
```

| Archivo | Qué se cambia ahí |
|---|---|
| `messages.yml` | Prefijo, paleta, todos los textos y las plantillas de respuesta |
| `iconos.yml` | El dibujo de cada botón en Java y en Bedrock, o quitarlos todos |
| `config.yml` | Aviso de emergencia, líneas por país, límites, avisos y sonido, temas, y qué funciones están activas |

En los menús de Bedrock solo existen los colores clásicos: cada color se cambia por el más parecido, y los títulos y botones salen sin color.

## 🎮 Comandos y permisos

| Comando | Qué hace | Permiso | Quién lo tiene |
|---|---|---|---|
| `/buzon` | Abrir el menú principal. También vale `/mda` | `buzon.usar` | todos |
| `/buzon mensajes` | Tus mensajes y sus respuestas | `buzon.usar` | todos |
| `/buzon ajustes` | Qué avisos recibes y si suenan | `buzon.usar` | todos |
| `/buzon respirar` | Una pausa guiada para respirar | ninguno | todos |
| `/buzon lineas` | Líneas de ayuda por país | ninguno | todos |
| `/buzon escucha` | Panel del equipo de escucha | `buzon.escucha` | **nadie, ni los OP** |
| `/buzon supervision` | Respuestas reportadas | `buzon.supervisor` | **nadie, ni los OP** |
| `/buzon recargar` | Recargar los archivos de configuración | `buzon.admin` | OP, sin acceso a mensajes |

> [!WARNING]
> Un comodín como `*` en LuckPerms concede **todos** los permisos, también los de escucha. Si lo usas, niega `buzon.escucha` y `buzon.supervisor` a quien no deba tenerlos.

## 🔒 Privacidad

- El equipo no ve el nombre, el UUID, la IP ni la plataforma en los casos anónimos.
- Los textos nunca se escriben en el chat, los comandos, la consola ni los errores.
- Los casos se borran solos a los 30 días de crearse (configurable).
- La base de datos guarda el UUID para entregar respuestas y aplicar límites.

> [!NOTE]
> **Anónimo no quiere decir imposible de identificar.** Quien administra el servidor y abre `buzon.db` podría saber quién escribió, y el plugin lo explica antes de enviar. El archivo no está cifrado: limita quién puede ver la carpeta y las copias de seguridad. Borrar un caso no lo borra de una copia anterior.

### Registros del servidor

Esto lo controla el servidor y no el plugin:

- **Comandos.** El servidor anota `Nombre issued server command: /buzon`. No se ve ningún mensaje, pero sí quién abrió el buzón y a qué hora. Para que no se anote **ningún** comando:

  | Versión de Paper | Archivo | Ajuste |
  |---|---|---|
  | Hasta 26.3 | `spigot.yml` | `commands.log: false` |
  | Desde 26.4.1 | `config/paper-global.yml` | `logging.command-execution: false` |

- **Nivel DEBUG.** En ese nivel, el servidor escribe lo que se envía en los diálogos de Java. No viene activado. Si lo está, el plugin lo avisa en la consola y no deja escribir desde Java hasta que se quite.
- **Otros plugins.** Un plugin que inspeccione paquetes podría leer lo que se escribe.

## 🔨 Compilar

Con un JDK 25 instalado:

```bash
./gradlew build          # Linux y macOS
gradlew.bat build        # Windows
```

`build` también ejecuta las pruebas. Para compilar contra otra versión de Paper:

```bash
./gradlew build -PpaperVersion=26.3.build.+
```

<details>
<summary><b>Límites conocidos</b></summary>

<br>

- La Dialog API de Paper está marcada como **experimental en 26.1**. Desde 26.2 ya no, pero parte de ella sigue marcada como dependiente de la versión de Minecraft y podría cambiar.
- Los diálogos existen desde Minecraft 1.21.6. Un cliente más antiguo que entre con ViaVersion no verá los menús.
- En Bedrock los cuadros de texto son de un solo renglón.
- La disponibilidad del equipo no se guarda: al salir o reiniciar, todas las personas quedan ausentes.
- Requiere Paper; Folia no está soportado.

</details>

## 📚 Más información

- [Novedades](CHANGELOG.md): qué cambió en cada versión.
- [Arquitectura](docs/ARQUITECTURA.md): cómo está organizado el código y por qué.
- [Plan de pruebas](docs/PRUEBAS.md): qué se comprueba solo y qué conviene probar a mano.

<div align="center">

<br>

Hecho por **FiregartMC** 💙<br>
<sub>Apoyo en traducción y textos: Claude, de Anthropic</sub>

</div>
