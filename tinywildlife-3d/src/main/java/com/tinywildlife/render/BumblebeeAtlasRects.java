package com.tinywildlife.render;

/**
 * Zonas del atlas del abejorro (128x128). GENERADO por tools/bumblebee/arte.py: no editar a mano, regenerar.
 * AtlasRects.Rect.of normaliza contra 256, asi que las coordenadas van en texels x2. Pieles a color final (cabeza y torax
 * comunes, abdomen por variedad); alas plegadas y abanico con la raiz en u1 y el borde de ataque en v0.
 */
final class BumblebeeAtlasRects {
    static final AtlasRects.Skin HEAD = skin(0, 0);
    static final AtlasRects.Skin THORAX = skin(68, 0);
    static final AtlasRects.Skin ABDOMEN_BLACK = skin(136, 0);
    static final AtlasRects.Skin ABDOMEN_RED_TAILED = skin(0, 36);
    static final AtlasRects.Rect WING_FORE = AtlasRects.Rect.of(0, 72, 48, 20);
    static final AtlasRects.Rect WING_HIND = AtlasRects.Rect.of(52, 72, 48, 20);
    static final AtlasRects.Rect FAN = AtlasRects.Rect.of(0, 96, 64, 32);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(68, 96, 16, 16);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(88, 96, 16, 16);
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(108, 96, 16, 16);
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(128, 96, 16, 16);
    static final AtlasRects.Rect POLLEN = AtlasRects.Rect.of(148, 96, 4, 4);
    static final AtlasRects.Rect ANTENNA = AtlasRects.Rect.of(128, 116, 24, 4);
    static final AtlasRects.Rect PROBOSCIS = AtlasRects.Rect.of(128, 124, 24, 2);
    static final AtlasRects.Rect LEG = AtlasRects.Rect.of(128, 130, 24, 4);

    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN_BLACK, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private BumblebeeAtlasRects() {
    }

    private static AtlasRects.Skin skin(int x, int y) {
        AtlasRects.Rect[][] cells = new AtlasRects.Rect[4][8];
        for (int j = 0; j < cells.length; j++) {
            for (int k = 0; k < cells[j].length; k++) {
                cells[j][k] = AtlasRects.Rect.of(x + k * 8, y + j * 8, 8, 8);
            }
        }
        return new AtlasRects.Skin(cells);
    }
}
