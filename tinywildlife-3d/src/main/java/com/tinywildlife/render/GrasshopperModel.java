package com.tinywildlife.render;

import com.tinywildlife.creature.GrasshopperAnatomy;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.HopperState;
import com.tinywildlife.creature.Noise;
import net.minecraft.Util;
import net.minecraft.util.Mth;

/**
 * El saltamontes: lo que tiene de propio sobre InsectModel (cuerpo, ojos, cintas y sombra). Tres pares de patas con los pies de la
 * marcha (HopperGait): la trasera con tres cintas (femur enorme, tibia y tarso rigido) y las otras con dos, dos antenas cortas, dos
 * cercos diminutos, dos tegminas angostas y opacas sobre el lomo, cada una con su flanco, y dos alas traseras de membrana que
 * estan plegadas bajo las tegminas y se abren al saltar (HopperState.wingSpread). Todo va en el lote de recorte: la membrana es
 * opaca con alfa en su silueta, asi que no usa el lote translucido. Su posicion es el punto de contacto con la superficie.
 *
 * Animaciones (leen HopperState y usan ruido de valor, nunca senoidales): agachada con las traseras recogidas y estiradas al
 * despegar, delanteras y medias recogidas en el aire, antenas que tantean, se yerguen en alerta y pasan por las mandibulas en el
 * aseo, tegminas que se levantan y alas que se abren y aletean al saltar, cabeceo en el salto, vaiven al caminar y sombra en el suelo.
 *
 * Nivel de detalle: completo (patas con rodilla, antenas de cuatro tramos, cercos, flancos), un hueso (una cinta por pata, antenas de
 * dos tramos) y solo cuerpo (torneado, tegminas y alas).
 */
final class GrasshopperModel extends InsectModel {
    /** Oscurecido por cara de las tegminas: la placa de arriba al maximo, el flanco algo mas oscuro. */
    private static final float TEGMEN_SHADE = 1f;
    private static final float FLANK_SHADE = 0.85f;
    /** Medio ancho mayor del cuerpo con las tegminas cerradas (0.105 S de ancho cada una y la separacion central). */
    private static final float WIDEST_HALF = 0.11f;

    // --- Caminata: vaiven del cuerpo ---
    private static final float SWAY_ROLL = 0.05f;
    private static final float SWAY_PITCH = 0.03f;
    private static final float SWAY_RATE = 0.35f;

    // --- Antenas: amplitud (en componentes de la direccion) y velocidad (celdas de ruido por tick) ---
    private static final float IDLE_YAW = 0.10f;
    private static final float IDLE_PITCH = 0.07f;
    private static final float IDLE_RATE = 0.10f;
    private static final float PROBE_YAW = 0.40f;
    private static final float PROBE_PITCH = 0.28f;
    private static final float PROBE_RATE = 0.60f;
    /** Cuanto se yerguen (arriba y adelante) y cuanto se enderezan (menos caida por tramo) en alerta. */
    private static final float ALERT_RISE = 0.55f;
    private static final float ALERT_FORWARD = 0.25f;
    private static final float ALERT_STIFFNESS = 0.6f;
    /** Latigueo: cada tramo se mueve un poco distinto del anterior. */
    private static final float SEGMENT_WHIP = 0.06f;
    private static final float SEGMENT_WHIP_RATE = 0.9f;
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

    // --- Alas: lo que se abre al saltar (HopperState.wingSpread, 0 a 1) ---
    /** Debajo de esta abertura las alas siguen plegadas bajo las tegminas y no se dibujan. */
    private static final float WING_MIN_SPREAD = 0.04f;
    /** Rumbo del borde de ataque medido desde el frente del cuerpo: plegada casi hacia atras, abierta casi de costado. */
    private static final float WING_CLOSED_SWEEP = 2.8f;
    private static final float WING_OPEN_SWEEP = 1.48f;
    /** Plegada, el abanico es una fraccion de su envergadura y de su profundidad. */
    private static final float WING_CLOSED_SPAN = 0.45f;
    private static final float WING_CLOSED_DEPTH = 0.30f;
    /** Las alas abiertas suben un poco de la punta, y aletean con ruido de valor sobre eso. */
    private static final float WING_LIFT = 0.16f;
    private static final float WING_FLAP = 0.35f;
    private static final float WING_FLAP_RATE = 1.3f;
    /** Cuanto se levantan las tegminas al abrir las alas, y un temblor de ese angulo con el aleteo. */
    private static final float TEGMEN_RAISE = 0.62f;
    private static final float TEGMEN_FLUTTER = 0.10f;
    private static final float WING_SHADE = 0.95f;
    private static final float TICKS_PER_MILLI = 0.05f;
    private static final long CLOCK_WRAP_MILLIS = 1_000_000L;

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
    private float spread;
    private float time;
    private float frameClock;

    GrasshopperModel() {
        super(GrasshopperAnatomy.SPEC, GrasshopperAtlasRects.SPEC);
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
        drawBody(em, s, GrasshopperAtlasRects.ABDOMEN);
        em.useZone(Emitter.ZONE_THORAX);
        drawTegmina(em, c, s, lod);
        drawHindwings(em, c, s);
        if (farLod) {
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
        spread = Mth.lerp(partialTick, hs.prevWingSpread, hs.wingSpread);
        time = c.age + partialTick;
        frameClock = (Util.getMillis() % CLOCK_WRAP_MILLIS) * TICKS_PER_MILLI;

        float headLength = s * GrasshopperAnatomy.HEAD.length();
        float pivotX = cx + base[0] * s * GrasshopperAnatomy.HEAD_PIVOT;
        float pivotY = cy + base[1] * s * GrasshopperAnatomy.HEAD_PIVOT;
        float pivotZ = cz + base[2] * s * GrasshopperAnatomy.HEAD_PIVOT;
        float down = s * MOUTH_DOWN;
        mouth[0] = pivotX + headAxes[0] * headLength - headAxes[6] * down;
        mouth[1] = pivotY + headAxes[1] * headLength - headAxes[7] * down;
        mouth[2] = pivotZ + headAxes[2] * headLength - headAxes[8] * down;
    }

    /**
     * Dos placas angostas sobre el lomo, de la raiz a la punta (que baja con el abdomen), con el borde exterior mas bajo. Al abrir
     * las alas giran sobre la raiz con la punta hacia arriba, con un temblor del aleteo.
     */
    private void drawTegmina(Emitter em, Creature c, float s, int lod) {
        float flutter = TEGMEN_FLUTTER * spread * Noise.smooth(c.noiseSeed + 617L, frameClock * WING_FLAP_RATE);
        float angle = TEGMEN_RAISE * spread + flutter;
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);

        float rootFwd = GrasshopperAnatomy.TEGMEN_FWD * s;
        float tipFwd = (GrasshopperAnatomy.TEGMEN_FWD - GrasshopperAnatomy.TEGMEN_LENGTH) * s;
        float rootUp = GrasshopperAnatomy.TEGMEN_UP * s;
        float kneeFwd = (GrasshopperAnatomy.TEGMEN_FWD - GrasshopperAnatomy.TEGMEN_KNEE) * s;
        float kneeUp = GrasshopperAnatomy.TEGMEN_COVER_UP * s;
        float tipUp = (GrasshopperAnatomy.TEGMEN_COVER_UP - GrasshopperAnatomy.TEGMEN_TIP_DROP) * s;
        // Dos tramos: de la raiz (sobre el torax) a la rodilla (sobre el abdomen) y de ahi a la punta; la textura se parte en la misma proporcion.
        float[] fwds = {rootFwd, kneeFwd, tipFwd};
        float[] ups = {rootUp, kneeUp, tipUp};
        float[] cuts = {0f, GrasshopperAnatomy.TEGMEN_KNEE / GrasshopperAnatomy.TEGMEN_LENGTH, 1f};
        float drop = GrasshopperAnatomy.TEGMEN_DROP * s;
        float inner = GrasshopperAnatomy.TEGMEN_GAP * s;
        float outer = GrasshopperAnatomy.TEGMEN_WIDTH * s;
        float flank = GrasshopperAnatomy.TEGMEN_FLANK_HEIGHT * s;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            // Esquinas: raiz y punta, del borde interior (sutura) y del exterior. Sistema: adelante, derecha, arriba del cuerpo.
            float[] q = quad;
            for (int k = 0; k < 2; k++) {
                hinged(q, 0, rootFwd, fwds[k], inner * side, rootUp, ups[k], cos, sin);
                hinged(q, 3, rootFwd, fwds[k + 1], inner * side, rootUp, ups[k + 1], cos, sin);
                hinged(q, 6, rootFwd, fwds[k + 1], outer * side, rootUp, ups[k + 1] - drop, cos, sin);
                hinged(q, 9, rootFwd, fwds[k], outer * side, rootUp, ups[k] - drop, cos, sin);
                if (side > 0f) {
                    // La derecha es el espejo vertical de la izquierda: arriba de la textura va el borde exterior.
                    swapCorners(q, 0, 9);
                    swapCorners(q, 3, 6);
                }
                em.quadUv(q, sliceUv(GrasshopperAtlasRects.TEGMEN, cuts[k], cuts[k + 1]), TEGMEN_SHADE);
                if (lod == LOD_FULL) {
                    // Flanco: de la arista exterior hacia abajo, sin salirse del ancho del cuerpo.
                    hinged(q, 0, rootFwd, fwds[k], outer * side, rootUp, ups[k] - drop, cos, sin);
                    hinged(q, 3, rootFwd, fwds[k + 1], outer * side, rootUp, ups[k + 1] - drop, cos, sin);
                    hinged(q, 6, rootFwd, fwds[k + 1], outer * side, rootUp, ups[k + 1] - drop - flank, cos, sin);
                    hinged(q, 9, rootFwd, fwds[k], outer * side, rootUp, ups[k] - drop - flank, cos, sin);
                    em.quadUv(q, sliceUv(GrasshopperAtlasRects.TEGMEN_FLANK, cuts[k], cuts[k + 1]), FLANK_SHADE);
                }
            }
        }
    }

    /**
     * Las dos alas traseras: un abanico plano por lado, de la raiz en el torax. Al abrirse barren del rumbo casi paralelo al cuerpo
     * (hacia atras) al casi perpendicular, y crecen de una fraccion de su tamano al completo; la punta sube un poco y aletea. La
     * textura de la izquierda tiene la raiz a la derecha; la derecha la usa espejada.
     */
    private void drawHindwings(Emitter em, Creature c, float s) {
        if (spread < WING_MIN_SPREAD) {
            return;
        }
        float sweep = Mth.lerp(spread, WING_CLOSED_SWEEP, WING_OPEN_SWEEP);
        float span = s * GrasshopperAnatomy.WING_SPAN * Mth.lerp(spread, WING_CLOSED_SPAN, 1f);
        float depth = s * GrasshopperAnatomy.WING_DEPTH * Mth.lerp(spread, WING_CLOSED_DEPTH, 1f);
        float flap = WING_FLAP * spread * Noise.smooth(c.noiseSeed + 613L, frameClock * WING_FLAP_RATE);
        float tipLift = span * Mth.sin(WING_LIFT * spread + flap);
        float cosSweep = Mth.cos(sweep);
        float sinSweep = Mth.sin(sweep);
        AtlasRects.Rect uv = GrasshopperAtlasRects.HINDWING;
        float[] q = quad;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float rootFwd = GrasshopperAnatomy.WING_ROOT_FWD * s;
            float rootRight = GrasshopperAnatomy.WING_ROOT_SIDE * s * side;
            float rootUp = GrasshopperAnatomy.WING_ROOT_UP * s;
            // Eje del borde de ataque (adelante, derecha) y hacia donde crece la profundidad (atras).
            float dirFwd = cosSweep;
            float dirRight = sinSweep * side;
            float backFwd = -sinSweep;
            float backRight = cosSweep * side;
            corner(q, 0, rootFwd, rootRight, rootUp);
            corner(q, 3, rootFwd + dirFwd * span, rootRight + dirRight * span, rootUp + tipLift);
            corner(q, 6, rootFwd + dirFwd * span + backFwd * depth, rootRight + dirRight * span + backRight * depth, rootUp + tipLift);
            corner(q, 9, rootFwd + backFwd * depth, rootRight + backRight * depth, rootUp);
            float[] uvs = side < 0f
                    ? new float[]{uv.u1(), uv.v0(), uv.u0(), uv.v0(), uv.u0(), uv.v1(), uv.u1(), uv.v1()}
                    : new float[]{uv.u0(), uv.v0(), uv.u1(), uv.v0(), uv.u1(), uv.v1(), uv.u0(), uv.v1()};
            em.quadUv(q, uvs, WING_SHADE);
        }
    }

    /** Uv de una franja del rectangulo del atlas, de la fraccion from a la fraccion to a lo largo (raiz a punta). */
    private static float[] sliceUv(AtlasRects.Rect uv, float from, float to) {
        float ua = uv.u0() + (uv.u1() - uv.u0()) * from;
        float ub = uv.u0() + (uv.u1() - uv.u0()) * to;
        return new float[]{ua, uv.v0(), ub, uv.v0(), ub, uv.v1(), ua, uv.v1()};
    }

    /**
     * Punto del marco del cuerpo girado alrededor de la bisagra de la raiz del tegmina (adelante rootFwd, arriba rootUp): lo que esta
     * atras de la bisagra sube al crecer el angulo. Con angulo 0 es el punto sin girar.
     */
    private void hinged(float[] q, int slot, float rootFwd, float fwd, float right, float rootUp, float up, float cos, float sin) {
        float dForward = fwd - rootFwd;
        float dUp = up - rootUp;
        corner(q, slot, rootFwd + dForward * cos + dUp * sin, right, rootUp - dForward * sin + dUp * cos);
    }

    /** Punto del marco del cuerpo (adelante, derecha, arriba) respecto del centro del torax, en la posicion slot del quad. */
    private void corner(float[] q, int slot, float fwd, float right, float up) {
        q[slot] = cx + base[0] * fwd + base[3] * right + base[6] * up;
        q[slot + 1] = cy + base[1] * fwd + base[4] * right + base[7] * up;
        q[slot + 2] = cz + base[2] * fwd + base[5] * right + base[8] * up;
    }

    private static void swapCorners(float[] q, int a, int b) {
        for (int k = 0; k < 3; k++) {
            float t = q[a + k];
            q[a + k] = q[b + k];
            q[b + k] = t;
        }
    }

    /**
     * Antenas finas: raiz sobre el frente de la cabeza y varios tramos de cinta de igual largo. Cada tramo sigue al anterior y cae un
     * poco hacia el piso (el "arriba" del cuerpo), asi cuelgan en arco y no rectas. La direccion de cada una oscila con ruido de
     * valor: poco quieta, mucho tanteando al caminar; en alerta se yerguen y quedan quietas; en el aseo una baja por la boca.
     */
    private void drawAntennae(Emitter em, Creature c, float s, float dist, int lod) {
        float headHalf = s * GrasshopperAnatomy.HEAD.length() * 0.5f;
        float pivotX = cx + base[0] * s * GrasshopperAnatomy.HEAD_PIVOT;
        float pivotY = cy + base[1] * s * GrasshopperAnatomy.HEAD_PIVOT;
        float pivotZ = cz + base[2] * s * GrasshopperAnatomy.HEAD_PIVOT;
        float hx = pivotX + headAxes[0] * headHalf;
        float hy = pivotY + headAxes[1] * headHalf;
        float hz = pivotZ + headAxes[2] * headHalf;
        int segments = lod == LOD_FULL ? GrasshopperAnatomy.ANTENNA_SEGMENTS : GrasshopperAnatomy.ANTENNA_SEGMENTS / 2;
        int step = GrasshopperAnatomy.ANTENNA_SEGMENTS / segments;
        float length = GrasshopperAnatomy.ANTENNA_LENGTH * s / segments;
        float halfWidth = legHalfWidth(s * GrasshopperAnatomy.ANTENNA_WIDTH * 0.5f, dist);

        float calm = 1f - alert;
        float yawAmp = Mth.lerp(walk, IDLE_YAW, PROBE_YAW) * calm;
        float pitchAmp = Mth.lerp(walk, IDLE_PITCH, PROBE_PITCH) * calm;
        float rate = Mth.lerp(walk, IDLE_RATE, PROBE_RATE);
        float droop = GrasshopperAnatomy.ANTENNA_DROOP * (1f - ALERT_STIFFNESS * alert);
        float whip = SEGMENT_WHIP * calm * (0.3f + walk);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            long seed = c.noiseSeed + 509L + i * 19L;
            float fwd = GrasshopperAnatomy.ANTENNA_FWD * s;
            float right = GrasshopperAnatomy.ANTENNA_SIDE * s * side;
            float up = GrasshopperAnatomy.ANTENNA_UP * s;
            float px = hx + headAxes[0] * fwd + headAxes[3] * right + headAxes[6] * up;
            float py = hy + headAxes[1] * fwd + headAxes[4] * right + headAxes[7] * up;
            float pz = hz + headAxes[2] * fwd + headAxes[5] * right + headAxes[8] * up;

            float aimF = GrasshopperAnatomy.ANTENNA_AIM_FWD + ALERT_FORWARD * alert;
            float aimR = GrasshopperAnatomy.ANTENNA_AIM_SIDE * side + yawAmp * Noise.smooth(seed, time * rate);
            float aimU = GrasshopperAnatomy.ANTENNA_AIM_UP + ALERT_RISE * alert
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
                ribbon(em, px, py, pz, nx, ny, nz, halfWidth, GrasshopperAtlasRects.ANTENNA[seg * step]);
                px = nx;
                py = ny;
                pz = nz;
                // Caida por tramo (menos en alerta); al asear, en cambio, se curva hacia arriba despues de la boca.
                float fall = droop * (1f - grooming) - GROOM_CURL * grooming;
                float wobble = whip * Noise.smooth(seed + 29L * (seg + 1), time * SEGMENT_WHIP_RATE);
                for (int k = 0; k < 3; k++) {
                    antennaDir[k] += -base[6 + k] * fall * step + headAxes[3 + k] * wobble;
                }
                normalize3(antennaDir);
            }
        }
    }

    /** Dos cercos desde la cola, hacia atras y un poco afuera y arriba, en dos tramos rectos. */
    private void drawCerci(Emitter em, float s, float dist) {
        float tail = s * GrasshopperAnatomy.ABDOMEN.length();
        float pivotX = cx + base[0] * s * GrasshopperAnatomy.ABDOMEN_PIVOT;
        float pivotY = cy + base[1] * s * GrasshopperAnatomy.ABDOMEN_PIVOT;
        float pivotZ = cz + base[2] * s * GrasshopperAnatomy.ABDOMEN_PIVOT;
        float root = tail - s * GrasshopperAnatomy.CERCUS_INSET;
        float tx = pivotX - abdAxes[0] * root;
        float ty = pivotY - abdAxes[1] * root;
        float tz = pivotZ - abdAxes[2] * root;
        float length = GrasshopperAnatomy.CERCUS_LENGTH * s / GrasshopperAnatomy.CERCUS_SEGMENTS;
        float baseWidth = legHalfWidth(s * GrasshopperAnatomy.CERCUS_WIDTH * 0.5f, dist);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float px = tx + abdAxes[3] * GrasshopperAnatomy.CERCUS_SIDE * s * side;
            float py = ty + abdAxes[4] * GrasshopperAnatomy.CERCUS_SIDE * s * side;
            float pz = tz + abdAxes[5] * GrasshopperAnatomy.CERCUS_SIDE * s * side;
            for (int k = 0; k < 3; k++) {
                antennaDir[k] = -abdAxes[k] + abdAxes[3 + k] * GrasshopperAnatomy.CERCUS_SPREAD * side
                        + abdAxes[6 + k] * GrasshopperAnatomy.CERCUS_RISE;
            }
            normalize3(antennaDir);
            for (int seg = 0; seg < GrasshopperAnatomy.CERCUS_SEGMENTS; seg++) {
                float nx = px + antennaDir[0] * length;
                float ny = py + antennaDir[1] * length;
                float nz = pz + antennaDir[2] * length;
                ribbon(em, px, py, pz, nx, ny, nz, baseWidth * (1f - GrasshopperAnatomy.CERCUS_TAPER * seg),
                        GrasshopperAtlasRects.CERCUS[seg]);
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
     * interpolado). La trasera resuelve la rodilla hasta el tobillo (sobre el pie) y suma un tarso rigido; en un hueso (LOD_SIMPLE) es
     * una cinta de la cadera al pie. Encima de la marcha: las traseras se pliegan al agacharse y se estiran al despegar y en el
     * aire; las delanteras y medias se recogen en el aire; en el aseo la delantera de turno sube a la boca.
     */
    private void drawLegs(Emitter em, Creature c, HopperState hs, float partialTick, float ox, float oy, float oz, float dist,
                          int lod) {
        final float s = c.size;
        float hipDrop = s * anatomy.base().hipDrop();
        float hindExtension = Math.max(push, airTuck);
        for (int leg = 0; leg < GrasshopperAnatomy.LEGS; leg++) {
            int along = leg % GrasshopperAnatomy.PAIRS;
            boolean hind = along == GrasshopperAnatomy.HIND;
            float side = leg < GrasshopperAnatomy.PAIRS ? -1f : 1f;
            float upper = s * GrasshopperAnatomy.UPPER_LENGTH[along];
            float lower = s * GrasshopperAnatomy.LOWER_LENGTH[along];

            float hipFwd = GrasshopperAnatomy.HIP_FWD[along] * s;
            float hipSide = GrasshopperAnatomy.HIP_SIDE[along] * s * side;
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

            if (lod == LOD_SIMPLE) {
                float width = legHalfWidth(0.25f * s * (GrasshopperAnatomy.UPPER_WIDTH[along] + GrasshopperAnatomy.LOWER_WIDTH[along]), dist);
                ribbon(em, hx, hy, hz, fx, fy, fz, width, GrasshopperAtlasRects.LOWER[along]);
                continue;
            }

            // Objetivo de la cadena de dos huesos: el pie, o el tobillo (sobre el pie y un poco atras) en la trasera.
            float ex = fx;
            float ey = fy;
            float ez = fz;
            if (hind) {
                // Con la pata estirada el tobillo se acerca al pie: el tarso deja de doblarse.
                float lift = GrasshopperAnatomy.TARSUS_UP * s * (1f - straight);
                float back = GrasshopperAnatomy.TARSUS_BACK * s * (1f - straight);
                ex = fx + base[6] * lift - base[0] * back;
                ey = fy + base[7] * lift - base[1] * back;
                ez = fz + base[8] * lift - base[2] * back;
            }
            float footDx = ex - hx;
            float footDy = ey - hy;
            float footDz = ez - hz;
            float footDistSq = footDx * footDx + footDy * footDy + footDz * footDz;
            float maxReach = (upper + lower) * GrasshopperAnatomy.MAX_VISIBLE_REACH;
            if (footDistSq > maxReach * maxReach) {
                float pull = maxReach / Mth.sqrt(footDistSq);
                ex = hx + footDx * pull;
                ey = hy + footDy * pull;
                ez = hz + footDz * pull;
            }

            float poleX = base[3] * side * GrasshopperAnatomy.KNEE_OUT[along] + base[6] * GrasshopperAnatomy.KNEE_UP[along]
                    + base[0] * GrasshopperAnatomy.KNEE_FWD[along];
            float poleY = base[4] * side * GrasshopperAnatomy.KNEE_OUT[along] + base[7] * GrasshopperAnatomy.KNEE_UP[along]
                    + base[1] * GrasshopperAnatomy.KNEE_FWD[along];
            float poleZ = base[5] * side * GrasshopperAnatomy.KNEE_OUT[along] + base[8] * GrasshopperAnatomy.KNEE_UP[along]
                    + base[2] * GrasshopperAnatomy.KNEE_FWD[along];
            solveKnee(hx, hy, hz, ex, ey, ez, upper, lower, poleX, poleY, poleZ);
            ribbon(em, hx, hy, hz, knee[0], knee[1], knee[2],
                    legHalfWidth(s * GrasshopperAnatomy.UPPER_WIDTH[along] * 0.5f, dist), GrasshopperAtlasRects.UPPER[along]);
            ribbon(em, knee[0], knee[1], knee[2], ex, ey, ez,
                    legHalfWidth(s * GrasshopperAnatomy.LOWER_WIDTH[along] * 0.5f, dist), GrasshopperAtlasRects.LOWER[along]);
            if (hind) {
                ribbon(em, ex, ey, ez, fx, fy, fz, legHalfWidth(s * GrasshopperAnatomy.HIND_TARSUS_WIDTH * 0.5f, dist),
                        GrasshopperAtlasRects.HIND_TARSUS);
            }
        }
    }
}
