## Libélula (id `dragonfly`, 0.1.64-libelula, DRAGONFLY_PROMPTS): compila, NO PROBADA en juego

### Hecho
- Arte: `tools/dragonfly/arte.py`, todo por código, sin IA. Genera:
  - `dragonfly.png` (256×256);
  - `render/DragonflyAtlasRects.java`;
  - plantilla y contacto en `tools/dragonfly/salida/`.
- Cuerpo: `DragonflyAnatomy` y `DragonflyModel`:
  - abdomen en 3 eslabones que siguen el rumbo con retraso;
  - 4 alas en tijera, desfasadas medio ciclo;
  - ojos del color de la variedad, cercos, patas en "canasta" al volar;
  - ondas en el agua.
- Conducta: `DragonflyBrain` y `DragonflyState` sobre `ButterflyState`:
  - estados: percha, salida de caza, patrulla, suspendida, persecución, puesta, guardia, huida;
  - piezas nuevas: `PreyTarget`, `PhantomPrey`, `WaterRipple`, `DragonflySpawner`.
- Sonido: `DragonflySounds` y `tools/dragonfly_sonido/sintetizar.py`. Genera 3 .ogg de aletazo (mono, 44.1 kHz, −10 dBFS). Volumen en la config: `dragonflySoundVolume`.
- Archivos comunes tocados: SpeciesDef (`Dragonfly`), SpeciesLoader, Behavior, Brains, Anatomies, Creature, InsectRenderer, ClientHooks, ClientConfig, sounds.json, lang.

### Decisiones (criterio de autonomía)
| Tema | Pedido | Hecho | Por qué |
|---|---|---|---|
| Vuelo | propio, con inercia | `flyTo` propio (accel/brake, giro máximo, 3 sondas, subir y girar si hay algo al frente) | `ButterflyBrain.solidAt` toma el agua como sólida |
| Superficie del agua | volar sobre el agua | `MOTION_BLOCKING`, tope del agua = h−1+0.89 | ya probado en la mariposa (cliente) |
| Presa | mosquito invisible | `PhantomPrey` por individuo, detrás de la interfaz `PreyTarget` | si mañana hay presas reales, se cambia el objetivo sin tocar la caza |
| Ondas | en el agua | anillo estático de 32 y quads horizontales en la tanda translúcida de las alas | la tanda de sombra usa la textura de sombra; no se suma una tanda nueva |
| Toque de la puesta | rozar el agua | bajada directa de 0.12 bl/tick (`DIP_DROP`) | la simulación mostró que con el control común no tocaba (ver SIMULACION §6) |
| Color de ojos | por variedad | `drawEyes` sobrescrito con `setEyeColor` | `InsectAnatomy` fija un solo color |
| Machos y hembras | territorio de machos | `male_share` 0.6; solo los machos patrullan, persiguen y guardan | dato, sin código para cambiarlo |
| Persecución | sin límite claro | tope de 2 a la vez (`max_chases`), validado cada tick | costo, y para no ver una nube de persecuciones |
| Intruso expulsado | huye | pierde percha y patrulla, y busca otra | si no, vuelve al mismo lugar enseguida |
| Puesta | punto en el agua | sorteo ponderado ×3 dentro del territorio de un macho de su variedad | favorece la guardia, como en la naturaleza |
| Noche y lluvia | se esconden | duerme en la percha más cercana; se elimina cuando no se ve (36 bl o fuera del cono de 65°) | igual criterio que la mariposa |
| Bloque `butterfly` | reusar | obligatorio para la libélula, sin warmth ni courtship; dieta ficticia | `ButterflyState` lo necesita para la huida y el zigzag |
| SoundEvent | sin registro | `createVariableRangeEvent` + sounds.json | mod solo de cliente |
| Sonido | aletazo al chocar o cazar | 7-10 clics a ~50 Hz (3-5 kHz, ruido filtrado) más una resonancia débil de 400 Hz; máximo 2 a la vez, ~8 bl | síntesis por FFT con numpy (sin scipy ni ffmpeg); `soundfile` instalado |
| Agua para aparecer | cerca de agua dulce | sobre el agua, o a ≤ 6 bl de agua fuera de `#is_ocean` / `#is_beach` | 10 muestras; el bioma del punto tampoco puede ser excluido |

### Vuelo (investigación y fuentes)
Las citas son de bibliografía conocida; no se volvieron a verificar en línea en esta sesión.
- Alas anteriores y posteriores con mando independiente:
  - en crucero, la posterior va adelantada en fase;
  - suspendidas, en contrafase;
  - 25-40 Hz en Anisoptera grandes.
  - Fuentes: Wakeling & Ellington 1997, "Dragonfly flight" I-III, J Exp Biol 200:543-600; Alexander 1984, J Exp Biol 109:379-383.
  - Aquí: medio ciclo de desfase a 12-16 Hz, bajado para el ritmo de 20 ticks y los 60 cuadros/s.
- Intercepción por rumbo constante (no persecución pura); éxito del 90-97 % en Libellulidae.
  - Fuentes: Olberg, Worthington & Venator 2000, J Comp Physiol A 186:155-162; Mischiati et al. 2015, Nature 517:333-338.
  - Aquí: intercepción predictiva y éxito del 60 %, para que se vean fallos.
- Perchas y patrullas:
  - las "perchers" (Libellulidae) salen de una percha y vuelven a ella;
  - las "fliers" (Aeshnidae) patrullan;
  - los machos defienden un tramo de orilla y expulsan a los intrusos;
  - las hembras ponen tocando el agua con la punta del abdomen, a veces con el macho en guardia sin contacto.
  - Fuentes: Corbet 1999, "Dragonflies: Behaviour and Ecology of Odonata" (Cornell UP), caps. 9-11; Corbet 1980, Annu Rev Entomol 25:189-217.
- Aletazo audible: choque de alas en encuentros y en giros bruscos (Corbet 1999). Aquí lo dispara la persecución y la caza lograda.
- Termorregulación: no vuelan con frío o lluvia; las de climas fríos (p. ej. Libellula quadrimaculata) toleran menos temperatura (Corbet 1999; May 1976, Ecol Monogr 46:1-32). Aquí: `min_temperature` por variedad y actividad 0 con lluvia.

### Placeholders
- Textura por código: las venas siguen densas sobre el borde de ataque. La repinta el usuario.
- Sonido sintetizado: el final queda pendiente (ElevenLabs o grabación).

### Riesgos (para CP1)
- Nada probado en juego. Revisar:
  - frenada en los extremos de la patrulla;
  - que las ondas no queden por debajo del agua (LIFT 0.01) y que no titilen;
  - que la percha caiga en la punta de cañas y bambú.
- Aliasing del aleteo con menos de 60 cuadros/s (ver SIMULACION §7).
- Abdomen ×2.5 más grueso a más de 20 bl (grosor mínimo común).
- `findPerch` (24 muestras) puede no encontrar nada en orillas peladas: en ese caso patrulla o reubica, y nunca se posa en el aire.
- Nenúfares: tienen colisión, así que el toque los esquiva (`solid`) y no hay onda encima de uno.
