# PENDIENTES (arañas y generales; v0.1.53-saltamontes)
Todo "no probado" salvo lo indicado. Nada se compiló contra Minecraft. Otras especies: `PENDIENTES_SALTAMONTES.md`, `PENDIENTES_GRILLO.md`, `PRUEBAS_MOSCA.md`.

## Generales
- Menu ON/OFF por entidad (tecla K): NO existe. Hoy: `disabledSpecies` en la config (`tinywildlife:<id>`).
- Assets: nombres finales de archivos; sonidos propios (hay de fly, cricket y grasshopper; faltan arañas); licencia (`mods.toml`: "All Rights Reserved").
- Madriguera cosmetica y refugio; ojos brillantes con antorcha/farol (shaders: brillo maximo); presas reales (`prey` existe en `fly.json`, `SpatialGrid.nearestPrey`; las arañas no la usan).
- Idea a evaluar: filtro de resaltado en la config.
- Unificar la geometria de `FlyModel` con `SpiderModel` (duplicada).
- Shaders (Iris/Oculus) sin verificar en todo: orden de lo translucido, sombras (`entityShadow`), brillo de ojos/destellos, parpadeo de texturas chicas.

## Placeholders por codigo (reemplazar por arte propio; mantener posiciones de `*AtlasRects.java`)
- Todas las arañas: patas, palpos, `spider_shadow.png`, vientre de las pieles (tono liso con ruido), tapas (vistas frontal/trasera achicadas a la fuerza).
- `wolf_spider.png`: cuerpo de IA procesada. `cave_weaver.png`: cuerpo horneado de hojas de IA, ojos estampados por codigo, hebra de seda por codigo.
- `sand_spider`: ademas `sand_mound.png`, `sand_disturbed.png`. Cuerpo horneado de hojas (en `tools/sand_spider/hojas/`, no vienen en el zip liviano). Ojos estampados por `ojos.py`.
- Mosca: patas y sombra son las de la arenera; `WING_BLUR` (32x16) elipse por codigo; sin modelar probóscide y antenas.
- `web.png` (telas): 4 abanicos 32x32 por codigo.
- Cada sprite de cuerpo tiene su propia paleta de 8 grises: unificar al repintar.

## Araña arenera `sand_spider` (cerebro `ambusher`, v0.1.22)
Probado: todo menos los ajustes de 0.1.21 y 0.1.22 (marcas que desaparecen con el bloque; cabeza de la variante D).
- Ciclo: BURIED -> EMERGE -> (STRIKE -> FEED | sin presa) -> ROAM -> BURY. Tiempos y probabilidades en `AmbusherBrain`; JSON: `ambush` (`buried_chance`, `detect_radius` 1.5, `patience`, `min_column` 2, `water_radius` 6, `water_height` 3).
- Aparicion: suelo `#minecraft:sand`, peso 0.4, sin agua cerca (~1200 consultas, solo si pasa todo lo demas). `summon` solo exige el suelo.
- Tinte del suelo: `GroundTint` (`getMapColor(...).col`, API de 1.20.1 sin verificar). Plan B: variedades `sand` y `red_sand` del JSON; dejar `GroundTint` sin llamar.
- Entierro: `Anatomy.Burrow` (variante D: 0.21 S abajo, cabeceo 0.3/0.4 rad). Otras variantes en el comentario de `BURROW` (`SandSpiderAnatomy`).
- Riesgo shaders: el cuerpo hundido depende del buffer de profundidad en `AFTER_ENTITIES`; si se ve el abdomen bajo la arena, recortar contra el plano del suelo.
- Sin sonidos: faltan arrastre y entierro.
- Pruebas: desierto (70 % enterrada, tinte arena); badlands (tinte rojizo); costa (no a <=6 bloques de agua ni 3 de alto); arena de 1 bloque (no aparece sola); romper el bloque de abajo (cae, huye, se re-entierra, sin marcas flotando, hasta 6 ticks); agachado (no lo nota enterrada); F3+T con enterradas y marcas; `summon sand_spider 20` y `clear`.
- Ajustar jugando: `weight`, `activity`, `pace`, `ambush`; `SandSpiderAnatomy` (huesos 0.75+0.80 S; si la rodilla se ve exagerada, 0.62+0.66).

## Araña cueverina `cave_weaver` (cerebro `dangler`, v0.1.11)
- `summon cave_weaver` (hueco libre ~5 bloques y techo de piedra/tierra/grava/dripstone). Tres modos por `cave.hang_weight`, `perch_weight`, `ground_weight` (2, 1, 1): colgada, pegada al techo, o en el piso (cerebro de la lobo, sube paredes: `climb.chance` 0.5).
- Aparicion natural solo bajo tierra: sin luz de cielo, luz de bloque <= `cave.max_block_light`, profundidad >= `cave.min_depth` (8), `altitude` (-60 a 50).
- APIs sin verificar: `Level.getBrightness(LightLayer, BlockPos)`, `DimensionType.hasSkyLight()`. Si fallan: no aparece o aparece en cualquier lado.
- Sin probar: trepar paredes y pasar pared->techo; patas largas (2.0 S) pueden verse raras; hilo casi invisible en la oscuridad.
- Ajustar jugando: `alert_radius` 6, `startle_drop`, velocidades del hilo (`hang.*`), pesos.

## Telarañas de esquina (`corner_cobweb`)
- Solo por comando (`summon corner_cobweb`, 1 por vez; `clear corner_cobweb`). Sin dueño, sin aparicion natural, sin vibracion, sin hilos entre paredes, sin persistencia.
- Falta desvanecimiento corto al romper un bloque de la esquina. Tamaño: `MIN_RADIUS`/`MAX_RADIUS` en `Web`. Config: `websEnabled`, `maxWebs`, `webRenderDistance`.

## Trepado de arañas
- Paredes y bajar al suelo: regla de tres casos. Techos implementados pero apagados (`climb.ceiling: false`); encender cuando las paredes se vean bien.
- Faltan: comando de depuracion (normal y caso detectado), contador de activaciones de la red de seguridad de alcance, y la vuelta por el borde con el pie.
- Sombra y luz en paredes con shaders: sin verificar.

## Mosca `fly` (resumen; lista de pruebas en `PRUEBAS_MOSCA.md`)
- Hecho: arte, anatomia, aparicion (`FlyerSpawner`, grupos 2-3), cerebro y vuelo (`FlyBrain`, `FlyFlight`, `FlyLanding`, `FlyGait`), animaciones, sonido (`FlyBuzz`, `FlySounds`), tinte por zona, tornasol, tablero en abdomen.
- Sonidos en disco: `buzz_loop`, `takeoff`, `land`, `twitch`, `hit1`, `hit2`. Sin `buzz_near` ni `groom` no arrancan la capa de cercania (`FlySounds.updateBuzz`) ni el roce del aseo (`FlyBrain.sounds`); `FlySounds.java` aun menciona `buzz_near`. Si hay muestras nuevas, declararlas en `sounds.json` y `FlySounds`.
- Puede fallar: `Biome#getBaseTemperature()` en `FlyerSpawner.passesBiomeWeight`; ala vista de un solo lado (`entityTranslucent` y caras traseras); signos del batido y alabeo (`drawWings`, `ROLL_PER_ACCEL`); batido a 14 Hz parpadea (`BEAT_PER_TICK` 0.7); alas plegadas dentro o flotando (`foldedRootUp` en `FlyAnatomy.WINGS`); moscas encerradas vibrando.
- Ajustar: velocidades (caminar 0.02, crucero 0.14, huida 0.30 b/tick) y `flyer.*` en `fly.json`; `THORAX_W` >= 1.2 (las alas plegadas sobresalen); regenerar arte: `python3 -I tools/fly/construir.py` (necesita `tools/fly/hojas/`).
- Sin ver en el juego: posicion y tamaño del destello, tornasol de canto, 4 rayas del torax a distancia.
- `tools/sand_spider/geometria.py` y `previa.py` son los de la mosca (`construir.py` de la mosca los usa).
