package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Proporciones de la arana arenera: cuerpo muy plano, con el cefalotorax chato y ancho (casi tan ancho como largo) y
 * el abdomen oval, los dos de alto ~1/3 de su largo, y patas abiertas a los costados (andar de cangrejo).
 * Todo en largos de cuerpo (S), como las otras anatomias.
 *
 * Los perfiles de anillos salen de las siluetas de las hojas de vistas, con el largo fijado por la anatomia y el alto en
 * 1/3 del largo. En los anillos de los extremos el eje queda bajo la mitad del alto (domo arriba, base plana).
 * El primer anillo del abdomen se achica al 90 % del ultimo del cefalotorax: el frente del abdomen no lleva tapa y sin
 * eso se ve hueco en la union.
 */
final class SandSpiderAnatomy {
    private SandSpiderAnatomy() {
    }

    /** Igual que body_length de sand_spider.json: solo sirve para fijar el nivel de detalle en bloques. */
    private static final float NOMINAL_BODY_LENGTH = 0.26f;

    /**
     * Altura del centro del cuerpo sobre el suelo. El vientre del abdomen (bajo el eje hasta 0.069) queda a ~0.01 S
     * del suelo y el del cefalotorax (hasta 0.046) a ~0.024 S: el cuerpo no flota y no se mete en el bloque.
     */
    private static final float STANCE_HEIGHT = 0.07f;
    /** Las coxas salen apenas por debajo del eje: con el cuerpo tan bajo, 0.02 deja la cadera a 0.05 S del suelo. */
    private static final float HIP_DROP = 0.02f;

    private static final float CEPH_LENGTH = 0.45f;
    private static final float ABD_LENGTH = 0.55f;
    private static final float[] CEPH_RING_ALONG = {0.2115f, 0.1260f, 0.0000f, -0.1260f, -0.2115f};
    private static final float[] CEPH_RING_WIDTH = {0.0663f, 0.1168f, 0.2165f, 0.1593f, 0.0693f};
    private static final float[] CEPH_RING_UP = {0.0193f, 0.0635f, 0.1010f, 0.0796f, 0.0166f};
    private static final float[] CEPH_RING_DOWN = {0.0450f, 0.0370f, 0.0463f, 0.0450f, 0.0303f};

    private static final float[] ABD_RING_ALONG = {0.2585f, 0.1540f, 0.0000f, -0.1540f, -0.2585f};
    private static final float[] ABD_RING_WIDTH = {0.0624f, 0.1411f, 0.1698f, 0.1321f, 0.0377f};
    private static final float[] ABD_RING_UP = {0.0149f, 0.0907f, 0.1131f, 0.0725f, 0.0207f};
    private static final float[] ABD_RING_DOWN = {0.0273f, 0.0689f, 0.0689f, 0.0605f, 0.0451f};

    /** Pivotes sobre el eje del cuerpo; se solapan 0.04 S para tapar el pedicelo (igual que las otras). */
    private static final float CEPH_BACK = -0.02f;
    private static final float ABD_FRONT = 0.02f;
    /** Como en la lobo: sin esto el fondo del abdomen roza el suelo al bajar la cola en la carrera. */
    private static final float ABD_LIFT = 0.01f;

    // Caderas sobre el cefalotorax (el centro del cefalotorax esta en 0.205 S del centro del cuerpo y llega de -0.006 a
    // 0.417). Lateral al 70-75 % del medio ancho en cada posicion, para que salgan de debajo del caparazon.
    private static final float[] HIP_FWD = {0.32f, 0.24f, 0.16f, 0.08f};
    private static final float[] HIP_SIDE = {0.09f, 0.13f, 0.14f, 0.12f};
    // Pies en reposo, casi perpendiculares al eje: el par delantero apunta adelante y afuera, el trasero atras y afuera.
    // El mas lejano queda a ~1.07 S de su cadera, bajo el 85 % del alcance (1.55 S) que deja margen al paso.
    private static final float[] REST_FWD = {0.58f, 0.24f, -0.08f, -0.44f};
    private static final float[] REST_SIDE = {1.05f, 1.18f, 1.18f, 1.05f};

    /** Suman 1.55 S (a probar). Con el pie a ~1.1 S la rodilla se aparta ~0.5 S de la linea cadera-pie. */
    private static final float UPPER_LENGTH = 0.75f;
    private static final float LOWER_LENGTH = 0.80f;
    private static final float UPPER_WIDTH = 0.06f;
    private static final float LOWER_WIDTH = 0.04f;

    /**
     * Rodillas bajas: con la pata abierta al costado "afuera" casi no dobla, asi que el par delantero se dobla hacia
     * adelante y el trasero hacia atras, con casi nada hacia arriba (la rodilla queda ~0.08 S sobre la cadera).
     * Con 0 hacia arriba la rodilla podria meterse en el suelo.
     */
    private static final Anatomy.Knee KNEE = new Anatomy.Knee(new float[] {1f, 0.5f, -0.5f, -1f}, 0.15f, 0.2f);

    /** Chata: cubre el cuerpo (de -0.53 a 0.42 S, centro en -0.06) y nada mas; la textura es mas tenue que la comun. */
    private static final Anatomy.Shadow SHADOW = new Anatomy.Shadow(
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/sand_spider_shadow.png"), 0.52f, 0.30f, -0.06f);

    /** 10 y 24 bloques para un individuo de tamano 1; los demas escalan con su tamano, como en las otras. */
    private static final Anatomy.Lod LOD =
            Anatomy.Lod.atBlocks(10f, 24f, NOMINAL_BODY_LENGTH * (UPPER_LENGTH + LOWER_LENGTH));

    /**
     * Enterrada al 100 %: el centro del cuerpo queda a 0.14 S bajo el suelo (apoyo 0.07 mas 0.21), el cefalotorax
     * cabecea 0.3 rad (17 grados) hacia arriba y el abdomen 0.4 hacia abajo. Asoma apenas la parte de arriba del
     * caparazon con los ojos en el borde de adelante, ~0.02 S sobre el suelo, y el abdomen queda bajo el plano (su
     * punto mas alto a -0.09 S). Elegida entre cuatro en una vista previa: con 0.12 S, 0.5 rad la cabeza subia 0.17 S y
     * parecia de vibora; con 0.315 S, 0.75 rad casi no se veia; 0.17, 0.4 y 0.19, 0.35 dejaban los ojos a 0.09 y 0.05 S.
     */
    private static final Anatomy.Burrow BURROW = new Anatomy.Burrow(0.21f, 0.3f, -0.4f);

    static final Anatomy INSTANCE = new Anatomy(
            "sand_spider",
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/sand_spider.png"),
            STANCE_HEIGHT,
            HIP_DROP,
            new Anatomy.Lathe(CEPH_LENGTH, CEPH_RING_ALONG, CEPH_RING_WIDTH, CEPH_RING_UP, CEPH_RING_DOWN),
            new Anatomy.Lathe(ABD_LENGTH, ABD_RING_ALONG, ABD_RING_WIDTH, ABD_RING_UP, ABD_RING_DOWN),
            CEPH_BACK,
            ABD_FRONT,
            ABD_LIFT,
            new Anatomy.Legs(HIP_FWD, HIP_SIDE, REST_FWD, REST_SIDE, UPPER_LENGTH, LOWER_LENGTH,
                    UPPER_WIDTH, LOWER_WIDTH, KNEE),
            // Cortos: el frente del cefalotorax llega a 0.417 S y apenas 0.13 S de ancho.
            new Anatomy.Palps(0.38f, 0.04f, 0.09f, 0.03f, 0.03f, 0.04f),
            SHADOW,
            LOD,
            BURROW,
            null);
}
