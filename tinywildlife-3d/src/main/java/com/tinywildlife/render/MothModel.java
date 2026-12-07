package com.tinywildlife.render;

import com.tinywildlife.creature.ButterflyState;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.MothAnatomy;
import com.tinywildlife.creature.MothState;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.Surfaces;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;

/**
 * La polilla (POLILLA_PROMPTS F2): copia de ButterflyModel con estos cambios. Cuerpo mas grueso (body_girth de la variedad multiplica
 * el ancho), antenas plumosas (cinta ancha con dientes de alfa; el macho mas ancha), probóscide segun la variedad (0 sin).
 * Reposo en techo: alas caidas (wings.rest) y traseras barridas 0.5 rad adelante y 0.05 rad mas bajas, tapadas por las delanteras;
 * reposo plano (luna, atlas): wings.bask. Esfinge en vuelo: aleteo vibrado de +-0.35 rad alrededor de 0.2 rad. Destello del tigre:
 * delanteras arriba (fore_up) y barridas atras (fore_back), dejando ver las traseras. Las colas de la luna van en la textura de la
 * franja exterior de la trasera.
 */
final class MothModel extends InsectModel {
    private static final float WIDEST_HALF = 0.13f * 1.25f;
    private static final float WING_SHADE = 1f;
    /** Columna del atlas en grises (la primera de tools/moth/arte.py). */
    private static final int GREY_COLUMN = 0;
    private static final float FLAP_PITCH = 0.10f;
    private static final float FLAP_BOB = 0.08f;
    private static final float GLIDE_TREMOR = 0.03f;
    private static final float GLIDE_TREMOR_RATE = 1.7f;
    private static final float STROKE_NOISE_STEP = 0.73f;
    private static final float ANTENNA_TREMOR = 0.05f;
    private static final float ANTENNA_TREMOR_RATE = 0.3f;
    private static final float ANTENNA_ROOT_SIDE = 0.03f;
    private static final float ANTENNA_ROOT_UP = 0.04f;
    private static final float PROBOSCIS_FWD = 0.8f;
    private static final float PROBOSCIS_DOWN = 0.5f;
    private static final float HIP_DOWN = 0.05f;
    private static final float KNEE_OUT = 0.6f;
    private static final float FAR_BODY_HALF = 0.11f;
    /** Reposo en techo: las traseras se barren adelante y bajan un poco mas, debajo de las delanteras. */
    private static final float ROOF_HIND_SWEEP = 0.5f;
    private static final float ROOF_HIND_DROP = 0.05f;
    /** Esfinge suspendida: centro y amplitud del aleteo vibrado (rad). */
    private static final float HOVER_CENTER = 0.2f;
    private static final float HOVER_AMPLITUDE = 0.35f;
    private static final float SHADOW_SPAN_SHARE = 0.6f;
    private static final float SHADOW_FADE_HEIGHT = 4f;
    private static final float SHADOW_MIN_OPEN = 0.25f;
    private static final float SHADOW_LENGTH_SHARE = 0.55f;
    private static final int SHADOW_MAX_ALPHA = 200;

    private final float[] uv = new float[8];
    private ButterflyState state;
    private MothState moth;
    private SpeciesDef.ButterflyWings wingSpec;
    private SpeciesDef.Flash flashSpec;
    private int column;
    private float phase;
    private float flap;
    private float hold;
    private float amplitude;
    private float flash;
    private float roof;
    private float time;

    MothModel() {
        super(MothAnatomy.SPEC, MothAtlasRects.SPEC);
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
        MothState m = c.moth;
        if (s.atlasColumn == -2) {
            s.atlasColumn = columnOf(c.variety.id());
        }
        prepare(c, s, m, partialTick);
        pose(c, partialTick, ox, oy, oz, dist);
        inflate *= m.mv.girth();
        float sz = c.size;
        float frac = phase - Mth.floor(phase);
        float bob = FLAP_BOB * sz * flap * amplitude * (downstrokeBump(frac, wingSpec.downstroke()) - 0.5f);
        cx += base[6] * bob;
        cy += base[7] * bob;
        cz += base[8] * bob;
        farLod = lod == LOD_BODY_ONLY;
        ringStep = 1;

        if (lod == LOD_FULL) {
            drawBody(em, sz, MothAtlasRects.ABDOMEN);
            drawAntennae(em, c, sz, dist);
            if (s.feeding && m.mv.proboscis() > 0f) {
                drawProboscis(em, sz, dist, m.mv.proboscis());
            }
            if (s.perched) {
                drawLegs(em, c, sz, dist);
            }
        } else {
            drawFarBody(em, sz * m.mv.girth(), dist);
        }
        if (column < 0) {
            return;
        }
        float shade = 255f * s.wingShade;
        if (column == GREY_COLUMN) {
            // Las gris_* traen el ala en grises: el color es el tinte de la variedad (arena, gris, pardo).
            em.setColor(Math.round(shade * c.variety.red()), Math.round(shade * c.variety.green()), Math.round(shade * c.variety.blue()));
        } else {
            em.setColor(Math.round(shade), Math.round(shade), Math.round(shade));
        }
        int strips = lod == LOD_FULL ? 2 : 1;
        float span = (s.v.span() - MothAnatomy.BODY_GAP) * 0.5f * sz;
        for (int side = -1; side <= 1; side += 2) {
            // Traseras primero: posada en techo quedan debajo de las delanteras.
            drawWing(em, c, 1, side, span, strips);
            drawWing(em, c, 0, side, span, strips);
        }
    }

    private void prepare(Creature c, ButterflyState s, MothState m, float partialTick) {
        state = s;
        moth = m;
        wingSpec = c.species.butterfly().wings();
        flashSpec = c.species.moth().flash();
        column = s.atlasColumn;
        phase = (float) Mth.lerp((double) partialTick, s.prevWingPhase, s.wingPhase);
        flap = Mth.lerp(partialTick, s.prevFlap, s.flap);
        hold = Mth.lerp(partialTick, s.prevHoldAngle, s.holdAngle);
        amplitude = Mth.lerp(partialTick, s.prevAmplitudeScale, s.amplitudeScale);
        flash = Mth.lerp(partialTick, m.prevFlash, m.flash);
        roof = s.perched && !m.mv.flatRest() ? 1f - flap : 0f;
        time = c.age + partialTick;
    }

    /** Columna del atlas de la variedad (las gris_* comparten la columna gris); -1 si no esta. */
    private static int columnOf(String id) {
        for (int i = 0; i < MothAtlasRects.VARIETIES.length; i++) {
            if (MothAtlasRects.VARIETIES[i].equals(id)) {
                return MothAtlasRects.COLUMN_OF_VARIETY[i];
            }
        }
        return -1;
    }

    private float wingAngle(Creature c, int part, float wingPhase, int side) {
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
        float flapping;
        if (moth.mv.hover() && !state.perched) {
            // Vibrado de la esfinge: el mismo golpe normalizado a +-1, alrededor de 0.2 rad.
            float unit = (a - mid) / (0.5f * (w.up() - w.down()));
            flapping = HOVER_CENTER + HOVER_AMPLITUDE * unit * jitter;
        } else {
            flapping = mid + (a - mid) * amplitude * jitter + side * w.asymmetry() * Noise.smooth(c.noiseSeed + 29L, stroke);
        }
        float still = hold - (part == 1 ? ROOF_HIND_DROP * roof : 0f);
        if (!state.perched) {
            still += GLIDE_TREMOR * Noise.smooth(c.noiseSeed + 41L + side, time * GLIDE_TREMOR_RATE);
        }
        float angle = still + (flapping - still) * flap;
        if (part == 0 && flash > 0f) {
            angle = Mth.lerp(flash, angle, flashSpec.foreUp());
        }
        return angle;
    }

    private float sweep(int part, float wingPhase) {
        if (part == 1) {
            return ROOF_HIND_SWEEP * roof;
        }
        float frac = wingPhase - Mth.floor(wingPhase);
        float s = wingSpec.sweep() * flap * amplitude * downstrokeBump(frac, wingSpec.downstroke());
        return Mth.lerp(flash, s, -flashSpec.foreBack());
    }

    /** Igual que ButterflyWing: textura del ala izquierda (raiz en u1, borde de ataque en v0), derecha espejada por geometria. */
    private void drawWing(Emitter em, Creature c, int part, int side, float span, int strips) {
        float s = c.size;
        float wingPhase = phase - (part == 1 ? wingSpec.hindLag() : 0f);
        float aspect = MothAtlasRects.ASPECT[column][part];
        float rootV = MothAtlasRects.ROOT_V[column][part];
        float chord = span * aspect;
        float rootFwd = (part == 0 ? MothAnatomy.FORE_ROOT_FWD : MothAnatomy.HIND_ROOT_FWD) * s;
        float rootX = cx + base[0] * rootFwd + base[3] * side * MothAnatomy.WING_ROOT_SIDE * s + base[6] * MothAnatomy.WING_ROOT_UP * s;
        float rootY = cy + base[1] * rootFwd + base[4] * side * MothAnatomy.WING_ROOT_SIDE * s + base[7] * MothAnatomy.WING_ROOT_UP * s;
        float rootZ = cz + base[2] * rootFwd + base[5] * side * MothAnatomy.WING_ROOT_SIDE * s + base[8] * MothAnatomy.WING_ROOT_UP * s;
        float sweep = sweep(part, wingPhase);
        float cosSweep = Mth.cos(sweep);
        float sinSweep = Mth.sin(sweep);
        float backX = -base[0] * cosSweep + base[3] * side * sinSweep;
        float backY = -base[1] * cosSweep + base[4] * side * sinSweep;
        float backZ = -base[2] * cosSweep + base[5] * side * sinSweep;
        AtlasRects.Rect dorsal = MothAtlasRects.WING[column][part];
        AtlasRects.Rect ventral = MothAtlasRects.WING[column][part + 2];

        float startX = rootX;
        float startY = rootY;
        float startZ = rootZ;
        float stripLength = span / strips;
        for (int k = 0; k < strips; k++) {
            float angle = wingAngle(c, part, wingPhase - (k == 1 ? wingSpec.outerLag() : 0f), side);
            float cosA = Mth.cos(angle);
            float sinA = Mth.sin(angle);
            float outX = cosA * (base[3] * side * cosSweep + base[0] * sinSweep) + base[6] * sinA;
            float outY = cosA * (base[4] * side * cosSweep + base[1] * sinSweep) + base[7] * sinA;
            float outZ = cosA * (base[5] * side * cosSweep + base[2] * sinSweep) + base[8] * sinA;
            float endX = startX + outX * stripLength;
            float endY = startY + outY * stripLength;
            float endZ = startZ + outZ * stripLength;
            float lead = -rootV * chord;
            float trail = (1f - rootV) * chord;
            corner(0, startX, startY, startZ, backX, backY, backZ, lead);
            corner(3, endX, endY, endZ, backX, backY, backZ, lead);
            corner(6, endX, endY, endZ, backX, backY, backZ, trail);
            corner(9, startX, startY, startZ, backX, backY, backZ, trail);
            float nx = (backY * outZ - backZ * outY) * side;
            float ny = (backZ * outX - backX * outZ) * side;
            float nz = (backX * outY - backY * outX) * side;
            float mx = 0.25f * (quad[0] + quad[3] + quad[6] + quad[9]);
            float my = 0.25f * (quad[1] + quad[4] + quad[7] + quad[10]);
            float mz = 0.25f * (quad[2] + quad[5] + quad[8] + quad[11]);
            AtlasRects.Rect rect = -(nx * mx + ny * my + nz * mz) >= 0f ? dorsal : ventral;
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
        float headLength = s * MothAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * MothAnatomy.HEAD_PIVOT;
        float py = cy + base[1] * s * MothAnatomy.HEAD_PIVOT;
        float pz = cz + base[2] * s * MothAnatomy.HEAD_PIVOT;
        boolean male = state.male;
        float halfWidth = legHalfWidth(s * (male ? MothAnatomy.ANTENNA_MALE_WIDTH : MothAnatomy.ANTENNA_WIDTH) * 0.5f, dist);
        AtlasRects.Rect rect = male ? MothAtlasRects.ANTENNA_MALE : MothAtlasRects.ANTENNA;
        float length = s * MothAnatomy.ANTENNA_LENGTH;
        for (int side = -1; side <= 1; side += 2) {
            float rx = px + headAxes[0] * headLength + headAxes[3] * side * ANTENNA_ROOT_SIDE * s + headAxes[6] * ANTENNA_ROOT_UP * s;
            float ry = py + headAxes[1] * headLength + headAxes[4] * side * ANTENNA_ROOT_SIDE * s + headAxes[7] * ANTENNA_ROOT_UP * s;
            float rz = pz + headAxes[2] * headLength + headAxes[5] * side * ANTENNA_ROOT_SIDE * s + headAxes[8] * ANTENNA_ROOT_UP * s;
            float spread = MothAnatomy.ANTENNA_SPREAD + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 61L + side, time * ANTENNA_TREMOR_RATE);
            float rise = MothAnatomy.ANTENNA_RISE + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 67L + side, time * ANTENNA_TREMOR_RATE);
            float dx = headAxes[0] + headAxes[3] * side * spread + headAxes[6] * rise;
            float dy = headAxes[1] + headAxes[4] * side * spread + headAxes[7] * rise;
            float dz = headAxes[2] + headAxes[5] * side * spread + headAxes[8] * rise;
            float inv = length / Mth.sqrt(dx * dx + dy * dy + dz * dz);
            ribbon(em, rx, ry, rz, rx + dx * inv, ry + dy * inv, rz + dz * inv, halfWidth, rect);
        }
    }

    private void drawProboscis(Emitter em, float s, float dist, float length) {
        float headLength = s * MothAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * MothAnatomy.HEAD_PIVOT + headAxes[0] * headLength;
        float py = cy + base[1] * s * MothAnatomy.HEAD_PIVOT + headAxes[1] * headLength;
        float pz = cz + base[2] * s * MothAnatomy.HEAD_PIVOT + headAxes[2] * headLength;
        float dx = headAxes[0] * PROBOSCIS_FWD - headAxes[6] * PROBOSCIS_DOWN;
        float dy = headAxes[1] * PROBOSCIS_FWD - headAxes[7] * PROBOSCIS_DOWN;
        float dz = headAxes[2] * PROBOSCIS_FWD - headAxes[8] * PROBOSCIS_DOWN;
        float inv = s * length / Mth.sqrt(dx * dx + dy * dy + dz * dz);
        ribbon(em, px, py, pz, px + dx * inv, py + dy * inv, pz + dz * inv,
                legHalfWidth(s * MothAnatomy.PROBOSCIS_WIDTH * 0.5f, dist), MothAtlasRects.PROBOSCIS);
    }

    private void drawLegs(Emitter em, Creature c, float s, float dist) {
        float stance = c.species.anatomy().stanceHeight() * s;
        float half = MothAnatomy.LEG_LENGTH * 0.5f * s;
        float halfWidth = legHalfWidth(s * MothAnatomy.LEG_WIDTH * 0.5f, dist);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float hf = MothAnatomy.HIP_FWD[i] * s;
                float hs = MothAnatomy.HIP_SIDE * s * side;
                float hx = cx + base[0] * hf + base[3] * hs - base[6] * HIP_DOWN * s;
                float hy = cy + base[1] * hf + base[4] * hs - base[7] * HIP_DOWN * s;
                float hz = cz + base[2] * hf + base[5] * hs - base[8] * HIP_DOWN * s;
                float ff = MothAnatomy.FOOT_FWD[i] * s;
                float fs = MothAnatomy.FOOT_SIDE * s * side;
                float fx = cx + base[0] * ff + base[3] * fs - base[6] * stance;
                float fy = cy + base[1] * ff + base[4] * fs - base[7] * stance;
                float fz = cz + base[2] * ff + base[5] * fs - base[8] * stance;
                solveKnee(hx, hy, hz, fx, fy, fz, half, half,
                        base[6] + base[3] * side * KNEE_OUT, base[7] + base[4] * side * KNEE_OUT, base[8] + base[5] * side * KNEE_OUT);
                float kx = knee[0];
                float ky = knee[1];
                float kz = knee[2];
                ribbon(em, hx, hy, hz, kx, ky, kz, halfWidth, MothAtlasRects.LEG);
                ribbon(em, kx, ky, kz, fx, fy, fz, halfWidth, MothAtlasRects.LEG);
            }
        }
    }

    private void drawFarBody(Emitter em, float s, float dist) {
        float front = (MothAnatomy.HEAD_PIVOT + MothAnatomy.HEAD_LENGTH) * s;
        float back = (MothAnatomy.ABDOMEN_PIVOT - MothAnatomy.ABDOMEN_LENGTH) * s;
        ribbon(em, cx + base[0] * front, cy + base[1] * front, cz + base[2] * front,
                cx + base[0] * back, cy + base[1] * back, cz + base[2] * back,
                legHalfWidth(FAR_BODY_HALF * s, dist), MothAtlasRects.THORAX.cell(1, 0));
    }

    /** Sombra igual a la de la mariposa (ovalo bajo el cuerpo, se desvanece con la altura, se angosta con las alas cerradas). */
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
