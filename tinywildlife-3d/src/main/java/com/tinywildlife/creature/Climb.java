package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Trepado. La entidad camina en 2D sobre un plano y cambia de plano en las esquinas. En un mundo de bloques toda
 * superficie tiene una de seis normales, asi que el estado es discreto: normal, punto de contacto y rumbo.
 *
 * Tres casos por paso, mirando la celda siguiente en el plano:
 *   solida y trepable  -> esquina concava (suelo a pared, pared a techo, pared a suelo)
 *   libre con apoyo    -> sigue plano
 *   libre sin apoyo    -> esquina convexa (el borde de una pared hacia la cima)
 *
 * El cambio es inmediato en el estado logico; el dibujo lo suaviza (SpiderBrain.updateFrame).
 * Los arreglos estaticos son de trabajo y se reutilizan: solo se llama desde el hilo del cliente.
 */
final class Climb {
    /** Esquina concava: se dispara con el centro a ~0.65 largos de la pared, asi el cuerpo (0.43 S adelante) no la atraviesa. */
    private static final float CONCAVE_TRIGGER = 0.65f;
    /** Esquina convexa: el centro esta casi sobre el borde. */
    private static final float EDGE_TRIGGER = 0.15f;
    /** Junto a un obstaculo que no se trepa se frena a esta distancia. */
    private static final float BLOCK_MARGIN = 0.35f;
    /** Al dar la vuelta a un borde el punto de contacto queda un poco por debajo de la arista. */
    private static final float CONVEX_INSET = 0.30f;
    /** Un paso dura 2.4 a 5.5 ticks y el tetrapodo necesita dos fases: menos de ~8 ticks obliga a estirar patas. */
    static final int TRANSITION_TICKS = 10;
    /** Tras decidir no trepar (o soltarse) no se vuelve a tirar la moneda por un rato. */
    private static final int COOLDOWN_TICKS = 80;
    /** Una pared de frente solo cuenta si la marcha la mira de forma clara. */
    private static final float MIN_WALL_COMPONENT = 0.2f;
    private static final float DESCEND_SPREAD = 1.6f;
    private static final int DESCEND_PAUSE_TICKS = 6;
    private static final double GROUND_PROBE_LIFT = 0.05;

    private static final int[] air = new int[3];
    private static final int[] next = new int[3];
    private static final float[] fwd = new float[3];
    private static final float[] newFwd = new float[3];
    private static final double[] pos = new double[3];
    private static final double[] foot = new double[3];

    private Climb() {
    }

    // ------------------------------------------------------------------ desde el suelo

    /** Mira si adelante hay una pared trepable y, segun la moneda de la especie, pasa a subirla. */
    static boolean tryStartFromFloor(Creature c, Level level, Lattice lat) {
        return tryStartFromFloor(c, level, lat, -1f);
    }

    /**
     * Igual, pero con forcedChance >= 0 la moneda es esa (1 = siempre) y no cuenta el enfriamiento ni el modo: el grillo trepa
     * siempre el borde de un bloque que le corta el paso.
     */
    static boolean tryStartFromFloor(Creature c, Level level, Lattice lat, float forcedChance) {
        SpeciesDef.Climb climb = c.species.climb();
        boolean forced = forcedChance >= 0f;
        float chance = forced ? forcedChance : switch (c.mode) {
            case FLEE -> climb.fleeChance();
            case PROWL, RELOCATE, DASH -> climb.chance();
            default -> 0f;
        };
        if (chance <= 0f) {
            return false;
        }
        if (!forced && c.climbCooldown > 0) {
            c.climbCooldown--;
            return false;
        }

        float fx = Mth.cos(c.heading);
        float fz = Mth.sin(c.heading);
        double reach = CONCAVE_TRIGGER * c.size;
        int row = Mth.floor(c.y + GROUND_PROBE_LIFT);
        int cellX = Mth.floor(c.x);
        int cellZ = Mth.floor(c.z);

        int axis = -1;
        float best = MIN_WALL_COMPONENT;
        if (Math.abs(fx) > best) {
            int ahead = Mth.floor(c.x + Math.signum(fx) * reach);
            if (ahead != cellX && lat.isSolid(level, ahead, row, cellZ)) {
                axis = 0;
                best = Math.abs(fx);
            }
        }
        if (Math.abs(fz) > best) {
            int ahead = Mth.floor(c.z + Math.signum(fz) * reach);
            if (ahead != cellZ && lat.isSolid(level, cellX, row, ahead)) {
                axis = 2;
            }
        }
        if (axis < 0) {
            return false;
        }

        int dir = (axis == 0 ? fx : fz) > 0f ? 1 : -1;
        int wallX = axis == 0 ? cellX + dir : cellX;
        int wallZ = axis == 2 ? cellZ + dir : cellZ;
        if (!lat.isClimbable(level, climb, wallX, row, wallZ)) {
            return false;
        }
        if (c.rng.nextFloat() >= chance) {
            c.climbCooldown = COOLDOWN_TICKS;
            return false;
        }

        // El borde de la celda actual hacia la pared pasa a ser el plano de contacto; el centro conserva su altura.
        int cell = axis == 0 ? cellX : cellZ;
        pos[0] = c.x;
        pos[1] = c.y + c.species.anatomy().stanceHeight() * c.size;
        pos[2] = c.z;
        pos[axis] = dir > 0 ? cell + 1 : cell;
        int other = axis == 0 ? 2 : 0;
        newFwd[0] = 0f;
        newFwd[1] = Math.abs(axis == 0 ? fx : fz);
        newFwd[2] = 0f;
        newFwd[other] = axis == 0 ? fz : fx;
        normalize(newFwd);
        c.climbLimitY = c.y + climb.maxHeight();
        reorient(c, Surfaces.normalFor(axis, -dir), pos, newFwd);
        return true;
    }

    // ------------------------------------------------------------------ sobre una superficie

    static void moveOnSurface(Creature c, Level level, Lattice lat) {
        SpeciesDef.Climb climb = c.species.climb();
        int na = Surfaces.axisOf(c.normal);
        int ns = Surfaces.signOf(c.normal);
        int plane = (int) Math.round(coord(c, na));
        int airN = ns > 0 ? plane : plane - 1;
        int supN = ns > 0 ? plane - 1 : plane;

        locate(c, na, airN);
        next[0] = air[0];
        next[1] = air[1];
        next[2] = air[2];
        next[na] = supN;
        // Si el apoyo desaparecio (bloque roto) o algo ocupo la celda, se suelta y cae.
        if (!lat.isClimbable(level, climb, next[0], next[1], next[2]) || !lat.isFree(level, air[0], air[1], air[2])) {
            detach(c);
            return;
        }
        if (c.speed <= 0f) {
            return;
        }

        Surfaces.forward(c.normal, c.heading, fwd);
        for (int axis = 0; axis < 3; axis++) {
            if (axis == na) {
                continue;
            }
            double d = fwd[axis] * c.speed;
            if (Math.abs(d) < 1e-6) {
                continue;
            }
            if (!stepAxis(c, level, lat, climb, axis, d, na, ns, supN)) {
                return;
            }
            locate(c, na, airN);
        }
    }

    /** Avanza sobre un eje del plano. Devuelve false si hubo transicion o choque (se corta el tick). */
    private static boolean stepAxis(Creature c, Level level, Lattice lat, SpeciesDef.Climb climb,
                                    int axis, double d, int na, int ns, int supN) {
        int dir = d > 0 ? 1 : -1;
        double dist = Math.abs(d);
        double p = coord(c, axis);
        int cell = Mth.floor(p);
        double toEdge = dir > 0 ? cell + 1 - p : p - cell;
        double size = c.size;

        // En una pared no sube mas de lo que dice la especie: da la vuelta y baja.
        if (axis == 1 && dir > 0 && na != 1 && p >= c.climbLimitY) {
            descend(c);
            return false;
        }

        next[0] = air[0];
        next[1] = air[1];
        next[2] = air[2];
        next[axis] = cell + dir;
        if (lat.isSolid(level, next[0], next[1], next[2])) {
            if (toEdge <= CONCAVE_TRIGGER * size) {
                int newNormal = Surfaces.normalFor(axis, -dir);
                if (lat.isClimbable(level, climb, next[0], next[1], next[2]) && allowed(climb, newNormal)) {
                    concave(c, axis, dir, na, ns);
                    return false;
                }
                double room = toEdge - BLOCK_MARGIN * size;
                if (room <= 0.0) {
                    SpiderBrain.blocked(c);
                    return false;
                }
                dist = Math.min(dist, room);
            }
        } else if (toEdge <= dist + EDGE_TRIGGER * size) {
            if (!lat.isFree(level, next[0], next[1], next[2])) {
                SpiderBrain.blocked(c);
                return false;
            }
            next[na] = supN;
            if (!lat.isClimbable(level, climb, next[0], next[1], next[2])) {
                int newNormal = Surfaces.normalFor(axis, dir);
                if (!lat.isSolid(level, next[0], next[1], next[2]) && allowed(climb, newNormal)) {
                    convex(c, axis, dir, na, ns);
                } else {
                    SpiderBrain.blocked(c);
                }
                return false;
            }
        }
        setCoord(c, axis, p + dir * dist);
        return true;
    }

    private static boolean allowed(SpeciesDef.Climb climb, int newNormal) {
        return newNormal != Surfaces.DOWN || climb.ceiling();
    }

    /** Suelo a pared, pared a techo o pared a suelo: la cara del obstaculo pasa a ser el plano de contacto. */
    private static void concave(Creature c, int axis, int dir, int na, int ns) {
        int cell = Mth.floor(coord(c, axis));
        pos[0] = c.x;
        pos[1] = c.y;
        pos[2] = c.z;
        pos[axis] = dir > 0 ? cell + 1 : cell;
        // El centro conserva su posicion sobre el eje de la normal vieja.
        pos[na] += ns * c.species.anatomy().stanceHeight() * c.size;

        Surfaces.forward(c.normal, c.heading, fwd);
        int other = 3 - na - axis;
        newFwd[0] = 0f;
        newFwd[1] = 0f;
        newFwd[2] = 0f;
        newFwd[na] = ns * Math.abs(fwd[axis]);
        newFwd[other] = fwd[other];
        normalize(newFwd);
        reorient(c, Surfaces.normalFor(axis, -dir), pos, newFwd);
    }

    /** El borde de una pared hacia la cima (o dar la vuelta a un pilar): pasa a la cara lateral del bloque de apoyo. */
    private static void convex(Creature c, int axis, int dir, int na, int ns) {
        int cell = Mth.floor(coord(c, axis));
        pos[0] = c.x;
        pos[1] = c.y;
        pos[2] = c.z;
        pos[axis] = dir > 0 ? cell + 1 : cell;
        pos[na] -= ns * CONVEX_INSET * c.size;

        Surfaces.forward(c.normal, c.heading, fwd);
        int other = 3 - na - axis;
        newFwd[0] = 0f;
        newFwd[1] = 0f;
        newFwd[2] = 0f;
        newFwd[na] = -ns * Math.abs(fwd[axis]);
        newFwd[other] = fwd[other];
        normalize(newFwd);
        reorient(c, Surfaces.normalFor(axis, dir), pos, newFwd);
    }

    /** Sin apoyo: vuelve a "suelo" desde el centro del cuerpo y deja que la caida normal haga el resto. */
    static void detach(Creature c) {
        int na = Surfaces.axisOf(c.normal);
        int ns = Surfaces.signOf(c.normal);
        pos[0] = c.x;
        pos[1] = c.y;
        pos[2] = c.z;
        pos[na] += ns * c.species.anatomy().stanceHeight() * c.size;
        Surfaces.forward(c.normal, c.heading, fwd);
        newFwd[0] = fwd[0];
        newFwd[1] = 0f;
        newFwd[2] = fwd[2];
        if (newFwd[0] * newFwd[0] + newFwd[2] * newFwd[2] < 1e-4f) {
            newFwd[0] = 1f;
            newFwd[2] = 0f;
        }
        normalize(newFwd);
        reorient(c, Surfaces.UP, pos, newFwd);
        c.climbCooldown = COOLDOWN_TICKS;
    }

    private static void descend(Creature c) {
        c.goalHeading = -Angles.PI / 2f + (c.rng.nextFloat() - 0.5f) * DESCEND_SPREAD;
        c.speed = 0f;
        c.burstTicks = 0;
        c.pauseTicks = DESCEND_PAUSE_TICKS;
    }

    /**
     * Cambia de plano. El estado logico salta; el cuerpo que se dibuja se queda donde estaba y lo alcanza de a poco
     * (offset visual y marco suavizado), asi la esquina se ve como un giro y no como un salto.
     */
    static void reorient(Creature c, int newNormal, double[] p, float[] forward) {
        c.offsetX += c.x - p[0];
        c.offsetY += c.y - p[1];
        c.offsetZ += c.z - p[2];
        c.normal = newNormal;
        c.x = p[0];
        c.y = p[1];
        c.z = p[2];
        c.heading = Surfaces.headingFor(newNormal, forward[0], forward[1], forward[2]);
        c.goalHeading = c.heading;
        c.prevHeading = c.heading;
        c.transitionTicks = TRANSITION_TICKS;
        c.fallSpeed = 0f;
        c.fallTicks = 0;
    }

    // ------------------------------------------------------------------ patas

    /**
     * Donde puede apoyar un pie sobre la superficie actual. Orden: el plano actual; si el destino cae dentro de un
     * bloque, la cara de ese bloque que mira al cuerpo (esquina concava). Si no sirve ninguno devuelve false y
     * quien llama acerca el destino al cuerpo.
     */
    static boolean footOnSurface(Level level, Lattice lat, Creature c, double tx, double ty, double tz, double[] out) {
        SpeciesDef.Climb climb = c.species.climb();
        int na = Surfaces.axisOf(c.normal);
        int ns = Surfaces.signOf(c.normal);
        int plane = (int) Math.round(coord(c, na));
        int airN = ns > 0 ? plane : plane - 1;
        int supN = ns > 0 ? plane - 1 : plane;

        foot[0] = tx;
        foot[1] = ty;
        foot[2] = tz;
        foot[na] = plane;
        air[0] = Mth.floor(foot[0]);
        air[1] = Mth.floor(foot[1]);
        air[2] = Mth.floor(foot[2]);
        air[na] = airN;

        if (lat.isSolid(level, air[0], air[1], air[2])) {
            if (!lat.isClimbable(level, climb, air[0], air[1], air[2])) {
                return false;
            }
            int pick = -1;
            double far = 0.0;
            for (int axis = 0; axis < 3; axis++) {
                if (axis == na) {
                    continue;
                }
                double gap = Math.abs(foot[axis] - coord(c, axis));
                if (air[axis] != Mth.floor(coord(c, axis)) && gap > far) {
                    far = gap;
                    pick = axis;
                }
            }
            if (pick < 0) {
                return false;
            }
            // La cara del bloque que queda del lado del cuerpo.
            foot[pick] = air[pick] > Mth.floor(coord(c, pick)) ? air[pick] : air[pick] + 1;
        } else {
            next[0] = air[0];
            next[1] = air[1];
            next[2] = air[2];
            next[na] = supN;
            if (!lat.isFree(level, air[0], air[1], air[2])
                    || !lat.isClimbable(level, climb, next[0], next[1], next[2])) {
                return false;
            }
        }
        out[0] = foot[0];
        out[1] = foot[1];
        out[2] = foot[2];
        return true;
    }

    // ------------------------------------------------------------------ auxiliares

    private static void locate(Creature c, int na, int airN) {
        air[0] = Mth.floor(c.x);
        air[1] = Mth.floor(c.y);
        air[2] = Mth.floor(c.z);
        air[na] = airN;
    }

    private static double coord(Creature c, int axis) {
        return axis == 0 ? c.x : axis == 1 ? c.y : c.z;
    }

    private static void setCoord(Creature c, int axis, double value) {
        if (axis == 0) {
            c.x = value;
        } else if (axis == 1) {
            c.y = value;
        } else {
            c.z = value;
        }
    }

    private static void normalize(float[] v) {
        float len = Mth.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (len < 1e-6f) {
            v[1] = 1f;
            return;
        }
        v[0] /= len;
        v[1] /= len;
        v[2] /= len;
    }
}
