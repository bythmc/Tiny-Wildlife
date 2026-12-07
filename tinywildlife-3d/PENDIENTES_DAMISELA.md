## Damisela (id `damselfly`, 0.1.65-damisela, DAMSELFLY_PROMPTS F1 a F3): compila, NO PROBADA en juego

### Hecho
- **F1 arte:** `tools/damselfly/arte.py`, copia del generador de la libélula, sin IA. Genera:
  - `damselfly.png` (256×256);
  - `render/DamselflyAtlasRects.java`;
  - plantilla y contacto en `tools/damselfly/salida/`.
- **F2 cuerpo:** `DamselflyAnatomy` y `DamselflyModel`, copias de los de la libélula:
  - ojos separados;
  - piel de punta propia;
  - patas solo posada;
  - alas plegadas en reposo, apertura del caloptérix, cabeceo de exhibición y punta hundida.
- **F3 conducta:** `DamselflyBrain` y `DamselflyState`, más `damselfly.json`.
  - Estados: PERCH, FLUTTER, SALLY, DISPLAY, OVIPOSIT, GUARD, FLEE.
  - Reusa `PreyTarget`/`PhantomPrey`, `WaterRipple`, `DragonflySpawner` (regla de agua dulce) y el comando genérico.
- **Archivos comunes tocados:** SpeciesDef (`Damselfly`, `DamselFlight`, `Display`, `DamselOviposit`, `RestFold`; reusa `Hunt` y `Water`), SpeciesLoader, Behavior, Brains, Anatomies, Creature, InsectRenderer, ClientHooks, SpawnDirector, DragonflySpawner, lang.

### Decisiones (criterio de autonomía)
| Tema | Pedido | Hecho | Por qué |
|---|---|---|---|
| Ids de variedad | caloptérix / azul_fina / roja | `calopteryx`, `blue`, `red` | nombres en inglés (regla común; ARTE_DAMSELFLY ya los usa) |
| Punta azul | anillos + punta azul | piel `TIP` por variedad para el último eslabón | la libélula repite una sola piel en los 3 eslabones |
| Venas del ala clara | como la libélula, más simples | contorno sólido, 1 nervadura longitudinal y venas claras | con 8 texels de alto las venas oscuras tapaban la membrana |
| Plegado | 1.30 arriba / 1.40 atrás | primero eleva y después gira sobre el eje lateral; la cuerda gira al revés (borde de fuga arriba) | así queda sobre el abdomen; con la cuerda hacia abajo cortaba el cuerpo |
| Exhibición | el intruso se retira | el intruso pierde su percha y revolotea a otra a ≥ 3 bl del residente | sin persecución, como pide el documento |
| Quién exhibe | macho territorial | el que está posado (en PERCH o GUARD) cuando el otro entra al radio | el residente es el posado |
| Puesta | lirio, caña o pasto acuático cerca de un macho | `oviposit.plants` a ≤ 1 bl del agua (`waterNear`); peso ×3 cerca de un macho | dato, sin código para cambiar plantas |
| Onda de la puesta | cada 40 ticks | en la punta, acotada al bloque de agua más cercano (±0.45) | si la planta está en la orilla, la punta puede caer en tierra |
| Guardia | posado a ≤ 1.5 de ella | busca percha alrededor de la hembra cada 20 ticks; si no hay, queda suspendido a su lado a 0.5 sobre el agua | no siempre hay percha a 1.5 |
| Machos y percha baja | ≤ 0.8 sobre el agua | peso ×3 en `findPerch` | preferencia, no exclusión |
| Éxito de caza | sin dato | `success` 0.6 sin efecto visible (siempre pausa y vuelve) | sin sonido ni presa real que mostrar |
| Sonido | sin sonido | ninguno | pedido |
| Menú K | "Damiselas" | no existe menú K; `disabledSpecies` en la config sirve con `damselfly` | igual que las demás especies |
| Movimiento de prueba (F2) | temporal | no hace falta: F3 entra en la misma entrega | |
| ≈36 quads | a ≤ 10 bl | ~190 (cuerpo torneado reusado) | bajar a 36 exige un modelo de cintas aparte; anotado |
| Aparición | la de la libélula | `DragonflySpawner` con la regla de agua de cualquiera de las dos | reuso pedido, sin copiar |

### Vuelo (investigación y fuentes)
Las citas son de bibliografía conocida; no se volvieron a verificar en línea en esta sesión.
- **Zygoptera:**
  - vuelo más lento y menos maniobrable que Anisoptera;
  - las 4 alas casi iguales y pecioladas;
  - aleteo de 15-30 Hz en especies chicas;
  - más "clap and fling" en el golpe alto;
  - delanteras y traseras desfasadas, a menudo cerca de la contrafase.
  - Fuentes: Rüppell 1989, J Exp Biol 144:13-42; Sato & Azuma 1997, J Exp Biol 200:1765-1779.
  - Aquí: 10-14 Hz, bajado para el ritmo de 20 ticks y los 60 cuadros/s.
- **Reposo:**
  - la mayoría pliega las alas juntas sobre el abdomen;
  - Lestidae las deja entreabiertas;
  - Calopteryx las abre y cierra de a ratos posado ("wing-clapping"), que se asocia a señal y termorregulación.
  - Fuente: Corbet 1999, "Dragonflies: Behaviour and Ecology of Odonata", cap. 9.
- **Territorio y exhibición en Calopteryx:**
  - machos posados en perchas bajas sobre agua corriente;
  - despliegue con aleteo y abdomen levantado ante machos y hembras.
  - Fuentes: Waage 1973, Behaviour 47:240-256; Córdoba-Aguilar & Cordero-Rivera 2005, Neotrop Entomol 34:861-879.
- **Puesta:**
  - muchas Zygoptera ponen endofíticamente en tallos o hojas flotantes, posadas, con el abdomen curvado hacia el agua;
  - el macho guarda sin contacto en Calopteryx;
  - en Coenagrionidae suele ser en tándem, que aquí no se hace (pedido).
  - Fuente: Corbet 1999, cap. 2.

### Placeholders
- Textura por código, para repintar.
- Nombres finales de archivos y licencia: pendientes.

### Riesgos (para CP1)
- Alas plegadas:
  - de lejos el abdomen ensanchado ×2.5 las toca;
  - en V abierta (0.16 S por lado). Si molesta, subir `lift`.
- Aliasing del aleteo de exhibición (19.6 Hz) con menos de 60 cuadros/s.
- Grosor mínimo: el abdomen se ve ×2 a 10 bl.
- `waterNear` usa un campo estático para la columna de agua (solo hilo del cliente): está bien mientras todo corra en el tick del cliente.
- Los nenúfares tienen colisión: la percha queda sobre el nenúfar y la onda sale en su bloque de agua.
