package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/** Proporciones de la arana lobo: cuerpo bajo y macizo, patas medianas, siempre pegada a la superficie. */
final class WolfSpiderAnatomy {
    private WolfSpiderAnatomy() {
    }

    /** Altura del centro del cuerpo sobre el suelo: deja luz bajo el vientre sin que parezca flotar. */
    private static final float STANCE_HEIGHT = 0.28f;
    /** Las coxas salen un poco por debajo del centro del cuerpo. */
    private static final float HIP_DROP = 0.05f;

    private static final float CEPH_LENGTH = 0.45f;
    private static final float ABD_LENGTH = 0.55f;
    private static final float[] CEPH_RING_ALONG = {0.2115f, 0.1260f, 0.0000f, -0.1260f, -0.2115f};
    private static final float[] CEPH_RING_WIDTH = {0.0360f, 0.0810f, 0.1170f, 0.0990f, 0.0270f};
    private static final float[] CEPH_RING_UP = {0.0585f, 0.0945f, 0.1215f, 0.1035f, 0.0135f};
    private static final float[] CEPH_RING_DOWN = {0.1305f, 0.1125f, 0.1305f, 0.1215f, 0.0495f};

    private static final float[] ABD_RING_ALONG = {0.2585f, 0.1540f, 0.0000f, -0.1540f, -0.2585f};
    private static final float[] ABD_RING_WIDTH = {0.0229f, 0.1260f, 0.1490f, 0.1146f, 0.0344f};
    private static final float[] ABD_RING_UP = {0.0458f, 0.1031f, 0.1375f, 0.1146f, 0.0344f};
    private static final float[] ABD_RING_DOWN = {0.0573f, 0.1260f, 0.1375f, 0.1031f, 0.0229f};

    /** Pivotes sobre el eje del cuerpo; se solapan 0.04 S para tapar el pedicelo. */
    private static final float CEPH_BACK = -0.02f;
    private static final float ABD_FRONT = 0.02f;
    /** El abdomen se apoya un poco mas alto que el cefalotorax. */
    private static final float ABD_LIFT = 0.01f;

    private static final float[] HIP_FWD = {0.36f, 0.26f, 0.16f, 0.06f};
    private static final float[] HIP_SIDE = {0.07f, 0.10f, 0.10f, 0.08f};
    // Donde apoya cada pie en reposo. Medido contra el largo de pata para no pasarse del alcance.
    private static final float[] REST_FWD = {0.95f, 0.55f, -0.10f, -0.70f};
    private static final float[] REST_SIDE = {0.55f, 0.95f, 0.95f, 0.75f};

    /** Suman 1.28 S; el reposo mas lejano queda en 0.9 S de la cadera, con margen para el paso. */
    private static final float UPPER_LENGTH = 0.62f;
    private static final float LOWER_LENGTH = 0.66f;
    private static final float UPPER_WIDTH = 0.07f;
    private static final float LOWER_WIDTH = 0.05f;

    static final Anatomy INSTANCE = new Anatomy(
            "wolf_spider",
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/wolf_spider.png"),
            STANCE_HEIGHT,
            HIP_DROP,
            new Anatomy.Lathe(CEPH_LENGTH, CEPH_RING_ALONG, CEPH_RING_WIDTH, CEPH_RING_UP, CEPH_RING_DOWN),
            new Anatomy.Lathe(ABD_LENGTH, ABD_RING_ALONG, ABD_RING_WIDTH, ABD_RING_UP, ABD_RING_DOWN),
            CEPH_BACK,
            ABD_FRONT,
            ABD_LIFT,
            new Anatomy.Legs(HIP_FWD, HIP_SIDE, REST_FWD, REST_SIDE, UPPER_LENGTH, LOWER_LENGTH,
                    UPPER_WIDTH, LOWER_WIDTH, Anatomy.Knee.RAISED),
            new Anatomy.Palps(0.40f, 0.05f, 0.13f, 0.03f, 0.10f, 0.045f),
            Anatomy.Shadow.STANDARD,
            Anatomy.Lod.STANDARD,
            null,
            null);
}
