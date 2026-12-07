# SIMULACION_LUCIERNAGA (0.1.66-luciernaga)
Simulación fuera del juego (`sim_firefly.py`, fuera del repo), con los números de firefly.json y las reglas de FireflyBrain y FireflyModel, sin bloques. Compila contra Forge 47.3.0 (BUILD SUCCESSFUL). No corrida en juego (CP1).

## 1. Datos
- Validación con las reglas de SpeciesLoader.parseFirefly: OK.
  - Las 3 variedades están en la tabla.
  - `sync` solo con rafaga.
  - El espaciado supera al destello.
  - `water_varieties` existen.
- S = 0.20, 35 % de hembras, actividad de día 0 en la especie y en cada variedad. La azul no tiene hembras.

## 2. Destello
- **Amarilla:** 71 destellos en 10 min, con un ciclo de 6.0 a 10.8 s. Encendida el 8.8 % del tiempo. El pico llega a 1.0 aunque suba en 2 o 3 ticks.
- **Verde, sin sincronía:** rafagas de 5 a 8 destellos (56 rafagas en 10 min). Cada destello llega a 1.0. Entre destellos (250 ms) la envolvente baja a 0.05-0.15, así que se ven separados.
- **Azul:** encendida el 67 % del tiempo (esperado ~70 %), con pausas de 10 a 20 s.
- **Arco en J:** baja 0.06 bl y sube 0.16 bl por destello. Después la altura vuelve suave a la buscada.

## 3. Sincronía (20 verdes en una celda, K = 0.03 rad/tick)
- R pasa de 0.13 a más de 0.9 en ~8 s y queda en 0.99. Sin acople queda en 0.18 (control).
- **Riesgo:** sincroniza muy rápido. Las "ondas" se verían solo al principio y en los bordes de celda. Si hace falta, bajar `coupling` en el JSON.

## 4. Caída de susto
- Desde 0.5 / 2.5 / 3.0 bl tarda 6 / 13 / 14 ticks. La luz se apaga en 4 ticks, antes de tocar.
- Queda quieta 100 a 240 ticks, multiplicados por la inquietud del individuo.

## 5. Luz de bloque
| Luz de bloque | 4 | 6 | 8 | 10 | 12 | 14 |
|---|---|---|---|---|---|---|
| Factor de la linterna | 1.00 | 1.00 | 0.67 | 0.33 | 0 | 0 |

## 6. Halo (glowScale 1.0)
| Distancia | Intensidad 1.0 | Intensidad 0.3 |
|---|---|---|
| 1 bl | 0.60 bl (tope de cerca) | 0.32 bl |
| 3 a 48 bl | 0.63 bl | 0.32 bl |
| 128 bl | 0.63 bl | 0.51 bl (mínimo en pantalla) |

- Alfa: i^1.2.
- El margen de descarte (4.5 S) cubre el halo mayor con `glowScale` 1.5.

## 7. Diálogo
- La hembra responde a los 32-44 ticks, dentro del refractario (200).
- Tope de 4 machos por hembra.
- El macho se posa a 0.3-0.8 bl, fuera del cuerpo de ella (medio ancho de 0.0115 bl). Queda 120-300 ticks; la hembra queda 600 sin responder.
- Con tope local de 8 amarillas: ~3 hembras y ~5 machos.

## 8. Anatomía
- Cuerpo de 0.19 bl.
- Élitros de 0.116 × 0.072 bl.
- Linterna de 0.040 × 0.056 bl.
- Quads cerca: ~256 armados, de los que se emite ~la mitad (solo las caras que miran a la cámara). Lejos (10 a 14 bl): una cinta y un punto. Más de 14 bl: solo el halo.
