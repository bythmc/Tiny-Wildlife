package com.tinywildlife.creature;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * Elige donde posarse: tira unos rayos por celdas (Lattice) alrededor de la mosca y se queda con las caras de bloque entero
 * que la especie permite (suelo, pared o techo), mas un par de sondeos de suelo con GroundProbe, que si ve las alturas parciales
 * (alfombras, nieve, losas). Si huye, solo acepta lugares lejos del jugador. No hay pathfinding: es un sorteo entre lo que se ve.
 */
final class FlyLanding {
    private static final int RAYS = 6;
    private static final int GROUND_PROBES = 2;
    private static final float RAY_STEP = 0.2f;
    private static final float NEAR_RANGE = 3.5f;
    private static final float FAR_RANGE = 7f;
    /** Distancia minima al jugador de un lugar de aterrizaje cuando huye. */
    private static final float FAR_FROM_PLAYER = 8f;
    /** Cuando huye, los rayos salen dentro de este abanico (radianes) respecto de la direccion opuesta al jugador. */
    private static final float FAR_FAN = 1.4f;
    private static final float DOWN_MIN = -0.8f;
    private static final float DOWN_MAX = 0.35f;
    private static final float CEILING_SHARE = 0.2f;
    private static final float CEILING_MIN = 0.5f;
    private static final float CEILING_MAX = 0.9f;
    private static final float CEILING_WEIGHT = 0.6f;
    private static final double PROBE_DROP = 8.0;
    private static final float PLAYER_BODY_HEIGHT = 0.9f;

    private FlyLanding() {
    }

    /**
     * Guarda en el estado el mejor lugar que encuentre y devuelve true, o false si no vio ninguno.
     * far: viene huyendo, el lugar tiene que quedar lejos del jugador.
     */
    static boolean choose(Creature c, FlyState s, Level level, PlayerSense player, Lattice lattice, GroundProbe probe,
                          boolean far) {
        RandomSource rng = c.rng;
        float range = far ? FAR_RANGE : NEAR_RANGE;
        float awayHeading = (float) Math.atan2(c.z - player.z, c.x - player.x);
        float stance = c.species.anatomy().stanceHeight() * c.size;
        double bestScore = -1.0;

        for (int i = 0; i < RAYS; i++) {
            float angle = far ? awayHeading + (rng.nextFloat() - 0.5f) * 2f * FAR_FAN : rng.nextFloat() * Angles.TAU;
            float dirY = rng.nextFloat() < CEILING_SHARE
                    ? Mth.lerp(rng.nextFloat(), CEILING_MIN, CEILING_MAX)
                    : Mth.lerp(rng.nextFloat(), DOWN_MIN, DOWN_MAX);
            float flat = Mth.sqrt(1f - dirY * dirY);
            if (castRay(c, level, lattice, Mth.cos(angle) * flat, dirY, Mth.sin(angle) * flat, range)) {
                double score = candidateScore(player, far, rng);
                if (score > bestScore) {
                    bestScore = score;
                    keep(s);
                }
            }
        }
        for (int i = 0; i < GROUND_PROBES; i++) {
            double x = c.x + (rng.nextFloat() - 0.5f) * range;
            double z = c.z + (rng.nextFloat() - 0.5f) * range;
            if (far) {
                x = c.x + Math.cos(awayHeading) * range * rng.nextFloat() + (rng.nextFloat() - 0.5f) * 2f;
                z = c.z + Math.sin(awayHeading) * range * rng.nextFloat() + (rng.nextFloat() - 0.5f) * 2f;
            }
            double top = probe.surfaceY(level, x, z, c.y + 0.5, c.y - PROBE_DROP);
            if (Double.isNaN(top)
                    || !lattice.isFree(level, Mth.floor(x), Mth.floor(top + stance), Mth.floor(z))) {
                continue;
            }
            candidate(x, top, z, Surfaces.UP);
            double score = candidateScore(player, far, rng);
            if (score > bestScore) {
                bestScore = score;
                keep(s);
            }
        }
        s.hasTarget = bestScore >= 0.0;
        return s.hasTarget;
    }

    /** El candidato en curso: x, y, z del punto de contacto y su normal. Estatico: el juego tica en un solo hilo. */
    private static final double[] CANDIDATE = new double[4];

    private static void candidate(double x, double y, double z, int normal) {
        CANDIDATE[0] = x;
        CANDIDATE[1] = y;
        CANDIDATE[2] = z;
        CANDIDATE[3] = normal;
    }

    private static void keep(FlyState s) {
        s.landX = CANDIDATE[0];
        s.landY = CANDIDATE[1];
        s.landZ = CANDIDATE[2];
        s.landNormal = (int) CANDIDATE[3];
    }

    /** Puntaje del candidato: al azar (con menos peso al techo); si huye, manda la distancia al jugador y debe ser grande. */
    private static double candidateScore(PlayerSense player, boolean far, RandomSource rng) {
        double weight = (int) CANDIDATE[3] == Surfaces.DOWN ? CEILING_WEIGHT : 1.0;
        if (!far) {
            return rng.nextFloat() * weight;
        }
        double dx = CANDIDATE[0] - player.x;
        double dy = CANDIDATE[1] - (player.y + PLAYER_BODY_HEIGHT);
        double dz = CANDIDATE[2] - player.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return dist < FAR_FROM_PLAYER ? -1.0 : dist + rng.nextFloat() * 2f;
    }

    /**
     * Avanza por celdas desde la mosca en la direccion dada hasta la primera que no esta libre. Si es un bloque que la especie
     * puede pisar, deja el punto de contacto y la normal de esa cara como candidato y devuelve true.
     */
    private static boolean castRay(Creature c, Level level, Lattice lattice,
                                   float dx, float dy, float dz, float range) {
        int prevX = Mth.floor(c.x);
        int prevY = Mth.floor(c.y);
        int prevZ = Mth.floor(c.z);
        for (float t = RAY_STEP; t <= range; t += RAY_STEP) {
            double px = c.x + dx * t;
            double py = c.y + dy * t;
            double pz = c.z + dz * t;
            int cellX = Mth.floor(px);
            int cellY = Mth.floor(py);
            int cellZ = Mth.floor(pz);
            if (cellX == prevX && cellY == prevY && cellZ == prevZ) {
                continue;
            }
            if (lattice.isFree(level, cellX, cellY, cellZ)) {
                prevX = cellX;
                prevY = cellY;
                prevZ = cellZ;
                continue;
            }
            if (!lattice.isClimbable(level, c.species.climb(), cellX, cellY, cellZ)) {
                return false;
            }
            // La cara que se cruzo es la del eje en que cambio la celda (si cambio mas de uno, el de mayor componente).
            int axis = 0;
            float strongest = -1f;
            if (cellX != prevX && Math.abs(dx) > strongest) {
                axis = 0;
                strongest = Math.abs(dx);
            }
            if (cellY != prevY && Math.abs(dy) > strongest) {
                axis = 1;
                strongest = Math.abs(dy);
            }
            if (cellZ != prevZ && Math.abs(dz) > strongest) {
                axis = 2;
            }
            int moved = axis == 0 ? cellX - prevX : axis == 1 ? cellY - prevY : cellZ - prevZ;
            int normal = Surfaces.normalFor(axis, moved > 0 ? -1 : 1);
            // Punto de contacto: sobre la cara cruzada; en los otros ejes, donde paso el rayo.
            double contactX = axis == 0 ? (moved > 0 ? cellX : cellX + 1) : px;
            double contactY = axis == 1 ? (moved > 0 ? cellY : cellY + 1) : py;
            double contactZ = axis == 2 ? (moved > 0 ? cellZ : cellZ + 1) : pz;
            candidate(contactX, contactY, contactZ, normal);
            return true;
        }
        return false;
    }
}
