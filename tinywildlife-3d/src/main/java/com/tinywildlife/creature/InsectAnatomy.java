package com.tinywildlife.creature;

/**
 * Lo que InsectModel necesita saber de una especie de insecto de cuerpo articulado: el Anatomy comun del registro (altura de apoyo,
 * sombra, LOD, textura), los tres cuerpos torneados con sus pivotes y los ojos. Lo propio de cada una (patas, alas, antenas)
 * vive en su clase de anatomia. Todo en largos de cuerpo (S), medido sobre el eje desde el centro del torax (positivo = adelante).
 */
public record InsectAnatomy(
        Anatomy base,
        Anatomy.Lathe head,
        Anatomy.Lathe thorax,
        Anatomy.Lathe abdomen,
        float headPivot,
        float abdomenPivot,
        Eye eye) {

    /**
     * Ojo compuesto: un elipsoide aparte con color propio (no toma el tinte del individuo). Centro lateral, arriba y adelante desde el
     * centro de la cabeza; radios; y color (0 a 255).
     */
    public record Eye(float side, float up, float fwd, float halfWidth, float halfHeight, float halfLength,
                      int red, int green, int blue) {
    }
}
