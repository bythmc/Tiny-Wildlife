package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.client.FlySounds;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * Dinamica del vuelo de la mosca: rumbo erratico con giros bruscos, velocidad que persigue al objetivo con aceleracion alta,
 * altura propia sobre la superficie de abajo y choque con los bloques por consulta de celdas (Lattice), sin pathfinding.
 * El rumbo (Creature.heading) es el de la intencion: el cuerpo lo sigue con el suavizado del marco.
 */
final class FlyFlight {
    /** Choques: velocidad minima para que suene, volumen por velocidad de impacto y enfriamiento por mosca (ticks). */
    private static final float HIT_MIN_SPEED = 0.01f;
    private static final float HIT_VOLUME_PER_SPEED = 6f;
    private static final int HIT_COOLDOWN_TICKS = 8;
    /** Cuanto se acerca la velocidad a la deseada por tick: alto, para que un giro sea brusco y no una curva. */
    private static final float ACCEL = 0.5f;
    private static final float SHARP_TURN_MIN = 50f * Mth.DEG_TO_RAD;
    private static final float SHARP_TURN_MAX = 150f * Mth.DEG_TO_RAD;
    private static final float SMALL_TURN_MIN = 10f * Mth.DEG_TO_RAD;
    private static final float SMALL_TURN_MAX = 30f * Mth.DEG_TO_RAD;
    private static final float SMALL_TURN_SHARE = 0.25f;
    private static final float SPEED_MIN_SHARE = 0.55f;
    private static final float SPEED_MAX_SHARE = 1.3f;
    private static final float CLIMB_INTENT = 0.04f;
    /** Correccion de altura: bloques por tick por bloque de error, con tope. */
    private static final float ALTITUDE_GAIN = 0.12f;
    private static final float ALTITUDE_MAX_RATE = 0.06f;
    private static final float ALTITUDE_WOBBLE = 0.3f;
    private static final int GROUND_CHECK_INTERVAL = 4;
    private static final double GROUND_SEARCH_DEPTH = 10.0;

    /** Distancia a un bloque (en bloques) a partir de la cual empieza a empujar. */
    private static final float REPEL_MARGIN = 0.3f;
    private static final float REPEL_ACCEL = 0.05f;
    private static final float BOUNCE = 0.5f;
    private static final float ORBIT_GAIN = 0.35f;
    private static final float ORBIT_SPEED_SHARE = 0.9f;
    private static final float ORBIT_RADIUS_WOBBLE = 0.25f;
    private static final float ORBIT_SPIN_WOBBLE = 0.5f;
    private static final float ORBIT_BASE_SPIN = 0.18f;
    private static final float HORIZONTAL_EPSILON = 0.01f;
    /** Si el centro queda dentro de un bloque, sube a este paso por tick; pasados estos ticks, se descarta. */
    private static final float UNSTICK_RISE = 0.25f;
    private static final int STUCK_LIMIT = 40;

    private FlyFlight() {
    }

    /** Actualiza cada tanto la Y de la superficie de abajo. */
    static void updateGround(Creature c, FlyState s, Level level, GroundProbe probe) {
        if (s.groundTicks-- > 0) {
            return;
        }
        s.groundTicks = GROUND_CHECK_INTERVAL;
        double top = probe.surfaceY(level, c.x, c.z, c.y, c.y - GROUND_SEARCH_DEPTH);
        // Sin suelo cerca (vacio, o muy abajo): se queda a la altura donde esta.
        s.groundY = Double.isNaN(top) ? c.y - altitude(c, s) : top;
    }

    /** Altura (bloques sobre la superficie de abajo) que busca este individuo. */
    private static float altitude(Creature c, FlyState s) {
        SpeciesDef.Flight flight = c.species.flyer().flight();
        return Mth.lerp(s.altitudePref, flight.altitudeMin(), flight.altitudeMax());
    }

    /** Vuelo erratico: cada tantos ticks, rumbo, velocidad y tendencia vertical nuevos. */
    static void steer(Creature c, FlyState s, float cruiseSpeed) {
        SpeciesDef.Flight flight = c.species.flyer().flight();
        RandomSource rng = c.rng;
        if (--s.turnTicks <= 0) {
            s.turnTicks = flight.turnMin() + rng.nextInt(flight.turnMax() - flight.turnMin() + 1);
            float turn = rng.nextFloat() < SMALL_TURN_SHARE
                    ? Mth.lerp(rng.nextFloat(), SMALL_TURN_MIN, SMALL_TURN_MAX)
                    : Mth.lerp(rng.nextFloat(), SHARP_TURN_MIN, SHARP_TURN_MAX);
            c.heading = Angles.wrap(c.heading + (rng.nextBoolean() ? turn : -turn));
            s.targetSpeed = cruiseSpeed * Mth.lerp(rng.nextFloat(), SPEED_MIN_SHARE, SPEED_MAX_SHARE);
            s.climbIntent = Mth.lerp(rng.nextFloat(), -CLIMB_INTENT, CLIMB_INTENT);
        }
        pursue(c, s, Mth.cos(c.heading) * s.targetSpeed, climbRate(c, s, 0f), Mth.sin(c.heading) * s.targetSpeed);
    }

    /** Huida: rumbo cada pocos ticks alrededor de la direccion opuesta al peligro. */
    static void flee(Creature c, FlyState s, float fleeSpeed, float awayHeading, float spread, int turnMin, int turnMax) {
        RandomSource rng = c.rng;
        if (--s.turnTicks <= 0) {
            s.turnTicks = turnMin + rng.nextInt(turnMax - turnMin + 1);
            c.heading = Angles.wrap(awayHeading + (rng.nextFloat() - 0.5f) * 2f * spread);
            s.climbIntent = Mth.lerp(rng.nextFloat(), 0f, CLIMB_INTENT);
        }
        pursue(c, s, Mth.cos(c.heading) * fleeSpeed, climbRate(c, s, 0.5f), Mth.sin(c.heading) * fleeSpeed);
    }

    /** Orbita irregular: el punto objetivo gira con velocidad y radio que varian con ruido. */
    static void orbit(Creature c, FlyState s, float cruiseSpeed) {
        float wobble = Noise.smooth(c.noiseSeed + 7L, c.age * 0.07f);
        s.orbitAngle = Angles.wrap(s.orbitAngle + s.orbitSpin * (1f + ORBIT_SPIN_WOBBLE * wobble));
        float radius = s.orbitRadius * (1f + ORBIT_RADIUS_WOBBLE * Noise.smooth(c.noiseSeed + 11L, c.age * 0.05f));
        double tx = s.orbitX + Mth.cos(s.orbitAngle) * radius;
        double tz = s.orbitZ + Mth.sin(s.orbitAngle) * radius;
        double ty = s.orbitY + 0.25 * Noise.smooth(c.noiseSeed + 13L, c.age * 0.04f);
        float limit = cruiseSpeed * ORBIT_SPEED_SHARE;
        float wantX = Mth.clamp((float) (tx - c.x) * ORBIT_GAIN, -limit, limit);
        float wantY = Mth.clamp((float) (ty - c.y) * ORBIT_GAIN, -limit, limit);
        float wantZ = Mth.clamp((float) (tz - c.z) * ORBIT_GAIN, -limit, limit);
        pursue(c, s, wantX, wantY, wantZ);
        faceVelocity(c, s);
    }

    /** Arma una orbita alrededor de un punto cercano, con giro a un lado o al otro. */
    static void startOrbit(Creature c, FlyState s) {
        SpeciesDef.Flight flight = c.species.flyer().flight();
        RandomSource rng = c.rng;
        s.orbitRadius = Mth.lerp(rng.nextFloat(), flight.orbitRadiusMin(), flight.orbitRadiusMax());
        s.orbitAngle = rng.nextFloat() * Angles.TAU;
        s.orbitSpin = ORBIT_BASE_SPIN * Mth.lerp(rng.nextFloat(), 0.7f, 1.3f) * (rng.nextBoolean() ? 1f : -1f);
        // El centro queda a un radio de donde esta, en una direccion al azar: arranca en el borde del circulo.
        float away = rng.nextFloat() * Angles.TAU;
        s.orbitX = c.x - Mth.cos(away) * s.orbitRadius;
        s.orbitZ = c.z - Mth.sin(away) * s.orbitRadius;
        s.orbitY = c.y;
        s.orbitAngle = away;
    }

    /** Hacia (wantX, wantY, wantZ), por tick, con la aceleracion de siempre. */
    static void pursue(Creature c, FlyState s, float wantX, float wantY, float wantZ) {
        s.velocity[0] += (wantX - s.velocity[0]) * ACCEL;
        s.velocity[1] += (wantY - s.velocity[1]) * ACCEL;
        s.velocity[2] += (wantZ - s.velocity[2]) * ACCEL;
    }

    /** Velocidad vertical deseada: la tendencia del momento mas la correccion hacia la altura propia (extra: bloques de mas). */
    private static float climbRate(Creature c, FlyState s, float extraHeight) {
        float wobble = Noise.smooth(c.noiseSeed + 17L, c.age * 0.03f) * ALTITUDE_WOBBLE;
        double targetY = s.groundY + altitude(c, s) + wobble + extraHeight;
        float correction = Mth.clamp((float) (targetY - c.y) * ALTITUDE_GAIN, -ALTITUDE_MAX_RATE, ALTITUDE_MAX_RATE);
        return s.climbIntent + correction;
    }

    /** El rumbo sigue a la velocidad horizontal (en la orbita no hay un rumbo elegido). */
    static void faceVelocity(Creature c, FlyState s) {
        if (s.velocity[0] * s.velocity[0] + s.velocity[2] * s.velocity[2] > HORIZONTAL_EPSILON * HORIZONTAL_EPSILON) {
            c.heading = Surfaces.headingFor(Surfaces.UP, s.velocity[0], 0f, s.velocity[2]);
        }
    }

    /**
     * Mueve el centro del cuerpo con la velocidad actual. repel: empuje suave lejos de los bloques cercanos (en el
     * aterrizaje se apaga: la superficie elegida esta a unos milimetros). El choque va eje por eje: si la celda
     * siguiente no esta libre, ese componente rebota y, si es horizontal, el rumbo se refleja.
     */
    static void move(Creature c, FlyState s, Level level, Lattice lattice, boolean repel) {
        int cellX = Mth.floor(c.x);
        int cellY = Mth.floor(c.y);
        int cellZ = Mth.floor(c.z);
        if (!lattice.isFree(level, cellX, cellY, cellZ)) {
            // Adentro de un bloque (lo pusieron encima o salio mal el despegue): sube hasta salir; si no sale, se descarta.
            c.y += UNSTICK_RISE;
            if (++s.stuckTicks > STUCK_LIMIT) {
                c.removed = true;
            }
            return;
        }
        s.stuckTicks = 0;

        if (repel) {
            repel(s, level, lattice, c.x, 0, cellX, cellY, cellZ);
            repel(s, level, lattice, c.y, 1, cellX, cellY, cellZ);
            repel(s, level, lattice, c.z, 2, cellX, cellY, cellZ);
        }

        double nx = c.x + s.velocity[0];
        if (lattice.isFree(level, Mth.floor(nx), cellY, cellZ)) {
            c.x = nx;
        } else {
            bump(c, s, repel, s.velocity[0]);
            s.velocity[0] = -s.velocity[0] * BOUNCE;
            c.heading = Angles.wrap(Angles.PI - c.heading);
            s.turnTicks = Math.max(s.turnTicks, 2);
        }
        int movedX = Mth.floor(c.x);

        double ny = c.y + s.velocity[1];
        if (lattice.isFree(level, movedX, Mth.floor(ny), cellZ)) {
            c.y = ny;
        } else {
            bump(c, s, repel, s.velocity[1]);
            s.velocity[1] = -s.velocity[1] * BOUNCE;
        }
        int movedY = Mth.floor(c.y);

        double nz = c.z + s.velocity[2];
        if (lattice.isFree(level, movedX, movedY, Mth.floor(nz))) {
            c.z = nz;
        } else {
            bump(c, s, repel, s.velocity[2]);
            s.velocity[2] = -s.velocity[2] * BOUNCE;
            c.heading = Angles.wrap(-c.heading);
            s.turnTicks = Math.max(s.turnTicks, 2);
        }
    }

    /** Choque contra un bloque en vuelo: sonido segun la velocidad del impacto, con enfriamiento por mosca. */
    private static void bump(Creature c, FlyState s, boolean flying, float speed) {
        float impact = Math.abs(speed);
        if (!flying || s.hitCooldown > 0 || impact < HIT_MIN_SPEED) {
            return;
        }
        s.hitCooldown = HIT_COOLDOWN_TICKS;
        FlySounds.play(c, FlySounds.HIT, Mth.clamp(impact * HIT_VOLUME_PER_SPEED, 0.2f, 0.6f), 0.9f + c.rng.nextFloat() * 0.3f);
    }

    /** Empuje suave en un eje: si la posicion esta cerca del borde de su celda y del otro lado hay un bloque, aleja. */
    private static void repel(FlyState s, Level level, Lattice lattice, double position, int axis,
                              int cellX, int cellY, int cellZ) {
        float fraction = (float) (position - Math.floor(position));
        if (fraction < REPEL_MARGIN) {
            boolean blocked = !lattice.isFree(level, cellX - (axis == 0 ? 1 : 0), cellY - (axis == 1 ? 1 : 0),
                    cellZ - (axis == 2 ? 1 : 0));
            if (blocked) {
                s.velocity[axis] += REPEL_ACCEL * (1f - fraction / REPEL_MARGIN);
            }
        } else if (fraction > 1f - REPEL_MARGIN) {
            boolean blocked = !lattice.isFree(level, cellX + (axis == 0 ? 1 : 0), cellY + (axis == 1 ? 1 : 0),
                    cellZ + (axis == 2 ? 1 : 0));
            if (blocked) {
                s.velocity[axis] -= REPEL_ACCEL * (1f - (1f - fraction) / REPEL_MARGIN);
            }
        }
    }
}
