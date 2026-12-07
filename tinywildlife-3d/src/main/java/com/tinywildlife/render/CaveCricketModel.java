package com.tinywildlife.render;

import com.tinywildlife.creature.CaveCricketAnatomy;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.HopperState;
import com.tinywildlife.creature.Noise;
import net.minecraft.util.Mth;

/**
 * El grillo de cueva: copia adaptada de CricketModel sin elitros ni canto. Tres pares de patas con los pies de la marcha (HopperGait),
 * la trasera con tres cintas (femur, tibia y tarso rigido) y las otras con dos; dos antenas de ocho tramos (3.6 S) y dos cercos. Usa
 * las zonas del atlas del grillo de campo (CricketAtlasRects) con su propia piel. Su posicion es el punto de contacto con la superficie.
 *
 * Animaciones (HopperState, ruido de valor): agachada con las traseras plegadas y estiradas al despegar, patas delanteras y medias
 * recogidas en el aire, antenas que barren y tantean al caminar, se yerguen en alerta y pasan por las mandibulas en el aseo, cabeceo
 * en el salto, vaiven al caminar y sombra en el suelo.
 *
 * Nivel de detalle: completo (patas con rodilla, antenas de ocho tramos, cercos), un hueso (una cinta por pata, antenas de cuatro
 * tramos) y solo cuerpo.
 */
final class CaveCricketModel extends InsectModel {
    /** Medio ancho mayor del cuerpo (0.128 S de cada lado del eje). */
    private static final float WIDEST_HALF = 0.13f;

    // --- Caminata: vaiven del cuerpo ---
    private static final float SWAY_ROLL = 0.05f;
    private static final float SWAY_PITCH = 0.03f;
    private static final float SWAY_RATE = 0.35f;

    // --- Antenas: amplitud (en componentes de la direccion) y velocidad (celdas de ruido por tick) ---
    // Medidas para 3.6 S de largo: la punta recorre lo que la amplitud por el largo, asi que con una antena 3.6 veces mas larga que la
    // del grillo de campo la amplitud baja a un tercio y el ritmo a la mitad (una antena larga y fina se mueve despacio).
    private static final float IDLE_YAW = 0.05f;
    private static final float IDLE_PITCH = 0.035f;
    private static final float IDLE_RATE = 0.07f;
    private static final float PROBE_YAW = 0.15f;
    private static final float PROBE_PITCH = 0.10f;
    private static final float PROBE_RATE = 0.30f;
    /** Cuanto se levantan (poco: de lo contrario quedan como palos verticales), cuanto se estiran adelante y cuanto se enderezan en alerta. */
    private static final float ALERT_RISE = 0.12f;
    private static final float ALERT_FORWARD = 0.35f;
    private static final float ALERT_STIFFNESS = 0.5f;
    /** Latigueo: la curva cambia de a poco a lo largo de la antena (el ruido avanza WHIP_SPREAD por tramo), no un zigzag por tramo. */
    private static final float SEGMENT_WHIP = 0.025f;
    private static final float SEGMENT_WHIP_RATE = 0.45f;
    private static final float WHIP_SPREAD = 0.35f;
    /** Aseo: la antena baja hacia la boca (adelante, hacia el centro, abajo), la recorre con vaiven y se curva hacia arriba. */
    private static final float GROOM_AIM_FWD = 0.35f;
    private static final float GROOM_AIM_SIDE = 0.5f;
    private static final float GROOM_AIM_UP = -0.9f;
    private static final float GROOM_STROKE = 0.35f;
    private static final float GROOM_STROKE_RATE = 0.45f;
    private static final float GROOM_CURL = 0.55f;
    /** Cada cuantos ticks de aseo cambia de antena. */
    private static final int GROOM_SWITCH_TICKS = 14;
    /** La boca, abajo y al frente de la cabeza (en S). */
    private static final float MOUTH_DOWN = 0.06f;

    // --- Patas ---
    /** Traseras agachadas: el pie se adelanta esto (S) por el pliegue en Z. */
    private static final float HIND_FOLD = 0.20f;
    /** Traseras estiradas: el pie queda esta fraccion del largo de la pata hacia atras y esto (S) mas abajo. */
    private static final float HIND_EXTEND_BACK = 0.95f;
    private static final float HIND_EXTEND_DOWN = 0.15f;
    /** Delanteras y medias recogidas en el aire: el pie junto al cuerpo (adelante, afuera y abajo, en S) y cuanto las medias. */
    private static final float TUCK_FWD = 0.10f;
    private static final float TUCK_SIDE = 0.06f;
    private static final float TUCK_DOWN = 0.20f;
    private static final float MID_TUCK_SHARE = 0.8f;

    private final float[] antennaDir = new float[3];
    // Boca (relativa a la camara) y estado de animacion del cuadro: los fija prepare().
    private final float[] mouth = new float[3];
    private float airTuck;
    private float alert;
    private float walk;
    private float groomBlend;
    private int groomSide;
    private float crouchAmount;
    private float push;
    private float time;

    CaveCricketModel() {
        super(CaveCricketAnatomy.SPEC, CricketAtlasRects.SPEC);
    }

    @Override
    boolean contactOrigin() {
        return true;
    }

    @Override
    float widestBodyHalf() {
        return WIDEST_HALF;
    }

    @Override
    float crouch(Creature c, float partialTick) {
        HopperState hs = c.hopState;
        return Mth.lerp(partialTick, hs.prevCrouch, hs.crouch);
    }

    @Override
    float tiltPitch(Creature c, float partialTick) {
        HopperState hs = c.hopState;
        float sway = SWAY_PITCH * Mth.lerp(partialTick, hs.prevWalk, hs.walk)
                * Noise.smooth(c.noiseSeed + 307L, (c.age + partialTick) * SWAY_RATE);
        return Mth.lerp(partialTick, hs.prevPitch, hs.pitch) + sway;
    }

    @Override
    float tiltRoll(Creature c, float partialTick) {
        HopperState hs = c.hopState;
        return SWAY_ROLL * Mth.lerp(partialTick, hs.prevWalk, hs.walk)
                * Noise.smooth(c.noiseSeed + 311L, (c.age + partialTick) * SWAY_RATE);
    }

    /** En el salto o la caida la sombra queda en el suelo de abajo; apoyado, pegada al cuerpo. */
    @Override
    float shadowDrop(Creature c, float partialTick, float blend) {
        HopperState hs = c.hopState;
        if (hs.phase != HopperState.Phase.AIR) {
            return Float.NaN;
        }
        double bodyY = Mth.lerp((double) partialTick, c.prevY, c.y);
        return Math.max(0f, (float) (bodyY - hs.groundY));
    }

    @Override
    void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
        pose(c, partialTick, ox, oy, oz, dist);
        farLod = lod == LOD_BODY_ONLY;
        ringStep = farLod ? 2 : 1;
        final float s = c.size;
        HopperState hs = c.hopState;
        prepare(c, hs, partialTick, s);
        drawBody(em, s, CricketAtlasRects.ABDOMEN);
        if (farLod) {
            // Las traseras miden 2.45 S: son lo mas largo del bicho y se siguen viendo mucho despues de que el resto se pierde.
            em.useZone(Emitter.ZONE_LEGS);
            drawLegs(em, c, hs, partialTick, ox, oy, oz, dist, lod);
            return;
        }
        em.useZone(Emitter.ZONE_HEAD);
        drawAntennae(em, c, s, dist, lod);
        if (lod == LOD_FULL) {
            em.useZone(Emitter.ZONE_ABDOMEN);
            drawCerci(em, s, dist);
        }
        em.useZone(Emitter.ZONE_LEGS);
        drawLegs(em, c, hs, partialTick, ox, oy, oz, dist, lod);
    }

    /** Mezclas interpoladas del cuadro, la antena que toca en el aseo y la boca. Va despues de pose(): usa el marco de la cabeza. */
    private void prepare(Creature c, HopperState hs, float partialTick, float s) {
        airTuck = Mth.lerp(partialTick, hs.prevAirTuck, hs.airTuck);
        alert = Mth.lerp(partialTick, hs.prevAlert, hs.alert);
        walk = Mth.lerp(partialTick, hs.prevWalk, hs.walk);
        groomBlend = Mth.lerp(partialTick, hs.prevGroomBlend, hs.groomBlend);
        groomSide = ((hs.groomClock / GROOM_SWITCH_TICKS) & 1) == 0 ? -1 : 1;
        crouchAmount = Mth.lerp(partialTick, hs.prevCrouch, hs.crouch);
        push = hs.push;
        time = c.age + partialTick;

        float headLength = s * CaveCricketAnatomy.HEAD.length();
        float pivotX = cx + base[0] * s * CaveCricketAnatomy.HEAD_PIVOT;
        float pivotY = cy + base[1] * s * CaveCricketAnatomy.HEAD_PIVOT;
        float pivotZ = cz + base[2] * s * CaveCricketAnatomy.HEAD_PIVOT;
        float down = s * MOUTH_DOWN;
        mouth[0] = pivotX + headAxes[0] * headLength - headAxes[6] * down;
        mouth[1] = pivotY + headAxes[1] * headLength - headAxes[7] * down;
        mouth[2] = pivotZ + headAxes[2] * headLength - headAxes[8] * down;
    }

    /**
     * Antenas finas: raiz sobre el frente de la cabeza y ocho tramos de cinta de igual largo. Cada tramo sigue al anterior y cae un
     * poco hacia el piso (el "arriba" del cuerpo), asi cuelgan en arco y no rectas. La direccion de cada una oscila con ruido de
     * valor: poco quieta, mucho tanteando al caminar; en alerta se yerguen y quedan quietas; en el aseo una baja por la boca.
     */
    private void drawAntennae(Emitter em, Creature c, float s, float dist, int lod) {
        float headHalf = s * CaveCricketAnatomy.HEAD.length() * 0.5f;
        float pivotX = cx + base[0] * s * CaveCricketAnatomy.HEAD_PIVOT;
        float pivotY = cy + base[1] * s * CaveCricketAnatomy.HEAD_PIVOT;
        float pivotZ = cz + base[2] * s * CaveCricketAnatomy.HEAD_PIVOT;
        float hx = pivotX + headAxes[0] * headHalf;
        float hy = pivotY + headAxes[1] * headHalf;
        float hz = pivotZ + headAxes[2] * headHalf;
        int segments = lod == LOD_FULL ? CaveCricketAnatomy.ANTENNA_SEGMENTS : CaveCricketAnatomy.ANTENNA_SEGMENTS / 2;
        int step = CaveCricketAnatomy.ANTENNA_SEGMENTS / segments;
        float length = CaveCricketAnatomy.ANTENNA_LENGTH * s / segments;
        float halfWidth = legHalfWidth(s * CaveCricketAnatomy.ANTENNA_WIDTH * 0.5f, dist);

        float calm = 1f - alert;
        float yawAmp = Mth.lerp(walk, IDLE_YAW, PROBE_YAW) * calm;
        float pitchAmp = Mth.lerp(walk, IDLE_PITCH, PROBE_PITCH) * calm;
        float rate = Mth.lerp(walk, IDLE_RATE, PROBE_RATE);
        float droop = CaveCricketAnatomy.ANTENNA_DROOP * (1f - ALERT_STIFFNESS * alert);
        float whip = SEGMENT_WHIP * calm * (0.3f + walk);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            long seed = c.noiseSeed + 509L + i * 19L;
            float fwd = CaveCricketAnatomy.ANTENNA_FWD * s;
            float right = CaveCricketAnatomy.ANTENNA_SIDE * s * side;
            float up = CaveCricketAnatomy.ANTENNA_UP * s;
            float px = hx + headAxes[0] * fwd + headAxes[3] * right + headAxes[6] * up;
            float py = hy + headAxes[1] * fwd + headAxes[4] * right + headAxes[7] * up;
            float pz = hz + headAxes[2] * fwd + headAxes[5] * right + headAxes[8] * up;

            float aimF = CaveCricketAnatomy.ANTENNA_AIM_FWD + ALERT_FORWARD * alert;
            float aimR = CaveCricketAnatomy.ANTENNA_AIM_SIDE * side + yawAmp * Noise.smooth(seed, time * rate);
            float aimU = CaveCricketAnatomy.ANTENNA_AIM_UP + ALERT_RISE * alert
                    + pitchAmp * Noise.smooth(seed + 7L, time * rate * 1.3f);
            // Aseo: solo la antena de turno baja a la boca, y la recorre con un vaiven de ruido.
            float grooming = side == groomSide ? groomBlend : 0f;
            if (grooming > 0f) {
                float stroke = GROOM_AIM_FWD + GROOM_STROKE * Noise.smooth(seed + 13L, time * GROOM_STROKE_RATE);
                aimF = Mth.lerp(grooming, aimF, stroke);
                aimR = Mth.lerp(grooming, aimR, -GROOM_AIM_SIDE * side);
                aimU = Mth.lerp(grooming, aimU, GROOM_AIM_UP);
            }
            for (int k = 0; k < 3; k++) {
                antennaDir[k] = headAxes[k] * aimF + headAxes[3 + k] * aimR + headAxes[6 + k] * aimU;
            }
            normalize3(antennaDir);
            for (int seg = 0; seg < segments; seg++) {
                float nx = px + antennaDir[0] * length;
                float ny = py + antennaDir[1] * length;
                float nz = pz + antennaDir[2] * length;
                ribbon(em, px, py, pz, nx, ny, nz, halfWidth, CricketAtlasRects.ANTENNA[(seg * step) * CricketAtlasRects.ANTENNA.length / CaveCricketAnatomy.ANTENNA_SEGMENTS]);
                px = nx;
                py = ny;
                pz = nz;
                // Caida por tramo (menos en alerta); al asear, en cambio, se curva hacia arriba despues de la boca.
                float fall = droop * (1f - grooming) - GROOM_CURL * grooming;
                float wobble = whip * Noise.smooth(seed + 29L, time * SEGMENT_WHIP_RATE + seg * WHIP_SPREAD);
                for (int k = 0; k < 3; k++) {
                    antennaDir[k] += -base[6 + k] * fall * step + headAxes[3 + k] * wobble;
                }
                normalize3(antennaDir);
            }
        }
    }

    /** Dos cercos desde la cola, hacia atras y un poco afuera y arriba, en dos tramos rectos. */
    private void drawCerci(Emitter em, float s, float dist) {
        float tail = s * CaveCricketAnatomy.ABDOMEN.length();
        float pivotX = cx + base[0] * s * CaveCricketAnatomy.ABDOMEN_PIVOT;
        float pivotY = cy + base[1] * s * CaveCricketAnatomy.ABDOMEN_PIVOT;
        float pivotZ = cz + base[2] * s * CaveCricketAnatomy.ABDOMEN_PIVOT;
        float root = tail - s * CaveCricketAnatomy.CERCUS_INSET;
        float tx = pivotX - abdAxes[0] * root;
        float ty = pivotY - abdAxes[1] * root;
        float tz = pivotZ - abdAxes[2] * root;
        float length = CaveCricketAnatomy.CERCUS_LENGTH * s / CaveCricketAnatomy.CERCUS_SEGMENTS;
        float baseWidth = legHalfWidth(s * CaveCricketAnatomy.CERCUS_WIDTH * 0.5f, dist);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float px = tx + abdAxes[3] * CaveCricketAnatomy.CERCUS_SIDE * s * side;
            float py = ty + abdAxes[4] * CaveCricketAnatomy.CERCUS_SIDE * s * side;
            float pz = tz + abdAxes[5] * CaveCricketAnatomy.CERCUS_SIDE * s * side;
            for (int k = 0; k < 3; k++) {
                antennaDir[k] = -abdAxes[k] + abdAxes[3 + k] * CaveCricketAnatomy.CERCUS_SPREAD * side
                        + abdAxes[6 + k] * CaveCricketAnatomy.CERCUS_RISE;
            }
            normalize3(antennaDir);
            for (int seg = 0; seg < CaveCricketAnatomy.CERCUS_SEGMENTS; seg++) {
                float nx = px + antennaDir[0] * length;
                float ny = py + antennaDir[1] * length;
                float nz = pz + antennaDir[2] * length;
                ribbon(em, px, py, pz, nx, ny, nz, baseWidth * (1f - CaveCricketAnatomy.CERCUS_TAPER * seg),
                        CricketAtlasRects.CERCUS[seg]);
                px = nx;
                py = ny;
                pz = nz;
            }
        }
    }

    private static void normalize3(float[] v) {
        float len = Mth.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (len > 1e-6f) {
            v[0] /= len;
            v[1] /= len;
            v[2] /= len;
        }
    }

    /**
     * Patas 0 a 2 a la izquierda y 3 a 5 a la derecha, de adelante hacia atras, con el pie donde lo dejo la marcha (HopperState.feet,
     * interpolado). La trasera resuelve la rodilla hasta el tobillo (sobre el pie) y suma un tarso rigido; en un hueso (LOD_SIMPLE, y las traseras en LOD_BODY_ONLY) es
     * una cinta de la cadera al pie. Encima de la marcha: las traseras se pliegan al agacharse y se estiran al despegar y en el
     * aire; las delanteras y medias se recogen en el aire; en el aseo la delantera de turno sube a la boca.
     */
    private void drawLegs(Emitter em, Creature c, HopperState hs, float partialTick, float ox, float oy, float oz, float dist,
                          int lod) {
        final float s = c.size;
        float hipDrop = s * anatomy.base().hipDrop();
        float hindExtension = Math.max(push, airTuck);
        for (int leg = 0; leg < CaveCricketAnatomy.LEGS; leg++) {
            int along = leg % CaveCricketAnatomy.PAIRS;
            boolean hind = along == CaveCricketAnatomy.HIND;
            if (lod == LOD_BODY_ONLY && !hind) {
                continue;
            }
            float side = leg < CaveCricketAnatomy.PAIRS ? -1f : 1f;
            float upper = s * CaveCricketAnatomy.UPPER_LENGTH[along];
            float lower = s * CaveCricketAnatomy.LOWER_LENGTH[along];

            float hipFwd = CaveCricketAnatomy.HIP_FWD[along] * s;
            float hipSide = CaveCricketAnatomy.HIP_SIDE[along] * s * side;
            float hx = cx + base[0] * hipFwd + base[3] * hipSide - base[6] * hipDrop;
            float hy = cy + base[1] * hipFwd + base[4] * hipSide - base[7] * hipDrop;
            float hz = cz + base[2] * hipFwd + base[5] * hipSide - base[8] * hipDrop;

            int o = leg * 3;
            float fx = ox + (float) (Mth.lerp((double) partialTick, hs.prevFeet[o], hs.feet[o]) - worldX);
            float fy = oy + (float) (Mth.lerp((double) partialTick, hs.prevFeet[o + 1], hs.feet[o + 1]) - worldY);
            float fz = oz + (float) (Mth.lerp((double) partialTick, hs.prevFeet[o + 2], hs.feet[o + 2]) - worldZ);

            float straight = 0f;
            if (hind) {
                // Agachada: el pie se adelanta y la pata queda plegada en Z.
                float fold = s * HIND_FOLD * crouchAmount;
                fx += base[0] * fold;
                fy += base[1] * fold;
                fz += base[2] * fold;
                if (hindExtension > 0f) {
                    // Despegue y aire: toda la pata estirada hacia atras y un poco hacia abajo.
                    float back = -(upper + lower) * HIND_EXTEND_BACK;
                    float downward = -s * HIND_EXTEND_DOWN;
                    float tx = hx + base[0] * back + base[3] * hipSide + base[6] * downward;
                    float ty = hy + base[1] * back + base[4] * hipSide + base[7] * downward;
                    float tz = hz + base[2] * back + base[5] * hipSide + base[8] * downward;
                    fx = Mth.lerp(hindExtension, fx, tx);
                    fy = Mth.lerp(hindExtension, fy, ty);
                    fz = Mth.lerp(hindExtension, fz, tz);
                    straight = hindExtension;
                }
            } else if (airTuck > 0f) {
                // En el aire: el pie junto al cuerpo, bajo la cadera.
                float tuck = airTuck * (along == 1 ? MID_TUCK_SHARE : 1f);
                float tx = hx + base[0] * s * TUCK_FWD + base[3] * s * TUCK_SIDE * side - base[6] * s * TUCK_DOWN;
                float ty = hy + base[1] * s * TUCK_FWD + base[4] * s * TUCK_SIDE * side - base[7] * s * TUCK_DOWN;
                float tz = hz + base[2] * s * TUCK_FWD + base[5] * s * TUCK_SIDE * side - base[8] * s * TUCK_DOWN;
                fx = Mth.lerp(tuck, fx, tx);
                fy = Mth.lerp(tuck, fy, ty);
                fz = Mth.lerp(tuck, fz, tz);
            }
            if (along == 0 && side == groomSide && groomBlend > 0f) {
                // Aseo: la delantera del lado de la antena de turno sube a la boca a sostenerla.
                fx = Mth.lerp(groomBlend, fx, mouth[0]);
                fy = Mth.lerp(groomBlend, fy, mouth[1]);
                fz = Mth.lerp(groomBlend, fz, mouth[2]);
            }

            if (lod != LOD_FULL) {
                float width = legHalfWidth(0.25f * s * (CaveCricketAnatomy.UPPER_WIDTH[along] + CaveCricketAnatomy.LOWER_WIDTH[along]), dist);
                ribbon(em, hx, hy, hz, fx, fy, fz, width, CricketAtlasRects.LOWER[along]);
                continue;
            }

            // Objetivo de la cadena de dos huesos: el pie, o el tobillo (sobre el pie y un poco atras) en la trasera.
            float ex = fx;
            float ey = fy;
            float ez = fz;
            if (hind) {
                // Con la pata estirada el tobillo se acerca al pie: el tarso deja de doblarse.
                float lift = CaveCricketAnatomy.TARSUS_UP * s * (1f - straight);
                float back = CaveCricketAnatomy.TARSUS_BACK * s * (1f - straight);
                ex = fx + base[6] * lift - base[0] * back;
                ey = fy + base[7] * lift - base[1] * back;
                ez = fz + base[8] * lift - base[2] * back;
            }
            float footDx = ex - hx;
            float footDy = ey - hy;
            float footDz = ez - hz;
            float footDistSq = footDx * footDx + footDy * footDy + footDz * footDz;
            float maxReach = (upper + lower) * CaveCricketAnatomy.MAX_VISIBLE_REACH;
            if (footDistSq > maxReach * maxReach) {
                float pull = maxReach / Mth.sqrt(footDistSq);
                ex = hx + footDx * pull;
                ey = hy + footDy * pull;
                ez = hz + footDz * pull;
            }

            float poleX = base[3] * side * CaveCricketAnatomy.KNEE_OUT[along] + base[6] * CaveCricketAnatomy.KNEE_UP[along]
                    + base[0] * CaveCricketAnatomy.KNEE_FWD[along];
            float poleY = base[4] * side * CaveCricketAnatomy.KNEE_OUT[along] + base[7] * CaveCricketAnatomy.KNEE_UP[along]
                    + base[1] * CaveCricketAnatomy.KNEE_FWD[along];
            float poleZ = base[5] * side * CaveCricketAnatomy.KNEE_OUT[along] + base[8] * CaveCricketAnatomy.KNEE_UP[along]
                    + base[2] * CaveCricketAnatomy.KNEE_FWD[along];
            solveKnee(hx, hy, hz, ex, ey, ez, upper, lower, poleX, poleY, poleZ);
            ribbon(em, hx, hy, hz, knee[0], knee[1], knee[2],
                    legHalfWidth(s * CaveCricketAnatomy.UPPER_WIDTH[along] * 0.5f, dist), CricketAtlasRects.UPPER[along]);
            ribbon(em, knee[0], knee[1], knee[2], ex, ey, ez,
                    legHalfWidth(s * CaveCricketAnatomy.LOWER_WIDTH[along] * 0.5f, dist), CricketAtlasRects.LOWER[along]);
            if (hind) {
                ribbon(em, ex, ey, ez, fx, fy, fz, legHalfWidth(s * CaveCricketAnatomy.HIND_TARSUS_WIDTH * 0.5f, dist),
                        CricketAtlasRects.HIND_TARSUS);
            }
        }
    }
}
