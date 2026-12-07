package com.tinywildlife.creature;

import com.tinywildlife.client.DragonflySounds;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.population.SpatialGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cerebro de la libelula (LIBELULA_PROMPTS F3). Reusa de ButterflyBrain el arranque, el posado, el despegue y la reaccion al jugador
 * (mismo ButterflyState); lo propio esta en DragonflyState. Estados: PERCH, SALLY, PATROL, HOVER, CHASE, OVIPOSIT, GUARD, FLEE.
 *
 * Vuelo propio: la velocidad persigue la buscada con accel (0.4) y frena con brake (0.6, en seco); giro maximo 0.25 rad/tick en
 * patrulla y 0.45 en caza y persecucion; altura relativa a la superficie de MOTION_BLOCKING (cuenta el agua); sin pathfinding: 3
 * puntos al frente y, si hay algo, sube y gira. Persecuciones: CHASE_SLOTS con validacion (maxChases a la vez). Pareja de guardia con
 * validacion en los dos sentidos. Sin asignaciones por tick.
 */
final class DragonflyBrain {
    private static final int SENSE_TICKS = 5;
    private static final int SOCIAL_TICKS = 10;
    private static final double DESPAWN_DISTANCE = 64.0;
    private static final float PLAYER_BODY_HEIGHT = 1.0f;
    /** Actividad desde la que es noche o lluvia (rain 0) y desde la que es de dia para poner. */
    private static final float NIGHT_ACTIVITY = 0.05f;
    private static final float DAY_ACTIVITY = 0.5f;
    /** Coseno de 65 grados: fuera de ese cono del jugador cuenta como fuera de vista. */
    private static final float VIEW_HALF_ANGLE_COS = 0.4226f;
    private static final int HIDE_CHECK_TICKS = 20;
    /** Al irse despues de poner: se elimina fuera de vista desde esta distancia (como el regreso del abejorro). */
    private static final float LEAVE_HIDDEN = 16f;
    private static final float LEAVE_LOOKAHEAD = 4f;

    // Vuelo.
    private static final float CLIMB_GAIN = 0.15f;
    private static final float MAX_CLIMB = 0.12f;
    private static final float VERTICAL_SMOOTHING = 0.35f;
    private static final float MIN_CLEARANCE = 0.2f;
    private static final float[] PROBE_AHEAD = {0.6f, 1.2f, 1.8f};
    private static final float AVOID_CLIMB = 1.2f;
    private static final float AVOID_TURN = 0.6f;
    private static final float BLOCKED_SPEED_FACTOR = 0.3f;
    /** Llegada: la velocidad buscada no supera dist * ARRIVE_GAIN; a FINAL_DISTANCE va derecho al punto sin pasarse. */
    private static final float ARRIVE_GAIN = 0.25f;
    private static final float ARRIVE_MIN_SPEED = 0.02f;
    private static final float FINAL_DISTANCE = 0.5f;
    private static final float FINAL_TURN = 0.3f;
    /** Altura del agua dentro de su bloque (la superficie que se ve). */
    private static final float WATER_TOP = 0.89f;

    // Suspension.
    private static final float HOVER_SWAY = 0.06f;
    private static final float HOVER_SWAY_RATE = 0.15f;
    private static final float HOVER_STEP = 0.03f;
    private static final float HOVER_SPEED = 0.03f;
    private static final float ALTITUDE_WANDER = 0.15f;
    private static final float ALTITUDE_RATE = 0.01f;
    private static final float ROOST_HOVER_HEIGHT = 0.6f;

    // Percha.
    private static final int PERCH_SAMPLES = 24;
    private static final float PERCH_RADIUS = 10f;
    private static final int PERCH_DOWN = 3;
    private static final int PERCH_UP = 4;
    private static final int STACK_MAX = 6;
    private static final float PERCH_JITTER = 0.1f;
    private static final double DEFAULT_TOP = 1.0;
    private static final float SETTLE_DISTANCE = 0.7f;
    private static final float SETTLE_UP = 0.15f;
    private static final int PERCH_RETRY_TICKS = 60;
    private static final float HOME_TOO_FAR = 24f;

    // Caza.
    private static final float CATCH_DISTANCE = 0.3f;
    private static final int SALLY_TIMEOUT = 80;
    private static final float SALLY_GIVE_UP_FACTOR = 1.6f;

    // Patrulla.
    private static final float END_REACHED = 0.6f;
    private static final int WATER_SAMPLES = 12;

    // Persecucion.
    private static final int MAX_SLOTS = 8;
    private static final float CHASE_LEAD_UP = 0.25f;
    private static final float CHASE_PITCH = 0.1f;
    private static final float CHASE_ROLL = 0.2f;
    private static final float CHASE_ROLL_RATE = 0.35f;
    private static final int CLATTER_MIN = 16;
    private static final int CLATTER_EXTRA = 9;
    /** El intruso cuenta como expulsado a esta distancia fuera del radio del territorio. */
    private static final float INTRUDER_ESCAPE = 2f;
    private static final int CHASED_EXTRA_TICKS = 10;
    private static final int CHASED_FLEE_CAP = 100;

    // Puesta y guardia.
    private static final int DIP_TICKS = 6;
    private static final float DIP_SURFACE = 0.06f;
    private static final float TOUCH_MARGIN = 0.1f;
    /** Bajada maxima por tick durante el toque (bl). */
    private static final float DIP_DROP = 0.12f;
    private static final float TIP_BACK = 0.6f;
    private static final float LAY_WANDER = 1.5f;
    private static final float LAY_WANDER_RATE = 0.02f;
    private static final float LAY_SPEED_FACTOR = 0.5f;
    private static final float EGG_REACHED = 1.0f;
    private static final int EGG_TRAVEL_TIMEOUT = 200;
    private static final float MALE_SEARCH_EXTRA = 9f;
    private static final float GUARD_DRIFT = 0.03f;
    private static final float GUARD_DRIFT_RATE = 0.02f;

    // Huida.
    private static final int FLEE_ZIG_MIN = 5;
    private static final int FLEE_ZIG_EXTRA = 4;
    private static final float FLEE_CLIMB = 1.0f;

    // Pose.
    private static final float SEGMENT_MAX_YAW = 0.5f;
    private static final float SEGMENT_EASE = 0.5f;
    private static final float PERCH_BODY_PITCH = 0.30f;
    /** Posada el abdomen sube un poco respecto del cuerpo (el cuerpo cabeceado lo deja algo caido). */
    private static final float PERCH_ABDOMEN_LIFT = 0.10f;
    private static final float FLIGHT_ABDOMEN = 0.02f;
    private static final float DIP_ABDOMEN = -0.5f;
    private static final float HEAD_COUNTER = 0.3f;
    private static final float BANK_GAIN = 3f;
    private static final float BANK_MAX = 0.3f;
    private static final float POSE_EASE = 0.25f;
    private static final float DIP_EASE = 0.6f;
    private static final float WING_BACK_EASE = 0.3f;
    private static final float HOVER_EASE = 0.2f;
    private static final float FLAP_BLEND_RATE = 0.35f;
    private static final float HOVER_HZ = 16f;
    private static final int TICKS_PER_SECOND = 20;

    private static final Creature[] NEIGHBOURS = new Creature[32];
    private static final Creature[] CHASE_SLOTS = new Creature[MAX_SLOTS];
    private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

    private DragonflyBrain() {
    }

    static void start(Creature c) {
        ButterflyBrain.start(c);
        ButterflyState s = c.butterfly;
        DragonflyState d = c.dragonfly;
        SpeciesDef.Dragonfly r = c.species.dragonfly();
        d.surfaceY = s.groundY;
        d.centerX = c.x;
        d.centerZ = c.z;
        d.preyTimer = between(c, r.hunt().preyEveryMin(), r.hunt().preyEveryMax());
        d.mode = DragonflyState.Mode.PERCH;
        d.perchSearch = 0;
        d.ticks = perchTicks(c, s, r);
        s.flySpeed = r.flight().patrolSpeed();
        java.util.Arrays.fill(d.history, c.heading);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe) {
        ButterflyState s = c.butterfly;
        DragonflyState d = c.dragonfly;
        SpeciesDef.Dragonfly r = c.species.dragonfly();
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
        c.prevAbdomenYaw = c.abdomenYaw;
        c.prevHeadPitch = c.headPitch;
        s.prevWingPhase = s.wingPhase;
        s.prevFlap = s.flap;
        s.prevHoldAngle = s.holdAngle;
        s.prevAmplitudeScale = s.amplitudeScale;
        System.arraycopy(d.segmentYaw, 0, d.prevSegmentYaw, 0, DragonflyState.SEGMENTS);
        d.prevRoll = d.roll;
        d.prevBodyPitch = d.bodyPitch;
        d.prevWingBack = d.wingBack;
        d.prevHover = d.hover;
        d.prevDip = d.dip;

        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }
        long now = level.getGameTime();
        WaterRipple.advance(now);
        if ((c.age + c.serial) % SENSE_TICKS == 0) {
            senseSurface(c, s, d, level, probe);
        }

        double dx = player.x - c.x;
        double dy = player.y + PLAYER_BODY_HEIGHT - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > DESPAWN_DISTANCE) {
            remove(c, d);
            return;
        }
        boolean night = activity <= NIGHT_ACTIVITY;
        boolean leaving = d.mode == DragonflyState.Mode.OVIPOSIT && d.leaving;
        if (night && !d.roosting && d.mode != DragonflyState.Mode.FLEE && !leaving) {
            startRoost(c, s, d, r, level);
        } else if (!night && d.roosting) {
            d.roosting = false;
        }
        if (d.roosting && (c.age + c.serial) % HIDE_CHECK_TICKS == 0 && hidden(c, player, r.flight().hiddenDistance())) {
            // De noche o con lluvia, posada y fuera de vista: se va.
            remove(c, d);
            return;
        }
        if (d.mode != DragonflyState.Mode.FLEE && !leaving && ButterflyBrain.threatened(c, s, b, player, dist)) {
            startFlee(c, s, d, r, b, null, 0);
        }
        if (!d.roosting && (c.age + c.serial) % SOCIAL_TICKS == 0) {
            social(c, s, d, r, b);
        }

        switch (d.mode) {
            case PERCH -> perch(c, s, d, r, level);
            case SALLY -> sally(c, s, d, r, level);
            case PATROL -> patrol(c, s, d, r, level);
            case HOVER -> hover(c, s, d, r, level);
            case CHASE -> chase(c, s, d, r, level);
            case OVIPOSIT -> oviposit(c, s, d, r, level, player);
            case GUARD -> guard(c, s, d, r, level);
            case FLEE -> flee(c, s, d, r, b, level, player);
        }
        if (c.removed) {
            return;
        }
        pose(c, s, d);
        wings(c, s, d, b);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- sentidos

    /**
     * Superficie de abajo con MOTION_BLOCKING (llega al cliente y cuenta el agua). Bajo un techo de hojas, el heightmap queda arriba:
     * ahi se usa la sonda de suelo.
     */
    private static void senseSurface(Creature c, ButterflyState s, DragonflyState d, Level level, GroundProbe probe) {
        if (s.perched) {
            return;
        }
        int bx = Mth.floor(c.x);
        int bz = Mth.floor(c.z);
        int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        if (h > c.y + 0.5) {
            double ground = probe.surfaceY(level, c.x, c.z, c.y, c.y - 16.0);
            if (!Double.isNaN(ground)) {
                d.surfaceY = ground;
                d.overWater = false;
                s.groundY = ground;
                return;
            }
        }
        SCAN.set(bx, h - 1, bz);
        d.overWater = level.getBlockState(SCAN).getFluidState().is(FluidTags.WATER);
        d.surfaceY = d.overWater ? h - 1 + WATER_TOP : h;
        s.groundY = d.surfaceY;
    }

    /** Altura buscada sobre la superficie: rango de agua o de tierra, segun lo de abajo, con la preferencia del individuo y ruido. */
    private static float altitude(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r) {
        float min = d.overWater ? r.flight().waterAltitudeMin() : s.v.altitudeMin();
        float max = d.overWater ? r.flight().waterAltitudeMax() : s.v.altitudeMax();
        float t = Mth.clamp(s.altitudePref + ALTITUDE_WANDER * Noise.smooth(c.noiseSeed + 77L, c.age * ALTITUDE_RATE), 0f, 1f);
        return Mth.lerp(t, min, max);
    }

    private static boolean hidden(Creature c, PlayerSense player, float distance) {
        double dx = c.x - player.x;
        double dz = c.z - player.z;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > distance) {
            return true;
        }
        return d > 1e-3 && (dx * player.lookX + dz * player.lookZ) / d < VIEW_HALF_ANGLE_COS;
    }

    /** Cada SOCIAL_TICKS, los machos: hembra poniendo cerca (guardia) o macho de su variedad en el territorio (persecucion). */
    private static void social(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, SpeciesDef.Butterfly b) {
        SpatialGrid grid = ButterflyCourtship.grid();
        if (grid == null || !d.territorial() || d.chasedBy != null) {
            return;
        }
        if (d.partner == null && (d.mode == DragonflyState.Mode.PERCH || d.mode == DragonflyState.Mode.PATROL)) {
            int n = grid.collect(c.x, c.y, c.z, r.guard().radius(), c.species, NEIGHBOURS);
            Creature female = null;
            for (int i = 0; i < n && female == null; i++) {
                Creature o = NEIGHBOURS[i];
                DragonflyState od = o.dragonfly;
                if (o != c && od != null && !o.removed && !od.male && o.variety == c.variety
                        && od.mode == DragonflyState.Mode.OVIPOSIT && !od.leaving && od.partner == null) {
                    female = o;
                }
            }
            clear(n);
            if (female != null) {
                d.partner = female;
                female.dragonfly.partner = c;
                startGuard(c, s, d);
                return;
            }
        }
        if (d.mode != DragonflyState.Mode.PERCH && d.mode != DragonflyState.Mode.PATROL && d.mode != DragonflyState.Mode.GUARD) {
            return;
        }
        if (activeChases() >= r.territory().maxChases()) {
            return;
        }
        int n = grid.collect(c.x, c.y, c.z, d.territoryRadius, c.species, NEIGHBOURS);
        Creature intruder = null;
        for (int i = 0; i < n && intruder == null; i++) {
            Creature o = NEIGHBOURS[i];
            DragonflyState od = o.dragonfly;
            if (o == c || od == null || o.removed || !od.male || o.variety != c.variety || od.chasedBy != null
                    || od.chaseTarget != null || od.mode == DragonflyState.Mode.FLEE || od.roosting) {
                continue;
            }
            double ox = o.x - d.centerX;
            double oz = o.z - d.centerZ;
            if (ox * ox + oz * oz < d.territoryRadius * d.territoryRadius) {
                intruder = o;
            }
        }
        clear(n);
        if (intruder != null) {
            startChase(c, s, d, r, b, intruder);
        }
    }

    // ---------------------------------------------------------------- percha

    private static void perch(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        if (s.perched) {
            if (d.roosting) {
                return;
            }
            d.ticks--;
            if (--d.preyTimer <= 0) {
                SpeciesDef.Hunt h = r.hunt();
                d.preyTimer = between(c, h.preyEveryMin(), h.preyEveryMax());
                d.prey.spawn(c.x, c.z, d.surfaceY, Mth.lerp(c.rng.nextFloat(), h.sallyMin(), h.sallyMax()),
                        Mth.lerp(c.rng.nextFloat(), h.preyHeightMin(), h.preyHeightMax()), c.rng);
                ButterflyBrain.takeOff(c, s);
                d.mode = DragonflyState.Mode.SALLY;
                d.sallyTicks = 0;
                return;
            }
            if (!d.male && c.activity >= DAY_ACTIVITY && (c.age + c.serial) % SOCIAL_TICKS == 0
                    && c.rng.nextFloat() < r.oviposit().chance() && startOviposit(c, s, d, r, level)) {
                return;
            }
            if (d.ticks <= 0) {
                if (d.territorial()) {
                    startPatrol(c, s, d, r, level);
                } else {
                    // La hembra cambia de percha.
                    ButterflyBrain.takeOff(c, s);
                    d.hasHome = findPerch(c, s, d, r, level);
                    d.ticks = perchTicks(c, s, r);
                }
            }
            return;
        }
        if (!d.hasHome) {
            if (--d.perchSearch <= 0) {
                d.perchSearch = PERCH_RETRY_TICKS;
                d.hasHome = findPerch(c, s, d, r, level);
            }
            if (!d.hasHome) {
                if (d.roosting) {
                    hoverAt(c, s, r, c.x, d.surfaceY + ROOST_HOVER_HEIGHT, c.z);
                } else {
                    startPatrol(c, s, d, r, level);
                }
                return;
            }
        }
        double gy = d.homeY + ButterflyBrain.stance(c) + SETTLE_UP;
        float dist = flyTo(c, s, d, r, level, d.homeX, gy, d.homeZ, r.flight().patrolSpeed(), r.flight().turnFast(), true, false);
        if (dist < SETTLE_DISTANCE) {
            SpeciesDef.Hunt h = r.hunt();
            startHover(c, d, d.homeX, gy, d.homeZ, between(c, h.settleMin(), h.settleMax()), DragonflyState.After.LAND);
        }
    }

    private static void land(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        SCAN.set(Mth.floor(d.homeX), Mth.floor(d.homeY - 0.01), Mth.floor(d.homeZ));
        if (!r.perches().test(level.getBlockState(SCAN))) {
            // La percha ya no esta (la rompieron): busca otra.
            d.hasHome = false;
            d.perchSearch = 0;
            d.mode = DragonflyState.Mode.PERCH;
            return;
        }
        ButterflyBrain.perch(c, s, d.homeX, d.homeY, d.homeZ, Surfaces.UP);
        d.mode = DragonflyState.Mode.PERCH;
        d.ticks = perchTicks(c, s, r);
    }

    /**
     * Percha: PERCH_SAMPLES muestras al azar en PERCH_RADIUS; en columnas (cana, bambu, pasto alto) sube a la punta; tiene que estar
     * libre arriba. Se apoya en getShape(...).max(Y). Peso 1/(1+d), sorteo ponderado en una pasada (sin listas).
     */
    private static boolean findPerch(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        float total = 0f;
        boolean found = false;
        int baseY = Mth.floor(d.surfaceY);
        for (int i = 0; i < PERCH_SAMPLES; i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * PERCH_RADIUS);
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * PERCH_RADIUS);
            int y = baseY - PERCH_DOWN + c.rng.nextInt(PERCH_DOWN + PERCH_UP + 1);
            SCAN.set(x, y, z);
            BlockState state = level.getBlockState(SCAN);
            if (!r.perches().test(state)) {
                continue;
            }
            for (int k = 0; k < STACK_MAX; k++) {
                SCAN.set(x, y + 1, z);
                BlockState up = level.getBlockState(SCAN);
                if (up.getBlock() != state.getBlock()) {
                    break;
                }
                y++;
                state = up;
            }
            SCAN.set(x, y + 1, z);
            BlockState above = level.getBlockState(SCAN);
            if (!above.isAir() && !above.getCollisionShape(level, SCAN).isEmpty()) {
                continue;
            }
            SCAN.set(x, y, z);
            VoxelShape shape = state.getShape(level, SCAN);
            double top = shape.isEmpty() ? DEFAULT_TOP : shape.max(Direction.Axis.Y);
            double dx = x + 0.5 - c.x;
            double dy = y + top - c.y;
            double dz = z + 0.5 - c.z;
            float weight = 1f / (1f + (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            total += weight;
            if (c.rng.nextFloat() * total >= weight) {
                continue;
            }
            d.homeX = x + 0.5 + (c.rng.nextFloat() * 2f - 1f) * PERCH_JITTER;
            d.homeY = y + top;
            d.homeZ = z + 0.5 + (c.rng.nextFloat() * 2f - 1f) * PERCH_JITTER;
            found = true;
        }
        if (found && !d.hasPatrol) {
            d.centerX = d.homeX;
            d.centerZ = d.homeZ;
        }
        return found;
    }

    private static void startRoost(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        d.roosting = true;
        if (d.mode == DragonflyState.Mode.CHASE) {
            endChase(c, d, false);
        }
        releasePartner(c, d);
        d.mode = DragonflyState.Mode.PERCH;
        if (!s.perched) {
            double hx = d.homeX - c.x;
            double hz = d.homeZ - c.z;
            if (!d.hasHome || hx * hx + hz * hz > HOME_TOO_FAR * HOME_TOO_FAR) {
                d.hasHome = findPerch(c, s, d, r, level);
                d.perchSearch = PERCH_RETRY_TICKS;
            }
        }
    }

    // ---------------------------------------------------------------- caza

    private static void sally(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        SpeciesDef.Hunt h = r.hunt();
        PhantomPrey p = d.prey;
        p.tick(h.preyDrift());
        d.sallyTicks++;
        double hx = c.x - d.homeX;
        double hz = c.z - d.homeZ;
        float giveUp = h.sallyMax() * SALLY_GIVE_UP_FACTOR;
        if (!p.valid() || d.sallyTicks > SALLY_TIMEOUT || (d.hasHome && hx * hx + hz * hz > giveUp * giveUp)) {
            p.consume();
            startHover(c, d, c.x, c.y, c.z, h.pauseTicks(), DragonflyState.After.RETURN);
            return;
        }
        double dx = p.x() - c.x;
        double dy = p.y() - c.y;
        double dz = p.z() - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < CATCH_DISTANCE) {
            boolean caught = c.rng.nextFloat() < h.success();
            p.consume();
            if (caught) {
                DragonflySounds.clatter(c);
            }
            startHover(c, d, c.x, c.y, c.z, h.pauseTicks(), DragonflyState.After.RETURN);
            return;
        }
        // Intercepcion predictiva: apunta adonde va a estar la presa cuando llegue.
        float lead = dist / h.sallySpeed();
        flyTo(c, s, d, r, level, p.x() + p.vx() * lead, p.y() + p.vy() * lead, p.z() + p.vz() * lead, h.sallySpeed(),
                r.flight().turnFast(), false, false);
    }

    // ---------------------------------------------------------------- patrulla y suspension

    private static void startPatrol(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        setupPatrol(c, s, d, r, level);
        d.mode = DragonflyState.Mode.PATROL;
    }

    /** Centro sobre el agua (la mas cercana de WATER_SAMPLES muestras en el territorio) y dos extremos a reach bloques entre si. */
    private static void setupPatrol(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        SpeciesDef.Territory t = r.territory();
        double ox = d.hasHome ? d.homeX : c.x;
        double oz = d.hasHome ? d.homeZ : c.z;
        double bestSq = Double.MAX_VALUE;
        double cx = ox;
        double cz = oz;
        for (int i = 0; i < WATER_SAMPLES; i++) {
            int x = Mth.floor(ox + (c.rng.nextFloat() * 2f - 1f) * d.territoryRadius);
            int z = Mth.floor(oz + (c.rng.nextFloat() * 2f - 1f) * d.territoryRadius);
            if (!isWater(level, x, z)) {
                continue;
            }
            double dx = x + 0.5 - ox;
            double dz = z + 0.5 - oz;
            double sq = dx * dx + dz * dz;
            if (sq < bestSq) {
                bestSq = sq;
                cx = x + 0.5;
                cz = z + 0.5;
            }
        }
        d.centerX = cx;
        d.centerZ = cz;
        float angle = c.rng.nextFloat() * Angles.TAU;
        float half = Mth.lerp(c.rng.nextFloat(), t.reachMin(), t.reachMax()) * 0.5f;
        d.endAX = cx + Mth.cos(angle) * half;
        d.endAZ = cz + Mth.sin(angle) * half;
        d.endBX = cx - Mth.cos(angle) * half;
        d.endBZ = cz - Mth.sin(angle) * half;
        d.towardB = c.rng.nextBoolean();
        d.patrolTicks = Math.round(between(c, t.patrolMin(), t.patrolMax()) * s.restlessness);
        d.hasPatrol = true;
    }

    private static void patrol(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        if (!d.hasPatrol) {
            setupPatrol(c, s, d, r, level);
        }
        if (--d.patrolTicks <= 0) {
            if (d.hasHome) {
                d.mode = DragonflyState.Mode.PERCH;
                return;
            }
            setupPatrol(c, s, d, r, level);
        }
        double ex = d.towardB ? d.endBX : d.endAX;
        double ez = d.towardB ? d.endBZ : d.endAZ;
        flyTo(c, s, d, r, level, ex, d.surfaceY + altitude(c, s, d, r), ez, r.flight().patrolSpeed(), r.flight().turnPatrol(),
                false, false);
        double dx = ex - c.x;
        double dz = ez - c.z;
        if (dx * dx + dz * dz < END_REACHED * END_REACHED) {
            // Extremo: frena de golpe (brake), queda suspendida y gira en arco hacia el otro.
            SpeciesDef.Territory t = r.territory();
            startHover(c, d, c.x, c.y, c.z, between(c, t.endHoverMin(), t.endHoverMax()), DragonflyState.After.PATROL);
        }
    }

    private static void startHover(Creature c, DragonflyState d, double x, double y, double z, int ticks, DragonflyState.After after) {
        d.mode = DragonflyState.Mode.HOVER;
        d.hoverX = x;
        d.hoverY = y;
        d.hoverZ = z;
        d.ticks = Math.max(1, ticks);
        d.next = after;
    }

    private static void hover(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        hoverAt(c, s, r, d.hoverX, d.hoverY, d.hoverZ);
        if (--d.ticks > 0) {
            return;
        }
        switch (d.next) {
            case LAND -> land(c, s, d, r, level);
            case PATROL -> {
                d.towardB = !d.towardB;
                d.mode = DragonflyState.Mode.PATROL;
            }
            case RETURN -> d.mode = d.hasHome || !d.territorial() ? DragonflyState.Mode.PERCH : DragonflyState.Mode.PATROL;
        }
    }

    /** Suspendida en (x, y, z) con vaiven de ruido; la velocidad cae con brake. */
    private static void hoverAt(Creature c, ButterflyState s, SpeciesDef.Dragonfly r, double x, double y, double z) {
        float t = c.age * HOVER_SWAY_RATE;
        double hx = x + HOVER_SWAY * Noise.smooth(c.noiseSeed + 211L, t);
        double hy = y + HOVER_SWAY * 0.5f * Noise.smooth(c.noiseSeed + 223L, t);
        double hz = z + HOVER_SWAY * Noise.smooth(c.noiseSeed + 227L, t);
        s.flySpeed += (0f - s.flySpeed) * r.flight().brake();
        double stepX = Mth.clamp(hx - c.x, -HOVER_STEP - s.flySpeed, HOVER_STEP + s.flySpeed);
        double stepZ = Mth.clamp(hz - c.z, -HOVER_STEP - s.flySpeed, HOVER_STEP + s.flySpeed);
        // Lo que le queda de impulso la sigue llevando hacia adelante un poco (frenado en seco, no instantaneo).
        c.x += stepX + Mth.cos(c.heading) * s.flySpeed;
        c.z += stepZ + Mth.sin(c.heading) * s.flySpeed;
        c.y += Mth.clamp(hy - c.y, -HOVER_STEP, HOVER_STEP);
        c.speed = s.flySpeed;
        s.vx = 0f;
        s.vy = 0f;
        s.vz = 0f;
    }

    // ---------------------------------------------------------------- persecucion

    private static int activeChases() {
        int n = 0;
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (chasing(CHASE_SLOTS[i])) {
                n++;
            }
        }
        return n;
    }

    private static boolean chasing(Creature c) {
        return c != null && !c.removed && c.dragonfly != null && c.dragonfly.mode == DragonflyState.Mode.CHASE
                && c.dragonfly.chaseTarget != null;
    }

    private static void startChase(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, SpeciesDef.Butterfly b,
                                   Creature intruder) {
        int slot = -1;
        for (int i = 0; i < MAX_SLOTS && slot < 0; i++) {
            if (!chasing(CHASE_SLOTS[i])) {
                slot = i;
            }
        }
        if (slot < 0) {
            return;
        }
        CHASE_SLOTS[slot] = c;
        d.returnToGuard = d.mode == DragonflyState.Mode.GUARD;
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        SpeciesDef.Territory t = r.territory();
        d.mode = DragonflyState.Mode.CHASE;
        d.chaseTarget = intruder;
        d.ticks = between(c, t.chaseMin(), t.chaseMax());
        d.clatterTimer = 0;
        intruder.dragonfly.chasedBy = c;
        startFlee(intruder, intruder.butterfly, intruder.dragonfly, r, b, c, d.ticks + CHASED_EXTRA_TICKS);
    }

    private static void chase(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        Creature o = d.chaseTarget;
        boolean valid = o != null && !o.removed && o.dragonfly != null && o.dragonfly.chasedBy == c;
        double ox = valid ? o.x - d.centerX : 0.0;
        double oz = valid ? o.z - d.centerZ : 0.0;
        float out = d.territoryRadius + INTRUDER_ESCAPE;
        if (!valid || --d.ticks <= 0 || ox * ox + oz * oz > out * out) {
            endChase(c, d, true);
            return;
        }
        flyTo(c, s, d, r, level, o.x, o.y + CHASE_LEAD_UP, o.z, r.territory().chaseSpeed(), r.flight().turnFast(), false, false);
        if (--d.clatterTimer <= 0) {
            DragonflySounds.clatter(c);
            d.clatterTimer = CLATTER_MIN + c.rng.nextInt(CLATTER_EXTRA);
        }
    }

    /** Termina la persecucion: suelta el lugar y al intruso; vuelve a la guardia si la hembra sigue, o a su percha. */
    private static void endChase(Creature c, DragonflyState d, boolean resume) {
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (CHASE_SLOTS[i] == c) {
                CHASE_SLOTS[i] = null;
            }
        }
        Creature o = d.chaseTarget;
        if (o != null && o.dragonfly != null && o.dragonfly.chasedBy == c) {
            o.dragonfly.chasedBy = null;
        }
        d.chaseTarget = null;
        if (!resume) {
            return;
        }
        if (d.returnToGuard && partnerValid(c, d)) {
            d.mode = DragonflyState.Mode.GUARD;
        } else {
            d.returnToGuard = false;
            d.mode = d.hasHome ? DragonflyState.Mode.PERCH : DragonflyState.Mode.PATROL;
        }
    }

    // ---------------------------------------------------------------- puesta y guardia

    /**
     * Elige agua a searchRadius: WATER_SAMPLES muestras, peso 1/(1+d) y x territoryBias si cae en el territorio de un macho cercano.
     * false si no hay agua (sigue posada).
     */
    private static boolean startOviposit(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        SpeciesDef.Oviposit o = r.oviposit();
        SpatialGrid grid = ButterflyCourtship.grid();
        int n = grid == null ? 0 : grid.collect(c.x, c.y, c.z, o.searchRadius() + MALE_SEARCH_EXTRA, c.species, NEIGHBOURS);
        float total = 0f;
        boolean found = false;
        for (int i = 0; i < WATER_SAMPLES; i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * o.searchRadius());
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * o.searchRadius());
            int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            SCAN.set(x, h - 1, z);
            if (!level.getBlockState(SCAN).getFluidState().is(FluidTags.WATER)) {
                continue;
            }
            double dx = x + 0.5 - c.x;
            double dz = z + 0.5 - c.z;
            float weight = 1f / (1f + (float) Math.sqrt(dx * dx + dz * dz));
            for (int k = 0; k < n; k++) {
                Creature m = NEIGHBOURS[k];
                DragonflyState md = m.dragonfly;
                if (m == c || md == null || !md.territorial()) {
                    continue;
                }
                double mx = x + 0.5 - md.centerX;
                double mz = z + 0.5 - md.centerZ;
                if (mx * mx + mz * mz < md.territoryRadius * md.territoryRadius) {
                    weight *= o.territoryBias();
                    break;
                }
            }
            total += weight;
            if (c.rng.nextFloat() * total >= weight) {
                continue;
            }
            d.eggX = x + 0.5;
            d.eggZ = z + 0.5;
            d.eggSurface = h - 1 + WATER_TOP;
            found = true;
        }
        clear(n);
        if (!found) {
            return false;
        }
        ButterflyBrain.takeOff(c, s);
        d.mode = DragonflyState.Mode.OVIPOSIT;
        d.laying = false;
        d.leaving = false;
        d.travelTicks = 0;
        d.ticks = between(c, o.durationMin(), o.durationMax());
        d.dipTimer = between(c, o.dipMin(), o.dipMax());
        d.dipTicks = 0;
        return true;
    }

    private static void oviposit(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level,
                                 PlayerSense player) {
        SpeciesDef.Oviposit o = r.oviposit();
        if (d.leaving) {
            // Sale en linea recta y se elimina fuera de vista.
            float hcos = Mth.cos(d.leaveHeading);
            float hsin = Mth.sin(d.leaveHeading);
            flyTo(c, s, d, r, level, c.x + hcos * LEAVE_LOOKAHEAD, d.surfaceY + altitude(c, s, d, r), c.z + hsin * LEAVE_LOOKAHEAD,
                    r.flight().patrolSpeed(), r.flight().turnPatrol(), false, false);
            double dx = c.x - player.x;
            double dz = c.z - player.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            boolean outOfView = dist > 1e-3 && (dx * player.lookX + dz * player.lookZ) / dist < VIEW_HALF_ANGLE_COS;
            if (dist > r.flight().hiddenDistance() || (dist > LEAVE_HIDDEN && outOfView)) {
                remove(c, d);
            }
            return;
        }
        if (!d.laying) {
            flyTo(c, s, d, r, level, d.eggX, d.eggSurface + o.height(), d.eggZ, r.flight().patrolSpeed(), r.flight().turnPatrol(),
                    true, false);
            double dx = d.eggX - c.x;
            double dz = d.eggZ - c.z;
            if (dx * dx + dz * dz < EGG_REACHED * EGG_REACHED) {
                d.laying = true;
            } else if (++d.travelTicks > EGG_TRAVEL_TIMEOUT) {
                d.mode = DragonflyState.Mode.PERCH;
            }
            return;
        }
        // Poniendo: vuelo bajo con deriva de ruido sobre el punto; un toque cada dip_interval ticks.
        float t = c.age * LAY_WANDER_RATE;
        double gx = d.eggX + LAY_WANDER * Noise.smooth(c.noiseSeed + 601L, t);
        double gz = d.eggZ + LAY_WANDER * Noise.smooth(c.noiseSeed + 607L, t);
        boolean dipping = d.dipTicks > 0;
        double gy = d.eggSurface + (dipping ? DIP_SURFACE : o.height());
        flyTo(c, s, d, r, level, gx, gy, gz, r.flight().patrolSpeed() * LAY_SPEED_FACTOR, r.flight().turnPatrol(), true, true);
        if (dipping) {
            // El toque es un golpe vertical: con CLIMB_GAIN tardaria ~10 ticks en bajar 0.34 bl y DIP_TICKS no alcanzaria.
            double ny = c.y + Mth.clamp(gy - c.y, -DIP_DROP, DIP_DROP);
            if (!solid(level, c.x, ny, c.z)) {
                c.y = ny;
                s.vy = 0f;
            }
            d.dipTicks--;
            if (!d.touched && c.y - d.eggSurface < DIP_SURFACE + TOUCH_MARGIN) {
                d.touched = true;
                float back = TIP_BACK * c.size;
                WaterRipple.emit(c.serial, c.x - c.forward[0] * back, d.eggSurface, c.z - c.forward[2] * back);
            }
        } else if (--d.dipTimer <= 0) {
            d.dipTimer = between(c, o.dipMin(), o.dipMax());
            d.dipTicks = DIP_TICKS;
            d.touched = false;
        }
        if (--d.ticks <= 0) {
            d.leaving = true;
            d.dipTicks = 0;
            d.leaveHeading = (float) Math.atan2(c.z - player.z, c.x - player.x);
            releasePartner(c, d);
        }
    }

    private static void startGuard(Creature c, ButterflyState s, DragonflyState d) {
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        d.mode = DragonflyState.Mode.GUARD;
        d.guardAngle = c.rng.nextFloat() * Angles.TAU;
    }

    private static boolean partnerValid(Creature c, DragonflyState d) {
        Creature f = d.partner;
        return f != null && !f.removed && f.dragonfly != null && f.dragonfly.partner == c
                && f.dragonfly.mode == DragonflyState.Mode.OVIPOSIT && !f.dragonfly.leaving;
    }

    private static void guard(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level) {
        if (!partnerValid(c, d)) {
            releasePartner(c, d);
            d.returnToGuard = false;
            d.mode = d.hasHome ? DragonflyState.Mode.PERCH : DragonflyState.Mode.PATROL;
            return;
        }
        Creature f = d.partner;
        SpeciesDef.Guard g = r.guard();
        d.guardAngle += GUARD_DRIFT * Noise.smooth(c.noiseSeed + 701L, c.age * GUARD_DRIFT_RATE);
        double gx = f.x + Mth.cos(d.guardAngle) * g.distance();
        double gz = f.z + Mth.sin(d.guardAngle) * g.distance();
        flyTo(c, s, d, r, level, gx, f.dragonfly.eggSurface + g.height(), gz, r.flight().patrolSpeed(), r.flight().turnPatrol(),
                true, false);
    }

    private static void releasePartner(Creature c, DragonflyState d) {
        Creature p = d.partner;
        if (p != null && p.dragonfly != null && p.dragonfly.partner == c) {
            p.dragonfly.partner = null;
        }
        d.partner = null;
    }

    // ---------------------------------------------------------------- huida

    /** Huye del jugador (from null) o del residente que la persigue (from, por ticks). */
    private static void startFlee(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, SpeciesDef.Butterfly b,
                                  Creature from, int ticks) {
        if (d.mode == DragonflyState.Mode.CHASE) {
            endChase(c, d, false);
        }
        releasePartner(c, d);
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        d.mode = DragonflyState.Mode.FLEE;
        d.leaving = false;
        d.dipTicks = 0;
        SpeciesDef.ButterflyFlight f = b.flight();
        d.ticks = from != null ? ticks : f.fleeMin() + c.rng.nextInt(f.fleeMax() - f.fleeMin() + 1);
        if (from != null) {
            // Expulsada: su percha y su patrulla quedaban en territorio ajeno.
            d.hasHome = false;
            d.hasPatrol = false;
            d.perchSearch = 0;
        }
        s.zigzagTicks = 0;
    }

    private static void flee(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, SpeciesDef.Butterfly b,
                             Level level, PlayerSense player) {
        Creature from = d.chasedBy;
        boolean chased = from != null && !from.removed && from.dragonfly != null && from.dragonfly.chaseTarget == c;
        if (!chased) {
            d.chasedBy = null;
        }
        double fx = chased ? from.x : player.x;
        double fz = chased ? from.z : player.z;
        float away = (float) Math.atan2(c.z - fz, c.x - fx);
        if (--s.zigzagTicks <= 0) {
            s.zigzagTicks = FLEE_ZIG_MIN + c.rng.nextInt(FLEE_ZIG_EXTRA);
            s.zigzagOffset = (c.rng.nextFloat() * 2f - 1f) * b.flight().fleeZigzag();
        }
        float heading = away + s.zigzagOffset;
        flyTo(c, s, d, r, level, c.x + Mth.cos(heading) * LEAVE_LOOKAHEAD, d.surfaceY + altitude(c, s, d, r) + FLEE_CLIMB,
                c.z + Mth.sin(heading) * LEAVE_LOOKAHEAD, r.flight().fleeSpeed(), r.flight().turnFast(), false, false);
        d.ticks--;
        if ((d.ticks <= 0 && !chased) || d.ticks < -CHASED_FLEE_CAP) {
            d.chasedBy = null;
            double hx = d.homeX - c.x;
            double hz = d.homeZ - c.z;
            if (d.hasHome && hx * hx + hz * hz > HOME_TOO_FAR * HOME_TOO_FAR) {
                d.hasHome = false;
                d.perchSearch = 0;
            }
            if (d.territorial() && !d.roosting) {
                startPatrol(c, s, d, r, level);
            } else {
                d.mode = DragonflyState.Mode.PERCH;
            }
        }
    }

    // ---------------------------------------------------------------- vuelo

    /**
     * Un tick de vuelo hacia (gx, gy, gz): la velocidad persigue goalSpeed con accel o brake (con arrive, ademas, no supera
     * dist * ARRIVE_GAIN y en el ultimo tramo va derecho sin pasarse); el rumbo gira hasta turnMax. lowOk deja bajar hasta el agua
     * (el toque de la puesta). Devuelve la distancia al punto.
     */
    private static float flyTo(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Dragonfly r, Level level, double gx,
                               double gy, double gz, float goalSpeed, float turnMax, boolean arrive, boolean lowOk) {
        SpeciesDef.DragonFlight f = r.flight();
        double dx = gx - c.x;
        double dy = gy - c.y;
        double dz = gz - c.z;
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float toward = horizontal > 1e-4f ? (float) Math.atan2(dz, dx) : c.heading;
        if (arrive && dist < FINAL_DISTANCE) {
            float step = Math.min(Math.max(s.flySpeed, ARRIVE_MIN_SPEED), dist);
            if (dist > 1e-4f) {
                c.x += dx / dist * step;
                c.y += dy / dist * step;
                c.z += dz / dist * step;
            }
            if (horizontal > 1e-3f) {
                c.heading = Angles.wrap(c.heading + Mth.clamp(Angles.wrap(toward - c.heading), -FINAL_TURN, FINAL_TURN));
            }
            s.flySpeed += (Math.min(goalSpeed, dist * ARRIVE_GAIN) - s.flySpeed) * f.brake();
            s.vx = 0f;
            s.vy = 0f;
            s.vz = 0f;
            c.speed = step;
            return dist;
        }
        float goal = arrive ? Math.min(goalSpeed, Math.max(ARRIVE_MIN_SPEED, dist * ARRIVE_GAIN)) : goalSpeed;
        s.flySpeed += (goal - s.flySpeed) * (goal > s.flySpeed ? f.accel() : f.brake());
        float desired = toward;
        double climbTo = gy;
        if (blockedAhead(c, level)) {
            // Sin pathfinding: algo al frente, sube y gira hacia su lado.
            climbTo = Math.max(gy, c.y + AVOID_CLIMB);
            desired = c.heading + AVOID_TURN * side(c);
        }
        c.heading = Angles.wrap(c.heading + Mth.clamp(Angles.wrap(desired - c.heading), -turnMax, turnMax));
        float climb = Mth.clamp((float) (climbTo - c.y) * CLIMB_GAIN, -MAX_CLIMB, MAX_CLIMB);
        s.vy += (climb - s.vy) * VERTICAL_SMOOTHING;
        s.vx = Mth.cos(c.heading) * s.flySpeed;
        s.vz = Mth.sin(c.heading) * s.flySpeed;
        move(c, s, d, level, lowOk);
        return dist;
    }

    private static void move(Creature c, ButterflyState s, DragonflyState d, Level level, boolean lowOk) {
        double nx = c.x + s.vx;
        double nz = c.z + s.vz;
        double ny = c.y + s.vy;
        if (solid(level, nx, c.y, nz)) {
            nx = c.x;
            nz = c.z;
            s.flySpeed *= BLOCKED_SPEED_FACTOR;
            c.heading = Angles.wrap(c.heading + Angles.HALF_PI * side(c));
        }
        if (s.vy > 0f && solid(level, nx, ny + 0.1, nz)) {
            ny = c.y;
            s.vy = 0f;
        }
        double floor = d.surfaceY + (lowOk ? DIP_SURFACE * 0.5f : MIN_CLEARANCE);
        if (ny < floor) {
            ny = Math.max(ny, Math.min(floor, c.y + MAX_CLIMB));
            s.vy = Math.max(s.vy, 0f);
        }
        if (solid(level, nx, ny, nz)) {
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
            if (solid(level, c.x + cos * ahead, c.y, c.z + sin * ahead)) {
                return true;
            }
        }
        return false;
    }

    /** Solido para volar: con colision. El agua no (la superficie la pone el piso de move). */
    private static boolean solid(Level level, double x, double y, double z) {
        SCAN.set(x, y, z);
        BlockState state = level.getBlockState(SCAN);
        return !state.isAir() && !state.getCollisionShape(level, SCAN).isEmpty();
    }

    private static boolean isWater(Level level, int x, int z) {
        int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        SCAN.set(x, h - 1, z);
        return level.getBlockState(SCAN).getFluidState().is(FluidTags.WATER);
    }

    /** Lado propio para esquivar (fijo por individuo). */
    private static float side(Creature c) {
        return (c.serial & 1) == 0 ? 1f : -1f;
    }

    // ---------------------------------------------------------------- pose y alas

    /**
     * Eslabones: cada uno sigue el rumbo de 2, 4 y 6 ticks atras (el abdomen se curva al girar). Posada: cabeza arriba (+0.30) y
     * abdomen un poco levantado respecto del cuerpo; en la salida de caza recto y con las alas atras; el toque lo baja 0.5 rad;
     * persecucion con alabeo de ruido +-0.2; en vuelo se inclina hacia el giro.
     */
    private static void pose(Creature c, ButterflyState s, DragonflyState d) {
        d.history[d.historyNext] = c.heading;
        d.historyNext = (d.historyNext + 1) % DragonflyState.HISTORY;
        int current = (d.historyNext - 1 + DragonflyState.HISTORY) % DragonflyState.HISTORY;
        for (int i = 0; i < DragonflyState.SEGMENTS; i++) {
            int lagged = (current - 2 * (i + 1) + 2 * DragonflyState.HISTORY) % DragonflyState.HISTORY;
            float target = s.perched ? 0f : Mth.clamp(Angles.wrap(d.history[lagged] - c.heading), -SEGMENT_MAX_YAW, SEGMENT_MAX_YAW);
            d.segmentYaw[i] += (target - d.segmentYaw[i]) * SEGMENT_EASE;
        }
        c.abdomenYaw = d.segmentYaw[0];
        boolean chasing = d.mode == DragonflyState.Mode.CHASE;
        float bodyTarget = s.perched ? PERCH_BODY_PITCH : chasing ? CHASE_PITCH : 0f;
        d.bodyPitch += (bodyTarget - d.bodyPitch) * POSE_EASE;
        d.dip += ((d.dipTicks > 0 ? 1f : 0f) - d.dip) * DIP_EASE;
        float abdomen = s.perched ? PERCH_ABDOMEN_LIFT : d.mode == DragonflyState.Mode.SALLY ? 0f : FLIGHT_ABDOMEN;
        abdomen += DIP_ABDOMEN * d.dip;
        c.abdomenPitch += (abdomen - c.abdomenPitch) * POSE_EASE;
        c.headPitch += (-d.bodyPitch * HEAD_COUNTER - c.headPitch) * POSE_EASE;
        float rollTarget;
        if (s.perched) {
            rollTarget = 0f;
        } else if (chasing) {
            rollTarget = CHASE_ROLL * Noise.smooth(c.noiseSeed + 811L, c.age * CHASE_ROLL_RATE);
        } else {
            rollTarget = Mth.clamp(Angles.wrap(c.heading - c.prevHeading) * BANK_GAIN, -BANK_MAX, BANK_MAX);
        }
        d.roll += (rollTarget - d.roll) * POSE_EASE;
        d.wingBack += ((d.mode == DragonflyState.Mode.SALLY ? 1f : 0f) - d.wingBack) * WING_BACK_EASE;
        d.hover += ((!s.perched && c.speed < HOVER_SPEED ? 1f : 0f) - d.hover) * HOVER_EASE;
        c.surfaceBlend = 1f;
    }

    /** Aleteo continuo a la frecuencia propia (12 a 16 Hz, +-10 %); suspendida, 16 Hz. Posada, quieta (flap 0). */
    private static void wings(Creature c, ButterflyState s, DragonflyState d, SpeciesDef.Butterfly b) {
        SpeciesDef.ButterflyWings w = b.wings();
        float hz = d.hover > 0.5f ? HOVER_HZ * s.flapFactor : s.baseHz;
        s.flapHz += (hz - s.flapHz) * w.freqSmoothing();
        s.wingPhase += s.flapHz / TICKS_PER_SECOND;
        s.flap += ((s.perched ? 0f : 1f) - s.flap) * FLAP_BLEND_RATE;
    }

    // ---------------------------------------------------------------- utilidades

    private static void remove(Creature c, DragonflyState d) {
        endChase(c, d, false);
        releasePartner(c, d);
        Creature from = d.chasedBy;
        if (from != null && from.dragonfly != null && from.dragonfly.chaseTarget == c) {
            from.dragonfly.chaseTarget = null;
        }
        d.chasedBy = null;
        c.removed = true;
    }

    private static int perchTicks(Creature c, ButterflyState s, SpeciesDef.Dragonfly r) {
        return Math.round(between(c, r.hunt().perchMin(), r.hunt().perchMax()) * s.restlessness);
    }

    private static int between(Creature c, int min, int max) {
        return min + c.rng.nextInt(Math.max(1, max - min + 1));
    }

    private static void clear(int n) {
        for (int i = 0; i < n; i++) {
            NEIGHBOURS[i] = null;
        }
    }
}
