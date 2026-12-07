package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cerebro de la mariposa (MARIPOSA_PROMPTS F3): sin pathfinding, estados DRIFT, SEEK, FEED, BASK, PUDDLE, ROOST, FLEE y COURT (el
 * cortejo lo arma ButterflyCourtship). Vuelo de aleteo y planeo con rumbo con ruido y zigzag, impulso con la fase del aleteo, calor
 * corporal por individuo y reaccion al jugador. Distancias en 3D. Sin asignaciones por tick: cursores y estado reutilizados.
 *
 * Vuelo (investigacion, ver PENDIENTES_MARIPOSA.md): aleteo con bajada mas rapida que la subida y vuelo "a saltos" con cambios de rumbo
 * cortos (Dudley 1990; Betts y Wootton 1988). Monarca y morfo alternan aleteo y planeo; blanca y vanesa son las mas erraticas.
 */
public final class ButterflyBrain {
    private static final int TICKS_PER_SECOND = 20;
    /** Lo caro (luz de cielo, suelo, bioma) se refresca cada 10 ticks, escalonado por individuo. */
    private static final int SENSE_TICKS = 10;
    private static final int BIOME_TICKS = 100;
    /** Mas lejos que esto del jugador se elimina (F4). */
    private static final double DESPAWN_DISTANCE = 64.0;
    /** Fuera de vista (F4 y regla del proyecto): mas de 36 bloques o fuera del cono de 65 grados. */
    private static final double HIDDEN_DISTANCE = 36.0;
    private static final float VIEW_HALF_ANGLE_COS = 0.4226f;
    private static final int HIDE_CHECK_TICKS = 20;
    /** Actividad por debajo de la cual es noche o lluvia (activity ya trae la lluvia con rain 0). */
    private static final float NIGHT_ACTIVITY = 0.05f;
    /** Por debajo, busca refugio (atardecer, noche, lluvia); desde WAKE_ACTIVITY se despierta. */
    private static final float ROOST_ACTIVITY = 0.3f;
    private static final float WAKE_ACTIVITY = 0.4f;
    /** Amanecer: los primeros 1500 ticks del dia; con poco calor va a asolearse. */
    private static final int DAWN_TICKS = 1500;
    private static final float DAWN_BASK_WARMTH = 0.7f;
    private static final int DAY_TICKS = 24000;

    // --- Jugador ---
    /** Caminar son ~0.2 bloques por tick; correr, mas de 0.22. */
    private static final float RUN_SPEED = 0.22f;
    /** Agachado se acerca mas sin asustarla (el mismo criterio que la mosca). */
    private static final float CROUCH_FACTOR = 0.6f;
    private static final float PLAYER_BODY_HEIGHT = 1.0f;

    // --- Vuelo ---
    private static final float HEADING_NOISE = 0.35f;
    private static final float HEADING_NOISE_RATE = 0.04f;
    /** Blanca y vanesa (las de menos planeo) zigzaguean mas (F3). */
    private static final float ERRATIC_GLIDE = 0.10f;
    private static final float ERRATIC_ZIGZAG = 1.4f;
    private static final float CLIMB_GAIN = 0.06f;
    private static final float MAX_CLIMB = 0.05f;
    private static final float VERTICAL_SMOOTHING = 0.2f;
    /** Planeo: probabilidad por tick (por el factor de planeo de la variedad), duracion y hundimiento. */
    private static final float GLIDE_START_PER_TICK = 0.03f;
    private static final int GLIDE_MIN = 10;
    private static final int GLIDE_EXTRA = 25;
    private static final float GLIDE_SINK = 0.012f;
    /** Altura objetivo: oscila lento con ruido alrededor de la preferida. */
    private static final float ALTITUDE_WANDER = 0.25f;
    private static final float ALTITUDE_RATE = 0.004f;
    private static final float MIN_CLEARANCE = 0.25f;
    /** Puntos de prueba de choque, en bloques al frente. */
    private static final float[] PROBE_AHEAD = {0.5f, 1.0f, 1.5f};
    private static final int COLLISION_COOLDOWN = 6;
    private static final float DRIFT_TURN_NOISE = 0.06f;
    private static final int DRIFT_MIN = 60;
    private static final int DRIFT_EXTRA = 140;
    private static final int RETRY_MIN = 60;
    private static final int RETRY_EXTRA = 60;

    // --- Llegada y posada ---
    private static final float ARRIVAL_DISTANCE = 1.5f;
    private static final float ARRIVAL_MIN_SPEED = 0.25f;
    private static final float LAND_DISTANCE = 0.15f;
    private static final int SEEK_TIMEOUT = 300;
    private static final int TARGET_CHECK_TICKS = 20;
    private static final float SEEK_VERTICAL = 3f;
    private static final float TARGET_JITTER = 0.15f;
    /** Flor sin forma (no deberia pasar): se posa a esta altura del bloque. */
    private static final float FLOWER_DEFAULT_TOP = 0.6f;
    private static final int TRANSITION_TICKS = 6;
    private static final float TAKEOFF_LIFT = 0.03f;
    /** Posada en flor: probabilidad por tick de irse antes de tiempo. */
    private static final float FEED_LEAVE_PER_TICK = 0.004f;
    private static final float WALL_HEADING_JITTER = 0.4f;

    // --- Asolearse ---
    private static final int BASK_SAMPLES = 12;
    private static final int BASK_RADIUS = 8;
    private static final int BASK_MIN = 60;
    private static final int BASK_EXTRA = 140;
    private static final int SHIVER_TICKS = 25;

    // --- Charcos ---
    private static final float PUDDLE_CHANCE = 0.18f;
    /** ~85 % de las que van al barro son machos: una hembra lo intenta 0.18 veces lo que un macho. */
    private static final float FEMALE_PUDDLE_SHARE = 0.18f;
    private static final int PUDDLE_SAMPLES = 10;
    private static final int PUDDLE_RADIUS = 8;
    private static final int PUDDLE_WATER_RADIUS = 2;
    private static final float PUDDLE_JOIN_RADIUS = 3f;
    private static final int PUDDLE_GROUP_MAX = 5;
    private static final float PUDDLE_SPACING = 0.25f;
    private static final int PUDDLE_MIN = 100;
    private static final int PUDDLE_EXTRA = 200;
    private static final float PUDDLE_SWING_MID = 0.8f;
    private static final float PUDDLE_SWING = 0.65f;
    private static final float PUDDLE_SWING_RATE = 0.03f;

    // --- Refugio ---
    private static final int ROOST_RADIUS = 8;
    private static final int ROOST_SAMPLES_PER_TICK = 2;
    private static final int ROOST_GIVE_UP = 200;
    private static final int ROOST_ROOF_SCAN = 3;
    /** De dia (frutera en hojas sin fruta): reposo corto. */
    private static final int DAY_REST_MIN = 60;
    private static final int DAY_REST_EXTRA = 100;

    // --- Huida ---
    private static final float FLEE_CLIMB = 2.0f;

    // --- Postura ---
    /** Positivo sube el abdomen (InsectModel): en reposo cuelga un poco. */
    private static final float ABDOMEN_REST = -0.08f;
    private static final float ABDOMEN_FLAP = 0.15f;
    private static final float POSTURE_EASE = 0.35f;
    private static final float FLAP_BLEND_RATE = 0.25f;
    private static final float HOLD_EASE = 0.2f;
    private static final float SHIVER_AMPLITUDE = 0.15f;
    private static final float SHIVER_FREQ = 2.0f;
    private static final float FLEE_FREQ = 1.25f;

    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

    private ButterflyBrain() {
    }

    static void start(Creature c) {
        ButterflyState s = c.butterfly;
        // Nace en el punto de contacto con el suelo (aparicion o comando): sube a su altura de vuelo.
        s.groundY = c.y;
        c.y = c.y + altitude(c, s);
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.normal = Surfaces.UP;
        c.surfaceBlend = 1f;
        c.prevSurfaceBlend = 1f;
        s.perched = false;
        s.mode = ButterflyState.Mode.DRIFT;
        s.ticks = driftTicks(c, s);
        s.flySpeed = s.v.cruise();
        s.goalHeading = c.heading;
        SpiderBrain.updateFrame(c, true);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe, Lattice lattice) {
        ButterflyState s = c.butterfly;
        SpeciesDef.Butterfly b = c.species.butterfly();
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
        c.prevAbdomenPitch = c.abdomenPitch;
        c.prevHeadPitch = c.headPitch;
        s.prevWingPhase = s.wingPhase;
        s.prevFlap = s.flap;
        s.prevHoldAngle = s.holdAngle;
        s.prevAmplitudeScale = s.amplitudeScale;

        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }
        if ((c.age + c.serial) % SENSE_TICKS == 0) {
            sense(c, s, level, probe);
        }
        warm(s, b.warmth());

        double dx = player.x - c.x;
        double dy = player.y + PLAYER_BODY_HEIGHT - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > DESPAWN_DISTANCE) {
            c.removed = true;
            return;
        }
        if (activity <= NIGHT_ACTIVITY && (c.age + c.serial) % HIDE_CHECK_TICKS == 0 && hidden(c, player)) {
            // De noche o con lluvia, fuera de vista, se va (F4).
            c.removed = true;
            return;
        }
        if (s.mode != ButterflyState.Mode.FLEE && threatened(c, s, b, player, dist)) {
            startFlee(c, s, b);
        }

        switch (s.mode) {
            case DRIFT -> drift(c, s, b, level, probe);
            case SEEK -> seek(c, s, b, level);
            case FEED -> feed(c, s, b, level);
            case BASK -> bask(c, s, b, level, probe);
            case PUDDLE -> puddle(c, s, b, level);
            case ROOST -> roost(c, s, b, level, player);
            case FLEE -> flee(c, s, b, level, player);
            case COURT -> ButterflyCourtship.tickCourt(c, s, b, level);
        }
        wings(c, s, b);
        posture(c, s, b);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- sentidos

    private static void sense(Creature c, ButterflyState s, Level level, GroundProbe probe) {
        CURSOR.set(c.x, c.y, c.z);
        s.sunny = level.isDay() && level.canSeeSky(CURSOR)
                && level.getBrightness(LightLayer.SKY, CURSOR) >= c.species.butterfly().warmth().skyLight();
        if (!s.perched) {
            double ground = probe.surfaceY(level, c.x, c.z, c.y, c.y - 16.0);
            if (Double.isNaN(ground)) {
                // Agua o nada debajo: el heightmap que si llega al cliente (MOTION_BLOCKING) cuenta el agua como superficie.
                ground = Math.min(c.y, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(c.x), Mth.floor(c.z)));
            }
            s.groundY = ground;
        }
        if ((c.age + c.serial) % BIOME_TICKS < SENSE_TICKS) {
            // Biome.getBaseTemperature existe en 1.20.1 (FlyerSpawner ya la usa).
            s.coldBiome = level.getBiome(CURSOR).value().getBaseTemperature() < s.v.minTemperature();
        }
    }

    /** Calor: sube posada al sol, baja en sombra (el doble en un bioma bajo su temperatura minima). En vuelo al sol no cambia. */
    private static void warm(ButterflyState s, SpeciesDef.Warmth w) {
        if (s.sunny) {
            if (s.perched) {
                s.warmth += w.sunGain();
            }
        } else {
            s.warmth -= w.shadeLoss() * (s.coldBiome ? w.coldFactor() : 1f);
        }
        s.warmth = Mth.clamp(s.warmth, 0f, 1f);
    }

    private static boolean threatened(Creature c, ButterflyState s, SpeciesDef.Butterfly b, PlayerSense player, float dist) {
        float crouch = player.crouching ? CROUCH_FACTOR : 1f;
        float panic = c.species.pace().panicRadius() / s.boldness * crouch;
        if (dist < panic) {
            return true;
        }
        if (player.speed < PlayerSense.STILL_SPEED) {
            return false;
        }
        float alert = (player.speed > RUN_SPEED ? b.alertRunRadius() : c.species.pace().alertRadius()) / s.boldness * crouch;
        return dist < alert;
    }

    /** Lejos o fuera del cono de vision del jugador (sin rayo: alcanza para irse de a poco). */
    private static boolean hidden(Creature c, PlayerSense player) {
        double dx = c.x - player.x;
        double dz = c.z - player.z;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > HIDDEN_DISTANCE) {
            return true;
        }
        return d > 1e-3 && (dx * player.lookX + dz * player.lookZ) / d < VIEW_HALF_ANGLE_COS;
    }

    // ---------------------------------------------------------------- estados

    private static void drift(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, GroundProbe probe) {
        if (s.perched) {
            takeOff(c, s);
        }
        s.goalHeading = Angles.wrap(s.goalHeading + DRIFT_TURN_NOISE * Noise.smooth(c.noiseSeed + 53L, c.age * 0.05f));
        fly(c, s, b, level, s.goalHeading, s.v.cruise(), s.groundY + altitude(c, s), 1f, true);
        if (s.warmth < b.warmth().flyMin()) {
            startBask(c, s, b, level, probe);
            return;
        }
        if (--s.ticks <= 0) {
            decide(c, s, b, level, probe);
        }
    }

    private static void decide(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, GroundProbe probe) {
        if (c.activity < ROOST_ACTIVITY) {
            startRoost(c, s);
        } else if (s.warmth < b.warmth().flyMin()
                || (level.getDayTime() % DAY_TICKS < DAWN_TICKS && s.warmth < DAWN_BASK_WARMTH)) {
            startBask(c, s, b, level, probe);
        } else if (c.rng.nextFloat() < PUDDLE_CHANCE * (s.male ? 1f : FEMALE_PUDDLE_SHARE) && findPuddle(c, s, level)) {
            s.mode = ButterflyState.Mode.PUDDLE;
            s.ticks = PUDDLE_MIN + c.rng.nextInt(PUDDLE_EXTRA);
        } else {
            s.mode = ButterflyState.Mode.SEEK;
            s.hasTarget = false;
            s.ticks = 0;
        }
    }

    private static void seek(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        if (!s.hasTarget) {
            if (!findFood(c, s, b, level)) {
                if (s.v.fruit() && findRoostBlock(c, s, level, b.diet().fruitRoost(), b.diet().radius())) {
                    // La frutera sin fruta cerca se posa en hojas de jungla a esperar.
                    s.mode = ButterflyState.Mode.ROOST;
                    s.roostSearch = 0;
                    s.ticks = DAY_REST_MIN + c.rng.nextInt(DAY_REST_EXTRA);
                    return;
                }
                s.mode = ButterflyState.Mode.DRIFT;
                s.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
                return;
            }
            s.ticks = 0;
        }
        s.ticks++;
        if (s.ticks > SEEK_TIMEOUT || (s.ticks % TARGET_CHECK_TICKS == 0 && !targetStillFood(s, b, level))) {
            remember(s, s.tx, s.ty, s.tz);
            s.hasTarget = false;
            s.mode = ButterflyState.Mode.DRIFT;
            s.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
            return;
        }
        if (approach(c, s, b, level)) {
            perch(c, s, s.tx, s.ty, s.tz, s.targetNormal);
            s.mode = ButterflyState.Mode.FEED;
            boolean fruit = s.v.fruit();
            int min = fruit ? b.diet().fruitFeedMin() : b.diet().feedMin();
            int max = fruit ? b.diet().fruitFeedMax() : b.diet().feedMax();
            s.ticks = Math.round((min + c.rng.nextInt(max - min + 1)) * s.restlessness);
        }
    }

    private static void feed(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        s.feeding = true;
        if (--s.ticks <= 0 || c.rng.nextFloat() < FEED_LEAVE_PER_TICK
                || (c.age % TARGET_CHECK_TICKS == 0 && !targetStillFood(s, b, level))) {
            s.feeding = false;
            remember(s, s.tx, s.ty, s.tz);
            s.hasTarget = false;
            takeOff(c, s);
            s.mode = ButterflyState.Mode.DRIFT;
            s.ticks = driftTicks(c, s);
        }
    }

    private static void startBask(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, GroundProbe probe) {
        s.mode = ButterflyState.Mode.BASK;
        s.ticks = BASK_MIN + c.rng.nextInt(BASK_EXTRA);
        s.shiverTicks = 0;
        if (s.perched) {
            s.hasTarget = false;
            return;
        }
        if (!findBaskSpot(c, s, level)) {
            // Sin lugar al sol: baja a donde esta.
            double ground = probe.surfaceY(level, c.x, c.z, c.y, c.y - 16.0);
            if (Double.isNaN(ground)) {
                s.mode = ButterflyState.Mode.DRIFT;
                s.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
                return;
            }
            s.tx = c.x;
            s.ty = ground;
            s.tz = c.z;
            s.targetNormal = Surfaces.UP;
            s.hasTarget = true;
        }
    }

    private static void bask(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, GroundProbe probe) {
        if (!s.perched) {
            if (!s.hasTarget || approach(c, s, b, level)) {
                perch(c, s, s.hasTarget ? s.tx : c.x, s.hasTarget ? s.ty : c.y, s.hasTarget ? s.tz : c.z,
                        s.hasTarget ? s.targetNormal : Surfaces.UP);
                if (s.coldBiome || s.warmth < b.warmth().flyMin() * 0.5f) {
                    // Hace frio: tirita al empezar (microaleteo para calentar los musculos).
                    s.shiverTicks = SHIVER_TICKS;
                }
            }
            return;
        }
        if (s.shiverTicks > 0) {
            s.shiverTicks--;
        }
        if (c.activity < ROOST_ACTIVITY) {
            // Cae la tarde mientras se asolea: cierra las alas y se queda.
            s.mode = ButterflyState.Mode.ROOST;
            s.ticks = 0;
            return;
        }
        if (--s.ticks <= 0 && s.warmth > b.warmth().flyMin()) {
            s.hasTarget = false;
            takeOff(c, s);
            s.mode = ButterflyState.Mode.DRIFT;
            s.ticks = driftTicks(c, s);
        }
    }

    private static void puddle(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        if (!s.perched) {
            if (approach(c, s, b, level)) {
                perch(c, s, s.tx, s.ty, s.tz, Surfaces.UP);
            }
            return;
        }
        if (--s.ticks <= 0 || c.activity < ROOST_ACTIVITY) {
            s.hasTarget = false;
            takeOff(c, s);
            s.mode = ButterflyState.Mode.DRIFT;
            s.ticks = driftTicks(c, s);
        }
    }

    private static void startRoost(Creature c, ButterflyState s) {
        s.mode = ButterflyState.Mode.ROOST;
        s.roostSearch = 0;
        s.hasTarget = false;
        s.leaving = false;
        s.ticks = 0;
    }

    private static void roost(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, PlayerSense player) {
        if (s.perched) {
            if (s.ticks > 0) {
                s.ticks--;
            }
            if (s.ticks <= 0 && c.activity >= WAKE_ACTIVITY) {
                s.hasTarget = false;
                takeOff(c, s);
                s.mode = ButterflyState.Mode.DRIFT;
                s.ticks = driftTicks(c, s);
            }
            return;
        }
        if (s.leaving) {
            // Sin refugio: se aleja planeando y desaparece fuera de vista.
            float away = (float) Math.atan2(c.z - player.z, c.x - player.x);
            fly(c, s, b, level, away, s.v.cruise(), s.groundY + altitude(c, s), 0.5f, true);
            if (hidden(c, player)) {
                c.removed = true;
            }
            return;
        }
        if (!s.hasTarget) {
            for (int i = 0; i < ROOST_SAMPLES_PER_TICK && !s.hasTarget; i++) {
                findCover(c, s, level);
            }
            if (!s.hasTarget) {
                fly(c, s, b, level, s.goalHeading, s.v.cruise(), s.groundY + altitude(c, s), 1f, true);
                if (++s.roostSearch >= ROOST_GIVE_UP) {
                    s.leaving = true;
                }
                if (c.activity >= WAKE_ACTIVITY) {
                    s.mode = ButterflyState.Mode.DRIFT;
                    s.ticks = driftTicks(c, s);
                }
                return;
            }
        }
        if (approach(c, s, b, level)) {
            perch(c, s, s.tx, s.ty, s.tz, s.targetNormal);
        }
    }

    private static void startFlee(Creature c, ButterflyState s, SpeciesDef.Butterfly b) {
        if (s.mode == ButterflyState.Mode.COURT) {
            ButterflyCourtship.release(c);
        }
        if (s.perched) {
            takeOff(c, s);
        }
        s.feeding = false;
        s.hasTarget = false;
        s.mode = ButterflyState.Mode.FLEE;
        s.ticks = b.flight().fleeMin() + c.rng.nextInt(b.flight().fleeMax() - b.flight().fleeMin() + 1);
        s.courtBaseY = c.y;
    }

    private static void flee(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, PlayerSense player) {
        float away = (float) Math.atan2(c.z - player.z, c.x - player.x);
        SpeciesDef.ButterflyFlight f = b.flight();
        double top = s.groundY + s.v.altitudeMax() + FLEE_CLIMB;
        double goalY = Math.min(s.courtBaseY + FLEE_CLIMB, top);
        fly(c, s, b, level, away, s.v.cruise() * f.fleeFactor(), goalY, f.fleeZigzag() / f.zigzag(), false);
        if (--s.ticks <= 0) {
            s.mode = ButterflyState.Mode.DRIFT;
            s.ticks = driftTicks(c, s);
            s.goalHeading = c.heading;
        }
    }

    // ---------------------------------------------------------------- vuelo

    /**
     * Un tick de vuelo hacia goalHeading a goalSpeed y a la altura goalY. zigzagScale escala el zigzag (0 cerca del destino); con
     * allowGlide puede cortar el aleteo y planear un rato (segun la variedad).
     */
    static void fly(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level, float goalHeading, float goalSpeed,
                    double goalY, float zigzagScale, boolean allowGlide) {
        SpeciesDef.ButterflyFlight f = b.flight();
        if (--s.zigzagTicks <= 0) {
            s.zigzagTicks = f.zigzagMin() + c.rng.nextInt(f.zigzagMax() - f.zigzagMin() + 1);
            float erratic = s.v.glide() <= ERRATIC_GLIDE ? ERRATIC_ZIGZAG : 1f;
            s.zigzagOffset = (c.rng.nextFloat() * 2f - 1f) * f.zigzag() * erratic;
        }
        float wander = HEADING_NOISE * Noise.smooth(c.noiseSeed + 401L, c.age * HEADING_NOISE_RATE);
        float desired = goalHeading + (s.zigzagOffset + wander) * zigzagScale;
        if (s.turnCooldown > 0) {
            s.turnCooldown--;
        } else if (blockedAhead(c, level)) {
            float side = c.rng.nextBoolean() ? 1f : -1f;
            float turn = Mth.lerp(c.rng.nextFloat(), f.collisionTurnMin(), f.collisionTurnMax()) * side;
            c.heading = Angles.wrap(c.heading + turn);
            s.goalHeading = c.heading;
            s.turnCooldown = COLLISION_COOLDOWN;
        }
        float turn = Mth.clamp(Angles.wrap(desired - c.heading), -f.turnMax(), f.turnMax());
        c.heading = Angles.wrap(c.heading + turn);

        if (allowGlide) {
            if (s.glideTicks > 0) {
                s.glideTicks--;
            } else if (c.rng.nextFloat() < s.v.glide() * GLIDE_START_PER_TICK) {
                s.glideTicks = GLIDE_MIN + c.rng.nextInt(GLIDE_EXTRA);
            }
        } else {
            s.glideTicks = 0;
        }
        // Impulso con la fase: empuja en la bajada y afloja en la subida (promedio cero en el ciclo).
        float frac = (float) (s.wingPhase - Math.floor(s.wingPhase));
        float down = b.wings().downstroke();
        float pulse = s.flap * f.pulse() * (frac < down ? 1f : -down / (1f - down));
        s.flySpeed += (goalSpeed - s.flySpeed) * f.speedSmoothing();
        float speed = s.flySpeed * (1f + pulse);

        float climb = Mth.clamp((float) (goalY - c.y) * CLIMB_GAIN, -MAX_CLIMB, MAX_CLIMB);
        if (s.glideTicks > 0) {
            climb = Math.min(climb, -GLIDE_SINK);
        }
        s.vy += (climb - s.vy) * VERTICAL_SMOOTHING;
        s.vx = Mth.cos(c.heading) * speed;
        s.vz = Mth.sin(c.heading) * speed;
        move(c, s, level);
    }

    private static void move(Creature c, ButterflyState s, Level level) {
        double nx = c.x + s.vx;
        double nz = c.z + s.vz;
        double ny = c.y + s.vy;
        if (solidAt(level, nx, c.y, nz)) {
            // Choque de frente: se queda y gira; el cerebro elige otro rumbo en el proximo tick.
            nx = c.x;
            nz = c.z;
            c.heading = Angles.wrap(c.heading + Angles.HALF_PI + c.rng.nextFloat() * Angles.HALF_PI);
            s.goalHeading = c.heading;
            s.flySpeed *= 0.5f;
        }
        if (s.vy > 0f && solidAt(level, nx, ny + 0.1, nz)) {
            ny = c.y;
            s.vy = 0f;
        }
        double floor = s.groundY + MIN_CLEARANCE;
        if (ny < floor && !s.hasTarget) {
            ny = Math.max(ny, Math.min(floor, c.y + MAX_CLIMB));
            s.vy = Math.max(s.vy, 0f);
        }
        if (solidAt(level, nx, ny, nz)) {
            ny = c.y;
            s.vy = 0f;
        }
        c.x = nx;
        c.y = ny;
        c.z = nz;
        c.speed = Mth.sqrt(s.vx * s.vx + s.vz * s.vz);
    }

    private static boolean blockedAhead(Creature c, Level level) {
        float cos = Mth.cos(c.heading);
        float sin = Mth.sin(c.heading);
        for (float ahead : PROBE_AHEAD) {
            if (solidAt(level, c.x + cos * ahead, c.y, c.z + sin * ahead)) {
                return true;
            }
        }
        return false;
    }

    private static boolean solidAt(Level level, double x, double y, double z) {
        CURSOR.set(x, y, z);
        BlockState state = level.getBlockState(CURSOR);
        if (!state.getFluidState().isEmpty()) {
            return true;
        }
        return !state.isAir() && !state.getCollisionShape(level, CURSOR).isEmpty();
    }

    /** Altura objetivo sobre el suelo: la preferida del individuo, con un vaiven lento de ruido. */
    private static float altitude(Creature c, ButterflyState s) {
        float t = Mth.clamp(s.altitudePref + ALTITUDE_WANDER * Noise.smooth(c.noiseSeed + 77L, c.age * ALTITUDE_RATE), 0f, 1f);
        return Mth.lerp(t, s.v.altitudeMin(), s.v.altitudeMax());
    }

    /** Vuela hacia el destino frenando al llegar; true cuando ya esta encima (y se posa). */
    private static boolean approach(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        float stance = stance(c);
        double gx = s.tx + Surfaces.NX[s.targetNormal] * stance;
        double gy = s.ty + Surfaces.NY[s.targetNormal] * stance;
        double gz = s.tz + Surfaces.NZ[s.targetNormal] * stance;
        double dx = gx - c.x;
        double dy = gy - c.y;
        double dz = gz - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < LAND_DISTANCE) {
            return true;
        }
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
        float heading = horizontal > 1e-4f ? (float) Math.atan2(dz, dx) : c.heading;
        float speed = s.v.cruise() * Mth.clamp(dist / ARRIVAL_DISTANCE, ARRIVAL_MIN_SPEED, 1f);
        float zig = Mth.clamp(dist / (2f * ARRIVAL_DISTANCE), 0f, 1f);
        boolean far = dist > 2f * ARRIVAL_DISTANCE;
        if (dist < ARRIVAL_DISTANCE) {
            // Ultimo tramo: se acomoda en linea recta (sin pasar de largo) y sin chocar contra lo que buscaba.
            float step = Math.min(speed, dist);
            c.x += dx / dist * step;
            c.y += dy / dist * step;
            c.z += dz / dist * step;
            if (horizontal > 1e-3f) {
                c.heading = Angles.wrap(c.heading + Mth.clamp(Angles.wrap(heading - c.heading), -0.3f, 0.3f));
            }
            s.vx = (float) (dx / dist * step);
            s.vy = (float) (dy / dist * step);
            s.vz = (float) (dz / dist * step);
            s.glideTicks = 0;
            return false;
        }
        fly(c, s, b, level, heading, speed, gy, zig, far);
        return false;
    }

    // ---------------------------------------------------------------- posarse

    private static float stance(Creature c) {
        return c.species.anatomy().stanceHeight() * c.size;
    }

    /** Se posa en el punto de contacto (x, y, z) de la cara con esa normal: el centro del cuerpo queda a su altura de posada. */
    private static void perch(Creature c, ButterflyState s, double x, double y, double z, int normal) {
        float stance = stance(c);
        c.x = x + Surfaces.NX[normal] * stance;
        c.y = y + Surfaces.NY[normal] * stance;
        c.z = z + Surfaces.NZ[normal] * stance;
        if (normal != Surfaces.UP && normal != Surfaces.DOWN) {
            // En una pared descansa con la cabeza hacia arriba (rumbo de +90 grados en el plano de la pared).
            c.heading = Angles.HALF_PI + (c.rng.nextFloat() * 2f - 1f) * WALL_HEADING_JITTER;
        } else if (normal == Surfaces.DOWN) {
            c.heading = c.rng.nextFloat() * Angles.TAU - Angles.PI;
        }
        c.normal = normal;
        c.transitionTicks = TRANSITION_TICKS;
        s.perched = true;
        s.vx = 0f;
        s.vy = 0f;
        s.vz = 0f;
        s.flySpeed = 0f;
        s.glideTicks = 0;
        s.groundY = normal == Surfaces.UP ? y : s.groundY;
    }

    private static void takeOff(Creature c, ButterflyState s) {
        if (!s.perched) {
            return;
        }
        int normal = c.normal;
        // Sale despegandose de la superficie; el rumbo horizontal es el adelante actual aplanado (o al azar si miraba arriba).
        float fx = c.forward[0];
        float fz = c.forward[2];
        c.heading = fx * fx + fz * fz > 1e-4f ? (float) Math.atan2(fz, fx) : c.rng.nextFloat() * Angles.TAU - Angles.PI;
        if (normal != Surfaces.UP) {
            c.heading = (float) Math.atan2(Surfaces.NZ[normal], Surfaces.NX[normal]);
            if (normal == Surfaces.DOWN) {
                c.heading = c.rng.nextFloat() * Angles.TAU - Angles.PI;
            }
        }
        c.x += Surfaces.NX[normal] * 0.05;
        c.y += Surfaces.NY[normal] * 0.05;
        c.z += Surfaces.NZ[normal] * 0.05;
        c.normal = Surfaces.UP;
        c.transitionTicks = TRANSITION_TICKS;
        s.perched = false;
        s.feeding = false;
        s.vy = TAKEOFF_LIFT;
        s.flySpeed = s.v.cruise() * 0.5f;
        s.goalHeading = c.heading;
        s.groundY = Math.min(s.groundY, c.y - MIN_CLEARANCE);
    }

    // ---------------------------------------------------------------- busquedas (sin cache, con getBlockState)

    /** SEEK: muestras al azar en el radio contra la dieta; se queda con la mas cercana que no este en la memoria. */
    private static boolean findFood(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        SpeciesDef.Diet diet = b.diet();
        double bestSq = Double.MAX_VALUE;
        boolean found = false;
        for (int i = 0; i < diet.samples(); i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * diet.radius());
            int y = Mth.floor(s.groundY + (c.rng.nextFloat() * 2f - 1f) * SEEK_VERTICAL);
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * diet.radius());
            SCAN.set(x, y, z);
            BlockState state = level.getBlockState(SCAN);
            if (!(s.v.fruit() ? diet.fruit().test(state) : diet.flowers().test(state))) {
                continue;
            }
            if (state.hasProperty(DoublePlantBlock.HALF) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER) {
                // Flor alta: se posa en la mitad de arriba.
                SCAN.set(x, y + 1, z);
                state = level.getBlockState(SCAN);
                y++;
            }
            if (inMemory(s, x, y, z)) {
                continue;
            }
            double dx = x + 0.5 - c.x;
            double dy = y + 0.5 - c.y;
            double dz = z + 0.5 - c.z;
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq < bestSq) {
                bestSq = dSq;
                // Se apoya en la forma visible (getShape), no en la colision: las flores no tienen.
                VoxelShape shape = state.getShape(level, SCAN);
                double top = shape.isEmpty() ? FLOWER_DEFAULT_TOP : shape.max(Direction.Axis.Y);
                s.tx = x + 0.5 + (c.rng.nextFloat() * 2f - 1f) * TARGET_JITTER;
                s.ty = y + top;
                s.tz = z + 0.5 + (c.rng.nextFloat() * 2f - 1f) * TARGET_JITTER;
                s.targetNormal = Surfaces.UP;
                found = true;
            }
        }
        s.hasTarget = found;
        return found;
    }

    private static boolean targetStillFood(ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        SCAN.set(s.tx, s.ty - 0.01, s.tz);
        BlockState state = level.getBlockState(SCAN);
        return s.v.fruit() ? b.diet().fruit().test(state) : b.diet().flowers().test(state);
    }

    private static boolean findBaskSpot(Creature c, ButterflyState s, Level level) {
        for (int i = 0; i < BASK_SAMPLES; i++) {
            int x = Mth.floor(c.x) + c.rng.nextInt(2 * BASK_RADIUS + 1) - BASK_RADIUS;
            int z = Mth.floor(c.z) + c.rng.nextInt(2 * BASK_RADIUS + 1) - BASK_RADIUS;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - c.y) > BASK_RADIUS) {
                continue;
            }
            SCAN.set(x, top - 1, z);
            BlockState state = level.getBlockState(SCAN);
            if (!state.isCollisionShapeFullBlock(level, SCAN) || !state.getFluidState().isEmpty()) {
                continue;
            }
            SCAN.set(x, top, z);
            if (!level.canSeeSky(SCAN)) {
                continue;
            }
            s.tx = x + 0.5;
            s.ty = top;
            s.tz = z + 0.5;
            s.targetNormal = Surfaces.UP;
            s.hasTarget = true;
            return true;
        }
        s.hasTarget = false;
        return false;
    }

    private static boolean findPuddle(Creature c, ButterflyState s, Level level) {
        Creature other = ButterflyCourtship.nearbyPuddler(c, PUDDLE_JOIN_RADIUS);
        if (other != null) {
            int group = ButterflyCourtship.countPuddlers(other, PUDDLE_JOIN_RADIUS);
            if (group < PUDDLE_GROUP_MAX) {
                // Se junta con las que ya estan: alrededor de la primera, separadas 0.25.
                float angle = c.rng.nextFloat() * Angles.TAU;
                float r = PUDDLE_SPACING * (1 + group / 2);
                s.tx = other.x + Mth.cos(angle) * r;
                s.ty = other.butterfly.groundY;
                s.tz = other.z + Mth.sin(angle) * r;
                s.targetNormal = Surfaces.UP;
                s.hasTarget = true;
                return true;
            }
        }
        for (int i = 0; i < PUDDLE_SAMPLES; i++) {
            int x = Mth.floor(c.x) + c.rng.nextInt(2 * PUDDLE_RADIUS + 1) - PUDDLE_RADIUS;
            int z = Mth.floor(c.z) + c.rng.nextInt(2 * PUDDLE_RADIUS + 1) - PUDDLE_RADIUS;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            SCAN.set(x, top - 1, z);
            if (!isPuddleGround(level.getBlockState(SCAN))) {
                continue;
            }
            if (!waterNear(level, x, top - 1, z)) {
                continue;
            }
            s.tx = x + 0.5;
            s.ty = top;
            s.tz = z + 0.5;
            s.targetNormal = Surfaces.UP;
            s.hasTarget = true;
            return true;
        }
        return false;
    }

    private static boolean isPuddleGround(BlockState state) {
        return state.is(BlockTags.SAND) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.MUD) || state.is(Blocks.GRAVEL);
    }

    private static boolean waterNear(Level level, int x, int y, int z) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -PUDDLE_WATER_RADIUS; dx <= PUDDLE_WATER_RADIUS; dx++) {
                for (int dz = -PUDDLE_WATER_RADIUS; dz <= PUDDLE_WATER_RADIUS; dz++) {
                    SCAN.set(x + dx, y + dy, z + dz);
                    if (level.getFluidState(SCAN).is(FluidTags.WATER)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Refugio: un bloque al azar a 8 en 3D que sea hoja, tronco o tenga techo; se posa en una cara libre (cualquiera). */
    private static void findCover(Creature c, ButterflyState s, Level level) {
        int x = Mth.floor(c.x) + c.rng.nextInt(2 * ROOST_RADIUS + 1) - ROOST_RADIUS;
        int y = Mth.floor(c.y) + c.rng.nextInt(2 * ROOST_RADIUS + 1) - ROOST_RADIUS;
        int z = Mth.floor(c.z) + c.rng.nextInt(2 * ROOST_RADIUS + 1) - ROOST_RADIUS;
        SCAN.set(x, y, z);
        BlockState state = level.getBlockState(SCAN);
        if (state.isAir() || !state.isCollisionShapeFullBlock(level, SCAN)) {
            return;
        }
        boolean cover = state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
        int face = c.rng.nextInt(6);
        for (int n = 0; n < 6; n++) {
            int normal = (face + n) % 6;
            int ax = x + (int) Surfaces.NX[normal];
            int ay = y + (int) Surfaces.NY[normal];
            int az = z + (int) Surfaces.NZ[normal];
            SCAN.set(ax, ay, az);
            if (!level.getBlockState(SCAN).isAir()) {
                continue;
            }
            if (!cover && !hasRoof(level, ax, ay, az)) {
                continue;
            }
            setFaceTarget(c, s, x, y, z, normal);
            return;
        }
    }

    /** Frutera: hojas de jungla (o lo que diga fruit_roost) cerca, con la cara de arriba libre. */
    private static boolean findRoostBlock(Creature c, ButterflyState s, Level level,
                                          java.util.function.Predicate<BlockState> blocks, float radius) {
        for (int i = 0; i < BASK_SAMPLES; i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * radius);
            int y = Mth.floor(c.y + (c.rng.nextFloat() * 2f - 1f) * SEEK_VERTICAL);
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * radius);
            SCAN.set(x, y, z);
            if (!blocks.test(level.getBlockState(SCAN))) {
                continue;
            }
            SCAN.set(x, y + 1, z);
            if (!level.getBlockState(SCAN).isAir()) {
                continue;
            }
            setFaceTarget(c, s, x, y, z, Surfaces.UP);
            return true;
        }
        return false;
    }

    private static void setFaceTarget(Creature c, ButterflyState s, int x, int y, int z, int normal) {
        // Punto de contacto sobre la cara, con un corrimiento al azar dentro de ella.
        float u = (c.rng.nextFloat() - 0.5f) * 0.6f;
        float w = (c.rng.nextFloat() - 0.5f) * 0.6f;
        double px = x + 0.5 + Surfaces.NX[normal] * 0.5;
        double py = y + 0.5 + Surfaces.NY[normal] * 0.5;
        double pz = z + 0.5 + Surfaces.NZ[normal] * 0.5;
        int axis = Surfaces.axisOf(normal);
        if (axis != 0) {
            px += u;
        }
        if (axis != 1) {
            py += axis == 0 ? u : w;
        }
        if (axis != 2) {
            pz += w;
        }
        s.tx = px;
        s.ty = py;
        s.tz = pz;
        s.targetNormal = normal;
        s.hasTarget = true;
    }

    private static boolean hasRoof(Level level, int x, int y, int z) {
        for (int dy = 1; dy <= ROOST_ROOF_SCAN; dy++) {
            SCAN.set(x, y + dy, z);
            if (!level.getBlockState(SCAN).isAir()) {
                return true;
            }
        }
        return false;
    }

    private static boolean inMemory(ButterflyState s, int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        for (long remembered : s.memory) {
            if (remembered == key) {
                return true;
            }
        }
        return false;
    }

    private static void remember(ButterflyState s, double x, double y, double z) {
        if (s.memory.length == 0) {
            return;
        }
        s.memory[s.memoryNext] = BlockPos.asLong(Mth.floor(x), Mth.floor(y - 0.01), Mth.floor(z));
        s.memoryNext = (s.memoryNext + 1) % s.memory.length;
    }

    private static int driftTicks(Creature c, ButterflyState s) {
        return Math.round((DRIFT_MIN + c.rng.nextInt(DRIFT_EXTRA)) * s.restlessness);
    }

    // ---------------------------------------------------------------- alas y postura

    /** Frecuencia suavizada (no rompe la fase), fase continua y mezcla aleteo / pose quieta segun el modo. */
    private static void wings(Creature c, ButterflyState s, SpeciesDef.Butterfly b) {
        SpeciesDef.ButterflyWings w = b.wings();
        float hzFactor = 1f;
        float flapTarget;
        float holdTarget = w.glide();
        float amplitude = 1f;
        if (s.perched) {
            flapTarget = 0f;
            switch (s.mode) {
                case FEED -> {
                    flapTarget = 1f;
                    hzFactor = w.feedFreq();
                    amplitude = w.feedAmplitude();
                    holdTarget = w.rest();
                }
                case BASK -> holdTarget = w.bask();
                case PUDDLE -> holdTarget = PUDDLE_SWING_MID + PUDDLE_SWING * Noise.smooth(c.noiseSeed + 991L, c.age * PUDDLE_SWING_RATE);
                default -> holdTarget = w.rest();
            }
            if (s.shiverTicks > 0) {
                flapTarget = 1f;
                hzFactor = SHIVER_FREQ;
                amplitude = SHIVER_AMPLITUDE;
                holdTarget = w.bask();
            }
        } else {
            flapTarget = s.glideTicks > 0 ? 0f : 1f;
            if (s.mode == ButterflyState.Mode.COURT) {
                hzFactor = b.courtship().freqFactor();
            } else if (s.mode == ButterflyState.Mode.FLEE) {
                hzFactor = FLEE_FREQ;
            }
        }
        s.flapHz += (s.baseHz * hzFactor - s.flapHz) * w.freqSmoothing();
        s.wingPhase += s.flapHz / TICKS_PER_SECOND;
        s.flap += (flapTarget - s.flap) * FLAP_BLEND_RATE;
        s.holdAngle += (holdTarget - s.holdAngle) * HOLD_EASE;
        s.amplitudeScale += (amplitude - s.amplitudeScale) * HOLD_EASE;
    }

    /** El abdomen cuelga con inclinacion leve que sube en la bajada del ala (F2). */
    private static void posture(Creature c, ButterflyState s, SpeciesDef.Butterfly b) {
        float frac = (float) (s.wingPhase - Math.floor(s.wingPhase));
        float down = b.wings().downstroke();
        float bump = frac < down ? 4f * (frac / down) * (1f - frac / down) : 0f;
        float target = ABDOMEN_REST + ABDOMEN_FLAP * s.flap * s.amplitudeScale * bump;
        c.abdomenPitch += (target - c.abdomenPitch) * POSTURE_EASE;
        c.headPitch += (-c.abdomenPitch * 0.3f - c.headPitch) * POSTURE_EASE;
        c.surfaceBlend = 1f;
    }
}
