# Registro técnico: la araña lobo de Tiny Wildlife

Estado documentado: **v0.1.5** (línea principal, cuerpo con láminas) y **v0.1.7-3d-webs** (variante de prueba con cuerpo torneado, trepado y telarañas de esquina).
Forge 1.20.1 (47.3.0), Java 17, mappings oficiales, solo cliente, sin mixins ni access transformers.

Este documento es un registro para reutilizar el sistema en otras entidades. Cuenta qué se hizo, por qué, qué falló y qué números se usaron. Todo lo que dice "no probado" lo es: el código se escribe sin poder compilar ni ejecutar el juego, y las pruebas las hace el desarrollador en su máquina.

---

## 1. Qué es y qué no es

- Una entidad **de cliente puro**: no existe en el servidor, no se guarda en el mundo, no interactúa con nadie más. Vive en una lista en memoria y se dibuja con un renderer propio.
- No usa el sistema de partículas ni el de entidades de vanilla. Todo el ciclo (aparición, decisiones, movimiento, dibujo) es propio.
- Una especie se define por un JSON (`assets/<ns>/wildlife_species/*.json`) y se recarga con los recursos (F3+T).
- Fuera de alcance por decisión: entidades reales, interacción con otros jugadores, sonido (todavía), sexos, crías, cortejo, variación de comportamiento por individuo.

---

## 2. Cómo se desarrolló (cronología y decisiones)

El orden importa porque cada paso evitó rehacer el siguiente.

1. **Elegir la entidad y su hábitat.** Araña lobo: suelo, pastizales, llanuras. Entidad chica, de suelo, con comportamiento reconocible.
2. **Investigar la araña real** (búsqueda web: fichas de extensión universitaria, Wikipedia, publicaciones sobre cortejo y caza). Lo que se tomó:
   - Caza al acecho, sin telaraña: espera quieta y embiste; si no aparece nada, se muda.
   - Vive en madriguera o refugio bajo piedras y vegetación.
   - Activa de día y de noche, con picos nocturnos según la especie; los ojos reflejan luz.
   - Los machos cortejan con las patas delanteras.
   - Las hembras cargan el saco de huevos y luego las crías.
3. **Adaptar al juego y recortar.** Se discutió punto por punto qué entraba. Se descartó, por carga innecesaria: hembra con cría, variación de comportamiento por individuo, géneros y, como consecuencia, el cortejo. Quedó: acecho, merodeo en ráfagas, embestida contra presa imaginaria, relocalización, congelarse/huir ante el jugador, actividad por hora y lluvia, aparición por reglas, variedades de color y tamaño. Madriguera y ojos brillantes quedaron para después.
4. **Decidir la técnica de dibujo.** Opciones: sprites 2D, o "quads articulados" (cuerpo y patas separados). Se eligió quads articulados por identidad y por poder animar de forma procedural.
5. **Arte con IA externa.** Ver sección 6. Hubo tres intentos antes de tener sprites usables.
6. **Código.** Primero la arquitectura (sección 3), luego los sistemas de abajo hacia arriba: datos, suelo, marcha, cerebro, aparición, dibujo.
7. **Ciclo de pruebas** (el desarrollador prueba y devuelve capturas o `errores.txt`):
   - v0.1.0: compila y corre, pero `summon` dice "no encontré suelo válido" en todos lados → v0.1.1.
   - v0.1.1: aparecen. Problemas vistos: cuerpo en forma de "T", patas que se estiran en las paredes, un solo color, poca visibilidad.
   - v0.1.2: patas. v0.1.3: colores. v0.1.4: visibilidad (tamaño, grosor mínimo de patas, sombra).
8. **Variante 3D de prueba**, aparte, a pedido, porque la línea principal ya gustaba.

Reglas de trabajo que condicionaron todo: sin poder compilar, **nunca se afirma que algo funciona** ("no probado"); si no hay certeza sobre una API de 1.20.1, se dice; los arreglos tocan solo lo que falló; cada entrega es un zip con el número de versión en `build.gradle` y en `mods.toml`.

---

## 3. Arquitectura

```
com.tinywildlife
├─ TinyWildlife            @Mod; si no es cliente, no registra nada
├─ client/ClientHooks      eventos: tick, render, comandos, recarga de datos, logout
├─ config/ClientConfig     enabled, renderDistance, maxCreatures, spawnRate, disabledSpecies
├─ ecology/                SpeciesDef, VarietyDef, SpeciesLoader, SpeciesRegistry, Matchers
├─ population/             CreatureManager, SpawnDirector, SpatialGrid
├─ creature/               Creature, SpiderBrain, Gait, GroundProbe, PlayerSense, SpiderAnatomy, Noise, Angles
├─ render/                 SpiderRenderer, SpiderModel, Emitter, AtlasRects
└─ command/WildlifeCommand /tinywildlife summon|clear <entity> [amount]
```

**Por tick (20 Hz)**, en `CreatureManager.tick`:
`PlayerSense.update` → reconstruir la grilla espacial → `SpawnDirector.tick` → por cada entidad `SpiderBrain.tick` (reacción al jugador, decisión, giro y velocidad, movimiento, caída, marcha de patas) → quitar las que sobran → refrescar la luz cada 10 ticks.

**Por cuadro**, en `SpiderRenderer.render` (evento `RenderLevelStageEvent`, etapa `AFTER_ENTITIES`):
descartar por distancia y por campo de visión → dibujar sombras (lote 1) → dibujar cuerpos (lote 2).

Separación de responsabilidades que valió la pena mantener:
- `Creature` es **solo estado**. No decide ni dibuja.
- `SpiderBrain` decide y mueve; no sabe nada del dibujo.
- `SpiderModel` dibuja; lee el estado y no lo modifica (salvo el contador de edad al interpolar, que no lo toca).
- Todo lo que depende de la especie sale de `SpeciesDef`.

---

## 4. Datos: el JSON de la especie

Campos (todos obligatorios, salvo `biomes` y `grounds` dentro de variedades):

| Campo | Qué es |
|---|---|
| `body_length` | largo del cuerpo en bloques (0.22 en v0.1.4). Todo lo demás escala con esto |
| `biomes`, `grounds` | ids (`minecraft:plains`) o tags (`#minecraft:dirt`); lista vacía = todo vale |
| `spawn` | `weight`, `local_radius`, `local_cap`, `min_spacing`, `min_distance`, `max_distance`, `interval_ticks` |
| `activity` | actividad 0..1 en `dawn`, `day`, `dusk`, `night` y multiplicador por `rain` |
| `pace` | `stalk_ticks`, `burst_ticks`, `pause_ticks` (rangos), `prowl_speed`, `dash_speed`, `flee_speed`, `alert_radius`, `panic_radius` |
| `varieties` | `id`, `tint` (#RRGGBB), `size` [min,max] (multiplicador), `weight`, `biomes`, `grounds` |

Técnicas:
- `SimpleJsonResourceReloadListener` con el directorio `wildlife_species`. Un archivo roto se descarta con un error en el log y no tira el resto.
- Validación estricta: si falta un campo, la especie se ignora con un mensaje claro. No hay valores por defecto escondidos en el código.
- `Matchers` convierte las listas de ids/tags en `Predicate`. Un tag que no existe simplemente no coincide: sirve para nombrar tags de otros mods sin dependerlos (`#forge:is_plains`).
- `SpeciesRegistry.generation()` sube en cada recarga; el manager lo compara y vacía las entidades vivas si cambió, para no dejar entidades apuntando a una definición vieja.

---

## 5. Sistemas, uno por uno

### 5.1 Actividad por hora y clima
`Activity.at(dayTime, rainLevel)`: cuatro valores clave en los ticks 0, 6000, 12000 y 18000 (amanecer, día, atardecer, noche), interpolados con smoothstep y cíclicos. La lluvia multiplica por `1 - lluvia * (1 - rain)`. Se usa para el ritmo de aparición y para alargar las pausas de acecho (`1 / max(actividad, 0.2)`).

### 5.2 Aparición (`SpawnDirector`)
- **Ritmo:** `intervalo = interval_ticks / (actividad * boostQuieto * spawnRate)` con jitter 0.7–1.3. El boost sube de 1 a 3 en 20 s con el jugador quieto (cuando más mira alrededor).
- **Dónde:** se apunta a donde estará el jugador en 1.5 s (`posición + velocidad * 30 ticks`), con ángulo sesgado hacia su movimiento (gaussiana de 0.8 rad) si camina. Distancia: raíz de un valor al azar entre los cuadrados de los radios, para repartir parejo por área.
- **Altura del suelo:** heightmap `MOTION_BLOCKING` + sonda de suelo 3 bloques hacia abajo. (`MOTION_BLOCKING_NO_LEAVES` **no** sirve en cliente: ver errores.)
- **Reglas:** bloque de suelo permitido, bioma permitido, tope local en un radio (consulta a la grilla), separación mínima entre entidades, desnivel máximo de 24 bloques con el jugador.
- **No aparecer a la vista:** se considera oculto si está a más de 36 bloques, o fuera de 65° respecto de la mirada, o tapado por un bloque (raycast desde el ojo con `ClipContext`). Con que se cumpla una, alcanza.
- **Variedades:** todas pueden salir en cualquier lado; las que encajan con bioma y suelo pesan completo, las demás `0.4`. Elección ponderada.
- **Individuo:** tamaño al azar dentro del rango de la variedad; tinte con ±12 % de brillo y ±7 % por canal.
- **Comando:** `summon` usa las mismas rutinas con `natural = false` (sin bioma, sin cupos, sin ocultamiento), delante del jugador en un arco de ±60°.

### 5.3 Cerebro (`SpiderBrain`)
Máquina de estados, sin pathfinding. Cada estado se explica por lo que hace la araña real.

| Estado | Qué hace | Salida |
|---|---|---|
| STALK | quieta; cada 15–55 ticks gira la vista un poco ("escaneo") | al terminar: embestida (prob. `0.10 + 0.35 * actividad`), si no merodeo; tras 3 acechos sin comer, relocalización |
| PROWL | ráfagas de avance con pausas en las que gira | vuelve a STALK |
| DASH | embestida corta (1.8–4.2 largos de cuerpo) hacia una presa que no existe | pausa "comiendo" 20–45 ticks |
| RELOCATE | ráfagas largas (×4) con pausas cortas (×0.4) y 1.25× de velocidad | STALK |
| FREEZE | quieta 10–30 ticks | FLEE si el jugador sigue dentro del radio, si no STALK |
| FLEE | huye en dirección opuesta, con rodeo si choca | STALK al estar lejos o a los 160 ticks |

- **Presa fantasma:** como no hay insectos, la embestida va contra un punto imaginario. Cuando existan insectos, ese punto se cambia por el insecto más cercano.
- **Percepción del jugador** (`PlayerSense`): velocidad suavizada, quieto/lento/rápido (umbrales 0.02 y 0.15 bloques/tick), agachado. Radio de alerta: completo si corre, 45 % si va lento, solo el radio de pánico si está quieto. Agachado reduce los radios al 60 %. Dentro del radio de pánico: huye siempre.
- **Giro y velocidad:** el giro tiene tope por tick (parada 0.12, caminando 0.20, embestida/huida 0.5 rad). La velocidad sube con ganancia 0.5 y **frena con 0.7**: las ráfagas terminan en seco.
- **Obstáculos:** si el siguiente paso no tiene suelo o es un escalón de más de 0.2, la araña se frena, gira entre 1 y 2.4 rad y deja una pausa de 8 ticks para que alcance a girar antes de volver a avanzar. En huida, recuerda el rodeo 14 ticks.

### 5.4 Suelo y caída (`GroundProbe`)
- Usa la **forma de colisión real** del bloque (`getCollisionShape`), no el cubo entero: losas, alfombras y nieve dan su altura real.
- Fast path: si la forma es el bloque completo, devuelve 1.0 sin recorrer cajas. Si no, recorre las cajas con un consumidor reutilizable (`TopFinder`) para no crear objetos.
- Fluidos: después de encontrar la superficie, mira el bloque a la altura de los pies. Si hay agua o lava, devuelve NaN. Así una laguna no cuenta como suelo aunque tenga fondo sólido.
- **Nieve fina:** `SnowLayerBlock` se dibuja más alta que su colisión (la capa 1 no tiene colisión; las demás quedan 0.125 por debajo de lo visible). Para estas se usa la altura visible (`capas × 0.125`); y al validar el suelo permitido en la aparición se mira el bloque de abajo. Sin esto las entidades caminan enterradas y no se ven.
- Constantes: `STEP_UP = 0.2` (≈1.3 largos de cuerpo: pasa alfombras y nieve, no losas), `MAX_DROP = 1.2` (un bloque de bajada se camina; más es precipicio).
- **Caída:** cada tick en movimiento (cada 6 si está quieta) revisa el apoyo. Sin apoyo cae con gravedad 0.04 por tick². Se elimina si cae 80 ticks, baja del mínimo del mundo o el chunk no está cargado.
- Una sola instancia con cursores mutables reutilizados (solo hilo del cliente).

### 5.5 Marcha de patas (`Gait`)
Es la parte que más impacto visual tiene y la que más se corrigió.
- **Pies anclados en el mundo.** Cada pie queda fijo hasta que el cuerpo lo deja a más de 0.3 largos de su posición de reposo. Ahí da un paso.
- **Regla de vecinas:** una pata no empieza un paso si su vecina de adelante, la de atrás (mismo lado) o la opuesta ya está en el aire. De esa regla sale solo el alternado tipo tetrápodo (patas 1-4 de un lado con 2-3 del otro), sin tabla de fases.
- **Orden rotativo** por tick (`(n + edad) & 7`), para que ninguna pata tenga prioridad fija.
- **Paso:** duración entre 5.5 ticks (lento) y 2.4 (rápido), ×0.85–1.2 al azar. Interpolación suavizada (smoothstep) y un arco con exponente al azar entre 0.8 y 1.4, así no es una senoidal limpia. El pie aterriza adelantado según la velocidad (`velocidad * duración * 0.6`) con una pequeña desviación al azar.
- **Destino validado:** el pie solo apoya como mucho medio cuerpo sobre el suelo del cuerpo y 0.6 por debajo, y a no más del 85 % del alcance de la pata. Si el destino no sirve (pared, borde, agua), se prueba con el destino acercado al centro (100 %, 60 %, 30 %, 0 %) hasta que sirva.
- **Paso forzado:** con el pie al 90 % del largo de la pata se da el paso aunque las vecinas estén en el aire.
- **Se planta un tick después:** el pie queda en estado "en el aire" un tick más para que el último tramo llegue a dibujarse y no haya salto.
- **Posición interpolada** entre ticks con el `partialTick`.

### 5.6 Dibujo (línea principal: láminas)
- **Un solo `RenderType`** (`entityCutoutNoCull`, filtrado sin suavizado, sin mipmaps) y un solo lote por cuadro. Ahí se dibujan cuerpo, patas y palpos. Las sombras van en otro lote (`entityShadow`, translúcido), **antes**, porque el cambio de tipo de dibujo cierra el lote anterior.
- **Sin objetos por vértice:** `Emitter` aplica a mano la matriz de la cámara (`m00..m32`) y escribe en el `VertexConsumer`. Las posiciones se calculan **relativas a la cámara**, en `float`, para no perder precisión con coordenadas grandes.
- **Normal hacia la cámara:** una normal por entidad apuntando a la cámara. Todos sus quads se iluminan igual y ninguna cara sale oscura por mirar "al revés".
- **Luz:** se muestrea cada 10 ticks (`LevelRenderer.getLightColor`) y se guarda en la entidad.
- **Culling manual:** distancia, y campo de visión usando `m00` y `m11` de la matriz de proyección (que son `1/tan` de los semiángulos, e incluyen zoom y efectos de FOV). Evita crear un `AABB` por entidad por cuadro.
- **Niveles de detalle:** hasta 10 bloques, patas de dos segmentos con rodilla y palpos; hasta 24, patas de un segmento; más lejos, solo cuerpo; más allá de `renderDistance`, nada.
- **Cuerpo en láminas:** dos planos por parte (uno horizontal con la vista de arriba y uno vertical con la vista de costado). El de arriba se omite si la cámara está a menos de ~15° sobre el horizonte y el lateral si está a más de ~55°. Visto del lado opuesto, el lateral sale espejado, que en un animal simétrico es lo correcto. **Su límite**: en ángulos intermedios se ven los dos y parece una "T". Esa fue la queja principal y motivó la variante 3D.
- **Patas como cintas:** cada segmento es una cinta que **gira sobre su propio eje** para mostrar siempre la cara a la cámara (producto vectorial entre la dirección de la pata y el vector a la cámara). Cuesta un quad por segmento.
- **Rodillas por cinemática inversa de dos huesos:** ley de cosenos entre cadera y pie, con un vector "polo" (arriba más un sesgo hacia afuera de 0.35) ortogonalizado para decidir hacia dónde se dobla. Largos: 0.62 + 0.66 largos de cuerpo.
- **Red de seguridad:** si un pie quedó más lejos que el 98 % del largo de la pata, se acerca a la cadera en vez de estirar la cinta. Evita el defecto visual aunque algo falle en la marcha.
- **Grosor mínimo en pantalla:** el medio ancho de la pata es `max(real, distancia * 0.0012)` con tope de 2.5× lo real (≈2 px de ancho total a 1080p y FOV 70).
- **Sombra de contacto:** un óvalo oscuro de textura propia (16×16, tres escalones de alfa) bajo el cuerpo. Apoya la entidad y la hace visible.
- **Vida:** respiración con ruido de valor (no senoidal), palpos que tiemblan más al acecho que en movimiento, y las patas delanteras se levantan de a ratos mientras acecha.

### 5.6b Dibujo (variante 3D de prueba)
La primera versión de esta variante usaba **dos cajas** (tronco de pirámide, textura en cruz). Se descartó: las esquinas opacas, rellenas con el color del borde (casi negro), daban un ladrillo oscuro con el sprite pegado, sin forma de araña. Lo que valió de esa idea (pivotes, articulación, una sola piel desplegada por parte) se mantuvo; lo que falló fue la geometría.

- **Cuerpo torneado:** cada parte (cefalotórax, abdomen) es un cuerpo de revolución de **8 lados y 5 anillos** (32 caras por parte). Los vértices caen sobre los ejes (arriba, derecha, abajo, izquierda), así que de arriba y de costado la silueta es exactamente el perfil.
- **El perfil sale de los sprites:** el ancho de cada anillo, de la silueta de la vista de arriba; el alto sobre y bajo el eje, de la vista de costado. Un script de Python lo mide y **genera las constantes de Java** (`CEPH_RING_*`, `ABD_RING_*`), de modo que la malla coincide con las imágenes. Anillos al 3 %, 22 %, 50 %, 78 % y 97 % del largo, medidos desde el frente.
- **Piel horneada:** cada parte tiene una piel desplegada de 8 columnas (sectores alrededor) por 4 filas (tramos, del frente hacia atrás), de 14×12 texels por celda. Para cada texel el script calcula el punto 3D (interpolación bilineal de los 4 vértices de la cara) y toma el color de la vista de arriba (facetas superiores), de la lateral (facetas de los costados) o un tono liso (vientre, sin vista propia). Como hornea punto por punto, no hay que resolver espejados ni orientaciones de imagen.
- **Tapas:** el frente del cefalotórax y la cola del abdomen se cierran con un abanico de 8 triángulos con las vistas frontal y trasera (UV por vértice). Las otras dos puntas quedan tapadas por la otra parte.
- **Solo caras visibles:** por cada cara se calcula la normal, se corrige hacia afuera con el vector desde el eje y se dibuja solo si apunta hacia la cámara. Unas 16 caras visibles por parte.
- **Sombreado:** por cara según hacia dónde mira (1.0 arriba, 0.82 de costado, ~0.64 abajo).
- **Articulación:** cada parte tiene su propio marco de ejes (adelante, derecha, arriba) a partir de su giro y su cabeceo. El abdomen pivota en el pedicelo, se queda atrás al girar, sube al acechar y baja al correr. El cefalotórax mira hacia donde va a girar y cabecea. Caderas y palpos siguen al cefalotórax. La postura se suaviza por tick y se interpola al dibujar.
- **Atlas 256×256:** pieles en (0,0) y (0,52), tapas en (0,104) y (32,104), patas y palpos como antes.

### 5.7 Trepado (solo variante 3D, no probado)
El método y los números de partida vienen de `METODO_TREPADO_ARANA_LOBO.md`. Por qué no alcanza con subir `STEP_UP`: todo el sistema asumía que el suelo es `y = f(x, z)` y que "arriba" es el +Y del mundo; subir el escalón haría un ascensor con el cuerpo horizontal metido en la pared.

- **Superficie de contacto con normal discreta** (`Surfaces`): en un mundo de bloques toda superficie tiene una de seis normales (±X, ±Y, ±Z). La entidad es un punto de contacto sobre un plano, una normal y un rumbo. El rumbo sigue siendo un ángulo, ahora en la base tangente de esa normal (`adelante = T1 cos + T2 sen`; en el suelo T1 = X y T2 = Z, igual que antes; en las paredes T2 = arriba). El cerebro casi no cambió.
- **Suelo con la lógica de siempre** (alturas continuas, losas, nieve). Cuando adelante hay una pared de bloque entero y sale la moneda, pasa a "superficie": ahí todo es por celdas.
- **Regla de tres casos por paso** (`Climb.stepAxis`), mirando la celda siguiente en el plano:
  1. Sólida y trepable: esquina **cóncava** (suelo a pared, pared a techo, pared a suelo). Se dispara con el centro a 0.65 largos de la pared para que el cuerpo (0.43 S adelante) no la atraviese.
  2. Libre y con apoyo: sigue plano.
  3. Libre y sin apoyo: esquina **convexa** (el borde de una pared hacia la cima, o dar la vuelta a un pilar). Se dispara a 0.15 S del borde.
  Si ninguno aplica: `blocked()` como siempre. Cóncava: `(normal, adelante) = (-adelante, normal vieja)`; convexa: `(adelante, -normal vieja)`; el componente del otro eje del plano se conserva.
- **Lógico inmediato, visual suavizado.** El estado lógico cambia de golpe; el dibujo conserva un marco (adelante, arriba) y un desplazamiento que persiguen al lógico durante 10 ticks (`TRANSITION_EASE` 0.3, desplazamiento ×0.72 por tick). Se interpola con **vectores**, no con ángulos, que saltan al cambiar de plano. Fuera de una esquina el marco dibujado es idéntico al lógico, así que el suelo se ve igual que antes y no hay retraso al girar. No hay máquina de estados nueva.
- **Sonda por celdas** (`Lattice`): `isSolid` (cualquier colisión), `isFree` (sin colisión ni fluido), `isClimbable` (bloque entero, sin fluido, permitido por `surfaces` y no excluido por `exclude`). Fuera del mundo o sin chunk cargado cuenta como sólido y no trepable. Losas, escaleras y vallas no se trepan; las hojas sí (se puede subir por árboles).
- **Patas por plano** (`Gait`): reposo, cadera y paso se miden en el plano de la normal; el arco sale a lo largo de la normal. En una superficie el pie apoya en el plano actual; si el destino cae dentro de un bloque, en la cara de ese bloque que mira al cuerpo (así las patas traseras aterrizan en el piso al subir); si nada sirve, se acerca al cuerpo (`TARGET_PULLBACK`, como antes).
- **Dibujo sobre el marco del cuerpo:** el centro, los pivotes, las caderas, el polo de las rodillas, la caída de los palpos, el levantamiento de las patas delanteras y la respiración usan el "arriba" del cuerpo y no el Y del mundo. El sombreado por cara se mide contra el "arriba" del cuerpo (en un techo el dorso no queda más oscuro). La sombra va sobre la superficie real con el marco lógico. La luz se muestrea en la celda de aire frente a la superficie.
- **Caída:** si desaparece el apoyo o algo ocupa la celda, la entidad vuelve a "suelo" desde el centro del cuerpo y cae con la lógica de siempre.
- **Política y datos** (`climb` en el JSON): `chance` (moneda al toparse con una pared merodeando), `flee_chance` (al huir), `max_height` (bloques sobre el suelo de origen; al llegar baja), `ceiling`, `speed_factor` (la marcha en pared va al 80 %), `surfaces` y `exclude` (hielo y vidrio fuera). Acechar y congelarse no trepan.
- **Distancias en 3D:** la reacción al jugador y el despawn usan distancia 3D (una araña en el techo no está "a distancia cero" de quien pasa por abajo).
- **Lo que no está:** comando de depuración, contador de activaciones de la red de seguridad de alcance, y la vuelta por el borde para los pies.

### 5.8 Telarañas de esquina (solo variante 3D, no probado)
Diseño de partida en `SISTEMA_TELARAÑAS.md`. Se implementó solo el primer tramo, y por comando: el objeto, el dibujo, la detección de una esquina a la vista y el soporte. Es un sistema aparte del de las entidades: no comparte estado con ellas y no sirve a la araña lobo (queda para próximas arañas).

- **Objeto (`Web`):** una celda de aire con un bloque entero sobre cada eje (`sx, sy, sz` = lado de cada uno) y el vértice donde se juntan. Entidad de cliente puro, no es un bloque. Radio, variante de abanico y espejado de cada cara salen de una semilla.
- **Dibujo (`WebRenderer`):** tres abanicos, uno sobre cada cara, en un lote propio (`entityCutoutNoCull`) después de las arañas. Cada abanico es un cuarto de tela con el centro en el vértice, levantado 0.015 bloques de la cara para que no parpadee contra el bloque. Se descarta por distancia (`webRenderDistance`) y por campo de visión con la misma cuenta que las arañas. La textura es un atlas 64×64 con 4 abanicos de 32×32; cada cara toma una variante y la espeja a veces.
- **Encontrar la esquina (`WebPlacer`):** 11×7 rayos cada 6° dentro del campo de visión; de cada impacto se miran las celdas de aire vecinas (3×3×3). Una celda es esquina si está libre, tiene un bloque entero sobre cada eje, y la celda de la diagonal opuesta también está libre (si no, la tela quedaría en una rendija). Tiene que caer a menos de 40° de la mirada, estar a la vista (rayo hasta el centro de la celda sin bloques) y no estar a menos de 1.5 bloques de otra tela. De las válidas gana la que cae más sobre la mirada, con un pequeño favor a las esquinas altas (techo y dos paredes). Hielo y vidrio no cuentan como superficie.
- **Soporte:** cada 30 ticks se comprueba que los tres bloques y la celda sigan igual; si no, la tela se quita.
- **Comando:** `/tinywildlife summon corner_cobweb` (acepta `corner_cobweb` suelto). Una por comando; pedir más avisa y pone una. `clear corner_cobweb` quita solo las telas; `clear` sin argumento quita arañas y telas.
- **Config:** `websEnabled`, `maxWebs` (40), `webRenderDistance` (32).
- **Lo que no está:** aparición natural, dueño (araña), vibración, hilos entre paredes, persistencia, y los parámetros en JSON.

---

## 6. Arte: del prompt al atlas

**Qué se aprendió de las IA de imagen:**
1. Pedir "vista 3/4 desde arriba" devuelve una imagen rotada en diagonal, con volumen y luz ya pintados. Sirve de ilustración, no de textura de una parte articulada.
2. Pedir **hojas de vistas ortogonales** (arriba, lado, frente, atrás), alineadas a los ejes, sin perspectiva, en una sola imagen para que sean consistentes entre sí, funciona. Se pide fondo magenta plano (`#FF00FF`) y paleta chica sin antialias.
3. La IA no respeta la escala ni la orientación entre vistas. La vista lateral del abdomen salió con las manchas en el extremo contrario a los hiladores. Se regeneró aparte con el prompt diciendo explícitamente hacia qué lado va el frente.
4. Subir la imagen anterior como referencia de estilo mantiene paleta, pelo y tamaño de pixel.

**Procesamiento (script de Python, no va en el mod):**
1. Quitar el fondo magenta por umbral de color y erosionar 1 px (el halo rosado del borde).
2. Separar las vistas de la hoja por proyección de columnas.
3. Recortar a la caja contenedora.
4. Rotar la vista de arriba del cefalotórax 180° para que el frente quede hacia arriba.
5. **Escala común:** el abdomen de arriba mide 48 texels de largo y de ahí sale todo. Las vistas laterales se igualan en largo a su vista de arriba.
6. Reducir con **promedio premultiplicado** (el color de los bordes no se contamina con el fondo) y **umbral de alfa 0.5**.
7. Pasar a gris por luminancia, estirar contraste (percentiles 2–98), mapear a 38–255 y **cuantizar a 8 niveles** con k-means 1D. El nivel más claro se fija en 255.

**Color por tinte:** los sprites quedan en grises y el color de cada variedad se aplica al dibujar, multiplicando el color del vértice. Así una sola textura sirve para todas las variedades y los colores se cambian en el JSON.

**Atlas de la línea principal (128×128):** cefalotórax arriba (2,2,28×50), abdomen arriba (32,2,28×48), cefalotórax lado (62,2,50×32), abdomen lado (2,54,48×26), pata superior (62,40,20×4), pata inferior (62,46,20×3), palpo (62,52,10×3). Margen de 2 px entre sprites.

**Placeholders:** los sprites del cuerpo son de IA; patas, palpos y sombra los generó código (bandas, píxeles perdidos en los bordes para dar aspecto de pelo suelto). Todo está anotado en `PENDIENTES.md`.

---

## 7. Errores y lecciones (en orden de aparición)

| Síntoma | Causa | Arreglo | Lección general |
|---|---|---|---|
| `summon` siempre responde "no encontré suelo válido" | `Heightmap.Types.MOTION_BLOCKING_NO_LEAVES` no se envía al cliente: `getHeight` devuelve el piso del mundo | usar `MOTION_BLOCKING` | En cliente, verificar qué heightmaps llegan del servidor |
| Dos patas largas subiendo por la pared | el destino del pie se buscaba sin límite de altura y caía encima del bloque | validar altura y alcance, acercar el destino al centro si no sirve | Todo lo que se "estira" necesita un tope y una red de seguridad al dibujar |
| Patas estiradas hacia atrás al correr | con 0.11–0.15 bloques/tick el cuerpo avanza ~0.7 largos por tick, más que lo que una marcha a 20 Hz puede seguir | bajar velocidades y forzar paso al 90 % del alcance | Las velocidades deben pensarse en largos de cuerpo por segundo |
| Cuerpo en "T" | dos planos que se cruzan, ambos visibles a 45° | variante 3D con cajas | Los planos cruzados tienen un techo de calidad |
| Un solo color | solo entraban las variedades que encajaban con bioma y suelo | pesos en vez de exclusión | Filtrar duro empobrece la variedad; mejor ponderar |
| Poco visibles | cuerpo de 0.15 bloques (≈13 px a 10 bloques) y patas de menos de 1 px | tamaño 0.22, grosor mínimo en pantalla, sombra | A esta escala la legibilidad es un problema de diseño, no de render |
| Entidades invisibles sobre nieve fina | la sonda usaba la forma de colisión, más baja que la nieve que se dibuja | usar la altura visible de la capa de nieve y mirar el bloque de abajo para el suelo permitido | Caminar por colisión y dibujar por forma visual pueden no coincidir: revisar bloques con forma parcial |
| Cuerpo de dos cajas negras | esquinas opacas rellenadas con el color del borde + oscurecido de caras | cuerpo torneado con perfil de las siluetas y piel horneada | Una caja no sirve para un cuerpo orgánico; la forma sale del perfil, no del bloque |
| Las arañas no trepan | no existía: el suelo era `y = f(x, z)` y `STEP_UP` bloquea las paredes por diseño | superficie de contacto con normal discreta, tres casos por paso, marco visual suavizado | Subir un parámetro no arregla un supuesto que está en cada capa (estado, sonda, marcha, dibujo, luz) |
| Carpetas con llaves literales | `mkdir -p a/{b,c}` en `sh` no expande llaves | crear las carpetas una por una | Verificar el intérprete antes de usar expansiones de bash |
| Sprites rotados en 3/4 | prompt de vista en perspectiva | hoja ortogonal por caras | Pedir las vistas que la técnica necesita |

---

## 8. Lo que no se verificó y los riesgos

APIs de 1.20.1 sobre las que no había certeza total al escribirlas (si alguna falla, sale en `errores.txt`):
- `RenderLevelStageEvent.Stage.AFTER_ENTITIES` y el uso de `event.getProjectionMatrix()` con `m00()`/`m11()`.
- `displayTest="IGNORE_ALL_VERSION"` en `mods.toml` para mod solo de cliente.
- `RenderType.entityShadow(ResourceLocation)` y el orden de vértices que espera.
- Dibujar con un tipo de entidad fuera del pase de entidades puede comportarse distinto con shaders (Iris, Oculus). No se probó.

Límites del diseño:
- En escaleras la altura es la del techo más alto del bloque (no se mira la posición dentro del bloque).
- Muy cerca de paredes las patas pueden verse recogidas bajo el cuerpo: no tienen donde apoyar.
- Con un cambio brusco de suelo (caída de un borde) los pies pueden "teletransportarse" un instante al re-apoyarse.
- A distancia, el muestreo sin suavizado de texturas chicas puede parpadear.
- La luz con shaders: el brillo máximo de los ojos (pendiente) puede verse exagerado.

---

## 9. Cómo reutilizar esto para otra entidad

**Se reutiliza casi tal cual:** `Noise`, `Angles`, `GroundProbe`, `SpatialGrid`, `Matchers`, `SpeciesLoader` y el esquema JSON, `SpawnDirector` (la parte de dónde y cuándo), `Emitter`, el esquema de dos lotes y el culling del renderer.

**Se escribe de nuevo por entidad:**
1. **Anatomía** (`SpiderAnatomy` → una clase por especie): medidas relativas al largo del cuerpo.
2. **Cerebro:** los estados y sus transiciones. Para una criatura voladora cambia el movimiento (sin sonda de suelo, con altura propia); para una acuática, el suelo y los fluidos se invierten.
3. **Marcha:** `Gait` sirve para cualquier cantidad de patas si se generaliza el reposo y la regla de vecinas. Para vuelo no hace falta.
4. **Modelo:** el dibujo de cuerpo y extremidades.
5. **Arte:** hoja ortogonal por caras con IA, procesado con el mismo pipeline, atlas propio.

**Checklist para la siguiente entidad** (para el cuerpo 3D, el método completo con prompts está en la sección 11):
1. Investigar el comportamiento real y decidir qué entra y qué se descarta (por escrito).
2. Definir el JSON antes que el código.
3. Escribir las constantes con nombre y razón, en largos de cuerpo y no en bloques.
4. Pensar las velocidades en largos de cuerpo por segundo (una marcha a 20 Hz no sigue más de ~0.3 largos por tick).
5. Poner una red de seguridad al dibujar para todo lo que pueda estirarse o salirse de rango.
6. Probar primero con `summon` en varios biomas y contra paredes, bordes y agua.
7. Revisar qué datos llegan realmente al cliente antes de apoyarse en ellos.

---

## 10. Números que conviene recordar y por qué

| Valor | Para qué | Razón |
|---|---|---|
| `body_length` 0.22 | tamaño base | 0.15 se perdía a más de 10 bloques |
| `STEP_UP` 0.2 / `MAX_DROP` 1.2 | escalón y bajada del cuerpo | proporcional al cuerpo; una losa sería trepar una pared |
| 36 bloques / 65° | ocultamiento en la aparición | más lejos no se distingue; fuera del cono no se ve |
| `PREDICT_TICKS` 30 | predicción del jugador | 1.5 s hacia adelante |
| `STILL_BOOST_MAX` 3 | aparición con jugador quieto | triplica a los 20 s |
| `STRIDE_FRACTION` 0.30 | inicio de paso | pie a 0.3 largos de su reposo |
| `FORCE_STEP_REACH` 0.90 / `TARGET_REACH` 0.85 | seguridad de patas | margen para que el cuerpo avance |
| `STEP_TICKS` 5.5 → 2.4 | duración del paso | menos de 2 ticks se ve a saltos a 20 Hz |
| frenado 0.7 vs aceleración 0.5 | ráfagas | frenar más fuerte que arrancar corta en seco |
| 10 / 24 bloques | niveles de detalle | patas completas hasta donde se aprecian |
| `OFF_SITE_WEIGHT` 0.4 | variedades fuera de su sitio | aparecen, pero menos |
| tinte ±12 % / ±7 % | variación entre individuos | se distinguen vecinas de la misma variedad |
| 0.0012 por bloque | grosor mínimo de pata | ≈2 px a 1080p y FOV 70 |

---

## 11. Receta para una criatura nueva con el método 3D torneado

Esta sección está escrita para que una IA (o una persona) que no vio la conversación pueda repetir el método con otro bicho. Se lee de arriba abajo. Las secciones 5.6b (dibujo) y 6 (arte) explican el porqué; acá está el cómo, en orden, con los formatos.

### 11.1 Reparto de trabajo
- **El asistente** escribe los prompts de imagen, los scripts de Python que procesan y hornean, y el código Java. No puede compilar ni ejecutar el juego: todo lo que entrega es "no probado".
- **La persona** pasa los prompts a una IA de imágenes, devuelve las hojas generadas y prueba en el juego.
- Cada entrega es un zip con el número de versión en `build.gradle` y en `mods.toml`.

### 11.2 Pasos, en orden
1. **Dividir el cuerpo en partes rígidas** con un pivote cada una. Araña: cefalotórax y abdomen. Un insecto de tres partes: cabeza, tórax, abdomen. Cada parte es un cuerpo de revolución (anillos de 8 lados). Patas, antenas y palpos son cintas con cinemática inversa de dos huesos; las alas son planos de doble cara con recorte de alfa.
2. **Elegir proporciones** en largos de cuerpo (S) y escribirlas en una clase de anatomía (`SpiderAnatomy` es el modelo): largo de cada parte, pivotes sobre el eje, posición de las caderas, reposo de cada pie, largos de los dos huesos de la pata.
3. **Generar las hojas de vistas con IA** (sección 11.3). Una hoja por parte.
4. **Procesar** cada vista (sección 11.4): fondo, recorte, escala común, reducción, grises.
5. **Sacar el perfil de anillos** de las siluetas (11.5) y generar las constantes de Java con el script.
6. **Hornear la piel desplegada** de cada parte (11.6) y armar el atlas. Entregar también una plantilla rotulada para repintar a mano.
7. **Escribir el código** (11.7): anatomía, cerebro, marcha, modelo.
8. **Probar** con `summon` en varios biomas, contra paredes, bordes y agua, y volver con capturas.

### 11.3 Prompts para la IA de imágenes
**Convenciones de orientación (fijas, valen para todas las partes):**
- Vista de **arriba**: el frente apunta hacia ARRIBA de la imagen, perfectamente simétrica izquierda/derecha.
- Vista **lateral**: el frente apunta hacia la DERECHA.
- Vista **frontal** o **trasera**: se ve la cara de esa punta.
- Todas a la misma escala, alineadas a los ejes, sin perspectiva, sin inclinación, sin rotación.
- Iluminación plana, sin sombras pintadas, sin brillo en el contorno.
- Píxeles duros, sin antialias, paleta plana de 8 a 10 colores, grises y marrones cálidos poco saturados (el color real se aplica al dibujar).
- Fondo magenta plano `#FF00FF`, con espacios amplios entre vistas.

**Plantilla de la hoja (una por parte).** Se escribe en inglés porque rinde mejor. Entre llaves, lo que cambia:

```
Pixel art orthographic turnaround sheet of {PART, e.g. "a wolf spider cephalothorax with small short chelicerae"}.
Three views in one row, same scale, all perfectly axis-aligned, no perspective, no tilt, no rotation:
(1) TOP view, perfectly left-right symmetrical, {SHAPE, e.g. "longer than wide, narrowing toward the front, pale central band and dark bands at the sides"}, front end pointing UP in the image;
(2) SIDE view, front end pointing RIGHT;
(3) {FRONT or REAR} view {WHAT MUST BE VISIBLE, e.g. "showing the eyes and small chelicerae" / "with the small spinnerets"}.
{FEATURES that must match in every view, e.g. "Eyes: four large in a trapezoid on top (the two middle ones biggest and facing forward) plus a row of four small ones below, same layout in every view." / "Pale central stripe along the middle and paired light spots toward the rear."}
Flat even lighting: no baked shadows, only one tiny highlight dot per eye. Short fur texture like the reference.
Neutral warm grays and browns, low saturation. Hard pixel edges, no anti-aliasing, flat palette of 8 to 10 colors.
Solid flat magenta (#FF00FF) background, wide gaps between views.
Use the attached image only as style reference (palette, fur, pixel size), not for the pose.
```

**Plantilla para regenerar una sola vista** (cuando la IA se equivoca de lado, como pasó con el lateral del abdomen):

```
Single pixel art orthographic {VIEW} view of {PART}, perfectly axis-aligned, no perspective, no tilt.
The {REAR END, e.g. "spinnerets"} points LEFT and the {FRONT END, e.g. "side that attaches to the cephalothorax"} points RIGHT.
{WHERE THE MARKINGS GO relative to those ends, e.g. "Dark mottled flank with the paired pale spots near the REAR (left) and a lighter lower edge. No central stripe visible from the side."}
Match palette, fur texture, pixel size and scale of the attached reference exactly.
Flat even lighting, no baked shadows. Hard pixel edges, no anti-aliasing, flat palette of 8 to 10 colors.
Solid flat magenta (#FF00FF) background. 512x512.
```
Se sube la hoja anterior como referencia.

**Cómo se trabaja:**
- Las dos o tres hojas (una por parte) se generan en la misma sesión para que compartan paleta y estilo.
- La primera imagen de referencia de estilo puede ser una foto o un dibujo del bicho real; sirve solo para paleta, textura y tamaño de píxel.
- Se revisa antes de aceptar: hacia dónde mira el frente en cada vista, simetría de la vista de arriba, que las marcas coincidan entre vistas y que las escalas sean parecidas. Lo que no sirve se regenera solo (plantilla de una vista). Plan B si la hoja sale desordenada: una vista por imagen, usando la primera como referencia de las siguientes.
- Nombres de archivo recomendados: `<criatura>_<parte>_<vista>.png`.
- **Qué NO funciona:** pedir "vista 3/4" o "con volumen": sale en diagonal y ya iluminada, y no se puede desrotar.

### 11.4 Procesar cada vista (Python con PIL y numpy)
1. **Quitar el fondo magenta:** un píxel es fondo si `R > 150 y B > 150 y G < 110 y (R-G) > 100 y (B-G) > 100`. Erosionar la máscara con un filtro mínimo de 3×3 para comer el halo rosado del borde.
2. **Separar las vistas de la hoja** por proyección de columnas: tramos de columnas con algún píxel opaco, descartando los de menos de 40 px de ancho.
3. **Recortar** a la caja contenedora de cada vista.
4. **Orientar:** la vista de arriba debe tener el frente hacia arriba (si salió al revés, rotar 180°); la lateral, el frente a la derecha.
5. **Escala común:** elegir una vista de referencia (en la araña, el abdomen visto de arriba) y fijar su largo en un número de texels (48). Todo el resto sale de ahí con el mismo factor, y las vistas laterales se igualan en largo a su vista de arriba, porque la IA no respeta la escala entre vistas.
6. **Reducir** con promedio **premultiplicado por alfa** (el color de los bordes no se contamina con el fondo) y **umbral de alfa 0.5**.
7. **Pasar a grises:** luminancia `0.299 R + 0.587 G + 0.114 B`, estirar entre los percentiles 2 y 98 y llevarla al rango 38–255; **cuantizar a 8 niveles** con k-means de una dimensión (centros iniciales en los percentiles 4 a 96, 12 iteraciones) y fijar el nivel más claro en 255. El color de cada variedad se aplica multiplicando al dibujar, así una sola textura sirve para todas.
8. Guardar cada vista como PNG con alfa. Las vistas frontal y trasera se guardan aparte para las tapas.

### 11.5 Perfil de anillos desde las siluetas
Cada parte se compone de `RINGS = 5` anillos de `SECTORS = 8` lados, a las fracciones `t = [0.03, 0.22, 0.50, 0.78, 0.97]` del largo medidas desde el frente (más densos hacia las puntas, donde la curvatura es mayor; no se usa 0 ni 1 para que el anillo no quede de ancho cero).

Con `L` = largo de la parte en S, `Lpx` = su largo en texels en la vista de arriba, `px = L / Lpx`:
- **Ancho del anillo:** en la fila `round(t * (Lpx-1))` de la vista de arriba, `half_width = (máximo - mínimo + 1) / 2 * px` de las columnas opacas.
- **Alto del anillo:** el eje pasa por el centro vertical de la caja contenedora de la vista lateral (`mid`). En la columna `round((1-t) * (Lpx-1))` (el frente está a la derecha) se miden `up = mid - fila_superior` y `down = fila_inferior + 1 - mid`, ambos multiplicados por `px`.
- **Posición:** `along = (0.5 - t) * L`, relativa al centro de la parte (positivo hacia adelante).
- El script imprime los cuatro arreglos por parte (`*_RING_ALONG`, `*_RING_WIDTH`, `*_RING_UP`, `*_RING_DOWN`) ya formateados como constantes de Java y se pegan en la clase de anatomía. No se escriben a mano.

Vértice del sector `k` en un anillo (coordenadas: adelante, arriba, derecha): `ángulo = k * 45°` medido desde arriba hacia la derecha; `derecha = width * sen(ángulo)`; `arriba = (up si cos >= 0, si no down) * cos(ángulo)`. Con 8 lados hay vértices exactamente sobre los ejes, así que de arriba y de costado la silueta es el perfil.

### 11.6 Hornear la piel desplegada
La piel de una parte es una imagen de `SECTORS * 14` por `(RINGS-1) * 12` texels: 8 columnas (sectores, empezando por arriba a la derecha y siguiendo hacia abajo) por 4 filas (tramos, del frente hacia atrás). Cada celda es una cara de la malla.

Para cada texel (u, v):
1. Sector `k = u // 14`, tramo `j = v // 12`, fracciones `s` y `tt` dentro de la celda (al centro del texel).
2. Los cuatro vértices de la cara son `A=(anillo j, sector k)`, `B=(j, k+1)`, `C=(j+1, k+1)`, `D=(j+1, k)`. El punto 3D es la interpolación bilineal `P = (1-tt)*((1-s)*A + s*B) + tt*((1-s)*D + s*C)`.
3. Qué vista usar según el sector: `k` en {0, 7} (facetas de arriba) usan la vista de arriba; `k` en {1, 2, 5, 6} (costados) usan la lateral; `k` en {3, 4} (vientre, sin vista propia) un tono liso de pelaje con algo de ruido.
4. Muestreo: en la vista de arriba, `columna = z/px + ancho/2` y `fila = (L/2 - adelante)/px`; en la lateral, `columna = adelante/px + largo/2` y `fila = mid - arriba/px` (todo recortado al borde de la imagen). Como se hornea punto por punto, no hace falta resolver espejados ni orientaciones: el costado izquierdo y el derecho salen de la misma lectura.
5. Antes de muestrear, **rellenar los píxeles transparentes** de cada vista con el color del vecino opaco más cercano (promedio de los 8 vecinos, repetido hasta cerrar); así los puntos del borde de la malla no caen en agujeros.

**Tapas:** el frente de la primera parte y la cola de la última se cierran con un abanico de 8 triángulos desde el centro del anillo; sus UV se calculan por vértice proyectando el vértice sobre la vista frontal o trasera (visto de frente, la derecha del animal queda a la izquierda de la imagen; visto de atrás, a la derecha). La vista se achica a mano al tamaño de su celda.

**Atlas (256×256) de la araña:** piel del cefalotórax en (0,0), piel del abdomen en (0,52), tapas en (0,104) y (32,104), pata superior (0,164) 20×4, pata inferior (0,170) 20×3, palpo (0,176) 10×3. Se acompaña de una plantilla rotulada (cuadrícula de sectores y tramos con el nombre de cada columna) para que se pueda repintar a mano.

### 11.7 Código del cuerpo (lo que se copia al otro bicho)
- **Anatomía:** las constantes de la sección 11.5 más largos, pivotes y patas, en una clase por especie.
- **Marco del cuerpo:** `adelante`, `arriba` y `derecha = adelante × arriba`, **sin usar el eje vertical del mundo**, para que el mismo modelo sirva en el suelo, en una pared o en un techo. Cada parte articulada tiene su marco: giro (yaw) alrededor del "arriba" del cuerpo y después cabeceo (pitch) alrededor de la "derecha" resultante: `F1 = F cos(yaw) + R sen(yaw)`, `R1 = R cos(yaw) - F sen(yaw)`, `F2 = F1 cos(pitch) + U sen(pitch)`, `U2 = U cos(pitch) - F1 sen(pitch)`. En una parte que cuelga hacia atrás (el abdomen) el eje "adelante" apunta al pedicelo: para subirla hay que **invertir el signo del cabeceo**.
- **Pivotes:** el cefalotórax pivota en su extremo trasero y crece hacia adelante; el abdomen pivota en su extremo delantero y cuelga hacia atrás. Centro de la parte = pivote ± eje * (largo/2).
- **Orden de vértices de una cara:** `(j,k) → (j,k+1) → (j+1,k+1) → (j+1,k)`; las esquinas de UV del rectángulo de la celda son `(u0,v0), (u1,v0), (u1,v1), (u0,v1)`.
- **Solo caras visibles:** normal = `(B-A) × (D-A)`; se invierte si no apunta hacia afuera (comparando con el vector desde el eje hasta el centro de la cara) y se dibuja solo si apunta hacia la cámara (que está en el origen, porque todo se calcula relativo a la cámara).
- **Sombreado por cara:** `0.82 + 0.18 * (normal · arriba_del_cuerpo)` con piso en 0.6. Se mide contra el arriba del cuerpo, no contra el del mundo.
- **Cintas para extremidades:** cada segmento es un quad que gira sobre su propio eje para mirar a la cámara: `lado = dirección × hacia_la_cámara`, normalizado y multiplicado por el medio ancho. Con grosor mínimo en pantalla (`max(real, distancia * 0.0012)`, tope 2.5×).
- **Postura suavizada** (cabeza que mira hacia donde va a girar, abdomen que se queda atrás al girar, sube al acechar y baja al correr): se calcula por tick, con aproximación exponencial de 0.2, y se interpola al dibujar.
- **Tres niveles de detalle:** completo (dos huesos más apéndices), simple (un hueso), solo cuerpo.

### 11.8 Adaptación a otros bichos
- **Insecto de seis patas** (escarabajo, mosca, hormiga): cabeza, tórax y abdomen como tres partes; el tórax lleva las caderas. La marcha es la misma (pies anclados y regla de vecinas); con seis patas el alternado que sale es el trípode. Las alas y los élitros: planos de doble cara con recorte de alfa articulados en un pivote del tórax; los élitros también pueden ser una parte torneada.
- **Mariposa o libélula:** cuerpo fino torneado (pocas partes) y alas como planos; la marcha casi no se usa y el movimiento principal es el de las alas.
- **Algo sin patas** (gusano, caracol): una sola parte torneada con anillos más densos y un perfil que se deforma en el tiempo; la marcha se reemplaza por una onda sobre los radios.
- Lo que no cambia: el marco del cuerpo sin eje vertical del mundo, el perfil sacado de las siluetas, la piel horneada, la normal discreta si va a trepar, y el formato de los prompts.

---

## 12. Estado y pendientes

- Línea principal: v0.1.4. Variante de prueba: v0.1.4-3d-test (mismo mod id, no se pueden instalar las dos a la vez).
- Todavía no se pasa a la v0.2.0: el sector arañas se termina dentro de la 0.1.x.
- Pendiente de arte: texturas propias, sonidos propios, nombres finales de archivos, licencia.
- Próximo: madriguera cosmética, ojos brillantes, menú por entidad (tecla K), presas reales cuando existan los insectos.
- Idea a evaluar, no implementada: filtro de resaltado activable en el menú de configuración.
