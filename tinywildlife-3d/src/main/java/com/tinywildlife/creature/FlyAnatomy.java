package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia de la mosca. Todo en largos de cuerpo (S), medido sobre el eje del cuerpo desde el centro del torax
 * (positivo = adelante, a la derecha del animal, hacia el dorso).
 *
 * BASE es un Anatomy comun para el registro de especies (el torax ocupa el lugar del tronco y el abdomen el suyo); lo que ese
 * registro no sabe (la cabeza, los tres pares de patas, las alas) vive aca y lo lee FlyModel. Las aranas no pasan por aca.
 * Los perfiles de los tres cuerpos salen de FlyRings, generado desde las hojas de arte.
 */
public final class FlyAnatomy {
    public static final String NAME = "fly";
    public static final int PAIRS = 3;
    public static final int LEGS = PAIRS * 2;

    /** Altura del centro del torax sobre la superficie. El vientre del torax queda a 0.10 S bajo el eje: deja luz sin que parezca flotar. */
    private static final float STANCE_HEIGHT = 0.21f;
    /** Las caderas salen bajo el eje del torax. */
    private static final float HIP_DROP = 0.06f;

    /** La cabeza y el abdomen se meten esto en el torax, para tapar la union. */
    private static final float OVERLAP = 0.035f;
    /** Pivote de la cabeza (en el frente del torax) y del abdomen (atras), sobre el eje. */
    public static final float HEAD_PIVOT = FlyRings.THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -FlyRings.THORAX_LENGTH * 0.5f + OVERLAP;

    /** Reproporcion sobre FlyRings (generado): cuerpo mas ancho y robusto, cabeza mas angosta (los ojos van aparte). */
    private static final float THORAX_W = 1.25f, THORAX_UP = 1.15f, THORAX_DOWN = 1.2f;
    private static final float ABD_W = 1.23f, ABD_UP = 1.10f, ABD_DOWN = 1.02f;
    private static final float HEAD_W = 0.72f, HEAD_H = 0.99f;

    private static float[] k(float[] a, float f) {
        float[] r = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            r[i] = a[i] * f;
        }
        return r;
    }

    public static final Anatomy.Lathe HEAD = new Anatomy.Lathe(FlyRings.HEAD_LENGTH, FlyRings.HEAD_RING_ALONG,
            k(FlyRings.HEAD_RING_WIDTH, HEAD_W), k(FlyRings.HEAD_RING_UP, HEAD_H), k(FlyRings.HEAD_RING_DOWN, HEAD_H));
    public static final Anatomy.Lathe THORAX = new Anatomy.Lathe(FlyRings.THORAX_LENGTH, FlyRings.THORAX_RING_ALONG,
            k(FlyRings.THORAX_RING_WIDTH, THORAX_W), k(FlyRings.THORAX_RING_UP, THORAX_UP),
            k(FlyRings.THORAX_RING_DOWN, THORAX_DOWN));
    public static final Anatomy.Lathe ABDOMEN = new Anatomy.Lathe(FlyRings.ABD_LENGTH, FlyRings.ABD_RING_ALONG,
            k(FlyRings.ABD_RING_WIDTH, ABD_W), k(FlyRings.ABD_RING_UP, ABD_UP), k(FlyRings.ABD_RING_DOWN, ABD_DOWN));

    /** Ojos compuestos: elipsoides aparte (se dibujan con color propio). Centro lateral/arriba/adelante desde el centro de la cabeza, y radios. */
    public static final float EYE_SIDE = 0.0765f, EYE_UP = 0.0135f, EYE_FWD = 0.0f;
    public static final float EYE_HALF_WIDTH = 0.063f, EYE_HALF_HEIGHT = 0.0765f, EYE_HALF_LENGTH = 0.0765f;

    // Patas 0 a 2, de adelante hacia atras; las del otro lado se espejan. Las caderas van en el torax.
    public static final float[] HIP_FWD = {0.13f, 0.0f, -0.13f};
    public static final float[] HIP_SIDE = {0.10f, 0.12f, 0.11f};
    // Donde apoya cada pie en reposo, sobre la superficie, desde el centro del torax.
    public static final float[] REST_FWD = {0.30f, 0.04f, -0.32f};
    public static final float[] REST_SIDE = {0.46f, 0.52f, 0.48f};
    /** Dos huesos de 0.5 + 0.55 S (a probar); las patas delanteras algo mas cortas. */
    public static final float UPPER_LENGTH = 0.33f;
    public static final float LOWER_LENGTH = 0.35f;
    public static final float[] LEG_SCALE = {0.88f, 1.0f, 1.08f};
    public static final float UPPER_WIDTH = 0.034f;
    public static final float LOWER_WIDTH = 0.022f;
    /**
     * Rodillas hacia afuera y abajo, como se pidio: asi cuelgan las patas en vuelo. Posada, con el pie en el piso y la cadera apenas
     * arriba, "afuera" queda casi paralelo a la pata y "abajo" mete la rodilla bajo el suelo: apoyada, la rodilla sube (KNEE_PERCHED_UP).
     */
    public static final float KNEE_OUT = 1.0f;
    /** Empuje de la rodilla hacia adelante por par de patas (delantero, medio, trasero). Neutro: FlyModel lo lee y el zip anim no traia el valor. */
    public static final float[] KNEE_FWD = {0f, 0f, 0f};
    public static final float KNEE_HANGING_UP = -0.2f;
    public static final float KNEE_PERCHED_UP = 0.9f;

    /**
     * Ala, medidas en S. Abierta: raiz (rootSide, rootUp) sobre el torax, largo y ancho completos, openedSpread de apertura.
     * Plegada, pegada al cuerpo como un techo a dos aguas: la raiz va a (foldedRootSide, foldedRootUp), sobre la superficie del
     * torax; el ala converge hacia la cola (foldedSplay, radianes), baja con el abdomen (foldedPitch, radianes), el borde interno
     * sube foldedRoll (radianes) siguiendo la curva del lomo y el ancho se reduce a foldedWidthShare para no pasar del lomo.
     */
    public record Wings(float rootFwd, float rootSide, float rootUp, float length, float width,
                        float foldedSplay, float foldedRoll, float openedSpread,
                        float foldedRootSide, float foldedRootUp, float foldedPitch, float foldedWidthShare) {
    }

    public static final Wings WINGS = new Wings(0.04f, 0.09f, 0.15f, 0.80f, 0.28f, -0.05f, 0.45f, 1.2f,
            0.10f, 0.165f, 0.107f, 0.45f);

    /** Igual que body_length de fly.json: solo sirve para fijar el nivel de detalle en bloques. */
    private static final float NOMINAL_BODY_LENGTH = 0.17f;
    private static final float LEG_REACH_BLOCKS = (UPPER_LENGTH + LOWER_LENGTH) * NOMINAL_BODY_LENGTH;

    /**
     * Para el registro de especies. Los campos que la mosca no usa (palpos, enterrarse, colgar, pivotes del abdomen del Anatomy) van
     * en 0 o null; la marcha de las aranas no la mueve (Creature no la inicia para este comportamiento).
     */
    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/fly.png"),
            STANCE_HEIGHT,
            HIP_DROP,
            THORAX,
            ABDOMEN,
            0f,
            0f,
            0f,
            new Anatomy.Legs(HIP_FWD, HIP_SIDE, REST_FWD, REST_SIDE, UPPER_LENGTH, LOWER_LENGTH, UPPER_WIDTH, LOWER_WIDTH,
                    new Anatomy.Knee(new float[] {0f, 0f, 0f}, KNEE_PERCHED_UP, KNEE_OUT)),
            null,
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/fly_shadow.png"), 0.55f, 0.45f, -0.05f),
            Anatomy.Lod.atBlocks(8f, 20f, LEG_REACH_BLOCKS),
            null,
            null);

    /** Lo que comparte con el resto de los insectos: InsectModel lo lee. */
    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_HALF_WIDTH, EYE_HALF_HEIGHT, EYE_HALF_LENGTH, 215, 55, 35));

    private FlyAnatomy() {
    }
}
