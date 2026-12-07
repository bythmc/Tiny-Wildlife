# CONTEXTO_TINYWILDLIFE
Mod cliente Forge 1.20.1, id `tinywildlife`. Leer ESTE archivo primero. Objetivo: gastar los mínimos tokens al analizar el zip y tener a mano las herramientas para crear insectos nuevos.

## REGLAS DEL ZIP (obligatorias)
1. Entra SOLO lo que el mod o una herramienta necesita para compilar, correr o regenerar. Si no, afuera.
2. Prohibido (basura: todo lo que no ayude a próximas versiones): `build/`, `.gradle/`, `.tools/`, `build.log`, `errores.txt`, `*.jar`, `*.class`, `*.bak`, `*.tmp`, `.DS_Store`, `Thumbs.db`, copias o versiones viejas, zips anidados, capturas, logs. Permitido: `__pycache__/` y `*.pyc` dentro de `tools/` (aceleran trabajos futuros). Criterio: si un archivo no ayuda a la próxima versión, afuera.
3. Imágenes: solo dos tipos permitidos.
   - Recurso del mod: `src/main/resources/**` (texturas, sonidos).
   - Fuente de entrada de un script: lo que el script lee y no puede regenerar (hojas de arte, `*_base.png`).
   Prohibido: previas, `previa_*.png`, `vistas_*.png`, `plantilla_*.png`, `atlas_x3.png`, `anillos.json` y todo resultado que un script regenere. No se agregan imágenes "para ver".
4. Herramientas: `tools/` siempre completo (scripts + fuentes de entrada). Nunca quitar un script ni una fuente que un script lea.
5. Documentos nuevos: solo si no existe otro donde anotarlo (actualizar > crear). Formato IA: listas y tablas, frases cortas, sin prosa ni explicar lo obvio, sin repetir lo ya escrito en otro `.md`, rutas exactas, valores concretos.
6. Antes de entregar: listar el zip, verificar cada archivo contra estas reglas, informar tamaño final. Entregar el mínimo (si solo cambió algo, zip con lo nuevo/modificado y versión siguiente en `build.gradle` y `mods.toml`).
7. Mantener este archivo al día cuando cambie la estructura (≤ 1 línea por cambio).

## MAPA
| Ruta | Qué es | Leer cuando |
|---|---|---|
| `src/main/java/com/tinywildlife/` | código: `creature/` (cerebros, anatomías, `*Rings`), `render/` (modelos, `InsectRenderer`), `ecology/` (`SpeciesDef`, `SpeciesLoader`), `population/` (`SpawnDirector`), `client/`, `config/`, `command/`, `web/` | tocar comportamiento o dibujo |
| `src/main/resources/assets/tinywildlife/wildlife_species/*.json` | una especie = un JSON (comportamiento, spawn, actividad, variedades, tintes) | agregar o ajustar especie |
| `.../textures/entity/`, `.../sounds/`, `sounds.json`, `lang/` | recursos del mod | agregar textura/sonido/nombre |
| `tools/<especie>/` | pipeline de arte (Python) | crear o rehacer arte |
| `tools/<especie>_sonido/` | síntesis de `.ogg` | crear o rehacer sonidos |
| `PENDIENTES.md` | pendientes y cambios por versión (grande: leer solo la sección necesaria) | revisar estado |
| `PENDIENTES_SALTAMONTES.md`, `PENDIENTES_GRILLO.md`, `PRUEBAS_MOSCA.md`, `PENDIENTES_<ID>.md`, `SIMULACION_<ID>.md` | notas por especie | trabajar esa especie |
| `CONTEXTO_GRILLO.md` (raíz) | reglas y diseño del grillo | trabajar hoppers |
| `build.bat` / `build.ps1` / `build.gradle` | compilar (Windows; descarga JDK 17 y Gradle) | compilar |

## ESPECIES
| id | behavior | anatomy | tools |
|---|---|---|---|
| `fly` | flyer | fly | `tools/fly/`, `tools/fly_sonido/` |
| `wolf_spider` | stalker | wolf_spider | - |
| `sand_spider` | ambusher | sand_spider | `tools/sand_spider/` |
| `cave_weaver` | dangler | cave_weaver | - |
| `cricket` | hopper | cricket | `tools/cricket/`, `tools/cricket_sonido/` |
| `grasshopper` | hopper | grasshopper | `tools/grasshopper/`, `tools/grasshopper_sonido/` |
| `cave_cricket` | hopper | cave_cricket | `tools/cricket/cueva_colores.py` |
| `butterfly` | butterfly | butterfly | `tools/butterfly/arte.py` (alas a color, `ButterflyAtlasRects` generado) |
| `moth` | moth | moth | `tools/moth/arte.py` (reusa el de butterfly; vuela con `ButterflyState` + `MothState`) |
| `bumblebee` | bumblebee | bumblebee | `tools/bumblebee/arte.py` (atlas 128 por codigo; vuela con `ButterflyState` + `BumblebeeState`; sonido `BumbleSounds`) |
| `dragonfly` | dragonfly | dragonfly | `tools/dragonfly/arte.py` (atlas 256 por codigo; vuelo propio `flyTo` sobre `ButterflyState` + `DragonflyState`; `PhantomPrey`/`PreyTarget`, `WaterRipple`; sonido `DragonflySounds`) |
| `damselfly` | damselfly | damselfly | `tools/damselfly/arte.py` (atlas 256 por codigo; copia de la libelula: `DamselflyBrain`/`DamselflyState`/`DamselflyModel`; aparece con `DragonflySpawner`; sin sonido) |
| `firefly` | firefly | firefly | `tools/firefly/arte.py` (atlas 128 por codigo; sin bloque butterfly: `FireflyBrain`/`FireflyState`/`FireflyModel`/`FireflySpawner`, `PhaseField` de sincronia; halo aditivo en 4.o lote de `InsectRenderer` con `RenderType.eyes`; sin sonido ni sombra) |

Versión actual: 0.1.66-luciernaga (luciérnaga; damisela; libélula; abejorro F1-F4; notas en `PENDIENTES_<ID>.md`, `SIMULACION_<ID>.md`). Variedad con `activity` propia: opcional en `varieties[]`. `FlowerClaims` (flores tomadas, global) y `PollenPuff` (particulas) en `creature/`, listos para compartir. `PreyTarget` (presa abstracta) y `WaterRipple` (ondas, anillo de 32) en `creature/`, para damisela. `Emitter.setLight` (linterna con luz maxima); `InsectModel.hasHalos/drawHalo` (lote aditivo, tope 64); config `glowScale` y `fireflyHalo`; comando `summon <especie> <variedad> [macho|hembra] [cantidad]` (`FireflyState.forceSex`). Compila contra Forge 47.3.0 (`build.ps1`; si la ruta es larga, compilar desde un junction corto); nada probado en juego.

## FLUJO PARA UN INSECTO NUEVO (modelo: saltamontes, el más reciente y completo)
Copiar el patrón de `grasshopper`; reusar lo común, no duplicarlo.
1. Arte: hojas en `tools/<id>/hojas/`; copiar y adaptar `tools/grasshopper/saltamontes_construir.py` → escribe `textures/entity/<id>.png`, `<id>_shadow.png` y `creature/<Id>Rings.java` (constantes de anillos). Las posiciones del atlas del script = las de `<Id>AtlasRects`.
2. Modelo: `creature/<Id>Anatomy.java`, `render/<Id>AtlasRects.java`, `render/<Id>Model.java` (adaptar `GrasshopperModel`/`CricketModel`); registrar en `Anatomies` y `ClientHooks`; `InsectRenderer` filtra por anatomía.
3. Especie: `wildlife_species/<id>.json` (copiar `grasshopper.json`: `behavior`, `anatomy`, `body_length`, `grounds`, `spawn`, `activity`, `pace`, `hopper.*`, `hopper.sounds`).
4. Sonido: adaptar `tools/grasshopper_sonido/sintetizar.py` → `sounds/<id>/*.ogg`; declarar eventos en `sounds.json` (y en `CricketSounds` si es hopper).
5. Textos: `lang/en_us.json` y `lang/es_ar.json`.
6. Versión: subir en `build.gradle` y `mods.toml`; anotar en `PENDIENTES_<ID>.md` (≤ 12 líneas: hecho / probar / puede fallar / no probado).
Comando de arte: `python3 -I tools/<id>/<script>.py [--hojas RUTA]`. Sonido: `python3 tools/<id>_sonido/sintetizar.py`. Dependencias Python: numpy, Pillow.

## ARTE CON IA: MÉTODO (cuerpo torneado)
Registro completo: `REGISTRO_ARANA_LOBO.md` (en este zip, ~48 KB; leer solo la sección que el plan cite). Anillos y piel horneada ya los hacen `tools/sand_spider/` y `tools/fly/`.
**Convenciones de orientación (fijas)**
- Arriba: frente ↑, simétrica izq/der. Lateral: frente →. Frontal/trasera: cara de esa punta.
- Misma escala, ejes alineados, sin perspectiva/inclinación/rotación. Luz plana, sin sombras pintadas.
- Píxeles duros, sin antialias, 8-10 colores, grises/marrones poco saturados (el color real va por tinte al dibujar).
- Fondo magenta `#FF00FF`, huecos amplios entre vistas. Una hoja por parte, todas en la misma sesión.
- NO pedir "vista 3/4" ni "con volumen": sale en diagonal e iluminada, no se puede desrotar.
- Referencia subida = solo estilo (paleta, pelo, tamaño de píxel), no pose.
**Prompt de hoja (inglés; una por parte)**
```
Pixel art orthographic turnaround sheet of {PART}.
Three views in one row, same scale, axis-aligned, no perspective/tilt/rotation:
(1) TOP view, left-right symmetrical, {SHAPE}, front end pointing UP;
(2) SIDE view, front end pointing RIGHT;
(3) {FRONT|REAR} view {WHAT MUST SHOW}.
{FEATURES that match in every view}
Flat even lighting, no baked shadows. Short fur texture like the reference.
Neutral warm grays/browns, low saturation. Hard pixel edges, no anti-aliasing, 8-10 flat colors.
Solid flat magenta (#FF00FF) background, wide gaps between views.
Use the attached image only as style reference (palette, fur, pixel size), not for the pose.
```
**Prompt de una vista (la IA suele errar el lado)**
```
Single pixel art orthographic {VIEW} view of {PART}, axis-aligned, no perspective/tilt.
The {REAR END} points LEFT and the {FRONT END} points RIGHT.
{MARKINGS relative to those ends}
Match palette, fur, pixel size and scale of the attached reference exactly.
Flat even lighting, no baked shadows. Hard pixel edges, no anti-aliasing, 8-10 flat colors.
Solid flat magenta (#FF00FF) background. 512x512.
```
- Plan B si la hoja sale desordenada: una vista por imagen, la primera como referencia de las demás.
- Revisar antes de aceptar: lado del frente, simetría, marcas iguales entre vistas, escalas parecidas.
- Archivos: `<criatura>_<parte>_<vista>.png`.
**Umbrales de procesado (Python, PIL+numpy)**
| Paso | Valor |
|---|---|
| Fondo | R>150, B>150, G<110, (R-G)>100, (B-G)>100; erosión mínimo 3×3 (come halo rosado) |
| Separar vistas | proyección de columnas; descartar tramos < 40 px |
| Orientar | arriba con frente ↑ (rotar 180° si salió al revés); lateral frente → |
| Escala común | abdomen de arriba = 48 texels de largo; el resto, mismo factor; laterales igualados al largo de su vista de arriba |
| Reducir | promedio premultiplicado por alfa; umbral alfa 0.5 |
| Grises | lum 0.299/0.587/0.114; percentiles 2-98 → rango 38-255; k-means 1D a 8 niveles (centros p4-p96, 12 iter); nivel más claro = 255 |
**Adaptación por tipo**
- 6 patas: cabeza/tórax/abdomen; tórax lleva caderas; marcha = trípode (misma regla de vecinas).
- Alas/élitros: planos doble cara con recorte de alfa, pivote en tórax.
- Mariposa/libélula: cuerpo fino torneado + alas planas; casi sin marcha.
- Sin patas: una parte torneada, anillos más densos, onda sobre los radios.
- No cambia: marco del cuerpo sin eje vertical del mundo, perfil desde siluetas, piel horneada, prompts.
**Checklist de entidad nueva**
1. Investigar comportamiento real; escribir qué entra y qué no.
2. JSON antes que código.
3. Constantes con nombre y razón, en largos de cuerpo (no bloques).
4. Velocidades en largos de cuerpo/s: la marcha a 20 Hz no sigue > ~0.3 largos/tick.
5. Red de seguridad al dibujar en todo lo que se estire o salga de rango.
6. Probar con `summon` en varios biomas, paredes, bordes y agua.
7. Verificar qué datos llegan al cliente antes de usarlos.
**Números clave**
| Valor | Razón |
|---|---|
| `body_length` 0.22 | 0.15 se perdía a > 10 bloques |
| `STEP_UP` 0.2 / `MAX_DROP` 1.2 | ≈1.3 largos de cuerpo; una losa sería pared |
| `STEP_TICKS` 5.5 → 2.4 | < 2 ticks se ve a saltos |
| grosor mínimo pata 0.0012 × distancia (tope 2.5× real) | ≈2 px a 1080p, FOV 70 |
| LOD 10 / 24 bloques | patas 2 segmentos / 1 segmento / solo cuerpo |
| frenado 0.7 vs ganancia 0.5 | ráfagas terminan en seco |
| tinte ±12 % brillo, ±7 % canal | se distinguen vecinas |

## FUENTES DE ENTRADA (no son basura; no quitar)
- `tools/grasshopper/hojas/saltamontes_hoja.png`, `saltamontes_cabeza_arriba.png`: arte original del saltamontes.
- `tools/cricket/salida/cricket_base.png`: entrada de `grillo_colores.py` y `cueva_colores.py`.
- `tools/fly/hojas/` (`mosca_cabeza.png`, `mosca_torax.png`, `mosca_abdomen.png`, `mosca_ala.png`): arte original de la mosca; las lee `tools/fly/construir.py`.
- `tools/fly/` (scripts): pipeline de la mosca; reusa los módulos genéricos de `tools/sand_spider/` (hornear, geometria, previa, atlas).

## PROYECTO
- Mod solo de cliente. Forge 1.20.1 (47.3.0), ForgeGradle 6, mappings oficiales, Java 17. Sin mixins ni access transformers. Partículas/entidades solo de cliente (no entidades reales, por ahora). Solo animales pequeños.
- Menú ON/OFF por entidad (tecla K): **no existe todavía** (no hay `KeyMapping` ni pantalla; `/tinywildlife menu` tampoco). Hoy una especie se apaga con `disabledSpecies` en la config (`tinywildlife:<id>`). Comando: `/tinywildlife [summon|clear] [entity] [amount]`.
- Compilar: `build.bat`/`build.ps1` descargan JDK 17 y Gradle 8.1.1 en `.tools`, dejan el jar en `build\libs`; si falla, escriben `errores.txt`. (`.tools`, `build\`, `errores.txt`, `build.log` NO van al zip.)
- Ideas futuras (no decididas): lagartija, rata, murciélago, colibrí, rana, mosquito, mariposa, luciérnaga, libélula, lombriz, cigarra, cangrejo, caracol, ciempiés, escorpión, hada, wisp. Evaluar: ecosistema reactivo (flores/polinizadores, agua/anfibios, luces/polillas), personalidad por individuo, bandadas, colores por bioma, shaders (el halo usa brillo máximo).
- A mejorar: dibujado por lotes y LOD por distancia; datos externos (especies, biomas, horarios); vecinos con estructura espacial.
- Pendiente de assets: texturas y sonidos propios, nombres finales, licencia.

## LECCIONES TÉCNICAS (errores ya cometidos)
- Atlas de partículas: pedirlo al `TextureManager` (no `getTextureAtlas`); sprites sin prefijo `particle/`.
- Quads de doble cara; si no, un ala en espejo desaparece.
- `Mth.sin/cos` reciben float (castear double).
- Un comando abre pantallas con `mc.tell(...)` (el chat se cierra después). Comandos de cliente: `RegisterClientCommandsEvent`.
- Arañas: forma de colisión real del bloque, caer si pierden soporte, evitar agua.
- Aparición: topes locales; ritmo crece si el jugador está quieto; predicción de movimiento; no aparecer a la vista (> 36 bloques, fuera de 65°, o tapado).
- Imágenes de IA: ver ARTE CON IA: MÉTODO.
- Cliente: `Heightmap.Types.MOTION_BLOCKING_NO_LEAVES` no llega al cliente (getHeight da el piso del mundo); usar `MOTION_BLOCKING`.
- Nieve fina: la colisión es más baja que lo dibujado; usar altura visible (capas × 0.125) o la entidad queda enterrada.
- Planos cruzados = cuerpo en "T" a 45°; cajas = ladrillo oscuro. Usar cuerpo torneado con perfil de siluetas.
- Filtrar variedades por bioma/suelo empobrece: ponderar (fuera de sitio ×0.4), no excluir.
- Patas estiradas al correr: velocidad > ~0.3 largos/tick; bajar velocidad y forzar paso al 90 % del alcance.
- Subir `STEP_UP` no hace trepar: el suelo asumido como y=f(x,z) está en cada capa (ver registro completo).
- `mkdir -p a/{b,c}` en `sh` no expande llaves: crear carpetas una por una.

## FALTANTES CONOCIDOS (no están en el zip; no inventarlos)
- `tools/cricket/hojas/` (citada también como `hojas_grillo/` en `CONTEXTO_GRILLO.md`): `grillo_construir.py` no corre sin ellas; el grillo se rehace desde `cricket_base.png`.
- Si se agregan, van en `tools/` bajo la regla 3 de imágenes.
