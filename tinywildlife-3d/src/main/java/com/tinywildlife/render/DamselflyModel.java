package com.tinywildlife.render;

import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.ButterflyState;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.DamselflyAnatomy;
import com.tinywildlife.creature.DamselflyState;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.Surfaces;
import com.tinywildlife.creature.WaterRipple;
import net.minecraft.util.Mth;

/**
 * La damisela (DAMSELFLY_PROMPTS F2), copia de DragonflyModel. Cuerpo: cabeza ancha con los ojos separados a los lados (color de la
 * variedad), torax y abdomen fino en 3 eslabones (el ultimo con su piel de punta); grosor minimo en pantalla por eslabon. Patas solo
 * posada; sin cercos.
 *
 * Alas (lote translucido): 4 iguales, delanteras y traseras en contrafase, amplitud +-0.35 rad con +-10 % de ruido; la onda es un
 * triangulo suavizado. Plegado (DamselflyState.fold): el ala sube hasta rest_fold.lift y despues gira rest_fold.sweep hacia atras
 * sobre el eje lateral, quedando a lo largo del abdomen con la cuerda vertical (borde de fuga arriba, para no cortar el abdomen).
 * Ondas del agua del individuo en el mismo lote. LOD como la libelula.
 */
final class DamselflyModel extends InsectModel {
    private static final float WIDEST_HALF = 0.10f;
    private static final float WING_MEAN = 0.0f;
    private static final float WING_AMPLITUDE = 0.35f;
    private static final float WING_JITTER = 0.10f;
    private static final float HIND_PHASE = 0.5f;
    private static final float FORE_SWEEP = 0.08f;
    private static final float HIND_SWEEP = -0.08f;
    private static final float OUTER_FLEX = 0.12f;
    private static final float WING_ROOT_V = 0.25f;
    private static final int WING_ALPHA = 205;
    private static final float HIP_DOWN = 0.04f;
    private static final float KNEE_OUT = 0.6f;
    private static final float FAR_BODY_HALF = 0.025f;
    private static final float SHADOW_SPAN_SHARE = 0.5f;
    private static final float SHADOW_LENGTH = 0.45f;
    private static final float SHADOW_FADE_HEIGHT = 3f;
    private static final int SHADOW_MAX_ALPHA = 170;
    private static final int RIPPLE_MAX_ALPHA = 200;

    private final float[] uv = new float[8];
    private final float[] foot = new float[3];
    private final float[] segAxes = new float[9];
    /** Direccion del ala y de la cuerda en el marco del cuerpo (adelante, lado, arriba), sin asignar por cuadro. */
    private final float[] out = new float[3];
    private final float[] chordDir = new float[3];
    private float eyeRed;
    private float eyeGreen;
    private float eyeBlue;
    private float liftAngle;
    private float sweepBack;

    DamselflyModel() {
        super(DamselflyAnatomy.SPEC, DamselflyAtlasRects.SPEC);
    }

    @Override
    boolean hasWings() {
        return true;
    }

    @Override
    float widestBodyHalf() {
        return WIDEST_HALF;
    }

    @Override
    float tiltPitch(Creature c, float partialTick) {
        DamselflyState d = c.damselfly;
        return Mth.lerp(partialTick, d.prevBodyPitch, d.bodyPitch);
    }

    @Override
    float tiltRoll(Creature c, float partialTick) {
        DamselflyState d = c.damselfly;
        return Mth.lerp(partialTick, d.prevRoll, d.roll);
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

    private static int column(Creature c) {
        ButterflyState s = c.butterfly;
        if (s.atlasColumn < 0) {
            s.atlasColumn = DamselflyAtlasRects.column(c.variety.id());
        }
        return s.atlasColumn;
    }

    @Override
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        ButterflyState s = c.butterfly;
        DamselflyState d = c.damselfly;
        pose(c, partialTick, ox, oy, oz, dist);
        float sz = c.size;
        int col = column(c);
        farLod = lod == LOD_BODY_ONLY;
        ringStep = 1;
        int[] eye = DamselflyAtlasRects.EYE_COLORS[col];
        eyeRed = eye[0];
        eyeGreen = eye[1];
        eyeBlue = eye[2];
        if (lod == LOD_BODY_ONLY) {
            drawFarBody(em, c, d, sz, dist, partialTick, col);
            return;
        }
        drawHeadAndThorax(em, sz, col);
        if (lod == LOD_FULL) {
            drawAbdomen(em, c, d, sz, dist, partialTick, col);
            if (s.perched) {
                drawLegs(em, c, sz, dist);
            }
        } else {
            drawAbdomenRibbon(em, c, d, sz, dist, partialTick, col);
        }
    }

    // ---------------------------------------------------------------- cuerpo

    private void drawHeadAndThorax(Emitter em, float s, int col) {
        sheenOn = true;
        em.useZone(Emitter.ZONE_THORAX);
        AtlasRects.Skin thorax = DamselflyAtlasRects.THORAXES[col];
        drawLathe(em, s, cx, cy, cz, base, anatomy.thorax(), thorax, -1, 0, null);
        AtlasRects.Rect thoraxCap = thorax.cell(1, 2);
        int last = Anatomy.RING_COUNT - 1;
        if (!farLod) {
            drawCap(em, s, 0, 1, base, anatomy.thorax().up()[0], anatomy.thorax().down()[0], thoraxCap);
            drawCap(em, s, last, -1, base, anatomy.thorax().up()[last], anatomy.thorax().down()[last], thoraxCap);
        }
        em.useZone(Emitter.ZONE_HEAD);
        float headHalf = s * anatomy.head().length() * 0.5f;
        float px = cx + base[0] * s * anatomy.headPivot();
        float py = cy + base[1] * s * anatomy.headPivot();
        float pz = cz + base[2] * s * anatomy.headPivot();
        float hcx = px + headAxes[0] * headHalf;
        float hcy = py + headAxes[1] * headHalf;
        float hcz = pz + headAxes[2] * headHalf;
        drawLathe(em, s, hcx, hcy, hcz, headAxes, anatomy.head(), DamselflyAtlasRects.HEADS[col], 0, 1, atlas.headFrontCap());
        drawEyes(em, s, hcx, hcy, hcz);
    }

    /** Ojos separados a los lados, con el color de la variedad. */
    @Override
    void drawEyes(Emitter em, float s, float hx, float hy, float hz) {
        em.setEyeColor(Math.round(eyeRed), Math.round(eyeGreen), Math.round(eyeBlue));
        sheenOn = false;
        eyeShading = true;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float off = eyeSpec.side() * s * side;
            float up = eyeSpec.up() * s;
            float fw = eyeSpec.fwd() * s;
            drawLathe(em, s, hx + headAxes[3] * off + headAxes[6] * up + headAxes[0] * fw,
                    hy + headAxes[4] * off + headAxes[7] * up + headAxes[1] * fw,
                    hz + headAxes[5] * off + headAxes[8] * up + headAxes[2] * fw,
                    headAxes, eyeLathe, eyeSkin, -1, 0, null);
        }
        eyeShading = false;
        em.restoreCreature();
        if (!farLod) {
            drawGlints(em, s, hx, hy, hz);
        }
        sheenOn = true;
    }

    /** Ejes del eslabon i: giro propio y cabeceo del abdomen (que ya trae la exhibicion y la punta hundida). */
    private void segmentFrame(Creature c, DamselflyState d, int i, float partialTick) {
        float yaw = Mth.lerp(partialTick, d.prevSegmentYaw[i], d.segmentYaw[i]);
        float pitch = Mth.lerp(partialTick, c.prevAbdomenPitch, c.abdomenPitch);
        partFrame(yaw, -pitch, segAxes);
    }

    private float segmentInflate(float s, float dist, int i) {
        return Mth.clamp(dist * MIN_HALF_WIDTH_PER_BLOCK / (s * DamselflyAnatomy.SEGMENT_HALF_WIDTH[i]), 1f, MAX_WIDENING);
    }

    private void drawAbdomen(Emitter em, Creature c, DamselflyState d, float s, float dist, float partialTick, int col) {
        em.useZone(Emitter.ZONE_ABDOMEN);
        float bodyInflate = inflate;
        float px = cx + base[0] * s * anatomy.abdomenPivot();
        float py = cy + base[1] * s * anatomy.abdomenPivot();
        float pz = cz + base[2] * s * anatomy.abdomenPivot();
        float length = s * DamselflyAnatomy.SEGMENT_LENGTH;
        for (int i = 0; i < DamselflyAnatomy.SEGMENTS; i++) {
            segmentFrame(c, d, i, partialTick);
            inflate = segmentInflate(s, dist, i);
            float half = length * 0.5f;
            boolean last = i == DamselflyAnatomy.SEGMENTS - 1;
            AtlasRects.Skin skin = last ? DamselflyAtlasRects.TIPS[col] : DamselflyAtlasRects.ABDOMENS[col];
            drawLathe(em, s, px - segAxes[0] * half, py - segAxes[1] * half, pz - segAxes[2] * half, segAxes,
                    DamselflyAnatomy.SEGMENT[i], skin, last ? Anatomy.RING_COUNT - 1 : -1, -1, atlas.abdomenBackCap());
            px -= segAxes[0] * length;
            py -= segAxes[1] * length;
            pz -= segAxes[2] * length;
        }
        inflate = bodyInflate;
    }

    private void drawAbdomenRibbon(Emitter em, Creature c, DamselflyState d, float s, float dist, float partialTick, int col) {
        float ax = cx + base[0] * s * anatomy.abdomenPivot();
        float ay = cy + base[1] * s * anatomy.abdomenPivot();
        float az = cz + base[2] * s * anatomy.abdomenPivot();
        float bx = ax;
        float by = ay;
        float bz = az;
        float length = s * DamselflyAnatomy.SEGMENT_LENGTH;
        for (int i = 0; i < DamselflyAnatomy.SEGMENTS; i++) {
            segmentFrame(c, d, i, partialTick);
            bx -= segAxes[0] * length;
            by -= segAxes[1] * length;
            bz -= segAxes[2] * length;
        }
        ribbon(em, ax, ay, az, bx, by, bz, legHalfWidth(s * DamselflyAnatomy.SEGMENT_HALF_WIDTH[1], dist),
                DamselflyAtlasRects.ABDOMENS[col].cell(1, 0));
    }

    private void drawFarBody(Emitter em, Creature c, DamselflyState d, float s, float dist, float partialTick, int col) {
        float front = (anatomy.headPivot() + DamselflyAnatomy.HEAD_LENGTH) * s;
        float ax = cx + base[0] * front;
        float ay = cy + base[1] * front;
        float az = cz + base[2] * front;
        segmentFrame(c, d, 0, partialTick);
        float back = s * DamselflyAnatomy.SEGMENT_LENGTH * DamselflyAnatomy.SEGMENTS;
        float jx = cx + base[0] * s * anatomy.abdomenPivot();
        float jy = cy + base[1] * s * anatomy.abdomenPivot();
        float jz = cz + base[2] * s * anatomy.abdomenPivot();
        ribbon(em, ax, ay, az, jx - segAxes[0] * back, jy - segAxes[1] * back, jz - segAxes[2] * back,
                legHalfWidth(FAR_BODY_HALF * s, dist), DamselflyAtlasRects.ABDOMENS[col].cell(1, 0));
    }

    /** Solo posada: tres por lado, de la cadera al pie en la superficie. */
    private void drawLegs(Emitter em, Creature c, float sz, float dist) {
        em.useZone(Emitter.ZONE_LEGS);
        float stance = c.species.anatomy().stanceHeight() * sz;
        float half = DamselflyAnatomy.LEG_LENGTH * sz * 0.5f;
        float halfWidth = legHalfWidth(sz * DamselflyAnatomy.LEG_WIDTH * 0.5f, dist);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float hf = DamselflyAnatomy.HIP_FWD[i] * sz;
                float hs = DamselflyAnatomy.HIP_SIDE * sz * side;
                float hx = cx + base[0] * hf + base[3] * hs - base[6] * HIP_DOWN * sz;
                float hy = cy + base[1] * hf + base[4] * hs - base[7] * HIP_DOWN * sz;
                float hz = cz + base[2] * hf + base[5] * hs - base[8] * HIP_DOWN * sz;
                float ff = DamselflyAnatomy.FOOT_FWD[i] * sz;
                float fs = DamselflyAnatomy.FOOT_SIDE * sz * side;
                foot[0] = cx + base[0] * ff + base[3] * fs - base[6] * stance;
                foot[1] = cy + base[1] * ff + base[4] * fs - base[7] * stance;
                foot[2] = cz + base[2] * ff + base[5] * fs - base[8] * stance;
                solveKnee(hx, hy, hz, foot[0], foot[1], foot[2], half, half,
                        base[6] + base[3] * side * KNEE_OUT, base[7] + base[4] * side * KNEE_OUT, base[8] + base[5] * side * KNEE_OUT);
                ribbon(em, hx, hy, hz, knee[0], knee[1], knee[2], halfWidth, DamselflyAtlasRects.LEG);
                ribbon(em, knee[0], knee[1], knee[2], foot[0], foot[1], foot[2], halfWidth, DamselflyAtlasRects.LEG);
            }
        }
    }

    // ---------------------------------------------------------------- alas y ondas (lote translucido)

    @Override
    void drawWings(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        ButterflyState s = c.butterfly;
        DamselflyState d = c.damselfly;
        pose(c, partialTick, ox, oy, oz, dist);
        float sz = c.size;
        int col = column(c);
        em.setPlain(c.light, 255, 255, 255, ox, oy, oz, dist);
        em.setAlpha(WING_ALPHA);
        liftAngle = c.species.damselfly().restFold().lift();
        sweepBack = c.species.damselfly().restFold().sweep();
        float flap = Mth.lerp(partialTick, s.prevFlap, s.flap);
        float fold = Mth.lerp(partialTick, d.prevFold, d.fold);
        float amp = Mth.lerp(partialTick, d.prevAmplitude, d.amplitude);
        double phase = Mth.lerp((double) partialTick, s.prevWingPhase, s.wingPhase);
        float length = (s.v.span() - DamselflyAnatomy.BODY_GAP) * 0.5f * sz;
        int strips = lod == LOD_FULL ? 2 : 1;
        for (int side = -1; side <= 1; side += 2) {
            drawWing(em, c, 0, side, length, strips, flap, fold, amp, phase, col);
            if (lod != LOD_BODY_ONLY) {
                drawWing(em, c, 1, side, length, strips, flap, fold, amp, phase, col);
            }
        }
        drawRipples(em, c, partialTick, ox, oy, oz);
    }

    /** Angulo de vuelo: media + amplitud x onda de triangulo suavizada (contrafase entre pares); quieta en la media si flap es 0. */
    private float flightAngle(Creature c, int part, int side, float flap, float amp, double phase) {
        if (flap <= 0.001f) {
            return WING_MEAN;
        }
        double ph = phase + part * HIND_PHASE;
        float frac = (float) (ph - Math.floor(ph));
        float tri = 1f - 4f * Math.abs(frac - 0.5f);
        float wave = tri * (1.5f - 0.5f * tri * tri);
        float a = WING_AMPLITUDE * amp * (1f + WING_JITTER * Noise.smooth(c.noiseSeed + 131L + part * 13L + side * 29L, (float) ph));
        return WING_MEAN + flap * a * wave;
    }

    /**
     * Direccion del ala (out) y de la cuerda (chordDir) en el marco del cuerpo para elevacion a, barrido sweep y plegado fold: eleva a
     * (hacia lift al plegar) y despues gira sweepBack x fold sobre el eje lateral (arriba hacia atras); la cuerda gira al reves.
     */
    private void wingFrame(float a, float sweep, float fold) {
        float elev = Mth.lerp(fold, a, liftAngle);
        float sw = sweep * (1f - fold);
        float b = sweepBack * fold;
        float cosA = Mth.cos(elev);
        float sinA = Mth.sin(elev);
        float cosS = Mth.cos(sw);
        float sinS = Mth.sin(sw);
        float cosB = Mth.cos(b);
        float sinB = Mth.sin(b);
        float of = cosA * sinS;
        float ou = sinA;
        out[0] = of * cosB - ou * sinB;
        out[1] = cosA * cosS;
        out[2] = ou * cosB + of * sinB;
        chordDir[0] = -cosS * cosB;
        chordDir[1] = sinS;
        chordDir[2] = cosS * sinB;
    }

    private void drawWing(Emitter em, Creature c, int part, int side, float length, int strips, float flap, float fold, float amp,
                          double phase, int col) {
        float s = c.size;
        float angle = flightAngle(c, part, side, flap, amp, phase);
        float sweep = part == 0 ? FORE_SWEEP : HIND_SWEEP;
        float chord = length * DamselflyAnatomy.WING_ASPECT;
        AtlasRects.Rect rect = DamselflyAtlasRects.WINGS[col];
        float fwd = (part == 0 ? DamselflyAnatomy.FORE_ROOT_FWD : DamselflyAnatomy.HIND_ROOT_FWD) * s;
        float rs = DamselflyAnatomy.WING_ROOT_SIDE * s * side;
        float ru = DamselflyAnatomy.WING_ROOT_UP * s;
        float rx = cx + base[0] * fwd + base[3] * rs + base[6] * ru;
        float ry = cy + base[1] * fwd + base[4] * rs + base[7] * ru;
        float rz = cz + base[2] * fwd + base[5] * rs + base[8] * ru;
        float lead = -WING_ROOT_V * chord;
        float trail = (1f - WING_ROOT_V) * chord;
        float uMid = strips == 2 ? Mth.lerp(0.5f, rect.u1(), rect.u0()) : rect.u0();
        float stripLength = length / strips;
        for (int k = 0; k < strips; k++) {
            float a = k == 0 ? angle : angle + (angle - WING_MEAN) * OUTER_FLEX * flap * (1f - fold);
            wingFrame(a, sweep, fold);
            float outX = base[0] * out[0] + base[3] * side * out[1] + base[6] * out[2];
            float outY = base[1] * out[0] + base[4] * side * out[1] + base[7] * out[2];
            float outZ = base[2] * out[0] + base[5] * side * out[1] + base[8] * out[2];
            float backX = base[0] * chordDir[0] + base[3] * side * chordDir[1] + base[6] * chordDir[2];
            float backY = base[1] * chordDir[0] + base[4] * side * chordDir[1] + base[7] * chordDir[2];
            float backZ = base[2] * chordDir[0] + base[5] * side * chordDir[1] + base[8] * chordDir[2];
            float ex = rx + outX * stripLength;
            float ey = ry + outY * stripLength;
            float ez = rz + outZ * stripLength;
            corner(0, rx, ry, rz, backX, backY, backZ, lead);
            corner(3, ex, ey, ez, backX, backY, backZ, lead);
            corner(6, ex, ey, ez, backX, backY, backZ, trail);
            corner(9, rx, ry, rz, backX, backY, backZ, trail);
            float uRoot = k == 0 ? rect.u1() : uMid;
            float uTip = k == 0 ? uMid : rect.u0();
            uv[0] = uRoot;
            uv[1] = rect.v0();
            uv[2] = uTip;
            uv[3] = rect.v0();
            uv[4] = uTip;
            uv[5] = rect.v1();
            uv[6] = uRoot;
            uv[7] = rect.v1();
            em.quadUv(quad, uv, 1f);
            rx = ex;
            ry = ey;
            rz = ez;
        }
    }

    private void corner(int slot, float x, float y, float z, float bx, float by, float bz, float along) {
        quad[slot] = x + bx * along;
        quad[slot + 1] = y + by * along;
        quad[slot + 2] = z + bz * along;
    }

    private void drawRipples(Emitter em, Creature c, float partialTick, float ox, float oy, float oz) {
        for (int i = 0; i < WaterRipple.SIZE; i++) {
            int age = WaterRipple.AGE[i];
            if (age >= WaterRipple.LIFE_TICKS || WaterRipple.OWNER[i] != c.serial) {
                continue;
            }
            float t = age + partialTick;
            float r = WaterRipple.radius(t);
            em.setAlpha(Math.round(RIPPLE_MAX_ALPHA * Math.max(0f, 1f - t / WaterRipple.LIFE_TICKS)));
            float px = (float) (WaterRipple.X[i] - worldX) + ox;
            float py = (float) (WaterRipple.Y[i] - worldY) + oy;
            float pz = (float) (WaterRipple.Z[i] - worldZ) + oz;
            quad[0] = px - r;
            quad[1] = py;
            quad[2] = pz - r;
            quad[3] = px + r;
            quad[4] = py;
            quad[5] = pz - r;
            quad[6] = px + r;
            quad[7] = py;
            quad[8] = pz + r;
            quad[9] = px - r;
            quad[10] = py;
            quad[11] = pz + r;
            em.quad(quad, DamselflyAtlasRects.RIPPLE);
        }
        em.setAlpha(255);
    }

    // ---------------------------------------------------------------- sombra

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
        float hw = 0.5f * SHADOW_SPAN_SHARE * s.v.span() * size;
        float hl = SHADOW_LENGTH * size;
        px -= fx * hl * 0.5f;
        py -= fy * hl * 0.5f;
        pz -= fz * hl * 0.5f;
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
