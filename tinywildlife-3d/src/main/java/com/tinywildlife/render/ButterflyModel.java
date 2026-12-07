package com.tinywildlife.render;

import com.tinywildlife.creature.ButterflyAnatomy;
import com.tinywildlife.creature.ButterflyState;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.Surfaces;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;

/**
 * La mariposa (MARIPOSA_PROMPTS F2): cuerpo torneado fino (InsectModel), antenas con maza, probóscide al comer, patas cortas solo
 * posada y cuatro alas planas de color (atlas de IA), cada una en dos franjas (la exterior atrasada para dar flexion). De cada franja se
 * emite una sola cara: la que mira a la camara, con la textura dorsal o la ventral. Todo en el lote de recorte (alfa binario).
 *
 * Aleteo sin senoidales: bajada rapida y subida suave por tramos (suavizado cubico), variacion golpe a golpe con ruido de valor, fase
 * continua que se interpola entre ticks (ButterflyState.wingPhase). Marco del cuerpo sin eje vertical del mundo (posada en paredes y
 * techos). Nivel de detalle: completo hasta 10 bloques, cuerpo en una cinta y alas de una franja hasta 24, y mas lejos solo las 4 alas
 * y la cinta del cuerpo con grosor minimo en pantalla.
 */
final class ButterflyModel extends InsectModel {
    private static final float WIDEST_HALF = 0.08f;
    private static final float WING_SHADE = 1f;
    /** Cabeceo del cuerpo y vaiven vertical sincronizados con el aleteo (F2). */
    private static final float FLAP_PITCH = 0.12f;
    private static final float FLAP_BOB = 0.10f;
    /** Microtemblor de las alas quietas en vuelo (planeo). */
    private static final float GLIDE_TREMOR = 0.03f;
    private static final float GLIDE_TREMOR_RATE = 1.7f;
    /** Celdas de ruido por golpe: cada golpe toma un valor distinto. */
    private static final float STROKE_NOISE_STEP = 0.73f;
    /** Antenas: temblor (componentes de la direccion) y velocidad (celdas de ruido por tick). */
    private static final float ANTENNA_TREMOR = 0.06f;
    private static final float ANTENNA_TREMOR_RATE = 0.35f;
    private static final float ANTENNA_ROOT_SIDE = 0.02f;
    private static final float ANTENNA_ROOT_UP = 0.03f;
    /** Probóscide: hacia adelante y abajo (componentes). */
    private static final float PROBOSCIS_FWD = 0.45f;
    private static final float PROBOSCIS_DOWN = 0.9f;
    private static final float HIP_DOWN = 0.04f;
    private static final float KNEE_OUT = 0.6f;
    /** Cinta del cuerpo lejos: medio ancho (S). */
    private static final float FAR_BODY_HALF = 0.07f;
    /** Sombra: tamano (fraccion de la envergadura), desvanecida de 0 a 4 bloques, apertura minima de las alas. */
    private static final float SHADOW_SPAN_SHARE = 0.6f;
    private static final float SHADOW_FADE_HEIGHT = 4f;
    private static final float SHADOW_MIN_OPEN = 0.25f;
    private static final float SHADOW_LENGTH_SHARE = 0.55f;
    private static final int SHADOW_MAX_ALPHA = 200;

    private final float[] uv = new float[8];
    // Estado del cuadro (lo fija prepare()).
    private ButterflyState state;
    private SpeciesDef.ButterflyWings wingSpec;
    private int column;
    private float phase;
    private float flap;
    private float hold;
    private float amplitude;
    private float time;

    ButterflyModel() {
        super(ButterflyAnatomy.SPEC, ButterflyAtlasRects.SPEC);
    }

    @Override
    float widestBodyHalf() {
        return WIDEST_HALF;
    }

    @Override
    float tiltPitch(Creature c, float partialTick) {
        ButterflyState s = c.butterfly;
        float down = c.species.butterfly().wings().downstroke();
        double p = Mth.lerp((double) partialTick, s.prevWingPhase, s.wingPhase);
        return FLAP_PITCH * Mth.lerp(partialTick, s.prevFlap, s.flap) * downstrokeBump((float) (p - Math.floor(p)), down);
    }

    /** 0 fuera de la bajada; sube y baja dentro de ella (parabola, no senoidal). */
    private static float downstrokeBump(float frac, float down) {
        if (frac >= down) {
            return 0f;
        }
        float t = frac / down;
        return 4f * t * (1f - t);
    }

    @Override
    float shadowDrop(Creature c, float partialTick, float blend) {
        ButterflyState s = c.butterfly;
        if (s.perched) {
            return Float.NaN;
        }
        double bodyY = Mth.lerp((double) partialTick, c.prevY, c.y);
        return (float) (bodyY - s.groundY);
    }

    @Override
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        ButterflyState s = c.butterfly;
        if (s.atlasColumn == -2) {
            s.atlasColumn = columnOf(c.variety.id());
        }
        prepare(c, s, partialTick);
        pose(c, partialTick, ox, oy, oz, dist);
        float sz = c.size;
        float frac = phase - Mth.floor(phase);
        float bob = FLAP_BOB * sz * flap * amplitude * (downstrokeBump(frac, wingSpec.downstroke()) - 0.5f);
        cx += base[6] * bob;
        cy += base[7] * bob;
        cz += base[8] * bob;
        farLod = lod == LOD_BODY_ONLY;
        ringStep = 1;

        if (lod == LOD_FULL) {
            drawBody(em, sz, ButterflyAtlasRects.ABDOMEN);
            drawAntennae(em, c, sz, dist);
            if (s.feeding) {
                drawProboscis(em, sz, dist);
            }
            if (s.perched) {
                drawLegs(em, c, sz, dist);
            }
        } else {
            drawFarBody(em, sz, dist);
        }
        if (column < 0) {
            return;
        }
        em.setColor(Math.round(255f * s.wingShade), Math.round(255f * s.wingShade), Math.round(255f * s.wingShade));
        int strips = lod == LOD_FULL ? 2 : 1;
        float span = (s.v.span() - ButterflyAnatomy.BODY_GAP) * 0.5f * sz;
        for (int side = -1; side <= 1; side += 2) {
            drawWing(em, c, 0, side, span, strips);
            drawWing(em, c, 1, side, span, strips);
        }
    }

    private void prepare(Creature c, ButterflyState s, float partialTick) {
        state = s;
        wingSpec = c.species.butterfly().wings();
        column = s.atlasColumn;
        phase = (float) Mth.lerp((double) partialTick, s.prevWingPhase, s.wingPhase);
        flap = Mth.lerp(partialTick, s.prevFlap, s.flap);
        hold = Mth.lerp(partialTick, s.prevHoldAngle, s.holdAngle);
        amplitude = Mth.lerp(partialTick, s.prevAmplitudeScale, s.amplitudeScale);
        time = c.age + partialTick;
    }

    private static int columnOf(String id) {
        for (int i = 0; i < ButterflyAtlasRects.VARIETIES.length; i++) {
            if (ButterflyAtlasRects.VARIETIES[i].equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** Angulo del ala (rad, positivo = arriba) para una fase en ciclos: mezcla del golpe con la pose quieta segun flap. */
    private float wingAngle(Creature c, float wingPhase, int side) {
        SpeciesDef.ButterflyWings w = wingSpec;
        float frac = wingPhase - Mth.floor(wingPhase);
        float a;
        if (frac < w.downstroke()) {
            float t = frac / w.downstroke();
            a = w.up() + (w.down() - w.up()) * t * t * (3f - 2f * t);
        } else {
            float t = (frac - w.downstroke()) / (1f - w.downstroke());
            a = w.down() + (w.up() - w.down()) * t * t * (3f - 2f * t);
        }
        float stroke = Mth.floor(wingPhase) * STROKE_NOISE_STEP;
        float jitter = 1f + w.amplitudeJitter() * Noise.smooth(c.noiseSeed + 17L + side, stroke);
        float mid = 0.5f * (w.up() + w.down());
        float flapping = mid + (a - mid) * amplitude * jitter + side * w.asymmetry() * Noise.smooth(c.noiseSeed + 29L, stroke);
        float still = hold;
        if (!state.perched) {
            still += GLIDE_TREMOR * Noise.smooth(c.noiseSeed + 41L + side, time * GLIDE_TREMOR_RATE);
        }
        return still + (flapping - still) * flap;
    }

    /** Barrido hacia adelante de la delantera durante la bajada (parabola en la bajada). */
    private float sweep(float wingPhase) {
        float frac = wingPhase - Mth.floor(wingPhase);
        return wingSpec.sweep() * flap * amplitude * downstrokeBump(frac, wingSpec.downstroke());
    }

    /**
     * Un ala: part 0 delantera, 1 trasera; side -1 izquierda, +1 derecha. La textura es del ala izquierda con la raiz en u1 y el borde de
     * ataque en v0; la derecha sale espejada por la geometria. Con dos franjas, la exterior arranca en el borde de la interior y usa la
     * fase atrasada outerLag.
     */
    private void drawWing(Emitter em, Creature c, int part, int side, float span, int strips) {
        float s = c.size;
        float wingPhase = phase - (part == 1 ? wingSpec.hindLag() : 0f);
        float aspect = ButterflyAtlasRects.ASPECT[column][part];
        float rootV = ButterflyAtlasRects.ROOT_V[column][part];
        float chord = span * aspect;
        float rootFwd = (part == 0 ? ButterflyAnatomy.FORE_ROOT_FWD : ButterflyAnatomy.HIND_ROOT_FWD) * s;
        float rootX = cx + base[0] * rootFwd + base[3] * side * ButterflyAnatomy.WING_ROOT_SIDE * s
                + base[6] * ButterflyAnatomy.WING_ROOT_UP * s;
        float rootY = cy + base[1] * rootFwd + base[4] * side * ButterflyAnatomy.WING_ROOT_SIDE * s
                + base[7] * ButterflyAnatomy.WING_ROOT_UP * s;
        float rootZ = cz + base[2] * rootFwd + base[5] * side * ButterflyAnatomy.WING_ROOT_SIDE * s
                + base[8] * ButterflyAnatomy.WING_ROOT_UP * s;
        float sweep = part == 0 ? sweep(wingPhase) : 0f;
        float cosSweep = Mth.cos(sweep);
        float sinSweep = Mth.sin(sweep);
        // Hacia atras en el plano del cuerpo (eje de la cuerda): no cambia con el aleteo, solo con el barrido.
        float backX = -base[0] * cosSweep + base[3] * side * sinSweep;
        float backY = -base[1] * cosSweep + base[4] * side * sinSweep;
        float backZ = -base[2] * cosSweep + base[5] * side * sinSweep;
        AtlasRects.Rect dorsal = ButterflyAtlasRects.WING[column][part];
        AtlasRects.Rect ventral = ButterflyAtlasRects.WING[column][part + 2];

        float startX = rootX;
        float startY = rootY;
        float startZ = rootZ;
        float stripLength = span / strips;
        for (int k = 0; k < strips; k++) {
            float angle = wingAngle(c, wingPhase - (k == 1 ? wingSpec.outerLag() : 0f), side);
            float cosA = Mth.cos(angle);
            float sinA = Mth.sin(angle);
            // Hacia afuera: de costado (con el barrido) girado hacia arriba por el angulo del ala.
            float outX = cosA * (base[3] * side * cosSweep + base[0] * sinSweep) + base[6] * sinA;
            float outY = cosA * (base[4] * side * cosSweep + base[1] * sinSweep) + base[7] * sinA;
            float outZ = cosA * (base[5] * side * cosSweep + base[2] * sinSweep) + base[8] * sinA;
            float endX = startX + outX * stripLength;
            float endY = startY + outY * stripLength;
            float endZ = startZ + outZ * stripLength;
            float lead = -rootV * chord;
            float trail = (1f - rootV) * chord;
            // Esquinas: inicio-borde de ataque, fin-borde de ataque, fin-borde de fuga, inicio-borde de fuga.
            corner(0, startX, startY, startZ, backX, backY, backZ, lead);
            corner(3, endX, endY, endZ, backX, backY, backZ, lead);
            corner(6, endX, endY, endZ, backX, backY, backZ, trail);
            corner(9, startX, startY, startZ, backX, backY, backZ, trail);
            // Dorso: la normal (atras x afuera) por el lado; mira a la camara (en el origen) si apunta hacia ella.
            float nx = (backY * outZ - backZ * outY) * side;
            float ny = (backZ * outX - backX * outZ) * side;
            float nz = (backX * outY - backY * outX) * side;
            float mx = 0.25f * (quad[0] + quad[3] + quad[6] + quad[9]);
            float my = 0.25f * (quad[1] + quad[4] + quad[7] + quad[10]);
            float mz = 0.25f * (quad[2] + quad[5] + quad[8] + quad[11]);
            AtlasRects.Rect rect = -(nx * mx + ny * my + nz * mz) >= 0f ? dorsal : ventral;
            // u: raiz en u1, punta en u0; cada franja toma su tramo.
            float uStart = rect.u1() + (rect.u0() - rect.u1()) * (k / (float) strips);
            float uEnd = rect.u1() + (rect.u0() - rect.u1()) * ((k + 1) / (float) strips);
            uv[0] = uStart;
            uv[1] = rect.v0();
            uv[2] = uEnd;
            uv[3] = rect.v0();
            uv[4] = uEnd;
            uv[5] = rect.v1();
            uv[6] = uStart;
            uv[7] = rect.v1();
            em.quadUv(quad, uv, WING_SHADE);
            startX = endX;
            startY = endY;
            startZ = endZ;
        }
    }

    private void corner(int slot, float x, float y, float z, float bx, float by, float bz, float along) {
        quad[slot] = x + bx * along;
        quad[slot + 1] = y + by * along;
        quad[slot + 2] = z + bz * along;
    }

    private void drawAntennae(Emitter em, Creature c, float s, float dist) {
        float headLength = s * ButterflyAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * ButterflyAnatomy.HEAD_PIVOT;
        float py = cy + base[1] * s * ButterflyAnatomy.HEAD_PIVOT;
        float pz = cz + base[2] * s * ButterflyAnatomy.HEAD_PIVOT;
        float halfWidth = legHalfWidth(s * ButterflyAnatomy.ANTENNA_WIDTH * 0.5f, dist);
        float length = s * ButterflyAnatomy.ANTENNA_LENGTH;
        for (int side = -1; side <= 1; side += 2) {
            float rx = px + headAxes[0] * headLength + headAxes[3] * side * ANTENNA_ROOT_SIDE * s + headAxes[6] * ANTENNA_ROOT_UP * s;
            float ry = py + headAxes[1] * headLength + headAxes[4] * side * ANTENNA_ROOT_SIDE * s + headAxes[7] * ANTENNA_ROOT_UP * s;
            float rz = pz + headAxes[2] * headLength + headAxes[5] * side * ANTENNA_ROOT_SIDE * s + headAxes[8] * ANTENNA_ROOT_UP * s;
            float spread = ButterflyAnatomy.ANTENNA_SPREAD + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 61L + side, time * ANTENNA_TREMOR_RATE);
            float rise = ButterflyAnatomy.ANTENNA_RISE + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 67L + side, time * ANTENNA_TREMOR_RATE);
            float dx = headAxes[0] + headAxes[3] * side * spread + headAxes[6] * rise;
            float dy = headAxes[1] + headAxes[4] * side * spread + headAxes[7] * rise;
            float dz = headAxes[2] + headAxes[5] * side * spread + headAxes[8] * rise;
            float inv = length / Mth.sqrt(dx * dx + dy * dy + dz * dz);
            ribbon(em, rx, ry, rz, rx + dx * inv, ry + dy * inv, rz + dz * inv, halfWidth, ButterflyAtlasRects.ANTENNA);
        }
    }

    private void drawProboscis(Emitter em, float s, float dist) {
        float headLength = s * ButterflyAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * ButterflyAnatomy.HEAD_PIVOT + headAxes[0] * headLength;
        float py = cy + base[1] * s * ButterflyAnatomy.HEAD_PIVOT + headAxes[1] * headLength;
        float pz = cz + base[2] * s * ButterflyAnatomy.HEAD_PIVOT + headAxes[2] * headLength;
        float dx = headAxes[0] * PROBOSCIS_FWD - headAxes[6] * PROBOSCIS_DOWN;
        float dy = headAxes[1] * PROBOSCIS_FWD - headAxes[7] * PROBOSCIS_DOWN;
        float dz = headAxes[2] * PROBOSCIS_FWD - headAxes[8] * PROBOSCIS_DOWN;
        float inv = s * ButterflyAnatomy.PROBOSCIS_LENGTH / Mth.sqrt(dx * dx + dy * dy + dz * dz);
        ribbon(em, px, py, pz, px + dx * inv, py + dy * inv, pz + dz * inv,
                legHalfWidth(s * ButterflyAnatomy.PROBOSCIS_WIDTH * 0.5f, dist), ButterflyAtlasRects.PROBOSCIS);
    }

    /** Patas cortas posada: tres por lado, de la cadera bajo el torax al pie en la superficie, con rodilla hacia arriba y afuera. */
    private void drawLegs(Emitter em, Creature c, float s, float dist) {
        float stance = c.species.anatomy().stanceHeight() * s;
        float half = ButterflyAnatomy.LEG_LENGTH * 0.5f * s;
        float halfWidth = legHalfWidth(s * ButterflyAnatomy.LEG_WIDTH * 0.5f, dist);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float hf = ButterflyAnatomy.HIP_FWD[i] * s;
                float hs = ButterflyAnatomy.HIP_SIDE * s * side;
                float hx = cx + base[0] * hf + base[3] * hs - base[6] * HIP_DOWN * s;
                float hy = cy + base[1] * hf + base[4] * hs - base[7] * HIP_DOWN * s;
                float hz = cz + base[2] * hf + base[5] * hs - base[8] * HIP_DOWN * s;
                float ff = ButterflyAnatomy.FOOT_FWD[i] * s;
                float fs = ButterflyAnatomy.FOOT_SIDE * s * side;
                float fx = cx + base[0] * ff + base[3] * fs - base[6] * stance;
                float fy = cy + base[1] * ff + base[4] * fs - base[7] * stance;
                float fz = cz + base[2] * ff + base[5] * fs - base[8] * stance;
                solveKnee(hx, hy, hz, fx, fy, fz, half, half,
                        base[6] + base[3] * side * KNEE_OUT, base[7] + base[4] * side * KNEE_OUT, base[8] + base[5] * side * KNEE_OUT);
                float kx = knee[0];
                float ky = knee[1];
                float kz = knee[2];
                ribbon(em, hx, hy, hz, kx, ky, kz, halfWidth, ButterflyAtlasRects.LEG);
                ribbon(em, kx, ky, kz, fx, fy, fz, halfWidth, ButterflyAtlasRects.LEG);
            }
        }
    }

    /** Lejos: el cuerpo es una sola cinta de la cabeza a la cola, con el grosor minimo en pantalla. */
    private void drawFarBody(Emitter em, float s, float dist) {
        float front = (ButterflyAnatomy.HEAD_PIVOT + ButterflyAnatomy.HEAD_LENGTH) * s;
        float back = (ButterflyAnatomy.ABDOMEN_PIVOT - ButterflyAnatomy.ABDOMEN_LENGTH) * s;
        ribbon(em, cx + base[0] * front, cy + base[1] * front, cz + base[2] * front,
                cx + base[0] * back, cy + base[1] * back, cz + base[2] * back,
                legHalfWidth(FAR_BODY_HALF * s, dist), ButterflyAtlasRects.THORAX.cell(1, 0));
    }

    /**
     * Sombra proyectada: ovalo en el suelo bajo la mariposa (altura refrescada cada 10 ticks), de 0.6 de la envergadura, que se
     * desvanece de 0 a 4 bloques de altura y se angosta cuando las alas se cierran. Posada, pegada a la superficie.
     */
    @Override
    void drawShadow(Emitter em, Creature c, float partialTick, float sx, float sy, float sz) {
        ButterflyState s = c.butterfly;
        float size = c.size;
        float drop = shadowDrop(c, partialTick, 1f);
        boolean grounded = Float.isNaN(drop);
        float height = grounded ? 0f : drop;
        if (height < 0f || height > SHADOW_FADE_HEIGHT) {
            return;
        }
        int normal = grounded ? c.normal : Surfaces.UP;
        float nx = Surfaces.NX[normal];
        float ny = Surfaces.NY[normal];
        float nz = Surfaces.NZ[normal];
        float px = sx;
        float py = sy;
        float pz = sz;
        if (grounded) {
            float stance = c.species.anatomy().stanceHeight() * size;
            px -= nx * stance;
            py -= ny * stance;
            pz -= nz * stance;
        } else {
            py -= height;
        }
        px += nx * SHADOW_LIFT;
        py += ny * SHADOW_LIFT;
        pz += nz * SHADOW_LIFT;
        float fx = c.forward[0];
        float fy = c.forward[1];
        float fz = c.forward[2];
        float rx = fy * nz - fz * ny;
        float ry = fz * nx - fx * nz;
        float rz = fx * ny - fy * nx;
        float open = Math.max(SHADOW_MIN_OPEN, Math.abs(Mth.cos(Mth.lerp(partialTick, s.prevHoldAngle, s.holdAngle)
                * (1f - Mth.lerp(partialTick, s.prevFlap, s.flap)))));
        float hw = 0.5f * SHADOW_SPAN_SHARE * s.v.span() * size * open;
        float hl = 0.5f * SHADOW_SPAN_SHARE * s.v.span() * size * SHADOW_LENGTH_SHARE;
        quad[0] = px + fx * hl - rx * hw;
        quad[1] = py + fy * hl - ry * hw;
        quad[2] = pz + fz * hl - rz * hw;
        quad[3] = px - fx * hl - rx * hw;
        quad[4] = py - fy * hl - ry * hw;
        quad[5] = pz - fz * hl - rz * hw;
        quad[6] = px - fx * hl + rx * hw;
        quad[7] = py - fy * hl + ry * hw;
        quad[8] = pz - fz * hl + rz * hw;
        quad[9] = px + fx * hl + rx * hw;
        quad[10] = py + fy * hl + ry * hw;
        quad[11] = pz + fz * hl + rz * hw;
        em.shadowQuad(quad, Math.round(SHADOW_MAX_ALPHA * (1f - height / SHADOW_FADE_HEIGHT)));
    }
}
