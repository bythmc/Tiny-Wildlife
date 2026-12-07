package com.tinywildlife.creature;

/**
 * Proporciones del cuerpo del grillo de cueva (cabeza, torax y abdomen), en largos de cuerpo (S). Escritas a mano sobre el perfil de
 * CricketRings: cabeza chica y baja, torax que sube hacia atras y abdomen con la joroba (alto sobre el eje 0.20, bajo el eje 0.07,
 * vientre casi plano). El primer anillo del abdomen es el 90 % del ultimo del torax para no dejar hueco en la union.
 */
final class CaveCricketRings {
    private CaveCricketRings() {
    }

    static final float HEAD_LENGTH = 0.12f;
    static final float[] HEAD_RING_ALONG = {0.0560f, 0.0330f, 0.0000f, -0.0330f, -0.0560f};
    static final float[] HEAD_RING_WIDTH = {0.0330f, 0.0780f, 0.0800f, 0.0640f, 0.0400f};
    static final float[] HEAD_RING_UP = {0.0300f, 0.0700f, 0.0760f, 0.0640f, 0.0450f};
    static final float[] HEAD_RING_DOWN = {0.0850f, 0.0900f, 0.0500f, 0.0560f, 0.0420f};

    static final float THORAX_LENGTH = 0.26f;
    static final float[] THORAX_RING_ALONG = {0.1200f, 0.0720f, 0.0000f, -0.0720f, -0.1200f};
    static final float[] THORAX_RING_WIDTH = {0.0640f, 0.0860f, 0.1000f, 0.0980f, 0.0900f};
    static final float[] THORAX_RING_UP = {0.0760f, 0.1050f, 0.1350f, 0.1600f, 0.1700f};
    static final float[] THORAX_RING_DOWN = {0.0500f, 0.0600f, 0.0620f, 0.0620f, 0.0600f};

    static final float ABD_LENGTH = 0.62f;
    static final float[] ABD_RING_ALONG = {0.2900f, 0.1700f, 0.0000f, -0.1700f, -0.2900f};
    static final float[] ABD_RING_WIDTH = {0.0810f, 0.1180f, 0.1280f, 0.1040f, 0.0580f};
    static final float[] ABD_RING_UP = {0.1530f, 0.2000f, 0.1900f, 0.1300f, 0.0650f};
    static final float[] ABD_RING_DOWN = {0.0600f, 0.0700f, 0.0700f, 0.0620f, 0.0500f};
}
