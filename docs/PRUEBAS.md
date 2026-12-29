# Plan de pruebas

## Automáticas

`./gradlew test` comprueba, entre otras cosas:

| Archivo | Qué cubre |
|---|---|
| `BuzonServiceTest` | Estados, límites, seguimientos, bloqueos, reportes, borrado a los 30 días, reinicio e inyección SQL |
| `FlujosTest` | Pantallas completas: aviso de emergencia en cada paso, vista previa, permisos, jugador desconectado |
| `BedrockMenuServiceTest` | Formularios reales de Cumulus con respuestas válidas, cerradas e inválidas |
| `JavaMenuServiceTest` | Respuestas de los diálogos: clave de un solo uso, jugador equivocado y datos inválidos |
| `PrivacidadTest` | Un texto "canario" no aparece en la consola, el chat ni los errores, tampoco cuando algo falla |
| `AvisosTest` | A quién se avisa y a quién no, agrupación, preferencias, sonido y barra de acción |
| `ActualizacionTest` | Paso de 1.0.0 a la versión actual: mensajes, `config.yml` y `messages.yml` del dueño |
| `RecursosTest` | Permisos por defecto, prefijo y colores, textos que faltan y aviso de emergencia que no se puede quitar |

Las pruebas automáticas no abren un cliente de Minecraft. Antes de publicar una versión, haz también las manuales.

### Última verificación: 29/12/2026, versión 1.1.0

- Las pruebas automáticas pasan compilando contra Paper 26.1.2, 26.3 y 26.4.1 (beta).
- El mismo `.jar` se probó en servidores de esas tres versiones con un cliente simulado que usa el protocolo real de Java: actualización desde 1.0.0, avisos al equipo, envío, respuesta, jugador desconectado, reinicio, permisos, supervisión, respuestas manipuladas y búsqueda de textos en los registros.
- Bedrock se probó con los formularios reales de Cumulus y un Floodgate simulado.
- **Falta** la prueba manual con un cliente de Java y con uno de Bedrock a través de Geyser y Floodgate. Es la única que dice cómo se ven las pantallas.

## Manuales

Usa un servidor de pruebas y textos inventados. Necesitas tres cuentas: **A** escribe, **B** tiene `buzon.escucha` y **C** tiene `buzon.supervisor`.

### Java

1. Con A, usa `/buzon`. Se ve el aviso de emergencia. Con el juego en español de México, debajo sale la Línea de la Vida en pequeño; en otro idioma, no.
2. Elige un tema y escribe un mensaje de varios renglones. "Anónimo" viene elegido.
3. En la confirmación pulsa **Seguir editando**: el texto sigue ahí. Después envía.
4. Con B, usa `/buzon escucha`, abre el caso y comprueba que no aparece el nombre de A.
5. Toma el caso, responde, vuelve atrás desde la vista previa y luego envía.
6. Con A, lee la respuesta: la firma es "Equipo de escucha".
7. Añade dos mensajes de seguimiento. El tercero ya no se ofrece.
8. Pulsa Esc en cada pantalla: el juego sigue y no aparece ningún error.
9. Pasa el ratón por los botones: sale su explicación. Entre una pantalla y otra no se ve el juego.
10. Usa `/buzon respirar` y pulsa **Empezar**: el menú se quita y los títulos marcan el ritmo.

### Bedrock

1. Entra con un cliente de Bedrock mediante Geyser y Floodgate. Repite los pasos de Java.
2. Cierra cada formulario con la X. Al cerrar la confirmación, vuelve al borrador.
3. Con B en Java, comprueba que el caso de un jugador de Bedrock no se distingue de los demás.
4. Todos los botones muestran su dibujo; si alguno sale en negro y morado, cambia su textura en `iconos.yml`.
5. Quita Floodgate y reinicia: el plugin arranca sin errores y Java sigue funcionando.

### Avisos al equipo

1. Con B conectado y **ausente**, A envía un mensaje. En unos segundos B ve el aviso en el chat y encima de la barra de objetos, y oye un sonido. A no recibe ese aviso.
2. B apaga "Mensajes y reportes por atender" en `/buzon ajustes`: el siguiente mensaje no le avisa.
3. B sale y vuelve a entrar con mensajes sin atender: se le recuerda cuántos hay.
4. Cambia `prefijo` en `messages.yml`, usa `/buzon recargar` y repite: el aviso lleva el prefijo nuevo.

### Jugador desconectado

1. A envía un mensaje y sale. B responde.
2. A entra: a los pocos segundos ve "Tienes novedades en tu buzón. Escribe /buzon", sin contenido.
3. Tras leer la respuesta, sale y entra otra vez: ya no hay aviso.

### Reinicio

1. Con un caso tomado, uno respondido y un bloqueo activo, detén el servidor con `stop`.
2. Al iniciar, los tres siguen igual y todo el equipo aparece ausente.
3. Repite cerrando el proceso a la fuerza: los casos siguen ahí.

### Permisos

1. Un OP sin permisos asignados no puede usar `/buzon escucha` ni `/buzon supervision`.
2. Quita `buzon.escucha` a B con un caso abierto en pantalla y pulsa **Responder**: se rechaza.
3. A reporta una respuesta de B. C la ve sin nombres.
4. Da `buzon.supervisor` a B: no ve ese reporte.
5. C retira la respuesta. A ya no la ve, y el caso vuelve a la bandeja, pero no para B.

6. A reporta otra respuesta de B y C elige **Retirar y dar una pausa**: B no puede abrir la bandeja y C no sabe quién es.

### Actualización

1. Con la versión 1.0.0, deja un caso abierto y cambia algo en `config.yml` y en `messages.yml`.
2. Detén el servidor, cambia el `.jar` e inicia. El caso sigue ahí, tus cambios también y los archivos anteriores están en `copias`.

### Límites

1. Llega al límite diario y abre el formulario: los números de ayuda siguen visibles.
2. Con B, bloquea el caso de A: A no puede enviar, y B no sabe quién es.

### Que nada se filtre a los registros

1. Usa la palabra `CANARIO7391` en un mensaje, una respuesta y un seguimiento, desde Java y desde Bedrock.
2. Provoca un fallo: con el servidor detenido, sustituye una copia de `buzon.db` por un archivo de texto cualquiera e inicia. El plugin se desactiva y anota solo el tipo de error.
3. Busca la palabra:
   ```
   grep -r CANARIO7391 logs/
   zgrep CANARIO7391 logs/*.gz
   ```
   No debe aparecer nada. En Windows: `findstr /s CANARIO7391 logs\*.log`.
4. Busca también el nombre de A cerca de las líneas de MDA-Pl. Solo puede salir en líneas del propio servidor, como la entrada o `issued server command`.
