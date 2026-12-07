package com.tinywildlife.creature;

import com.tinywildlife.ecology.Matchers;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cerebro de la arana arenera: casi todo el tiempo enterrada. Ciclo: BURIED, EMERGE y, segun la actividad, STRIKE
 * (embiste una presa que no existe) y FEED; despues ROAM (rafagas cortas, algunas de costado) y BURY. Tras 2 o 3 ciclos
 * sin comer se muda: RELOCATE camina lejos y se entierra. Al jugador lo nota enterrada solo muy cerca y de pie;
 * suelta la guarida, corre (FLEE) y se vuelve a enterrar. Sin pathfinding: avanza en linea y gira al chocar.
 */
final class AmbusherBrain {
    // --- Enterrada ---
    /** 20 s a 90 s; se multiplica por la paciencia del individuo, se divide por la actividad y lleva algo de ruido. */
    private static final int BURIED_MIN_TICKS = 400;
    private static final int BURIED_EXTRA_TICKS = 1400;
    private static final float BURIED_NOISE_MIN = 0.8f;
    private static final float BURIED_NOISE_RANGE = 0.45f;
    private static final float MIN_ACTIVITY = 0.2f;
    private static final int BURY_MIN_TICKS = 14;
    private static final int BURY_EXTRA_TICKS = 12;
    private static final int EMERGE_MIN_TICKS = 8;
    private static final int EMERGE_EXTRA_TICKS = 6;

    // --- Entierro (dibujo) ---
    /** Puntos intermedios de la curva del entierro: (tiempo, profundidad), cada uno en este rango. */
    private static final float DIG_T1_MIN = 0.2f;
    private static final float DIG_T1_RANGE = 0.2f;
    private static final float DIG_D1_MIN = 0.15f;
    private static final float DIG_D1_RANGE = 0.15f;
    private static final float DIG_T2_MIN = 0.55f;
    private static final float DIG_T2_RANGE = 0.2f;
    private static final float DIG_D2_MIN = 0.5f;
    private static final float DIG_D2_RANGE = 0.25f;
    private static final float DIG_NOISE = 0.04f;
    private static final float DIG_NOISE_RATE = 0.7f;
    /** Al salir se levanta de golpe y despues afloja: 1 - p^0.6 baja un 30 % en el primer tick. */
    private static final float EMERGE_SHAPE = 0.6f;
    private static final float GRAIN_DIG_SPEED = 0.012f;
    private static final float GRAIN_DIG_LIFT = 0.05f;
    private static final float GRAIN_EMERGE_SPEED = 0.03f;
    private static final float GRAIN_EMERGE_LIFT = 0.09f;
    private static final int EMERGE_BURST_MIN = 6;
    private static final int EMERGE_BURST_EXTRA = 5;

    // --- Embestida y comida ---
    private static final float STRIKE_CHANCE_BASE = 0.25f;
    private static final float STRIKE_CHANCE_ACTIVITY = 0.5f;
    private static final float STRIKE_MIN_BODIES = 1.8f;
    private static final float STRIKE_MAX_BODIES = 4.0f;
    private static final float STRIKE_TURN_RANGE = 2f;
    private static final int FEED_MIN_TICKS = 20;
    private static final int FEED_EXTRA_TICKS = 25;

    // --- Merodeo y mudanza ---
    private static final int ROAM_MIN_TICKS = 60;
    private static final int ROAM_EXTRA_TICKS = 100;
    /** Una de cada cuatro rafagas va de costado. */
    private static final float SIDEWAYS_CHANCE = 0.25f;
    private static final float COURSE_EASE = 0.3f;
    private static final int UNFED_BEFORE_RELOCATE = 2;
    private static final int RELOCATE_MIN_TICKS = 110;
    private static final int RELOCATE_EXTRA_TICKS = 120;
    private static final float RELOCATE_BURST_SCALE = 4f;
    private static final float RELOCATE_PAUSE_SCALE = 0.4f;
    private static final float RELOCATE_SPEED_SCALE = 1.25f;

    // --- Huida ---
    private static final float RUN_MIN_BLOCKS = 4f;
    private static final float RUN_EXTRA_BLOCKS = 4f;
    private static final int FLEE_RECHECK_TICKS = 8;
    private static final int FLEE_GIVE_UP_TICKS = 160;
    /** Termina la carrera cuando el jugador quedo a mas de esto por el radio con que lo nota enterrada. */
    private static final float SAFE_DISTANCE_FACTOR = 3f;

    private static final BlockPos.MutableBlockPos TOP = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos SCRATCH = new BlockPos.MutableBlockPos();

    private AmbusherBrain() {
    }

    static void start(Creature c) {
        if (c.startsBuried) {
            c.mode = Creature.Mode.BURIED;
            c.buried = 1f;
            c.prevBuried = 1f;
        } else {
            enterRoam(c);
        }
        SpiderBrain.updateFrame(c, true);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe,
                     Lattice lattice) {
        c.age++;
        c.activity = activity;
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.prevHeading = c.heading;
        c.prevOffsetX = c.offsetX;
        c.prevOffsetY = c.offsetY;
        c.prevOffsetZ = c.offsetZ;

        double dx = player.x - c.x;
        double dy = player.y - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        reactToPlayer(c, dist, player);
        think(c, level, probe, dx, dy, dz, dist);
        c.prevBuried = c.buried;
        c.buried = buriedNow(c);
        // Enterrada y quieta solo queda el chequeo de apoyo: sin marcha, postura ni marco.
        boolean resting = c.mode == Creature.Mode.BURIED && c.burrowState != null;
        if (!resting) {
            steer(c);
        }
        move(c, level, probe);
        if (!resting) {
            c.gait.tick(c, level, probe, lattice);
            // Cuerpo plano: sin cabeceo.
            SpiderBrain.posture(c, 0f, 0f);
            SpiderBrain.updateFrame(c, false);
        }
    }

    /** Cuanto esta enterrada en este tick: tramos con ruido al enterrarse, de golpe al salir. */
    private static float buriedNow(Creature c) {
        float p = c.modeDuration <= 0 ? 1f : Mth.clamp(1f - c.modeTicks / (float) c.modeDuration, 0f, 1f);
        switch (c.mode) {
            case BURIED:
                return 1f;
            case BURY: {
                float dig = digCurve(c, p);
                float noise = DIG_NOISE * Noise.smooth(c.noiseSeed + 57L, c.age * DIG_NOISE_RATE) * 4f * dig * (1f - dig);
                return Mth.clamp(dig + noise, 0f, 1f);
            }
            case EMERGE:
                return c.emergeFrom * (1f - (float) Math.pow(p, EMERGE_SHAPE));
            default:
                return 0f;
        }
    }

    private static float digCurve(Creature c, float p) {
        if (p < c.digT1) {
            return c.digD1 * ease(p / c.digT1);
        }
        if (p < c.digT2) {
            return Mth.lerp(ease((p - c.digT1) / (c.digT2 - c.digT1)), c.digD1, c.digD2);
        }
        return Mth.lerp(ease((p - c.digT2) / (1f - c.digT2)), c.digD2, 1f);
    }

    private static float ease(float x) {
        return x * x * (3f - 2f * x);
    }

    // ---------------------------------------------------------------- decisiones

    private static void reactToPlayer(Creature c, float dist, PlayerSense player) {
        switch (c.mode) {
            case BURIED, BURY -> {
                // Enterrada solo lo nota de pie y muy cerca.
                if (!player.crouching && dist <= c.species.ambush().detectRadius()) {
                    enterEmerge(c, true);
                }
            }
            case EMERGE, FLEE -> {
            }
            default -> {
                float crouch = player.crouching ? SpiderBrain.CROUCH_FACTOR : 1f;
                SpeciesDef.Pace pace = c.species.pace();
                if (dist < pace.panicRadius() * crouch || dist < SpiderBrain.alertRadius(c, player) * crouch) {
                    enterFlee(c);
                }
            }
        }
    }

    private static void think(Creature c, Level level, GroundProbe probe, double dx, double dy, double dz,
                              float dist) {
        switch (c.mode) {
            case BURIED -> buried(c, level, probe);
            case BURY -> {
                c.goalSpeed = 0f;
                if (c.rng.nextInt(3) != 0) {
                    SandFx.INSTANCE.burst(c, 1, GRAIN_DIG_SPEED, GRAIN_DIG_LIFT);
                }
                if (--c.modeTicks <= 0) {
                    enterBuried(c);
                }
            }
            case EMERGE -> {
                c.goalSpeed = 0f;
                if (c.modeTicks * 2 > c.modeDuration) {
                    SandFx.INSTANCE.burst(c, 1, GRAIN_EMERGE_SPEED, GRAIN_EMERGE_LIFT);
                }
                if (--c.modeTicks <= 0) {
                    afterEmerge(c);
                }
            }
            case STRIKE -> {
                c.goalSpeed = c.species.pace().dashSpeed();
                if (--c.modeTicks <= 0) {
                    enterFeed(c);
                }
            }
            case FEED -> {
                c.goalSpeed = 0f;
                if (--c.modeTicks <= 0) {
                    enterRoam(c);
                }
            }
            case ROAM -> {
                SpiderBrain.walk(c, 1f, 1f, 1f, SIDEWAYS_CHANCE);
                if (--c.modeTicks <= 0) {
                    tryBury(c, level, probe);
                }
            }
            case RELOCATE -> {
                SpiderBrain.walk(c, RELOCATE_BURST_SCALE, RELOCATE_PAUSE_SCALE, RELOCATE_SPEED_SCALE, 0f);
                if (--c.modeTicks <= 0) {
                    tryBury(c, level, probe);
                }
            }
            case FLEE -> flee(c, level, probe, dx, dy, dz, dist);
            default -> enterRoam(c);
        }
    }

    private static void buried(Creature c, Level level, GroundProbe probe) {
        c.goalSpeed = 0f;
        if (c.burrowState == null) {
            // Recien nacida enterrada: se acomoda donde esta, si ahi se puede.
            if (captureBurrow(c, level, probe)) {
                enterBuried(c);
            } else {
                c.buried = 0f;
                c.prevBuried = 0f;
                enterRoam(c);
            }
            return;
        }
        if (--c.modeTicks <= 0) {
            enterEmerge(c, false);
        }
    }

    private static void flee(Creature c, Level level, GroundProbe probe, double dx, double dy, double dz, float dist) {
        // Lejos del jugador, con un rodeo si acaba de chocar contra algo.
        float away = Surfaces.headingFor(c.normal, (float) -dx, (float) -dy, (float) -dz);
        if (c.detourTicks > 0) {
            c.detourTicks--;
            away += c.detour;
        }
        c.goalHeading = away + (float) c.rng.nextGaussian() * 0.08f;
        c.goalCourse = 0f;
        c.goalSpeed = c.species.pace().fleeSpeed();
        c.fleeTicks++;
        if (--c.modeTicks > 0) {
            return;
        }
        float safe = c.species.ambush().detectRadius() * SAFE_DISTANCE_FACTOR;
        if (dist < safe && c.fleeTicks < FLEE_GIVE_UP_TICKS) {
            c.modeTicks = FLEE_RECHECK_TICKS;
        } else {
            tryBury(c, level, probe);
        }
    }

    private static void afterEmerge(Creature c) {
        if (c.emergeToFlee) {
            c.emergeToFlee = false;
            enterFlee(c);
            return;
        }
        float chance = STRIKE_CHANCE_BASE + STRIKE_CHANCE_ACTIVITY * c.activity;
        if (c.rng.nextFloat() < chance) {
            enterStrike(c);
            return;
        }
        c.unfedStalks++;
        if (c.unfedStalks >= UNFED_BEFORE_RELOCATE + (c.serial & 1)) {
            c.unfedStalks = 0;
            enterRelocate(c);
        } else {
            enterRoam(c);
        }
    }

    // ---------------------------------------------------------------- transiciones

    private static void enterBuried(Creature c) {
        float calm = 1f / Math.max(c.activity, MIN_ACTIVITY);
        float noise = BURIED_NOISE_MIN + BURIED_NOISE_RANGE * c.rng.nextFloat();
        float base = BURIED_MIN_TICKS + c.rng.nextInt(BURIED_EXTRA_TICKS + 1);
        c.mode = Creature.Mode.BURIED;
        c.modeTicks = Math.round(base * c.patience * calm * noise);
        c.modeDuration = c.modeTicks;
        c.goalSpeed = 0f;
        // Quieta del todo: lo dibujado deja de interpolar (el tick ya no actualiza la postura ni el marco).
        c.speed = 0f;
        c.prevHeadYaw = c.headYaw;
        c.prevHeadPitch = c.headPitch;
        c.prevAbdomenYaw = c.abdomenYaw;
        c.prevAbdomenPitch = c.abdomenPitch;
        SpiderBrain.updateFrame(c, true);
    }

    private static void enterBury(Creature c) {
        c.mode = Creature.Mode.BURY;
        c.modeTicks = BURY_MIN_TICKS + c.rng.nextInt(BURY_EXTRA_TICKS + 1);
        c.modeDuration = c.modeTicks;
        c.goalSpeed = 0f;
        c.goalCourse = 0f;
        c.digT1 = DIG_T1_MIN + DIG_T1_RANGE * c.rng.nextFloat();
        c.digD1 = DIG_D1_MIN + DIG_D1_RANGE * c.rng.nextFloat();
        c.digT2 = DIG_T2_MIN + DIG_T2_RANGE * c.rng.nextFloat();
        c.digD2 = DIG_D2_MIN + DIG_D2_RANGE * c.rng.nextFloat();
        SandFx.INSTANCE.mark(c);
    }

    private static void enterEmerge(Creature c, boolean toFlee) {
        emerge(c, toFlee, true);
    }

    /**
     * Sale de la guarida: suelta el bloque guardado. Con toFlee, apenas termina de salir corre. Con dust en false (la
     * arena se rompio o cambio) no levanta granos ni deja marca: no hay suelo donde dejarlos.
     */
    private static void emerge(Creature c, boolean toFlee, boolean dust) {
        c.mode = Creature.Mode.EMERGE;
        c.modeTicks = EMERGE_MIN_TICKS + c.rng.nextInt(EMERGE_EXTRA_TICKS + 1);
        c.modeDuration = c.modeTicks;
        c.emergeToFlee = toFlee;
        c.emergeFrom = c.buried;
        c.burrowState = null;
        c.goalSpeed = 0f;
        if (dust) {
            SandFx.INSTANCE.mark(c);
            SandFx.INSTANCE.burst(c, EMERGE_BURST_MIN + c.rng.nextInt(EMERGE_BURST_EXTRA + 1),
                    GRAIN_EMERGE_SPEED, GRAIN_EMERGE_LIFT);
        }
    }

    private static void enterStrike(Creature c) {
        float bodies = STRIKE_MIN_BODIES + (STRIKE_MAX_BODIES - STRIKE_MIN_BODIES) * c.rng.nextFloat();
        c.mode = Creature.Mode.STRIKE;
        c.modeTicks = Math.max(2, Math.round(bodies * c.size / c.species.pace().dashSpeed()));
        c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * STRIKE_TURN_RANGE;
        c.goalCourse = 0f;
    }

    /** Pausa tras la captura imaginaria: queda quieta comiendo. */
    private static void enterFeed(Creature c) {
        c.unfedStalks = 0;
        c.mode = Creature.Mode.FEED;
        c.modeTicks = FEED_MIN_TICKS + c.rng.nextInt(FEED_EXTRA_TICKS + 1);
        c.goalSpeed = 0f;
    }

    private static void enterRoam(Creature c) {
        c.mode = Creature.Mode.ROAM;
        c.modeTicks = ROAM_MIN_TICKS + c.rng.nextInt(ROAM_EXTRA_TICKS + 1);
        c.burstTicks = 0;
        c.pauseTicks = 0;
    }

    private static void enterRelocate(Creature c) {
        c.mode = Creature.Mode.RELOCATE;
        c.modeTicks = RELOCATE_MIN_TICKS + c.rng.nextInt(RELOCATE_EXTRA_TICKS + 1);
        c.burstTicks = 0;
        c.pauseTicks = 0;
        c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * 2.2f;
    }

    /** Carrera de 4 a 8 bloques, de cualquier estado menos EMERGE. */
    private static void enterFlee(Creature c) {
        float blocks = RUN_MIN_BLOCKS + RUN_EXTRA_BLOCKS * c.rng.nextFloat();
        c.mode = Creature.Mode.FLEE;
        c.modeTicks = Math.max(4, Math.round(blocks / c.species.pace().fleeSpeed()));
        c.fleeTicks = 0;
        c.burrowState = null;
    }

    /** Termina el merodeo o la carrera: se entierra si debajo hay arena valida y, si no, sigue merodeando. */
    private static void tryBury(Creature c, Level level, GroundProbe probe) {
        if (captureBurrow(c, level, probe)) {
            enterBury(c);
        } else {
            enterRoam(c);
        }
    }

    /**
     * Guarda el bloque de abajo (estado y posicion) si es suelo permitido con la columna que pide la especie.
     * Es la unica consulta que hace al enterrarse; despues se compara con lo que ya mide el chequeo de apoyo.
     */
    private static boolean captureBurrow(Creature c, Level level, GroundProbe probe) {
        double top = probe.surfaceY(level, c.x, c.z, c.y + GroundProbe.STEP_UP, c.y - GroundProbe.MAX_DROP);
        BlockState state = probe.surfaceState();
        if (Double.isNaN(top) || state == null || !c.species.grounds().test(state)) {
            return false;
        }
        TOP.set(probe.surfaceBlockX(), probe.surfaceBlockY(), probe.surfaceBlockZ());
        if (!Matchers.hasColumn(level, TOP, c.species.grounds(), c.species.ambush().minColumn(), SCRATCH)) {
            return false;
        }
        c.burrowState = state;
        c.burrowX = TOP.getX();
        c.burrowY = TOP.getY();
        c.burrowZ = TOP.getZ();
        return true;
    }

    // ---------------------------------------------------------------- cuerpo

    private static void steer(Creature c) {
        boolean sharp = c.mode == Creature.Mode.STRIKE || c.mode == Creature.Mode.FLEE;
        float rate = sharp ? SpiderBrain.TURN_SNAP
                : c.speed > SpiderBrain.MOVING_EPSILON ? SpiderBrain.TURN_WALKING : SpiderBrain.TURN_IDLE;
        SpiderBrain.turnToward(c, rate);
        c.courseOffset += Angles.wrap(c.goalCourse - c.courseOffset) * COURSE_EASE;
        SpiderBrain.accelerate(c, c.goalSpeed);
    }

    private static void move(Creature c, Level level, GroundProbe probe) {
        if (c.speed > 0f && !SpiderBrain.stepAlong(c, level, probe, c.heading + c.courseOffset)) {
            if (c.mode == Creature.Mode.STRIKE) {
                c.speed = 0f;
                enterFeed(c);
            } else {
                SpiderBrain.blocked(c);
            }
        }
        probe.forgetSurface();
        SpiderBrain.settle(c, level, probe);
        // El chequeo de apoyo (cada 6 ticks si esta quieta) ya midio el bloque de abajo: si no es el de la guarida, la
        // arena cambio o se rompio; settle ya la hace caer si falta el piso.
        if (c.burrowState != null && probe.surfaceChecked() && !burrowIntact(c, probe)) {
            emerge(c, true, false);
        }
    }

    private static boolean burrowIntact(Creature c, GroundProbe probe) {
        return probe.surfaceState() == c.burrowState
                && probe.surfaceBlockX() == c.burrowX
                && probe.surfaceBlockY() == c.burrowY
                && probe.surfaceBlockZ() == c.burrowZ;
    }
}
