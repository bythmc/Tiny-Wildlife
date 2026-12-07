package com.tinywildlife.creature;

import net.minecraft.util.Mth;

/**
 * Marcha de la mosca: seis patas en dos tripodes (delantera izquierda, media derecha y trasera izquierda contra las otras
 * tres). Cada pie esta fijo en el mundo hasta que se aleja de su reposo; entonces da un paso corto, y un pie solo puede
 * empezar a moverse si ninguno del otro tripode esta en el aire. Los pies siempre caen sobre el plano de la superficie.
 */
final class FlyGait {
    /** Cuanto se tiene que alejar el pie de su reposo (en S) para dar un paso. */
    private static final float STEP_TRIGGER = 0.22f;
    private static final int SWING_TICKS = 3;
    /** Altura del arco del paso, en S. */
    private static final float STEP_LIFT = 0.10f;
    /** Cuanto adelanta el pie el reposo, en ticks de avance del cuerpo. */
    private static final float LEAD_TICKS = 1.5f;
    /** Cada pie apoya un poco corrido de su reposo, fijo por individuo, para que no salgan en fila. */
    private static final float FOOT_JITTER = 0.04f;

    private static final double[] TARGET = new double[3];

    private FlyGait() {
    }

    /** Reposo del pie de la pata leg, en el mundo: sobre el plano de la superficie, bajo el centro del cuerpo. */
    static void restTarget(Creature c, int leg, double[] out) {
        int along = leg % FlyAnatomy.PAIRS;
        float side = leg < FlyAnatomy.PAIRS ? -1f : 1f;
        float size = c.size;
        float fx = c.forward[0];
        float fy = c.forward[1];
        float fz = c.forward[2];
        float nx = Surfaces.NX[c.normal];
        float ny = Surfaces.NY[c.normal];
        float nz = Surfaces.NZ[c.normal];
        // derecha = adelante x arriba, como en el modelo
        float rx = fy * nz - fz * ny;
        float ry = fz * nx - fx * nz;
        float rz = fx * ny - fy * nx;

        long seed = c.noiseSeed + 53L * (leg + 1);
        float fwd = (FlyAnatomy.REST_FWD[along] + FOOT_JITTER * Noise.smooth(seed, 0.5f)) * size;
        float right = (FlyAnatomy.REST_SIDE[along] + FOOT_JITTER * Noise.smooth(seed + 3L, 0.5f)) * size * side;
        float down = c.species.anatomy().stanceHeight() * size;
        out[0] = c.x + fx * fwd + rx * right - nx * down;
        out[1] = c.y + fy * fwd + ry * right - ny * down;
        out[2] = c.z + fz * fwd + rz * right - nz * down;
    }

    /** Todos los pies a su reposo, sin pasos: al nacer y al aterrizar. */
    static void snap(Creature c) {
        FlyState s = c.flight;
        for (int leg = 0; leg < FlyAnatomy.LEGS; leg++) {
            restTarget(c, leg, TARGET);
            for (int k = 0; k < 3; k++) {
                s.feet[leg * 3 + k] = TARGET[k];
                s.prevFeet[leg * 3 + k] = TARGET[k];
            }
            s.swing[leg] = -1f;
        }
    }

    /** Un tick de marcha: avanza los pasos en curso y empieza los que hagan falta. */
    static void tick(Creature c) {
        FlyState s = c.flight;
        System.arraycopy(s.feet, 0, s.prevFeet, 0, s.feet.length);
        float nx = Surfaces.NX[c.normal];
        float ny = Surfaces.NY[c.normal];
        float nz = Surfaces.NZ[c.normal];

        int swinging = 0;
        for (int leg = 0; leg < FlyAnatomy.LEGS; leg++) {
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

        float lead = c.speed * SWING_TICKS * LEAD_TICKS;
        double trigger = STEP_TRIGGER * c.size;
        for (int leg = 0; leg < FlyAnatomy.LEGS; leg++) {
            if (s.swing[leg] >= 0f || (swinging & (1 << (1 - group(leg)))) != 0) {
                continue;
            }
            restTarget(c, leg, TARGET);
            int o = leg * 3;
            double dx = TARGET[0] - s.feet[o];
            double dy = TARGET[1] - s.feet[o + 1];
            double dz = TARGET[2] - s.feet[o + 2];
            if (dx * dx + dy * dy + dz * dz <= trigger * trigger) {
                continue;
            }
            s.swing[leg] = 0f;
            s.swingFrom[o] = s.feet[o];
            s.swingFrom[o + 1] = s.feet[o + 1];
            s.swingFrom[o + 2] = s.feet[o + 2];
            s.swingTo[o] = TARGET[0] + c.forward[0] * lead;
            s.swingTo[o + 1] = TARGET[1] + c.forward[1] * lead;
            s.swingTo[o + 2] = TARGET[2] + c.forward[2] * lead;
            swinging |= 1 << group(leg);
        }
    }

    /** Tripode de la pata: 0 = delantera y trasera de un lado con la media del otro; 1 = el resto. */
    private static int group(int leg) {
        return ((leg % FlyAnatomy.PAIRS) + (leg < FlyAnatomy.PAIRS ? 0 : 1)) & 1;
    }
}
