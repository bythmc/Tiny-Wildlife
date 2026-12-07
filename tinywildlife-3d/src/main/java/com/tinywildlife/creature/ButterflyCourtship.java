package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.population.SpatialGrid;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Cortejo en espiral de la mariposa (MARIPOSA_PROMPTS F4) y consultas de vecinas (charcos). Cada checkTicks, CreatureManager llama a
 * tick(): cada mariposa libre tira la moneda y busca pareja con la SpatialGrid (no recorre todas). La hembra guia: sube casi vertical
 * con leve deriva; el macho la orbita en helice. Un segundo macho cerca puede sumarse (maximo dos). Sin asignaciones: el arreglo de
 * vecinas se reutiliza.
 */
public final class ButterflyCourtship {
    private static final int MAX_NEIGHBOURS = 32;
    private static final int MAX_SUITORS = 2;
    /** Deriva horizontal de la hembra (bloques por tick). */
    private static final float LEADER_DRIFT = 0.01f;
    /** Ruido del giro de la helice y del alto del macho. */
    private static final float SPIN_NOISE = 0.2f;
    private static final float SPIN_NOISE_RATE = 0.1f;
    private static final float SUITOR_BOB = 0.08f;
    /** Con un bloque a +1 sobre la helice, aborta (F4). */
    private static final double CEILING_CHECK = 1.0;
    private static final float SECOND_SUITOR_PHASE = Angles.PI;
    /** Actividad desde la que cuenta como de dia para cortejar. */
    private static final float DAY_ACTIVITY = 0.5f;

    private static final Creature[] NEIGHBOURS = new Creature[MAX_NEIGHBOURS];
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();
    private static SpatialGrid grid;
    private static int clock;

    private ButterflyCourtship() {
    }

    /** Una vez por tick, despues de reconstruir la grilla. Cada checkTicks de la especie, intenta armar parejas. */
    /** La grilla del tick (la polilla la usa para el tope por fuente de luz). */
    static SpatialGrid grid() {
        return grid;
    }

    public static void tick(List<Creature> creatures, SpatialGrid current, Level level) {
        grid = current;
        clock++;
        int pairs = 0;
        for (int i = 0; i < creatures.size(); i++) {
            Creature c = creatures.get(i);
            if (c.butterfly != null && c.butterfly.mode == ButterflyState.Mode.COURT && c.butterfly.courtLeader) {
                pairs++;
            }
        }
        for (int i = 0; i < creatures.size(); i++) {
            Creature c = creatures.get(i);
            ButterflyState s = c.butterfly;
            if (s == null || c.removed) {
                continue;
            }
            SpeciesDef.Courtship rules = c.species.butterfly().courtship();
            if (rules == null) {
                // La polilla reusa ButterflyState pero no corteja.
                continue;
            }
            if ((clock + c.serial) % rules.checkTicks() != 0 || !free(c, s, rules)) {
                continue;
            }
            if (c.rng.nextFloat() >= rules.chance()) {
                continue;
            }
            if (s.male && tryJoin(c, s, rules)) {
                continue;
            }
            if (pairs < rules.maxPairs() && tryPair(c, s, rules, level)) {
                pairs++;
            }
        }
    }

    /** Libre para cortejar: volando sin destino o buscando, de dia, caliente y sin pareja. */
    private static boolean free(Creature c, ButterflyState s, SpeciesDef.Courtship rules) {
        return !s.perched && s.partner == null && s.warmth >= rules.minWarmth() && c.activity >= DAY_ACTIVITY
                && (s.mode == ButterflyState.Mode.DRIFT || s.mode == ButterflyState.Mode.SEEK);
    }

    private static boolean tryPair(Creature c, ButterflyState s, SpeciesDef.Courtship rules, Level level) {
        int n = grid.collect(c.x, c.y, c.z, rules.partnerRadius(), c.species, NEIGHBOURS);
        for (int i = 0; i < n; i++) {
            Creature o = NEIGHBOURS[i];
            ButterflyState os = o.butterfly;
            if (o == c || os == null || os.male == s.male || o.variety != c.variety || !free(o, os, rules)) {
                continue;
            }
            Creature female = s.male ? o : c;
            Creature male = s.male ? c : o;
            if (ceilingAbove(level, female, rules.helixRadius())) {
                continue;
            }
            begin(female, male, rules);
            clearNeighbours(n);
            return true;
        }
        clearNeighbours(n);
        return false;
    }

    /** Un segundo macho a joinRadius de una hembra que ya corteja se suma a la helice. */
    private static boolean tryJoin(Creature c, ButterflyState s, SpeciesDef.Courtship rules) {
        int n = grid.collect(c.x, c.y, c.z, rules.joinRadius(), c.species, NEIGHBOURS);
        for (int i = 0; i < n; i++) {
            Creature o = NEIGHBOURS[i];
            ButterflyState os = o.butterfly;
            if (os == null || os.mode != ButterflyState.Mode.COURT || !os.courtLeader || os.suitors >= MAX_SUITORS
                    || o.variety != c.variety) {
                continue;
            }
            os.suitors++;
            s.partner = o;
            s.courtLeader = false;
            s.mode = ButterflyState.Mode.COURT;
            s.helixAngle = os.helixAngle + SECOND_SUITOR_PHASE;
            s.glideTicks = 0;
            s.hasTarget = false;
            clearNeighbours(n);
            return true;
        }
        clearNeighbours(n);
        return false;
    }

    private static void begin(Creature female, Creature male, SpeciesDef.Courtship rules) {
        ButterflyState fs = female.butterfly;
        ButterflyState ms = male.butterfly;
        fs.partner = male;
        fs.courtLeader = true;
        fs.mode = ButterflyState.Mode.COURT;
        fs.courtTicks = rules.ticksMin() + female.rng.nextInt(rules.ticksMax() - rules.ticksMin() + 1);
        fs.courtRise = Mth.lerp(female.rng.nextFloat(), rules.riseMin(), rules.riseMax());
        fs.courtBaseY = female.y;
        fs.suitors = 1;
        fs.glideTicks = 0;
        fs.hasTarget = false;
        ms.partner = female;
        ms.courtLeader = false;
        ms.mode = ButterflyState.Mode.COURT;
        ms.helixAngle = (float) Math.atan2(male.z - female.z, male.x - female.x);
        ms.glideTicks = 0;
        ms.hasTarget = false;
    }

    /** Un tick de cortejo (lo llama ButterflyBrain en el modo COURT). */
    static void tickCourt(Creature c, ButterflyState s, SpeciesDef.Butterfly b, Level level) {
        SpeciesDef.Courtship rules = b.courtship();
        Creature partner = s.partner;
        if (partner == null || partner.removed || partner.butterfly == null
                || partner.butterfly.mode != ButterflyState.Mode.COURT) {
            finish(c, s);
            return;
        }
        if (s.courtLeader) {
            // Sube casi vertical, con una deriva horizontal minima en su rumbo.
            float climb = s.courtRise / Math.max(1, s.courtTicks);
            if (ceilingAbove(level, c, rules.helixRadius())) {
                finish(c, s);
                return;
            }
            c.x += Mth.cos(c.heading) * LEADER_DRIFT;
            c.z += Mth.sin(c.heading) * LEADER_DRIFT;
            c.y += Math.min(climb, (s.courtBaseY + s.courtRise - c.y));
            s.vx = Mth.cos(c.heading) * LEADER_DRIFT;
            s.vy = climb;
            s.vz = Mth.sin(c.heading) * LEADER_DRIFT;
            if (--s.courtTicks <= 0 || c.y >= s.courtBaseY + s.courtRise - 1e-3) {
                // Final: la hembra se va en horizontal; los machos vuelven a DRIFT cuando ven que ya no corteja.
                c.heading = c.rng.nextFloat() * Angles.TAU - Angles.PI;
                finish(c, s);
            }
            return;
        }
        // Macho: orbita a la hembra en helice, con ruido en el giro y en la altura.
        s.helixAngle += rules.spin() * (1f + SPIN_NOISE * Noise.smooth(c.noiseSeed + 733L, c.age * SPIN_NOISE_RATE));
        double tx = partner.x + Mth.cos(s.helixAngle) * rules.helixRadius();
        double tz = partner.z + Mth.sin(s.helixAngle) * rules.helixRadius();
        double ty = partner.y + SUITOR_BOB * Noise.smooth(c.noiseSeed + 739L, c.age * SPIN_NOISE_RATE);
        s.vx = (float) (tx - c.x);
        s.vy = (float) (ty - c.y);
        s.vz = (float) (tz - c.z);
        c.x = tx;
        c.y = ty;
        c.z = tz;
        // Mira en el sentido del giro (tangente a la helice).
        c.heading = Angles.wrap(s.helixAngle + Angles.HALF_PI);
    }

    /** Suelta a esta mariposa del cortejo (si era la hembra, los machos lo notan en su proximo tick). */
    static void release(Creature c) {
        ButterflyState s = c.butterfly;
        if (!s.courtLeader && s.partner != null && s.partner.butterfly != null) {
            s.partner.butterfly.suitors = Math.max(0, s.partner.butterfly.suitors - 1);
        }
        s.partner = null;
        s.courtLeader = false;
        s.suitors = 0;
    }

    private static void finish(Creature c, ButterflyState s) {
        release(c);
        s.mode = ButterflyState.Mode.DRIFT;
        s.ticks = 60 + c.rng.nextInt(120);
        s.goalHeading = c.heading;
        s.flySpeed = s.v.cruise();
    }

    private static boolean ceilingAbove(Level level, Creature c, float radius) {
        CURSOR.set(c.x, c.y + CEILING_CHECK, c.z);
        if (!level.getBlockState(CURSOR).getCollisionShape(level, CURSOR).isEmpty()) {
            return true;
        }
        CURSOR.set(c.x + radius, c.y + CEILING_CHECK, c.z + radius);
        return !level.getBlockState(CURSOR).getCollisionShape(level, CURSOR).isEmpty();
    }

    /** La primera mariposa en el barro a radius de c (o null). */
    static Creature nearbyPuddler(Creature c, float radius) {
        if (grid == null) {
            return null;
        }
        int n = grid.collect(c.x, c.y, c.z, radius, c.species, NEIGHBOURS);
        Creature found = null;
        for (int i = 0; i < n && found == null; i++) {
            Creature o = NEIGHBOURS[i];
            if (o != c && o.butterfly != null && o.butterfly.mode == ButterflyState.Mode.PUDDLE && o.butterfly.perched) {
                found = o;
            }
        }
        clearNeighbours(n);
        return found;
    }

    static int countPuddlers(Creature center, float radius) {
        int n = grid.collect(center.x, center.y, center.z, radius, center.species, NEIGHBOURS);
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (NEIGHBOURS[i].butterfly != null && NEIGHBOURS[i].butterfly.mode == ButterflyState.Mode.PUDDLE) {
                count++;
            }
        }
        clearNeighbours(n);
        return count;
    }

    /** No retener referencias a entidades ya soltadas entre ticks. */
    private static void clearNeighbours(int n) {
        for (int i = 0; i < n; i++) {
            NEIGHBOURS[i] = null;
        }
    }

    /** Al cambiar de mundo o limpiar: nada de grillas viejas. */
    public static void reset() {
        grid = null;
    }
}
