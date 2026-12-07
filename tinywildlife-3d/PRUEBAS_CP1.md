# PRUEBAS_CP1 (0.1.66-luciernaga)

## Automático (hecho)
| Prueba | Resultado |
|---|---|
| Compilar contra Forge 47.3.0 (`gradle build`) | OK, al primer intento |
| `runClient` hasta el menú y carga de recursos | OK: "Especies cargadas: 13", ninguna "Especie ... ignorada" |
| Errores o excepciones del mod en `latest.log` | ninguno |
| Config | Forge avisó "tinywildlife-client.toml is not correct. Correcting": es lo esperado al sumar `glowScale` y `fireflyHalo` |
| Simulaciones (libélula, damisela, luciérnaga) | OK |

Avisos ajenos al mod: el inicio lento de glfw y Realms sin cuenta (cliente de desarrollo).

## Manual (pendiente, en juego)
- **Libélula:** caza desde la percha, patrulla, persecución territorial, puesta con la onda, guardia y sonido.
- **Damisela:** percha, salida de caza, exhibición entre machos, puesta posada y alas plegadas a varias distancias.
- **Luciérnaga:**
  - las 3 variedades en su bioma al atardecer;
  - antorcha cerca, jugador que corre (caída), lluvia y amanecer;
  - `glowScale` 0.5 y 1.5, y `fireflyHalo` apagado;
  - 20 verdes juntas (sincronía) y 5 amarillas con 2 hembras (diálogo);
  - `clear firefly` durante la aproximación;
  - con shaders, si los hay.
- **Rendimiento:** 64 halos cerca de la cámara (relleno aditivo) y FPS con el tope de criaturas.

## Fallas tras 3 intentos
Ninguna.
