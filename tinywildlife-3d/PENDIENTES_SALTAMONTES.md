## Saltamontes (id `grasshopper`, 0.1.53-saltamontes, fases 1 a 4): NO PROBADO, sin compilar contra Minecraft
Pegar al principio de PENDIENTES.md.

### Hecho en la fase 1
- Hoja de arte procesada con `tools/grasshopper/saltamontes_construir.py` (hojas en `tools/grasshopper/hojas`): escribe `grasshopper.png`, `grasshopper_shadow.png` y `GrasshopperRings.java`. Todavia nada de eso se usa en el juego (falta modelo, anatomia, JSON y cerebro: fases 2 y 3).
- Proporciones (S): cabeza 0.14, torax 0.32, abdomen 0.54; medio ancho 0.082 / 0.088 / 0.086; alto 0.20 / 0.19 / 0.16.
- Ojos: elipsoides aparte como en el grillo (`GrasshopperAnatomy.EYE_*`); en las pieles quedan tapados con pelaje (zonas claras bajo los ojos).

### Fase 2 (modelo)
- `GrasshopperAnatomy`, `GrasshopperAtlasRects` y `GrasshopperModel` (copia adaptada de `CricketModel`, sin canto): tegminas, alas traseras que se abren con `HopperState.wingSpread` (ahora siguen a "en el aire" en todo hopper; la fase 3 lo reparte por individuo y agrega el planeo), antenas de 0.5 S, cercos de 0.07 S.
- Cambios en archivos comunes: `HopperGait` lee el reposo de pies de `species.anatomy()` (el grillo da los mismos valores), `InsectRenderer` filtra tambien por anatomia (si no, el renderer del grillo dibujaria al saltamontes), `HopperBrain.animate` mueve `wingSpread`, `Anatomies` y `ClientHooks` registran la especie.
- Tintes de `grasshopper.json` = color objetivo / 0.8 (el atlas esta en gris al ~80 %); son provisorios.
- Pose de reposo (pies, rodillas, STANCE_HEIGHT 0.24, patas traseras plegadas) y proporciones de tegmina/ala: a probar en juego, sin previa offline.

### Fase 3 (comportamiento)
- Planeo: bloque opcional `hopper.glide` (`chance` 0.7 de individuos planeadores, `min_reach` 1.8, `gravity_factor` 0.3, `sink_speed` 0.10 bloques/tick). Al despegar, `HopperBrain.launch` fija `HopperState.winged`; pasado el punto mas alto la gravedad pesa el 30 % y la caida tiene tope. Las alas solo se abren en saltos `winged` (antes seguian a "en el aire" en todo hopper). Sin `glide` en el JSON (grillo) no cambia nada.
- Camuflaje, solo con datos: `freeze_ticks` [14, 45], `flee_distance` [0.8, 2.4], `still_ignore_distance` 1.0, saltos espontaneos 0.01 a 0.08 por segundo; huida de 1 a 2 saltos (zigzag 25 grados). Sin cambios de codigo.
- Aparicion natural ya activa (`weight` 1.0, `interval_ticks` 140, tope local 5); pesos por bioma: praderas, sabana y badlands 1.0, desierto 0.4, bosque y selva 0.35, pantano 0.15, nieve 0.02. Activo de dia (1.0), poco al alba (0.5), al atardecer (0.4) y de noche (0.05).
- No hecho: mas aseo de dia (el aseo es el del grillo) y crepitar al volar.
- Valores de salto (alcance 1.2 a 3.2, altura 0.35 a 0.9, gravedad 0.08) y de planeo: a ajustar en juego.

### Fase 4 (sonido)
- Eventos `grasshopper.jump` (3 variantes), `grasshopper.land` (2) y `grasshopper.wings` (2, crepitacion al despegar en saltos con alas), en `sounds/grasshopper`. Cada especie elige su juego con `hopper.sounds` ("cricket" o "grasshopper", obligatorio; `cricket.json` lo declara). `CricketSounds.set(nombre)` devuelve los eventos; el tope por tick y la distancia (16 bloques) son los del grillo, y el volumen general es la config `CRICKET_SOUND_VOLUME`.
- Todo sintetizado con `tools/grasshopper_sonido/sintetizar.py` (no oido: ajustar de oido las constantes de cada funcion). Reemplazar por grabaciones reales; el tono ya baja con el tamano (`sizePitch`).
- No hay canto (chance 0) ni sonido de aseo.

### Placeholders por codigo (reemplazar por arte propio)
- Sombra (`placeholders.shadow`), antenas (tira anillada) y cercos (tira anillada): iguales a los del grillo.
- Patas: cortadas de la hoja por articulaciones medidas a ojo (`LEGS` en el script); las espinas de la tibia se pierden al achicar.
- Sonidos: los siete archivos son sinteticos (ver fase 4).
- Color: el atlas es solo gris; faltan los tintes por variedad y un pase de detalle como el de `grillo_colores.py`.

### A mirar
- Costado del torax: vino con el frente a la izquierda y el script lo espeja; si la piel sale al reves, quitar el espejado.
- Tegmina y ala: la hoja las trae mas anchas que en la anatomia (tegmen 0.85 S x 0.13 S); la textura se comprime en el ancho.
- Posiciones del atlas en el script = las que tendra `GrasshopperAtlasRects`.
