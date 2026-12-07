package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.population.SpatialGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cerebro de la luciernaga (LUCIERNAGA_PROMPTS F3 y F4). Estados: DRIFT, PERCH, DROP, APPROACH, LAND_NEAR. El destello es una capa
 * aparte del movimiento: una maquina por individuo arma la secuencia del patron (un destello, rafaga o brillo fijo, con +-12 % en cada
 * duracion) y la envolvente (subida lineal, caida exponencial) da la intensidad 0..1.
 *
 * Vuelo sin busqueda de camino: rumbo con ruido muy lento, 3 puntos al frente para esquivar, aceleracion 0.1 y frenado 0.15. La
 * amarilla hace el arco en J; la verde se acerca al centroide de su celda; la azul casi siempre suspendida. Cada 10 ticks mira la
 * luz de bloque: con 6 o mas sigue el gradiente hacia menos luz y se apaga de a poco hasta 12. Susto: se apaga en 4 ticks y cae.
 * Al amanecer o con lluvia todas se posan sin luz y se eliminan fuera de vista.
 *
 * Dialogo (amarilla y verde): al destellar (o al terminar la rafaga) el macho consulta la grilla por hembras posadas a 8 bloques;
 * cada una responde con un destello tras 1.6 a 2.2 s; si el macho se ve desde la hembra (un rayo por respuesta), va hacia ella y se
 * posa cerca. Sincronia (verde): Kuramoto con el campo medio de su celda (PhaseField). Sin asignaciones por tick (salvo el rayo de
 * cada respuesta y el de fuera de vista al amanecer, que la API de Minecraft exige con objetos nuevos).
 */
final class FireflyBrain {
    private static final int SENSE_TICKS = 5;
    private static final double DESPAWN_DISTANCE = 64.0;
    private static final float PLAYER_BODY_HEIGHT = 1.0f;
    private static final float VIEW_HALF_ANGLE_COS = 0.4226f;
    private static final int HIDE_CHECK_TICKS = 20;
    private static final double EYE_RAY_LIFT = 0.05;
    private static final float TICK_MS = 50f;
    private static final int TICKS_PER_SECOND = 20;

    // Reaccion al jugador (como la mariposa): agachado, 0.6 del radio; corriendo, el doble del de alerta.
    private static final float RUN_SPEED = 0.22f;
    private static final float CROUCH_FACTOR = 0.6f;
    private static final float RUN_ALERT_FACTOR = 2f;

    // Vuelo.
    private static final float WANDER_RATE = 0.006f;
    private static final float WANDER_SWING = Angles.PI;
    private static final float ALTITUDE_NOISE = 0.15f;
    private static final float ALTITUDE_NOISE_RATE = 0.02f;
    private static final float HOVER_NOISE_RATE = 0.01f;
    private static final float CLIMB_GAIN = 0.08f;
    private static final float MAX_CLIMB = 0.03f;
    private static final float VERTICAL_SMOOTHING = 0.3f;
    private static final float MIN_CLEARANCE = 0.1f;
    /** Los 3 puntos al frente (bloques) que mira para esquivar. */
    private static final float[] PROBE_AHEAD = {0.3f, 0.6f, 1.0f};
    private static final float AVOID_CLIMB = 0.8f;
    private static final float AVOID_TURN = 0.7f;
    private static final float BLOCKED_SPEED_FACTOR = 0.3f;
    private static final float WATER_TOP = 0.89f;
    /** Con luz arriba o abajo, sube o baja esto la altura buscada. */
    private static final float LIGHT_VERTICAL_STEP = 1f;
    private static final int LIGHT_PROBE = 2;
    /** Rumbo de las 4 vecinas horizontales (+x, -x, +z, -z): x avanza con cos y z con sen del rumbo. */
    private static final float[] DIR_ANGLE = {0f, Angles.PI, Angles.HALF_PI, -Angles.HALF_PI};
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 0, 0, 1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 0, 0};

    // Posado, caida y aterrizaje.
    private static final float MAX_FALL = 0.4f;
    private static final float DROP_DRAG = 0.8f;
    private static final float REST_DESCENT = 0.03f;
    private static final int LAND_SCAN = 24;
    private static final double DEFAULT_TOP = 1.0;
    private static final int PERCH_SAMPLES = 16;
    private static final float PERCH_RADIUS = 3f;
    private static final int PERCH_DOWN = 2;
    private static final int PERCH_UP = 2;
    private static final float TAKEOFF_LIFT = 0.02f;

    // Dialogo.
    private static final int APPROACH_TIMEOUT = 400;
    private static final float APPROACH_SPEED_FACTOR = 1.3f;
    private static final float ARRIVE_GAIN = 0.25f;
    private static final float ARRIVE_MIN_SPEED = 0.006f;
    private static final float LAND_REACH = 0.12f;
    /** A mas de esto en horizontal se acerca por arriba de la hembra; despues baja. */
    private static final float APPROACH_HIGH = 1f;
    private static final float APPROACH_ABOVE = 0.6f;
    private static final float SUITOR_MARGIN = 2f;

    // Destello.
    private static final float ENVELOPE_FLOOR = 0.002f;
    private static final float FALL_TIME_CONSTANTS = 3f;
    private static final float FADE_BACK = 0.1f;
    /** Brillo fijo de la azul: base y velocidad del pulso de ruido. */
    private static final float GLOW_BASE = 0.85f;
    private static final float GLOW_PULSE_RATE = 0.05f;

    // Pose.
    private static final float ELYTRA_EASE = 0.3f;
    private static final float FLAP_EASE = 0.35f;
    private static final float WING_PHASE_PER_TICK = 1.6f;
    private static final float FLIGHT_PITCH = 0.35f;
    private static final float PITCH_EASE = 0.2f;
    private static final float FLIGHT_ABDOMEN = -0.12f;
    private static final float PERCH_ABDOMEN = 0.02f;
    /** La hembra levanta la linterna al responder. */
    private static final float SIGNAL_ABDOMEN = 0.25f;
    private static final float SIGNAL_THRESHOLD = 0.05f;
    private static final float HEAD_TUCK_PITCH = -0.35f;
    private static final float POSE_EASE = 0.25f;

    private static final Creature[] NEIGHBOURS = new Creature[32];
    private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

    private FireflyBrain() {
    }

    static void start(Creature c) {
        FireflyState f = c.firefly;
        SpeciesDef.Firefly r = c.species.firefly();
        f.groundY = c.y;
        startDark(c, f, r, f.fv.pattern());
        // La primera oscuridad va cortada al azar: las que nacen juntas no destellan juntas.
        f.stageMs *= c.rng.nextFloat();
        if (f.female) {
            f.mode = FireflyState.Mode.PERCH;
            f.perched = true;
            c.y = f.groundY + c.species.anatomy().stanceHeight() * c.size;
        } else {
            f.mode = FireflyState.Mode.DRIFT;
            c.y = f.groundY + altitude(c, f);
        }
        c.prevY = c.y;
        c.heading = f.wanderBase;
        c.prevHeading = c.heading;
        c.headPitch = HEAD_TUCK_PITCH;
        c.prevHeadPitch = c.headPitch;
        SpiderBrain.updateFrame(c, true);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe) {
        FireflyState f = c.firefly;
        SpeciesDef.Firefly r = c.species.firefly();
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
        f.prevIntensity = f.intensity;
        f.prevElytra = f.elytra;
        f.prevFlap = f.flap;
        f.prevWingPhase = f.wingPhase;
        f.prevPitch = f.pitch;

        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }
        PhaseField.begin(level.getGameTime());
        validate(c, f);

        double dx = player.x - c.x;
        double dy = player.y + PLAYER_BODY_HEIGHT - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > DESPAWN_DISTANCE) {
            remove(c, f);
            return;
        }
        if ((c.age + c.serial) % SENSE_TICKS == 0 && !f.perched) {
            senseGround(c, f, level, probe);
        }
        if ((c.age + c.serial) % r.lightCheckTicks() == 0) {
            senseLight(c, f, r, level);
        }

        boolean active = activity >= r.dawnActivity();
        if (!active && !f.resting) {
            startRest(c, f, r, level);
        } else if (active && f.resting) {
            f.resting = false;
            if (!f.female && f.mode == FireflyState.Mode.PERCH) {
                takeOff(c, f);
            }
        }
        if (f.resting && (c.age + c.serial) % HIDE_CHECK_TICKS == 0 && hidden(c, level, player, r.flight().hiddenDistance())) {
            remove(c, f);
            return;
        }
        if (threatened(c, f, player, dist)) {
            if (f.female) {
                f.quietTicks = Math.max(f.quietTicks, between(c, r.drop().stillMin(), r.drop().stillMax()));
                f.answerTicks = 0;
                f.answerTo = null;
            } else if (f.mode == FireflyState.Mode.DRIFT || f.mode == FireflyState.Mode.APPROACH) {
                startDrop(c, f, r, level);
            }
        }

        switch (f.mode) {
            case DRIFT -> drift(c, f, r, level);
            case PERCH -> perch(c, f, r, level);
            case DROP -> drop(c, f, r, level);
            case APPROACH -> approach(c, f, r, level);
            case LAND_NEAR -> landNear(c, f);
        }
        if (c.removed) {
            return;
        }
        flash(c, f, r);
        dialogue(c, f, r, level);
        pose(c, f);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- sentidos

    /** Suelo de abajo: el heightmap (cuenta agua y hojas); bajo un techo, el sondeo hacia abajo. */
    private static void senseGround(Creature c, FireflyState f, Level level, GroundProbe probe) {
        int bx = Mth.floor(c.x);
        int bz = Mth.floor(c.z);
        int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        if (h > c.y + 0.5) {
            double ground = probe.surfaceY(level, c.x, c.z, c.y, c.y - 16.0);
            if (!Double.isNaN(ground)) {
                f.groundY = ground;
            }
            return;
        }
        SCAN.set(bx, h - 1, bz);
        f.groundY = level.getBlockState(SCAN).getFluidState().is(FluidTags.WATER) ? h - 1 + WATER_TOP : h;
    }

    /**
     * Luz de bloque (no la del cielo) en su celda; con light_avoid_from o mas, la vecina mas oscura de las 6 a LIGHT_PROBE bloques da
     * el gradiente. La linterna se multiplica por max(0, 1 - (luz - desde) / (hasta - desde)).
     */
    private static void senseLight(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        int bx = Mth.floor(c.x);
        int by = Mth.floor(c.y);
        int bz = Mth.floor(c.z);
        SCAN.set(bx, by, bz);
        int center = level.getBrightness(LightLayer.BLOCK, SCAN);
        f.lightLevel = center;
        f.lightDir = -1;
        if (center >= r.lightAvoidFrom()) {
            int best = center;
            for (int k = 0; k < 6; k++) {
                SCAN.set(bx + DX[k] * LIGHT_PROBE, by + DY[k] * LIGHT_PROBE, bz + DZ[k] * LIGHT_PROBE);
                int v = level.getBrightness(LightLayer.BLOCK, SCAN);
                if (v < best) {
                    best = v;
                    f.lightDir = k;
                }
            }
        }
        f.lightFactor = Mth.clamp(1f - (center - r.lightAvoidFrom()) / (float) (r.lightDimTo() - r.lightAvoidFrom()), 0f, 1f);
    }

    private static boolean threatened(Creature c, FireflyState f, PlayerSense player, float dist) {
        float crouch = player.crouching ? CROUCH_FACTOR : 1f;
        SpeciesDef.Pace pace = c.species.pace();
        if (dist < pace.panicRadius() / f.boldness * crouch) {
            return true;
        }
        if (player.speed < PlayerSense.STILL_SPEED) {
            return false;
        }
        float alert = pace.alertRadius() * (player.speed > RUN_SPEED ? RUN_ALERT_FACTOR : 1f);
        return dist < alert / f.boldness * crouch;
    }

    /** Oculta = lejos, fuera del cono de vision o tapada por un bloque (como la aparicion). */
    private static boolean hidden(Creature c, Level level, PlayerSense player, float distance) {
        double dx = c.x - player.x;
        double dz = c.z - player.z;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > distance) {
            return true;
        }
        if (d > 1e-3 && (dx * player.lookX + dz * player.lookZ) / d < VIEW_HALF_ANGLE_COS) {
            return true;
        }
        LocalPlayer viewer = Minecraft.getInstance().player;
        if (viewer == null) {
            return true;
        }
        ClipContext context = new ClipContext(player.eye, new Vec3(c.x, c.y + EYE_RAY_LIFT, c.z), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, viewer);
        return level.clip(context).getType() == HitResult.Type.BLOCK;
    }

    // ---------------------------------------------------------------- estados

    private static void drift(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        float goal = f.wanderBase + WANDER_SWING * Noise.smooth(c.noiseSeed + 7L, c.age * WANDER_RATE);
        double targetY = f.groundY + altitude(c, f);
        if (f.lightDir >= 0 && f.lightDir < 4) {
            goal = DIR_ANGLE[f.lightDir];
        } else if (f.lightDir == 4) {
            targetY += LIGHT_VERTICAL_STEP;
        } else if (f.lightDir == 5) {
            targetY -= LIGHT_VERTICAL_STEP;
        }
        if (f.fv.sync() && PhaseField.read(c.x, c.z, r.sync().cell()) && PhaseField.members > 1) {
            // Atraccion al centroide de la celda: mas fuerte cuanto mas lejos, completa a swarm_max (no se aleja mas que eso).
            double cx = PhaseField.centerX - c.x;
            double cz = PhaseField.centerZ - c.z;
            float d = (float) Math.sqrt(cx * cx + cz * cz);
            if (d > 1e-3f) {
                float toward = (float) Math.atan2(cz, cx);
                float weight = r.swarmPull() * Mth.clamp(d / r.swarmMax(), 0f, 1f);
                goal = Angles.wrap(goal + Angles.wrap(toward - goal) * weight);
            }
        }
        float cruise = f.fv.cruise();
        float goalSpeed = f.fv.pattern().kind() == SpeciesDef.PatternKind.GLOW
                ? cruise * Math.max(0f, Noise.smooth(c.noiseSeed + 19L, c.age * HOVER_NOISE_RATE)) : cruise;
        fly(c, f, r, level, goal, goalSpeed, targetY, f.fv.jArc());
    }

    private static void perch(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        if (f.female && !f.seated) {
            seatFemale(c, f, r, level);
            return;
        }
        if (f.perched) {
            c.speed = 0f;
            return;
        }
        // Macho que se posa sin luz (amanecer o lluvia): baja derecho hasta lo que haya abajo.
        c.y = Math.max(f.settleY, c.y - REST_DESCENT);
        c.speed = 0f;
        if (c.y <= f.settleY + 1e-3) {
            c.y = f.settleY;
            f.perched = true;
        }
    }

    private static void drop(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        if (f.perched) {
            if (--f.ticks <= 0) {
                takeOff(c, f);
            }
            return;
        }
        float stance = c.species.anatomy().stanceHeight() * c.size;
        f.settleY = landingY(c, r, level, c.x, c.y, c.z) + stance;
        f.vy = Math.max(f.vy - r.drop().gravity(), -MAX_FALL);
        f.speed *= DROP_DRAG;
        move(c, f, level, Mth.cos(c.heading) * f.speed, 0f, Mth.sin(c.heading) * f.speed, false);
        c.y = Math.max(f.settleY, c.y + f.vy);
        if (c.y <= f.settleY + 1e-3) {
            c.y = f.settleY;
            f.vy = 0f;
            f.speed = 0f;
            f.perched = true;
            c.landTicks = Creature.LAND_SQUASH_TICKS;
            f.ticks = Math.round(between(c, r.drop().stillMin(), r.drop().stillMax()) * f.restlessness);
        }
    }

    private static void approach(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        if (--f.ticks <= 0) {
            release(f);
            f.mode = FireflyState.Mode.DRIFT;
            return;
        }
        float stance = c.species.anatomy().stanceHeight() * c.size;
        double gx = f.landX;
        double gz = f.landZ;
        double hx = gx - c.x;
        double hz = gz - c.z;
        float horizontal = (float) Math.sqrt(hx * hx + hz * hz);
        double gy = f.landY + stance + (horizontal > APPROACH_HIGH ? APPROACH_ABOVE : 0f);
        double vy = gy - c.y;
        float dist = (float) Math.sqrt(horizontal * horizontal + vy * vy);
        if (horizontal < LAND_REACH && Math.abs(vy) < LAND_REACH) {
            c.x = gx;
            c.y = f.landY + stance;
            c.z = gz;
            f.perched = true;
            f.speed = 0f;
            f.vy = 0f;
            c.landTicks = Creature.LAND_SQUASH_TICKS;
            f.mode = FireflyState.Mode.LAND_NEAR;
            f.ticks = between(c, r.dialogue().stayMin(), r.dialogue().stayMax());
            if (f.target != null) {
                FireflyState t = f.target.firefly;
                t.quietTicks = Math.max(t.quietTicks, r.dialogue().femaleRest());
            }
            return;
        }
        float toward = horizontal > 1e-4f ? (float) Math.atan2(hz, hx) : c.heading;
        float goalSpeed = Math.min(f.fv.cruise() * APPROACH_SPEED_FACTOR, Math.max(ARRIVE_MIN_SPEED, dist * ARRIVE_GAIN));
        fly(c, f, r, level, toward, goalSpeed, gy, false);
    }

    private static void landNear(Creature c, FireflyState f) {
        c.speed = 0f;
        if (--f.ticks <= 0) {
            release(f);
            takeOff(c, f);
        }
    }

    private static void startDrop(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        release(f);
        f.mode = FireflyState.Mode.DROP;
        f.perched = false;
        f.vy = 0f;
        f.settleY = landingY(c, r, level, c.x, c.y, c.z) + c.species.anatomy().stanceHeight() * c.size;
    }

    /** Amanecer o lluvia: se posa sin luz donde esta (los machos bajan derecho) y queda hasta que la eliminan fuera de vista. */
    private static void startRest(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        f.resting = true;
        f.answerTicks = 0;
        f.answerTo = null;
        if (f.female) {
            return;
        }
        release(f);
        if (f.perched && f.mode != FireflyState.Mode.DROP) {
            f.mode = FireflyState.Mode.PERCH;
            return;
        }
        f.mode = FireflyState.Mode.PERCH;
        f.perched = false;
        f.settleY = landingY(c, r, level, c.x, c.y, c.z) + c.species.anatomy().stanceHeight() * c.size;
    }

    private static void takeOff(Creature c, FireflyState f) {
        f.perched = false;
        f.mode = FireflyState.Mode.DRIFT;
        f.vy = TAKEOFF_LIFT;
        f.speed = 0f;
    }

    /** La hembra busca una percha de la tabla a PERCH_RADIUS; si no hay, queda en lo que tenga abajo. */
    private static void seatFemale(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        f.seated = true;
        f.perched = true;
        float stance = c.species.anatomy().stanceHeight() * c.size;
        int baseY = Mth.floor(f.groundY);
        float total = 0f;
        boolean found = false;
        for (int i = 0; i < PERCH_SAMPLES; i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * PERCH_RADIUS);
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * PERCH_RADIUS);
            int y = baseY - PERCH_DOWN + c.rng.nextInt(PERCH_DOWN + PERCH_UP + 1);
            SCAN.set(x, y, z);
            BlockState state = level.getBlockState(SCAN);
            if (!r.perches().test(state)) {
                continue;
            }
            SCAN.set(x, y + 1, z);
            BlockState above = level.getBlockState(SCAN);
            if (!above.isAir() && !above.getCollisionShape(level, SCAN).isEmpty()) {
                continue;
            }
            SCAN.set(x, y, z);
            VoxelShape shape = state.getShape(level, SCAN);
            double top = shape.isEmpty() ? DEFAULT_TOP : shape.max(Direction.Axis.Y);
            double hx = x + 0.5 - c.x;
            double hz = z + 0.5 - c.z;
            float weight = 1f / (1f + (float) Math.sqrt(hx * hx + hz * hz));
            total += weight;
            if (c.rng.nextFloat() * total >= weight) {
                continue;
            }
            c.x = x + 0.5;
            c.y = y + top + stance;
            c.z = z + 0.5;
            found = true;
        }
        if (!found) {
            c.y = landingY(c, r, level, c.x, c.y + 0.5, c.z) + stance;
        }
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
    }

    /**
     * Donde cae o se posa: lo primero hacia abajo desde y con colision, agua o vegetacion de la tabla de perchas (el tope de su forma).
     * Sin nada en LAND_SCAN bloques, el suelo conocido.
     */
    private static double landingY(Creature c, SpeciesDef.Firefly r, Level level, double x, double y, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(y);
        for (int by = top; by >= top - LAND_SCAN; by--) {
            SCAN.set(bx, by, bz);
            BlockState state = level.getBlockState(SCAN);
            if (state.isAir()) {
                continue;
            }
            if (state.getFluidState().is(FluidTags.WATER)) {
                return by + WATER_TOP;
            }
            boolean solid = !state.getCollisionShape(level, SCAN).isEmpty();
            if (!solid && !r.perches().test(state)) {
                continue;
            }
            VoxelShape shape = state.getShape(level, SCAN);
            double surface = by + (shape.isEmpty() ? DEFAULT_TOP : shape.max(Direction.Axis.Y));
            // Si ya esta dentro de la forma (pasto alto), se posa en su punta solo si queda debajo; si no, a su altura.
            return Math.min(surface, y);
        }
        return c.firefly.groundY;
    }

    // ---------------------------------------------------------------- vuelo

    private static float altitude(Creature c, FireflyState f) {
        return Mth.lerp(f.altitudePref, f.fv.altitudeMin(), f.fv.altitudeMax())
                + ALTITUDE_NOISE * Noise.smooth(c.noiseSeed + 29L, c.age * ALTITUDE_NOISE_RATE);
    }

    /** Rumbo hacia goal (tope de giro), velocidad con accel/brake, altura hacia targetY; el arco en J manda en lo vertical. */
    private static void fly(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level, float goal, float goalSpeed,
                            double targetY, boolean jArc) {
        SpeciesDef.FireflyFlight fl = r.flight();
        f.speed += (goalSpeed - f.speed) * (goalSpeed > f.speed ? fl.accel() : fl.brake());
        float desired = goal;
        double climbTo = targetY;
        if (blockedAhead(c, level)) {
            climbTo = Math.max(targetY, c.y + AVOID_CLIMB);
            desired = c.heading + AVOID_TURN * side(c);
        }
        c.heading = Angles.wrap(c.heading + Mth.clamp(Angles.wrap(desired - c.heading), -fl.turnMax(), fl.turnMax()));
        float wantVy = Mth.clamp((float) (climbTo - c.y) * CLIMB_GAIN, -MAX_CLIMB, MAX_CLIMB);
        SpeciesDef.JArc arc = r.jArc();
        if (jArc && f.stage == FireflyState.STAGE_DARK && f.stageMs > 0f && f.stageMs <= arc.downTicks() * TICK_MS) {
            f.vy = -arc.down();
        } else if (jArc && f.sinceFlash < arc.upTicks()) {
            f.vy = arc.up();
        } else {
            f.vy += (wantVy - f.vy) * VERTICAL_SMOOTHING;
        }
        move(c, f, level, Mth.cos(c.heading) * f.speed, f.vy, Mth.sin(c.heading) * f.speed, true);
    }

    private static void move(Creature c, FireflyState f, Level level, float vx, float vy, float vz, boolean keepClearance) {
        double nx = c.x + vx;
        double nz = c.z + vz;
        double ny = c.y + vy;
        if (solid(level, nx, c.y, nz)) {
            nx = c.x;
            nz = c.z;
            f.speed *= BLOCKED_SPEED_FACTOR;
            c.heading = Angles.wrap(c.heading + Angles.HALF_PI * side(c));
        }
        if (vy > 0f && solid(level, nx, ny + 0.1, nz)) {
            ny = c.y;
            f.vy = 0f;
        }
        if (keepClearance) {
            double floor = f.groundY + MIN_CLEARANCE;
            if (ny < floor) {
                ny = Math.max(ny, Math.min(floor, c.y + MAX_CLIMB));
                f.vy = Math.max(f.vy, 0f);
            }
        }
        if (solid(level, nx, ny, nz)) {
            ny = c.y;
            f.vy = 0f;
        }
        c.x = nx;
        c.y = ny;
        c.z = nz;
        c.speed = Mth.sqrt(vx * vx + vz * vz);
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

    // ---------------------------------------------------------------- destello

    /**
     * La capa de luz. Hembra: solo el destello de respuesta. Macho (y la azul): el patron de la variedad; la verde dispara la rafaga
     * con su fase. Posada sin luz (amanecer, lluvia, junto a la hembra) la secuencia se detiene; en DROP se apaga en fade_ticks; con
     * luz de bloque se atenua. La envolvente sube lineal y cae exponencial (no senoidal).
     */
    private static void flash(Creature c, FireflyState f, SpeciesDef.Firefly r) {
        f.flashStarted = false;
        f.burstEnded = false;
        if (f.sinceFlash < Integer.MAX_VALUE / 2) {
            f.sinceFlash++;
        }
        float fadeStep = 1f / r.drop().fadeTicks();
        f.fade = f.mode == FireflyState.Mode.DROP ? Math.max(0f, f.fade - fadeStep) : Math.min(1f, f.fade + FADE_BACK);
        SpeciesDef.Pattern p = f.fv.pattern();
        if (f.female) {
            if (f.quietTicks > 0) {
                f.quietTicks--;
            }
            if (f.answerTicks > 0 && --f.answerTicks == 0 && !f.resting) {
                beginPulse(c, f, r, p, flashMs(c, f, r, p));
                f.flashStarted = true;
            } else if (f.stage == FireflyState.STAGE_ON) {
                f.stageMs -= TICK_MS;
                if (f.stageMs <= 0f) {
                    f.stage = FireflyState.STAGE_DARK;
                }
            }
        } else if (f.resting || f.mode == FireflyState.Mode.LAND_NEAR) {
            f.stage = FireflyState.STAGE_DARK;
        } else {
            advance(c, f, r, p);
        }

        if (f.stage == FireflyState.STAGE_ON) {
            f.env = Math.min(1f, f.env + f.riseStep);
        } else {
            f.env *= f.fallFactor;
            if (f.env < ENVELOPE_FLOOR) {
                f.env = 0f;
            }
        }
        float level = f.env * f.glow * f.lightFactor * f.fade;
        if (p.kind() == SpeciesDef.PatternKind.GLOW) {
            level *= GLOW_BASE * (1f + p.pulse() * Noise.smooth(c.noiseSeed + 313L, c.age * GLOW_PULSE_RATE));
        }
        f.intensity = Mth.clamp(level, 0f, 1f);
    }

    /** Secuencia del patron de un macho (o de la azul) que vuela. */
    private static void advance(Creature c, FireflyState f, SpeciesDef.Firefly r, SpeciesDef.Pattern p) {
        boolean sync = f.fv.sync();
        if (sync) {
            advancePhase(c, f, r, p);
        }
        if (f.stage == FireflyState.STAGE_DARK) {
            if (sync) {
                return;
            }
            f.stageMs -= TICK_MS;
            if (f.stageMs <= 0f) {
                startSequence(c, f, r, p);
            }
            return;
        }
        f.stageMs -= TICK_MS;
        if (f.stageMs > 0f) {
            return;
        }
        if (f.stage == FireflyState.STAGE_GAP) {
            f.pulsesLeft--;
            beginPulse(c, f, r, p, flashMs(c, f, r, p));
            return;
        }
        // Termino un destello (o el brillo fijo).
        if (p.kind() == SpeciesDef.PatternKind.BURST && f.pulsesLeft > 0) {
            f.stage = FireflyState.STAGE_GAP;
            f.stageMs = Math.max(TICK_MS, (p.spacing() - p.flashMax()) * jitter(c, r));
            return;
        }
        if (p.kind() == SpeciesDef.PatternKind.BURST) {
            f.burstEnded = true;
        }
        startDark(c, f, r, p);
    }

    /** Kuramoto con el campo medio de la celda: dtheta = omega + K R sen(psi - theta), en ciclos por tick. */
    private static void advancePhase(Creature c, FireflyState f, SpeciesDef.Firefly r, SpeciesDef.Pattern p) {
        SpeciesDef.Sync sync = r.sync();
        float step = 1f / f.periodTicks;
        if (PhaseField.read(c.x, c.z, sync.cell())) {
            step += sync.coupling() / Angles.TAU * PhaseField.order
                    * Mth.sin(Angles.TAU * (PhaseField.meanPhase - f.phase));
        }
        f.phase += Math.max(0f, step);
        if (f.phase >= 1f) {
            f.phase -= 1f;
            boolean skip = f.skipBurst;
            f.skipBurst = c.rng.nextFloat() < sync.skipChance();
            if (!skip && f.stage == FireflyState.STAGE_DARK) {
                startSequence(c, f, r, p);
            }
        }
        PhaseField.add(c.x, c.y, c.z, sync.cell(), f.phase);
    }

    private static void startSequence(Creature c, FireflyState f, SpeciesDef.Firefly r, SpeciesDef.Pattern p) {
        f.pulsesLeft = p.kind() == SpeciesDef.PatternKind.BURST ? between(c, p.countMin(), p.countMax()) - 1 : 0;
        beginPulse(c, f, r, p, flashMs(c, f, r, p));
        f.flashStarted = true;
    }

    private static void startDark(Creature c, FireflyState f, SpeciesDef.Firefly r, SpeciesDef.Pattern p) {
        f.stage = FireflyState.STAGE_DARK;
        f.stageMs = between(c, p.darkMin(), p.darkMax()) * jitter(c, r);
    }

    private static void beginPulse(Creature c, FireflyState f, SpeciesDef.Firefly r, SpeciesDef.Pattern p, float ms) {
        SpeciesDef.Envelope e = r.envelope();
        float rise = (p.riseMax() > 0 ? between(c, p.riseMin(), p.riseMax()) : between(c, e.riseMin(), e.riseMax())) * jitter(c, r);
        float fall = (p.fallMax() > 0 ? between(c, p.fallMin(), p.fallMax()) : between(c, e.fallMin(), e.fallMax())) * jitter(c, r);
        f.stage = FireflyState.STAGE_ON;
        f.stageMs = ms;
        f.riseStep = Math.min(1f, TICK_MS / Math.max(TICK_MS, rise));
        f.fallFactor = (float) Math.exp(-TICK_MS * FALL_TIME_CONSTANTS / Math.max(TICK_MS, fall));
        f.sinceFlash = 0;
    }

    private static float flashMs(Creature c, FireflyState f, SpeciesDef.Firefly r, SpeciesDef.Pattern p) {
        return between(c, p.flashMin(), p.flashMax()) * f.flashScale * jitter(c, r);
    }

    private static float jitter(Creature c, SpeciesDef.Firefly r) {
        return 1f + (c.rng.nextFloat() * 2f - 1f) * r.envelope().jitter();
    }

    // ---------------------------------------------------------------- dialogo

    private static void dialogue(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        if (!f.fv.females()) {
            return;
        }
        if (f.female) {
            if (f.flashStarted && f.answerTo != null) {
                respond(c, f, r, level);
            }
            return;
        }
        boolean single = f.fv.pattern().kind() == SpeciesDef.PatternKind.SINGLE;
        boolean signal = single ? f.flashStarted : f.burstEnded;
        if (signal && f.mode == FireflyState.Mode.DRIFT && f.lightFactor > 0f) {
            query(c, f, r);
        }
    }

    /** Una consulta a la grilla por destello: cada hembra posada de su variedad, fuera de refractario, responde con answer_chance. */
    private static void query(Creature c, FireflyState f, SpeciesDef.Firefly r) {
        SpatialGrid grid = ButterflyCourtship.grid();
        if (grid == null) {
            return;
        }
        SpeciesDef.Dialogue d = r.dialogue();
        int n = grid.collect(c.x, c.y, c.z, d.radius(), c.species, NEIGHBOURS);
        for (int i = 0; i < n; i++) {
            Creature o = NEIGHBOURS[i];
            FireflyState of = o.firefly;
            if (o == c || o.removed || of == null || !of.female || o.variety != c.variety || of.resting || of.quietTicks > 0
                    || of.answerTicks > 0 || of.mode != FireflyState.Mode.PERCH) {
                continue;
            }
            if (c.rng.nextFloat() >= d.answerChance()) {
                continue;
            }
            of.answerTicks = Math.max(1, Math.round(between(c, d.delayMin(), d.delayMax()) / TICK_MS));
            of.answerTo = c;
        }
        clear(n);
    }

    /** La hembra destella su respuesta: queda refractaria; el macho va si sigue libre, hay lugar y se ve (un rayo). */
    private static void respond(Creature c, FireflyState f, SpeciesDef.Firefly r, Level level) {
        Creature m = f.answerTo;
        f.answerTo = null;
        f.quietTicks = Math.max(f.quietTicks, r.dialogue().refractory());
        FireflyState mf = m.firefly;
        if (m.removed || mf.mode != FireflyState.Mode.DRIFT || mf.resting || suitors(c, r) >= r.dialogue().clusterCap()) {
            return;
        }
        if (!sees(level, c, m)) {
            return;
        }
        SpeciesDef.Dialogue d = r.dialogue();
        mf.target = c;
        mf.mode = FireflyState.Mode.APPROACH;
        mf.ticks = APPROACH_TIMEOUT;
        float angle = m.rng.nextFloat() * Angles.TAU;
        float reach = Mth.lerp(m.rng.nextFloat(), d.landMin(), d.landMax());
        mf.landX = c.x + Mth.cos(angle) * reach;
        mf.landZ = c.z + Mth.sin(angle) * reach;
        float stance = c.species.anatomy().stanceHeight() * c.size;
        mf.landY = landingY(m, r, level, mf.landX, c.y + APPROACH_ABOVE, mf.landZ);
        if (mf.landY < c.y - stance - APPROACH_HIGH * 2f) {
            // Abajo hay un vacio (la hembra esta alta en una planta): se posa a la altura de ella.
            mf.landY = c.y - stance;
        }
    }

    /** Machos que ya van hacia esta hembra o estan junto a ella (contados en la grilla). */
    private static int suitors(Creature female, SpeciesDef.Firefly r) {
        SpatialGrid grid = ButterflyCourtship.grid();
        if (grid == null) {
            return 0;
        }
        int n = grid.collect(female.x, female.y, female.z, r.dialogue().radius() + SUITOR_MARGIN, female.species, NEIGHBOURS);
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (NEIGHBOURS[i].firefly != null && NEIGHBOURS[i].firefly.target == female) {
                count++;
            }
        }
        clear(n);
        return count;
    }

    private static boolean sees(Level level, Creature from, Creature to) {
        LocalPlayer viewer = Minecraft.getInstance().player;
        if (viewer == null) {
            return true;
        }
        ClipContext context = new ClipContext(new Vec3(from.x, from.y + EYE_RAY_LIFT, from.z), new Vec3(to.x, to.y, to.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer);
        return level.clip(context).getType() != HitResult.Type.BLOCK;
    }

    // ---------------------------------------------------------------- pose

    private static void pose(Creature c, FireflyState f) {
        boolean flying = !f.perched;
        f.elytra += ((flying ? 1f : 0f) - f.elytra) * ELYTRA_EASE;
        f.flap += ((flying ? 1f : 0f) - f.flap) * FLAP_EASE;
        f.wingPhase += WING_PHASE_PER_TICK;
        f.pitch += ((flying ? FLIGHT_PITCH : 0f) - f.pitch) * PITCH_EASE;
        float abdomen = flying ? FLIGHT_ABDOMEN : f.female && f.intensity > SIGNAL_THRESHOLD ? SIGNAL_ABDOMEN : PERCH_ABDOMEN;
        c.abdomenPitch += (abdomen - c.abdomenPitch) * POSE_EASE;
        c.headPitch += (HEAD_TUCK_PITCH - c.headPitch) * POSE_EASE;
        c.abdomenYaw = 0f;
        c.surfaceBlend = f.perched ? 1f : 0f;
        if (c.landTicks > 0) {
            c.landTicks--;
        }
    }

    // ---------------------------------------------------------------- utilidades

    /** La hembra que seguia ya no esta: se suelta. La que esperaba responder a un macho eliminado, tambien. */
    private static void validate(Creature c, FireflyState f) {
        if (f.target != null && f.target.removed) {
            f.target = null;
            if (f.mode == FireflyState.Mode.APPROACH) {
                f.mode = FireflyState.Mode.DRIFT;
            }
        }
        if (f.answerTo != null && f.answerTo.removed) {
            f.answerTo = null;
            f.answerTicks = 0;
        }
    }

    private static void release(FireflyState f) {
        f.target = null;
    }

    private static void remove(Creature c, FireflyState f) {
        release(f);
        f.answerTo = null;
        c.removed = true;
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
