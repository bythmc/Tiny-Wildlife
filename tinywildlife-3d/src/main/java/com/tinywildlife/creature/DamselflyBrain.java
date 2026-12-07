package com.tinywildlife.creature;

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
 * Cerebro de la damisela (DAMSELFLY_PROMPTS F3), copia recortada de DragonflyBrain. Reusa de ButterflyBrain el arranque, el posado,
 * el despegue y la reaccion al jugador. Estados: PERCH, FLUTTER, SALLY, DISPLAY, OVIPOSIT, GUARD, FLEE.
 *
 * Vuelo flojo: crucero 0.045 bl/tick, giro maximo 0.25 rad/tick, frenado 0.4; la altura oscila +-0.05 bl con ruido. Sin patrulla ni
 * persecucion: los machos defienden la percha con una exhibicion (el intruso se va a otra). La hembra pone posada en una planta junto
 * al agua, con la punta hundida y una onda cada ripple_every ticks; el macho guarda posado cerca. Sin asignaciones por tick.
 */
final class DamselflyBrain {
    private static final int SENSE_TICKS = 5;
    private static final int SOCIAL_TICKS = 10;
    private static final double DESPAWN_DISTANCE = 64.0;
    private static final float PLAYER_BODY_HEIGHT = 1.0f;
    private static final float NIGHT_ACTIVITY = 0.05f;
    private static final float DAY_ACTIVITY = 0.5f;
    private static final float VIEW_HALF_ANGLE_COS = 0.4226f;
    private static final int HIDE_CHECK_TICKS = 20;
    private static final float LOOKAHEAD = 3f;

    // Vuelo.
    private static final float CLIMB_GAIN = 0.15f;
    private static final float MAX_CLIMB = 0.08f;
    private static final float VERTICAL_SMOOTHING = 0.35f;
    private static final float MIN_CLEARANCE = 0.12f;
    private static final float[] PROBE_AHEAD = {0.4f, 0.9f};
    private static final float AVOID_CLIMB = 1.0f;
    private static final float AVOID_TURN = 0.6f;
    private static final float BLOCKED_SPEED_FACTOR = 0.3f;
    private static final float ARRIVE_GAIN = 0.25f;
    private static final float ARRIVE_MIN_SPEED = 0.015f;
    private static final float FINAL_DISTANCE = 0.4f;
    private static final float FINAL_TURN = 0.3f;
    private static final float WATER_TOP = 0.89f;
    private static final float BOB_RATE = 0.08f;

    // Suspension.
    private static final float HOVER_SWAY = 0.04f;
    private static final float HOVER_SWAY_RATE = 0.12f;
    private static final float HOVER_STEP = 0.02f;
    private static final float ROOST_HOVER_HEIGHT = 0.4f;

    // Percha.
    private static final int PERCH_SAMPLES = 24;
    private static final int PERCH_DOWN = 2;
    private static final int PERCH_UP = 3;
    private static final int STACK_MAX = 6;
    private static final float PERCH_JITTER = 0.1f;
    private static final double DEFAULT_TOP = 1.0;
    private static final float SETTLE_DISTANCE = 0.5f;
    private static final float SETTLE_UP = 0.1f;
    private static final int PERCH_RETRY_TICKS = 40;
    private static final float HOME_TOO_FAR = 16f;
    /** Los machos prefieren perchas bajas sobre el agua: peso x LOW_PERCH_BIAS. */
    private static final float LOW_PERCH_BIAS = 3f;
    /** El desplazado no elige percha a menos de esto del macho que lo echo. */
    private static final float DISPLACED_CLEAR = 3f;

    // Caza.
    private static final float CATCH_DISTANCE = 0.25f;
    private static final int SALLY_TIMEOUT = 70;
    private static final float SALLY_GIVE_UP_FACTOR = 1.6f;

    // Puesta y guardia.
    private static final int SITE_SAMPLES = 20;
    private static final float MALE_BIAS = 3f;
    private static final int TRAVEL_TIMEOUT = 200;
    private static final float TIP_BACK = 0.6f;
    private static final float RIPPLE_REACH = 0.45f;
    private static final int GUARD_SEARCH_TICKS = 20;
    private static final float GUARD_HOVER_HEIGHT = 0.5f;
    private static final float GUARD_SLACK = 0.5f;

    // Huida.
    private static final int FLEE_ZIG_MIN = 5;
    private static final int FLEE_ZIG_EXTRA = 4;
    private static final float FLEE_CLIMB = 0.6f;

    // Pose.
    private static final float SEGMENT_MAX_YAW = 0.35f;
    private static final float SEGMENT_EASE = 0.5f;
    private static final float PERCH_BODY_PITCH = 0.15f;
    private static final float DISPLAY_BODY_PITCH = 0.35f;
    private static final float PERCH_ABDOMEN = 0.05f;
    private static final float FLIGHT_ABDOMEN = 0.02f;
    private static final float DIP_ABDOMEN = -0.5f;
    private static final float DISPLAY_NOISE_RATE = 0.7f;
    private static final float DISPLAY_GAIN = 1.6f;
    private static final float HEAD_COUNTER = 0.3f;
    private static final float BANK_GAIN = 2.5f;
    private static final float BANK_MAX = 0.25f;
    private static final float POSE_EASE = 0.25f;
    private static final float FOLD_EASE = 0.3f;
    private static final float DIP_EASE = 0.2f;
    private static final float FLAP_BLEND_RATE = 0.35f;
    private static final float DISPLAY_HZ_FACTOR = 1.4f;
    private static final float DISPLAY_AMPLITUDE = 0.7f;
    private static final float OPEN_HZ = 2.5f;
    private static final float OPEN_AMPLITUDE = 0.4f;
    private static final int TICKS_PER_SECOND = 20;

    private static final Creature[] NEIGHBOURS = new Creature[32];
    private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

    private DamselflyBrain() {
    }

    static void start(Creature c) {
        ButterflyBrain.start(c);
        ButterflyState s = c.butterfly;
        DamselflyState d = c.damselfly;
        SpeciesDef.Damselfly r = c.species.damselfly();
        d.surfaceY = s.groundY;
        d.preyTimer = between(c, r.hunt().preyEveryMin(), r.hunt().preyEveryMax());
        d.mode = DamselflyState.Mode.FLUTTER;
        d.perchSearch = 0;
        d.ticks = perchTicks(c, s, r);
        s.flySpeed = r.flight().flutterSpeed();
        java.util.Arrays.fill(d.history, c.heading);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe) {
        ButterflyState s = c.butterfly;
        DamselflyState d = c.damselfly;
        SpeciesDef.Damselfly r = c.species.damselfly();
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
        System.arraycopy(d.segmentYaw, 0, d.prevSegmentYaw, 0, DamselflyState.SEGMENTS);
        d.prevRoll = d.roll;
        d.prevBodyPitch = d.bodyPitch;
        d.prevFold = d.fold;
        d.prevDisplaySwing = d.displaySwing;
        d.prevDip = d.dip;
        d.prevAmplitude = d.amplitude;

        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }
        WaterRipple.advance(level.getGameTime());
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
        if (night && !d.roosting && d.mode != DamselflyState.Mode.FLEE) {
            startRoost(c, s, d, r, level);
        } else if (!night && d.roosting) {
            d.roosting = false;
        }
        if (d.roosting && (c.age + c.serial) % HIDE_CHECK_TICKS == 0 && hidden(c, player, r.flight().hiddenDistance())) {
            remove(c, d);
            return;
        }
        if (d.mode != DamselflyState.Mode.FLEE && ButterflyBrain.threatened(c, s, b, player, dist)) {
            startFlee(c, s, d, b);
        }
        if (!d.roosting && (c.age + c.serial) % SOCIAL_TICKS == 0) {
            social(c, s, d, r);
        }

        switch (d.mode) {
            case PERCH -> perch(c, s, d, r, level);
            case FLUTTER -> flutter(c, s, d, r, level);
            case SALLY -> sally(c, s, d, r, level);
            case DISPLAY -> display(c, s, d, r, level);
            case OVIPOSIT -> oviposit(c, s, d, r, level);
            case GUARD -> guard(c, s, d, r, level);
            case FLEE -> flee(c, s, d, r, b, level, player);
        }
        if (c.removed) {
            return;
        }
        pose(c, s, d, r);
        wings(c, s, d, b);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- sentidos

    private static void senseSurface(Creature c, ButterflyState s, DamselflyState d, Level level, GroundProbe probe) {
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

    /** Altura de vuelo sobre la superficie: la de la variedad (0.2 a 1.0) con la preferencia del individuo, mas el vaiven bob. */
    private static double cruiseY(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r) {
        return d.surfaceY + Mth.lerp(s.altitudePref, s.v.altitudeMin(), s.v.altitudeMax()) + bob(c, r);
    }

    private static float bob(Creature c, SpeciesDef.Damselfly r) {
        return r.flight().bob() * Noise.smooth(c.noiseSeed + 91L, c.age * BOB_RATE);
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

    /**
     * Cada SOCIAL_TICKS, los machos: hembra poniendo cerca y libre (guardia); posados, otro macho de su variedad a display.radius
     * (exhibicion: el otro se va a otra percha).
     */
    private static void social(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r) {
        SpatialGrid grid = ButterflyCourtship.grid();
        if (grid == null || !d.territorial()) {
            return;
        }
        if (d.partner == null && (d.mode == DamselflyState.Mode.PERCH || d.mode == DamselflyState.Mode.FLUTTER)) {
            int n = grid.collect(c.x, c.y, c.z, r.guardRadius(), c.species, NEIGHBOURS);
            Creature female = null;
            for (int i = 0; i < n && female == null; i++) {
                Creature o = NEIGHBOURS[i];
                DamselflyState od = o.damselfly;
                if (o != c && od != null && !o.removed && !od.male && o.variety == c.variety
                        && od.mode == DamselflyState.Mode.OVIPOSIT && od.partner == null) {
                    female = o;
                }
            }
            clear(n);
            if (female != null) {
                d.partner = female;
                female.damselfly.partner = c;
                d.mode = DamselflyState.Mode.GUARD;
                d.guardSearch = 0;
                return;
            }
        }
        boolean guarding = d.mode == DamselflyState.Mode.GUARD;
        if (!s.perched || (d.mode != DamselflyState.Mode.PERCH && !guarding)) {
            return;
        }
        float radius = r.display().radius() + (guarding ? r.guardDistance() : 0f);
        int n = grid.collect(c.x, c.y, c.z, radius, c.species, NEIGHBOURS);
        Creature rival = null;
        for (int i = 0; i < n && rival == null; i++) {
            Creature o = NEIGHBOURS[i];
            DamselflyState od = o.damselfly;
            if (o != c && od != null && !o.removed && od.male && o.variety == c.variety && od.displacedBy == null
                    && od.mode != DamselflyState.Mode.DISPLAY && od.mode != DamselflyState.Mode.FLEE && !od.roosting) {
                rival = o;
            }
        }
        clear(n);
        if (rival != null) {
            startDisplay(c, d, r, rival);
        }
    }

    // ---------------------------------------------------------------- percha y revoloteo

    private static void perch(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        if (!s.perched) {
            d.mode = DamselflyState.Mode.FLUTTER;
            return;
        }
        if (d.roosting) {
            return;
        }
        if (d.openTicks > 0) {
            d.openTicks--;
        } else if ((c.age + c.serial) % SOCIAL_TICKS == 0 && r.restFold().openVarieties().contains(c.variety.id())
                && c.rng.nextFloat() < r.restFold().openChance()) {
            d.openTicks = between(c, r.restFold().openMin(), r.restFold().openMax());
        }
        d.ticks--;
        if (--d.preyTimer <= 0) {
            SpeciesDef.Hunt h = r.hunt();
            d.preyTimer = between(c, h.preyEveryMin(), h.preyEveryMax());
            d.prey.spawn(c.x, c.z, d.surfaceY, Mth.lerp(c.rng.nextFloat(), h.sallyMin(), h.sallyMax()),
                    Mth.lerp(c.rng.nextFloat(), h.preyHeightMin(), h.preyHeightMax()), c.rng);
            ButterflyBrain.takeOff(c, s);
            d.openTicks = 0;
            d.mode = DamselflyState.Mode.SALLY;
            d.sallyTicks = 0;
            d.sallyReturn = false;
            return;
        }
        if (!d.male && c.activity >= DAY_ACTIVITY && (c.age + c.serial) % SOCIAL_TICKS == 0
                && c.rng.nextFloat() < r.oviposit().chance() && startOviposit(c, s, d, r, level)) {
            return;
        }
        if (d.ticks <= 0) {
            startFlutter(c, s, d, r, level, true);
        }
    }

    /** Despega hacia la percha propia (newPerch false) o hacia una nueva a flutter_range bloques. */
    private static void startFlutter(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level,
                                     boolean newPerch) {
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        d.openTicks = 0;
        d.settling = false;
        if (newPerch) {
            d.hasHome = findPerch(c, d, r, level, c.x, c.z, r.flight().flutterMin(), r.flight().flutterMax());
            d.perchSearch = PERCH_RETRY_TICKS;
            if (!d.hasHome) {
                pickWander(c, d, r);
            }
        }
        d.mode = DamselflyState.Mode.FLUTTER;
    }

    /** Sin percha a la vista: un punto a flutter_range bloques en un rumbo al azar (se busca de nuevo al llegar). */
    private static void pickWander(Creature c, DamselflyState d, SpeciesDef.Damselfly r) {
        float angle = c.rng.nextFloat() * Angles.TAU;
        float reach = Mth.lerp(c.rng.nextFloat(), r.flight().flutterMin(), r.flight().flutterMax());
        d.pauseX = c.x + Mth.cos(angle) * reach;
        d.pauseZ = c.z + Mth.sin(angle) * reach;
    }

    private static void flutter(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        if (s.perched) {
            d.mode = DamselflyState.Mode.PERCH;
            return;
        }
        if (!d.hasHome) {
            if (--d.perchSearch <= 0) {
                d.perchSearch = PERCH_RETRY_TICKS;
                d.hasHome = findPerch(c, d, r, level, c.x, c.z, 0f, r.flight().flutterMax());
            }
            if (!d.hasHome) {
                if (d.roosting) {
                    hoverAt(c, s, r, c.x, d.surfaceY + ROOST_HOVER_HEIGHT, c.z);
                    return;
                }
                float dist = flyTo(c, s, d, r, level, d.pauseX, cruiseY(c, s, d, r), d.pauseZ, r.flight().flutterSpeed(),
                        r.flight().turnMax(), true);
                if (dist < SETTLE_DISTANCE * 2f) {
                    pickWander(c, d, r);
                }
                return;
            }
        }
        if (approach(c, s, d, r, level, false)) {
            d.mode = DamselflyState.Mode.PERCH;
            d.ticks = perchTicks(c, s, r);
            d.displacedBy = null;
        }
    }

    /**
     * Vuela a la percha propia; a SETTLE_DISTANCE queda suspendida settle_ticks con vaiven y se posa si el bloque sigue siendo valido.
     * true al posarse. Si el bloque ya no esta, pierde la percha.
     */
    private static boolean approach(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level,
                                    boolean laying) {
        double gy = d.homeY + ButterflyBrain.stance(c) + SETTLE_UP;
        if (d.settling) {
            hoverAt(c, s, r, d.homeX, gy, d.homeZ);
            if (--d.settleTicks > 0) {
                return false;
            }
            d.settling = false;
            SCAN.set(Mth.floor(d.homeX), Mth.floor(d.homeY - 0.01), Mth.floor(d.homeZ));
            BlockState under = level.getBlockState(SCAN);
            if (!(laying ? r.oviposit().plants().test(under) : r.perches().test(under))) {
                d.hasHome = false;
                d.perchSearch = 0;
                return false;
            }
            ButterflyBrain.perch(c, s, d.homeX, d.homeY, d.homeZ, Surfaces.UP);
            return true;
        }
        float dist = flyTo(c, s, d, r, level, d.homeX, gy + bob(c, r) * 0.5f, d.homeZ, r.flight().flutterSpeed(),
                r.flight().turnMax(), true);
        if (dist < SETTLE_DISTANCE) {
            d.settling = true;
            d.settleTicks = between(c, r.hunt().settleMin(), r.hunt().settleMax());
        }
        return false;
    }

    /**
     * Percha a minDist..maxDist (horizontal): PERCH_SAMPLES muestras; en columnas sube a la punta; libre arriba. Peso 1/(1+d); los
     * machos x LOW_PERCH_BIAS si queda a territory.perch_height o menos sobre agua cercana. Lejos del macho que la desplazo.
     */
    private static boolean findPerch(Creature c, DamselflyState d, SpeciesDef.Damselfly r, Level level, double ox, double oz,
                                     float minDist, float maxDist) {
        float total = 0f;
        boolean found = false;
        int baseY = Mth.floor(d.surfaceY);
        Creature away = d.displacedBy != null && !d.displacedBy.removed ? d.displacedBy : null;
        for (int i = 0; i < PERCH_SAMPLES; i++) {
            int x = Mth.floor(ox + (c.rng.nextFloat() * 2f - 1f) * maxDist);
            int z = Mth.floor(oz + (c.rng.nextFloat() * 2f - 1f) * maxDist);
            int y = baseY - PERCH_DOWN + c.rng.nextInt(PERCH_DOWN + PERCH_UP + 1);
            double hx = x + 0.5 - ox;
            double hz = z + 0.5 - oz;
            double horizontal = Math.sqrt(hx * hx + hz * hz);
            if (horizontal < minDist || horizontal > maxDist) {
                continue;
            }
            if (away != null) {
                double ax = x + 0.5 - away.x;
                double az = z + 0.5 - away.z;
                if (ax * ax + az * az < DISPLACED_CLEAR * DISPLACED_CLEAR) {
                    continue;
                }
            }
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
            double dy = y + top - c.y;
            float weight = 1f / (1f + (float) Math.sqrt(horizontal * horizontal + dy * dy));
            if (d.male) {
                double water = waterNear(level, x, y, z);
                if (!Double.isNaN(water) && y + top - water <= r.territoryPerchHeight()) {
                    weight *= LOW_PERCH_BIAS;
                }
            }
            total += weight;
            if (c.rng.nextFloat() * total >= weight) {
                continue;
            }
            d.homeX = x + 0.5 + (c.rng.nextFloat() * 2f - 1f) * PERCH_JITTER;
            d.homeY = y + top;
            d.homeZ = z + 0.5 + (c.rng.nextFloat() * 2f - 1f) * PERCH_JITTER;
            found = true;
        }
        return found;
    }

    /** Superficie del agua en el bloque, abajo o al lado (5 columnas, niveles y y y-1), o NaN; deja la columna en waterCol. */
    private static double waterNear(Level level, int x, int y, int z) {
        for (int k = 0; k < 5; k++) {
            int wx = x + (k == 1 ? 1 : k == 2 ? -1 : 0);
            int wz = z + (k == 3 ? 1 : k == 4 ? -1 : 0);
            for (int wy = y; wy >= y - 1; wy--) {
                SCAN.set(wx, wy, wz);
                if (level.getBlockState(SCAN).getFluidState().is(FluidTags.WATER)) {
                    // Por debajo de la planta (nenufar) o al lado: si arriba tambien hay agua, la superficie esta mas alta.
                    SCAN.set(wx, wy + 1, wz);
                    if (level.getBlockState(SCAN).getFluidState().is(FluidTags.WATER)) {
                        continue;
                    }
                    waterColX = wx;
                    waterColZ = wz;
                    return wy + WATER_TOP;
                }
            }
        }
        return Double.NaN;
    }

    /** Columna del ultimo waterNear con exito (para la onda de la puesta). Solo del hilo del cliente. */
    private static int waterColX;
    private static int waterColZ;

    private static void startRoost(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        d.roosting = true;
        releasePartner(c, d);
        d.openTicks = 0;
        if (s.perched) {
            d.mode = DamselflyState.Mode.PERCH;
            return;
        }
        double hx = d.homeX - c.x;
        double hz = d.homeZ - c.z;
        if (!d.hasHome || hx * hx + hz * hz > HOME_TOO_FAR * HOME_TOO_FAR) {
            d.hasHome = findPerch(c, d, r, level, c.x, c.z, 0f, r.flight().flutterMax());
            d.perchSearch = PERCH_RETRY_TICKS;
        }
        d.settling = false;
        d.mode = DamselflyState.Mode.FLUTTER;
    }

    // ---------------------------------------------------------------- caza

    private static void sally(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        SpeciesDef.Hunt h = r.hunt();
        if (d.sallyReturn) {
            hoverAt(c, s, r, d.pauseX, d.pauseY, d.pauseZ);
            if (--d.ticks <= 0) {
                d.settling = false;
                d.mode = DamselflyState.Mode.FLUTTER;
            }
            return;
        }
        PhantomPrey p = d.prey;
        p.tick(h.preyDrift());
        d.sallyTicks++;
        double hx = c.x - d.homeX;
        double hz = c.z - d.homeZ;
        float giveUp = h.sallyMax() * SALLY_GIVE_UP_FACTOR;
        double px = p.x() - c.x;
        double py = p.y() - c.y;
        double pz = p.z() - c.z;
        float dist = (float) Math.sqrt(px * px + py * py + pz * pz);
        if (!p.valid() || d.sallyTicks > SALLY_TIMEOUT || (d.hasHome && hx * hx + hz * hz > giveUp * giveUp)
                || dist < CATCH_DISTANCE) {
            // La caza en si no cambia nada visible: tenga o no exito (success), hace la pausa y vuelve.
            p.consume();
            d.sallyReturn = true;
            d.pauseX = c.x;
            d.pauseY = c.y;
            d.pauseZ = c.z;
            d.ticks = Math.max(1, h.pauseTicks());
            return;
        }
        float lead = dist / h.sallySpeed();
        flyTo(c, s, d, r, level, p.x() + p.vx() * lead, p.y() + p.vy() * lead, p.z() + p.vz() * lead, h.sallySpeed(),
                r.flight().turnMax(), false);
    }

    // ---------------------------------------------------------------- exhibicion

    /** El residente posado se exhibe; el otro pierde su percha y revolotea a otra lejos de el. */
    private static void startDisplay(Creature c, DamselflyState d, SpeciesDef.Damselfly r, Creature rival) {
        d.afterDisplay = d.mode == DamselflyState.Mode.GUARD ? DamselflyState.Mode.GUARD : DamselflyState.Mode.PERCH;
        d.mode = DamselflyState.Mode.DISPLAY;
        d.openTicks = 0;
        d.ticks = between(c, r.display().ticksMin(), r.display().ticksMax());
        DamselflyState od = rival.damselfly;
        od.displacedBy = c;
        releasePartner(rival, od);
        ButterflyState os = rival.butterfly;
        if (os.perched) {
            ButterflyBrain.takeOff(rival, os);
        }
        od.hasHome = false;
        od.perchSearch = 0;
        od.settling = false;
        od.openTicks = 0;
        od.mode = DamselflyState.Mode.FLUTTER;
        pickWander(rival, od, r);
    }

    private static void display(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        if (!s.perched) {
            hoverAt(c, s, r, c.x, c.y, c.z);
        }
        if (--d.ticks > 0) {
            return;
        }
        if (d.afterDisplay == DamselflyState.Mode.GUARD && partnerValid(c, d)) {
            d.mode = DamselflyState.Mode.GUARD;
        } else {
            d.mode = s.perched ? DamselflyState.Mode.PERCH : DamselflyState.Mode.FLUTTER;
            d.ticks = perchTicks(c, s, r);
        }
    }

    // ---------------------------------------------------------------- puesta y guardia

    /**
     * Planta para poner (oviposit.plants) a search_radius, junto al agua (waterNear) y libre arriba; peso 1/(1+d) y x MALE_BIAS cerca
     * de un macho territorial de su variedad. false si no hay (sigue posada).
     */
    private static boolean startOviposit(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        SpeciesDef.DamselOviposit o = r.oviposit();
        SpatialGrid grid = ButterflyCourtship.grid();
        int n = grid == null ? 0 : grid.collect(c.x, c.y, c.z, o.searchRadius() + o.maleRadius(), c.species, NEIGHBOURS);
        float total = 0f;
        boolean found = false;
        int baseY = Mth.floor(d.surfaceY);
        for (int i = 0; i < SITE_SAMPLES; i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * o.searchRadius());
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * o.searchRadius());
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            int y = Math.min(top - 1, baseY + PERCH_UP);
            SCAN.set(x, y, z);
            BlockState state = level.getBlockState(SCAN);
            if (!o.plants().test(state)) {
                // Columna de una planta alta: prueba el bloque de abajo (cerca del agua).
                y--;
                SCAN.set(x, y, z);
                state = level.getBlockState(SCAN);
                if (!o.plants().test(state)) {
                    continue;
                }
            }
            double water = waterNear(level, x, y, z);
            if (Double.isNaN(water)) {
                continue;
            }
            SCAN.set(x, y, z);
            VoxelShape shape = state.getShape(level, SCAN);
            double height = shape.isEmpty() ? DEFAULT_TOP : shape.max(Direction.Axis.Y);
            double dx = x + 0.5 - c.x;
            double dz = z + 0.5 - c.z;
            float weight = 1f / (1f + (float) Math.sqrt(dx * dx + dz * dz));
            for (int k = 0; k < n; k++) {
                Creature m = NEIGHBOURS[k];
                if (m == c || m.damselfly == null || !m.damselfly.territorial() || m.variety != c.variety) {
                    continue;
                }
                double mx = x + 0.5 - m.x;
                double mz = z + 0.5 - m.z;
                if (mx * mx + mz * mz < o.maleRadius() * o.maleRadius()) {
                    weight *= MALE_BIAS;
                    break;
                }
            }
            total += weight;
            if (c.rng.nextFloat() * total >= weight) {
                continue;
            }
            d.homeX = x + 0.5;
            d.homeY = y + height;
            d.homeZ = z + 0.5;
            d.waterX = waterColX + 0.5;
            d.waterZ = waterColZ + 0.5;
            d.waterSurface = water;
            found = true;
        }
        clear(n);
        if (!found) {
            return false;
        }
        ButterflyBrain.takeOff(c, s);
        d.hasHome = true;
        d.settling = false;
        d.openTicks = 0;
        d.mode = DamselflyState.Mode.OVIPOSIT;
        d.laying = false;
        d.travelTicks = 0;
        return true;
    }

    private static void oviposit(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        SpeciesDef.DamselOviposit o = r.oviposit();
        if (!d.laying) {
            if (++d.travelTicks > TRAVEL_TIMEOUT || !d.hasHome) {
                endOviposit(c, s, d, r);
                return;
            }
            if (approach(c, s, d, r, level, true)) {
                d.laying = true;
                d.ticks = between(c, o.durationMin(), o.durationMax());
                d.rippleTimer = o.rippleEvery() / 2;
            }
            return;
        }
        if (!s.perched) {
            endOviposit(c, s, d, r);
            return;
        }
        if (--d.rippleTimer <= 0) {
            d.rippleTimer = o.rippleEvery();
            // La punta hundida: la onda sale donde cae la punta, dentro del bloque de agua mas cercano.
            float back = TIP_BACK * c.size;
            double tx = c.x - c.forward[0] * back;
            double tz = c.z - c.forward[2] * back;
            WaterRipple.emit(c.serial, d.waterX + Mth.clamp(tx - d.waterX, -RIPPLE_REACH, RIPPLE_REACH), d.waterSurface,
                    d.waterZ + Mth.clamp(tz - d.waterZ, -RIPPLE_REACH, RIPPLE_REACH));
        }
        if (--d.ticks <= 0) {
            endOviposit(c, s, d, r);
        }
    }

    private static void endOviposit(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r) {
        d.laying = false;
        releasePartner(c, d);
        d.ticks = perchTicks(c, s, r);
        d.mode = s.perched ? DamselflyState.Mode.PERCH : DamselflyState.Mode.FLUTTER;
    }

    private static boolean partnerValid(Creature c, DamselflyState d) {
        Creature f = d.partner;
        return f != null && !f.removed && f.damselfly != null && f.damselfly.partner == c
                && f.damselfly.mode == DamselflyState.Mode.OVIPOSIT;
    }

    /** Se posa a guard_distance de la hembra (percha cercana) o, si no hay, queda suspendido a su lado. Termina cuando ella termina. */
    private static void guard(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level) {
        if (!partnerValid(c, d)) {
            releasePartner(c, d);
            d.ticks = perchTicks(c, s, r);
            d.mode = s.perched ? DamselflyState.Mode.PERCH : DamselflyState.Mode.FLUTTER;
            return;
        }
        if (s.perched) {
            return;
        }
        Creature f = d.partner;
        double near = r.guardDistance() + GUARD_SLACK;
        double hx = d.homeX - f.x;
        double hz = d.homeZ - f.z;
        boolean homeNear = d.hasHome && hx * hx + hz * hz < near * near;
        if (!homeNear && --d.guardSearch <= 0) {
            d.guardSearch = GUARD_SEARCH_TICKS;
            d.settling = false;
            homeNear = findPerch(c, d, r, level, f.x, f.z, 0f, (float) near);
            d.hasHome = homeNear;
        }
        if (homeNear) {
            approach(c, s, d, r, level, false);
            return;
        }
        double angle = Math.atan2(c.z - f.z, c.x - f.x);
        double gx = f.x + Math.cos(angle) * r.guardDistance();
        double gz = f.z + Math.sin(angle) * r.guardDistance();
        float dist = flyTo(c, s, d, r, level, gx, f.damselfly.waterSurface + GUARD_HOVER_HEIGHT, gz, r.flight().flutterSpeed(),
                r.flight().turnMax(), true);
        if (dist < SETTLE_DISTANCE) {
            hoverAt(c, s, r, gx, f.damselfly.waterSurface + GUARD_HOVER_HEIGHT, gz);
        }
    }

    private static void releasePartner(Creature c, DamselflyState d) {
        Creature p = d.partner;
        if (p != null && p.damselfly != null && p.damselfly.partner == c) {
            p.damselfly.partner = null;
        }
        d.partner = null;
    }

    // ---------------------------------------------------------------- huida

    private static void startFlee(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Butterfly b) {
        releasePartner(c, d);
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        d.mode = DamselflyState.Mode.FLEE;
        d.laying = false;
        d.openTicks = 0;
        d.settling = false;
        SpeciesDef.ButterflyFlight f = b.flight();
        d.ticks = f.fleeMin() + c.rng.nextInt(f.fleeMax() - f.fleeMin() + 1);
        s.zigzagTicks = 0;
    }

    private static void flee(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, SpeciesDef.Butterfly b,
                             Level level, PlayerSense player) {
        float away = (float) Math.atan2(c.z - player.z, c.x - player.x);
        if (--s.zigzagTicks <= 0) {
            s.zigzagTicks = FLEE_ZIG_MIN + c.rng.nextInt(FLEE_ZIG_EXTRA);
            s.zigzagOffset = (c.rng.nextFloat() * 2f - 1f) * b.flight().fleeZigzag();
        }
        float heading = away + s.zigzagOffset;
        flyTo(c, s, d, r, level, c.x + Mth.cos(heading) * LOOKAHEAD, cruiseY(c, s, d, r) + FLEE_CLIMB,
                c.z + Mth.sin(heading) * LOOKAHEAD, r.flight().fleeSpeed(), r.flight().turnMax(), false);
        if (--d.ticks <= 0) {
            startFlutter(c, s, d, r, level, true);
        }
    }

    // ---------------------------------------------------------------- vuelo (copia del de la libelula, sin el toque)

    private static float flyTo(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r, Level level, double gx,
                               double gy, double gz, float goalSpeed, float turnMax, boolean arrive) {
        SpeciesDef.DamselFlight f = r.flight();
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
            climbTo = Math.max(gy, c.y + AVOID_CLIMB);
            desired = c.heading + AVOID_TURN * side(c);
        }
        c.heading = Angles.wrap(c.heading + Mth.clamp(Angles.wrap(desired - c.heading), -turnMax, turnMax));
        float climb = Mth.clamp((float) (climbTo - c.y) * CLIMB_GAIN, -MAX_CLIMB, MAX_CLIMB);
        s.vy += (climb - s.vy) * VERTICAL_SMOOTHING;
        s.vx = Mth.cos(c.heading) * s.flySpeed;
        s.vz = Mth.sin(c.heading) * s.flySpeed;
        move(c, s, d, level);
        return dist;
    }

    private static void move(Creature c, ButterflyState s, DamselflyState d, Level level) {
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
        double floor = d.surfaceY + MIN_CLEARANCE;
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

    /** Suspendida en (x, y, z) con vaiven de ruido; la velocidad cae con brake. */
    private static void hoverAt(Creature c, ButterflyState s, SpeciesDef.Damselfly r, double x, double y, double z) {
        float t = c.age * HOVER_SWAY_RATE;
        double hx = x + HOVER_SWAY * Noise.smooth(c.noiseSeed + 211L, t);
        double hy = y + HOVER_SWAY * 0.5f * Noise.smooth(c.noiseSeed + 223L, t);
        double hz = z + HOVER_SWAY * Noise.smooth(c.noiseSeed + 227L, t);
        s.flySpeed += (0f - s.flySpeed) * r.flight().brake();
        c.x += Mth.clamp(hx - c.x, -HOVER_STEP - s.flySpeed, HOVER_STEP + s.flySpeed) + Mth.cos(c.heading) * s.flySpeed;
        c.z += Mth.clamp(hz - c.z, -HOVER_STEP - s.flySpeed, HOVER_STEP + s.flySpeed) + Mth.sin(c.heading) * s.flySpeed;
        c.y += Mth.clamp(hy - c.y, -HOVER_STEP, HOVER_STEP);
        c.speed = s.flySpeed;
        s.vx = 0f;
        s.vy = 0f;
        s.vz = 0f;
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

    private static boolean solid(Level level, double x, double y, double z) {
        SCAN.set(x, y, z);
        BlockState state = level.getBlockState(SCAN);
        return !state.isAir() && !state.getCollisionShape(level, SCAN).isEmpty();
    }

    private static float side(Creature c) {
        return (c.serial & 1) == 0 ? 1f : -1f;
    }

    // ---------------------------------------------------------------- pose y alas

    /**
     * Eslabones con retraso (como la libelula, tope 0.35). Posada: cuerpo +0.15 y alas plegadas (salvo exhibicion o apertura);
     * exhibicion: cuerpo levantado y cabeceo del abdomen +-swing con ruido; puesta: punta hundida 0.5 rad; en vuelo, alabeo al girar.
     */
    private static void pose(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Damselfly r) {
        d.history[d.historyNext] = c.heading;
        d.historyNext = (d.historyNext + 1) % DamselflyState.HISTORY;
        int current = (d.historyNext - 1 + DamselflyState.HISTORY) % DamselflyState.HISTORY;
        for (int i = 0; i < DamselflyState.SEGMENTS; i++) {
            int lagged = (current - 2 * (i + 1) + 2 * DamselflyState.HISTORY) % DamselflyState.HISTORY;
            float target = s.perched ? 0f : Mth.clamp(Angles.wrap(d.history[lagged] - c.heading), -SEGMENT_MAX_YAW, SEGMENT_MAX_YAW);
            d.segmentYaw[i] += (target - d.segmentYaw[i]) * SEGMENT_EASE;
        }
        c.abdomenYaw = d.segmentYaw[0];
        boolean displaying = d.mode == DamselflyState.Mode.DISPLAY;
        float bodyTarget = displaying ? DISPLAY_BODY_PITCH : s.perched ? PERCH_BODY_PITCH : 0f;
        d.bodyPitch += (bodyTarget - d.bodyPitch) * POSE_EASE;
        float swing = displaying
                ? r.display().abdomenSwing() * Mth.clamp(DISPLAY_GAIN * Noise.smooth(c.noiseSeed + 401L, c.age * DISPLAY_NOISE_RATE),
                -1f, 1f) : 0f;
        d.displaySwing += (swing - d.displaySwing) * 0.5f;
        boolean laying = d.mode == DamselflyState.Mode.OVIPOSIT && d.laying && s.perched;
        d.dip += ((laying ? 1f : 0f) - d.dip) * DIP_EASE;
        float abdomen = (s.perched ? PERCH_ABDOMEN : FLIGHT_ABDOMEN) + d.displaySwing + DIP_ABDOMEN * d.dip;
        c.abdomenPitch += (abdomen - c.abdomenPitch) * POSE_EASE;
        c.headPitch += (-d.bodyPitch * HEAD_COUNTER - c.headPitch) * POSE_EASE;
        float rollTarget = s.perched ? 0f : Mth.clamp(Angles.wrap(c.heading - c.prevHeading) * BANK_GAIN, -BANK_MAX, BANK_MAX);
        d.roll += (rollTarget - d.roll) * POSE_EASE;
        boolean folded = s.perched && !displaying && d.openTicks == 0;
        d.fold += ((folded ? 1f : 0f) - d.fold) * FOLD_EASE;
        float amp = !s.perched ? 1f : displaying ? DISPLAY_AMPLITUDE : OPEN_AMPLITUDE;
        d.amplitude += (amp - d.amplitude) * FOLD_EASE;
        c.surfaceBlend = 1f;
    }

    /** Aleteo a la frecuencia propia (10 a 14 Hz, +-10 %); exhibicion x1.4; apertura posada lenta (2.5 Hz). Plegada, quieta. */
    private static void wings(Creature c, ButterflyState s, DamselflyState d, SpeciesDef.Butterfly b) {
        SpeciesDef.ButterflyWings w = b.wings();
        boolean displaying = d.mode == DamselflyState.Mode.DISPLAY;
        float hz = !s.perched ? s.baseHz : displaying ? s.baseHz * DISPLAY_HZ_FACTOR : OPEN_HZ;
        s.flapHz += (hz - s.flapHz) * w.freqSmoothing();
        s.wingPhase += s.flapHz / TICKS_PER_SECOND;
        boolean moving = !s.perched || displaying || d.openTicks > 0;
        s.flap += ((moving ? 1f : 0f) - s.flap) * FLAP_BLEND_RATE;
    }

    // ---------------------------------------------------------------- utilidades

    private static void remove(Creature c, DamselflyState d) {
        releasePartner(c, d);
        d.displacedBy = null;
        c.removed = true;
    }

    private static int perchTicks(Creature c, ButterflyState s, SpeciesDef.Damselfly r) {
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
