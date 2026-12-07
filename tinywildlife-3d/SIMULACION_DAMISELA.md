# SIMULACION_DAMISELA (0.1.65-damisela)
Simulación fuera del juego (`sim_dragonfly.py`, fuera del repo), con los números de damselfly.json y las reglas de DamselflyBrain y DamselflyModel, sin bloques. Compila contra Forge 47.3.0 (BUILD SUCCESSFUL). No corrida en juego (CP1).

## 1. Datos
- Validación con las reglas de SpeciesLoader.parseDamselfly: OK.
  - Las 3 variedades están en la tabla de vuelo.
  - `open_varieties` existe.
  - S = 0.34 y 55 % de machos.

## 2. Revoloteo (crucero 0.045 bl/tick)
- Acelera al 95 % en 9 ticks (accel 0.3) y frena al 5 % en 6 (brake 0.4): flojo, no frena en seco como la libélula.
- Un revoloteo de 3 a 8 bl dura 67 a 178 ticks, más 6 a 10 ticks de vaivén antes de posarse.
- Radio de giro 0.18 bl: pasa entre tallos. Altura ±0.05 bl con ruido.

## 3. Salida de caza (1.5 a 3.5 bl, 0.09 bl/tick, presa a 0.02)
- Alcanza la presa en el 100 % de 400 salidas, con una media de 31 ticks (el tope es 70). Después hace la pausa y vuelve a la misma percha.

## 4. Exhibición
- Radio de 1.5 bl, mayor que el `min_spacing` de aparición (1.0): dos machos pueden encontrarse.
- El desplazado busca percha a 3 a 8 bl y a ≥ 3 bl del residente, fuera del radio: no rebota.

## 5. Puesta
- Posada 100 a 200 ticks: 2 a 5 ondas, una cada 40 (la primera a los 20).
- Una onda viva por hembra (vida de 24 ticks): el anillo de 32 sobra para el tope de 5.

## 6. Alas plegadas (rest_fold 1.30 / 1.40)
- Dirección plegada (adelante, lado, arriba) = (−0.95, 0.27, 0.16): a lo largo del abdomen, un poco arriba.
- Cuerda vertical con el borde de fuga arriba. El borde de ataque queda a 0.028 S sobre el eje, más alto que el medio ancho del abdomen (0.0225 S): de cerca no lo corta.
- **Riesgo:** de lejos el abdomen se ensancha ×2.5 (0.056 S) y sí toca el ala.
- La punta queda a 0.16 S del eje por lado: las 4 alas forman una V abierta, no van juntas.
  - Para juntarlas: subir `lift` hacia 1.45. Es un dato del JSON, no requiere código.

## 7. Aleteo
- 10 a 14 Hz equivalen a 0.17-0.23 ciclos por cuadro a 60 cuadros/s.
- La exhibición (×1.4 = 19.6 Hz) da 0.33 ciclos por cuadro a 60 cuadros/s; a 30 cuadros/s da 0.65 (aliasing).

## 8. Anatomía
- Cuerpo 0.34 bl. Cabeza de 0.068 bl de ancho. Ala de 0.155 bl. Envergadura 0.34 bl.
- A 10 bl el eslabón 3 se dibuja ×2 más grueso (grosor mínimo común).
- Quads: torneado ~190 cerca (4 lathes de 32, más ojos, 6 patas y 8 tiras de ala). El pedido era ≈36.
  - No se llega reusando el torneado; queda anotado.
  - Lejos: una cinta y 2 alas.

## 9. Regresión
- `odonate` ahora cubre libélula y damisela (bloque butterfly sin warmth). El bloque dragonfly sigue exigido solo con behavior dragonfly.
- DragonflySpawner lee la regla de agua de las dos especies. La libélula sigue igual.
