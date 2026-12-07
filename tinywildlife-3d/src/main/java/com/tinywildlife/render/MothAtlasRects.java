package com.tinywildlife.render;

/**
 * Zonas del atlas de la polilla (256x256), en texels. GENERADO por tools/moth/arte.py: no editar a mano, regenerar.
 * Igual que ButterflyAtlasRects: WING[columna][parte] (0 delantera dorsal, 1 trasera dorsal, 2 delantera ventral, 3 trasera
 * ventral), raiz en u1 y borde de ataque en v0. COLUMN_OF_VARIETY: columna de cada variedad del JSON (las gris_* comparten).
 */
final class MothAtlasRects {
    static final String[] VARIETIES = {"grey_sand", "grey_forest", "grey_taiga", "hawk", "tiger", "luna", "atlas"};
    static final int[] COLUMN_OF_VARIETY = {0, 0, 0, 1, 2, 3, 4};
    static final AtlasRects.Rect[][] WING = {
            {AtlasRects.Rect.of(13, 2, 33, 36), AtlasRects.Rect.of(17, 42, 29, 28), AtlasRects.Rect.of(13, 82, 33, 36), AtlasRects.Rect.of(17, 122, 29, 28)},
            {AtlasRects.Rect.of(56, 2, 38, 30), AtlasRects.Rect.of(69, 42, 25, 20), AtlasRects.Rect.of(56, 82, 38, 30), AtlasRects.Rect.of(69, 122, 25, 20)},
            {AtlasRects.Rect.of(103, 2, 39, 33), AtlasRects.Rect.of(115, 42, 27, 24), AtlasRects.Rect.of(103, 82, 39, 33), AtlasRects.Rect.of(115, 122, 27, 24)},
            {AtlasRects.Rect.of(157, 2, 33, 29), AtlasRects.Rect.of(163, 42, 27, 36), AtlasRects.Rect.of(157, 82, 33, 29), AtlasRects.Rect.of(163, 122, 27, 36)},
            {AtlasRects.Rect.of(205, 2, 33, 36), AtlasRects.Rect.of(213, 42, 25, 28), AtlasRects.Rect.of(205, 82, 33, 36), AtlasRects.Rect.of(213, 122, 25, 28)},
    };
    static final float[][] ROOT_V = {
            {0.534f, 0.207f},
            {0.469f, 0.287f},
            {0.405f, 0.306f},
            {0.482f, 0.158f},
            {0.394f, 0.283f},
    };
    static final float[][] ASPECT = {
            {1.091f, 0.966f},
            {0.789f, 0.800f},
            {0.846f, 0.889f},
            {0.879f, 1.333f},
            {1.091f, 1.120f},
    };
    static final AtlasRects.Skin HEAD = skin(0, 162);
    static final AtlasRects.Skin THORAX = skin(34, 162);
    static final AtlasRects.Skin ABDOMEN = skin(68, 162);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(102, 162, 8, 8);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(112, 162, 8, 8);
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(122, 162, 8, 8);
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(132, 162, 8, 8);
    static final AtlasRects.Rect ANTENNA = AtlasRects.Rect.of(0, 180, 16, 5);
    static final AtlasRects.Rect ANTENNA_MALE = AtlasRects.Rect.of(18, 180, 16, 7);
    static final AtlasRects.Rect PROBOSCIS = AtlasRects.Rect.of(36, 180, 16, 1);
    static final AtlasRects.Rect LEG = AtlasRects.Rect.of(54, 180, 12, 2);

    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private MothAtlasRects() {
    }

    private static AtlasRects.Skin skin(int x, int y) {
        AtlasRects.Rect[][] cells = new AtlasRects.Rect[4][8];
        for (int j = 0; j < cells.length; j++) {
            for (int k = 0; k < cells[j].length; k++) {
                cells[j][k] = AtlasRects.Rect.of(x + k * 4, y + j * 4, 4, 4);
            }
        }
        return new AtlasRects.Skin(cells);
    }
}
