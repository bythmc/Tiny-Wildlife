# SIMULACION_ABEJORRO (0.1.63-abejorro)
Offline (`sim_bumblebee.py`, fuera del repo), con los numeros de bumblebee.json y las reglas de BumblebeeBrain en 2D. Compila contra Forge 47.3.0 (BUILD SUCCESSFUL); no corrido en juego (CP1).

## 1. Datos
- Validacion (reglas de SpeciesLoader.parseBumblebee y parseButterfly sin warmth/courtship): OK. pollen_colors #RRGGBB y bloques existentes.

## 2. Vuelo pesado (crucero 0.08 bl/tick)
- Acelera al 95 % en 14 ticks (accel 0.2); frena al 5 % en 7 (brake 0.35): frena mas rapido de lo que acelera.
- Bajon de despegue 0.15 bl en 6 ticks (0.025 por tick) y despues sube.
- Suspendido 8 a 15 ticks a 0.12 bl sobre el punto de posado, vaiven de ruido +-0.05.

## 3. Reparto (10 flores iguales, 3 abejorros, 6000 ticks)
- Visitas por flor: 2, 2, 3, 2, 2, 2, 2, 3, 2, 2. Ninguna revisita antes de 400 ticks (FlowerClaims).
- Carga 1.0 en 7 a 8 visitas (0.12 a 0.18 por visita) -> HOME a los 1384 a 1806 ticks.

## 4. Constancia y color
| Campo | repite tipo (constancy 3) | sin constancia |
|---|---|---|
| alternadas (peor caso) | 56 % | 44 % |
| parches (como Minecraft) | 66 % | 54 % |
- Azules (x1.5): 56 % de las visitas frente a 49 % sin preferencia.
- El efecto es moderado: la flor recien visitada queda marcada 400 ticks y la racha (3 a 6) corta la constancia. Si se quiere mas marcada, subir `constancy` a 5 (dato, sin codigo).

## 5. Anatomia (S = 0.20 bl)
- Cuerpo 0.20 bl x1.1 = 0.22 bl; ancho maximo 0.10 bl. Envergadura 1.7 S = 0.34 bl; abanico de (1.7 - 0.3) / 2 = 0.7 S = 0.14 bl por lado.
- Culling 3.0 S x1.1 = 0.66 bl: abanico + polen que cae (0.002 bl/tick^2 x 30 ticks ~ 0.9 bl en el peor caso, pero sale desde la flor bajo el cuerpo).

## 6. Rendimiento
- Dibujo cerca: cuerpo torneado (~120 quads, como la mariposa) + 4 antenas + 12 patas + 4 abanicos + 2 canastas + granos de polen (hasta 6 por rafaga). Lejos: cinta + 2 abanicos.
- Tick: 16 muestras de getBlockState solo al buscar flor; FlowerClaims 64 entradas (busqueda lineal, sin asignar). PollenPuff avanza 128 particulas una vez por tick.
- Sonido: hasta 3 bucles de vuelo; los disparos limitados a 3 por tick.

## 7. Regresion
- parseButterfly: `noWarmth` (polilla y abejorro) separado de `moth` (tabla con diet/min_temperature opcionales). La mariposa y la polilla leen igual que antes.
- Creature: abejorro excluido de la marcha de aranas, como mariposa y polilla.
