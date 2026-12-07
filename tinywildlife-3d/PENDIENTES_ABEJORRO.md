## Abejorro (id `bumblebee`, 0.1.63-abejorro, ABEJORRO_PROMPTS F1 a F4): compila, NO PROBADO en juego

### Hecho
- F1: `tools/bumblebee/arte.py` (todo por codigo, sin IA) -> `bumblebee.png` (128x128), `render/BumblebeeAtlasRects.java`, plantilla rotulada y contacto en `tools/bumblebee/previas/` (no van al zip).
- F2: `BumblebeeAnatomy`, `BumblebeeModel` (abanico en vuelo, alas plegadas posado, vibracion, antenas acodadas, patas, canastas), `PollenPuff`.
- F3: `BumblebeeBrain` + `BumblebeeState` sobre `ButterflyState`/`ButterflyBrain`; `FlowerClaims`; `BumblebeeSpawner`; `summon bumblebee <variedad> [cantidad]` y `clear bumblebee` (comando generico).
- F4: `BumbleSounds` + `BumbleBuzz` (bucle de vuelo), eventos en `sounds.json`, volumen `bumblebeeSoundVolume` en la config.
- Comunes: SpeciesDef (`Bumblebee`), SpeciesLoader, Behavior, Brains, Anatomies, Creature, SpawnDirector, InsectRenderer, ClientHooks, ClientConfig, sounds.json, lang.

### Decisiones (criterio de autonomia)
| Tema | Pedido | Hecho | Por que |
|---|---|---|---|
| Anillos / piel | 8 x 3, piel 8 x 2 | 8 x 5, piel 8 x 4 (celdas 4x4) | se reusa InsectModel tal cual (igual que mariposa y polilla) |
| Atlas 128 | AtlasRects | coordenadas x2 en `BumblebeeAtlasRects` | `AtlasRects.Rect.of` normaliza contra 256 |
| Campo `bands` | en el JSON | bandas en `arte.py` (MARCAS); el modelo elige la piel de abdomen por variedad | el color va horneado en el atlas; tenir por tramo pediria tocar InsectModel |
| Campo `sound` | vacio hasta F4 | no existe: eventos fijos `bumblebee.fly/buzz/angry` | F4 entro en la misma entrega |
| Campo `home` | sin forma | `bumblebee.flight.home_speed/home_far/home_hidden` | agrupado con el vuelo |
| Sonidos | sintesis placeholder con numpy | se usan los .ogg del zip (`Insectos/3Abejorros/bumble_*_01.ogg`, mono 44.1 kHz) | ya existen; la sintesis queda sin hacer |
| SoundEvent | sin registro | `createVariableRangeEvent` + sounds.json, como la mosca (que funciona) | mod solo de cliente |
| Categoria | ambiente | `SoundSource.AMBIENT` | pedido |
| Sombra | la de la mariposa | `butterfly_shadow.png` | no duplicar |
| Pelo del individuo | brillo x0.92-1.0 | brillo del tinte de Creature (+-jitter comun) | ya existe para todas |
| Vibracion | +-0.01 bl y +-0.04 rad por cuadro | ruido rapido (3.1 celdas/tick) en posicion y alabeo | sin senoidales |
| Abdomen | cabecea poco | inclinacion fija + vaiven de ruido lento; no sigue la fase | a 10 Hz con 20 ticks seria aliasing |
| Peso de flor | tabla | 1/(1+d) x constancia x color, sorteo ponderado en una pasada | sin listas; distancia para no cruzar el campo |
| Reserva de flor | mientras hay alguien | tope de 600 ticks | si el dueno desaparece sin soltarla (clear, salir) no queda tomada |
| HOME "tapada" | eliminar si tapada | solo distancia + cono de 65 grados | sin rayo (mismo criterio que la mariposa) |
| Amenaza | threat 1.6 (1.0 agachado) | dividido por boldness del individuo | igual que los demas radios |
| Menu K | entrada "Abejorros" | no existe menu K; `disabledSpecies` + volumen en la config | igual que mariposa y polilla |

### Vuelo (investigacion, fuentes; citas de bibliografia conocida, no re-verificadas en linea en esta sesion)
- Bombus: aleteo real 130-200 Hz, vuelo directo de flor en flor, suspendido breve antes de posarse (Dudley & Ellington 1990, "Mechanics of forward flight in bumblebees" I y II, J Exp Biol 148:19-52 y 53-88). Aca: abanico con ruido a ~10 Hz (no se anima el ala).
- Zumbido de polinizacion: vibra el torax con las alas desacopladas, ~300-400 Hz (De Luca & Vallejo-Marin 2013, Curr Opin Plant Biol 16:429-435). Aca: cuerpo vibrando sin abanico, polen que cae.
- Constancia floral (Chittka, Thomson & Waser 1999, Naturwissenschaften 86:361-377) y preferencia innata por azul-violeta (Raine & Chittka 2007, PLoS ONE 2:e556).
- Evitan flores recien visitadas por marcas de olor (Goulson et al. 1998, Anim Behav 55:199-206): base de FlowerClaims (400 ticks, acortado para el juego).
- Defensa: levantan una pata media hacia la amenaza antes de picar o huir (postura descripta en la literatura clasica de Bombus, p. ej. Free & Butler 1959, "Bumblebees").

### Placeholders
- Texturas por codigo (todas): las repinta el usuario. Sonidos del zip: finales pendientes (ElevenLabs o grabacion). Nombres finales de archivos y licencia: pendientes.
- `FlowerClaims` pensado para compartir: extenderlo a mariposa y polilla (no tocadas ahora).

### Probar en juego (CP1)
- `summon bumblebee black` y `red_tailed`; llanura con flores variadas (constancia), 10 flores iguales con 3 abejorros (reparto), flores azules.
- Acercarse posado (pata levantada, enojo bajo; si sigue cerca, huye con enojo fuerte); agachado a 1.2 (no amenaza).
- Lluvia o noche (vuelven al nido y desaparecen lejos o fuera de vista), `clear bumblebee`.
- Sonido: 4+ abejorros volando cerca (solo 3 bucles), bucle que baja al posarse.

### Puede fallar
- El .ogg de vuelo puede no cerrar sin corte (no generado aca: no se controlo el bucle).
- Abanico: el sector del atlas sale recortado por el alto de 16 texels; si se ve como rectangulo, achicar FAN_WIDTH_PER_OPEN.
- Alas plegadas a 0.8 rad de barrido (pedido): pueden verse demasiado abiertas; subir FOLD_SWEEP a ~1.2.
- Bucle de sonido de una criatura que no existe en el servidor: se corta solo si la criatura deja de pensar 3 ticks (como la mosca).
