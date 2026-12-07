package com.tinywildlife.render;

/**
 * Zonas del atlas del grillo (256x256), en texels. El reparto sale de tools/cricket/grillo_atlas.py: si cambia alla, cambia aca.
 * Las pieles usan el mismo esquema que las de arana (8 sectores de 14 texels por 4 tramos de 12); el torax no lleva tapas.
 * Antena y cerco son tiras (placeholder) partidas en tramos iguales: cada tramo lleva su cuarto o su mitad de la tira.
 */
final class CricketAtlasRects {
    static final AtlasRects.Skin HEAD = AtlasRects.Skin.of(0, 0);
    static final AtlasRects.Skin THORAX = AtlasRects.Skin.of(0, 52);
    static final AtlasRects.Skin ABDOMEN = AtlasRects.Skin.of(0, 104);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(116, 0, 28, 28);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(116, 30, 28, 28);
    /** Ojo compuesto (facetas en gris; el color oscuro lo pone Emitter.setEyeColor). */
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(148, 0, 16, 16);
    /** Disco blanco de 8 x 8 (alfa 0 fuera del circulo): el punto de brillo de los ojos. */
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(166, 0, 8, 8);
    /** Elitro izquierdo: raiz a la izquierda, sutura (borde interior) arriba. El derecho usa el espejo vertical. Opaco, con alfa. */
    static final AtlasRects.Rect ELYTRON = AtlasRects.Rect.of(116, 62, 84, 18);
    /** Flanco del elitro: raiz a la izquierda, borde dorsal arriba. */
    static final AtlasRects.Rect ELYTRON_FLANK = AtlasRects.Rect.of(116, 82, 84, 8);
    /** Antena (placeholder): 32 anillos en 64 texels, en cuatro tramos de 16. */
    static final AtlasRects.Rect[] ANTENNA = {
            AtlasRects.Rect.of(116, 94, 16, 2), AtlasRects.Rect.of(132, 94, 16, 2),
            AtlasRects.Rect.of(148, 94, 16, 2), AtlasRects.Rect.of(164, 94, 16, 2)};
    /** Cerco (placeholder): tira conica de 32 texels, en dos tramos de 16. */
    static final AtlasRects.Rect[] CERCUS = {AtlasRects.Rect.of(116, 98, 16, 3), AtlasRects.Rect.of(132, 98, 16, 3)};
    // Patas: raiz a la izquierda, con alfa. Trasera en tres piezas; media y delantera, femur y pieza inferior (tibia y tarso).
    static final AtlasRects.Rect HIND_FEMUR = AtlasRects.Rect.of(0, 158, 48, 12);
    static final AtlasRects.Rect HIND_TIBIA = AtlasRects.Rect.of(0, 172, 46, 11);
    static final AtlasRects.Rect HIND_TARSUS = AtlasRects.Rect.of(0, 185, 22, 5);
    static final AtlasRects.Rect MID_FEMUR = AtlasRects.Rect.of(52, 158, 26, 7);
    static final AtlasRects.Rect MID_LOWER = AtlasRects.Rect.of(52, 167, 38, 7);
    static final AtlasRects.Rect FRONT_FEMUR = AtlasRects.Rect.of(52, 176, 26, 8);
    static final AtlasRects.Rect FRONT_LOWER = AtlasRects.Rect.of(52, 186, 38, 8);
    static final AtlasRects.Rect[] UPPER = {FRONT_FEMUR, MID_FEMUR, HIND_FEMUR};
    static final AtlasRects.Rect[] LOWER = {FRONT_LOWER, MID_LOWER, HIND_TIBIA};

    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private CricketAtlasRects() {
    }
}
