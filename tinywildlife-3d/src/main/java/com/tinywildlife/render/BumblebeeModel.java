package com.tinywildlife.render;

import com.tinywildlife.creature.BumblebeeAnatomy;
import com.tinywildlife.creature.BumblebeeState;
import com.tinywildlife.creature.ButterflyState;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.PollenPuff;
import com.tinywildlife.creature.Surfaces;
import net.minecraft.util.Mth;

/**
 * El abejorro (ABEJORRO_PROMPTS F2), copia recortada de ButterflyModel: cuerpo torneado rechoncho (InsectModel), antenas acodadas con
 * temblor, probóscide al comer, patas posado (la del medio se levanta en la amenaza), canastas de polen del color de la ultima flor.
 *
 * Alas: en vuelo, un abanico por ala (sector translucido en damero) a 0.5 rad sobre la horizontal, con apertura de 0.8 a 1.1 rad que
 * cambia con ruido a la frecuencia del aleteo: no se anima el ala individual (a 20 ticks seria aliasing). Posado, las alas reales
 * plegadas hacia atras sobre el abdomen. Vibracion de polinizacion: el cuerpo tiembla +-0.01 bloques y +-0.04 rad con ruido por cuadro.
 * Todo en el lote de recorte. LOD: hasta 10 bloques completo; 10 a 24 cinta de cuerpo + abanicos; mas lejos cinta minima + abanicos.
 */
final class BumblebeeModel extends InsectModel {
    private static final float WIDEST_HALF = 0.25f;
    /** Abanico: angulo sobre la horizontal, apertura media y oscilacion (rad); ancho del quad por apertura. */
    private static final float FAN_ANGLE = 0.5f;
    private static final float FAN_OPEN_MID = 0.95f;
    private static final float FAN_OPEN_SWING = 0.15f;
    private static final float FAN_WIDTH_PER_OPEN = 0.42f;
    private static final float FAN_HIND_SHARE = 0.8f;
    private static final float FAN_HIND_LAG = 0.37f;
    /** Plegadas: angulo (abajo) y barrido hacia atras (rad). */
    private static final float FOLD_ANGLE = -0.3f;
    private static final float FOLD_SWEEP = 0.8f;
    private static final float FOLD_HIND_SWEEP = 0.95f;
    private static final float WING_ASPECT = 10f / 24f;
    private static final float WING_ROOT_V = 0.5f;
    private static final float HIND_LENGTH_SHARE = 0.8f;
    /** El abanico reemplaza a las alas plegadas desde esta mezcla de aleteo. */
    private static final float FAN_FROM_FLAP = 0.5f;
    /** Vibracion de polinizacion: bloques y rad, celdas de ruido por tick. */
    private static final float SHAKE_OFFSET = 0.01f;
    private static final float SHAKE_ROLL = 0.04f;
    private static final float SHAKE_RATE = 3.1f;
    /** Antenas: escapo hacia arriba y adelante, flagelo hacia afuera y un poco abajo; temblor de ruido. */
    private static final float ANTENNA_TREMOR = 0.08f;
    private static final float ANTENNA_TREMOR_RATE = 0.4f;
    private static final float ANTENNA_ROOT_SIDE = 0.05f;
    private static final float ANTENNA_ROOT_UP = 0.05f;
    private static final float SCAPE_FWD = 0.55f;
    private static final float SCAPE_UP = 0.8f;
    private static final float SCAPE_SIDE = 0.25f;
    private static final float FLAGELLUM_FWD = 0.9f;
    private static final float FLAGELLUM_SIDE = 0.45f;
    private static final float FLAGELLUM_DOWN = 0.25f;
    private static final float PROBOSCIS_FWD = 0.5f;
    private static final float PROBOSCIS_DOWN = 0.85f;
    private static final float HIP_DOWN = 0.08f;
    private static final float KNEE_OUT = 0.6f;
    /** Pata del medio levantada: el pie va adelante, afuera y arriba (fracciones del largo de la pata). */
    private static final float RAISED_FWD = 0.35f;
    private static final float RAISED_SIDE = 0.55f;
    private static final float RAISED_UP = 0.45f;
    /** Canasta: tamano (S) por carga; en vuelo cuelga bajo los costados del abdomen. */
    private static final float BASKET_SIZE = 0.12f;
    private static final float BASKET_FLIGHT_DOWN = 0.18f;
    private static final float BASKET_FLIGHT_BACK = -0.12f;
    private static final float BASKET_FLIGHT_SIDE = 0.16f;
    /** Grano de polen: 0.015 bloques. */
    private static final float GRAIN_HALF = 0.0075f;
    private static final float FAR_BODY_HALF = 0.2f;
    private static final float SHADOW_SPAN_SHARE = 0.55f;
    private static final float SHADOW_FADE_HEIGHT = 4f;
    private static final float SHADOW_LENGTH_SHARE = 0.75f;
    private static final int SHADOW_MAX_ALPHA = 200;

    private final float[] uv = new float[8];
    private final float[] foot = new float[3];
    private final float[] basket = new float[6];
    private float time;
    private float flap;
    private float phase;

    BumblebeeModel() {
        super(BumblebeeAnatomy.SPEC, BumblebeeAtlasRects.SPEC);
    }

    @Override
    float widestBodyHalf() {
        return WIDEST_HALF;
    }

    @Override
    float tiltRoll(Creature c, float partialTick) {
        BumblebeeState m = c.bumblebee;
        float shake = Mth.lerp(partialTick, m.prevShake, m.shake);
        return shake <= 0.001f ? 0f : SHAKE_ROLL * shake * Noise.smooth(c.noiseSeed + 83L, (c.age + partialTick) * SHAKE_RATE);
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
        BumblebeeState m = c.bumblebee;
        time = c.age + partialTick;
        flap = Mth.lerp(partialTick, s.prevFlap, s.flap);
        phase = (float) Mth.lerp((double) partialTick, s.prevWingPhase, s.wingPhase);
        pose(c, partialTick, ox, oy, oz, dist);
        float shake = Mth.lerp(partialTick, m.prevShake, m.shake);
        if (shake > 0.001f) {
            float t = time * SHAKE_RATE;
            float jx = SHAKE_OFFSET * shake * Noise.smooth(c.noiseSeed + 91L, t);
            float jy = SHAKE_OFFSET * shake * Noise.smooth(c.noiseSeed + 97L, t);
            float jz = SHAKE_OFFSET * shake * Noise.smooth(c.noiseSeed + 103L, t);
            cx += jx;
            cy += jy;
            cz += jz;
        }
        float sz = c.size;
        farLod = lod == LOD_BODY_ONLY;
        ringStep = 1;
        boolean redTail = "red_tailed".equals(c.variety.id());

        if (lod == LOD_FULL) {
            drawBody(em, sz, redTail ? BumblebeeAtlasRects.ABDOMEN_RED_TAILED : BumblebeeAtlasRects.ABDOMEN_BLACK);
            drawAntennae(em, c, sz, dist);
            if (s.feeding) {
                drawProboscis(em, sz, dist);
            }
            if (s.perched) {
                drawLegs(em, c, m, sz, dist, partialTick);
            }
        } else {
            drawFarBody(em, sz, dist);
        }
        float wingLength = (s.v.span() - BumblebeeAnatomy.BODY_GAP) * 0.5f * sz;
        for (int side = -1; side <= 1; side += 2) {
            if (flap >= FAN_FROM_FLAP) {
                drawFan(em, c, side, wingLength, 0);
                if (lod == LOD_FULL) {
                    drawFan(em, c, side, wingLength * FAN_HIND_SHARE, 1);
                }
            } else if (lod != LOD_BODY_ONLY) {
                drawFolded(em, side, wingLength, 0, sz);
                drawFolded(em, side, wingLength * HIND_LENGTH_SHARE, 1, sz);
            }
        }
        if (lod == LOD_FULL && m.load > 0.01f) {
            drawBaskets(em, c, s, m, sz, dist);
        }
        drawPollen(em, c, partialTick, ox, oy, oz, dist);
    }

    // ---------------------------------------------------------------- alas

    private float rootX(int part, int side, float s) {
        float fwd = (part == 0 ? BumblebeeAnatomy.FORE_ROOT_FWD : BumblebeeAnatomy.HIND_ROOT_FWD) * s;
        return cx + base[0] * fwd + base[3] * side * BumblebeeAnatomy.WING_ROOT_SIDE * s + base[6] * BumblebeeAnatomy.WING_ROOT_UP * s;
    }

    private float rootY(int part, int side, float s) {
        float fwd = (part == 0 ? BumblebeeAnatomy.FORE_ROOT_FWD : BumblebeeAnatomy.HIND_ROOT_FWD) * s;
        return cy + base[1] * fwd + base[4] * side * BumblebeeAnatomy.WING_ROOT_SIDE * s + base[7] * BumblebeeAnatomy.WING_ROOT_UP * s;
    }

    private float rootZ(int part, int side, float s) {
        float fwd = (part == 0 ? BumblebeeAnatomy.FORE_ROOT_FWD : BumblebeeAnatomy.HIND_ROOT_FWD) * s;
        return cz + base[2] * fwd + base[5] * side * BumblebeeAnatomy.WING_ROOT_SIDE * s + base[8] * BumblebeeAnatomy.WING_ROOT_UP * s;
    }

    /** Abanico: sale de costado a FAN_ANGLE sobre la horizontal del cuerpo y se abre hacia adelante y atras segun la apertura. */
    private void drawFan(Emitter em, Creature c, int side, float length, int part) {
        float s = c.size;
        float open = FAN_OPEN_MID + FAN_OPEN_SWING * Noise.smooth(c.noiseSeed + 151L + side + part * 7L,
                phase - part * FAN_HIND_LAG);
        float cosA = Mth.cos(FAN_ANGLE);
        float sinA = Mth.sin(FAN_ANGLE);
        float outX = base[3] * side * cosA + base[6] * sinA;
        float outY = base[4] * side * cosA + base[7] * sinA;
        float outZ = base[5] * side * cosA + base[8] * sinA;
        float half = length * FAN_WIDTH_PER_OPEN * open * 0.5f;
        float rx = rootX(part, side, s);
        float ry = rootY(part, side, s);
        float rz = rootZ(part, side, s);
        float ex = rx + outX * length;
        float ey = ry + outY * length;
        float ez = rz + outZ * length;
        // Borde de ataque (v0) adelante, borde de fuga (v1) atras; la raiz en u1.
        corner(0, rx, ry, rz, base[0], base[1], base[2], half);
        corner(3, ex, ey, ez, base[0], base[1], base[2], half);
        corner(6, ex, ey, ez, base[0], base[1], base[2], -half);
        corner(9, rx, ry, rz, base[0], base[1], base[2], -half);
        stripUv(BumblebeeAtlasRects.FAN);
        em.quadUv(quad, uv, 1f);
    }

    /** Ala real plegada: hacia atras y un poco abajo, sobre el abdomen. Un solo quad (sin culling: se ve de los dos lados). */
    private void drawFolded(Emitter em, int side, float length, int part, float size) {
        float sweep = -(part == 0 ? FOLD_SWEEP : FOLD_HIND_SWEEP);
        float cosS = Mth.cos(sweep);
        float sinS = Mth.sin(sweep);
        float cosA = Mth.cos(FOLD_ANGLE);
        float sinA = Mth.sin(FOLD_ANGLE);
        float outX = cosA * (base[3] * side * cosS + base[0] * sinS) + base[6] * sinA;
        float outY = cosA * (base[4] * side * cosS + base[1] * sinS) + base[7] * sinA;
        float outZ = cosA * (base[5] * side * cosS + base[2] * sinS) + base[8] * sinA;
        float backX = -base[0] * cosS + base[3] * side * sinS;
        float backY = -base[1] * cosS + base[4] * side * sinS;
        float backZ = -base[2] * cosS + base[5] * side * sinS;
        float chord = length * WING_ASPECT;
        float rx = rootX(part, side, size);
        float ry = rootY(part, side, size);
        float rz = rootZ(part, side, size);
        float ex = rx + outX * length;
        float ey = ry + outY * length;
        float ez = rz + outZ * length;
        float lead = -WING_ROOT_V * chord;
        float trail = (1f - WING_ROOT_V) * chord;
        corner(0, rx, ry, rz, backX, backY, backZ, lead);
        corner(3, ex, ey, ez, backX, backY, backZ, lead);
        corner(6, ex, ey, ez, backX, backY, backZ, trail);
        corner(9, rx, ry, rz, backX, backY, backZ, trail);
        stripUv(part == 0 ? BumblebeeAtlasRects.WING_FORE : BumblebeeAtlasRects.WING_HIND);
        em.quadUv(quad, uv, 1f);
    }

    /** u: raiz en u1, punta en u0; v0 borde de ataque, v1 borde de fuga. */
    private void stripUv(AtlasRects.Rect rect) {
        uv[0] = rect.u1();
        uv[1] = rect.v0();
        uv[2] = rect.u0();
        uv[3] = rect.v0();
        uv[4] = rect.u0();
        uv[5] = rect.v1();
        uv[6] = rect.u1();
        uv[7] = rect.v1();
    }

    private void corner(int slot, float x, float y, float z, float bx, float by, float bz, float along) {
        quad[slot] = x + bx * along;
        quad[slot + 1] = y + by * along;
        quad[slot + 2] = z + bz * along;
    }

    // ---------------------------------------------------------------- cabeza y patas

    private void drawAntennae(Emitter em, Creature c, float s, float dist) {
        float headLength = s * BumblebeeAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * BumblebeeAnatomy.HEAD_PIVOT;
        float py = cy + base[1] * s * BumblebeeAnatomy.HEAD_PIVOT;
        float pz = cz + base[2] * s * BumblebeeAnatomy.HEAD_PIVOT;
        float halfWidth = legHalfWidth(s * BumblebeeAnatomy.ANTENNA_WIDTH * 0.5f, dist);
        float scape = s * BumblebeeAnatomy.ANTENNA_LENGTH * BumblebeeAnatomy.ANTENNA_BASE_SHARE;
        float flagellum = s * BumblebeeAnatomy.ANTENNA_LENGTH - scape;
        for (int side = -1; side <= 1; side += 2) {
            float rx = px + headAxes[0] * headLength + headAxes[3] * side * ANTENNA_ROOT_SIDE * s + headAxes[6] * ANTENNA_ROOT_UP * s;
            float ry = py + headAxes[1] * headLength + headAxes[4] * side * ANTENNA_ROOT_SIDE * s + headAxes[7] * ANTENNA_ROOT_UP * s;
            float rz = pz + headAxes[2] * headLength + headAxes[5] * side * ANTENNA_ROOT_SIDE * s + headAxes[8] * ANTENNA_ROOT_UP * s;
            float dx = headAxes[0] * SCAPE_FWD + headAxes[3] * side * SCAPE_SIDE + headAxes[6] * SCAPE_UP;
            float dy = headAxes[1] * SCAPE_FWD + headAxes[4] * side * SCAPE_SIDE + headAxes[7] * SCAPE_UP;
            float dz = headAxes[2] * SCAPE_FWD + headAxes[5] * side * SCAPE_SIDE + headAxes[8] * SCAPE_UP;
            float inv = scape / Mth.sqrt(dx * dx + dy * dy + dz * dz);
            float kx = rx + dx * inv;
            float ky = ry + dy * inv;
            float kz = rz + dz * inv;
            ribbon(em, rx, ry, rz, kx, ky, kz, halfWidth, BumblebeeAtlasRects.ANTENNA);
            float spread = FLAGELLUM_SIDE + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 61L + side, time * ANTENNA_TREMOR_RATE);
            float drop = FLAGELLUM_DOWN + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 67L + side, time * ANTENNA_TREMOR_RATE);
            dx = headAxes[0] * FLAGELLUM_FWD + headAxes[3] * side * spread - headAxes[6] * drop;
            dy = headAxes[1] * FLAGELLUM_FWD + headAxes[4] * side * spread - headAxes[7] * drop;
            dz = headAxes[2] * FLAGELLUM_FWD + headAxes[5] * side * spread - headAxes[8] * drop;
            inv = flagellum / Mth.sqrt(dx * dx + dy * dy + dz * dz);
            ribbon(em, kx, ky, kz, kx + dx * inv, ky + dy * inv, kz + dz * inv, halfWidth, BumblebeeAtlasRects.ANTENNA);
        }
    }

    private void drawProboscis(Emitter em, float s, float dist) {
        float headLength = s * BumblebeeAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * BumblebeeAnatomy.HEAD_PIVOT + headAxes[0] * headLength;
        float py = cy + base[1] * s * BumblebeeAnatomy.HEAD_PIVOT + headAxes[1] * headLength;
        float pz = cz + base[2] * s * BumblebeeAnatomy.HEAD_PIVOT + headAxes[2] * headLength;
        float dx = headAxes[0] * PROBOSCIS_FWD - headAxes[6] * PROBOSCIS_DOWN;
        float dy = headAxes[1] * PROBOSCIS_FWD - headAxes[7] * PROBOSCIS_DOWN;
        float dz = headAxes[2] * PROBOSCIS_FWD - headAxes[8] * PROBOSCIS_DOWN;
        float inv = s * BumblebeeAnatomy.PROBOSCIS_LENGTH / Mth.sqrt(dx * dx + dy * dy + dz * dz);
        ribbon(em, px, py, pz, px + dx * inv, py + dy * inv, pz + dz * inv,
                legHalfWidth(s * BumblebeeAnatomy.PROBOSCIS_WIDTH * 0.5f, dist), BumblebeeAtlasRects.PROBOSCIS);
    }

    /** Tres por lado, de la cadera al pie en la superficie; la del medio sube hacia adelante y afuera con legRaise. */
    private void drawLegs(Emitter em, Creature c, BumblebeeState m, float s, float dist, float partialTick) {
        float stance = c.species.anatomy().stanceHeight() * s;
        float length = BumblebeeAnatomy.LEG_LENGTH * s;
        float half = length * 0.5f;
        float halfWidth = legHalfWidth(s * BumblebeeAnatomy.LEG_WIDTH * 0.5f, dist);
        float raise = Mth.lerp(partialTick, m.prevLegRaise, m.legRaise);
        int basketSlot = 0;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float hf = BumblebeeAnatomy.HIP_FWD[i] * s;
                float hs = BumblebeeAnatomy.HIP_SIDE * s * side;
                float hx = cx + base[0] * hf + base[3] * hs - base[6] * HIP_DOWN * s;
                float hy = cy + base[1] * hf + base[4] * hs - base[7] * HIP_DOWN * s;
                float hz = cz + base[2] * hf + base[5] * hs - base[8] * HIP_DOWN * s;
                float ff = BumblebeeAnatomy.FOOT_FWD[i] * s;
                float fs = BumblebeeAnatomy.FOOT_SIDE * s * side;
                foot[0] = cx + base[0] * ff + base[3] * fs - base[6] * stance;
                foot[1] = cy + base[1] * ff + base[4] * fs - base[7] * stance;
                foot[2] = cz + base[2] * ff + base[5] * fs - base[8] * stance;
                if (i == 1 && raise > 0.001f) {
                    for (int k = 0; k < 3; k++) {
                        float raised = (k == 0 ? hx : k == 1 ? hy : hz) + base[k] * RAISED_FWD * length
                                + base[3 + k] * side * RAISED_SIDE * length + base[6 + k] * RAISED_UP * length;
                        foot[k] = Mth.lerp(raise, foot[k], raised);
                    }
                }
                solveKnee(hx, hy, hz, foot[0], foot[1], foot[2], half, half,
                        base[6] + base[3] * side * KNEE_OUT, base[7] + base[4] * side * KNEE_OUT, base[8] + base[5] * side * KNEE_OUT);
                float kx = knee[0];
                float ky = knee[1];
                float kz = knee[2];
                ribbon(em, hx, hy, hz, kx, ky, kz, halfWidth, BumblebeeAtlasRects.LEG);
                ribbon(em, kx, ky, kz, foot[0], foot[1], foot[2], halfWidth, BumblebeeAtlasRects.LEG);
                if (i == 2) {
                    // Canasta en la tibia trasera.
                    basket[basketSlot] = Mth.lerp(BumblebeeAnatomy.BASKET_ALONG, kx, foot[0]);
                    basket[basketSlot + 1] = Mth.lerp(BumblebeeAnatomy.BASKET_ALONG, ky, foot[1]);
                    basket[basketSlot + 2] = Mth.lerp(BumblebeeAnatomy.BASKET_ALONG, kz, foot[2]);
                    basketSlot += 3;
                }
            }
        }
    }

    /** Canastas: un borron hacia la camara en cada pata trasera, de 0.12 S x carga, del color del ultimo polen. */
    private void drawBaskets(Emitter em, Creature c, ButterflyState s, BumblebeeState m, float sz, float dist) {
        if (!s.perched) {
            for (int i = 0; i < 2; i++) {
                int side = i == 0 ? -1 : 1;
                float f = BASKET_FLIGHT_BACK * sz;
                float sd = BASKET_FLIGHT_SIDE * sz * side;
                float d = BASKET_FLIGHT_DOWN * sz;
                basket[i * 3] = cx + base[0] * f + base[3] * sd - base[6] * d;
                basket[i * 3 + 1] = cy + base[1] * f + base[4] * sd - base[7] * d;
                basket[i * 3 + 2] = cz + base[2] * f + base[5] * sd - base[8] * d;
            }
        }
        setPollenColor(em, m.pollenColor);
        float half = legHalfWidth(BASKET_SIZE * sz * m.load * 0.5f, dist);
        for (int i = 0; i < 2; i++) {
            billboard(em, basket[i * 3], basket[i * 3 + 1], basket[i * 3 + 2], half, BumblebeeAtlasRects.POLLEN);
        }
        em.setColor(Math.round(c.red * 255f), Math.round(c.green * 255f), Math.round(c.blue * 255f));
    }

    /** Granos de PollenPuff de este individuo: posicion de mundo interpolada, relativa a la camara por el origen del cuerpo. */
    private void drawPollen(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist) {
        boolean any = false;
        float half = legHalfWidth(GRAIN_HALF, dist);
        for (int i = 0; i < PollenPuff.SIZE; i++) {
            if (PollenPuff.LIFE[i] <= 0 || PollenPuff.OWNER[i] != c.serial) {
                continue;
            }
            any = true;
            setPollenColor(em, PollenPuff.COLOR[i]);
            float px = (float) (Mth.lerp((double) partialTick, PollenPuff.PREV_X[i], PollenPuff.X[i]) - worldX) + ox;
            float py = (float) (Mth.lerp((double) partialTick, PollenPuff.PREV_Y[i], PollenPuff.Y[i]) - worldY) + oy;
            float pz = (float) (Mth.lerp((double) partialTick, PollenPuff.PREV_Z[i], PollenPuff.Z[i]) - worldZ) + oz;
            billboard(em, px, py, pz, half, BumblebeeAtlasRects.POLLEN);
        }
        if (any) {
            em.setColor(Math.round(c.red * 255f), Math.round(c.green * 255f), Math.round(c.blue * 255f));
        }
    }

    private static void setPollenColor(Emitter em, int rgb) {
        em.setColor((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    /** Cuadrado de medio lado half centrado en (x, y, z), de frente a la camara (en el origen). */
    private void billboard(Emitter em, float x, float y, float z, float half, AtlasRects.Rect rect) {
        float len = Mth.sqrt(x * x + y * y + z * z);
        if (len < 1e-4f) {
            return;
        }
        float vx = x / len;
        float vy = y / len;
        float vz = z / len;
        // derecha = vista x arriba del mundo; si la vista es vertical, se usa el eje x.
        float rx = -vz;
        float rz = vx;
        float rl = Mth.sqrt(rx * rx + rz * rz);
        if (rl < 1e-4f) {
            rx = 1f;
            rz = 0f;
            rl = 1f;
        }
        rx /= rl;
        rz /= rl;
        float ux = -vy * rz;
        float uy = rz * vx - rx * vz;
        float uz = vy * rx;
        quad[0] = x - rx * half + ux * half;
        quad[1] = y + uy * half;
        quad[2] = z - rz * half + uz * half;
        quad[3] = x + rx * half + ux * half;
        quad[4] = y + uy * half;
        quad[5] = z + rz * half + uz * half;
        quad[6] = x + rx * half - ux * half;
        quad[7] = y - uy * half;
        quad[8] = z + rz * half - uz * half;
        quad[9] = x - rx * half - ux * half;
        quad[10] = y - uy * half;
        quad[11] = z - rz * half - uz * half;
        em.quad(quad, rect);
    }

    /** Lejos: el cuerpo es una sola cinta de la cabeza a la cola, con el grosor minimo en pantalla. */
    private void drawFarBody(Emitter em, float s, float dist) {
        float front = (BumblebeeAnatomy.HEAD_PIVOT + BumblebeeAnatomy.HEAD_LENGTH) * s;
        float back = (BumblebeeAnatomy.ABDOMEN_PIVOT - BumblebeeAnatomy.ABDOMEN_LENGTH) * s;
        ribbon(em, cx + base[0] * front, cy + base[1] * front, cz + base[2] * front,
                cx + base[0] * back, cy + base[1] * back, cz + base[2] * back,
                legHalfWidth(FAR_BODY_HALF * s, dist), BumblebeeAtlasRects.THORAX.cell(1, 0));
    }

    /** Sombra proyectada como la mariposa: ovalo bajo el cuerpo que se desvanece de 0 a 4 bloques; posado, pegada a la superficie. */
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
        float hl = hw * SHADOW_LENGTH_SHARE;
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
