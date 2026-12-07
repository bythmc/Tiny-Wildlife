# SIMULACION_MARIPOSA (0.1.61-mariposa)
Offline, con los numeros de butterfly.json y ButterflyAtlasRects. Compila contra Forge 47.3.0 (BUILD SUCCESSFUL); no corrido en juego (eso es CP1).
Script: scratchpad (no entra al zip, regla 1).

## 1. Datos
- Validacion del loader reproducida: OK
- Variedades: monarch, white, blue_morpho, swallowtail, painted_lady; biomas propios por variedad: monarch 5, white 5, blue_morpho 3, swallowtail 4, painted_lady 6

## 2. Anatomia (S = 0.16 bloques, tamano 1.0)
| Variedad | ala (bl) | cuerda del/tra (bl) | envergadura (bl) | envergadura x1.12 (bl) |
|---|---|---|---|---|
| monarch | 0.224 | 0.237 / 0.217 | 0.480 | 0.538 |
| white | 0.192 | 0.203 / 0.179 | 0.416 | 0.466 |
| blue_morpho | 0.272 | 0.297 / 0.263 | 0.576 | 0.645 |
| swallowtail | 0.240 | 0.262 / 0.283 | 0.512 | 0.573 |
| painted_lady | 0.208 | 0.234 / 0.208 | 0.448 | 0.502 |
- Margen de culling 2.2 S x1.12 = 0.394 bl; media envergadura maxima (morfo x1.12) = 0.323 bl + antena 0.8 S: cabe.
- Quads por mariposa: LOD completo cuerpo 3x5x8 = 120 + tapas + ojos (como InsectModel) + antenas 2 + proboscide 1 + patas 12 + alas 8 (2 franjas x 4); LOD medio 1 + 4; lejos 1 + 4.

## 3. Comportamiento (10.000 ticks por variedad, semilla fija)
| Variedad | vel. media (bl/t) | altura media (bl) | fuera de banda % | golpes | ticks/golpe | aliasing 20 Hz | ticks hasta volar desde frio |
|---|---|---|---|---|---|---|---|
| monarch | 0.0450 | 2.02 | 0.0 | 3249 | 3.08 | ok | 88 |
| white | 0.0650 | 0.96 | 0.0 | 5249 | 1.90 | riesgo (<2.5 ticks) | 88 |
| blue_morpho | 0.0500 | 2.77 | 0.0 | 2750 | 3.64 | ok | 88 |
| swallowtail | 0.0563 | 2.28 | 0.0 | 3750 | 2.67 | ok | 88 |
| painted_lady | 0.0700 | 1.27 | 0.0 | 4749 | 2.11 | riesgo (<2.5 ticks) | 88 |
- El aleteo se dibuja por cuadro (fase interpolada con partialTick), no por tick: a 60 fps hay 5 a 15 cuadros por golpe; el aliasing solo afecta a la logica (pulso de velocidad), no a la vista.
- Angulos: arriba 1.1 rad, abajo -0.45 rad; a mitad de la bajada 0.33, a mitad de la subida 0.32. Monotono en cada tramo: OK.

### Ocupacion de estados de dia (aprox., duraciones del cerebro)
- monarch: deriva 38 %, busqueda 17 %, comer 29 %, charco 10 %, sol 6 %
- white: deriva 38 %, busqueda 17 %, comer 29 %, charco 10 %, sol 6 %
- blue_morpho: deriva 31 %, busqueda 14 %, comer 41 %, charco 9 %, sol 5 %
- swallowtail: deriva 38 %, busqueda 17 %, comer 29 %, charco 10 %, sol 6 %
- painted_lady: deriva 38 %, busqueda 17 %, comer 29 %, charco 10 %, sol 6 %

### Cortejo
- Con una pareja elegible cerca, probabilidad de cortejo por minuto: 84 %; ascenso 3.0-5.0 bl en 70-120 ticks = 0.025-0.071 bl/tick (menor que MAX_CLIMB 0.05 salvo 5 bl en 70 ticks: 0.071, el cortejo mueve directo, no pasa por fly()).
- Helice: radio 0.3 bl, 0.25 rad/tick = una vuelta cada 25 ticks; velocidad tangencial 0.075 bl/tick.

## 4. Aparicion
- bioma propio con flores: peso efectivo 1.00 -> 10.0 intentos aceptados/min (antes de cielo, actividad y vista); tope 6 en 24 bl.
- bioma propio sin flores: peso efectivo 0.25 -> 2.5 intentos aceptados/min (antes de cielo, actividad y vista); tope 6 en 24 bl.
- fuera de bioma, sin flores: peso efectivo 0.10 -> 1.0 intentos aceptados/min (antes de cielo, actividad y vista); tope 6 en 24 bl.
- Noche y lluvia: actividad 0 -> sin aparicion; las existentes van a ROOST y se quitan fuera de vista.

## 5. Rendimiento
- Peor caso por mariposa cerca: ~159 quads; 6 a la vista = 954 quads por cuadro (una mosca ~150).
- Por tick: sensado cada 10 ticks (1 heightmap + 1 luz), SEEK 16 getBlockState una vez por busqueda, ROOST 2 muestras/tick hasta 200 ticks, cortejo 1 consulta de grilla cada 20 ticks por especie. Sin asignaciones: cursores estaticos, arreglos reutilizados (NEIGHBOURS[32], uv[8]).

## 6. Sonido
- Sin sonido por diseno (MARIPOSA_PROMPTS: casi silenciosas). Nada en sounds.json.

## 7. Regresion
- Otras especies no declaran `butterfly`: el loader exige el bloque solo con behavior butterfly; `Creature.butterfly` es null para ellas; gait.reset sin cambios para el resto.
- `summon` sin variedad: forcedVariety null -> chooseVariety de siempre. InsectRenderer filtra por behavior+anatomia: la mariposa no entra en los otros renderers.
