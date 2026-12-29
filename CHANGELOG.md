# Novedades

Todos los cambios importantes de MDA Pl, del más reciente al más antiguo.

## [1.1.0] · 29/12/2026

### ✨ Nuevo

- **Avisos para el equipo de escucha.** Quien tiene `buzon.escucha` se entera por chat, encima de la barra de objetos y con un sonido cuando llega un mensaje nuevo, cuando añaden algo a un caso que lleva, cuando le pasan uno o al entrar si hay mensajes esperando. Supervisión recibe lo mismo con los reportes.
- **Prefijo propio.** `prefijo`, en `messages.yml`, admite todo MiniMessage: degradados, arcoíris, negritas o nada.
- **Paleta de colores.** Se cambia un color en `paleta` y cambia en todas las pantallas. También puedes crear los tuyos y usarlos como `<micolor>`.
- **Pantallas nuevas en Java y en Bedrock**, sin paquete de recursos. En Java, objetos del juego, botones en columnas y explicaciones al pasar el ratón. En Bedrock, botones con dibujos y una explicación debajo. Todo se cambia en `iconos.yml`.
- **Un respiro.** Una pausa guiada para respirar, con títulos en la pantalla: `/buzon respirar`.
- **Elegir el tema con botones** antes de escribir, y decir si se quiere una lectura con calma o pronto. Los que piden "pronto" salen antes en la bandeja.
- **¿Te ayudó?** Quien recibe una respuesta puede decirlo, y también cerrar su propio caso.
- **Mis avisos.** Cada persona elige qué avisos recibe y si suenan: `/buzon ajustes`.
- **Plantillas de respuesta** para el equipo, editables en `messages.yml`.
- **Cómo va el buzón.** Totales y tiempo habitual de respuesta, sin nombres ni casos.
- **Filtro "Por atender"**, que reúne lo que espera a alguien del equipo.
- **Retirar y dar una pausa.** Supervisión puede apartar unos días a quien dio una mala respuesta, sin saber quién es.
- **Casos olvidados.** Un caso tomado que lleva 48 horas sin respuesta vuelve solo a la bandeja.
- **Horario del equipo**, que se muestra cuando no hay nadie disponible.
- Comandos directos `/buzon mensajes`, `/buzon respirar` y `/buzon ajustes`, y el alias `/mda`.

### 🔧 Cambios

- **El aviso de emergencia es general** y sirve para cualquier país. La Línea de la Vida queda en un renglón pequeño, solo para quien juega en español de México, y en la lista de líneas de ayuda.
- Ese aviso sale en el menú principal, antes de enviar y al llegar a un límite. Ya no se repite en cada pantalla.
- Los archivos de configuración **se ponen al día solos** al actualizar, conservando lo que hayas cambiado.
- En Java, una pantalla pasa a la siguiente sin cerrarse entre medias.

### 🐛 Corregido

- El equipo de escucha no se enteraba de los mensajes nuevos: solo había un recordatorio cada cierto tiempo, y solo para quien estuviera marcado como disponible.

### ⏫ Actualizar desde 1.0.0

1. Detén el servidor y **guarda una copia** de la carpeta `plugins/MDA-Pl`.
2. Cambia el `.jar` y borra el anterior.
3. Inicia el servidor. Los mensajes se conservan, `config.yml` y `messages.yml` se actualizan con tus cambios y los originales quedan en `plugins/MDA-Pl/copias`.

La base de datos cambia de formato y la versión 1.0.0 ya no puede abrirla. Para volver atrás hace falta la copia del paso 1.

## [1.0.0] · 27/12/2026

- Primera versión: buzón anónimo, equipo de escucha, supervisión, líneas de ayuda de 20 países y menús para Java y Bedrock.
