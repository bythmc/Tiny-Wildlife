package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia del saltamontes. Todo en largos de cuerpo (S), medido sobre el eje del cuerpo desde el centro del torax (positivo =
 * adelante, a la derecha del animal, hacia el dorso). Como el grillo, su posicion es el punto de contacto con la superficie y el
 * centro del torax queda STANCE_HEIGHT sobre ella; la marcha y el salto son los de HopperGait y HopperBrain.
 *
 * Los tres cuerpos salen de GrasshopperRings (generado desde las hojas de arte). Lo propio de la especie: cabeza alta con ojos grandes,
 * antenas cortas, cercos casi invisibles, patas traseras enormes, dos tegminas angostas sobre el lomo y dos alas traseras plegadas
 * debajo que se abren al saltar. Los valores marcados "a probar" se ajustan mirando el modelo en el juego.
 *
 * Patas 0 a 2, de adelante hacia atras; las del otro lado se espejan. La trasera tiene tres huesos (femur y tibia por cinematica
 * inversa hasta el tobillo, y un tarso rigido); la delantera y la media, femur y una pieza inferior (tibia y tarso juntos).
 */
public final class GrasshopperAnatomy {
    public static final String NAME = "grasshopper";
    public static final int PAIRS = 3;
    public static final int LEGS = PAIRS * 2;
    public static final int HIND = 2;

    /** Altura del centro del torax sobre la superficie: mas alto que el grillo, patas largas (a probar). */
    private static final float STANCE_HEIGHT = 0.24f;
    private static final float HIP_DROP = 0.06f;

    private static final float OVERLAP = 0.03f;
    public static final float HEAD_PIVOT = GrasshopperRings.THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -GrasshopperRings.THORAX_LENGTH * 0.5f + OVERLAP;

    public static final Anatomy.Lathe HEAD = new Anatomy.Lathe(GrasshopperRings.HEAD_LENGTH, GrasshopperRings.HEAD_RING_ALONG,
            GrasshopperRings.HEAD_RING_WIDTH, GrasshopperRings.HEAD_RING_UP, GrasshopperRings.HEAD_RING_DOWN);
    public static final Anatomy.Lathe THORAX = new Anatomy.Lathe(GrasshopperRings.THORAX_LENGTH, GrasshopperRings.THORAX_RING_ALONG,
            GrasshopperRings.THORAX_RING_WIDTH, GrasshopperRings.THORAX_RING_UP, GrasshopperRings.THORAX_RING_DOWN);
    public static final Anatomy.Lathe ABDOMEN = new Anatomy.Lathe(GrasshopperRings.ABD_LENGTH, GrasshopperRings.ABD_RING_ALONG,
            GrasshopperRings.ABD_RING_WIDTH, GrasshopperRings.ABD_RING_UP, GrasshopperRings.ABD_RING_DOWN);

    /**
     * Ojos compuestos: elipsoides altos a los lados de la cabeza, en su mitad de arriba, que sobresalen de ella. La cabeza mide 0.064 de
     * medio ancho, asi que el ojo llega a 0.082 (a probar).
     */
    public static final float EYE_SIDE = 0.052f, EYE_UP = 0.035f, EYE_FWD = 0.010f;
    public static final float EYE_HALF_WIDTH = 0.030f, EYE_HALF_HEIGHT = 0.062f, EYE_HALF_LENGTH = 0.040f;

    // Caderas en el torax y donde apoya cada pie en reposo (sobre la superficie, desde el centro del torax). La trasera queda plegada:
    // el pie bajo el abdomen y la rodilla mas atras, arriba del lomo.
    public static final float[] HIP_FWD = {0.09f, -0.02f, -0.12f};
    public static final float[] HIP_SIDE = {0.07f, 0.08f, 0.08f};
    public static final float[] REST_FWD = {0.20f, 0.03f, -0.34f};
    public static final float[] REST_SIDE = {0.20f, 0.24f, 0.22f};
    /**
     * Largos de los huesos por par (delantero, medio, trasero). Trasera: femur 0.75, tibia 0.68 y tarso 0.22. Las otras, mas finas:
     * su pieza inferior suma tibia y tarso.
     */
    public static final float[] UPPER_LENGTH = {0.38f, 0.42f, 0.75f};
    public static final float[] LOWER_LENGTH = {0.50f, 0.52f, 0.68f};
    public static final float HIND_TARSUS_LENGTH = 0.22f;
    /** Ancho total de las cintas, por par, y del tarso trasero. El femur trasero es el grueso del salto. */
    public static final float[] UPPER_WIDTH = {0.060f, 0.065f, 0.160f};
    public static final float[] LOWER_WIDTH = {0.030f, 0.032f, 0.045f};
    public static final float HIND_TARSUS_WIDTH = 0.026f;
    /** El tarso trasero va del tobillo al pie: el tobillo queda sobre el pie esto hacia arriba y esto hacia atras (en S). */
    public static final float TARSUS_UP = 0.12f;
    public static final float TARSUS_BACK = 0.12f;
    /** Hacia donde se dobla la rodilla, por par: arriba, afuera y hacia adelante (negativo = atras). */
    public static final float[] KNEE_UP = {1.0f, 1.0f, 1.0f};
    public static final float[] KNEE_OUT = {0.5f, 0.6f, 0.35f};
    public static final float[] KNEE_FWD = {0.3f, 0.0f, -1.0f};
    public static final float MAX_VISIBLE_REACH = 0.98f;

    /** Antenas cortas y firmes: raiz sobre el frente de la cabeza, tres tramos, apenas caen. */
    public static final float ANTENNA_FWD = 0.050f, ANTENNA_SIDE = 0.030f, ANTENNA_UP = 0.080f;
    public static final int ANTENNA_SEGMENTS = 4;
    public static final float ANTENNA_LENGTH = 0.50f;
    public static final float ANTENNA_WIDTH = 0.014f;
    public static final float ANTENNA_AIM_FWD = 0.70f, ANTENNA_AIM_SIDE = 0.30f, ANTENNA_AIM_UP = 0.55f;
    public static final float ANTENNA_DROOP = 0.20f;

    /** Cercos: dos cintas cortas, casi un piton, de una sola pieza. */
    public static final int CERCUS_SEGMENTS = 2;
    public static final float CERCUS_LENGTH = 0.07f;
    public static final float CERCUS_WIDTH = 0.022f;
    public static final float CERCUS_SIDE = 0.02f, CERCUS_SPREAD = 0.15f, CERCUS_RISE = 0.05f;
    public static final float CERCUS_INSET = 0.02f;
    public static final float CERCUS_TAPER = 0.35f;

    /**
     * Tegminas: dos placas angostas y coriaceas sobre el lomo, opacas; largo, ancho de cada una, donde empiezan, altura de la raiz sobre
     * el eje, cuanto baja el borde exterior (techo a dos aguas) y alto del flanco. Pasan un poco la punta del abdomen (0.54 + 0.13
     * desde el pivote da 0.67 S atras del centro del torax; la tegmina llega a 0.83).
     */
    public static final float TEGMEN_LENGTH = 0.85f;
    public static final float TEGMEN_WIDTH = 0.105f;
    public static final float TEGMEN_FWD = 0.06f;
    public static final float TEGMEN_UP = 0.085f;
    /** Distancia atras de la raiz donde la placa llega a su altura sobre el abdomen, y esa altura. */
    public static final float TEGMEN_KNEE = 0.28f;
    public static final float TEGMEN_COVER_UP = 0.098f;
    public static final float TEGMEN_DROP = 0.045f;
    public static final float TEGMEN_TIP_DROP = 0.012f;
    public static final float TEGMEN_GAP = 0.004f;
    public static final float TEGMEN_FLANK_HEIGHT = 0.045f;

    /**
     * Alas traseras: abanico de membrana bajo la tegmina, con la raiz en el torax. Envergadura (de la raiz a la punta), profundidad
     * (de adelante hacia atras), y donde nace la raiz. Plegada (abertura 0) queda oculta bajo la tegmina; abierta barre del
     * costado hacia atras.
     */
    public static final float WING_SPAN = 0.75f;
    public static final float WING_DEPTH = 0.50f;
    public static final float WING_ROOT_FWD = 0.05f, WING_ROOT_SIDE = 0.035f, WING_ROOT_UP = 0.078f;

    /** Igual que body_length de grasshopper.json: solo sirve para fijar el nivel de detalle en bloques. */
    private static final float NOMINAL_BODY_LENGTH = 0.26f;
    private static final float LEG_REACH_BLOCKS = (UPPER_LENGTH[HIND] + LOWER_LENGTH[HIND] + HIND_TARSUS_LENGTH) * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/grasshopper.png"),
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
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/grasshopper_shadow.png"), 0.60f, 0.26f, -0.12f),
            Anatomy.Lod.atBlocks(6f, 12f, LEG_REACH_BLOCKS),
            null,
            null);

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_HALF_WIDTH, EYE_HALF_HEIGHT, EYE_HALF_LENGTH, 40, 34, 30));

    private GrasshopperAnatomy() {
    }
}
