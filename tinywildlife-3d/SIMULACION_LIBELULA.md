# SIMULACION_LIBELULA (0.1.64-libelula)
La simulación corre fuera del juego (`sim_dragonfly.py`, fuera del repo). Usa los números de dragonfly.json y las reglas de DragonflyBrain, sin bloques. Compila contra Forge 47.3.0 (BUILD SUCCESSFUL). No corrido en juego (queda para CP1).

## 1. Datos
- Validación con las reglas de SpeciesLoader.parseDragonfly y de parseButterfly sin warmth ni courtship: OK.
- Las 4 variedades están en la tabla de vuelo. Las perchas no están vacías.

## 2. Perfil de velocidad (patrulla 0.10 bl/tick)
- Acelera al 95 % en 6 ticks (accel 0.4) y frena al 5 % en 4 (brake 0.6): frena en seco.
- Desde 0.20 bl/tick (salida de caza) se detiene en 0.13 bl.

## 3. Salida de caza (presa a 3-7 bl, deriva 0.04 bl/tick)
- Alcanza la presa en el 100 % de 400 salidas, con una media de 27 ticks (el tope es 80).
- La intercepción predictiva no mejora sobre ir derecho (27.2 ticks en los dos casos), porque la presa va a 1/5 de la velocidad de la libélula.
  - Queda puesta para presas más rápidas.
  - No tiene costo extra.
- Éxito por salida: 60 %. Presa cada 100-300 ticks posada.

## 4. Patrulla
- Extremos a 8-14 bl: 80-140 ticks por tramo.
- En cada extremo: 6-12 ticks suspendida y un giro de 13 ticks (radio 0.40 bl, dentro de medio bloque).

## 5. Persecución
- Tope de 2 activas (CHASE_SLOTS, validadas en cada tick).
- El intruso huye a 0.22 con zigzag ±0.6, con un avance útil de ~0.21 contra 0.20 del residente: se aleja despacio.
- Sale del territorio más grande (9 + 2 bl) en ~52 ticks. La persecución dura 20-50 ticks, así que a veces el residente abandona antes.
  - Es lo esperado: los residentes cortan la persecución en el borde.

## 6. Puesta
- Hace 10-30 toques por puesta. Cada onda vive 24 ticks, así que hay ≤ 3 vivas por hembra; el anillo de 32 alcanza para 10 hembras a la vez.
- **Falla encontrada y corregida:** con el control vertical común (CLIMB_GAIN 0.15 suavizado), en 6 ticks bajaba de 0.40 a 0.22 bl y no tocaba el agua (sin onda).
  - Ahora el toque baja directo, hasta 0.12 bl por tick (`DIP_DROP`).
  - Toca en el tick 2 de 6 y vuelve a 0.35 bl en 11 ticks, parecido al intervalo de 8-12: sube y baja casi sin pausa.

## 7. Eslabones y aleteo
- Girando a 0.25 rad/tick, los 3 eslabones llegan al tope de 0.5 rad. Con giros suaves se escalonan (retrasos de 2, 4 y 6 ticks).
- 12-16 Hz: a 60 cuadros/s son 0.20-0.27 ciclos por cuadro, bajo Nyquist.
  - **Riesgo:** a 30 cuadros/s, 16 Hz da 0.53 ciclos por cuadro (aliasing, el ala parece lenta o al revés). El ruido de amplitud lo disimula.

## 8. Anatomía (S = 0.45 bl)
- Cuerpo 0.45 bl. Ala 0.26 bl por lado. Envergadura 0.585 bl.
- Abdomen: medio ancho real de 0.011 bl. A 24 bl, el grosor mínimo lo ensancha ×2.5 (tope MAX_WIDENING): de lejos se verá algo más gruesa.

## 9. Rendimiento
- Dibujo cerca: tórax y cabeza torneados, 3 tramos de abdomen, ojos, cercos, 6 patas y 4 alas × 2 tiras. De lejos: una cinta y 2 alas.
- Tick:
  - 3 sondas al frente, más 2 consultas de altura por tick;
  - 24 muestras solo al buscar percha;
  - social cada 10 ticks, con la grilla de la mariposa.
- Ondas: anillo estático de 32 (sin asignar). Sonido: máximo 2 a la vez.

## 10. Regresión
- parseButterfly: el flag `odonate` exige el bloque butterfly sin warmth. Mariposa, polilla y abejorro leen igual.
- Creature: la libélula queda excluida de la marcha de arañas.
