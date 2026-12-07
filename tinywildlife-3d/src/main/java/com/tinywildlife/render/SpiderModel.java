package com.tinywildlife.render;

import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Angles;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.Gait;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.SilkLine;
import com.tinywildlife.creature.Surfaces;
import net.minecraft.util.Mth;

/**
 * Arma la arana con dos cuerpos torneados y articulados (cefalotorax y abdomen, cada uno con su pivote) y cintas
 * para las patas que siempre miran a la camara por su eje. De cada cuerpo se dibujan solo las caras que miran a
 * la camara. Las rodillas salen de una cinematica inversa de dos huesos.
 * Todo se arma sobre el marco del cuerpo (adelante, derecha, arriba) y no sobre el eje vertical del mundo, asi
 * la misma malla sirve en el suelo, en una pared o en un techo, o colgada de un hilo.
 * Las proporciones vienen de la anatomia de la especie. Una arana que cuelga mezcla, pata por pata, entre los
 * pies apoyados de la marcha y una postura de patas sueltas, y dibuja el hilo hasta el techo.
 */
final class SpiderModel {
    static final int LOD_FULL = 0;
    static final int LOD_SIMPLE = 1;
    static final int LOD_BODY_ONLY = 2;

    // Oscurecido por cara segun hacia donde mira respecto del "arriba" del cuerpo: 1.0 hacia arriba, 0.82 de costado
    // y ~0.64 hacia abajo. Medido contra el cuerpo, no contra el mundo: en un techo el dorso no queda mas oscuro.
    private static final float SHADE_SIDE = 0.82f;
    private static final float SHADE_RANGE = 0.18f;
    private static final float SHADE_MIN = 0.6f;
    private static final float CAP_SHADE = 0.85f;

    private static final float[] SECTOR_SIN = new float[Anatomy.SECTORS];
    private static final float[] SECTOR_COS = new float[Anatomy.SECTORS];

    static {
        for (int k = 0; k < Anatomy.SECTORS; k++) {
            float angle = k * Angles.TAU / Anatomy.SECTORS;
            SECTOR_SIN[k] = Mth.sin(angle);
            SECTOR_COS[k] = Mth.cos(angle);
        }
    }

    /** Cabeceo lento y desparejo del cuerpo, para que quieta no parezca congelada. */
    // Enterrandose o saliendo.
    /** Con mas de esto el abdomen esta bajo el suelo: solo se dibuja la cabeza (el cefalotorax). */
    private static final float BURIED_HEAD_ONLY = 0.995f;
    /** Con mas de esto las patas y los palpos quedan bajo el suelo: no se dibujan. */
    private static final float BURIED_LIMBS_HIDDEN = 0.8f;
    private static final float BURY_SHAKE = 0.035f;
    private static final float BURY_SHAKE_RATE = 1.2f;
    /** Las patas barren hacia atras y adentro: cuando empieza cada grupo y cuanto tarda en terminar (en enterrada). */
    private static final float LEG_TUCK_START = 0.05f;
    private static final float LEG_TUCK_STAGGER = 0.2f;
    private static final float LEG_TUCK_SPAN = 0.45f;
    private static final float LEG_TUCK_BACK = 0.45f;
    private static final float LEG_TUCK_IN = 0.14f;
    private static final float LEG_TUCK_DEPTH = 0.30f;
    private static final float LEG_TUCK_NOISE = 0.12f;
    private static final float LEG_TUCK_NOISE_RATE = 0.6f;
    private static final float POSTURE_NOISE_PITCH = 0.03f;
    private static final float POSTURE_NOISE_RATE = 0.1f;

    /**
     * Medio ancho minimo de una pata por bloque de distancia: ~2 px de ancho total con 1080p y 70 grados.
     * Se ensancha como mucho 2.5 veces para que de lejos no parezcan palos.
     */
    private static final float MIN_LEG_HALF_WIDTH_PER_BLOCK = 0.0012f;
    private static final float MAX_LEG_WIDENING = 2.5f;

    /** La sombra de contacto (medidas en la anatomia) apoya la arana en la superficie y la hace visible. */
    private static final float SHADOW_LIFT = 0.004f;

    /** Red de seguridad: si un pie quedo mas lejos que la pata, se acerca a la cadera en vez de estirar la pata. */
    private static final float MAX_VISIBLE_REACH = 0.98f;

    private static final float BREATH_AMPLITUDE = 0.012f;
    private static final float BREATH_RATE = 0.09f;
    private static final float TREMOR_RATE = 0.35f;
    private static final float TREMOR_AMOUNT = 0.025f;
    /** En movimiento los palpos casi no tiemblan; al acecho, si. */
    private static final float TREMOR_MOVING_SCALE = 0.4f;
    private static final float FORELEG_RAISE = 0.10f;
    private static final float FORELEG_RAISE_RATE = 0.12f;

    // Postura colgada.
    /** Con las patas recogidas el alcance queda en 45 % y los pies suben hacia el dorso. */
    private static final float CURL_SHRINK = 0.55f;
    private static final float CURL_LIFT = 0.35f;
    private static final float LEG_WOBBLE = 0.16f;
    private static final float LEG_WOBBLE_RATE = 0.03f;
    /** Cada individuo abre sus patas a su manera: desviacion fija por pata, para que no salgan en estrella pareja. */
    private static final float LEG_SPLAY_VARIATION = 0.22f;
    /** Las patas se quedan un poco atras del balanceo: ~5 ticks de retraso, sin pasar de 0.4 S. */
    private static final float LEG_TRAIL_TICKS = 5f;
    private static final float LEG_TRAIL_MAX = 0.4f;
    /** De a ratos una pata tantea el aire: sube cuando su ruido pasa de este umbral. */
    private static final float LEG_TWITCH_THRESHOLD = 0.55f;
    private static final float LEG_TWITCH_LIFT = 1.2f;
    private static final float LEG_TWITCH_RATE = 0.04f;
    private static final float HANG_BREATH_SCALE = 0.5f;
    /** Al aterrizar el cuerpo baja hasta un 40 % de su altura de apoyo y vuelve. */
    private static final float LAND_SQUASH_DEPTH = 0.4f;
    /** Cayendo, las patas manotean: mas abiertas, mas arriba y con un temblor rapido y amplio. */
    private static final float FALL_REACH = 1.25f;
    private static final float FALL_LIFT = 0.5f;
    private static final float LEG_FLAIL = 0.45f;
    private static final float LEG_FLAIL_RATE = 0.22f;
    private static final float KNEE_DANGLE_OUTWARD = 0.8f;
    private static final float KNEE_DANGLE_DORSAL = 0.5f;
    private static final float KNEE_DANGLE_SAG = 0.8f;
    private static final float BLEND_EPSILON = 0.001f;

    // Hilo: ~1 px de ancho en pantalla a 1080p, y no mas de tres veces el grosor real.
    private static final float THREAD_HALF_WIDTH = 0.005f;
    private static final float THREAD_MIN_HALF_WIDTH_PER_BLOCK = 0.0009f;
    private static final float THREAD_MAX_WIDENING = 3f;

    private final float[] quad = new float[12];
    private final float[] ringPoints = new float[Anatomy.RING_COUNT * Anatomy.SECTORS * 3];
    private final float[] ringCenters = new float[Anatomy.RING_COUNT * 3];
    private final float[] capUv = new float[8];
    private final float[] knee = new float[3];
    private final double[] footWorld = new double[3];
    private final float[] tip = new float[3];
    // Ejes: adelante (0-2), derecha (3-5) y arriba (6-8). "base" es el del cuerpo; las otras dos, las de cada parte.
    private final float[] base = new float[9];
    private final float[] cephAxes = new float[9];
    private final float[] abdAxes = new float[9];

    /** La sombra va sobre la superficie real (marco logico), no sobre el cuerpo que se dibuja en una esquina. */
    void drawShadow(Emitter em, Creature c, float partialTick, float sx, float sy, float sz) {
        float s = c.size;
        Anatomy.Shadow shadow = c.species.anatomy().shadow();
        float fx = c.forward[0];
        float fy = c.forward[1];
        float fz = c.forward[2];
        float nx = Surfaces.NX[c.normal];
        float ny = Surfaces.NY[c.normal];
        float nz = Surfaces.NZ[c.normal];
        // derecha = adelante x normal
        float rx = fy * nz - fz * ny;
        float ry = fz * nx - fx * nz;
        float rz = fx * ny - fy * nx;

        float cx = sx + fx * s * shadow.offset() + nx * SHADOW_LIFT;
        float cy = sy + fy * s * shadow.offset() + ny * SHADOW_LIFT;
        float cz = sz + fz * s * shadow.offset() + nz * SHADOW_LIFT;
        float hl = s * shadow.halfLength();
        float hw = s * shadow.halfWidth();
        // delante-izquierda, atras-izquierda, atras-derecha, delante-derecha: antihorario visto desde la normal
        quad[0] = cx + fx * hl - rx * hw;
        quad[1] = cy + fy * hl - ry * hw;
        quad[2] = cz + fz * hl - rz * hw;
        quad[3] = cx - fx * hl - rx * hw;
        quad[4] = cy - fy * hl - ry * hw;
        quad[5] = cz - fz * hl - rz * hw;
        quad[6] = cx - fx * hl + rx * hw;
        quad[7] = cy - fy * hl + ry * hw;
        quad[8] = cz - fz * hl + rz * hw;
        quad[9] = cx + fx * hl + rx * hw;
        quad[10] = cy + fy * hl + ry * hw;
        quad[11] = cz + fz * hl + rz * hw;
        em.shadowQuad(quad);
    }

    /**
     * (ox, oy, oz): punto de contacto del cuerpo dibujado, relativo a la camara. Si esta colgada, es el extremo
     * del hilo, que es donde sale la cola del abdomen.
     */
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz,
              double camX, double camY, double camZ, float dist, int lod) {
        final Anatomy a = c.species.anatomy();
        final float s = c.size;
        baseFrame(c, partialTick);
        float time = c.age + partialTick;
        final Anatomy.Burrow burrow = a.burrow();
        final float buried = burrow == null ? 0f : Mth.lerp(partialTick, c.prevBuried, c.buried);
        float breath = s * BREATH_AMPLITUDE * Noise.smooth(c.noiseSeed, time * BREATH_RATE);
        float cx;
        float cy;
        float cz;
        if (c.isDangling()) {
            // El cuerpo cuelga hacia adelante desde la cola: el centro queda a tailAhead del extremo del hilo.
            float ahead = s * a.dangle().tailAhead() + breath * HANG_BREATH_SCALE;
            cx = ox + base[0] * ahead;
            cy = oy + base[1] * ahead;
            cz = oz + base[2] * ahead;
        } else {
            float squash = c.landTicks > 0 ? Math.min(1f, (c.landTicks - partialTick) / Creature.LAND_SQUASH_TICKS) : 0f;
            float lift = s * a.stanceHeight() * (1f - LAND_SQUASH_DEPTH * Math.max(0f, squash)) + breath;
            float shake = 0f;
            if (buried > 0f) {
                // Hundido bajo el suelo; a medio camino vibra de lado a lado (nada, 0 y 1, en los extremos).
                lift -= s * burrow.sink() * buried;
                shake = s * BURY_SHAKE * 4f * buried * (1f - buried)
                        * Noise.smooth(c.noiseSeed + 307L, time * BURY_SHAKE_RATE);
            }
            cx = ox + base[6] * lift + base[3] * shake;
            cy = oy + base[7] * lift + base[4] * shake;
            cz = oz + base[8] * lift + base[5] * shake;
        }

        float headYaw = Mth.lerp(partialTick, c.prevHeadYaw, c.headYaw);
        float headPitch = Mth.lerp(partialTick, c.prevHeadPitch, c.headPitch)
                + POSTURE_NOISE_PITCH * Noise.smooth(c.noiseSeed + 101L, time * POSTURE_NOISE_RATE);
        float abdomenYaw = Mth.lerp(partialTick, c.prevAbdomenYaw, c.abdomenYaw);
        // En el abdomen el eje "adelante" apunta hacia el pedicelo: para subirlo hay que bajar ese extremo.
        float abdomenPitch = Mth.lerp(partialTick, c.prevAbdomenPitch, c.abdomenPitch)
                + POSTURE_NOISE_PITCH * Noise.smooth(c.noiseSeed + 211L, time * POSTURE_NOISE_RATE);
        if (buried > 0f) {
            headPitch += buried * burrow.headPitch();
            abdomenPitch += buried * burrow.abdomenPitch();
        }
        partFrame(headYaw, headPitch, cephAxes);
        partFrame(abdomenYaw, -abdomenPitch, abdAxes);

        boolean headOnly = buried >= BURIED_HEAD_ONLY;
        if (headOnly && lod != LOD_FULL) {
            // Enterrada y lejos: la cabeza no se distingue, queda solo el monticulo.
            return;
        }
        drawBody(em, a, s, cx, cy, cz, headOnly);
        if (c.silk != null) {
            drawThread(em, c, ox, oy, oz, camX, camY, camZ, dist);
        }
        if (lod == LOD_BODY_ONLY || buried >= BURIED_LIMBS_HIDDEN) {
            return;
        }
        drawLegs(em, c, a, partialTick, s, cx, cy, cz, time, camX, camY, camZ, lod, dist, buried);
        if (lod == LOD_FULL) {
            drawPalps(em, c, a, s, cx, cy, cz, time);
        }
    }

    /** Marco del cuerpo interpolado entre ticks: adelante ortogonalizado contra "arriba", derecha = adelante x arriba. */
    private void baseFrame(Creature c, float partialTick) {
        for (int i = 0; i < 3; i++) {
            base[i] = Mth.lerp(partialTick, c.prevVisualForward[i], c.visualForward[i]);
            base[6 + i] = Mth.lerp(partialTick, c.prevVisualUp[i], c.visualUp[i]);
        }
        normalize(base, 6);
        float dot = base[0] * base[6] + base[1] * base[7] + base[2] * base[8];
        base[0] -= base[6] * dot;
        base[1] -= base[7] * dot;
        base[2] -= base[8] * dot;
        normalize(base, 0);
        base[3] = base[1] * base[8] - base[2] * base[7];
        base[4] = base[2] * base[6] - base[0] * base[8];
        base[5] = base[0] * base[7] - base[1] * base[6];
    }

    /** Ejes de una parte: giro (yaw) alrededor del "arriba" del cuerpo y cabeceo (pitch, positivo = nariz arriba). */
    private void partFrame(float yaw, float pitch, float[] out) {
        float cy = Mth.cos(yaw);
        float sy = Mth.sin(yaw);
        float cp = Mth.cos(pitch);
        float sp = Mth.sin(pitch);
        for (int i = 0; i < 3; i++) {
            float f1 = base[i] * cy + base[3 + i] * sy;
            float r1 = base[3 + i] * cy - base[i] * sy;
            out[i] = f1 * cp + base[6 + i] * sp;
            out[3 + i] = r1;
            out[6 + i] = base[6 + i] * cp - f1 * sp;
        }
    }

    private static void normalize(float[] v, int offset) {
        float len = Mth.sqrt(v[offset] * v[offset] + v[offset + 1] * v[offset + 1] + v[offset + 2] * v[offset + 2]);
        if (len > 1e-6f) {
            v[offset] /= len;
            v[offset + 1] /= len;
            v[offset + 2] /= len;
        }
    }

    /** Con headOnly (enterrada del todo) solo se dibuja el cefalotorax: lo unico que asoma. */
    private void drawBody(Emitter em, Anatomy a, float s, float cx, float cy, float cz, boolean headOnly) {
        // Cefalotorax: el pivote queda atras y el cuerpo crece hacia adelante.
        Anatomy.Lathe ceph = a.cephalothorax();
        float cephHalf = s * ceph.length() * 0.5f;
        float pivotX = cx + base[0] * s * a.cephBack();
        float pivotY = cy + base[1] * s * a.cephBack();
        float pivotZ = cz + base[2] * s * a.cephBack();
        drawLathe(em, s,
                pivotX + cephAxes[0] * cephHalf, pivotY + cephAxes[1] * cephHalf, pivotZ + cephAxes[2] * cephHalf,
                cephAxes, ceph, AtlasRects.CEPHALOTHORAX, 0, 1, AtlasRects.CEPHALOTHORAX_FRONT_CAP, true);
        if (headOnly) {
            return;
        }

        // Abdomen: el pivote queda adelante y el cuerpo cuelga hacia atras.
        Anatomy.Lathe abdomen = a.abdomen();
        float abdHalf = s * abdomen.length() * 0.5f;
        pivotX = cx + base[0] * s * a.abdFront() + base[6] * s * a.abdLift();
        pivotY = cy + base[1] * s * a.abdFront() + base[7] * s * a.abdLift();
        pivotZ = cz + base[2] * s * a.abdFront() + base[8] * s * a.abdLift();
        drawLathe(em, s,
                pivotX - abdAxes[0] * abdHalf, pivotY - abdAxes[1] * abdHalf, pivotZ - abdAxes[2] * abdHalf,
                abdAxes, abdomen, AtlasRects.ABDOMEN, Anatomy.RING_COUNT - 1, -1, AtlasRects.ABDOMEN_BACK_CAP, true);
    }

    /**
     * Cuerpo de revolucion de 8 lados: en cada anillo el sector k sale a k * 45 grados desde "arriba" hacia la
     * derecha. Los vertices en los ejes (arriba, derecha, abajo, izquierda) hacen que de arriba y de costado la
     * silueta sea la del perfil. Una cara se dibuja solo si mira hacia la camara.
     * La tapa (frente del cefalotorax o cola del abdomen) usa la vista frontal o trasera del sprite.
     */
    private void drawLathe(Emitter em, float s, float cx, float cy, float cz, float[] axes,
                           Anatomy.Lathe lathe, AtlasRects.Skin skin, int capRing, int capFacing,
                           AtlasRects.Rect capRect, boolean faces) {
        float fx = axes[0], fy = axes[1], fz = axes[2];
        float rx = axes[3], ry = axes[4], rz = axes[5];
        float ux = axes[6], uy = axes[7], uz = axes[8];
        int sectors = Anatomy.SECTORS;
        float[] along = lathe.along();
        float[] width = lathe.width();
        float[] up = lathe.up();
        float[] down = lathe.down();

        for (int i = 0; i < Anatomy.RING_COUNT; i++) {
            float a = along[i] * s;
            int c = i * 3;
            ringCenters[c] = cx + fx * a;
            ringCenters[c + 1] = cy + fy * a;
            ringCenters[c + 2] = cz + fz * a;
            for (int k = 0; k < sectors; k++) {
                float sideOffset = width[i] * s * SECTOR_SIN[k];
                float cos = SECTOR_COS[k];
                float upOffset = (cos >= 0f ? up[i] : down[i]) * s * cos;
                int o = (i * sectors + k) * 3;
                ringPoints[o] = ringCenters[c] + rx * sideOffset + ux * upOffset;
                ringPoints[o + 1] = ringCenters[c + 1] + ry * sideOffset + uy * upOffset;
                ringPoints[o + 2] = ringCenters[c + 2] + rz * sideOffset + uz * upOffset;
            }
        }

        if (faces) {
            for (int j = 0; j < Anatomy.RING_COUNT - 1; j++) {
                for (int k = 0; k < sectors; k++) {
                    latheFace(em, j, k, (k + 1) % sectors, skin.cell(j, k));
                }
            }
        }
        if (capRing >= 0) {
            drawCap(em, s, capRing, capFacing, axes, up[capRing], down[capRing], capRect);
        }
    }

    /** Cara entre los anillos j y j+1, sectores k y k1. Orden: (anillo j, k), (j, k1), (j+1, k1), (j+1, k). */
    private void latheFace(Emitter em, int j, int k, int k1, AtlasRects.Rect uv) {
        int sectors = Anatomy.SECTORS;
        copyPoint(0, (j * sectors + k) * 3);
        copyPoint(3, (j * sectors + k1) * 3);
        copyPoint(6, ((j + 1) * sectors + k1) * 3);
        copyPoint(9, ((j + 1) * sectors + k) * 3);

        float e1x = quad[3] - quad[0];
        float e1y = quad[4] - quad[1];
        float e1z = quad[5] - quad[2];
        float e2x = quad[9] - quad[0];
        float e2y = quad[10] - quad[1];
        float e2z = quad[11] - quad[2];
        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;

        float mx = 0.25f * (quad[0] + quad[3] + quad[6] + quad[9]);
        float my = 0.25f * (quad[1] + quad[4] + quad[7] + quad[10]);
        float mz = 0.25f * (quad[2] + quad[5] + quad[8] + quad[11]);
        // Hacia afuera: el lado donde queda el centro de la cara respecto del eje de esos dos anillos.
        float outX = mx - 0.5f * (ringCenters[j * 3] + ringCenters[(j + 1) * 3]);
        float outY = my - 0.5f * (ringCenters[j * 3 + 1] + ringCenters[(j + 1) * 3 + 1]);
        float outZ = mz - 0.5f * (ringCenters[j * 3 + 2] + ringCenters[(j + 1) * 3 + 2]);
        if (nx * outX + ny * outY + nz * outZ < 0f) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        // La camara esta en el origen: la cara se ve si su normal apunta hacia ahi.
        if (-(nx * mx + ny * my + nz * mz) <= 0f) {
            return;
        }
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-12f) {
            return;
        }
        float facing = (nx * base[6] + ny * base[7] + nz * base[8]) / len;
        float shade = Mth.clamp(SHADE_SIDE + SHADE_RANGE * facing, SHADE_MIN, 1f);
        em.quad(quad, uv, shade);
    }

    /** Tapa del extremo: abanico de 8 triangulos desde el centro del anillo, con la vista frontal o trasera. */
    private void drawCap(Emitter em, float s, int ring, int facing, float[] axes,
                         float up, float down, AtlasRects.Rect rect) {
        int sectors = Anatomy.SECTORS;
        int c = ring * 3;
        float outward = axes[0] * facing * -ringCenters[c]
                + axes[1] * facing * -ringCenters[c + 1]
                + axes[2] * facing * -ringCenters[c + 2];
        if (outward <= 0f) {
            return;
        }
        float upSize = up * s;
        float total = (up + down) * s;
        float centerV = rect.v0() + (rect.v1() - rect.v0()) * (upSize / total);
        float centerU = 0.5f * (rect.u0() + rect.u1());
        for (int k = 0; k < sectors; k++) {
            int k1 = (k + 1) % sectors;
            quad[0] = ringCenters[c];
            quad[1] = ringCenters[c + 1];
            quad[2] = ringCenters[c + 2];
            copyPoint(3, (ring * sectors + k) * 3);
            copyPoint(6, (ring * sectors + k1) * 3);
            quad[9] = ringCenters[c];
            quad[10] = ringCenters[c + 1];
            quad[11] = ringCenters[c + 2];
            capUv[0] = centerU;
            capUv[1] = centerV;
            capUv(2, k, facing, up, down, total / s, rect);
            capUv(4, k1, facing, up, down, total / s, rect);
            capUv[6] = centerU;
            capUv[7] = centerV;
            em.quadUv(quad, capUv, CAP_SHADE);
        }
    }

    /**
     * Uv de un vertice de la tapa. Visto de frente, la derecha del animal queda a la izquierda de la imagen;
     * visto de atras, a la derecha.
     */
    private void capUv(int slot, int sector, int facing, float up, float down, float total, AtlasRects.Rect rect) {
        float horizontal = 0.5f - 0.5f * facing * SECTOR_SIN[sector];
        float cos = SECTOR_COS[sector];
        float y = (cos >= 0f ? up : down) * cos;
        float vertical = (up - y) / total;
        capUv[slot] = rect.u0() + (rect.u1() - rect.u0()) * horizontal;
        capUv[slot + 1] = rect.v0() + (rect.v1() - rect.v0()) * vertical;
    }

    private void copyPoint(int target, int source) {
        quad[target] = ringPoints[source];
        quad[target + 1] = ringPoints[source + 1];
        quad[target + 2] = ringPoints[source + 2];
    }

    private void drawLegs(Emitter em, Creature c, Anatomy a, float partialTick, float s,
                          float cx, float cy, float cz, float time,
                          double camX, double camY, double camZ, int lod, float dist, float buried) {
        Anatomy.Legs legs = a.legs();
        float upper = s * legs.upper();
        float lower = s * legs.lower();
        float hipDrop = s * a.hipDrop();
        boolean stalking = c.isStalking();
        float normalX = Surfaces.NX[c.normal];
        float normalY = Surfaces.NY[c.normal];
        float normalZ = Surfaces.NZ[c.normal];
        // 1 = pies apoyados (marcha), 0 = patas sueltas de la que cuelga; en el medio, una mezcla pata por pata.
        float blend = Mth.lerp(partialTick, c.prevSurfaceBlend, c.surfaceBlend);
        boolean useGait = blend > BLEND_EPSILON;
        boolean usePose = blend < 1f - BLEND_EPSILON && a.dangle() != null;
        boolean dangling = c.isDangling();

        for (int leg = 0; leg < Gait.LEGS; leg++) {
            int along = leg & 3;
            float side = leg < 4 ? -1f : 1f;

            // Las caderas van pegadas al cefalotorax: siguen su giro y su cabeceo.
            float hipFwd = legs.hipFwd()[along] * s;
            float hipSide = legs.hipSide()[along] * s * side;
            float hx = cx + cephAxes[0] * hipFwd + cephAxes[3] * hipSide - cephAxes[6] * hipDrop;
            float hy = cy + cephAxes[1] * hipFwd + cephAxes[4] * hipSide - cephAxes[7] * hipDrop;
            float hz = cz + cephAxes[2] * hipFwd + cephAxes[5] * hipSide - cephAxes[8] * hipDrop;

            float ex = 0f;
            float ey = 0f;
            float ez = 0f;
            if (useGait) {
                c.gait.footPosition(leg, partialTick, normalX, normalY, normalZ, footWorld);
                ex = (float) (footWorld[0] - camX);
                ey = (float) (footWorld[1] - camY);
                ez = (float) (footWorld[2] - camZ);
                if (stalking && along == 0 && !c.gait.isStepping(leg)) {
                    // Al acecho levanta las patas delanteras de a ratos, como tanteando el aire.
                    float raise = s * FORELEG_RAISE
                            * Math.max(0f, Noise.smooth(c.noiseSeed + leg, time * FORELEG_RAISE_RATE));
                    ex += base[6] * raise;
                    ey += base[7] * raise;
                    ez += base[8] * raise;
                }
            }
            if (buried > 0f) {
                // Las patas barren hacia atras y adentro, bajo el cuerpo; un grupo de a una, nunca vecinas a la vez
                // (la pata de al lado y la de enfrente van en el otro grupo). Al salir, apoyan en el orden inverso.
                int group = (along ^ (leg >> 2)) & 1;
                float x = Mth.clamp((buried - LEG_TUCK_START - LEG_TUCK_STAGGER * group) / LEG_TUCK_SPAN, 0f, 1f);
                float tuck = x * x * (3f - 2f * x);
                if (tuck > 0f) {
                    float inward = -side * LEG_TUCK_IN * s;
                    float wobble = LEG_TUCK_NOISE * s
                            * Noise.smooth(c.noiseSeed + 401L + leg, time * LEG_TUCK_NOISE_RATE);
                    float back = LEG_TUCK_BACK * s + wobble;
                    float depth = LEG_TUCK_DEPTH * s;
                    float tx = hx - base[0] * back + cephAxes[3] * inward - base[6] * depth;
                    float ty = hy - base[1] * back + cephAxes[4] * inward - base[7] * depth;
                    float tz = hz - base[2] * back + cephAxes[5] * inward - base[8] * depth;
                    ex = Mth.lerp(tuck, ex, tx);
                    ey = Mth.lerp(tuck, ey, ty);
                    ez = Mth.lerp(tuck, ez, tz);
                }
            }
            if (usePose) {
                hangTip(c, a, leg, s, time, hx, hy, hz, partialTick);
                if (useGait) {
                    ex = Mth.lerp(blend, tip[0], ex);
                    ey = Mth.lerp(blend, tip[1], ey);
                    ez = Mth.lerp(blend, tip[2], ez);
                } else {
                    ex = tip[0];
                    ey = tip[1];
                    ez = tip[2];
                }
            }

            float footDx = ex - hx;
            float footDy = ey - hy;
            float footDz = ez - hz;
            float footDistSq = footDx * footDx + footDy * footDy + footDz * footDz;
            float maxReach = (upper + lower) * MAX_VISIBLE_REACH;
            if (footDistSq > maxReach * maxReach) {
                float pull = maxReach / Mth.sqrt(footDistSq);
                ex = hx + footDx * pull;
                ey = hy + footDy * pull;
                ez = hz + footDz * pull;
            }

            if (lod == LOD_SIMPLE) {
                float width = legHalfWidth(0.5f * s * (legs.upperWidth() + legs.lowerWidth()) * 0.5f, dist);
                ribbon(em, hx, hy, hz, ex, ey, ez, width, AtlasRects.LEG_UPPER);
                continue;
            }

            // El polo de la rodilla decide hacia donde se dobla. En el suelo y pegada al techo: el de la anatomia (el
            // "arriba" del cuerpo con un sesgo hacia afuera y, si hace falta, hacia adelante o atras). Colgada suma el arriba del mundo (rodillas altas, como una pata que cuelga)
            // y alterna el lado del dorso de una pata a la siguiente: si todas se doblaran hacia el mismo lado,
            // desde ese lado las patas se verian rectas.
            float outX = cephAxes[3] * side;
            float outY = cephAxes[4] * side;
            float outZ = cephAxes[5] * side;
            if (dangling) {
                float dorsal = (along & 1) == 0 ? KNEE_DANGLE_DORSAL : -KNEE_DANGLE_DORSAL;
                solveKnee(hx, hy, hz, ex, ey, ez, upper, lower,
                        outX * KNEE_DANGLE_OUTWARD + cephAxes[6] * dorsal,
                        outY * KNEE_DANGLE_OUTWARD + cephAxes[7] * dorsal + KNEE_DANGLE_SAG,
                        outZ * KNEE_DANGLE_OUTWARD + cephAxes[8] * dorsal);
            } else {
                Anatomy.Knee bend = legs.knee();
                float forward = bend.fwd()[along];
                solveKnee(hx, hy, hz, ex, ey, ez, upper, lower,
                        outX * bend.out() + cephAxes[0] * forward + cephAxes[6] * bend.up(),
                        outY * bend.out() + cephAxes[1] * forward + cephAxes[7] * bend.up(),
                        outZ * bend.out() + cephAxes[2] * forward + cephAxes[8] * bend.up());
            }
            ribbon(em, hx, hy, hz, knee[0], knee[1], knee[2],
                    legHalfWidth(s * legs.upperWidth() * 0.5f, dist), AtlasRects.LEG_UPPER);
            ribbon(em, knee[0], knee[1], knee[2], ex, ey, ez,
                    legHalfWidth(s * legs.lowerWidth() * 0.5f, dist), AtlasRects.LEG_LOWER);
        }
    }

    /**
     * Donde queda el pie de una pata suelta, relativo a la camara, en "tip". Parte de la postura de la anatomia
     * (que se encoge y sube al recogerse), le suma un temblor lento por pata, un retraso respecto del balanceo
     * y, de a ratos, un tanteo.
     */
    private void hangTip(Creature c, Anatomy a, int leg, float s, float time,
                         float hx, float hy, float hz, float partialTick) {
        Anatomy.Dangle pose = a.dangle();
        int along = leg & 3;
        float side = leg < 4 ? -1f : 1f;
        boolean dangling = c.isDangling();
        boolean falling = c.isFalling();
        float curl = falling ? 0f : Math.max(Mth.lerp(partialTick, c.prevCurl, c.curl), c.restCurl);
        float shrink = falling ? FALL_REACH : 1f - CURL_SHRINK * curl;
        float forward = pose.fwd()[along] * s * shrink;
        float right = pose.side()[along] * s * shrink * side;
        // Colgada, las patas se levantan hacia el dorso al recogerse. Pegada al techo la punta queda justo
        // sobre la superficie (el centro del cuerpo esta a la altura de apoyo sobre ella).
        float lift = dangling ? (pose.lift()[along] + CURL_LIFT * curl + (falling ? FALL_LIFT : 0f)) * s
                : -(a.stanceHeight() - a.hipDrop()) * s;

        long seed = c.noiseSeed + 29L * (leg + 1);
        long fixed = c.noiseSeed + 1009L * (leg + 1);
        float splay = s * LEG_SPLAY_VARIATION;
        forward += splay * Noise.smooth(fixed, 0.5f);
        right += splay * Noise.smooth(fixed + 3L, 0.5f);
        float wobble = s * (falling ? LEG_FLAIL : LEG_WOBBLE);
        float wobbleRate = falling ? LEG_FLAIL_RATE : LEG_WOBBLE_RATE;
        forward += wobble * Noise.smooth(seed, time * wobbleRate);
        right += wobble * Noise.smooth(seed + 5L, time * wobbleRate);
        if (dangling) {
            lift += splay * Noise.smooth(fixed + 7L, 0.5f) + wobble * Noise.smooth(seed + 9L, time * wobbleRate);
        }

        tip[0] = hx + cephAxes[0] * forward + cephAxes[3] * right + cephAxes[6] * lift;
        tip[1] = hy + cephAxes[1] * forward + cephAxes[4] * right + cephAxes[7] * lift;
        tip[2] = hz + cephAxes[2] * forward + cephAxes[5] * right + cephAxes[8] * lift;

        float twitch = Math.max(0f, Noise.smooth(seed + 11L, time * LEG_TWITCH_RATE) - LEG_TWITCH_THRESHOLD);
        tip[1] += twitch * LEG_TWITCH_LIFT * s * (1f - curl);

        float trailX = (float) (c.prevX - c.x) * LEG_TRAIL_TICKS;
        float trailY = (float) (c.prevY - c.y) * LEG_TRAIL_TICKS;
        float trailZ = (float) (c.prevZ - c.z) * LEG_TRAIL_TICKS;
        float trailLength = Mth.sqrt(trailX * trailX + trailY * trailY + trailZ * trailZ);
        float trailCap = s * LEG_TRAIL_MAX;
        if (trailLength > trailCap) {
            float scale = trailCap / trailLength;
            trailX *= scale;
            trailY *= scale;
            trailZ *= scale;
        }
        tip[0] += trailX;
        tip[1] += trailY;
        tip[2] += trailZ;
    }

    /** El hilo: del anclaje en el techo a la cola del abdomen (el centro del ultimo anillo ya calculado). */
    private void drawThread(Emitter em, Creature c, float ox, float oy, float oz,
                            double camX, double camY, double camZ, float dist) {
        SilkLine silk = c.silk;
        int tail = (Anatomy.RING_COUNT - 1) * 3;
        float ax = (float) (silk.anchorX - camX);
        float ay = (float) (silk.anchorY - camY);
        float az = (float) (silk.anchorZ - camZ);
        float halfWidth = Math.min(Math.max(THREAD_HALF_WIDTH, dist * THREAD_MIN_HALF_WIDTH_PER_BLOCK),
                THREAD_HALF_WIDTH * THREAD_MAX_WIDENING);
        // La seda no lleva el tinte de la variedad: blanca, y la luz del lugar hace el resto.
        em.setPlain(c.light, 255, 255, 255, ox, oy, oz, dist);
        ribbon(em, ax, ay, az, ringCenters[tail], ringCenters[tail + 1], ringCenters[tail + 2],
                halfWidth, AtlasRects.SILK);
        em.setCreature(c, ox, oy, oz, dist);
    }

    private void drawPalps(Emitter em, Creature c, Anatomy a, float s, float cx, float cy, float cz, float time) {
        Anatomy.Palps palps = a.palps();
        float tremor = s * TREMOR_AMOUNT * (c.isStalking() ? 1f : TREMOR_MOVING_SCALE);
        float hipDrop = s * a.hipDrop();
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float baseFwd = palps.baseFwd() * s;
            float baseSide = palps.baseSide() * s * side;
            float bx = cx + cephAxes[0] * baseFwd + cephAxes[3] * baseSide - cephAxes[6] * hipDrop;
            float by = cy + cephAxes[1] * baseFwd + cephAxes[4] * baseSide - cephAxes[7] * hipDrop;
            float bz = cz + cephAxes[2] * baseFwd + cephAxes[5] * baseSide - cephAxes[8] * hipDrop;

            float reach = palps.reach() * s;
            float splay = palps.splay() * s * side;
            float droop = palps.droop() * s;
            float tipX = bx + cephAxes[0] * reach + cephAxes[3] * splay - cephAxes[6] * droop;
            float tipY = by + cephAxes[1] * reach + cephAxes[4] * splay - cephAxes[7] * droop;
            float tipZ = bz + cephAxes[2] * reach + cephAxes[5] * splay - cephAxes[8] * droop;
            long seed = c.noiseSeed + 31L * (i + 1);
            tipX += tremor * Noise.smooth(seed, time * TREMOR_RATE);
            tipY += tremor * Noise.smooth(seed + 7L, time * TREMOR_RATE);
            tipZ += tremor * Noise.smooth(seed + 13L, time * TREMOR_RATE);

            ribbon(em, bx, by, bz, tipX, tipY, tipZ, s * palps.width() * 0.5f, AtlasRects.PALP);
        }
    }

    private static float legHalfWidth(float base, float dist) {
        return Math.min(Math.max(base, dist * MIN_LEG_HALF_WIDTH_PER_BLOCK), base * MAX_LEG_WIDENING);
    }

    /** Cinta de A a B que gira sobre su propio eje para mostrar siempre la cara a la camara (en el origen). */
    private void ribbon(Emitter em, float ax, float ay, float az, float bx, float by, float bz,
                        float halfWidth, AtlasRects.Rect uv) {
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float toCamX = -(ax + bx) * 0.5f;
        float toCamY = -(ay + by) * 0.5f;
        float toCamZ = -(az + bz) * 0.5f;
        float sx = dy * toCamZ - dz * toCamY;
        float sy = dz * toCamX - dx * toCamZ;
        float sz = dx * toCamY - dy * toCamX;
        float len = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-7f) {
            // La pata apunta justo a la camara: cualquier perpendicular sirve.
            sx = 0f;
            sy = 1f;
            sz = 0f;
            len = 1f;
        }
        float k = halfWidth / len;
        sx *= k;
        sy *= k;
        sz *= k;

        quad[0] = ax - sx;
        quad[1] = ay - sy;
        quad[2] = az - sz;
        quad[3] = bx - sx;
        quad[4] = by - sy;
        quad[5] = bz - sz;
        quad[6] = bx + sx;
        quad[7] = by + sy;
        quad[8] = bz + sz;
        quad[9] = ax + sx;
        quad[10] = ay + sy;
        quad[11] = az + sz;
        em.quad(quad, uv);
    }

    /** Rodilla de una cadena de dos huesos entre cadera y pie; el polo indica hacia donde se dobla. */
    private void solveKnee(float hx, float hy, float hz, float ex, float ey, float ez,
                           float upper, float lower, float poleX, float poleY, float poleZ) {
        float dx = ex - hx;
        float dy = ey - hy;
        float dz = ez - hz;
        float dist = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-6f) {
            knee[0] = hx + cephAxes[6] * upper;
            knee[1] = hy + cephAxes[7] * upper;
            knee[2] = hz + cephAxes[8] * upper;
            return;
        }
        // Si el pie queda fuera de alcance la cadena se estira al maximo; el pie se dibuja donde esta igual.
        float reach = Mth.clamp(dist, Math.abs(upper - lower) + 1e-4f, upper + lower - 1e-4f);
        float along = (upper * upper - lower * lower + reach * reach) / (2f * reach);
        float height = Mth.sqrt(Math.max(upper * upper - along * along, 0f));

        float ux = dx / dist;
        float uy = dy / dist;
        float uz = dz / dist;
        float dot = poleX * ux + poleY * uy + poleZ * uz;
        float px = poleX - ux * dot;
        float py = poleY - uy * dot;
        float pz = poleZ - uz * dot;
        float pl = Mth.sqrt(px * px + py * py + pz * pz);
        if (pl < 1e-5f) {
            px = cephAxes[6];
            py = cephAxes[7];
            pz = cephAxes[8];
            pl = 1f;
        }
        knee[0] = hx + ux * along + px / pl * height;
        knee[1] = hy + uy * along + py / pl * height;
        knee[2] = hz + uz * along + pz / pl * height;
    }
}
