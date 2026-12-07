package com.tinywildlife.render;

/**
 * Zonas del atlas que usa InsectModel, iguales en toda especie de insecto: las tres pieles torneadas (mismo esquema que las de arana,
 * 8 sectores por 4 tramos), las tapas de la cabeza y de la cola, el ojo y el destello. Lo propio de cada especie (alas, elitros,
 * patas, tiras) lo define su clase de rectangulos.
 */
record InsectAtlas(
        AtlasRects.Skin head,
        AtlasRects.Skin thorax,
        AtlasRects.Skin abdomen,
        AtlasRects.Rect headFrontCap,
        AtlasRects.Rect abdomenBackCap,
        AtlasRects.Rect eye,
        AtlasRects.Rect eyeGlint) {
}
