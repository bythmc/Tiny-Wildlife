package com.tinywildlife.render;

import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.ButterflyState;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.DragonflyAnatomy;
import com.tinywildlife.creature.DragonflyState;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.Surfaces;
import com.tinywildlife.creature.WaterRipple;
import net.minecraft.util.Mth;

/**
 * La libelula (LIBELULA_PROMPTS F2), copia recortada de ButterflyModel y BumblebeeModel. Cuerpo torneado: cabeza con ojos grandes
 * del color de la variedad, torax mas alto que ancho y abdomen en 3 eslabones articulados (cada uno pivota en su extremo delantero y
 * sigue al anterior con retraso: DragonflyState.segmentYaw). El abdomen tiene su propio grosor minimo en pantalla (distancia * 0.0012,
 * tope 2.5x) en todos los niveles de detalle. Patas apoyadas posada y recogidas adelante en vuelo (cesto de caza); cercos.
 *
 * Alas (lote translucido, como las de la mosca): 4 independientes, delanteras y traseras en contrafase (medio ciclo), angulo medio
 * 0.05 rad y amplitud +-0.22 (+-0.30 suspendida) con +-10 % de ruido continuo; la onda del golpe es un triangulo suavizado (no un
 * seno). Posada: horizontales, caidas -0.10 / -0.06. Salida de caza: atras 0.15 rad. Ondas del agua (WaterRipple) del individuo en el
 * mismo lote. LOD: hasta 10 bloques todo con alas de 2 franjas; 10 a 24 abdomen en 1 cinta y alas de 1 franja; mas lejos cinta
 * minima y 2 quads de ala.
 */
final class DragonflyModel extends InsectModel {
    private static final float WIDEST_HALF = 0.065f;
    private static final float WING_MEAN = 0.05f;
    private static final float WING_AMPLITUDE = 0.22f;
    private static final float WING_HOVER_AMPLITUDE = 0.30f;
    private static final float WING_JITTER = 0.10f;
    private static final float HIND_PHASE = 0.5f;
    private static final float FORE_REST = -0.10f;
    private static final float HIND_REST = -0.06f;
    /** Barrido en el plano del cuerpo (positivo = hacia adelante): delanteras casi perpendiculares, traseras un poco atras. */
    private static final float FORE_SWEEP = 0.05f;
    private static final float HIND_SWEEP = -0.12f;
    private static final float SALLY_SWEEP_BACK = 0.15f;
    /** La franja exterior se dobla un poco mas que la interior (flexion del ala). */
    private static final float OUTER_FLEX = 0.15f;
    /** La raiz queda en esta fraccion de la cuerda desde el borde de ataque. */
    private static final float WING_ROOT_V = 0.25f;
    private static final int WING_ALPHA = 205;
    /** Curvatura extra de los eslabones 2 y 3 en el toque (rad por eslabon). */
    private static final float DIP_CURL = -0.15f;
    private static final float CERCUS_SPLAY = 0.35f;
    /** Patas en vuelo: pie adelante, abajo y apenas afuera (fracciones del largo de la pata). */
    private static final float BASKET_FWD = 0.45f;
    private static final float BASKET_DOWN = 0.35f;
    private static final float BASKET_SIDE = 0.12f;
    private static final float HIP_DOWN = 0.05f;
    private static final float KNEE_OUT = 0.6f;
    private static final float FAR_BODY_HALF = 0.035f;
    private static final float SHADOW_SPAN_SHARE = 0.5f;
    private static final float SHADOW_LENGTH = 0.5f;
    private static final float SHADOW_FADE_HEIGHT = 4f;
    private static final int SHADOW_MAX_ALPHA = 190;
    private static final int RIPPLE_MAX_ALPHA = 220;

    private final float[] uv = new float[8];
    private final float[] foot = new float[3];
    private final float[] segAxes = new float[9];
    /** Punta del abdomen (ultimo pivote) y su eje, para los cercos. */
    private final float[] tip = new float[3];
    private float eyeRed;
    private float eyeGreen;
    private float eyeBlue;

    DragonflyModel() {
        super(DragonflyAnatomy.SPEC, DragonflyAtlasRects.SPEC);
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
        DragonflyState d = c.dragonfly;
        return Mth.lerp(partialTick, d.prevBodyPitch, d.bodyPitch);
    }

    @Override
    float tiltRoll(Creature c, float partialTick) {
        DragonflyState d = c.dragonfly;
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
            s.atlasColumn = DragonflyAtlasRects.column(c.variety.id());
        }
        return s.atlasColumn;
    }

    @Override
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        ButterflyState s = c.butterfly;
        DragonflyState d = c.dragonfly;
        pose(c, partialTick, ox, oy, oz, dist);
        float sz = c.size;
        int col = column(c);
        farLod = lod == LOD_BODY_ONLY;
        ringStep = 1;
        int[] eye = DragonflyAtlasRects.EYE_COLORS[col];
        eyeRed = eye[0];
        eyeGreen = eye[1];
        eyeBlue = eye[2];
        if (lod == LOD_BODY_ONLY) {
            drawFarBody(em, c, d, sz, dist, partialTick);
            return;
        }
        drawHeadAndThorax(em, sz, col);
        if (lod == LOD_FULL) {
            drawAbdomen(em, c, d, sz, dist, partialTick, col);
            drawCerci(em, d, sz, dist);
            drawLegs(em, c, s, sz, dist);
        } else {
            drawAbdomenRibbon(em, c, d, sz, dist, partialTick, col);
        }
    }

    // ---------------------------------------------------------------- cuerpo

    /** Torax (con tapas), cabeza y ojos, como InsectModel.drawBody pero con las pieles de la variedad y sin el abdomen. */
    private void drawHeadAndThorax(Emitter em, float s, int col) {
        sheenOn = true;
        em.useZone(Emitter.ZONE_THORAX);
        AtlasRects.Skin thorax = DragonflyAtlasRects.THORAXES[col];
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
        drawLathe(em, s, hcx, hcy, hcz, headAxes, anatomy.head(), DragonflyAtlasRects.HEADS[col], 0, 1,
                atlas.headFrontCap());
        drawEyes(em, s, hcx, hcy, hcz);
    }

    /** Ojos con el color de la variedad (InsectModel los pinta con el color fijo de la anatomia). */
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

    /** Ejes del eslabon i (giro propio interpolado y cabeceo del abdomen, mas la curva del toque en los de atras). */
    private void segmentFrame(Creature c, DragonflyState d, int i, float partialTick) {
        float yaw = Mth.lerp(partialTick, d.prevSegmentYaw[i], d.segmentYaw[i]);
        float pitch = Mth.lerp(partialTick, c.prevAbdomenPitch, c.abdomenPitch)
                + DIP_CURL * i * Mth.lerp(partialTick, d.prevDip, d.dip);
        partFrame(yaw, -pitch, segAxes);
    }

    /** Ensanchado propio de un eslabon: grosor minimo en pantalla (distancia * 0.0012), tope 2.5x. */
    private float segmentInflate(float s, float dist, int i) {
        return Mth.clamp(dist * MIN_HALF_WIDTH_PER_BLOCK / (s * DragonflyAnatomy.SEGMENT_HALF_WIDTH[i]), 1f, MAX_WIDENING);
    }

    private void drawAbdomen(Emitter em, Creature c, DragonflyState d, float s, float dist, float partialTick, int col) {
        em.useZone(Emitter.ZONE_ABDOMEN);
        AtlasRects.Skin skin = DragonflyAtlasRects.ABDOMENS[col];
        float bodyInflate = inflate;
        float px = cx + base[0] * s * anatomy.abdomenPivot();
        float py = cy + base[1] * s * anatomy.abdomenPivot();
        float pz = cz + base[2] * s * anatomy.abdomenPivot();
        float length = s * DragonflyAnatomy.SEGMENT_LENGTH;
        for (int i = 0; i < DragonflyAnatomy.SEGMENTS; i++) {
            segmentFrame(c, d, i, partialTick);
            inflate = segmentInflate(s, dist, i);
            float half = length * 0.5f;
            boolean last = i == DragonflyAnatomy.SEGMENTS - 1;
            drawLathe(em, s, px - segAxes[0] * half, py - segAxes[1] * half, pz - segAxes[2] * half, segAxes,
                    DragonflyAnatomy.SEGMENT[i], skin, last ? Anatomy.RING_COUNT - 1 : -1, -1, atlas.abdomenBackCap());
            px -= segAxes[0] * length;
            py -= segAxes[1] * length;
            pz -= segAxes[2] * length;
        }
        tip[0] = px;
        tip[1] = py;
        tip[2] = pz;
        inflate = bodyInflate;
    }

    /** 10 a 24 bloques: el abdomen es una sola cinta desde la juntura con el torax hasta la punta (siguiendo los eslabones). */
    private void drawAbdomenRibbon(Emitter em, Creature c, DragonflyState d, float s, float dist, float partialTick, int col) {
        float ax = cx + base[0] * s * anatomy.abdomenPivot();
        float ay = cy + base[1] * s * anatomy.abdomenPivot();
        float az = cz + base[2] * s * anatomy.abdomenPivot();
        float bx = ax;
        float by = ay;
        float bz = az;
        float length = s * DragonflyAnatomy.SEGMENT_LENGTH;
        for (int i = 0; i < DragonflyAnatomy.SEGMENTS; i++) {
            segmentFrame(c, d, i, partialTick);
            bx -= segAxes[0] * length;
            by -= segAxes[1] * length;
            bz -= segAxes[2] * length;
        }
        ribbon(em, ax, ay, az, bx, by, bz, legHalfWidth(s * DragonflyAnatomy.SEGMENT_HALF_WIDTH[1], dist),
                DragonflyAtlasRects.ABDOMENS[col].cell(1, 0));
    }

    /** Lejos: cabeza a punta en una cinta minima (el abdomen se curva con su primer eslabon). */
    private void drawFarBody(Emitter em, Creature c, DragonflyState d, float s, float dist, float partialTick) {
        float front = (anatomy.headPivot() + DragonflyAnatomy.HEAD_LENGTH) * s;
        float ax = cx + base[0] * front;
        float ay = cy + base[1] * front;
        float az = cz + base[2] * front;
        segmentFrame(c, d, 0, partialTick);
        float back = s * DragonflyAnatomy.SEGMENT_LENGTH * DragonflyAnatomy.SEGMENTS;
        float jx = cx + base[0] * s * anatomy.abdomenPivot();
        float jy = cy + base[1] * s * anatomy.abdomenPivot();
        float jz = cz + base[2] * s * anatomy.abdomenPivot();
        int col = column(c);
        ribbon(em, ax, ay, az, jx - segAxes[0] * back, jy - segAxes[1] * back, jz - segAxes[2] * back,
                legHalfWidth(FAR_BODY_HALF * s, dist), DragonflyAtlasRects.ABDOMENS[col].cell(1, 0));
    }

    private void drawCerci(Emitter em, DragonflyState d, float s, float dist) {
        float length = s * DragonflyAnatomy.CERCUS_LENGTH;
        float halfWidth = legHalfWidth(s * DragonflyAnatomy.CERCUS_WIDTH * 0.5f, dist);
        float cos = Mth.cos(CERCUS_SPLAY);
        float sin = Mth.sin(CERCUS_SPLAY);
        for (int side = -1; side <= 1; side += 2) {
            float dx = -segAxes[0] * cos + segAxes[3] * side * sin;
            float dy = -segAxes[1] * cos + segAxes[4] * side * sin;
            float dz = -segAxes[2] * cos + segAxes[5] * side * sin;
            ribbon(em, tip[0], tip[1], tip[2], tip[0] + dx * length, tip[1] + dy * length, tip[2] + dz * length, halfWidth,
                    DragonflyAtlasRects.CERCUS);
        }
    }

    /** Tres por lado: posada, de la cadera al pie en la superficie; en vuelo, recogidas adelante y abajo (cesto de caza). */
    private void drawLegs(Emitter em, Creature c, ButterflyState s, float sz, float dist) {
        em.useZone(Emitter.ZONE_LEGS);
        float stance = c.species.anatomy().stanceHeight() * sz;
        float length = DragonflyAnatomy.LEG_LENGTH * sz;
        float half = length * 0.5f;
        float halfWidth = legHalfWidth(sz * DragonflyAnatomy.LEG_WIDTH * 0.5f, dist);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float hf = DragonflyAnatomy.HIP_FWD[i] * sz;
                float hs = DragonflyAnatomy.HIP_SIDE * sz * side;
                float hx = cx + base[0] * hf + base[3] * hs - base[6] * HIP_DOWN * sz;
                float hy = cy + base[1] * hf + base[4] * hs - base[7] * HIP_DOWN * sz;
                float hz = cz + base[2] * hf + base[5] * hs - base[8] * HIP_DOWN * sz;
                if (s.perched) {
                    float ff = DragonflyAnatomy.FOOT_FWD[i] * sz;
                    float fs = DragonflyAnatomy.FOOT_SIDE * sz * side;
                    foot[0] = cx + base[0] * ff + base[3] * fs - base[6] * stance;
                    foot[1] = cy + base[1] * ff + base[4] * fs - base[7] * stance;
                    foot[2] = cz + base[2] * ff + base[5] * fs - base[8] * stance;
                } else {
                    float fwd = BASKET_FWD * length;
                    float down = BASKET_DOWN * length;
                    float out = BASKET_SIDE * length * side;
                    foot[0] = hx + base[0] * fwd + base[3] * out - base[6] * down;
                    foot[1] = hy + base[1] * fwd + base[4] * out - base[7] * down;
                    foot[2] = hz + base[2] * fwd + base[5] * out - base[8] * down;
                }
                solveKnee(hx, hy, hz, foot[0], foot[1], foot[2], half, half,
                        base[6] + base[3] * side * KNEE_OUT, base[7] + base[4] * side * KNEE_OUT, base[8] + base[5] * side * KNEE_OUT);
                ribbon(em, hx, hy, hz, knee[0], knee[1], knee[2], halfWidth, DragonflyAtlasRects.LEG);
                ribbon(em, knee[0], knee[1], knee[2], foot[0], foot[1], foot[2], halfWidth, DragonflyAtlasRects.LEG);
            }
        }
    }

    // ---------------------------------------------------------------- alas y ondas (lote translucido)

    @Override
    void drawWings(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        ButterflyState s = c.butterfly;
        DragonflyState d = c.dragonfly;
        pose(c, partialTick, ox, oy, oz, dist);
        float sz = c.size;
        int col = column(c);
        em.setPlain(c.light, 255, 255, 255, ox, oy, oz, dist);
        em.setAlpha(WING_ALPHA);
        float flap = Mth.lerp(partialTick, s.prevFlap, s.flap);
        float hover = Mth.lerp(partialTick, d.prevHover, d.hover);
        float back = Mth.lerp(partialTick, d.prevWingBack, d.wingBack) * SALLY_SWEEP_BACK;
        double phase = Mth.lerp((double) partialTick, s.prevWingPhase, s.wingPhase);
        float length = (s.v.span() - DragonflyAnatomy.BODY_GAP) * 0.5f * sz;
        int strips = lod == LOD_FULL ? 2 : 1;
        for (int side = -1; side <= 1; side += 2) {
            drawWing(em, c, 0, side, length, strips, flap, hover, back, phase, col);
            if (lod != LOD_BODY_ONLY) {
                drawWing(em, c, 1, side, length * DragonflyAnatomy.HIND_LENGTH_SHARE, strips, flap, hover, back, phase, col);
            }
        }
        drawRipples(em, c, partialTick, ox, oy, oz);
    }

    /** Angulo del ala: reposo caido, o en vuelo media + amplitud x onda de triangulo suavizada (contrafase entre pares). */
    private float wingAngle(Creature c, int part, int side, float flap, float hover, double phase) {
        float rest = part == 0 ? FORE_REST : HIND_REST;
        if (flap <= 0.001f) {
            return rest;
        }
        double ph = phase + part * HIND_PHASE;
        float frac = (float) (ph - Math.floor(ph));
        float tri = 1f - 4f * Math.abs(frac - 0.5f);
        float wave = tri * (1.5f - 0.5f * tri * tri);
        float amp = Mth.lerp(hover, WING_AMPLITUDE, WING_HOVER_AMPLITUDE)
                * (1f + WING_JITTER * Noise.smooth(c.noiseSeed + 131L + part * 13L + side * 29L, (float) ph));
        return Mth.lerp(flap, rest, WING_MEAN + amp * wave);
    }

    private void drawWing(Emitter em, Creature c, int part, int side, float length, int strips, float flap, float hover, float back,
                          double phase, int col) {
        float s = c.size;
        float angle = wingAngle(c, part, side, flap, hover, phase);
        float sweep = (part == 0 ? FORE_SWEEP : HIND_SWEEP) - back;
        float chord = length * (part == 0 ? DragonflyAnatomy.FORE_ASPECT : DragonflyAnatomy.HIND_ASPECT);
        AtlasRects.Rect rect = part == 0 ? DragonflyAtlasRects.WINGS_FORE[col] : DragonflyAtlasRects.WINGS_HIND[col];
        float fwd = (part == 0 ? DragonflyAnatomy.FORE_ROOT_FWD : DragonflyAnatomy.HIND_ROOT_FWD) * s;
        float rs = DragonflyAnatomy.WING_ROOT_SIDE * s * side;
        float ru = DragonflyAnatomy.WING_ROOT_UP * s;
        float rx = cx + base[0] * fwd + base[3] * rs + base[6] * ru;
        float ry = cy + base[1] * fwd + base[4] * rs + base[7] * ru;
        float rz = cz + base[2] * fwd + base[5] * rs + base[8] * ru;
        float cosS = Mth.cos(sweep);
        float sinS = Mth.sin(sweep);
        float backX = -base[0] * cosS + base[3] * side * sinS;
        float backY = -base[1] * cosS + base[4] * side * sinS;
        float backZ = -base[2] * cosS + base[5] * side * sinS;
        float lead = -WING_ROOT_V * chord;
        float trail = (1f - WING_ROOT_V) * chord;
        float u1 = rect.u1();
        float uMid = strips == 2 ? Mth.lerp(0.5f, rect.u1(), rect.u0()) : rect.u0();
        float stripLength = length / strips;
        for (int k = 0; k < strips; k++) {
            float a = k == 0 ? angle : angle + (angle - WING_MEAN) * OUTER_FLEX * flap;
            float cosA = Mth.cos(a);
            float sinA = Mth.sin(a);
            float outX = cosA * (base[3] * side * cosS + base[0] * sinS) + base[6] * sinA;
            float outY = cosA * (base[4] * side * cosS + base[1] * sinS) + base[7] * sinA;
            float outZ = cosA * (base[5] * side * cosS + base[2] * sinS) + base[8] * sinA;
            float ex = rx + outX * stripLength;
            float ey = ry + outY * stripLength;
            float ez = rz + outZ * stripLength;
            corner(0, rx, ry, rz, backX, backY, backZ, lead);
            corner(3, ex, ey, ez, backX, backY, backZ, lead);
            corner(6, ex, ey, ez, backX, backY, backZ, trail);
            corner(9, rx, ry, rz, backX, backY, backZ, trail);
            float uRoot = k == 0 ? u1 : uMid;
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

    /** Ondas de este individuo: quad horizontal sobre el agua que crece y se desvanece. */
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
            em.quad(quad, DragonflyAtlasRects.RIPPLE);
        }
        em.setAlpha(255);
    }

    // ---------------------------------------------------------------- sombra

    /** Ovalo bajo el cuerpo (largo del cuerpo, ancho de media envergadura) que se desvanece de 0 a 4 bloques; sobre el agua, en ella. */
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
        // El cuerpo cae atras del torax: el ovalo se corre medio largo hacia el abdomen.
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
