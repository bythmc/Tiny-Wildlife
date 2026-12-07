package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia del grillo. Todo en largos de cuerpo (S), medido sobre el eje del cuerpo desde el centro del torax
 * (positivo = adelante, a la derecha del animal, hacia el dorso). A diferencia de la mosca, la posicion de la criatura es el punto de
 * contacto con la superficie (como las aranas): el centro del torax queda STANCE_HEIGHT sobre ella.
 *
 * Los tres cuerpos (cabeza, torax, abdomen) salen de CricketRings, generado desde las hojas de arte en la fase 1. Las patas, las antenas,
 * los cercos y los elitros viven aca y los lee CricketModel; InsectModel dibuja lo comun. Los valores marcados "a probar" se ajustan
 * mirando el modelo en el juego.
 *
 * Patas 0 a 2, de adelante hacia atras; las del otro lado se espejan. La trasera tiene tres huesos: femur y tibia por cinematica
 * inversa hasta el tobillo y un tarso rigido del tobillo al pie. La delantera y la media tienen femur y una pieza inferior (tibia y
 * tarso juntos).
 */
public final class CricketAnatomy {
    public static final String NAME = "cricket";
    public static final int PAIRS = 3;
    public static final int LEGS = PAIRS * 2;
    public static final int HIND = 2;

    /** Altura del centro del torax sobre la superficie (a probar). */
    private static final float STANCE_HEIGHT = 0.19f;
    /** Las caderas salen bajo el eje del torax. */
    private static final float HIP_DROP = 0.05f;

    /** La cabeza y el abdomen se meten esto en el torax, para tapar la union. */
    private static final float OVERLAP = 0.03f;
    /** Pivote de la cabeza (en el frente del torax) y del abdomen (atras), sobre el eje. */
    public static final float HEAD_PIVOT = CricketRings.THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -CricketRings.THORAX_LENGTH * 0.5f + OVERLAP;

    public static final Anatomy.Lathe HEAD = new Anatomy.Lathe(CricketRings.HEAD_LENGTH, CricketRings.HEAD_RING_ALONG,
            CricketRings.HEAD_RING_WIDTH, CricketRings.HEAD_RING_UP, CricketRings.HEAD_RING_DOWN);
    public static final Anatomy.Lathe THORAX = new Anatomy.Lathe(CricketRings.THORAX_LENGTH, CricketRings.THORAX_RING_ALONG,
            CricketRings.THORAX_RING_WIDTH, CricketRings.THORAX_RING_UP, CricketRings.THORAX_RING_DOWN);
    public static final Anatomy.Lathe ABDOMEN = new Anatomy.Lathe(CricketRings.ABD_LENGTH, CricketRings.ABD_RING_ALONG,
            CricketRings.ABD_RING_WIDTH, CricketRings.ABD_RING_UP, CricketRings.ABD_RING_DOWN);

    /** Ojos compuestos oscuros: elipsoides a los lados de la cabeza que sobresalen de ella (a probar). */
    public static final float EYE_SIDE = 0.066f, EYE_UP = 0.018f, EYE_FWD = 0.018f;
    public static final float EYE_HALF_WIDTH = 0.032f, EYE_HALF_HEIGHT = 0.05f, EYE_HALF_LENGTH = 0.045f;

    // Caderas en el torax y donde apoya cada pie en reposo (sobre la superficie, desde el centro del torax).
    public static final float[] HIP_FWD = {0.07f, -0.04f, -0.11f};
    public static final float[] HIP_SIDE = {0.075f, 0.085f, 0.085f};
    public static final float[] REST_FWD = {0.17f, 0.02f, -0.42f};
    public static final float[] REST_SIDE = {0.24f, 0.30f, 0.26f};
    /**
     * Largos de los huesos por par (delantero, medio, trasero). Trasera: femur 0.55, tibia 0.52 y tarso 0.25. Las otras, el 55 % de eso;
     * su pieza inferior suma tibia y tarso (0.42).
     */
    public static final float[] UPPER_LENGTH = {0.30f, 0.30f, 0.55f};
    public static final float[] LOWER_LENGTH = {0.42f, 0.42f, 0.52f};
    public static final float HIND_TARSUS_LENGTH = 0.25f;
    /** Ancho total de las cintas (incluye las espinas de la tibia), por par, y del tarso trasero. */
    public static final float[] UPPER_WIDTH = {0.08f, 0.05f, 0.13f};
    public static final float[] LOWER_WIDTH = {0.03f, 0.026f, 0.056f};
    public static final float HIND_TARSUS_WIDTH = 0.028f;
    /** El tarso trasero va del tobillo al pie: el tobillo queda sobre el pie esto hacia arriba y esto hacia atras (en S). */
    public static final float TARSUS_UP = 0.15f;
    public static final float TARSUS_BACK = 0.20f;
    /** Hacia donde se dobla la rodilla, por par: arriba, afuera y hacia adelante (negativo = atras). La trasera dobla hacia atras. */
    public static final float[] KNEE_UP = {1.0f, 1.0f, 0.4f};
    public static final float[] KNEE_OUT = {0.5f, 0.6f, 0.45f};
    public static final float[] KNEE_FWD = {0.3f, 0.0f, -0.8f};
    /** Red de seguridad: si un pie queda mas lejos que la pata, se acerca a la cadera en vez de estirar la pata. */
    public static final float MAX_VISIBLE_REACH = 0.98f;

    /** Antenas: raiz sobre el frente de la cabeza, largo total, tramos y direccion (adelante, afuera, arriba) con caida por tramo (a probar). */
    public static final float ANTENNA_FWD = 0.045f, ANTENNA_SIDE = 0.035f, ANTENNA_UP = 0.045f;
    public static final int ANTENNA_SEGMENTS = 4;
    public static final float ANTENNA_LENGTH = 1.0f;
    public static final float ANTENNA_WIDTH = 0.012f;
    public static final float ANTENNA_AIM_FWD = 0.75f, ANTENNA_AIM_SIDE = 0.25f, ANTENNA_AIM_UP = 0.55f;
    public static final float ANTENNA_DROOP = 0.38f;

    /** Cercos: dos cintas de dos tramos desde la cola, largo total 0.40 S, un poco hacia afuera y arriba. */
    public static final int CERCUS_SEGMENTS = 2;
    public static final float CERCUS_LENGTH = 0.40f;
    public static final float CERCUS_WIDTH = 0.03f;
    public static final float CERCUS_SIDE = 0.03f, CERCUS_SPREAD = 0.12f, CERCUS_RISE = 0.06f;
    /** Los cercos nacen esto (S) adentro de la cola, para que salgan de la tapa y no queden flotando detras. */
    public static final float CERCUS_INSET = 0.03f;
    /** Cuanto se afina cada tramo respecto del anterior (fraccion del ancho). */
    public static final float CERCUS_TAPER = 0.35f;

    /**
     * Elitros: dos placas planas sobre el lomo, opacas. Largo, ancho de cada una, donde empiezan (desde el centro del torax, adelante),
     * altura de la raiz sobre el eje, cuanto baja el borde exterior (queda como un techo a dos aguas) y alto del flanco.
     */
    public static final float ELYTRON_LENGTH = 0.68f;
    public static final float ELYTRON_WIDTH = 0.13f;
    public static final float ELYTRON_FWD = 0.01f;
    /** Altura de la raiz: un poco hundida en el torax (su lomo llega a 0.10), asi el elitro sale del cuerpo y no flota sobre el. */
    public static final float ELYTRON_UP = 0.095f;
    /** Distancia atras de la raiz donde la placa llega a su altura sobre el abdomen, y esa altura: el tramo de adelante sube del torax al lomo. */
    public static final float ELYTRON_KNEE = 0.30f;
    public static final float ELYTRON_COVER_UP = 0.122f;
    public static final float ELYTRON_DROP = 0.03f;
    /** Cuanto mas baja la punta que la altura sobre el abdomen: poco, el elitro queda por encima del lomo (0.11 de alto) y lo cubre. */
    public static final float ELYTRON_TIP_DROP = 0.012f;
    /** Separacion entre los dos elitros sobre la sutura, para que no se pisen. */
    public static final float ELYTRON_GAP = 0.004f;
    public static final float ELYTRON_FLANK_HEIGHT = 0.055f;

    /** Igual que body_length de cricket.json: solo sirve para fijar el nivel de detalle en bloques. */
    private static final float NOMINAL_BODY_LENGTH = 0.22f;
    private static final float LEG_REACH_BLOCKS = (UPPER_LENGTH[HIND] + LOWER_LENGTH[HIND] + HIND_TARSUS_LENGTH) * NOMINAL_BODY_LENGTH;

    /**
     * Para el registro de especies. Los campos que el grillo no usa (palpos, enterrarse, colgar, pivotes del abdomen del Anatomy)
     * van en 0 o null; la marcha de las aranas no la mueve. El alcance de la pata trasera fija los cortes de nivel de detalle.
     */
    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/cricket.png"),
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
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/cricket_shadow.png"), 0.55f, 0.30f, -0.12f),
            Anatomy.Lod.atBlocks(6f, 12f, LEG_REACH_BLOCKS),
            null,
            null);

    /** Lo que comparte con el resto de los insectos: InsectModel lo lee. */
    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_HALF_WIDTH, EYE_HALF_HEIGHT, EYE_HALF_LENGTH, 38, 30, 28));

    private CricketAnatomy() {
    }
}
