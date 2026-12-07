package com.tinywildlife.creature;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * Marcha por apoyo de pies: cada pie queda clavado en el mundo y da un paso cuando el cuerpo lo deja
 * demasiado lejos de su posicion de reposo. Dos patas vecinas (o la opuesta) nunca pasan a la vez,
 * y de esa regla sale el alternado tipo tetrapodo sin tabla de fases. Patas 0-3: izquierda; 4-7: derecha.
 * Todo se mide en el plano de la superficie actual (la normal de la entidad), asi sirve en suelo, paredes y techos.
 */
public final class Gait {
    public static final int LEGS = 8;

    /** Menos de 2 ticks por paso se ve a saltos con la interpolacion a 20 Hz. */
    private static final float STEP_TICKS_SLOW = 5.5f;
    private static final float STEP_TICKS_FAST = 2.4f;
    private static final float SPEED_FOR_FAST_STEP = 0.08f;
    /** El paso arranca cuando el pie quedo a 0.3 largos de cuerpo de su reposo. */
    private static final float STRIDE_FRACTION = 0.30f;
    /** Con el pie al 90 % del largo de la pata el paso se fuerza aunque las vecinas esten en el aire. */
    private static final float FORCE_STEP_REACH = 0.90f;
    /** Un paso nuevo nunca apunta mas lejos del 85 % del alcance: deja margen para que el cuerpo avance. */
    private static final float TARGET_REACH = 0.85f;
    /** En el suelo un pie apoya como mucho medio cuerpo sobre el suelo del cuerpo y 0.6 por debajo. */
    private static final float FOOT_RISE = 0.5f;
    private static final float FOOT_DROP = 0.6f;
    /** Si el destino no sirve (pared, borde, agua) se acerca al centro del cuerpo hasta que sirva. */
    private static final float[] TARGET_PULLBACK = {1f, 0.6f, 0.3f, 0f};
    private static final float ARC_FRACTION = 0.13f;
    /** El pie aterriza adelantado respecto del reposo, segun la velocidad. */
    private static final float LEAD_FACTOR = 0.6f;
    private static final float LANDING_JITTER = 0.03f;

    private final double[] foot = new double[LEGS * 3];
    private final double[] from = new double[LEGS * 3];
    private final double[] to = new double[LEGS * 3];
    private final boolean[] stepping = new boolean[LEGS];
    private final float[] progress = new float[LEGS];
    private final float[] previousProgress = new float[LEGS];
    private final float[] duration = new float[LEGS];
    private final float[] arc = new float[LEGS];
    private final float[] arcSkew = new float[LEGS];

    private double restX;
    private double restY;
    private double restZ;
    private double hipX;
    private double hipY;
    private double hipZ;
    // Marco de la superficie actual: adelante, derecha (= adelante x normal) y normal.
    private final float[] fwd = new float[3];
    private final float[] rgt = new float[3];
    private float nx;
    private float ny;
    private float nz;
    private final double[] landing = new double[3];

    void reset(Creature c) {
        frame(c);
        RandomSource rng = c.rng;
        for (int i = 0; i < LEGS; i++) {
            restTarget(c, i);
            int k = i * 3;
            foot[k] = restX + (rng.nextFloat() - 0.5f) * LANDING_JITTER * c.size;
            foot[k + 1] = restY;
            foot[k + 2] = restZ + (rng.nextFloat() - 0.5f) * LANDING_JITTER * c.size;
            stepping[i] = false;
        }
    }

    void tick(Creature c, Level level, GroundProbe probe, Lattice lattice) {
        for (int i = 0; i < LEGS; i++) {
            if (!stepping[i]) {
                continue;
            }
            if (progress[i] >= 1f) {
                // Se planta recien en el tick siguiente: asi el ultimo tramo del paso llega a dibujarse.
                stepping[i] = false;
                int k = i * 3;
                foot[k] = to[k];
                foot[k + 1] = to[k + 1];
                foot[k + 2] = to[k + 2];
            } else {
                previousProgress[i] = progress[i];
                progress[i] = Math.min(1f, progress[i] + 1f / duration[i]);
            }
        }

        frame(c);
        float stride = c.size * STRIDE_FRACTION;
        double forceDist = c.size * c.species.anatomy().legs().reach() * FORCE_STEP_REACH;
        for (int n = 0; n < LEGS; n++) {
            // El orden rota cada tick para que ninguna pata tenga prioridad fija.
            int i = (n + c.age) & (LEGS - 1);
            if (stepping[i]) {
                continue;
            }
            restTarget(c, i);
            hipPosition(c, i);
            int k = i * 3;
            double dx = restX - foot[k];
            double dy = restY - foot[k + 1];
            double dz = restZ - foot[k + 2];
            // Solo cuenta lo que el pie quedo atras sobre el plano, no su altura sobre la superficie.
            double along = dx * nx + dy * ny + dz * nz;
            double distSq = dx * dx + dy * dy + dz * dz - along * along;
            double reachX = foot[k] - hipX;
            double reachY = foot[k + 1] - hipY;
            double reachZ = foot[k + 2] - hipZ;
            boolean overextended = reachX * reachX + reachY * reachY + reachZ * reachZ > forceDist * forceDist;
            boolean wantsStep = distSq > (double) stride * stride && !neighborStepping(i);
            if (wantsStep || overextended) {
                beginStep(c, i, level, probe, lattice);
            }
        }
    }

    /** Posicion del pie en coordenadas de mundo, interpolada entre ticks y con el arco de la pisada. */
    public void footPosition(int leg, float partialTick, float normalX, float normalY, float normalZ, double[] out) {
        int k = leg * 3;
        if (!stepping[leg]) {
            out[0] = foot[k];
            out[1] = foot[k + 1];
            out[2] = foot[k + 2];
            return;
        }
        float p = Mth.lerp(partialTick, previousProgress[leg], progress[leg]);
        float eased = p * p * (3f - 2f * p);
        float lift = arc[leg] * Mth.sin((float) (Math.PI * Math.pow(p, arcSkew[leg])));
        out[0] = from[k] + (to[k] - from[k]) * eased + normalX * lift;
        out[1] = from[k + 1] + (to[k + 1] - from[k + 1]) * eased + normalY * lift;
        out[2] = from[k + 2] + (to[k + 2] - from[k + 2]) * eased + normalZ * lift;
    }

    public boolean isStepping(int leg) {
        return stepping[leg];
    }

    private void beginStep(Creature c, int i, Level level, GroundProbe probe, Lattice lattice) {
        RandomSource rng = c.rng;
        float speedNorm = Mth.clamp(c.speed / SPEED_FOR_FAST_STEP, 0f, 1f);
        float ticks = Mth.lerp(speedNorm, STEP_TICKS_SLOW, STEP_TICKS_FAST) * (0.85f + 0.35f * rng.nextFloat());
        float lead = c.speed * ticks * LEAD_FACTOR;
        // Si camina de costado (courseOffset), el pie se adelanta hacia donde va y no hacia donde mira.
        float leadAhead = lead * Mth.cos(c.courseOffset);
        float leadSide = lead * Mth.sin(c.courseOffset);
        float jitterAhead = (rng.nextFloat() - 0.5f) * 2f * LANDING_JITTER * c.size;
        float jitterSide = (rng.nextFloat() - 0.5f) * 2f * LANDING_JITTER * c.size;
        double aimX = restX + fwd[0] * (leadAhead + jitterAhead) + rgt[0] * (leadSide + jitterSide);
        double aimY = restY + fwd[1] * (leadAhead + jitterAhead) + rgt[1] * (leadSide + jitterSide);
        double aimZ = restZ + fwd[2] * (leadAhead + jitterAhead) + rgt[2] * (leadSide + jitterSide);

        double targetX = c.x;
        double targetY = c.y;
        double targetZ = c.z;
        for (float pull : TARGET_PULLBACK) {
            double candidateX = c.x + (aimX - c.x) * pull;
            double candidateY = c.y + (aimY - c.y) * pull;
            double candidateZ = c.z + (aimZ - c.z) * pull;
            if (resolveTarget(c, level, probe, lattice, candidateX, candidateY, candidateZ)) {
                targetX = landing[0];
                targetY = landing[1];
                targetZ = landing[2];
                break;
            }
        }

        int k = i * 3;
        from[k] = foot[k];
        from[k + 1] = foot[k + 1];
        from[k + 2] = foot[k + 2];
        to[k] = targetX;
        to[k + 1] = targetY;
        to[k + 2] = targetZ;

        duration[i] = ticks;
        progress[i] = 0f;
        previousProgress[i] = 0f;
        arc[i] = c.size * ARC_FRACTION * (0.7f + 0.6f * rng.nextFloat());
        arcSkew[i] = 0.8f + 0.6f * rng.nextFloat();
        stepping[i] = true;
    }

    /** Llena "landing" con donde apoyaria un pie en ese punto, o devuelve false si no sirve. */
    private boolean resolveTarget(Creature c, Level level, GroundProbe probe, Lattice lattice,
                                  double x, double y, double z) {
        if (c.normal == Surfaces.UP) {
            double height = footHeight(c, level, probe, x, z);
            if (Double.isNaN(height)) {
                return false;
            }
            landing[0] = x;
            landing[1] = height;
            landing[2] = z;
        } else if (!Climb.footOnSurface(level, lattice, c, x, y, z, landing)) {
            return false;
        }
        return withinReach(c, landing[0], landing[1], landing[2]);
    }

    /** Altura donde puede apoyar un pie en (x, z), o NaN si ahi no hay apoyo razonable para este cuerpo. */
    private static double footHeight(Creature c, Level level, GroundProbe probe, double x, double z) {
        double rise = c.size * FOOT_RISE;
        double drop = c.size * FOOT_DROP;
        double y = probe.surfaceY(level, x, z, c.y + rise, c.y - drop);
        if (Double.isNaN(y) || y - c.y > rise || c.y - y > drop) {
            return Double.NaN;
        }
        return y;
    }

    private boolean withinReach(Creature c, double x, double y, double z) {
        double reach = c.size * c.species.anatomy().legs().reach() * TARGET_REACH;
        double dx = x - hipX;
        double dy = y - hipY;
        double dz = z - hipZ;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    private boolean neighborStepping(int i) {
        int along = i & 3;
        if (along > 0 && stepping[i - 1]) {
            return true;
        }
        if (along < 3 && stepping[i + 1]) {
            return true;
        }
        return stepping[(i + 4) & (LEGS - 1)];
    }

    /** Adelante, normal y derecha (adelante x normal) de la superficie actual. */
    private void frame(Creature c) {
        Surfaces.forward(c.normal, c.heading, fwd);
        nx = Surfaces.NX[c.normal];
        ny = Surfaces.NY[c.normal];
        nz = Surfaces.NZ[c.normal];
        rgt[0] = fwd[1] * nz - fwd[2] * ny;
        rgt[1] = fwd[2] * nx - fwd[0] * nz;
        rgt[2] = fwd[0] * ny - fwd[1] * nx;
    }

    private void hipPosition(Creature c, int leg) {
        Anatomy anatomy = c.species.anatomy();
        int along = leg & 3;
        float side = leg < 4 ? -1f : 1f;
        float ahead = anatomy.legs().hipFwd()[along] * c.size;
        float lateral = anatomy.legs().hipSide()[along] * c.size * side;
        float lift = (anatomy.stanceHeight() - anatomy.hipDrop()) * c.size;
        hipX = c.x + nx * lift + fwd[0] * ahead + rgt[0] * lateral;
        hipY = c.y + ny * lift + fwd[1] * ahead + rgt[1] * lateral;
        hipZ = c.z + nz * lift + fwd[2] * ahead + rgt[2] * lateral;
    }

    private void restTarget(Creature c, int leg) {
        Anatomy.Legs legs = c.species.anatomy().legs();
        int along = leg & 3;
        float side = leg < 4 ? -1f : 1f;
        float ahead = legs.restFwd()[along] * c.size;
        float lateral = legs.restSide()[along] * c.size * side;
        restX = c.x + fwd[0] * ahead + rgt[0] * lateral;
        restY = c.y + fwd[1] * ahead + rgt[1] * lateral;
        restZ = c.z + fwd[2] * ahead + rgt[2] * lateral;
    }
}
