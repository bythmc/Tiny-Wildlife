## Polilla (id `moth`, 0.1.62-polilla, POLILLA_PROMPTS F1 a F4): compila, NO PROBADO en juego

### Hecho
- F1: `tools/moth/arte.py` (reusa `tools/butterfly/arte.py`) -> `moth.png`, `moth_shadow.png`, `render/MothAtlasRects.java`. Gris a 8 niveles (claro = 255), ventanas del atlas con alfa 0, antena plumosa hembra/macho.
- F2: `MothAnatomy`, `MothModel` (copia de ButterflyModel: grosor por variedad, reposo en techo con traseras barridas, plano en luna/atlas, vibrado de la esfinge, destello del tigre).
- F3: `MothBrain` + `MothState`, sobre `ButterflyState` y los helpers de `ButterflyBrain`. DRIFT, SEEK, FEED, ORBIT, REST, FLEE.
- F4: `MothSpawner`, `summon moth <variedad> [cantidad]` (comando generico), `clear moth`.
- Comunes: VarietyDef (`activity` opcional por variedad), SpeciesDef (`Moth`), SpeciesLoader, Behavior, Brains, Anatomies, Creature, CreatureManager (actividad de la variedad), SpawnDirector, ButterflyBrain (visibilidad), ButterflyCourtship (sin courtship = no corteja; `grid()`), ButterflyState (warmth null), InsectRenderer, ClientHooks, lang.

### Decisiones (criterio de autonomia)
| Tema | Pedido | Hecho | Por que |
|---|---|---|---|
| Campos nuevos | `light`, `rest_pose`, `body_girth`, `flash` | bloque `moth` (light, orbit, flash, varieties{rest_pose, body_girth, diet, proboscis, hover, flash}) + bloque `butterfly` sin warmth ni courtship | reusar vuelo/alas/dieta de la mariposa sin duplicar |
| Actividad por variedad | campo opcional | `varieties[].activity` (VarietyDef) | sirve a cualquier especie |
| Ids de variedad | gris_arena... | grey_sand, grey_forest, grey_taiga, hawk, tiger, luna, atlas | nombres en ingles (regla comun) |
| Hojas de la IA | ventral con base a la izquierda | traen la ventral sin espejar; el script elige por IoU de mascaras | mismo bug arreglado en la mariposa |
| Escala | 40 texels | gris 35.4, luna 34.6, atlas 34.2 | celda 44x36 (cola de la luna entera) |
| Fuente de luz | "zona de la fuente" | celda con luz >= 12, que sube de a una celda hacia la mas brillante cada chequeo | sin escanear; suelta la orbita si la luz baja |
| Refugio al amanecer | actividad que baja de 0.2 | solo si estuvo activa (>= 0.2) antes | una invocada de dia no se esconde al instante |
| Destello en vuelo | posada o vuelo lento | flySpeed < 0.6 crucero | umbral propio |
| Menu K | entrada "Polillas" | no existe menu K; `disabledSpecies` de la config | igual que la mariposa |
| Tinte del ala | gris por tinte | solo la columna gris multiplica el tinte; las de color usan solo wingShade | el arte a color ya es el color |

### Vuelo (investigacion, fuentes)
- Noctuidos: 30-50 Hz reales (aca 9-13 Hz por el limite de 20 ticks y la lectura en pantalla); vuelo rapido y erratico. Esfinge colibri (Macroglossum): 70-90 Hz, vuelo suspendido frente a la flor sin posarse (aca 16-22 Hz con amplitud chica = vibracion).
- Saturnidos (luna, atlas): aleteo lento y amplio, planeo, no comen de adultos (sin probóscide).
- Atraccion por la luz: no "van hacia" la luz; orientan el dorso hacia la fuente y terminan dando vueltas a su alrededor (Fabian et al. 2024, Nature Communications 15:689, "Why flying insects gather at artificial light"). De ahi la orbita transversal.
- Willmott & Ellington 1997, J Exp Biol 200:2705 (cinematica de Manduca sexta en vuelo suspendido).

### Placeholders
- Cuerpo, antenas, patas, proboscide, sombra por codigo. Alas de IA, a repintar (pendiente del usuario). Nombres finales y licencia: pendientes.
- Reposo diurno camuflado en troncos y paredes: no hecho (de dia no aparecen, pedido).
- Escala de luna (0.67 bl) y atlas (0.74 bl): revisar con "solo animales pequenos".
- Sin sonido.

### Probar en juego (CP1)
- `summon moth <variedad>` las 7 (de noche); antorcha sola en llanura; 8 antorchas juntas (tope 6); linterna sobre agua; luz tapada por un techo; romper la antorcha con polillas en orbita.
- Bosque de flores al atardecer (esfinge suspendida, que no parpadee: si parpadea, bajar `flap_hz` a 14).
- Flee del tigre posado; amanecer con polillas en orbita (refugio y desaparicion fuera de vista); lluvia.

### Puede fallar
- `getBrightness(LightLayer.BLOCK, pos)` en cliente: compila; valores sin probar.
- Tope por fuente: la grilla es la del tick anterior (ButterflyCourtship.grid()).
- Esfinge: el vibrado puede verse como parpadeo a 60 fps.
