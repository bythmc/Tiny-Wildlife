## Luciérnaga (id `firefly`, 0.1.66-luciernaga, LUCIERNAGA_PROMPTS F1 a F4): compila, NO PROBADA en juego

### Hecho
- **F1 arte:** `tools/firefly/arte.py`, sin IA. Genera:
  - `firefly.png` (128×128);
  - `render/FireflyAtlasRects.java`;
  - plantilla y contacto en `tools/firefly/salida/`.
  - Las pieles son protórax, élitro, linterna crema y apagada, y cabeza. Además: abanico gris humo, halo 16×16 en 4 escalones de alfa, patas y antenas.
- **F2 cuerpo y halo:** `FireflyAnatomy` y `FireflyModel`.
  - Protórax con la cabeza debajo.
  - Élitros: 2 tapas de 4 caras × 2 tramos, que se levantan 0.45 rad y se abren en vuelo.
  - Linterna con luz máxima. Abanico del abejorro. Patas, antenas y hembra más ancha.
  - Halo en un lote aditivo aparte (`RenderType.eyes`), con tope de 64 por cuadro.
- **F3 conducta:** `FireflyBrain`, `FireflyState`, `FireflySpawner` y `firefly.json`.
  - Estados DRIFT, PERCH y DROP. El destello es una capa aparte.
  - Arco en J, atracción al enjambre y luz de bloque por gradiente.
  - Al amanecer o con lluvia se posan y se eliminan fuera de vista.
  - Comando `summon firefly <variedad> [macho|hembra] [cantidad]`.
- **F4:**
  - Diálogo con APPROACH y LAND_NEAR: una consulta a la grilla por destello y un rayo por respuesta.
  - Sincronía de la verde: Kuramoto por celda de 10 bl en `PhaseField`, con dos tablas fijas que se intercambian por tick.
- **Archivos comunes tocados:**
  - SpeciesDef (`Firefly` y sus registros), SpeciesLoader, Behavior, Brains, Anatomies, Creature.
  - Emitter (`setLight`); InsectModel (`hasHalos`, `prepareHalos`, `haloIntensity`, `drawHalo`); InsectRenderer (lote de halos, `forFireflies`).
  - ClientConfig (`glowScale`, `fireflyHalo`), ClientHooks, SpawnDirector, WildlifeCommand (sexo), lang.

### Decisiones (criterio de autonomía)
| Tema | Pedido | Hecho | Por qué |
|---|---|---|---|
| Ids de variedad | amarilla / verde / azul_bosque | `yellow`, `green`, `forest_blue` | nombres en inglés (regla común) |
| Base del cerebro | copiar la polilla | estado y cerebro propios, sin bloque `butterfly` | la polilla vive sobre ButterflyState (alas, flores, calor) y la luciernaga no usa nada de eso |
| Entrega F2 | movimiento y destello de prueba | no hace falta: F3 y F4 entran en la misma entrega | |
| Temperatura mínima | por variedad | la variedad elegida no sale si el bioma está más frío | filtro, no peso |
| De día no aparecen | actividad 0 de día | además, la aparición solo se intenta de 12300 a 23500 | la actividad se suaviza y a media tarde ya pasa de 0.5 |
| Lluvia | `rain` 0 | la lluvia baja la actividad a 0: se posan sin luz como al amanecer | un solo camino |
| Corriendo | alert 4 | `alert_radius` ×2 si el jugador corre (> 0.22 bl/tick) | el mismo umbral de la mariposa |
| Hembra asustada | sin dato | no cae: queda posada y no responde 100-240 ticks | las hembras no vuelan por si solas |
| Sexo forzado en la azul | sin hembras | `hembra` en la azul crea un macho | la tabla manda |
| Verde con sincronía | oscuridad 6-10 s y periodo 9-13 s | el macho verde dispara la rafaga con su fase; `dark_ms` solo corre si no sincroniza | dos relojes para lo mismo chocarían |
| `swarm_pull` "sin pasar de 10 bl" | atracción leve | peso = `swarm_pull` × distancia / `swarm_max` (completo a 10 bl) | así no se aleja más de eso; se puede leer al revés (atracción solo dentro de 10): anotado |
| Linterna apagada → encendida | mezcla de la textura apagada a la del color | por debajo de 0.05 la piel apagada con la luz del lugar; por encima la crema teñida (de marrón al color) con luz máxima | dos texturas no se mezclan en un quad; el salto queda en 0.05 |
| Brillo fijo de la azul | ±15 % | 0.85 × (1 ± 0.15 × ruido); subida 1.5-2.5 s y caída 2-3 s | con la envolvente de 80-150 ms el brillo fijo prendía de golpe |
| Halo de dos caras | quad hacia la cámara | se emiten las dos caras | `RenderType.eyes` descarta caras traseras; solo una pasa |
| Sombra | sin sombra | `drawShadow` vacío; el lote de sombras queda sin quads | pedido |
| Menú K | "Luciérnagas" | no existe menú K; `disabledSpecies` en la config sirve con `firefly` | igual que las demás especies |
| Raycast | uno por respuesta | también uno cada 20 ticks por luciérnaga en reposo (fuera de vista) | la regla "tapada" de la aparición; crea 2 objetos de Minecraft por rayo |

### Vuelo y luz (investigación y fuentes)
Las citas son de bibliografía conocida; no se volvieron a verificar en línea en esta sesión.
- **Élitros y alas:**
  - Como otros escarabajos, vuela con los élitros levantados y abiertos, y bate solo las alas traseras.
  - Las Lampyridae vuelan lento, cerca de la vegetación.
  - Fuente: Crowson 1981, "The Biology of the Coleoptera".
  - El abanico de desenfoque representa el batido de las alas traseras (sin animar el ala).
- **Arco en J (Photinus pyralis):**
  - El macho baja antes del destello y sube mientras destella, lo que dibuja una "J".
  - La hembra responde desde la vegetación tras un retardo fijo (~2 s a 25 °C).
  - Fuentes: Lloyd 1966, Misc. Publ. Mus. Zool. Univ. Michigan 130; Lewis & Cratsley 2008, Annu Rev Entomol 53:293-321.
- **Rafagas y sincronía:**
  - Photinus carolinus emite rafagas de 5-8 destellos y se sincroniza de forma intermitente en enjambres.
  - Pteroptyx (sudeste asiático) sincroniza de forma continua.
  - Modelos de osciladores acoplados: Buck 1988, Q Rev Biol 63:265-289; Ermentrout 1991, J Math Biol 29:571-585; Moiseff & Copeland 2010, Science 329:181; Sarfati et al. 2020, J R Soc Interface 17:20200179.
  - El color verde es artístico (pedido).
- **Brillo fijo ("blue ghost", Phausis reticulata):**
  - Los machos vuelan bajo, a menos de 1 m del suelo del bosque, con un brillo continuo de varios segundos.
  - Las hembras no vuelan (aquí directamente no hay).
  - Fuente: Lewis 2016, "Silent Sparks" (Princeton UP).
- **Luz artificial:**
  - La iluminación nocturna reduce la actividad de destello y el encuentro de pareja.
  - Fuentes: Firebaugh & Haynes 2016, Oecologia 182:1203-1211; Owens & Lewis 2018, Ecol Evol 8:11337-11358.
- **Caída de susto:** el apagado y la caída ante una amenaza son un recurso de juego del documento, no un dato publicado.

### Placeholders
- Texturas por código, para repintar.
- Nombres finales de archivos y licencia: pendientes.
- Ideas futuras (no hechas): gusano de luz (larva o hembra áptera que brilla en el suelo) y luciérnaga espectral (fantasía, última prioridad).

### Riesgos (para CP1)
- **`RenderType.eyes`:**
  - Se asumió aditivo (ONE, ONE), sin escritura de profundidad, que ignora la luz del mundo y se desvanece con la niebla.
  - No se probó en 1.20.1 ni con shaders (Oculus/Iris pueden tratarlo como emisivo o ignorarlo).
- Relleno de pantalla: 64 halos aditivos de 0.6 bl a 2-3 bl de la cámara pueden saturar el color. Tope de 0.6 bl cerca.
- `getBrightness(LightLayer.BLOCK, pos)` en el cliente: depende de que el motor de luz del cliente tenga la sección; en el borde de chunks recién cargados puede dar 0.
- Grupos desfasados en el borde entre celdas de 10 bl (cada celda tiene su campo). Si se ve feo: alternar el origen de la grilla.
- Sincronía muy rápida (R > 0.9 en ~8 s con 20): las ondas se ven poco. Se baja con `sync.coupling`.
- Linterna con luz máxima bajo un shader: puede verse plana o sin brillo.
- Salto visual de la linterna al cruzar 0.05 de intensidad (de la piel apagada a la crema teñida).
- El macho que aterriza busca el suelo bajo un punto a 0.3-0.8 bl de la hembra. Si ella está alta en hojas y abajo hay un hueco, se posa a la altura de ella: puede quedar flotando en el aire junto a la hoja.
- Hembra en pasto alto: queda en la punta de la forma del bloque (`getShape().max(Y)`), que en el pasto alto de dos bloques es la mitad de abajo.
