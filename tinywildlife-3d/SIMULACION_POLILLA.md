# SIMULACION_POLILLA (0.1.62-polilla)
Offline, con los numeros de moth.json y las reglas de MothBrain. Compila contra Forge 47.3.0 (BUILD SUCCESSFUL); no corrido en juego (CP1).

## 1. Datos
- Validacion (reglas de SpeciesLoader.parseMoth/varietyTable): OK
- Actividad de dia 0 en las 7 variedades: de dia no aparecen. Envolvente de la especie: dawn 0.6, dusk 1.0, night 1.0.

## 2. Anatomia (S = 0.16 bl)
| Variedad | envergadura (bl) | x1.12 | grosor | reposo | proboscide (S) |
|---|---|---|---|---|---|
| grey_sand | 0.352 | 0.394 | 1.0 | roof | 0.3 |
| grey_forest | 0.352 | 0.394 | 1.0 | roof | 0.3 |
| grey_taiga | 0.352 | 0.394 | 1.0 | roof | 0.3 |
| hawk | 0.416 | 0.466 | 1.15 | roof | 0.7 |
| tiger | 0.480 | 0.538 | 1.15 | roof | 0.3 |
| luna | 0.672 | 0.753 | 1.1 | flat | 0.0 |
| atlas | 0.736 | 0.824 | 1.25 | flat | 0.0 |
- Luna 0.67 bl y atlas 0.74 bl: las mas grandes del mod (la mariposa morfo 0.58). Anotado para revisar escala.
- Culling 2.8 S x1.12 = 0.50 bl >= media envergadura del atlas x1.12 (0.41) + antena.

## 3. Orbita (reglas de MothBrain.orbit, 10.000 ticks, giro max 0.3 rad/tick)
| Variedad | radio elegido | radio medio tras 400 t | minimo |
|---|---|---|---|
| grey_forest | 0.66 | 0.66 | 0.63 |
| hawk | 0.66 | 0.66 | 0.63 |
| luna | 0.66 | 0.66 | 0.64 |
- La espiral se cierra en ~200 ticks (tighten) y se mantiene cerca del radio sin cruzar la fuente (empuje hacia afuera dentro del radio).

## 4. Gradiente de luz (antorcha = 14, -1 por bloque Manhattan)
- Sigue la luz desde luz 4 = 10 bloques Manhattan de una antorcha; orbita desde luz 12 = 2 bloques. Tope de seguimiento 16 bloques.
- Costo: 7 getBrightness cada 5 ticks por polilla (1.4 lecturas/tick); en orbita 7 cada 5 (sube a la celda mas brillante).
- Tope por fuente 6 en 2.0 bl (SpatialGrid). Con 8 antorchas juntas: una sola fuente marcada por subida de gradiente -> tope 6.

## 5. Aparicion
- bioma propio iluminado (luz >= 6): peso 1.00 antes de la actividad de la variedad.
- bioma propio a oscuras: peso 0.50 antes de la actividad de la variedad.
- fuera de bioma a oscuras: peso 0.20 antes de la actividad de la variedad.
- Esfinge a medianoche: actividad 0.5 frente a la envolvente 1.0 -> la mitad de las elegidas se descartan. Gris al alba 0.1/0.6.

## 6. Rendimiento
- Mismo dibujo que la mariposa (~160 quads cerca). Tick: luz 1.4 lecturas/tick, grilla solo al entrar en orbita.

## 7. Sonido
- Sin sonido (pedido).

## 8. Regresion
- Mariposa: ButterflyCourtship salta especies sin courtship; ButterflyBrain solo cambio visibilidad de metodos. Actividad por variedad: null en el resto de las especies (igual que antes).
