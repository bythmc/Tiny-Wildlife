package com.tinywildlife.render;

/**
 * Zonas del atlas de la mariposa (256x256), en texels. GENERADO por tools/butterfly/arte.py: no editar a mano, regenerar.
 * Alas: WING[variedad][parte], parte 0 delantera dorsal, 1 trasera dorsal, 2 delantera ventral, 3 trasera ventral. Todas con la
 * base (raiz) contra el borde derecho (u1) y el borde de ataque arriba (v0); la ventral esta espejada para compartir marco con la dorsal.
 * ROOT_V: altura de la raiz dentro del rectangulo (0 arriba, 1 abajo). ASPECT: alto / ancho del ala (cuerda / envergadura).
 * Pieles del cuerpo en celdas de 4x4 (8 sectores por 4 tramos), en grises: el tinte lo pone la variedad.
 */
final class ButterflyAtlasRects {
    /** Orden de variedades: el mismo que las columnas del atlas. */
    static final String[] VARIETIES = {"monarch", "white", "blue_morpho", "swallowtail", "painted_lady"};
    static final AtlasRects.Rect[][] WING = {
            {AtlasRects.Rect.of(12, 2, 34, 36), AtlasRects.Rect.of(15, 42, 31, 30), AtlasRects.Rect.of(12, 82, 34, 36), AtlasRects.Rect.of(15, 122, 31, 30)},
            {AtlasRects.Rect.of(60, 2, 34, 36), AtlasRects.Rect.of(65, 42, 29, 27), AtlasRects.Rect.of(60, 82, 34, 36), AtlasRects.Rect.of(65, 122, 29, 27)},
            {AtlasRects.Rect.of(109, 2, 33, 36), AtlasRects.Rect.of(112, 42, 30, 29), AtlasRects.Rect.of(109, 82, 33, 36), AtlasRects.Rect.of(112, 122, 30, 29)},
            {AtlasRects.Rect.of(157, 2, 33, 36), AtlasRects.Rect.of(162, 42, 28, 33), AtlasRects.Rect.of(157, 82, 33, 36), AtlasRects.Rect.of(162, 122, 28, 33)},
            {AtlasRects.Rect.of(206, 2, 32, 36), AtlasRects.Rect.of(209, 42, 29, 29), AtlasRects.Rect.of(206, 82, 32, 36), AtlasRects.Rect.of(209, 122, 29, 29)},
    };
    static final float[][] ROOT_V = {
            {0.597f, 0.176f},
            {0.524f, 0.212f},
            {0.539f, 0.179f},
            {0.571f, 0.139f},
            {0.533f, 0.240f},
    };
    static final float[][] ASPECT = {
            {1.059f, 0.968f},
            {1.059f, 0.931f},
            {1.091f, 0.967f},
            {1.091f, 1.179f},
            {1.125f, 1.000f},
    };
    static final AtlasRects.Skin HEAD = skin(0, 162);
    static final AtlasRects.Skin THORAX = skin(34, 162);
    static final AtlasRects.Skin ABDOMEN = skin(68, 162);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(102, 162, 8, 8);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(112, 162, 8, 8);
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(122, 162, 8, 8);
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(132, 162, 8, 8);
    static final AtlasRects.Rect ANTENNA = AtlasRects.Rect.of(0, 180, 16, 3);
    static final AtlasRects.Rect PROBOSCIS = AtlasRects.Rect.of(18, 180, 16, 1);
    static final AtlasRects.Rect LEG = AtlasRects.Rect.of(36, 180, 12, 2);

    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private ButterflyAtlasRects() {
    }

    /** Piel de 8 sectores por 4 tramos con celdas de 4 texels. */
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
