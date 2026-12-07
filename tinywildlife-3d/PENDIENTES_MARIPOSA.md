## Mariposa (id `butterfly`, 0.1.61-mariposa, MARIPOSA_PROMPTS F1 a F4): compila, NO PROBADO en juego

### Hecho
- F1 arte: `tools/butterfly/arte.py` (hojas en `tools/butterfly/hojas/`) -> `butterfly.png`, `butterfly_shadow.png`, `render/ButterflyAtlasRects.java`. Previas en `tools/butterfly/previas/` (ignoradas).
- F2 modelo: `ButterflyAnatomy`, `ButterflyModel` (alas de 2 franjas, una cara por franja, dorsal/ventral segun la camara, aleteo por tramos con ruido, sombra propia).
- F3 cerebro: `ButterflyBrain`, `ButterflyState`; estados DRIFT, SEEK, FEED, BASK, PUDDLE, ROOST, FLEE; bloque `butterfly` en el JSON con validacion estricta.
- F4: `ButterflyCourtship` (helice, max 2 pares, 2do macho), `ButterflySpawner`, `summon butterfly <variedad> [cantidad]`.
- Archivos comunes tocados: SpeciesDef, SpeciesLoader, Behavior, Brains, Anatomies, Creature, SpatialGrid.collect, CreatureManager, SpawnDirector, InsectRenderer, ClientHooks, WildlifeCommand, lang.

### Corregido en 0.1.62
- Las hojas traen la ventral SIN espejar (IoU 0.98 tal cual): `arte.py` la espejaba siempre y el vientre salia deformado. Ahora elige por IoU de mascaras; `butterfly.png` regenerado.

### Decisiones (criterio de autonomia)
| Tema | Pedido | Hecho | Por que |
|---|---|---|---|
| Anillos del cuerpo | 8 lados x 3 | 8 x 5 | se reusa InsectModel tal cual |
| Celdas de piel | 2 grises + pelo | celdas 4x4 grises, tinte por variedad | formato de InsectAtlas |
| Sombra | ovalo en el atlas | `butterfly_shadow.png` aparte | patron de las demas especies (RenderType.entityShadow usa otra textura) |
| Escala de alas | borde de ataque 40 texels | 35.7-38.7 texels | la celda 44x36 no entra con 40; el tamano real lo da `span` |
| Lote de alas | cutout | cutout (hasWings false) | alfa binario del atlas; sin lote translucido |
| LOD lejano | 4 quads + cuerpo | 4 alas + cinta de cuerpo con ancho minimo (legHalfWidth) | igual al pedido |
| Movimiento de prueba F2 | temporal | no se hizo | F3 entro en la misma entrega |
| Menu K | entrada "Mariposas" | no existe menu K en el mod | se apaga con `disabledSpecies` de la config, como el resto |
| Charco | ~85 % machos | hembras 0.18 del total que charquea | PUDDLE_CHANCE 0.18, FEMALE_PUDDLE_SHARE 0.18 |
| Calor volando al sol | sin dato | neutro (ni sube ni baja) | solo sube posada al sol |
| Temperatura de bioma | dudosa | `Biome.getBaseTemperature()` existe en 1.20.1 | ya la usa FlyerSpawner; compila |
| Flores sin colision | `getShape().max(Y)` | getShape; flores altas: mitad superior; tope por defecto 0.6 | si la forma es vacia |
| Suelo de charco | arena, tierra, barro, grava | tag #sand, dirt, coarse_dirt, rooted_dirt, mud, gravel, con agua a <=2 | ver ButterflyBrain |
| Plantilla para repintar | pedida | previa de contacto en `previas/` (no entra al zip) | regla 3 del zip |

### Vuelo (investigacion, fuentes)
- Mariposas: vuelo de baja frecuencia (5-12 Hz), batido amplio casi de 180 grados con "clap and fling" al cerrar arriba; trayectoria erratica por el centro de masa que sube y baja con cada golpe (cabeceo del cuerpo ligado a la bajada). Planeo largo en monarca y morfo; blancas y vanesas casi sin planeo.
- Dudley R. 1990, "Biomechanics of flight in neotropical butterflies: morphometrics and kinematics", J Exp Biol 150:37-53 (frecuencias 5-15 Hz, mayor en alas pequenas, cabeceo corporal).
- Betts C.R. & Wootton R.J. 1988, "Wing shape and flight behaviour in butterflies", J Exp Biol 138:271-288 (planeo segun forma del ala, vuelo erratico).
- Aplicado: bajada 40 % del ciclo, +1.1/-0.45 rad, traseras atrasadas 0.08, zigzag 4-12 ticks (x1.4 en las de poco planeo), pulso +-15 % con el golpe.

### Placeholders
- Cuerpo, antenas, patas, probóscide y sombra: por codigo (grises + tinte). Atlas de alas: IA, a repintar a mano (pendiente del usuario). Nombres finales y licencia: pendientes del usuario.
- Sin sonido (pedido).

### Probar en juego (CP1)
- `summon butterfly <variedad>` las 5; dorso/vientre al girar la camara; alas espejadas bien en el lado derecho.
- Llanura con flores, jungla (melon, cacao), orilla con arena, noche, lluvia, bajo hojas, taiga.
- Dos pares cerca, techo bajo sobre la helice, `clear butterfly` con pares activos.

### Puede fallar
- Signo dorsal/ventral invertido (si se ve el vientre desde arriba: invertir la comparacion en `drawWing`).
- Aleteo de blanca y vanesa (9-12 Hz) menos de 2.5 ticks por golpe: la vista va por cuadro, pero el pulso de velocidad puede verse a saltos.
- Raiz de alas (WING_ROOT_*) y BODY_GAP a ojo; shaders con el lote de recorte.
