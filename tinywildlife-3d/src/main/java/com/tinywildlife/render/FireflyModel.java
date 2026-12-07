package com.tinywildlife.render;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.FireflyAnatomy;
import com.tinywildlife.creature.FireflyState;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;

/**
 * La luciernaga (LUCIERNAGA_PROMPTS F2), copia recortada de MothModel con el abanico del abejorro. Protorax chato con la cabeza debajo,
 * abdomen bajo los elitros y la linterna que sobresale atras. Elitros: dos tapas (cuarto de cuerpo de revolucion, 4 caras x 2 tramos)
 * articuladas atras del protorax; en vuelo se levantan 0.45 rad y se abren hacia afuera. Alas traseras: abanico en damero solo en
 * vuelo. Patas apoyadas posada y colgando en vuelo; antenas con temblor.
 *
 * Linterna: con intensidad, sus quads salen con luz maxima (FULL_BRIGHT) en el mismo lote del cuerpo y con el color de la variedad
 * mezclado desde el apagado; sin luz, la textura apagada con la luz del lugar. El cuerpo solo se dibuja a 14 bloques o menos.
 * Halo: lote aditivo aparte (InsectRenderer), un quad hacia la camara en el centro de la linterna. Sin sombra.
 */
final class FireflyModel extends InsectModel {
    private static final float BODY_MAX_DISTANCE = 14f;
    private static final float WIDEST_HALF = 0.18f;

    // Elitros.
    private static final float ELYTRA_OPEN_PITCH = 0.45f;
    private static final float ELYTRA_OPEN_ROLL = 0.35f;
    private static final int ELYTRA_RINGS = 3;
    private static final int ELYTRA_STEPS = 4;
    private static final float[] ELYTRA_ALONG = {0f, 0.5f, 1f};
    private static final float[] ELYTRA_PROFILE = {0.85f, 1f, 0.55f};
    /** De arriba (0) a un poco bajo el costado: cubre el abdomen de lado. */
    private static final float ELYTRA_ARC = 1.9f;
    private static final float[] ELYTRA_SHADE = {1f, 0.95f, 0.86f, 0.74f};

    // Abanico (el del abejorro).
    private static final float FAN_ANGLE = 0.55f;
    private static final float FAN_OPEN_MID = 0.95f;
    private static final float FAN_OPEN_SWING = 0.15f;
    private static final float FAN_WIDTH_PER_OPEN = 0.42f;
    private static final float FAN_FROM_FLAP = 0.5f;

    // Antenas y patas.
    private static final float ANTENNA_FWD = 0.85f;
    private static final float ANTENNA_SIDE = 0.45f;
    private static final float ANTENNA_UP = 0.45f;
    private static final float ANTENNA_TREMOR = 0.08f;
    private static final float ANTENNA_TREMOR_RATE = 0.4f;
    private static final float ANTENNA_ROOT_SIDE = 0.03f;
    private static final float ANTENNA_ROOT_UP = 0.02f;
    private static final float HIP_DOWN = 0.04f;
    private static final float KNEE_OUT = 0.6f;
    private static final float HANG_BACK = 0.45f;
    private static final float HANG_SIDE = 0.35f;
    private static final float HANG_DOWN = 0.85f;
    private static final float FAR_BODY_HALF = 0.16f;
    private static final float FAR_LANTERN_HALF = 0.12f;

    // Linterna: color apagado (0 a 255) que se mezcla hacia el de la variedad, y piso de brillo encendida.
    private static final float LANTERN_LIT_FROM = 0.05f;
    private static final float OFF_RED = 150f;
    private static final float OFF_GREEN = 128f;
    private static final float OFF_BLUE = 70f;
    private static final float LIT_FLOOR = 0.3f;

    // Halo.
    private static final float HALO_MIN = 0.01f;
    private static final float HALO_BASE = 0.18f;
    private static final float HALO_GAIN = 0.45f;
    private static final float HALO_MIN_PER_BLOCK = 0.004f;
    private static final float HALO_MIN_CAP = 0.8f;
    private static final float HALO_NEAR = 2f;
    private static final float HALO_NEAR_CAP = 0.6f;
    private static final double HALO_ALPHA_EXP = 1.2;

    private final float[] uv = new float[8];
    private final float[] foot = new float[3];
    private final float[] shell = new float[ELYTRA_RINGS * (ELYTRA_STEPS + 1) * 3];
    private float time;
    private float phase;
    private float glowScale = 1f;

    FireflyModel() {
        super(FireflyAnatomy.SPEC, FireflyAtlasRects.SPEC);
    }

    @Override
    float widestBodyHalf() {
        return WIDEST_HALF;
    }

    @Override
    float tiltPitch(Creature c, float partialTick) {
        return Mth.lerp(partialTick, c.firefly.prevPitch, c.firefly.pitch);
    }

    /** Sin sombra (pedido). */
    @Override
    void drawShadow(Emitter em, Creature c, float partialTick, float sx, float sy, float sz) {
    }

    @Override
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        if (dist > BODY_MAX_DISTANCE) {
            return;
        }
        FireflyState f = c.firefly;
        time = c.age + partialTick;
        phase = Mth.lerp(partialTick, f.prevWingPhase, f.wingPhase);
        float flap = Mth.lerp(partialTick, f.prevFlap, f.flap);
        float open = Mth.lerp(partialTick, f.prevElytra, f.elytra);
        float intensity = Mth.lerp(partialTick, f.prevIntensity, f.intensity);
        pose(c, partialTick, ox, oy, oz, dist);
        float s = c.size;
        farLod = lod == LOD_BODY_ONLY;
        ringStep = farLod ? 2 : 1;
        if (farLod) {
            drawFarBody(em, c, f, s, dist, intensity);
            return;
        }
        drawBody(em, c, f, s);
        drawLantern(em, c, f, s, intensity);
        for (int side = -1; side <= 1; side += 2) {
            drawElytron(em, s, side, open);
        }
        if (lod == LOD_FULL) {
            drawAntennae(em, c, s, dist);
            drawLegs(em, c, f, s, dist);
        }
        if (flap >= FAN_FROM_FLAP) {
            for (int side = -1; side <= 1; side += 2) {
                drawFan(em, c, side, FireflyAnatomy.WING_LENGTH * s);
            }
        }
    }

    // ---------------------------------------------------------------- cuerpo

    private void drawBody(Emitter em, Creature c, FireflyState f, float s) {
        sheenOn = false;
        Anatomy.Lathe pronotum = FireflyAnatomy.PRONOTUM;
        drawLathe(em, s, cx, cy, cz, base, pronotum, atlas.thorax(), -1, 0, null);
        AtlasRects.Rect cap = atlas.thorax().cell(1, 2);
        int last = Anatomy.RING_COUNT - 1;
        drawCap(em, s, 0, 1, base, pronotum.up()[0], pronotum.down()[0], cap);
        drawCap(em, s, last, -1, base, pronotum.up()[last], pronotum.down()[last], cap);

        float headHalf = s * FireflyAnatomy.HEAD_LENGTH * 0.5f;
        float px = cx + base[0] * s * FireflyAnatomy.HEAD_PIVOT;
        float py = cy + base[1] * s * FireflyAnatomy.HEAD_PIVOT;
        float pz = cz + base[2] * s * FireflyAnatomy.HEAD_PIVOT;
        float hcx = px + headAxes[0] * headHalf;
        float hcy = py + headAxes[1] * headHalf;
        float hcz = pz + headAxes[2] * headHalf;
        drawLathe(em, s, hcx, hcy, hcz, headAxes, FireflyAnatomy.HEAD, atlas.head(), 0, 1, atlas.headFrontCap());
        drawEyes(em, s, hcx, hcy, hcz);
        sheenOn = false;

        Anatomy.Lathe abdomen = f.female ? FireflyAnatomy.ABDOMEN_FEMALE : FireflyAnatomy.ABDOMEN;
        float abdHalf = s * abdomen.length() * 0.5f;
        px = cx + base[0] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        py = cy + base[1] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        pz = cz + base[2] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        drawLathe(em, s, px - abdAxes[0] * abdHalf, py - abdAxes[1] * abdHalf, pz - abdAxes[2] * abdHalf, abdAxes, abdomen,
                FireflyAtlasRects.HEAD, -1, 0, null);
    }

    /** Encendida: luz maxima y color de la variedad (desde el apagado); apagada: la textura marron con la luz del lugar. */
    private void drawLantern(Emitter em, Creature c, FireflyState f, float s, float intensity) {
        Anatomy.Lathe lantern = f.female ? FireflyAnatomy.LANTERN_FEMALE : FireflyAnatomy.LANTERN;
        // Centro de la linterna: desde el pivote del abdomen (atras del torax), LANTERN_CENTER hacia atras sobre el eje del abdomen.
        float back = s * FireflyAnatomy.LANTERN_CENTER;
        float lx = cx + base[0] * s * FireflyAnatomy.ABDOMEN_PIVOT - abdAxes[0] * back;
        float ly = cy + base[1] * s * FireflyAnatomy.ABDOMEN_PIVOT - abdAxes[1] * back;
        float lz = cz + base[2] * s * FireflyAnatomy.ABDOMEN_PIVOT - abdAxes[2] * back;
        AtlasRects.Skin skin = FireflyAtlasRects.LANTERN_OFF;
        boolean lit = intensity > LANTERN_LIT_FROM;
        if (lit) {
            skin = FireflyAtlasRects.LANTERN;
            SpeciesDef.FireflyVariety fv = f.fv;
            float bright = LIT_FLOOR + (1f - LIT_FLOOR) * intensity;
            em.setLight(LightTexture.FULL_BRIGHT);
            em.setColor(Math.round(Mth.lerp(intensity, OFF_RED, fv.red() * 255f) * bright),
                    Math.round(Mth.lerp(intensity, OFF_GREEN, fv.green() * 255f) * bright),
                    Math.round(Mth.lerp(intensity, OFF_BLUE, fv.blue() * 255f) * bright));
        }
        drawLathe(em, s, lx, ly, lz, abdAxes, lantern, skin, Anatomy.RING_COUNT - 1, -1, skin.cell(1, 4));
        if (lit) {
            em.setLight(c.light);
            em.setColor(Math.round(c.red * 255f), Math.round(c.green * 255f), Math.round(c.blue * 255f));
        }
    }

    /**
     * Un elitro: cascara de 3 anillos x 5 puntos sobre el eje del abdomen (de arriba hasta un poco bajo el costado), con bisagra arriba
     * del pivote del abdomen. Abierto: cabecea hacia arriba (las puntas suben) y alabea hacia afuera.
     */
    private void drawElytron(Emitter em, float s, int side, float open) {
        float w = FireflyAnatomy.ELYTRA_HALF_WIDTH * s * inflate;
        float h = w * FireflyAnatomy.ELYTRA_FLATNESS;
        float length = FireflyAnatomy.ELYTRA_LENGTH * s;
        float px = cx + base[0] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        float py = cy + base[1] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        float pz = cz + base[2] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        float hinge = h * ELYTRA_PROFILE[0];
        float hx = px + abdAxes[6] * hinge;
        float hy = py + abdAxes[7] * hinge;
        float hz = pz + abdAxes[8] * hinge;
        float p = open * ELYTRA_OPEN_PITCH;
        float q = open * ELYTRA_OPEN_ROLL;
        float cp = Mth.cos(p);
        float sp = Mth.sin(p);
        float cq = Mth.cos(q);
        float sq = Mth.sin(q);
        for (int i = 0; i < ELYTRA_RINGS; i++) {
            float a = -ELYTRA_ALONG[i] * length;
            float wi = w * ELYTRA_PROFILE[i];
            float hi = h * ELYTRA_PROFILE[i];
            for (int k = 0; k <= ELYTRA_STEPS; k++) {
                float theta = k * ELYTRA_ARC / ELYTRA_STEPS;
                float lat = Mth.sin(theta) * wi;
                float vert = Mth.cos(theta) * hi - hinge;
                int o = (i * (ELYTRA_STEPS + 1) + k) * 3;
                for (int axis = 0; axis < 3; axis++) {
                    float fwd = abdAxes[axis];
                    float right = abdAxes[3 + axis] * side;
                    float up = abdAxes[6 + axis];
                    // Cabeceo: las puntas (a < 0) suben. Alabeo: el arriba se inclina hacia afuera.
                    float f1 = fwd * cp - up * sp;
                    float u1 = up * cp + fwd * sp;
                    float r2 = right * cq - u1 * sq;
                    float u2 = u1 * cq + right * sq;
                    float origin = axis == 0 ? hx : axis == 1 ? hy : hz;
                    shell[o + axis] = origin + f1 * a + r2 * lat + u2 * vert;
                }
            }
        }
        for (int i = 0; i < ELYTRA_RINGS - 1; i++) {
            for (int k = 0; k < ELYTRA_STEPS; k++) {
                shellPoint(0, i, k);
                shellPoint(3, i, k + 1);
                shellPoint(6, i + 1, k + 1);
                shellPoint(9, i + 1, k);
                em.quad(quad, FireflyAtlasRects.ELYTRA.cell(i, k), ELYTRA_SHADE[k]);
            }
        }
    }

    private void shellPoint(int slot, int ring, int step) {
        int o = (ring * (ELYTRA_STEPS + 1) + step) * 3;
        quad[slot] = shell[o];
        quad[slot + 1] = shell[o + 1];
        quad[slot + 2] = shell[o + 2];
    }

    // ---------------------------------------------------------------- alas traseras

    /** Abanico: sale de costado a FAN_ANGLE sobre la horizontal del cuerpo y se abre segun la apertura (ruido a la fase del aleteo). */
    private void drawFan(Emitter em, Creature c, int side, float length) {
        float s = c.size;
        float open = FAN_OPEN_MID + FAN_OPEN_SWING * Noise.smooth(c.noiseSeed + 151L + side, phase);
        float cosA = Mth.cos(FAN_ANGLE);
        float sinA = Mth.sin(FAN_ANGLE);
        float outX = base[3] * side * cosA + base[6] * sinA;
        float outY = base[4] * side * cosA + base[7] * sinA;
        float outZ = base[5] * side * cosA + base[8] * sinA;
        float half = length * FAN_WIDTH_PER_OPEN * open * 0.5f;
        float fwd = FireflyAnatomy.WING_ROOT_FWD * s;
        float sd = FireflyAnatomy.WING_ROOT_SIDE * s * side;
        float up = FireflyAnatomy.WING_ROOT_UP * s;
        float rx = cx + base[0] * fwd + base[3] * sd + base[6] * up;
        float ry = cy + base[1] * fwd + base[4] * sd + base[7] * up;
        float rz = cz + base[2] * fwd + base[5] * sd + base[8] * up;
        float ex = rx + outX * length;
        float ey = ry + outY * length;
        float ez = rz + outZ * length;
        corner(0, rx, ry, rz, half);
        corner(3, ex, ey, ez, half);
        corner(6, ex, ey, ez, -half);
        corner(9, rx, ry, rz, -half);
        AtlasRects.Rect rect = FireflyAtlasRects.FAN;
        uv[0] = rect.u1();
        uv[1] = rect.v0();
        uv[2] = rect.u0();
        uv[3] = rect.v0();
        uv[4] = rect.u0();
        uv[5] = rect.v1();
        uv[6] = rect.u1();
        uv[7] = rect.v1();
        em.quadUv(quad, uv, 1f);
    }

    private void corner(int slot, float x, float y, float z, float along) {
        quad[slot] = x + base[0] * along;
        quad[slot + 1] = y + base[1] * along;
        quad[slot + 2] = z + base[2] * along;
    }

    // ---------------------------------------------------------------- antenas y patas

    private void drawAntennae(Emitter em, Creature c, float s, float dist) {
        float headLength = s * FireflyAnatomy.HEAD_LENGTH;
        float px = cx + base[0] * s * FireflyAnatomy.HEAD_PIVOT + headAxes[0] * headLength;
        float py = cy + base[1] * s * FireflyAnatomy.HEAD_PIVOT + headAxes[1] * headLength;
        float pz = cz + base[2] * s * FireflyAnatomy.HEAD_PIVOT + headAxes[2] * headLength;
        float halfWidth = legHalfWidth(s * FireflyAnatomy.ANTENNA_WIDTH * 0.5f, dist);
        float length = s * FireflyAnatomy.ANTENNA_LENGTH;
        for (int side = -1; side <= 1; side += 2) {
            float rx = px + headAxes[3] * side * ANTENNA_ROOT_SIDE * s + headAxes[6] * ANTENNA_ROOT_UP * s;
            float ry = py + headAxes[4] * side * ANTENNA_ROOT_SIDE * s + headAxes[7] * ANTENNA_ROOT_UP * s;
            float rz = pz + headAxes[5] * side * ANTENNA_ROOT_SIDE * s + headAxes[8] * ANTENNA_ROOT_UP * s;
            float spread = ANTENNA_SIDE + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 61L + side, time * ANTENNA_TREMOR_RATE);
            float rise = ANTENNA_UP + ANTENNA_TREMOR * Noise.smooth(c.noiseSeed + 67L + side, time * ANTENNA_TREMOR_RATE);
            float dx = headAxes[0] * ANTENNA_FWD + headAxes[3] * side * spread + headAxes[6] * rise;
            float dy = headAxes[1] * ANTENNA_FWD + headAxes[4] * side * spread + headAxes[7] * rise;
            float dz = headAxes[2] * ANTENNA_FWD + headAxes[5] * side * spread + headAxes[8] * rise;
            float inv = length / Mth.sqrt(dx * dx + dy * dy + dz * dz);
            ribbon(em, rx, ry, rz, rx + dx * inv, ry + dy * inv, rz + dz * inv, halfWidth, FireflyAtlasRects.ANTENNA);
        }
    }

    /** Posada: de la cadera al pie en la superficie, con rodilla. En vuelo: colgando hacia atras y abajo, una cinta. */
    private void drawLegs(Emitter em, Creature c, FireflyState f, float s, float dist) {
        float stance = c.species.anatomy().stanceHeight() * s;
        float length = FireflyAnatomy.LEG_LENGTH * s;
        float half = length * 0.5f;
        float halfWidth = legHalfWidth(s * FireflyAnatomy.LEG_WIDTH * 0.5f, dist);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float hf = FireflyAnatomy.HIP_FWD[i] * s;
                float hs = FireflyAnatomy.HIP_SIDE * s * side;
                float hx = cx + base[0] * hf + base[3] * hs - base[6] * HIP_DOWN * s;
                float hy = cy + base[1] * hf + base[4] * hs - base[7] * HIP_DOWN * s;
                float hz = cz + base[2] * hf + base[5] * hs - base[8] * HIP_DOWN * s;
                if (!f.perched) {
                    float dx = -base[0] * HANG_BACK + base[3] * side * HANG_SIDE - base[6] * HANG_DOWN;
                    float dy = -base[1] * HANG_BACK + base[4] * side * HANG_SIDE - base[7] * HANG_DOWN;
                    float dz = -base[2] * HANG_BACK + base[5] * side * HANG_SIDE - base[8] * HANG_DOWN;
                    float inv = length / Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    ribbon(em, hx, hy, hz, hx + dx * inv, hy + dy * inv, hz + dz * inv, halfWidth, FireflyAtlasRects.LEG);
                    continue;
                }
                float ff = FireflyAnatomy.FOOT_FWD[i] * s;
                float fs = FireflyAnatomy.FOOT_SIDE * s * side;
                foot[0] = cx + base[0] * ff + base[3] * fs - base[6] * stance;
                foot[1] = cy + base[1] * ff + base[4] * fs - base[7] * stance;
                foot[2] = cz + base[2] * ff + base[5] * fs - base[8] * stance;
                solveKnee(hx, hy, hz, foot[0], foot[1], foot[2], half, half,
                        base[6] + base[3] * side * KNEE_OUT, base[7] + base[4] * side * KNEE_OUT, base[8] + base[5] * side * KNEE_OUT);
                float kx = knee[0];
                float ky = knee[1];
                float kz = knee[2];
                ribbon(em, hx, hy, hz, kx, ky, kz, halfWidth, FireflyAtlasRects.LEG);
                ribbon(em, kx, ky, kz, foot[0], foot[1], foot[2], halfWidth, FireflyAtlasRects.LEG);
            }
        }
    }

    /** Lejos (hasta 14 bloques): una cinta de la cabeza a la cola y la linterna como punto hacia la camara. */
    private void drawFarBody(Emitter em, Creature c, FireflyState f, float s, float dist, float intensity) {
        float front = (FireflyAnatomy.HEAD_PIVOT + FireflyAnatomy.HEAD_LENGTH) * s;
        float back = (FireflyAnatomy.ABDOMEN_PIVOT - FireflyAnatomy.LANTERN_CENTER) * s;
        ribbon(em, cx + base[0] * front, cy + base[1] * front, cz + base[2] * front,
                cx + base[0] * back, cy + base[1] * back, cz + base[2] * back,
                legHalfWidth(FAR_BODY_HALF * s, dist), FireflyAtlasRects.PRONOTUM.cell(1, 0));
        if (intensity <= LANTERN_LIT_FROM) {
            return;
        }
        SpeciesDef.FireflyVariety fv = f.fv;
        em.setLight(LightTexture.FULL_BRIGHT);
        em.setColor(Math.round(fv.red() * 255f * intensity), Math.round(fv.green() * 255f * intensity),
                Math.round(fv.blue() * 255f * intensity));
        billboard(em, cx + base[0] * back, cy + base[1] * back, cz + base[2] * back, legHalfWidth(FAR_LANTERN_HALF * s, dist),
                FireflyAtlasRects.LANTERN.cell(1, 0), false);
        em.setLight(c.light);
        em.setColor(Math.round(c.red * 255f), Math.round(c.green * 255f), Math.round(c.blue * 255f));
    }

    // ---------------------------------------------------------------- halo

    @Override
    boolean hasHalos() {
        return true;
    }

    @Override
    void prepareHalos() {
        glowScale = ClientConfig.GLOW_SCALE.get().floatValue();
    }

    @Override
    float haloIntensity(Creature c, float partialTick) {
        return Mth.lerp(partialTick, c.firefly.prevIntensity, c.firefly.intensity);
    }

    /**
     * Tamano (0.18 + 0.45 i) x glowScale bloques; al menos distancia x 0.004 (tope 0.8) para que se vea de lejos; a menos de 2 bloques,
     * tope 0.6. Alfa i^1.2. El lote es aditivo: el color va premultiplicado por el alfa.
     */
    @Override
    void drawHalo(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist) {
        float i = haloIntensity(c, partialTick);
        if (i < HALO_MIN) {
            return;
        }
        pose(c, partialTick, ox, oy, oz, dist);
        float s = c.size;
        float pivotX = cx + base[0] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        float pivotY = cy + base[1] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        float pivotZ = cz + base[2] * s * FireflyAnatomy.ABDOMEN_PIVOT;
        float back = s * FireflyAnatomy.LANTERN_CENTER;
        float size = (HALO_BASE + HALO_GAIN * i) * glowScale;
        size = Math.max(size, Math.min(dist * HALO_MIN_PER_BLOCK, HALO_MIN_CAP));
        if (dist < HALO_NEAR) {
            size = Math.min(size, HALO_NEAR_CAP);
        }
        float alpha = (float) Math.pow(i, HALO_ALPHA_EXP);
        SpeciesDef.FireflyVariety fv = c.firefly.fv;
        em.setColor(Math.round(fv.red() * 255f * alpha), Math.round(fv.green() * 255f * alpha), Math.round(fv.blue() * 255f * alpha));
        billboard(em, pivotX - abdAxes[0] * back, pivotY - abdAxes[1] * back, pivotZ - abdAxes[2] * back, size * 0.5f,
                FireflyAtlasRects.HALO, true);
    }

    /** Cuadrado de medio lado half centrado en (x, y, z), de frente a la camara (en el origen); bothSides: tambien al reves. */
    private void billboard(Emitter em, float x, float y, float z, float half, AtlasRects.Rect rect, boolean bothSides) {
        float len = Mth.sqrt(x * x + y * y + z * z);
        if (len < 1e-4f) {
            return;
        }
        float vx = x / len;
        float vy = y / len;
        float vz = z / len;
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
        if (bothSides) {
            // El lote del halo descarta caras traseras: el reves asegura que se vea con cualquier orden de vertices.
            em.quadBack(quad, rect, 1f);
        }
    }
}
