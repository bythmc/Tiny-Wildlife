package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Proporciones de la arana cueverina: cefalotorax chico, abdomen globoso (el doble de largo que el cefalotorax) y
 * patas que duplican el largo del cuerpo. Cuelga de un hilo que sale del extremo trasero del abdomen.
 *
 * Los perfiles de anillos salen de las siluetas de las hojas de vistas. El primer anillo del abdomen se achica a
 * mano hasta entrar bajo el ultimo del cefalotorax (90 %): el frente del abdomen no lleva tapa y sin eso se ve
 * hueco en la union.
 */
final class CaveWeaverAnatomy {
    private CaveWeaverAnatomy() {
    }

    /** Patas largas para el cuerpo: se apoya alto, con el vientre bien despegado de la superficie. */
    private static final float STANCE_HEIGHT = 0.38f;
    private static final float HIP_DROP = 0.03f;

    private static final float CEPH_LENGTH = 0.36f;
    private static final float ABD_LENGTH = 0.64f;
    private static final float[] CEPH_RING_ALONG = {0.1692f, 0.1008f, 0.0000f, -0.1008f, -0.1692f};
    private static final float[] CEPH_RING_WIDTH = {0.0450f, 0.0950f, 0.1250f, 0.1100f, 0.0550f};
    private static final float[] CEPH_RING_UP = {0.0350f, 0.0650f, 0.0950f, 0.0750f, 0.0250f};
    private static final float[] CEPH_RING_DOWN = {0.0850f, 0.0750f, 0.0950f, 0.0850f, 0.0650f};

    private static final float[] ABD_RING_ALONG = {0.3008f, 0.1792f, 0.0000f, -0.1792f, -0.3008f};
    private static final float[] ABD_RING_WIDTH = {0.0495f, 0.1950f, 0.2600f, 0.2250f, 0.1050f};
    private static final float[] ABD_RING_UP = {0.0225f, 0.1850f, 0.2450f, 0.2050f, 0.1050f};
    private static final float[] ABD_RING_DOWN = {0.0585f, 0.1850f, 0.2450f, 0.2050f, 0.1050f};

    private static final float CEPH_BACK = -0.02f;
    private static final float ABD_FRONT = 0.02f;
    private static final float ABD_LIFT = 0.0f;

    private static final float[] HIP_FWD = {0.30f, 0.22f, 0.14f, 0.06f};
    private static final float[] HIP_SIDE = {0.07f, 0.10f, 0.10f, 0.08f};
    // Sobre una superficie las patas se abren en rueda. El reposo mas lejano queda a ~1.4 S de la cadera,
    // con margen bajo el 85 % del alcance (1.7 S) para que el cuerpo avance antes del paso.
    private static final float[] REST_FWD = {1.2f, 0.75f, -0.3f, -1.0f};
    private static final float[] REST_SIDE = {0.9f, 1.2f, 1.2f, 0.9f};

    /** Suman 2.0 S. */
    private static final float UPPER_LENGTH = 0.95f;
    private static final float LOWER_LENGTH = 1.05f;
    private static final float UPPER_WIDTH = 0.085f;
    private static final float LOWER_WIDTH = 0.060f;

    // Colgada, las patas se abren en canasta alrededor del hilo: las de atras suben hacia el hilo y las de adelante
    // cuelgan hacia abajo. Alcance de ~1.5 S de 2.0: las rodillas se arquean sin que la pata quede recta.
    private static final float[] HANG_FWD = {1.3f, 0.75f, -0.65f, -1.3f};
    private static final float[] HANG_SIDE = {0.95f, 1.35f, 1.35f, 0.95f};
    private static final float[] HANG_LIFT = {0.10f, 0.15f, 0.15f, 0.10f};

    /** Distancia del centro del cuerpo al punto donde sale el hilo (anillo de la cola del abdomen). */
    private static final float TAIL_AHEAD = -(ABD_FRONT - ABD_LENGTH * 0.5f + ABD_RING_ALONG[4]);

    static final Anatomy INSTANCE = new Anatomy(
            "cave_weaver",
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/cave_weaver.png"),
            STANCE_HEIGHT,
            HIP_DROP,
            new Anatomy.Lathe(CEPH_LENGTH, CEPH_RING_ALONG, CEPH_RING_WIDTH, CEPH_RING_UP, CEPH_RING_DOWN),
            new Anatomy.Lathe(ABD_LENGTH, ABD_RING_ALONG, ABD_RING_WIDTH, ABD_RING_UP, ABD_RING_DOWN),
            CEPH_BACK,
            ABD_FRONT,
            ABD_LIFT,
            new Anatomy.Legs(HIP_FWD, HIP_SIDE, REST_FWD, REST_SIDE, UPPER_LENGTH, LOWER_LENGTH,
                    UPPER_WIDTH, LOWER_WIDTH, Anatomy.Knee.RAISED),
            new Anatomy.Palps(0.30f, 0.03f, 0.10f, 0.02f, 0.06f, 0.03f),
            Anatomy.Shadow.STANDARD,
            Anatomy.Lod.STANDARD,
            null,
            new Anatomy.Dangle(HANG_FWD, HANG_SIDE, HANG_LIFT, TAIL_AHEAD));
}
