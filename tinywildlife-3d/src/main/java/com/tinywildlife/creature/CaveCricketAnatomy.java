package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia del grillo de cueva (Rhaphidophoridae). Todo en largos de cuerpo (S), medido sobre el eje del cuerpo desde el centro del
 * torax (positivo = adelante, a la derecha del animal, hacia el dorso). Como el grillo de campo, la posicion de la criatura es el
 * punto de contacto con la superficie y el centro del torax queda STANCE_HEIGHT sobre ella.
 *
 * Sin elitros ni alas (no canta). Cuerpo jorobado y patas larguisimas: las traseras superan 2.4 S y la rodilla asoma por encima del
 * lomo; las antenas miden 3.6 S. Mismas piezas de atlas que el grillo de campo (CricketAtlasRects) con otra piel. Patas 0 a 2, de
 * adelante hacia atras; la trasera tiene tres huesos (femur y tibia por cinematica inversa y tarso rigido) y las otras dos.
 */
public final class CaveCricketAnatomy {
    public static final String NAME = "cave_cricket";
    public static final int PAIRS = 3;
    public static final int LEGS = PAIRS * 2;
    public static final int HIND = 2;

    /** Altura del centro del torax sobre la superficie (a probar). */
    private static final float STANCE_HEIGHT = 0.42f;
    /** Las caderas salen bajo el eje del torax. */
    private static final float HIP_DROP = 0.05f;

    /** La cabeza y el abdomen se meten esto en el torax, para tapar la union. */
    private static final float OVERLAP = 0.03f;
    /** Pivote de la cabeza (en el frente del torax) y del abdomen (atras), sobre el eje. */
    public static final float HEAD_PIVOT = CaveCricketRings.THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -CaveCricketRings.THORAX_LENGTH * 0.5f + OVERLAP;

    public static final Anatomy.Lathe HEAD = new Anatomy.Lathe(CaveCricketRings.HEAD_LENGTH, CaveCricketRings.HEAD_RING_ALONG,
            CaveCricketRings.HEAD_RING_WIDTH, CaveCricketRings.HEAD_RING_UP, CaveCricketRings.HEAD_RING_DOWN);
    public static final Anatomy.Lathe THORAX = new Anatomy.Lathe(CaveCricketRings.THORAX_LENGTH, CaveCricketRings.THORAX_RING_ALONG,
            CaveCricketRings.THORAX_RING_WIDTH, CaveCricketRings.THORAX_RING_UP, CaveCricketRings.THORAX_RING_DOWN);
    public static final Anatomy.Lathe ABDOMEN = new Anatomy.Lathe(CaveCricketRings.ABD_LENGTH, CaveCricketRings.ABD_RING_ALONG,
            CaveCricketRings.ABD_RING_WIDTH, CaveCricketRings.ABD_RING_UP, CaveCricketRings.ABD_RING_DOWN);

    /** Ojos pequenos y oscuros (los de cueva son chicos): elipsoides a los lados de la cabeza (a probar). */
    public static final float EYE_SIDE = 0.062f, EYE_UP = 0.016f, EYE_FWD = 0.020f;
    public static final float EYE_HALF_WIDTH = 0.024f, EYE_HALF_HEIGHT = 0.038f, EYE_HALF_LENGTH = 0.034f;

    // Caderas en el torax y donde apoya cada pie en reposo (sobre la superficie, desde el centro del torax).
    public static final float[] HIP_FWD = {0.07f, -0.03f, -0.10f};
    public static final float[] HIP_SIDE = {0.075f, 0.085f, 0.085f};
    public static final float[] REST_FWD = {0.80f, 0.12f, -0.95f};
    public static final float[] REST_SIDE = {0.62f, 0.95f, 0.72f};
    /** Largos de los huesos por par (delantero, medio, trasero). Trasera: femur 0.95, tibia 1.05 y tarso 0.45; las otras suman 1.3 y 1.4. */
    public static final float[] UPPER_LENGTH = {0.55f, 0.55f, 0.95f};
    public static final float[] LOWER_LENGTH = {0.75f, 0.85f, 1.05f};
    public static final float HIND_TARSUS_LENGTH = 0.45f;
    /** Ancho total de las cintas (incluye las espinas de la tibia), por par, y del tarso trasero. */
    public static final float[] UPPER_WIDTH = {0.06f, 0.05f, 0.16f};
    public static final float[] LOWER_WIDTH = {0.026f, 0.024f, 0.042f};
    public static final float HIND_TARSUS_WIDTH = 0.022f;
    /** El tarso trasero va del tobillo al pie: el tobillo queda sobre el pie esto hacia arriba y esto hacia atras (en S). */
    public static final float TARSUS_UP = 0.25f;
    public static final float TARSUS_BACK = 0.35f;
    /** Hacia donde se dobla la rodilla, por par: arriba, afuera y hacia adelante (negativo = atras). La trasera dobla hacia atras. */
    public static final float[] KNEE_UP = {1.0f, 1.0f, 1.0f};
    public static final float[] KNEE_OUT = {0.3f, 0.4f, 0.35f};
    public static final float[] KNEE_FWD = {0.2f, 0.0f, -0.5f};
    /** Red de seguridad: si un pie queda mas lejos que la pata, se acerca a la cadera en vez de estirar la pata. */
    public static final float MAX_VISIBLE_REACH = 0.98f;

    /** Antenas: raiz sobre el frente de la cabeza, largo total, tramos y direccion (adelante, afuera, arriba) con caida por tramo (a probar). */
    public static final float ANTENNA_FWD = 0.045f, ANTENNA_SIDE = 0.035f, ANTENNA_UP = 0.045f;
    public static final int ANTENNA_SEGMENTS = 8;
    public static final float ANTENNA_LENGTH = 3.6f;
    public static final float ANTENNA_WIDTH = 0.010f;
    public static final float ANTENNA_AIM_FWD = 0.85f, ANTENNA_AIM_SIDE = 0.45f, ANTENNA_AIM_UP = 0.35f;
    public static final float ANTENNA_DROOP = 0.10f;

    /** Cercos: dos cintas de dos tramos desde la cola, largo total 0.38 S, un poco hacia afuera y arriba. */
    public static final int CERCUS_SEGMENTS = 2;
    public static final float CERCUS_LENGTH = 0.38f;
    public static final float CERCUS_WIDTH = 0.03f;
    public static final float CERCUS_SIDE = 0.03f, CERCUS_SPREAD = 0.12f, CERCUS_RISE = 0.06f;
    /** Los cercos nacen esto (S) adentro de la cola, para que salgan de la tapa y no queden flotando detras. */
    public static final float CERCUS_INSET = 0.03f;
    /** Cuanto se afina cada tramo respecto del anterior (fraccion del ancho). */
    public static final float CERCUS_TAPER = 0.35f;

    /** Igual que body_length de cave_cricket.json: solo sirve para fijar el nivel de detalle en bloques. */
    private static final float NOMINAL_BODY_LENGTH = 0.20f;
    private static final float LEG_REACH_BLOCKS = (UPPER_LENGTH[HIND] + LOWER_LENGTH[HIND] + HIND_TARSUS_LENGTH) * NOMINAL_BODY_LENGTH;

    /**
     * Para el registro de especies. Los campos que el grillo no usa (palpos, enterrarse, colgar, pivotes del abdomen del Anatomy)
     * van en 0 o null; la marcha de las aranas no la mueve. El alcance de la pata trasera fija los cortes de nivel de detalle.
     */
    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/cave_cricket.png"),
            STANCE_HEIGHT,
            HIP_DROP,
            THORAX,
            ABDOMEN,
            0f,
            0f,
            0f,
            new Anatomy.Legs(HIP_FWD, HIP_SIDE, REST_FWD, REST_SIDE, UPPER_LENGTH[HIND],
                    LOWER_LENGTH[HIND] + HIND_TARSUS_LENGTH, UPPER_WIDTH[HIND], LOWER_WIDTH[HIND],
                    new Anatomy.Knee(new float[] {0f, 0f, 0f}, KNEE_UP[HIND], KNEE_OUT[HIND])),
            null,
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/cricket_shadow.png"), 0.95f, 0.80f, -0.05f),
            Anatomy.Lod.atBlocks(10f, 20f, LEG_REACH_BLOCKS),
            null,
            null);

    /** Lo que comparte con el resto de los insectos: InsectModel lo lee. */
    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_HALF_WIDTH, EYE_HALF_HEIGHT, EYE_HALF_LENGTH, 30, 24, 22));

    private CaveCricketAnatomy() {
    }
}
