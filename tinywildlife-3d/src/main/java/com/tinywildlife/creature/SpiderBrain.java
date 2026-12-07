package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Comportamiento de la arana lobo: acecha quieta, sale en rafagas, y se congela o huye si el jugador
 * se acerca. No hay pathfinding: avanza en linea y gira cuando choca o se queda sin suelo.
 */
public final class SpiderBrain {
    // --- Reaccion al jugador ---
    /** Caminar es ~0.2 bloques por tick y agacharse ~0.065; 0.15 separa uno de otro. */
    private static final float FAST_PLAYER_SPEED = 0.15f;
    /** Un jugador lento (agachado) solo molesta a menos de la mitad del radio de alerta. */
    private static final float SLOW_ALERT_FACTOR = 0.45f;
    static final float CROUCH_FACTOR = 0.6f;
    private static final int FREEZE_MIN_TICKS = 10;
    private static final int FREEZE_EXTRA_TICKS = 20;
    private static final int FLEE_MIN_TICKS = 25;
    private static final int FLEE_EXTRA_TICKS = 26;
    private static final int FLEE_GIVE_UP_TICKS = 160;
    private static final int FLEE_RECHECK_TICKS = 8;

    // --- Giro y velocidad ---
    static final float TURN_IDLE = 0.12f;
    static final float TURN_WALKING = 0.2f;
    static final float TURN_SNAP = 0.5f;
    private static final float ACCELERATION = 0.5f;
    /** Frena mas fuerte de lo que arranca: las rafagas terminan en seco. */
    private static final float BRAKING = 0.7f;
    static final float MOVING_EPSILON = 0.004f;
    private static final float HEADING_DRIFT = 0.06f;
    private static final float SCAN_TURN_RANGE = 1.4f;
    private static final float BURST_SPEED_MIN = 0.75f;
    private static final float BURST_SPEED_MAX = 1.25f;

    // --- Ciclo de caza ---
    private static final float MIN_ACTIVITY = 0.2f;
    private static final float DASH_CHANCE_BASE = 0.10f;
    private static final float DASH_CHANCE_ACTIVITY = 0.35f;
    private static final int UNFED_BEFORE_RELOCATE = 3;
    private static final int PROWL_MIN_TICKS = 50;
    private static final int PROWL_EXTRA_TICKS = 90;
    private static final int RELOCATE_MIN_TICKS = 110;
    private static final int RELOCATE_EXTRA_TICKS = 120;
    private static final float RELOCATE_BURST_SCALE = 4f;
    private static final float RELOCATE_PAUSE_SCALE = 0.4f;
    private static final float RELOCATE_SPEED_SCALE = 1.25f;
    private static final float DASH_TURN_RANGE = 2f;
    private static final float DASH_MIN_BODIES = 1.8f;
    private static final float DASH_MAX_BODIES = 4.2f;
    private static final int FEED_MIN_TICKS = 20;
    private static final int FEED_EXTRA_TICKS = 25;
    private static final int SCAN_MIN_TICKS = 15;
    private static final int SCAN_EXTRA_TICKS = 40;

    // --- Esquinas (solo dibujo) ---
    /** Con 0.3 por tick el marco dibujado cubre ~97 % del camino en los 10 ticks de la transicion. */
    private static final float TRANSITION_EASE = 0.3f;
    private static final double OFFSET_DECAY = 0.72;

    // --- Postura (solo dibujo) ---
    private static final float POSTURE_EASE = 0.2f;
    private static final float HEAD_LEAD_MAX = 0.5f;
    /** La cabeza se adelanta a mitad de camino del giro que viene. */
    private static final float HEAD_LEAD_SHARE = 0.6f;
    private static final float HEAD_ALERT_PITCH = 0.07f;
    private static final float HEAD_RUN_PITCH = -0.05f;
    /** El abdomen se queda atras cuando el cuerpo gira, como una cola pesada. */
    private static final float ABDOMEN_TURN_LAG = 5f;
    private static final float ABDOMEN_YAW_MAX = 0.35f;
    private static final float ABDOMEN_ALERT_PITCH = 0.18f;
    private static final float ABDOMEN_REST_PITCH = 0.05f;
    private static final float ABDOMEN_RUN_PITCH = -0.08f;

    // --- Obstaculos y caida ---
    private static final int DETOUR_TICKS = 14;
    private static final int BLOCKED_PAUSE_TICKS = 8;
    static final float GRAVITY = 0.04f;
    private static final double CLIMB_RATE = 0.15;
    private static final int MAX_FALL_TICKS = 80;
    private static final double SUPPORT_SEARCH_DEPTH = 8.0;
    /** Una arana quieta revisa su apoyo cada tanto; en movimiento lo revisa en cada tick. */
    private static final int SUPPORT_CHECK_INTERVAL = 6;
    private static final double HEIGHT_EPSILON = 0.001;

    private SpiderBrain() {
    }

    static void start(Creature c) {
        c.mode = Creature.Mode.STALK;
        // Escalonado para que las aranas recien nacidas no arranquen sincronizadas.
        c.modeTicks = 5 + c.rng.nextInt(80);
        c.scanTicks = SCAN_MIN_TICKS + c.rng.nextInt(SCAN_EXTRA_TICKS);
    }

    public static void tick(Creature c, Level level, PlayerSense player, float activity,
                            GroundProbe probe, Lattice lattice) {
        c.age++;
        c.activity = activity;
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.prevHeading = c.heading;
        c.prevOffsetX = c.offsetX;
        c.prevOffsetY = c.offsetY;
        c.prevOffsetZ = c.offsetZ;

        // Distancia en 3D: una arana en una pared o un techo no esta "a distancia cero" de quien pasa por debajo.
        double dx = player.x - c.x;
        double dy = player.y - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        reactToPlayer(c, dist, player);
        think(c, dx, dy, dz, dist, player);
        steer(c);
        if (c.normal == Surfaces.UP) {
            move(c, level, probe, lattice);
        } else {
            Climb.moveOnSurface(c, level, lattice);
        }
        c.gait.tick(c, level, probe, lattice);
        posture(c);
        updateFrame(c, false);
    }

    /**
     * Marco logico (adelante y normal) y marco que se dibuja. Fuera de una esquina son iguales; durante una, el
     * dibujado persigue al logico con suavizado y el desplazamiento visual se va deshaciendo.
     */
    static void updateFrame(Creature c, boolean snap) {
        Surfaces.forward(c.normal, c.heading, c.forward);
        easeFrame(c, Surfaces.NX[c.normal], Surfaces.NY[c.normal], Surfaces.NZ[c.normal], snap);
    }

    /**
     * Lleva el marco dibujado hacia (c.forward, arriba). Lo usa el cerebro de la que cuelga, que arma su marco a
     * partir del hilo en vez de una normal de superficie.
     */
    static void easeFrame(Creature c, float ux, float uy, float uz, boolean snap) {
        System.arraycopy(c.visualForward, 0, c.prevVisualForward, 0, 3);
        System.arraycopy(c.visualUp, 0, c.prevVisualUp, 0, 3);

        if (snap || c.transitionTicks <= 0) {
            System.arraycopy(c.forward, 0, c.visualForward, 0, 3);
            c.visualUp[0] = ux;
            c.visualUp[1] = uy;
            c.visualUp[2] = uz;
            c.offsetX = 0.0;
            c.offsetY = 0.0;
            c.offsetZ = 0.0;
            if (snap) {
                System.arraycopy(c.visualForward, 0, c.prevVisualForward, 0, 3);
                System.arraycopy(c.visualUp, 0, c.prevVisualUp, 0, 3);
            }
            return;
        }

        c.transitionTicks--;
        float[] up = c.visualUp;
        up[0] += (ux - up[0]) * TRANSITION_EASE;
        up[1] += (uy - up[1]) * TRANSITION_EASE;
        up[2] += (uz - up[2]) * TRANSITION_EASE;
        normalize(up);

        float[] f = c.visualForward;
        f[0] += (c.forward[0] - f[0]) * TRANSITION_EASE;
        f[1] += (c.forward[1] - f[1]) * TRANSITION_EASE;
        f[2] += (c.forward[2] - f[2]) * TRANSITION_EASE;
        float dot = f[0] * up[0] + f[1] * up[1] + f[2] * up[2];
        f[0] -= up[0] * dot;
        f[1] -= up[1] * dot;
        f[2] -= up[2] * dot;
        if (f[0] * f[0] + f[1] * f[1] + f[2] * f[2] < 1e-6f) {
            System.arraycopy(c.forward, 0, f, 0, 3);
        }
        normalize(f);

        c.offsetX *= OFFSET_DECAY;
        c.offsetY *= OFFSET_DECAY;
        c.offsetZ *= OFFSET_DECAY;
    }

    static void normalize(float[] v) {
        float len = Mth.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (len > 1e-6f) {
            v[0] /= len;
            v[1] /= len;
            v[2] /= len;
        }
    }

    private static void posture(Creature c) {
        float runShare = Mth.clamp(c.speed / c.species.pace().dashSpeed(), 0f, 1f);
        boolean alert = c.mode == Creature.Mode.STALK || c.mode == Creature.Mode.FREEZE;
        float headPitchTarget = alert ? HEAD_ALERT_PITCH : HEAD_RUN_PITCH * runShare;
        float abdomenPitchTarget = alert ? ABDOMEN_ALERT_PITCH
                : Mth.lerp(runShare, ABDOMEN_REST_PITCH, ABDOMEN_RUN_PITCH);
        posture(c, headPitchTarget, abdomenPitchTarget);
    }

    /** Suaviza la postura del cuerpo articulado hacia los cabeceos dados; el giro de cabeza y abdomen sale del rumbo. */
    static void posture(Creature c, float headPitchTarget, float abdomenPitchTarget) {
        c.prevHeadYaw = c.headYaw;
        c.prevHeadPitch = c.headPitch;
        c.prevAbdomenYaw = c.abdomenYaw;
        c.prevAbdomenPitch = c.abdomenPitch;

        float lead = Mth.clamp(Angles.wrap(c.goalHeading - c.heading), -HEAD_LEAD_MAX, HEAD_LEAD_MAX);
        float turn = Angles.wrap(c.heading - c.prevHeading);

        float headYawTarget = lead * HEAD_LEAD_SHARE;
        float abdomenYawTarget = Mth.clamp(-turn * ABDOMEN_TURN_LAG, -ABDOMEN_YAW_MAX, ABDOMEN_YAW_MAX);

        c.headYaw += (headYawTarget - c.headYaw) * POSTURE_EASE;
        c.headPitch += (headPitchTarget - c.headPitch) * POSTURE_EASE;
        c.abdomenYaw += (abdomenYawTarget - c.abdomenYaw) * POSTURE_EASE;
        c.abdomenPitch += (abdomenPitchTarget - c.abdomenPitch) * POSTURE_EASE;
    }

    // ---------------------------------------------------------------- decisiones

    private static void reactToPlayer(Creature c, float dist, PlayerSense player) {
        if (c.mode == Creature.Mode.FLEE) {
            return;
        }
        float crouch = player.crouching ? CROUCH_FACTOR : 1f;
        if (dist < c.species.pace().panicRadius() * crouch) {
            enterFlee(c);
            return;
        }
        if (c.mode != Creature.Mode.FREEZE && dist < alertRadius(c, player) * crouch) {
            enterFreeze(c);
        }
    }

    /** Quieto no asusta; despacio, poco; rapido, a la distancia completa. */
    static float alertRadius(Creature c, PlayerSense player) {
        float full = c.species.pace().alertRadius();
        if (player.speed > FAST_PLAYER_SPEED) {
            return full;
        }
        return player.speed > PlayerSense.STILL_SPEED ? full * SLOW_ALERT_FACTOR : 0f;
    }

    private static void think(Creature c, double dx, double dy, double dz, float dist, PlayerSense player) {
        switch (c.mode) {
            case STALK -> stalk(c);
            case PROWL -> {
                walk(c, 1f, 1f, 1f, 0f);
                if (--c.modeTicks <= 0) {
                    enterStalk(c);
                }
            }
            case RELOCATE -> {
                walk(c, RELOCATE_BURST_SCALE, RELOCATE_PAUSE_SCALE, RELOCATE_SPEED_SCALE, 0f);
                if (--c.modeTicks <= 0) {
                    enterStalk(c);
                }
            }
            case DASH -> {
                c.goalSpeed = c.species.pace().dashSpeed();
                if (--c.modeTicks <= 0) {
                    enterFeed(c);
                }
            }
            case FREEZE -> freeze(c, dist, player);
            case FLEE -> flee(c, dx, dy, dz, dist);
        }
    }

    private static void stalk(Creature c) {
        c.goalSpeed = 0f;
        if (--c.scanTicks <= 0) {
            c.scanTicks = SCAN_MIN_TICKS + c.rng.nextInt(SCAN_EXTRA_TICKS);
            c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * SCAN_TURN_RANGE;
        }
        if (--c.modeTicks > 0) {
            return;
        }
        float dashChance = DASH_CHANCE_BASE + DASH_CHANCE_ACTIVITY * c.activity;
        if (c.rng.nextFloat() < dashChance) {
            enterDash(c);
            return;
        }
        c.unfedStalks++;
        if (c.unfedStalks >= UNFED_BEFORE_RELOCATE) {
            c.unfedStalks = 0;
            enterRelocate(c);
        } else {
            enterProwl(c);
        }
    }

    /** Rafagas de avance con pausas en las que gira la vista, como un "escaneo". */
    static void walk(Creature c, float burstScale, float pauseScale, float speedScale, float sidewaysChance) {
        SpeciesDef.Pace pace = c.species.pace();
        if (c.burstTicks > 0) {
            c.burstTicks--;
            c.goalSpeed = c.burstSpeed;
            c.goalHeading += (float) c.rng.nextGaussian() * HEADING_DRIFT;
            if (c.burstTicks == 0) {
                c.pauseTicks = Math.round(range(c, pace.pauseMin(), pace.pauseMax()) * pauseScale);
                c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * SCAN_TURN_RANGE;
            }
        } else if (c.pauseTicks > 0) {
            c.pauseTicks--;
            c.goalSpeed = 0f;
        } else {
            c.burstTicks = Math.max(1, Math.round(range(c, pace.burstMin(), pace.burstMax()) * burstScale));
            float variation = BURST_SPEED_MIN + (BURST_SPEED_MAX - BURST_SPEED_MIN) * c.rng.nextFloat();
            c.burstSpeed = pace.prowlSpeed() * variation * speedScale;
            c.goalSpeed = c.burstSpeed;
            // Rumbo y mirada separados: de costado, el cuerpo sigue mirando adonde miraba.
            boolean sideways = sidewaysChance > 0f && c.rng.nextFloat() < sidewaysChance;
            c.goalCourse = sideways ? (c.rng.nextBoolean() ? Angles.HALF_PI : -Angles.HALF_PI) : 0f;
        }
    }

    private static void freeze(Creature c, float dist, PlayerSense player) {
        c.goalSpeed = 0f;
        if (--c.modeTicks > 0) {
            return;
        }
        float crouch = player.crouching ? CROUCH_FACTOR : 1f;
        if (dist < alertRadius(c, player) * crouch) {
            enterFlee(c);
        } else {
            enterStalk(c);
        }
    }

    private static void flee(Creature c, double dx, double dy, double dz, float dist) {
        // Lejos del jugador, con un rodeo si acaba de chocar contra algo.
        float away = Surfaces.headingFor(c.normal, (float) -dx, (float) -dy, (float) -dz);
        if (c.detourTicks > 0) {
            c.detourTicks--;
            away += c.detour;
        }
        c.goalHeading = away + (float) c.rng.nextGaussian() * 0.08f;
        c.goalSpeed = c.species.pace().fleeSpeed();
        c.fleeTicks++;
        if (c.fleeTicks > FLEE_GIVE_UP_TICKS) {
            enterStalk(c);
            return;
        }
        if (--c.modeTicks <= 0) {
            if (dist > c.species.pace().alertRadius()) {
                enterStalk(c);
            } else {
                c.modeTicks = FLEE_RECHECK_TICKS;
            }
        }
    }

    // ---------------------------------------------------------------- transiciones

    private static void enterStalk(Creature c) {
        SpeciesDef.Pace pace = c.species.pace();
        float calm = 1f / Math.max(c.activity, MIN_ACTIVITY);
        c.mode = Creature.Mode.STALK;
        c.modeTicks = Math.round(range(c, pace.stalkMin(), pace.stalkMax()) * calm);
        c.scanTicks = SCAN_MIN_TICKS + c.rng.nextInt(SCAN_EXTRA_TICKS);
    }

    /** Pausa tras una captura imaginaria: queda quieta "comiendo". */
    private static void enterFeed(Creature c) {
        c.unfedStalks = 0;
        c.goalSpeed = 0f;
        c.mode = Creature.Mode.STALK;
        c.modeTicks = FEED_MIN_TICKS + c.rng.nextInt(FEED_EXTRA_TICKS);
        c.scanTicks = SCAN_MIN_TICKS + c.rng.nextInt(SCAN_EXTRA_TICKS);
    }

    private static void enterProwl(Creature c) {
        c.mode = Creature.Mode.PROWL;
        c.modeTicks = PROWL_MIN_TICKS + c.rng.nextInt(PROWL_EXTRA_TICKS);
        c.burstTicks = 0;
        c.pauseTicks = 0;
    }

    private static void enterRelocate(Creature c) {
        c.mode = Creature.Mode.RELOCATE;
        c.modeTicks = RELOCATE_MIN_TICKS + c.rng.nextInt(RELOCATE_EXTRA_TICKS);
        c.burstTicks = 0;
        c.pauseTicks = 0;
        c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * 2.2f;
    }

    /** Embestida corta hacia una presa que no existe: el mundo no tiene insectos todavia. */
    private static void enterDash(Creature c) {
        SpeciesDef.Pace pace = c.species.pace();
        float bodies = DASH_MIN_BODIES + (DASH_MAX_BODIES - DASH_MIN_BODIES) * c.rng.nextFloat();
        float distance = bodies * c.size;
        c.mode = Creature.Mode.DASH;
        c.modeTicks = Math.max(2, Math.round(distance / pace.dashSpeed()));
        c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * DASH_TURN_RANGE;
    }

    private static void enterFreeze(Creature c) {
        c.mode = Creature.Mode.FREEZE;
        c.modeTicks = FREEZE_MIN_TICKS + c.rng.nextInt(FREEZE_EXTRA_TICKS);
        c.goalSpeed = 0f;
    }

    private static void enterFlee(Creature c) {
        c.mode = Creature.Mode.FLEE;
        c.modeTicks = FLEE_MIN_TICKS + c.rng.nextInt(FLEE_EXTRA_TICKS);
        c.fleeTicks = 0;
    }

    // ---------------------------------------------------------------- cuerpo

    private static void steer(Creature c) {
        float rate;
        if (c.mode == Creature.Mode.DASH || c.mode == Creature.Mode.FLEE) {
            rate = TURN_SNAP;
        } else {
            rate = c.speed > MOVING_EPSILON ? TURN_WALKING : TURN_IDLE;
        }
        turnToward(c, rate);

        // Sobre una pared o un techo la marcha es mas lenta (factor de la especie).
        accelerate(c, c.normal == Surfaces.UP ? c.goalSpeed : c.goalSpeed * c.species.climb().speedFactor());
    }

    /** Gira el rumbo hacia goalHeading, como mucho "rate" radianes por tick. */
    static void turnToward(Creature c, float rate) {
        float diff = Angles.wrap(c.goalHeading - c.heading);
        c.heading = Angles.wrap(c.heading + Mth.clamp(diff, -rate, rate));
    }

    /** Lleva la velocidad hacia la meta; frena mas fuerte de lo que arranca. */
    static void accelerate(Creature c, float goal) {
        float gain = goal > c.speed ? ACCELERATION : BRAKING;
        c.speed += (goal - c.speed) * gain;
        if (goal == 0f && c.speed < MOVING_EPSILON) {
            c.speed = 0f;
        }
    }

    private static void move(Creature c, Level level, GroundProbe probe, Lattice lattice) {
        if (c.speed > 0f && Climb.tryStartFromFloor(c, level, lattice)) {
            return;
        }
        if (c.speed > 0f && !stepAlong(c, level, probe, c.heading)) {
            blocked(c);
        }
        settle(c, level, probe);
    }

    /** Un paso en esa direccion si hay suelo caminable; false si choca contra algo o se queda sin suelo. */
    static boolean stepAlong(Creature c, Level level, GroundProbe probe, float direction) {
        double nextX = c.x + Mth.cos(direction) * c.speed;
        double nextZ = c.z + Mth.sin(direction) * c.speed;
        double top = probe.surfaceY(level, nextX, nextZ, c.y + GroundProbe.STEP_UP, c.y - GroundProbe.MAX_DROP);
        if (Double.isNaN(top) || top - c.y > GroundProbe.STEP_UP) {
            return false;
        }
        c.x = nextX;
        c.z = nextZ;
        return true;
    }

    static void blocked(Creature c) {
        c.speed = 0f;
        float turn = (1f + c.rng.nextFloat() * 1.4f) * (c.rng.nextBoolean() ? 1f : -1f);
        c.goalHeading = c.heading + turn;
        c.detour = turn;
        c.detourTicks = DETOUR_TICKS;
        if (c.mode == Creature.Mode.DASH) {
            enterFeed(c);
            return;
        }
        // Corta la rafaga y deja una pausa para que alcance a girar antes de volver a avanzar.
        c.burstTicks = 0;
        c.pauseTicks = BLOCKED_PAUSE_TICKS;
    }

    /** Ajusta la altura al suelo; si el apoyo desaparece, cae. */
    static void settle(Creature c, Level level, GroundProbe probe) {
        boolean resting = c.speed == 0f && c.fallSpeed == 0f;
        if (resting && (c.age + c.serial) % SUPPORT_CHECK_INTERVAL != 0) {
            return;
        }
        double support = probe.surfaceY(level, c.x, c.z, c.y + GroundProbe.STEP_UP, c.y - SUPPORT_SEARCH_DEPTH);
        if (Double.isNaN(support)) {
            c.fallSpeed += GRAVITY;
            c.y -= c.fallSpeed;
            c.fallTicks++;
            if (c.fallTicks > MAX_FALL_TICKS || c.y < level.getMinBuildHeight() || !probe.isLoaded(level, c.x, c.z)) {
                c.removed = true;
            }
            return;
        }
        c.fallTicks = 0;
        if (support > c.y + HEIGHT_EPSILON) {
            c.y = Math.min(support, c.y + CLIMB_RATE);
            c.fallSpeed = 0f;
        } else if (support < c.y - HEIGHT_EPSILON) {
            c.fallSpeed += GRAVITY;
            c.y = Math.max(support, c.y - c.fallSpeed);
        } else {
            c.y = support;
            c.fallSpeed = 0f;
        }
    }

    private static int range(Creature c, int min, int max) {
        return min + c.rng.nextInt(max - min + 1);
    }
}
