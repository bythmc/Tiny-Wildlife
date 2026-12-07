package com.tinywildlife.creature;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Marcha del grillo: seis patas en dos tripodes (delantera izquierda, media derecha y trasera izquierda contra las otras tres).
 * Como en FlyGait, cada pie queda fijo en el mundo hasta que se aleja de su reposo; entonces da un paso corto, y un pie solo
 * arranca si ningun pie del otro tripode esta en el aire. A diferencia de FlyGait, el pie cae donde hay apoyo de verdad: en el
 * suelo, la altura que da GroundProbe; en una pared, la cara que da Climb.footOnSurface. Si el destino no sirve se acerca al
 * cuerpo hasta que sirva. Todo se mide en el marco de la superficie actual (normal y adelante de Creature).
 */
final class HopperGait {
    /** Cuanto se tiene que alejar el pie de su reposo (en S) para dar un paso. */
    private static final float STEP_TRIGGER = 0.22f;
    private static final int SWING_TICKS = 3;
    /** Altura del arco del paso, en S. */
    private static final float STEP_LIFT = 0.10f;
    /** Cuanto adelanta el pie el reposo, en ticks de avance del cuerpo. */
    private static final float LEAD_TICKS = 1.5f;
    /**
     * Tope del adelanto (en S). La delantera descansa a 0.73 S de la cadera y alcanza 1.3: con mas adelanto el pie aterriza fuera de
     * alcance y la pata se dibuja estirada. A 0.15 S por tick el adelanto sin tope llegaba a 0.7 S.
     */
    private static final float LEAD_MAX = 0.35f;
    /** Un pie mas lejos que esto (en S) de su reposo da el paso aunque el otro tripode este en el aire: el cuerpo se le escapa. */
    private static final float FORCE_STEP = 0.7f;
    /** Cada pie apoya un poco corrido de su reposo, fijo por individuo, para que no salgan en fila. */
    private static final float FOOT_JITTER = 0.04f;
    /** En el suelo un pie apoya como mucho medio cuerpo sobre el suelo del cuerpo y 0.6 por debajo. */
    private static final float FOOT_RISE = 0.5f;
    private static final float FOOT_DROP = 0.6f;
    /** Si el destino no sirve se acerca al punto de contacto: entero, a la mitad y sin avance. */
    private static final float[] PULLBACK = {1f, 0.5f, 0f};

    private static final double[] REST = new double[3];
    private static final double[] LANDING = new double[3];

    private HopperGait() {
    }

    /** Reposo del pie de la pata leg, en el mundo: sobre el plano de la superficie, junto al punto de contacto. */
    private static void restTarget(Creature c, int leg, double[] out) {
        int along = leg % CricketAnatomy.PAIRS;
        float side = leg < CricketAnatomy.PAIRS ? -1f : 1f;
        float size = c.size;
        float fx = c.forward[0];
        float fy = c.forward[1];
        float fz = c.forward[2];
        float nx = Surfaces.NX[c.normal];
        float ny = Surfaces.NY[c.normal];
        float nz = Surfaces.NZ[c.normal];
        // derecha = adelante x normal, como en el modelo
        float rx = fy * nz - fz * ny;
        float ry = fz * nx - fx * nz;
        float rz = fx * ny - fy * nx;

        long seed = c.noiseSeed + 53L * (leg + 1);
        Anatomy.Legs legs = c.species.anatomy().legs();
        float ahead = (legs.restFwd()[along] + FOOT_JITTER * Noise.smooth(seed, 0.5f)) * size;
        float lateral = (legs.restSide()[along] + FOOT_JITTER * Noise.smooth(seed + 3L, 0.5f)) * size * side;
        out[0] = c.x + fx * ahead + rx * lateral;
        out[1] = c.y + fy * ahead + ry * lateral;
        out[2] = c.z + fz * ahead + rz * lateral;
    }

    /** Todos los pies a su reposo, sin pasos: al nacer, en el aire y al aterrizar. */
    static void snap(Creature c) {
        HopperState s = c.hopState;
        for (int leg = 0; leg < CricketAnatomy.LEGS; leg++) {
            restTarget(c, leg, REST);
            for (int k = 0; k < 3; k++) {
                s.feet[leg * 3 + k] = REST[k];
                s.prevFeet[leg * 3 + k] = REST[k];
            }
            s.swing[leg] = -1f;
        }
    }

    /** Un tick de marcha: avanza los pasos en curso y empieza los que hagan falta. */
    static void tick(Creature c, Level level, GroundProbe probe, Lattice lattice) {
        HopperState s = c.hopState;
        System.arraycopy(s.feet, 0, s.prevFeet, 0, s.feet.length);
        float nx = Surfaces.NX[c.normal];
        float ny = Surfaces.NY[c.normal];
        float nz = Surfaces.NZ[c.normal];

        int swinging = 0;
        for (int leg = 0; leg < CricketAnatomy.LEGS; leg++) {
            if (s.swing[leg] < 0f) {
                continue;
            }
            s.swing[leg] += 1f / SWING_TICKS;
            float t = Math.min(s.swing[leg], 1f);
            float lift = Mth.sin(t * Angles.PI) * STEP_LIFT * c.size;
            int o = leg * 3;
            s.feet[o] = s.swingFrom[o] + (s.swingTo[o] - s.swingFrom[o]) * t + nx * lift;
            s.feet[o + 1] = s.swingFrom[o + 1] + (s.swingTo[o + 1] - s.swingFrom[o + 1]) * t + ny * lift;
            s.feet[o + 2] = s.swingFrom[o + 2] + (s.swingTo[o + 2] - s.swingFrom[o + 2]) * t + nz * lift;
            if (s.swing[leg] >= 1f) {
                s.swing[leg] = -1f;
            } else {
                swinging |= 1 << group(leg);
            }
        }

        float lead = Math.min(c.speed * SWING_TICKS * LEAD_TICKS, LEAD_MAX * c.size);
        double trigger = STEP_TRIGGER * c.size;
        double forced = FORCE_STEP * c.size;
        for (int n = 0; n < CricketAnatomy.LEGS; n++) {
            // El orden rota cada tick para que ninguna pata tenga prioridad fija.
            int leg = (n + c.age) % CricketAnatomy.LEGS;
            if (s.swing[leg] >= 0f) {
                continue;
            }
            boolean blocked = (swinging & (1 << (1 - group(leg)))) != 0;
            restTarget(c, leg, REST);
            int o = leg * 3;
            double dx = REST[0] - s.feet[o];
            double dy = REST[1] - s.feet[o + 1];
            double dz = REST[2] - s.feet[o + 2];
            double farSq = dx * dx + dy * dy + dz * dz;
            if (farSq <= trigger * trigger || (blocked && farSq <= forced * forced)) {
                continue;
            }
            double aimX = REST[0] + c.forward[0] * lead;
            double aimY = REST[1] + c.forward[1] * lead;
            double aimZ = REST[2] + c.forward[2] * lead;
            if (!resolve(c, level, probe, lattice, aimX, aimY, aimZ)) {
                LANDING[0] = c.x;
                LANDING[1] = c.y;
                LANDING[2] = c.z;
            }
            s.swing[leg] = 0f;
            s.swingFrom[o] = s.feet[o];
            s.swingFrom[o + 1] = s.feet[o + 1];
            s.swingFrom[o + 2] = s.feet[o + 2];
            s.swingTo[o] = LANDING[0];
            s.swingTo[o + 1] = LANDING[1];
            s.swingTo[o + 2] = LANDING[2];
            swinging |= 1 << group(leg);
        }
    }

    /** Llena LANDING con donde apoyaria un pie cerca de (x, y, z), o devuelve false si no hay donde. */
    private static boolean resolve(Creature c, Level level, GroundProbe probe, Lattice lattice,
                                   double x, double y, double z) {
        for (float pull : PULLBACK) {
            double candX = c.x + (x - c.x) * pull;
            double candY = c.y + (y - c.y) * pull;
            double candZ = c.z + (z - c.z) * pull;
            if (c.normal == Surfaces.UP) {
                double rise = c.size * FOOT_RISE;
                double drop = c.size * FOOT_DROP;
                double height = probe.surfaceY(level, candX, candZ, c.y + rise, c.y - drop);
                if (!Double.isNaN(height) && height - c.y <= rise && c.y - height <= drop) {
                    LANDING[0] = candX;
                    LANDING[1] = height;
                    LANDING[2] = candZ;
                    return true;
                }
            } else if (Climb.footOnSurface(level, lattice, c, candX, candY, candZ, LANDING)) {
                return true;
            }
        }
        return false;
    }

    /** Tripode de la pata: 0 = delantera y trasera de un lado con la media del otro; 1 = el resto. */
    private static int group(int leg) {
        return ((leg % CricketAnatomy.PAIRS) + (leg < CricketAnatomy.PAIRS ? 0 : 1)) & 1;
    }
}
