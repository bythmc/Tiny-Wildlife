package com.tinywildlife.render;

/**
 * Zonas del atlas de la mosca (256x256), en texels. El reparto sale de tools/fly/mosca_atlas.py: si cambia alla, cambia aca.
 * Las pieles usan el mismo esquema que las de arana (8 sectores de 14 texels por 4 tramos de 12); el torax no lleva tapas.
 */
final class FlyAtlasRects {
    static final AtlasRects.Skin HEAD = AtlasRects.Skin.of(0, 0);
    static final AtlasRects.Skin THORAX = AtlasRects.Skin.of(0, 52);
    static final AtlasRects.Skin ABDOMEN = AtlasRects.Skin.of(0, 104);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(116, 0, 32, 24);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(116, 28, 28, 30);
    /** Raiz a la izquierda y borde de ataque arriba; la membrana va en el alfa. */
    static final AtlasRects.Rect WING = AtlasRects.Rect.of(116, 62, 112, 40);
    /** Borron del ala batiendo (vuelo lejano): raiz a la izquierda, translucido. */
    static final AtlasRects.Rect WING_BLUR = AtlasRects.Rect.of(116, 106, 32, 16);
    /** Ojo compuesto (facetas en gris; el color rojo lo pone Emitter.setEyeColor). */
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(152, 0, 16, 16);
    /** Abdomen de tablero (variedades con abdomen_pattern checker): misma piel que ABDOMEN, con otro estampado. */
    static final AtlasRects.Skin ABDOMEN_CHECK = AtlasRects.Skin.of(0, 172);
    /** Disco blanco de 8 x 8 (alfa 0 fuera del circulo): el punto de brillo de los ojos. */
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(170, 0, 8, 8);
    static final AtlasRects.Rect LEG_UPPER = AtlasRects.Rect.of(0, 160, 20, 4);
    static final AtlasRects.Rect LEG_LOWER = AtlasRects.Rect.of(0, 166, 20, 3);

    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private FlyAtlasRects() {
    }
}
