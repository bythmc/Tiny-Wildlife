package com.tinywildlife.render;

/**
 * Zonas del atlas de la luciernaga (128x128). GENERADO por tools/firefly/arte.py: no editar a mano, regenerar.
 * AtlasRects.Rect.of normaliza contra 256: las coordenadas van en texels x2. Pieles: protorax, elitro (cuarto de cuerpo de
 * revolucion: sectores 0 a 3, tramos 0 y 1), linterna crema (se tine) y apagada, cabeza. HALO: blanco premultiplicado, aditivo.
 */
final class FireflyAtlasRects {
    static final AtlasRects.Skin PRONOTUM = skin(0, 0);
    static final AtlasRects.Skin ELYTRA = skin(68, 0);
    static final AtlasRects.Skin LANTERN = skin(136, 0);
    static final AtlasRects.Skin LANTERN_OFF = skin(0, 36);
    static final AtlasRects.Skin HEAD = skin(68, 36);
    static final AtlasRects.Rect FAN = AtlasRects.Rect.of(0, 72, 64, 32);
    static final AtlasRects.Rect HALO = AtlasRects.Rect.of(68, 72, 32, 32);
    static final AtlasRects.Rect HEAD_FRONT_CAP = AtlasRects.Rect.of(104, 72, 16, 16);
    static final AtlasRects.Rect ABDOMEN_BACK_CAP = AtlasRects.Rect.of(124, 72, 16, 16);
    static final AtlasRects.Rect EYE = AtlasRects.Rect.of(144, 72, 16, 16);
    static final AtlasRects.Rect EYE_GLINT = AtlasRects.Rect.of(164, 72, 16, 16);
    static final AtlasRects.Rect LEG = AtlasRects.Rect.of(104, 92, 24, 4);
    static final AtlasRects.Rect ANTENNA = AtlasRects.Rect.of(104, 100, 24, 4);

    static final InsectAtlas SPEC = new InsectAtlas(HEAD, PRONOTUM, LANTERN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);

    private FireflyAtlasRects() {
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
