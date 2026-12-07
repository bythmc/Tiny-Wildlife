package com.tinywildlife.render;

import com.tinywildlife.creature.Angles;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.FlyAnatomy;
import com.tinywildlife.creature.FlyState;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.util.Mth;

/**
 * La mosca: lo que tiene de propio sobre InsectModel (cuerpo, ojos, cintas y sombra): tres pares de patas de dos huesos que posadas
 * siguen los pies de FlyGait (en el mundo) y en el aire cuelgan del cuerpo, mezcladas segun surfaceBlend (1 posada, 0 volando), y
 * dos alas de doble cara. Las alas se dibujan en su propio lote translucido (drawWings), el cuerpo y las patas en el lote de recorte
 * (draw). Su posicion es el centro del torax.
 */
final class FlyModel extends InsectModel {

    private static final float WING_SHADE = 1f;
    /** Patas colgando en vuelo, desde la cadera y en S: cuanto bajan, cuanto se abren y cuanto se corren hacia adelante (por par). */
    private static final float HANG_DROP = 0.30f;
    private static final float HANG_OUT = 0.14f;
    private static final float[] HANG_FWD = {0.12f, 0.0f, -0.14f};
    /** Patas estiradas para aterrizar (hacia adelante por par y hacia abajo, en S) y empuje al despegar (hacia abajo, en S). */
    private static final float[] LAND_REACH_FWD = {0.28f, 0.15f, 0.0f};
    private static final float LAND_REACH_DROP = 0.15f;
    private static final float TAKEOFF_PUSH_DROP = 0.15f;

    /** Batido, por cuadro: ciclos por tick (14 por segundo), amplitud y centro del movimiento (radianes), con ruido en todo. */
    private static final float BEAT_PER_TICK = 0.7f;
    private static final float BEAT_RATE_NOISE = 0.25f;
    private static final float BEAT_PHASE_NOISE = 0.6f;
    private static final float FLAP_AMPLITUDE = 0.95f;
    private static final float FLAP_AMPLITUDE_NOISE = 0.3f;
    private static final float FLAP_MEAN = 0.35f;
    private static final float WING_SIDE_NOISE = 0.1f;
    /** Un salto grande de reloj (cuadro perdido, mosca fuera de pantalla) no cuenta como batido. */
    private static final double MAX_BEAT_DT = 2.0;
    /** Aleteo corto posada: cuanto se abren las alas y con que fuerza baten (fracciones del vuelo). */
    private static final float TWITCH_UNFOLD = 0.45f;
    private static final float TWITCH_AMPLITUDE = 0.35f;
    /** De lejos se dibuja un borron en vez de las alas, si bate al menos con esta fuerza. */
    private static final float BLUR_MIN_FLUTTER = 0.5f;

    /** Aseo: frecuencia del roce (ciclos por tick) y donde frotan (en S, desde el centro del torax). */
    private static final float GROOM_RATE = 0.22f;
    private static final float GROOM_FRONT_FWD = 0.42f;
    private static final float GROOM_FRONT_FWD_SWING = 0.04f;
    private static final float GROOM_FRONT_SIDE = 0.04f;
    private static final float GROOM_FRONT_SIDE_SWING = 0.035f;
    private static final float GROOM_FRONT_UP = -0.03f;
    private static final float GROOM_REAR_FWD = -0.30f;
    private static final float GROOM_REAR_FWD_SWING = 0.10f;
    private static final float GROOM_REAR_SIDE = 0.16f;
    private static final float GROOM_REAR_UP = 0.20f;
    private static final float GROOM_REAR_UP_SWING = 0.03f;

    private static final float[] WING_FACE_RGB = {232f, 242f, 255f};
    private static final float[] WING_EDGE_RGB = {255f, 230f, 242f};

    private final float[] span = new float[3];
    private final float[] chord = new float[3];

    FlyModel() {
        super(FlyAnatomy.SPEC, FlyAtlasRects.SPEC);
    }

    @Override
    boolean hasWings() {
        return true;
    }

    @Override
    float tiltPitch(Creature c, float partialTick) {
        return Mth.lerp(partialTick, c.flight.prevTiltPitch, c.flight.tiltPitch);
    }

    @Override
    float tiltRoll(Creature c, float partialTick) {
        return Mth.lerp(partialTick, c.flight.prevTiltRoll, c.flight.tiltRoll);
    }

    @Override
    float crouch(Creature c, float partialTick) {
        return Mth.lerp(partialTick, c.flight.prevCrouch, c.flight.crouch);
    }

    /** Cuerpo y patas. (ox, oy, oz): punto de contacto del cuerpo dibujado, relativo a la camara. */
    @Override
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        pose(c, partialTick, ox, oy, oz, dist);
        farLod = lod == LOD_BODY_ONLY;
        ringStep = farLod ? 2 : 1;
        VarietyDef.Look look = c.variety.look();
        drawBody(em, c.size, look != null && look.checkerAbdomen() ? FlyAtlasRects.ABDOMEN_CHECK : FlyAtlasRects.ABDOMEN);
        if (lod == LOD_BODY_ONLY) {
            return;
        }
        em.useZone(Emitter.ZONE_LEGS);
        drawLegs(em, c, partialTick, ox, oy, oz, dist, lod);
    }

    /**
     * Las dos alas, cada una con sus dos caras, para el lote translucido. Mismo marco que draw(). Posada van plegadas (con un
     * aleteo corto de vez en cuando); en vuelo baten por cuadro, con ruido en la frecuencia, la amplitud y la fase; de lejos
     * (LOD_BODY_ONLY) se dibuja un borron en vez de las alas.
     */
    @Override
    void drawWings(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        pose(c, partialTick, ox, oy, oz, dist);
        final FlyState state = c.flight;
        final float s = c.size;
        FlyAnatomy.Wings wing = FlyAnatomy.WINGS;
        float blend = Mth.lerp(partialTick, c.prevSurfaceBlend, c.surfaceBlend);
        float fold = blend * (1f - TWITCH_UNFOLD * state.twitch);
        float flutter = Math.max(1f - blend, TWITCH_AMPLITUDE * state.twitch);
        boolean blur = lod == LOD_BODY_ONLY && flutter >= BLUR_MIN_FLUTTER;
        float splay = Mth.lerp(fold, wing.openedSpread(), wing.foldedSplay());
        float roll = wing.foldedRoll() * fold;
        float pitch = wing.foldedPitch() * fold;
        float cosSplay = Mth.cos(splay);
        float sinSplay = Mth.sin(splay);
        float cosRoll = Mth.cos(roll);
        float sinRoll = Mth.sin(roll);
        float cosPitch = Mth.cos(pitch);
        float sinPitch = Mth.sin(pitch);
        float length = wing.length() * s;
        float width = wing.width() * s * Mth.lerp(fold, 1f, wing.foldedWidthShare());
        float rootSide = Mth.lerp(fold, wing.rootSide(), wing.foldedRootSide());
        float rootUp = Mth.lerp(fold, wing.rootUp(), wing.foldedRootUp());
        float beat = flutter > 0f && !blur ? beatAngle(c, state, partialTick, flutter) : FLAP_MEAN * flutter;
        AtlasRects.Rect rect = blur ? FlyAtlasRects.WING_BLUR : FlyAtlasRects.WING;
        em.setPlain(c.light, 255, 255, 255, ox, oy, oz, dist);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float fwd = wing.rootFwd() * s;
            float right = rootSide * s * side;
            float up = rootUp * s;
            // Raiz a punta: hacia atras, abriendose hacia afuera (plegada: convergiendo y bajando con el abdomen).
            // Del borde de ataque (afuera) al de fuga: hacia adentro, y el borde interno sube siguiendo el lomo.
            for (int k = 0; k < 3; k++) {
                span[k] = (-base[k] * cosSplay + base[3 + k] * side * sinSplay) * cosPitch - base[6 + k] * sinPitch;
                float inward = -base[3 + k] * side * cosSplay - base[k] * sinSplay;
                chord[k] = inward * cosRoll + base[6 + k] * sinRoll;
            }
            // Batido: gira alrededor del eje del cuerpo; el sentido sube la punta de los dos lados.
            float angle = -side * (beat + WING_SIDE_NOISE * flutter
                    * Noise.smooth(c.noiseSeed + 43L + i, (float) (c.age + partialTick) * 0.5f));
            rotateAboutForward(span, angle);
            rotateAboutForward(chord, angle);
            float rootX = cx + base[0] * fwd + base[3] * right + base[6] * up;
            float rootY = cy + base[1] * fwd + base[4] * right + base[7] * up;
            float rootZ = cz + base[2] * fwd + base[5] * right + base[8] * up;
            quad[0] = rootX;
            quad[1] = rootY;
            quad[2] = rootZ;
            quad[3] = rootX + span[0] * length;
            quad[4] = rootY + span[1] * length;
            quad[5] = rootZ + span[2] * length;
            quad[6] = quad[3] + chord[0] * width;
            quad[7] = quad[4] + chord[1] * width;
            quad[8] = quad[5] + chord[2] * width;
            quad[9] = rootX + chord[0] * width;
            quad[10] = rootY + chord[1] * width;
            quad[11] = rootZ + chord[2] * width;
            wingTint(em, quad);
            em.quad(quad, rect, WING_SHADE);
            em.quadBack(quad, rect, WING_SHADE);
        }
    }

    /** Tinte muy tenue del ala segun el angulo con la camara: azulado de frente, rosado de canto. */
    private void wingTint(Emitter em, float[] q) {
        float e1x = q[3] - q[0];
        float e1y = q[4] - q[1];
        float e1z = q[5] - q[2];
        float e2x = q[9] - q[0];
        float e2y = q[10] - q[1];
        float e2z = q[11] - q[2];
        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;
        float mx = 0.25f * (q[0] + q[3] + q[6] + q[9]);
        float my = 0.25f * (q[1] + q[4] + q[7] + q[10]);
        float mz = 0.25f * (q[2] + q[5] + q[8] + q[11]);
        float denom = Mth.sqrt((nx * nx + ny * ny + nz * nz) * (mx * mx + my * my + mz * mz));
        float t = denom < 1e-12f ? 0f : 1f - Math.abs(nx * mx + ny * my + nz * mz) / denom;
        em.setColor(Math.round(Mth.lerp(t, WING_FACE_RGB[0], WING_EDGE_RGB[0])),
                Math.round(Mth.lerp(t, WING_FACE_RGB[1], WING_EDGE_RGB[1])),
                Math.round(Mth.lerp(t, WING_FACE_RGB[2], WING_EDGE_RGB[2])));
    }

    /**
     * Angulo del batido (positivo = punta arriba). La fase avanza segun el tiempo entre cuadros, no entre ticks (a 20 Hz no se
     * sigue). Frecuencia, amplitud y fase llevan ruido de valor: nunca es una senoidal perfecta.
     */
    private float beatAngle(Creature c, FlyState state, float partialTick, float flutter) {
        double clock = c.age + (double) partialTick;
        double dt = clock - state.wingClock;
        state.wingClock = clock;
        if (dt < 0.0 || dt > MAX_BEAT_DT) {
            dt = 0.0;
        }
        float rate = BEAT_PER_TICK * (1f + BEAT_RATE_NOISE * Noise.smooth(c.noiseSeed + 23L, (float) clock * 0.35f));
        state.wingPhase = (state.wingPhase + dt * rate * Angles.TAU) % Angles.TAU;
        float wobble = BEAT_PHASE_NOISE * Noise.smooth(c.noiseSeed + 31L, (float) clock * 1.1f);
        float amplitude = FLAP_AMPLITUDE
                * (1f + FLAP_AMPLITUDE_NOISE * Noise.smooth(c.noiseSeed + 29L, (float) clock * 0.6f));
        return flutter * (FLAP_MEAN + amplitude * Mth.sin((float) state.wingPhase + wobble));
    }

    /** Gira v alrededor del eje adelante del cuerpo (Rodrigues; el eje es unitario). */
    private void rotateAboutForward(float[] v, float angle) {
        float cosA = Mth.cos(angle);
        float sinA = Mth.sin(angle);
        float dot = base[0] * v[0] + base[1] * v[1] + base[2] * v[2];
        float crossX = base[1] * v[2] - base[2] * v[1];
        float crossY = base[2] * v[0] - base[0] * v[2];
        float crossZ = base[0] * v[1] - base[1] * v[0];
        float keep = dot * (1f - cosA);
        v[0] = v[0] * cosA + crossX * sinA + base[0] * keep;
        v[1] = v[1] * cosA + crossY * sinA + base[1] * keep;
        v[2] = v[2] * cosA + crossZ * sinA + base[2] * keep;
    }

    /**
     * Patas 0 a 2 a la izquierda y 3 a 5 a la derecha, de adelante hacia atras. Con la mosca posada, cada pie esta donde lo dejo
     * FlyGait (en el mundo); en el aire cuelgan del cuerpo, y entre las dos poses se mezcla segun surfaceBlend.
     */
    private void drawLegs(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        final float s = c.size;
        final FlyState state = c.flight;
        float hipDrop = s * c.species.anatomy().hipDrop();
        float blend = Mth.lerp(partialTick, c.prevSurfaceBlend, c.surfaceBlend);
        float kneeUp = Mth.lerp(blend, FlyAnatomy.KNEE_HANGING_UP, FlyAnatomy.KNEE_PERCHED_UP);
        float groom = Mth.lerp(partialTick, state.prevGroomBlend, state.groomBlend) * blend;
        for (int leg = 0; leg < FlyAnatomy.LEGS; leg++) {
            int along = leg % FlyAnatomy.PAIRS;
            float side = leg < FlyAnatomy.PAIRS ? -1f : 1f;
            float scale = FlyAnatomy.LEG_SCALE[along];
            float upper = s * FlyAnatomy.UPPER_LENGTH * scale;
            float lower = s * FlyAnatomy.LOWER_LENGTH * scale;

            float hipFwd = FlyAnatomy.HIP_FWD[along] * s;
            float hipSide = FlyAnatomy.HIP_SIDE[along] * s * side;
            float hx = cx + base[0] * hipFwd + base[3] * hipSide - base[6] * hipDrop;
            float hy = cy + base[1] * hipFwd + base[4] * hipSide - base[7] * hipDrop;
            float hz = cz + base[2] * hipFwd + base[5] * hipSide - base[8] * hipDrop;

            // Pie apoyado (en el mundo, interpolado) y pie colgando (desde la cadera); se mezclan segun el apoyo.
            int o = leg * 3;
            float plantedX = ox + (float) (Mth.lerp((double) partialTick, state.prevFeet[o], state.feet[o]) - worldX);
            float plantedY = oy + (float) (Mth.lerp((double) partialTick, state.prevFeet[o + 1], state.feet[o + 1]) - worldY);
            float plantedZ = oz + (float) (Mth.lerp((double) partialTick, state.prevFeet[o + 2], state.feet[o + 2]) - worldZ);
            float hangFwd = (HANG_FWD[along] + state.landReach * LAND_REACH_FWD[along]) * s;
            float hangOut = HANG_OUT * s * side;
            float hangDrop = (HANG_DROP * scale + state.landReach * LAND_REACH_DROP
                    + state.takeoffPush * TAKEOFF_PUSH_DROP) * s;
            float hangX = hx + base[0] * hangFwd + base[3] * hangOut - base[6] * hangDrop;
            float hangY = hy + base[1] * hangFwd + base[4] * hangOut - base[7] * hangDrop;
            float hangZ = hz + base[2] * hangFwd + base[5] * hangOut - base[8] * hangDrop;
            float ex = Mth.lerp(blend, hangX, plantedX);
            float ey = Mth.lerp(blend, hangY, plantedY);
            float ez = Mth.lerp(blend, hangZ, plantedZ);

            // Aseo: las delanteras (modo 0) frente a la cabeza o las traseras (modo 1) sobre alas y abdomen, frotando.
            if (groom > 0.001f && along == (state.groomMode == 0 ? 0 : 2)) {
                float phase = (float) ((c.age + (double) partialTick) * GROOM_RATE * Angles.TAU) + (side > 0f ? Angles.PI : 0f);
                float sin = Mth.sin(phase);
                float cos = Mth.cos(phase);
                float gf;
                float gr;
                float gu;
                if (state.groomMode == 0) {
                    gf = GROOM_FRONT_FWD + GROOM_FRONT_FWD_SWING * sin;
                    gr = (GROOM_FRONT_SIDE + GROOM_FRONT_SIDE_SWING * cos) * side;
                    gu = GROOM_FRONT_UP;
                } else {
                    gf = GROOM_REAR_FWD + GROOM_REAR_FWD_SWING * sin;
                    gr = GROOM_REAR_SIDE * side;
                    gu = GROOM_REAR_UP + GROOM_REAR_UP_SWING * cos;
                }
                float gx = cx + (base[0] * gf + base[3] * gr + base[6] * gu) * s;
                float gy = cy + (base[1] * gf + base[4] * gr + base[7] * gu) * s;
                float gz = cz + (base[2] * gf + base[5] * gr + base[8] * gu) * s;
                ex = Mth.lerp(groom, ex, gx);
                ey = Mth.lerp(groom, ey, gy);
                ez = Mth.lerp(groom, ez, gz);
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
                float width = legHalfWidth(0.25f * s * (FlyAnatomy.UPPER_WIDTH + FlyAnatomy.LOWER_WIDTH), dist);
                ribbon(em, hx, hy, hz, ex, ey, ez, width, FlyAtlasRects.LEG_UPPER);
                continue;
            }

            float kf = FlyAnatomy.KNEE_FWD[along];
            float poleX = base[3] * side * FlyAnatomy.KNEE_OUT + base[6] * kneeUp + base[0] * kf;
            float poleY = base[4] * side * FlyAnatomy.KNEE_OUT + base[7] * kneeUp + base[1] * kf;
            float poleZ = base[5] * side * FlyAnatomy.KNEE_OUT + base[8] * kneeUp + base[2] * kf;
            solveKnee(hx, hy, hz, ex, ey, ez, upper, lower, poleX, poleY, poleZ);
            ribbon(em, hx, hy, hz, knee[0], knee[1], knee[2],
                    legHalfWidth(s * FlyAnatomy.UPPER_WIDTH * 0.5f, dist), FlyAtlasRects.LEG_UPPER);
            ribbon(em, knee[0], knee[1], knee[2], ex, ey, ez,
                    legHalfWidth(s * FlyAnatomy.LOWER_WIDTH * 0.5f, dist), FlyAtlasRects.LEG_LOWER);
        }
    }
}
