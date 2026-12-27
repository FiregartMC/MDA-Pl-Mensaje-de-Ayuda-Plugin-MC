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
| `config` | `config.yml` y `messages.yml`. |

## Equivalencia de pantallas

| Descripción | Java | Bedrock |
|---|---|---|
| `MenuView` | diálogo con botones | `SimpleForm` |
| `ConfirmView` | diálogo de confirmación | `ModalForm` |
| `FormView` | diálogo con campos | `CustomForm` |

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
- El recordatorio de casos pendientes es periódico y no instantáneo, para que no se deduzca quién acaba de cerrar el menú.
- Las listas muestran la fecha sin la hora.
- `PRAGMA secure_delete` sobrescribe en el archivo lo que se borra.
