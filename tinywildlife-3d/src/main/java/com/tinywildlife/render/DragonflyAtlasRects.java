package com.tinywildlife.render;

/**
 * Zonas del atlas de la libelula (256x256). GENERADO por tools/dragonfly/arte.py: no editar a mano, regenerar.
 * Pieles a color final por variedad (cabeza, torax y un abdomen que repiten los 3 eslabones); alas con la raiz en u1 y el borde
 * de ataque en v0; onda de agua para el lote translucido. Los ojos van en gris claro: el color por variedad lo pone el modelo.
 */
final class DragonflyAtlasRects {
    static final AtlasRects.Skin HEAD_BLUE = skin(0, 0);
    static final AtlasRects.Skin THORAX_BLUE = skin(34, 0);
    static final AtlasRects.Skin ABDOMEN_BLUE = skin(68, 0);
    static final AtlasRects.Skin HEAD_RED = skin(102, 0);
    static final AtlasRects.Skin THORAX_RED = skin(136, 0);
    static final AtlasRects.Skin ABDOMEN_RED = skin(170, 0);
    static final AtlasRects.Skin HEAD_GREEN = skin(204, 0);
    static final AtlasRects.Skin THORAX_GREEN = skin(0, 18);
    static final AtlasRects.Skin ABDOMEN_GREEN = skin(34, 18);
    static final AtlasRects.Skin HEAD_FOUR_SPOTTED = skin(68, 18);
    static final AtlasRects.Skin THORAX_FOUR_SPOTTED = skin(102, 18);
    static final AtlasRects.Skin ABDOMEN_FOUR_SPOTTED = skin(136, 18);
    static final AtlasRects.Rect WING_FORE_BLUE = AtlasRects.Rect.of(0, 38, 40, 10);
    static final AtlasRects.Rect WING_HIND_BLUE = AtlasRects.Rect.of(42, 38, 36, 14);
    static final AtlasRects.Rect WING_FORE_RED = AtlasRects.Rect.of(0, 54, 40, 10);
    static final AtlasRects.Rect WING_HIND_RED = AtlasRects.Rect.of(42, 54, 36, 14);
    static final AtlasRects.Rect WING_FORE_GREEN = AtlasRects.Rect.of(0, 70, 40, 10);
    static final AtlasRects.Rect WING_HIND_GREEN = AtlasRects.Rect.of(42, 70, 36, 14);
    static final AtlasRects.Rect WING_FORE_FOUR_SPOTTED = AtlasRects.Rect.of(0, 86, 40, 10);
    static final AtlasRects.Rect WING_HIND_FOUR_SPOTTED = AtlasRects.Rect.of(42, 86, 36, 14);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(0, 104, 8, 8);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(10, 104, 8, 8);
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(20, 104, 8, 8);
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(30, 104, 8, 8);
    static final AtlasRects.Rect RIPPLE = AtlasRects.Rect.of(40, 104, 16, 16);
    static final AtlasRects.Rect LEG = AtlasRects.Rect.of(58, 104, 12, 2);
    static final AtlasRects.Rect CERCUS = AtlasRects.Rect.of(58, 108, 6, 2);

    /** Orden de las variedades en las tablas de abajo (ids del JSON). */
    static final String[] VARIETIES = {"blue", "red", "green", "four_spotted"};
    static final AtlasRects.Skin[] HEADS = {HEAD_BLUE, HEAD_RED, HEAD_GREEN, HEAD_FOUR_SPOTTED};
    static final AtlasRects.Skin[] THORAXES = {THORAX_BLUE, THORAX_RED, THORAX_GREEN, THORAX_FOUR_SPOTTED};
    static final AtlasRects.Skin[] ABDOMENS = {ABDOMEN_BLUE, ABDOMEN_RED, ABDOMEN_GREEN, ABDOMEN_FOUR_SPOTTED};
    static final AtlasRects.Rect[] WINGS_FORE = {WING_FORE_BLUE, WING_FORE_RED, WING_FORE_GREEN, WING_FORE_FOUR_SPOTTED};
    static final AtlasRects.Rect[] WINGS_HIND = {WING_HIND_BLUE, WING_HIND_RED, WING_HIND_GREEN, WING_HIND_FOUR_SPOTTED};
    /** Color de ojo por variedad (RGB 0 a 255), en el mismo orden. */
    static final int[][] EYE_COLORS = {{63, 167, 154}, {138, 59, 42}, {58, 140, 232}, {107, 74, 46}};

    static final InsectAtlas SPEC = new InsectAtlas(HEAD_BLUE, THORAX_BLUE, ABDOMEN_BLUE, HEAD_FRONT_CAP,
            ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private DragonflyAtlasRects() {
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
