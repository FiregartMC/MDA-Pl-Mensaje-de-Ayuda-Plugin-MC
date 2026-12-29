# Arquitectura

```
comando ──► flujo ──► servicio ──► datos (SQLite, un hilo propio)
              │
              └─► MenuService ─► MenuSelector ─┬─ BedrockMenuService (Floodgate + Cumulus)
                                               └─ JavaMenuService    (Dialog API de Paper)
```

| Paquete | Responsabilidad |
|---|---|
| `comando` | `/buzon`. Solo abre pantallas. |
| `flujo` | Qué pantalla sigue a cuál. No sabe si el jugador es de Java o de Bedrock. |
| `menu` | Descripción neutral de una pantalla (`MenuView`, `ConfirmView`, `FormView`) y la interfaz `MenuService`. |
| `menu.java`, `menu.bedrock` | Dibujan esas descripciones. Son las únicas clases que usan cada API. |
| `servicio` | Reglas: límites, estados, permisos sobre un caso, reportes y bloqueos. No usa la API de Bukkit para nada que dependa del hilo. |
| `datos` | Conexión, esquema y consultas parametrizadas. |
| `modelo` | Lo que el servicio entrega a los flujos. **Ningún tipo contiene un UUID.** |
| `config` | `config.yml`, `messages.yml` e `iconos.yml`, y su puesta al día entre versiones. |

## Equivalencia de pantallas

| Descripción | Java | Bedrock |
|---|---|---|
| `MenuView` | diálogo con botones | `SimpleForm` |
| `ConfirmView` | diálogo de confirmación | `ModalForm` |
| `FormView` | diálogo con campos | `CustomForm` |
| `Icono` | símbolo en el botón y objeto junto al texto | textura del juego en el botón |
| detalle de un botón | explicación al pasar el ratón | segundo renglón del botón |
| `Campo.Interruptor` | casilla | interruptor |

Los dos lados reciben la misma pantalla y cada uno la dibuja con lo que su edición sabe hacer. Ninguno usa paquete de recursos.

En Java los diálogos no se cierran al pulsar un botón, para que no haya un corte entre pantallas. Por eso cada camino termina en otra pantalla o en `MenuService.cerrar`. Si un botón no lleva a ninguna parte, a los 3 segundos otra pulsación quita el diálogo.

## Avisos

`BuzonService` solo conoce la interfaz `Avisador`; `Avisos` decide a quién, cuándo y cómo se avisa.

- Lo que llega en unos segundos se reúne en un solo aviso, que sale en un momento al azar.
- Antes de avisar se vuelve a preguntar a la base de datos si esa persona puede atender el caso. Quien escribió un caso no recibe aviso de él aunque sea del equipo.
- Un aviso nunca dice de qué caso se trata ni qué contiene.

## Actualizaciones

- **Base de datos.** El esquema lleva un número de versión y cada cambio se aplica una vez, dentro de una transacción.
- **Archivos.** `Actualizador` compara tres versiones de cada archivo: el original de la versión anterior (`anteriores/`), el del dueño y el nuevo. Lo que el dueño no tocó toma el valor nuevo; lo que cambió se conserva. El archivo anterior queda en `copias/`.

## Hilos

- La base de datos usa una sola conexión en un solo hilo. Cada operación es una transacción, así que dos personas no pueden tomar el mismo caso a la vez.
- Todo lo que toca a un jugador vuelve al hilo principal (`Hilo`).
- Al apagar, se terminan las escrituras pendientes antes de cerrar.

## Decisiones de privacidad

- `TextoPrivado` envuelve cada mensaje; su `toString()` no muestra el contenido.
- `RegistroSeguro` es la única salida a la consola. Nunca escribe el mensaje de una excepción, porque algunas bibliotecas incluyen en él el valor recibido.
- Cada diálogo de Java lleva una clave al azar de un solo uso: un cliente modificado no puede pulsar botones que no ve.
- Los permisos se comprueban otra vez en cada acción, no solo al abrir el menú.
- Un bloqueo solo se muestra en el caso que lo originó. Si apareciera en los demás casos de esa persona, revelaría que son de la misma.
- Pasar un caso a quien lo escribió lo devuelve a la bandeja sin explicarlo, por lo mismo.
- El aviso de un mensaje nuevo sale tras una espera al azar y no al instante, para que no se deduzca quién acaba de cerrar el menú.
- Las listas muestran la fecha sin la hora.
- `PRAGMA secure_delete` sobrescribe en el archivo lo que se borra.
