package com.tinywildlife.render;

/**
 * Zonas del atlas de la damisela (256x256). GENERADO por tools/damselfly/arte.py: no editar a mano, regenerar.
 * Pieles a color final por variedad (cabeza, torax, abdomen de los eslabones 1 y 2, y punta del 3); un ala por variedad (las 4
 * son iguales) con la raiz en u1 y el borde de ataque en v0; onda de agua. Los ojos van en gris claro: el color lo pone el modelo.
 */
final class DamselflyAtlasRects {
    static final AtlasRects.Skin HEAD_CALOPTERYX = skin(0, 0);
    static final AtlasRects.Skin THORAX_CALOPTERYX = skin(34, 0);
    static final AtlasRects.Skin ABDOMEN_CALOPTERYX = skin(68, 0);
    static final AtlasRects.Skin TIP_CALOPTERYX = skin(102, 0);
    static final AtlasRects.Skin HEAD_BLUE = skin(136, 0);
    static final AtlasRects.Skin THORAX_BLUE = skin(170, 0);
    static final AtlasRects.Skin ABDOMEN_BLUE = skin(204, 0);
    static final AtlasRects.Skin TIP_BLUE = skin(0, 18);
    static final AtlasRects.Skin HEAD_RED = skin(34, 18);
    static final AtlasRects.Skin THORAX_RED = skin(68, 18);
    static final AtlasRects.Skin ABDOMEN_RED = skin(102, 18);
    static final AtlasRects.Skin TIP_RED = skin(136, 18);
    static final AtlasRects.Rect WING_CALOPTERYX = AtlasRects.Rect.of(0, 38, 40, 8);
    static final AtlasRects.Rect WING_BLUE = AtlasRects.Rect.of(0, 48, 40, 8);
    static final AtlasRects.Rect WING_RED = AtlasRects.Rect.of(0, 58, 40, 8);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(0, 70, 8, 8);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(10, 70, 8, 8);
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(20, 70, 8, 8);
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(30, 70, 8, 8);
    static final AtlasRects.Rect RIPPLE = AtlasRects.Rect.of(40, 70, 16, 16);
    static final AtlasRects.Rect LEG = AtlasRects.Rect.of(58, 70, 12, 2);

    /** Orden de las variedades en las tablas de abajo (ids del JSON). */
    static final String[] VARIETIES = {"calopteryx", "blue", "red"};
    static final AtlasRects.Skin[] HEADS = {HEAD_CALOPTERYX, HEAD_BLUE, HEAD_RED};
    static final AtlasRects.Skin[] THORAXES = {THORAX_CALOPTERYX, THORAX_BLUE, THORAX_RED};
    static final AtlasRects.Skin[] ABDOMENS = {ABDOMEN_CALOPTERYX, ABDOMEN_BLUE, ABDOMEN_RED};
    static final AtlasRects.Skin[] TIPS = {TIP_CALOPTERYX, TIP_BLUE, TIP_RED};
    static final AtlasRects.Rect[] WINGS = {WING_CALOPTERYX, WING_BLUE, WING_RED};
    /** Color de ojo por variedad (RGB 0 a 255), en el mismo orden. */
    static final int[][] EYE_COLORS = {{34, 38, 42}, {79, 176, 232}, {122, 30, 26}};

    static final InsectAtlas SPEC = new InsectAtlas(HEAD_CALOPTERYX, THORAX_CALOPTERYX, ABDOMEN_CALOPTERYX, HEAD_FRONT_CAP,
            ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private DamselflyAtlasRects() {
    }

    /** Columna de la variedad en las tablas, o 0 si no esta. */
    static int column(String variety) {
        for (int i = 0; i < VARIETIES.length; i++) {
            if (VARIETIES[i].equals(variety)) {
                return i;
            }
        }
        return 0;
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
