package com.tinywildlife.creature;

import com.tinywildlife.client.FlySounds;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * Cerebro de la mosca. Nerviosa: pasa el tiempo posada y despega en cuanto algo cambia (el jugador se acerca, se le va el
 * apoyo, o porque si). Fases (FlyState.Phase): POSADA, CAMINA, DESPEGA, VUELA, ORBITA, ATERRIZA y HUYE. Sin hambre ni presa propia:
 * solo posarse, caminar y volar. Los tiempos y velocidades salen del JSON de la especie (pace y flyer).
 *
 * Con el jugador: muy alerta. Despega si se acerca a menos de su distancia de huida (agachado, la mitad) o si se acerca mas
 * rapido que su umbral; ignora al jugador quieto y lejano. Huye en vuelo rapido y vuelve a posarse lejos.
 */
final class FlyBrain {
    private static final float PLAYER_BODY_HEIGHT = 0.9f;
    /** Agachado, el jugador asusta a la mitad de distancia. */
    private static final float CROUCH_FACTOR = 0.5f;
    /** El acercamiento solo cuenta dentro de esta cantidad de distancias de huida. */
    private static final float APPROACH_RANGE = 3f;
    private static final float APPROACH_SMOOTHING = 0.5f;
    /** En el aire se asusta a esta fraccion de la distancia de huida: ya esta en vuelo y puede esquivar. */
    private static final float AIRBORNE_FLEE_SHARE = 0.7f;
    /** Cuanto baja la inquietud de noche: el tiempo posada se estira hasta 1 / QUIET_FLOOR veces. */
    private static final float QUIET_FLOOR = 0.25f;
    private static final float SPONTANEOUS_BASE = 0.25f;

    private static final int SUPPORT_CHECK_INTERVAL = 6;
    private static final double SUPPORT_REACH_UP = 0.3;
    private static final double SUPPORT_REACH_DOWN = 0.4;
    private static final double SUPPORT_TOLERANCE = 0.25;
    private static final double SUPPORT_DEPTH = 0.05;
    private static final float FOLLOW_EASE = 0.5f;

    private static final float WALK_START_SHARE = 0.45f;
    private static final float WALK_TURN_MAX = 1.2f;
    private static final float WALK_TURN_EASE = 0.25f;

    private static final float TAKEOFF_PUSH = 0.10f;
    private static final float TAKEOFF_SIDE = 0.05f;
    private static final int TAKEOFF_TICKS = 4;
    private static final float TAKEOFF_DRAG = 0.9f;
    private static final float TAKEOFF_AWAY_SPREAD = 1.0f;
    private static final int FLEE_MIN_TICKS = 15;
    private static final int FLEE_EXTRA_TICKS = 25;
    private static final float FLEE_TURN_SPREAD = 0.9f;
    private static final int FLEE_TURN_MIN = 2;
    private static final int FLEE_TURN_MAX = 5;
    private static final int FLEE_RETRY_TICKS = 20;
    private static final int LAND_RETRY_TICKS = 12;

    private static final float LAND_SNAP = 0.04f;
    private static final float LAND_BRAKING = 0.25f;
    private static final float LAND_MIN_SPEED = 0.012f;
    private static final float LAND_JITTER = 0.15f;
    private static final float LAND_BLEND_DISTANCE = 0.5f;
    private static final int LAND_TIMEOUT = 80;
    private static final int LAND_CHECK_INTERVAL = 6;
    private static final double LAND_SURFACE_DEPTH = 0.05;
    private static final int LANDING_FRAME_EASE_TICKS = 6;

    private static final float BLEND_RATE = 0.35f;
    /** Mientras vuela, el marco del cuerpo se persigue siempre (nunca llega), para que los giros no sean un salto. */
    private static final int FLIGHT_FRAME_EASE_TICKS = 3;

    /** Inclinacion: cabeceo por velocidad hacia adelante (nariz abajo) y por aceleracion; alabeo hacia donde acelera. */
    private static final float PITCH_PER_SPEED = 1.8f;
    private static final float PITCH_PER_ACCEL = 4.0f;
    private static final float ROLL_PER_ACCEL = 5.0f;
    private static final float TILT_MAX = 0.6f;
    private static final float TILT_NOISE = 0.05f;
    private static final float TILT_EASE = 0.35f;
    private static final float LAND_REACH_DISTANCE = 0.6f;
    private static final float TAKEOFF_PUSH_DECAY = 0.6f;
    private static final int TWITCH_MIN = 5;
    private static final int TWITCH_EXTRA = 5;
    private static final int TWITCH_PAUSE_MIN = 40;
    private static final int TWITCH_PAUSE_EXTRA = 160;
    private static final float TWITCH_EASE = 0.5f;

    private static final float HEAD_WANDER = 0.35f;
    private static final float GROOM_HEAD_RANGE = 0.7f;
    private static final float HEAD_EASE = 0.25f;
    private static final int HEAD_RETARGET_MIN = 8;
    private static final int HEAD_RETARGET_EXTRA = 18;
    private static final int GROOM_MIN = 12;
    private static final int GROOM_EXTRA = 20;
    private static final int GROOM_PAUSE_MIN = 40;
    private static final int GROOM_PAUSE_EXTRA = 90;

    private static final int WINDUP_CALM = 3;
    private static final int WINDUP_STARTLED = 1;
    private static final float WINDUP_EASE = 0.6f;
    private static final float GROOM_BLEND_EASE = 0.3f;
    /** Caminata a saltitos: tramos de 3 ticks rapidos y lentos, con la misma velocidad media. */
    private static final float TROT_FAST = 1.8f;
    private static final float TROT_SLOW = 0.1f;
    private static final float ABD_PULSE = 0.05f;
    private static final float ABD_BOB = 0.06f;
    private static final float ABD_EASE = 0.4f;
    private static final float HEAD_PITCH_SHARE = 0.25f;
    private static final int GROOM_SOUND_GAP = 7;

    private FlyBrain() {
    }

    static void start(Creature c) {
        FlyState s = c.flight;
        // La mosca nace en el punto de contacto: el centro del cuerpo queda a su altura de posada sobre la superficie.
        float stance = stance(c);
        c.x += Surfaces.NX[c.normal] * stance;
        c.y += Surfaces.NY[c.normal] * stance;
        c.z += Surfaces.NZ[c.normal] * stance;
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.surfaceBlend = 1f;
        c.prevSurfaceBlend = 1f;
        s.phase = FlyState.Phase.PERCHED;
        // Escalonado para que las recien nacidas no despeguen todas juntas.
        s.ticks = 1 + c.rng.nextInt(perchTicks(c));
        s.groomCooldown = GROOM_PAUSE_MIN + c.rng.nextInt(GROOM_PAUSE_EXTRA);
        s.twitchCooldown = TWITCH_PAUSE_MIN + c.rng.nextInt(TWITCH_PAUSE_EXTRA);
        s.groundY = c.y - stance;
        SpiderBrain.updateFrame(c, true);
        FlyGait.snap(c);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe, Lattice lattice) {
        FlyState s = c.flight;
        c.age++;
        c.activity = activity;
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.prevHeading = c.heading;
        c.prevSurfaceBlend = c.surfaceBlend;
        c.prevOffsetX = c.offsetX;
        c.prevOffsetY = c.offsetY;
        c.prevOffsetZ = c.offsetZ;
        System.arraycopy(s.velocity, 0, s.prevVelocity, 0, 3);
        s.prevTiltPitch = s.tiltPitch;
        s.prevTiltRoll = s.tiltRoll;
        s.prevCrouch = s.crouch;
        s.prevGroomBlend = s.groomBlend;
        s.takeoffPush *= TAKEOFF_PUSH_DECAY;
        if (c.landTicks > 0) {
            c.landTicks--;
        }
        if (s.phase != FlyState.Phase.LANDING) {
            s.landReach = 0f;
        }
        c.speed = 0f;

        // Chunk sin cargar: se espera, sin decidir nada.
        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }

        float dist = trackPlayer(c, s, player);
        switch (s.phase) {
            case PERCHED -> perched(c, s, level, player, dist, probe, lattice);
            case WALKING -> walking(c, s, level, player, dist, probe, lattice);
            case TAKEOFF -> takingOff(c, s, level, player, probe, lattice);
            case FLYING -> flying(c, s, level, player, dist, probe, lattice);
            case ORBITING -> orbiting(c, s, level, player, dist, probe, lattice);
            case LANDING -> landing(c, s, level, player, dist, probe, lattice);
            case FLEEING -> fleeing(c, s, level, player, probe, lattice);
        }
        posture(c, s);
        tilt(c, s);
        flutter(c, s);
        sounds(c, s);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- jugador

    /** Distancia al jugador y su acercamiento suavizado (bloques por tick; positivo = se acerca). */
    private static float trackPlayer(Creature c, FlyState s, PlayerSense player) {
        double dx = player.x - c.x;
        double dy = player.y + PLAYER_BODY_HEIGHT - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (s.lastDist < 0f) {
            s.approach = 0f;
        } else {
            s.approach += ((s.lastDist - dist) - s.approach) * APPROACH_SMOOTHING;
        }
        s.lastDist = dist;
        return dist;
    }

    /** Se asusta si el jugador esta muy cerca o se acerca rapido a una distancia media; quieto y lejos, lo ignora. */
    private static boolean spooked(Creature c, FlyState s, float dist, PlayerSense player) {
        float flee = c.fly.fleeDistance * (player.crouching ? CROUCH_FACTOR : 1f);
        if (dist < flee) {
            return true;
        }
        return dist < flee * APPROACH_RANGE && s.approach > c.fly.fleeApproachSpeed;
    }

    private static boolean spookedInFlight(Creature c, float dist, PlayerSense player) {
        float flee = c.fly.fleeDistance * AIRBORNE_FLEE_SHARE * (player.crouching ? CROUCH_FACTOR : 1f);
        return dist < flee;
    }

    private static float awayHeading(Creature c, PlayerSense player) {
        return (float) Math.atan2(c.z - player.z, c.x - player.x);
    }

    // ---------------------------------------------------------------- fases en superficie

    private static void perched(Creature c, FlyState s, Level level, PlayerSense player, float dist,
                                GroundProbe probe, Lattice lattice) {
        blendTo(c, 1f);
        if (s.windup > 0) {
            // Agachada previa: encoge el cuerpo y abre un poco las alas, y despega.
            FlyGait.tick(c);
            if (--s.windup <= 0) {
                takeoff(c, s, s.windupStartled, player);
            }
            return;
        }
        if (spooked(c, s, dist, player)) {
            liftOff(c, s, true);
            return;
        }
        if (s.supportTicks++ >= SUPPORT_CHECK_INTERVAL) {
            s.supportTicks = 0;
            if (!supported(c, level, probe, lattice, false)) {
                takeoff(c, s, false, player);
                return;
            }
        }
        if (c.rng.nextFloat() < c.fly.takeoffPerTick * (SPONTANEOUS_BASE + c.activity)) {
            liftOff(c, s, false);
            return;
        }
        groom(c, s);
        FlyGait.tick(c);
        if (--s.ticks <= 0) {
            if (c.rng.nextFloat() < WALK_START_SHARE) {
                startWalk(c, s);
            } else {
                liftOff(c, s, false);
            }
        }
    }

    /** Empieza la agachada; el despegue sale cuando se acaba (perched()). */
    private static void liftOff(Creature c, FlyState s, boolean startled) {
        if (s.windup > 0) {
            return;
        }
        s.windup = startled ? WINDUP_STARTLED : WINDUP_CALM;
        s.windupStartled = startled;
        s.twitchTicks = s.windup + 2;
        s.grooming = false;
    }

    private static void groom(Creature c, FlyState s) {
        if (s.grooming) {
            if (--s.groomTicks <= 0) {
                s.grooming = false;
                s.groomCooldown = GROOM_PAUSE_MIN + c.rng.nextInt(GROOM_PAUSE_EXTRA);
            }
        } else if (--s.groomCooldown <= 0) {
            s.grooming = true;
            s.groomMode = c.rng.nextInt(2);
            s.groomTicks = GROOM_MIN + c.rng.nextInt(GROOM_EXTRA);
        }
    }

    private static void startWalk(Creature c, FlyState s) {
        SpeciesDef.Pace pace = c.species.pace();
        s.phase = FlyState.Phase.WALKING;
        s.ticks = pace.burstMin() + c.rng.nextInt(pace.burstMax() - pace.burstMin() + 1);
        s.walkHeading = Angles.wrap(c.heading + (c.rng.nextFloat() - 0.5f) * 2f * WALK_TURN_MAX);
        s.grooming = false;
    }

    private static void walking(Creature c, FlyState s, Level level, PlayerSense player, float dist,
                                GroundProbe probe, Lattice lattice) {
        blendTo(c, 1f);
        if (spooked(c, s, dist, player)) {
            takeoff(c, s, true, player);
            return;
        }
        c.heading = Angles.wrap(c.heading + Angles.wrap(s.walkHeading - c.heading) * WALK_TURN_EASE);
        Surfaces.forward(c.normal, c.heading, c.forward);
        float speed = c.species.pace().prowlSpeed() * (((s.ticks / 3) & 1) == 0 ? TROT_FAST : TROT_SLOW);
        double fromX = c.x;
        double fromY = c.y;
        double fromZ = c.z;
        c.x += c.forward[0] * speed;
        c.y += c.forward[1] * speed;
        c.z += c.forward[2] * speed;
        if (!supported(c, level, probe, lattice, true)) {
            // Se acabo el borde (o hay un bloque delante): no camina mas y se queda donde estaba.
            c.x = fromX;
            c.y = fromY;
            c.z = fromZ;
            endWalk(c, s);
        } else {
            c.speed = speed;
            if (--s.ticks <= 0) {
                endWalk(c, s);
            }
        }
        FlyGait.tick(c);
    }

    private static void endWalk(Creature c, FlyState s) {
        s.phase = FlyState.Phase.PERCHED;
        SpeciesDef.Pace pace = c.species.pace();
        s.ticks = pace.pauseMin() + c.rng.nextInt(pace.pauseMax() - pace.pauseMin() + 1);
    }

    /**
     * Si la superficie sigue sosteniendo a la mosca en su posicion actual. En el suelo se consulta la altura real (alfombras,
     * nieve, losas) y, si follow, el cuerpo la acompana; en una pared o un techo, el bloque detras del punto de contacto tiene que seguir.
     */
    private static boolean supported(Creature c, Level level, GroundProbe probe, Lattice lattice, boolean follow) {
        float stance = stance(c);
        int cellX = Mth.floor(c.x);
        int cellY = Mth.floor(c.y);
        int cellZ = Mth.floor(c.z);
        if (!lattice.isFree(level, cellX, cellY, cellZ)) {
            return false;
        }
        if (c.normal == Surfaces.UP) {
            double top = probe.surfaceY(level, c.x, c.z, c.y + SUPPORT_REACH_UP, c.y - stance - SUPPORT_REACH_DOWN);
            if (Double.isNaN(top) || Math.abs(top + stance - c.y) > SUPPORT_TOLERANCE) {
                return false;
            }
            if (follow) {
                c.y += (top + stance - c.y) * FOLLOW_EASE;
            }
            return true;
        }
        double depth = stance + SUPPORT_DEPTH;
        return !lattice.isFree(level, Mth.floor(c.x - Surfaces.NX[c.normal] * depth),
                Mth.floor(c.y - Surfaces.NY[c.normal] * depth), Mth.floor(c.z - Surfaces.NZ[c.normal] * depth));
    }

    // ---------------------------------------------------------------- despegue y vuelo

    private static void takeoff(Creature c, FlyState s, boolean startled, PlayerSense player) {
        RandomSource rng = c.rng;
        float heading = startled
                ? Angles.wrap(awayHeading(c, player) + (rng.nextFloat() - 0.5f) * 2f * TAKEOFF_AWAY_SPREAD)
                : rng.nextFloat() * Angles.TAU;
        // Salto: empuje lejos de la superficie y un arranque en el rumbo elegido.
        s.velocity[0] = Surfaces.NX[c.normal] * TAKEOFF_PUSH + Mth.cos(heading) * TAKEOFF_SIDE;
        s.velocity[1] = Surfaces.NY[c.normal] * TAKEOFF_PUSH;
        s.velocity[2] = Surfaces.NZ[c.normal] * TAKEOFF_PUSH + Mth.sin(heading) * TAKEOFF_SIDE;
        c.normal = Surfaces.UP;
        c.heading = heading;
        c.transitionTicks = FLIGHT_FRAME_EASE_TICKS;
        s.phase = FlyState.Phase.TAKEOFF;
        s.ticks = TAKEOFF_TICKS;
        s.startled = startled;
        s.grooming = false;
        s.turnTicks = 0;
        s.groundTicks = 0;
        s.takeoffPush = 1f;
        s.windup = 0;
        FlySounds.play(c, FlySounds.TAKEOFF, startled ? 0.5f : 0.3f, 0.9f + c.rng.nextFloat() * 0.25f);
    }

    private static void takingOff(Creature c, FlyState s, Level level, PlayerSense player, GroundProbe probe,
                                  Lattice lattice) {
        blendTo(c, 0f);
        FlyFlight.updateGround(c, s, level, probe);
        FlyFlight.move(c, s, level, lattice, false);
        for (int k = 0; k < 3; k++) {
            s.velocity[k] *= TAKEOFF_DRAG;
        }
        flightFrame(c, s);
        if (--s.ticks <= 0) {
            if (s.startled) {
                startFlee(c, s);
            } else {
                startFlight(c, s);
            }
        }
    }

    private static void startFlight(Creature c, FlyState s) {
        SpeciesDef.Flight flight = c.species.flyer().flight();
        s.phase = FlyState.Phase.FLYING;
        s.ticks = flight.flightMin() + c.rng.nextInt(flight.flightMax() - flight.flightMin() + 1);
        s.turnTicks = 0;
    }

    private static void startFlee(Creature c, FlyState s) {
        s.phase = FlyState.Phase.FLEEING;
        s.ticks = FLEE_MIN_TICKS + c.rng.nextInt(FLEE_EXTRA_TICKS);
        s.turnTicks = 0;
        s.startled = false;
    }

    private static void flying(Creature c, FlyState s, Level level, PlayerSense player, float dist,
                               GroundProbe probe, Lattice lattice) {
        blendTo(c, 0f);
        if (spookedInFlight(c, dist, player)) {
            startFlee(c, s);
            return;
        }
        FlyFlight.updateGround(c, s, level, probe);
        FlyFlight.steer(c, s, c.species.pace().dashSpeed());
        FlyFlight.move(c, s, level, lattice, true);
        flightFrame(c, s);
        if (--s.ticks <= 0) {
            endOfFlight(c, s, level, player, probe, lattice);
        }
    }

    /** Fin de un vuelo: una orbita (con la probabilidad de la especie) o buscar donde posarse. */
    private static void endOfFlight(Creature c, FlyState s, Level level, PlayerSense player, GroundProbe probe,
                                    Lattice lattice) {
        SpeciesDef.Flight flight = c.species.flyer().flight();
        if (c.rng.nextFloat() < flight.orbitChance()) {
            FlyFlight.startOrbit(c, s);
            s.phase = FlyState.Phase.ORBITING;
            s.ticks = flight.orbitMin() + c.rng.nextInt(flight.orbitMax() - flight.orbitMin() + 1);
        } else {
            startLanding(c, s, level, player, probe, lattice, false, LAND_RETRY_TICKS);
        }
    }

    /** Busca un lugar y empieza a bajar; si no ve ninguno, sigue en vuelo y reintenta en retryTicks. */
    private static void startLanding(Creature c, FlyState s, Level level, PlayerSense player, GroundProbe probe,
                                     Lattice lattice, boolean far, int retryTicks) {
        if (FlyLanding.choose(c, s, level, player, lattice, probe, far)) {
            s.phase = FlyState.Phase.LANDING;
            s.ticks = 0;
        } else if (far) {
            s.phase = FlyState.Phase.FLEEING;
            s.ticks = retryTicks;
        } else {
            s.phase = FlyState.Phase.FLYING;
            s.ticks = retryTicks;
        }
    }

    private static void orbiting(Creature c, FlyState s, Level level, PlayerSense player, float dist,
                                 GroundProbe probe, Lattice lattice) {
        blendTo(c, 0f);
        if (spookedInFlight(c, dist, player)) {
            startFlee(c, s);
            return;
        }
        FlyFlight.updateGround(c, s, level, probe);
        FlyFlight.orbit(c, s, c.species.pace().dashSpeed());
        FlyFlight.move(c, s, level, lattice, true);
        flightFrame(c, s);
        if (--s.ticks <= 0) {
            startLanding(c, s, level, player, probe, lattice, false, LAND_RETRY_TICKS);
        }
    }

    private static void fleeing(Creature c, FlyState s, Level level, PlayerSense player, GroundProbe probe,
                                Lattice lattice) {
        blendTo(c, 0f);
        FlyFlight.updateGround(c, s, level, probe);
        FlyFlight.flee(c, s, c.species.pace().fleeSpeed(), awayHeading(c, player), FLEE_TURN_SPREAD,
                FLEE_TURN_MIN, FLEE_TURN_MAX);
        FlyFlight.move(c, s, level, lattice, true);
        flightFrame(c, s);
        if (--s.ticks <= 0) {
            // Vuelve a posarse lejos del jugador; si no ve ningun lugar lejos, sigue huyendo un rato.
            startLanding(c, s, level, player, probe, lattice, true, FLEE_RETRY_TICKS);
        }
    }

    // ---------------------------------------------------------------- aterrizaje

    private static void landing(Creature c, FlyState s, Level level, PlayerSense player, float dist,
                                GroundProbe probe, Lattice lattice) {
        if (spookedInFlight(c, dist, player)) {
            startFlee(c, s);
            return;
        }
        float stance = stance(c);
        double targetX = s.landX + Surfaces.NX[s.landNormal] * stance;
        double targetY = s.landY + Surfaces.NY[s.landNormal] * stance;
        double targetZ = s.landZ + Surfaces.NZ[s.landNormal] * stance;

        if (s.ticks++ > LAND_TIMEOUT || (s.ticks % LAND_CHECK_INTERVAL == 0 && !targetStillThere(s, level, lattice))) {
            // Se cambio el bloque, o no llega: vuelve a volar y busca otro lugar.
            s.hasTarget = false;
            s.phase = FlyState.Phase.FLYING;
            s.ticks = LAND_RETRY_TICKS;
            s.turnTicks = 0;
            return;
        }

        double dx = targetX - c.x;
        double dy = targetY - c.y;
        double dz = targetZ - c.z;
        float remaining = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (remaining < LAND_SNAP) {
            land(c, s, targetX, targetY, targetZ);
            return;
        }
        // Frena al acercarse; un temblor chico para que no baje en linea recta.
        float cruise = c.species.pace().dashSpeed();
        float speed = Mth.clamp(remaining * LAND_BRAKING, LAND_MIN_SPEED, cruise);
        float jitter = LAND_JITTER * cruise;
        FlyFlight.pursue(c, s,
                (float) (dx / remaining) * speed + (c.rng.nextFloat() - 0.5f) * jitter,
                (float) (dy / remaining) * speed + (c.rng.nextFloat() - 0.5f) * jitter,
                (float) (dz / remaining) * speed + (c.rng.nextFloat() - 0.5f) * jitter);
        FlyFlight.move(c, s, level, lattice, false);
        FlyFlight.faceVelocity(c, s);
        blendTo(c, Mth.clamp(1f - remaining / LAND_BLEND_DISTANCE, 0f, 1f));
        s.landReach = Mth.clamp(1f - remaining / LAND_REACH_DISTANCE, 0f, 1f);
        flightFrame(c, s);
    }

    /** La cara elegida sigue siendo de un bloque (el bloque detras del punto de contacto no se volvio aire). */
    private static boolean targetStillThere(FlyState s, Level level, Lattice lattice) {
        return !lattice.isFree(level,
                Mth.floor(s.landX - Surfaces.NX[s.landNormal] * LAND_SURFACE_DEPTH),
                Mth.floor(s.landY - Surfaces.NY[s.landNormal] * LAND_SURFACE_DEPTH),
                Mth.floor(s.landZ - Surfaces.NZ[s.landNormal] * LAND_SURFACE_DEPTH));
    }

    private static void land(Creature c, FlyState s, double x, double y, double z) {
        float fx = s.velocity[0];
        float fy = s.velocity[1];
        float fz = s.velocity[2];
        c.x = x;
        c.y = y;
        c.z = z;
        c.normal = s.landNormal;
        // Rumbo: hacia donde venia, proyectado en el plano de la superficie; si venia casi derecha, uno al azar.
        float tangentSq = fx * fx + fy * fy + fz * fz
                - Mth.square(fx * Surfaces.NX[c.normal] + fy * Surfaces.NY[c.normal] + fz * Surfaces.NZ[c.normal]);
        c.heading = tangentSq > 1e-6f ? Surfaces.headingFor(c.normal, fx, fy, fz) : c.rng.nextFloat() * Angles.TAU;
        s.velocity[0] = 0f;
        s.velocity[1] = 0f;
        s.velocity[2] = 0f;
        s.phase = FlyState.Phase.PERCHED;
        s.ticks = perchTicks(c);
        s.hasTarget = false;
        s.startled = false;
        s.supportTicks = 0;
        c.surfaceBlend = 1f;
        c.transitionTicks = LANDING_FRAME_EASE_TICKS;
        c.landTicks = Creature.LAND_SQUASH_TICKS;
        // Las alas siguen abiertas unos ticks antes de plegarse.
        s.twitchTicks = 4;
        FlySounds.play(c, FlySounds.LAND, 0.25f, 0.9f + c.rng.nextFloat() * 0.3f);
        Surfaces.forward(c.normal, c.heading, c.forward);
        FlyGait.snap(c);
    }

    // ---------------------------------------------------------------- comun

    /** Mientras vuela, el marco se persigue siempre y el rumbo marca hacia donde mira. */
    private static void flightFrame(Creature c, FlyState s) {
        c.speed = Mth.sqrt(s.velocity[0] * s.velocity[0] + s.velocity[2] * s.velocity[2]);
        c.transitionTicks = FLIGHT_FRAME_EASE_TICKS;
    }

    private static void blendTo(Creature c, float target) {
        c.surfaceBlend += (target - c.surfaceBlend) * BLEND_RATE;
        if (Math.abs(target - c.surfaceBlend) < 0.01f) {
            c.surfaceBlend = target;
        }
    }

    private static float stance(Creature c) {
        return c.species.anatomy().stanceHeight() * c.size;
    }

    private static int perchTicks(Creature c) {
        SpeciesDef.Pace pace = c.species.pace();
        float base = pace.stalkMin() + c.rng.nextInt(pace.stalkMax() - pace.stalkMin() + 1);
        return Math.max(1, Math.round(base / (QUIET_FLOOR + (1f - QUIET_FLOOR) * c.activity)));
    }

    /**
     * Inclinacion del cuerpo en vuelo, en su marco (adelante, derecha): nariz abajo cuanto mas rapido va hacia adelante y cuando
     * acelera, nariz arriba al frenar; se ladea hacia donde acelera. Con un poco de ruido; posada, nada.
     */
    private static void tilt(Creature c, FlyState s) {
        float forwardX = Mth.cos(c.heading);
        float forwardZ = Mth.sin(c.heading);
        // derecha = adelante x arriba, con el arriba del mundo
        float rightX = -forwardZ;
        float rightZ = forwardX;
        float accelX = s.velocity[0] - s.prevVelocity[0];
        float accelZ = s.velocity[2] - s.prevVelocity[2];
        float speedForward = s.velocity[0] * forwardX + s.velocity[2] * forwardZ;
        float accelForward = accelX * forwardX + accelZ * forwardZ;
        float accelRight = accelX * rightX + accelZ * rightZ;
        float airborne = 1f - c.surfaceBlend;
        float time = c.age * 0.2f;
        float pitchTarget = (-PITCH_PER_SPEED * speedForward - PITCH_PER_ACCEL * accelForward
                + TILT_NOISE * Noise.smooth(c.noiseSeed + 37L, time)) * airborne;
        float rollTarget = (ROLL_PER_ACCEL * accelRight + TILT_NOISE * Noise.smooth(c.noiseSeed + 41L, time)) * airborne;
        s.tiltPitch += (Mth.clamp(pitchTarget, -TILT_MAX, TILT_MAX) - s.tiltPitch) * TILT_EASE;
        s.tiltRoll += (Mth.clamp(rollTarget, -TILT_MAX, TILT_MAX) - s.tiltRoll) * TILT_EASE;
    }

    /** Aleteo corto estando posada: de vez en cuando abre un poco las alas unos ticks. */
    private static void flutter(Creature c, FlyState s) {
        if (s.phase != FlyState.Phase.PERCHED) {
            s.twitchTicks = 0;
        } else if (s.twitchTicks > 0) {
            s.twitchTicks--;
        } else if (--s.twitchCooldown <= 0) {
            s.twitchTicks = TWITCH_MIN + c.rng.nextInt(TWITCH_EXTRA);
            s.twitchCooldown = TWITCH_PAUSE_MIN + c.rng.nextInt(TWITCH_PAUSE_EXTRA);
            FlySounds.play(c, FlySounds.TWITCH, 0.2f, 0.9f + c.rng.nextFloat() * 0.3f);
        }
        s.twitch += ((s.twitchTicks > 0 ? 1f : 0f) - s.twitch) * TWITCH_EASE;
        s.crouch += ((s.windup > 0 ? 1f : 0f) - s.crouch) * WINDUP_EASE;
        boolean rubbing = s.grooming && s.phase == FlyState.Phase.PERCHED;
        s.groomBlend += ((rubbing ? 1f : 0f) - s.groomBlend) * GROOM_BLEND_EASE;
        if (s.groomBlend < 0.01f) {
            s.groomBlend = 0f;
        }
    }

    /** Cabeza: gira un poco al azar posada (mas con el aseo); en vuelo mira al frente. */
    private static void posture(Creature c, FlyState s) {
        c.prevHeadYaw = c.headYaw;
        c.prevHeadPitch = c.headPitch;
        c.prevAbdomenYaw = c.abdomenYaw;
        c.prevAbdomenPitch = c.abdomenPitch;
        float yawTarget = 0f;
        if (s.phase == FlyState.Phase.PERCHED || s.phase == FlyState.Phase.WALKING) {
            if (--s.headTicks <= 0) {
                s.headTicks = HEAD_RETARGET_MIN + c.rng.nextInt(HEAD_RETARGET_EXTRA);
                s.headTarget = (c.rng.nextFloat() - 0.5f) * 2f * (s.grooming ? GROOM_HEAD_RANGE : HEAD_WANDER);
            }
            yawTarget = s.headTarget;
        }
        c.headYaw += (yawTarget - c.headYaw) * HEAD_EASE;
        c.headPitch += (yawTarget * HEAD_PITCH_SHARE - c.headPitch) * HEAD_EASE;
        // Abdomen: pulso al respirar posada, y vaiven al caminar; en vuelo, quieto.
        float abdomenTarget = 0f;
        if (s.phase == FlyState.Phase.PERCHED) {
            abdomenTarget = ABD_PULSE * Mth.sin(c.age * 0.4f);
        } else if (s.phase == FlyState.Phase.WALKING) {
            abdomenTarget = ABD_BOB * Mth.sin(c.age * 1.3f);
        }
        c.abdomenPitch += (abdomenTarget - c.abdomenPitch) * ABD_EASE;
    }

    /** Zumbido continuo en vuelo (FlySounds/FlyBuzz) y roce del aseo. */
    private static void sounds(Creature c, FlyState s) {
        if (s.groomSoundCooldown > 0) {
            s.groomSoundCooldown--;
        }
        if (s.hitCooldown > 0) {
            s.hitCooldown--;
        }
        boolean airborne = s.phase == FlyState.Phase.FLYING || s.phase == FlyState.Phase.ORBITING
                || s.phase == FlyState.Phase.LANDING || s.phase == FlyState.Phase.FLEEING;
        FlySounds.updateBuzz(c, s, airborne || s.phase == FlyState.Phase.TAKEOFF);
    }
}
