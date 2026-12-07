# Pruebas de la mosca (v0.1.34-mosca)

Todo sin probar. Antes: `/tinywildlife clear`, config con `disabledSpecies = []`.

## Aparicion (esperar o `/time set`)
- Pastizal, de dia: salen solas y en grupos de 2 a 3, a mas de 8 bloques, fuera de vista.
- Pantano, jungla y rio: mas frecuentes que en pastizal; cerca del agua, aun mas.
- Desierto: pocas (peso seco y temperatura).
- Nieve o taiga: casi ninguna.
- Cueva: solo si hay superficie permitida; ninguna "de la nada" en el aire.
- Noche: casi ninguna. Lluvia: baja fuerte. Atardecer y amanecer: intermedio.
- Tope: con `MAX_CREATURES` bajo (ej. 4) no pasa del tope, ni con grupos.

## Comandos
- `/tinywildlife summon fly`, `summon fly 10`, `summon fly 64`: aparecen posadas, sin pasar de 64.
- `/tinywildlife clear fly` saca solo moscas; `clear` saca todo.

## Superficies
- Suelo: posada, aseo (patas delanteras y traseras), giro de cabeza, aleteo corto, caminata a saltitos.
- Pared: posada y camina sin caerse; al llegar al borde deja de caminar.
- Techo: posada colgando; al sacar el bloque despega.
- Bloque roto bajo la mosca: despega en menos de ~6 ticks.
- Alfombra, losa, nieve: posa a la altura correcta.

## Jugador
- Corriendo hacia ella: despega y huye lejos (aterriza a mas de 8 bloques).
- Caminando lento: despega mas cerca que corriendo.
- Agachado: deja acercar mas (la mitad de radio).
- Quieto, cerca y lejos: la ignora.
- Acercarse cuando esta volando: esquiva y huye.

## Vuelo
- Rumbo errático con giros bruscos, altura 0.4 a 2.5 bloques sobre el suelo.
- Orbita: circulos irregulares, no perfectos.
- Esquina o techo bajo: rebota sin quedar vibrando; mosca encerrada se descarta tras ~2 s.
- Aterriza en suelo, pared y techo; patas por delante y asentamiento.

## Dibujo
- Alas: batido por cuadro (sin saltos a 20 Hz), plegadas posada, borron a mas de 20 bloques.
- Inclinacion: nariz abajo al acelerar, arriba al frenar, alabeo al girar. Si el batido o el alabeo van al reves, cambiar el signo (`drawWings`, `ROLL_PER_ACCEL`).
- Sombra: mas chica y tenue cuanto mas alto; sin sombra a mas de 6 bloques.
- Ojos rojos con destello; tintes gris, negro azulado, verde metalico.
- LOD a 8 y 20 bloques: sin saltos visibles de forma ni de color.
- Rendimiento: `summon fly 64` y mirar los FPS; comparar con `clear`.

## Sonido
- Zumbido en vuelo con volumen segun distancia y velocidad; corta a ~13 bloques; choque contra bloque con sonido.

## Recarga
- F3+T (recargar recursos): textura, `fly.json` y sonidos se actualizan sin cerrar el juego; las moscas existentes siguen.
- Con shaders (Iris u Oculus): alas, sombras y ojos se ven; sin parpadeos fuertes.

## Regresion de arañas
- `summon wolf_spider`, `sand_spider` y `cave_weaver` se comportan igual que antes.
