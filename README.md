<div align="center">

<p><img src="docs/img/banner.svg" alt="MDA Pl, Mensaje de Ayuda: un buzón de escucha entre jugadores" width="100%"></p>

![Paper 26.1 o posterior](https://img.shields.io/badge/Paper-26.1_o_posterior-3f7fd1?style=for-the-badge)
![Java 25](https://img.shields.io/badge/Java-25-ff8a5c?style=for-the-badge)
![Compatible con Java y Bedrock](https://img.shields.io/badge/Juego-Java_y_Bedrock-69b041?style=for-the-badge)
![Textos en español](https://img.shields.io/badge/Textos-Español-ff5d7d?style=for-the-badge)

**A veces solo hace falta que alguien te lea.**<br>
Un jugador escribe cómo se siente, de forma anónima si quiere,<br>
y una persona del equipo de escucha del servidor lo lee y le responde.

[Cómo funciona](#-cómo-funciona) · [Instalar](#-instalar) · [Comandos](#-comandos-y-permisos) · [Privacidad](#-privacidad) · [Compilar](#-compilar)

</div>

> [!CAUTION]
> **Esto no es un servicio de emergencia ni sustituye a profesionales.** Quienes responden son jugadores, y pueden tardar.
>
> En México: **Línea de la Vida 800 911 2000**, gratis, 24 horas. Peligro inmediato: **911**.

## ✨ Qué ofrece

| Rol | Qué puede hacer |
|:--|:--|
| 💌 **Quien escribe** | Es anónimo por defecto y elige si quiere un consejo o solo que le lean. Ve el estado y las respuestas, añade hasta 2 mensajes por caso, reporta una respuesta o borra su caso. |
| 🎧 **Quien escucha** | Tiene una bandeja con filtros. Toma, suelta, pasa o cierra casos y ve cómo quedará su respuesta antes de enviarla. Firma siempre como "Equipo de escucha" y tiene una guía breve para escuchar bien. |
| 🔎 **Quien supervisa** | Solo ve los casos reportados y nunca los nombres. Retira la respuesta o la deja como está. No puede revisar sus propias respuestas. |

- **Java y Bedrock por igual.** Diálogos de Paper en Java y formularios de Floodgate en Bedrock, con las mismas funciones.
- **Los números de ayuda siempre a la vista.** Salen en el menú principal, antes de enviar y también al llegar a un límite.
- **Números de 20 países.** Se cambian en `config.yml`, igual que el aviso.
- **Nada por comandos.** Se escribe en un cuadro de texto, así que el mensaje no pasa por el chat ni por la consola.

## 💬 Cómo funciona

```mermaid
flowchart LR
    A["💌 Escribe<br>su mensaje"] --> B["📥 Llega<br>a la bandeja"]
    B --> C["🎧 Alguien<br>toma el caso"]
    C --> D["👀 Vista previa<br>y respuesta"]
    D --> E["🔔 Aviso al jugador<br>sin contenido"]
    E --> F["💙 Lee la<br>respuesta"]
    F -. "seguimiento" .-> C
    F -. "reporte" .-> G["🔎 Supervisión"]
    G -. "si retira la respuesta" .-> B
```

- Si el jugador no está conectado cuando le responden, se le avisa al entrar.
- Quien escucha puede pausar los envíos de quien escribió un caso, sin saber quién es.
- Nadie ve en la bandeja sus propios casos.

## 📦 Instalar

| Necesitas | Versión |
|---|---|
| Paper | 26.1 o posterior |
| Java | 25 |
| Geyser y Floodgate | opcionales, para jugadores de Bedrock |

1. [Compila el plugin](#-compilar) y copia `build/libs/MDA-Pl-1.0.0.jar` en la carpeta `plugins`.
2. Inicia el servidor. Se crean `config.yml`, `messages.yml` y `buzon.db` en `plugins/MDA-Pl`.
3. **Revisa los números de ayuda** de `config.yml`, porque cambian con el tiempo. Los que dicen "confirma" tenían fuentes antiguas o que no coincidían, y de Guatemala no se encontró una línea nacional.
4. Da los permisos a tu equipo. Con LuckPerms:
   ```
   /lp user NOMBRE permission set buzon.escucha true
   /lp user NOMBRE permission set buzon.supervisor true
   ```
5. Aplica los [ajustes de registro](#registros-del-servidor) del servidor.

## 🎮 Comandos y permisos

| Comando | Qué hace | Permiso | Quién lo tiene |
|---|---|---|---|
| `/buzon` | Escribir, ver tus mensajes y leer respuestas | `buzon.usar` | todos |
| `/buzon lineas` | Líneas de ayuda por país | ninguno | todos |
| `/buzon escucha` | Bandeja del equipo de escucha | `buzon.escucha` | **nadie, ni los OP** |
| `/buzon supervision` | Respuestas reportadas | `buzon.supervisor` | **nadie, ni los OP** |
| `/buzon recargar` | Recargar `config.yml` y `messages.yml` | `buzon.admin` | OP, sin acceso a mensajes |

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

- [Arquitectura](docs/ARQUITECTURA.md): cómo está organizado el código y por qué.
- [Plan de pruebas](docs/PRUEBAS.md): qué se comprueba solo y qué conviene probar a mano.

<div align="center">

<br>

Hecho por **FiregartMC** 💙<br>
<sub>Apoyo en traducción y textos: Claude, de Anthropic</sub>

</div>
