## Grillo (id `cricket`, v0.1.42-grillo, fases 1 a 6): NO PROBADO, sin compilar contra Minecraft
Pegar al principio de PENDIENTES.md.

### Que hace
- Especie `cricket` (cerebro `hopper`, anatomia `cricket`, `body_length` 0.22). Comandos: `/tinywildlife summon cricket [n]` y `clear`. Apagarlo: `disabledSpecies` (`tinywildlife:cricket`); el menu de la tecla K todavia no existe. Volumen: `cricketSoundVolume` (0.6; 0 lo apaga).
- Sale solo de noche (actividad: noche 1.0, atardecer 0.8, alba 0.5, dia 0.25, lluvia 0.1) en pastizal, bosque, sabana y pantano sobre pasto, tierra, podzol o musgo; solo o en grupos de 2 a 3. `summon` falla sobre piedra o arena (suelos de la especie).
- Presa: `prey: true`, ya la encuentra `SpatialGrid.nearestPrey`. Las aranas no se tocaron.

### Placeholders por codigo (reemplazar por arte propio)
- Sombra (`CricketAnatomy`, `shadow`), antenas (tira anillada, `CricketAtlasRects.ANTENNA`) y cercos (`CricketAtlasRects.CERCUS`): generados por codigo, marcados como placeholder.

### Sonido
- Canto: `sounds/cricket/song_loop.ogg` sale de tu grabacion (freesound `grillo-2-77617`): `preparar.py` la filtra (2.2 a 10 kHz), elige tres chirridos seguidos y parejos, les agrega una pausa con el fondo de la propia grabacion y cierra un bucle de exactamente 1.2 s (= `HopperState.CHIRP_TICKS`, 24 ticks) sin costura. El bucle arranca junto con el canto y el tono es fijo por grillo (`songRate`), asi los chirridos del sonido caen donde vibran los elitros (`PULSE_*` de `HopperState`, medidos del bucle).
- Salto y aterrizaje: **sintetizados** (`tools/cricket_sonido/sintetizar.py`, no son grabaciones): `jump1..3` y `land1..2`, el juego elige una al azar y varia el tono. No pude oirlos al hacerlos: ajustar de oido las constantes de `jump()` y `land()`, o reemplazarlos por grabaciones reales con `preparar.py --jump ... --land ...` (y declarar el nombre en `sounds.json`).
- Si se cambia el canto: `python3 tools/cricket_sonido/preparar.py --song nuevo.mp3` (desde `tinywildlife-3d`) imprime los cuatro `PULSE_*`/`CHIRP_TICKS` para pegar en `HopperState`, y el bucle tiene que seguir dando `CHIRP_TICKS` x 0.05 s.
- La sincronia depende de que el sonido arranque junto con el canto: la demora del motor de sonido (1 o 2 ticks) o un lag lo corren un poco. Si se nota, sumar a `PULSE_OFFSET_TICKS`.
- Para ajustar: `FADE_IN`, `FADE_OUT`, `FADE_FROM/FADE_TO` y `STOP_DISTANCE` en `CricketSong`; `MAX_SONGS` (8), `MAX_PER_TICK`, `HEAR_DISTANCE` e `INDIVIDUAL_PITCH` en `CricketSounds`; `JUMP_VOLUME` y `LAND_VOLUME` en `HopperBrain`.

### A mirar al probar
- Trepado de paredes (sin probar en ninguna especie): esquinas convexas y concavas, el descenso y el anti-atasco (`Climb`, `HopperBrain.trackProgress`).
- Signos: giro de los elitros (`hinged`: la punta tiene que subir), cabeceo del salto (`PITCH_PER_SPEED`), vibracion (`VIBRATION_RATE`), patas estiradas y recogidas (`HIND_EXTEND_*`, `TUCK_*`), aseo (`GROOM_*`).
- Sombra en el aire: `groundY` es el del despegue (o el de debajo al caer); si el suelo cambia a mitad de salto queda en el nivel de salida.
- `pace.flee_speed`, `pace.alert_radius`, `pace.panic_radius` y `climb.flee_chance` no tienen uso en el grillo.
- Shaders (Iris/Oculus): el grillo usa el mismo emisor que la mosca; los elitros son opacos y no hay lote translucido, pero no se probo con shaders.

### Agregar otra saltadora (grillo de cueva, saltamontes)
Solo anatomia + atlas + JSON; el cerebro y el modelo se reusan.
1. Anatomia: una `InsectAnatomy` nueva (como `CricketAnatomy`) y registrarla en `Anatomies.byName`. Atlas con su `AtlasRects` y los rotulos de `tools/cricket`.
2. Modelo y renderer: una subclase de `InsectModel` (copiar `CricketModel` y quitar o cambiar lo que no tenga) y su linea en `InsectRenderer` (como la de `Behavior.HOPPER`).
3. JSON en `wildlife_species/`: `behavior: hopper`, `hopper`, `climb`, `pace`, `spawn`, `activity` y `varieties`, con los valores propios.
4. Grillo de cueva: sin elitros ni canto (`song.chance` 0, sin `drawElytra`), antenas de 3 a 4 S, joroba, `cave` en el JSON con un `CaveSpawner` como el de las otras de cueva, y techo permitido (`climb.ceiling` true). `HopperSpawner` solo cubre superficie.
5. Saltamontes: diurno (`activity`), salto largo (`hopper.jump.reach`) y planeo corto con `FlyFlight` (hoy `HopperBrain` no vuela: hay que agregar una fase `GLIDE` que reuse el vuelo de la mosca).

## Grillo de cueva F1 (id `cave_cricket`, v0.1.54-grillo-cueva): NO PROBADO, sin compilar
- Hecho: anatomia (`CaveCricketAnatomy`, `CaveCricketRings`), modelo (`CaveCricketModel`), piel (`cave_cricket.png`), JSON (weight 0), lang, registro.
- Probar: `/tinywildlife summon cave_cricket 3` sobre pasto (aun no aparece solo ni en cueva).
- Mirar: joroba (abdomen no atraviesa el torax), rodillas traseras sobre el lomo, pies en el suelo (STANCE_HEIGHT 0.42, REST_*), antenas de 8 tramos sin cortes, sombra (0.95 x 0.80), manchas del atlas, tintes `amber` y `brown`.
- Puede fallar: patas estiradas en el salto (HIND_EXTEND_* heredados), antena en aseo (GROOM_* heredados), `MAX_VISIBLE_REACH`, cull 4.0 S.
- No probado: LOD (corte con alcance de pata 2.45 S x 0.20), cantidad de quads (~140 completo), techo y spawn (F2 y F3).

## Grillo de cueva F2 (v0.1.55-grillo-cueva): NO PROBADO, sin compilar
- Hecho: aparicion natural en cuevas oscuras (piso), `summon cave_cricket` pasa por `CaveSpawner`.
- Probar: cueva oscura (sin luz de cielo, luz de bloque <= 7, techo a 8+ bloques bajo la superficie) y `summon cave_cricket 5` (el comando no aplica las reglas de oscuridad: sale tambien en superficie, sobre cualquier piso).
- Mirar: que no salga en superficie solo, tope 5 por 16 bloques, separacion 2.5, no aparecer a la vista, altura -60..60.
- Puede fallar: suelos que no matchean (`grounds`), antorchas cerca (luz de bloque > 7 lo frena).
- No probado: ningun arranque de `HopperBrain` en piedra; trepado a paredes de cueva; sin grupos todavia.

## Grillo de cueva F3 (v0.1.56-grillo-cueva): NO PROBADO, sin compilar
- Hecho: techo (sale del suelo por pared, o aparece ya en el techo), se suelta tras `wallTicks`, saltos largos y erraticos, huida sin congelarse, mas asustadizo.
- Probar: `summon cave_cricket 8` bajo techo de piedra (la mitad deberia salir en el techo); correr hacia ellos (cadena de 2-5 saltos); que trepen paredes y pasen al techo; que se suelten y caigan de pie.
- Mirar: pose de patas en el techo (rodillas hacia abajo), esquinas pared-techo, caida desde el techo (`Climb.detach` baja el cuerpo `stanceHeight`), salto de 3.4 bloques contra techos bajos.
- Puede fallar: techo de losas/escaleras (`ceilingAbove` los descarta), vibracion en esquinas concavas, `trackProgress` en el techo (gira al azar), caminar demasiado rapido (`prowl_speed` 0.03 = 0.15 S/tick).
- No probado: nada de F3; ajuste fino de la pose en el techo queda para cuando lo veas en juego.

## Grillo de cueva F4 (v0.1.57-grillo-cueva): NO PROBADO, sin compilar
- Hecho: variedades `pale` y `dark_mottled` (ademas de `amber` y `brown`), sonido propio de salto y aterrizaje (`hopper.sounds` = `cave_cricket`).
- Probar: `summon cave_cricket 12` y mirar las cuatro variedades; que `dark_mottled` conserve las manchas visibles y `pale` no se lave contra la piedra clara (calcita, toba); oir salto y aterrizaje en cueva y en superficie.
- Placeholder: `sounds/cave_cricket/*.ogg` son sinteticos (`tools/cricket_sonido/sintetizar_cueva.py`), no grabaciones. Ajustar de oido `ECHOES`, las frecuencias de `jump()`/`land()` y `JUMP_VOLUME`/`LAND_VOLUME` en `HopperBrain`; o grabar los propios y declarar los nombres en `sounds.json`.
- Puede fallar: eco largo (0.34 s) que suene a reverb en superficie; pitch del salto muy grave tras `sizePitch` e individual; pesos de variedades.
- Sin tocar: el canto no existe (`song.chance` 0), la pose en el techo sigue pendiente de verse en juego (F3).

## Grillo de cueva 0.1.58: NO PROBADO, sin compilar
- Corregido: las patas traseras desaparecian a ~12 bloques (solo cuerpo) y perdian la rodilla a 6, aunque miden 2.45 S (~40 px a 12 bloques). Ahora: detalle completo hasta 10 bloques, un hueso hasta 20 y, mas lejos, el cuerpo con las dos traseras como cintas (2 quads).
- Probar: alejarse de un grillo parado y de uno en salto; las traseras tienen que verse hasta el limite de `renderDistance`.
- Si desaparecen a menos de 6 bloques, no es el nivel de detalle: pasar capturas y el momento (parado, saltando o aterrizando).

## Grillo (todos los saltadores) 0.1.59: NO PROBADO, sin compilar
- Corregido: patas "imantadas" al piso y estiradas al caminar. `HopperGait`: adelanto del pie con tope `LEAD_MAX` (0.35 S) y paso forzado (`FORCE_STEP` 0.7 S) aunque el otro tripode este en el aire. `cave_cricket.json`: `prowl_speed` 0.03 -> 0.024 (0.12 S por tick; el grillo de campo va a 0.09).
- Afecta tambien al grillo de campo y al saltamontes (misma marcha). Probar que no salten pasos de mas ni vibren al arrancar.
- Si siguen estiradas: bajar `LEAD_MAX`/`FORCE_STEP`, o `prowl_speed`. Si se ven como patinando, subirlos.

## Grillo de cueva 0.1.60: NO PROBADO, sin compilar
- Corregido: antenas (`CaveCricketModel`). Las constantes de movimiento venian del grillo de campo (antena de 1.0 S en 4 tramos); la de cueva mide 3.6 S en 8: la punta barria 3.6 veces mas, en alerta quedaban verticales y el latigueo por tramo hacia un zigzag. Ahora: amplitud a un tercio, ritmo a la mitad, `ALERT_RISE` 0.12 (antes 0.55) y latigueo continuo a lo largo de la antena (`WHIP_SPREAD`).
- Probar: caminando (barrido suave), en alerta/huida (hacia adelante y apenas levantadas), en aseo, en el aire.
- Ajustar de a una: `PROBE_YAW`/`PROBE_RATE` si barren de mas o de menos, `ALERT_RISE` si siguen verticales, `ANTENNA_DROOP` si cuelgan o se ven rectas.
- Sin tocar: el aseo (`GROOM_*`, heredado: no se vio fallar; con 3.6 S la punta puede cruzar la cara).
