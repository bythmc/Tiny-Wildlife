package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Estado de una mariposa: modo, vuelo, alas, calor, destino, memoria y cortejo. Solo estado: decide ButterflyBrain (y el cortejo,
 * ButterflyCourtship); dibuja ButterflyModel. La posicion de la criatura (x, y, z) es el centro del torax, posada o en vuelo.
 */
public final class ButterflyState {
    public enum Mode {
        /** Vuelo sin destino. */
        DRIFT,
        /** Va hacia una flor (o fruta) elegida. */
        SEEK,
        /** Posada comiendo, con la probóscide extendida. */
        FEED,
        /** Posada al sol con las alas planas, juntando calor. */
        BASK,
        /** En el barro o la arena humeda, junto al agua (la mayoria, machos). */
        PUDDLE,
        /** Refugiada con las alas cerradas (noche, lluvia, atardecer). */
        ROOST,
        /** Huye del jugador en zigzag, subiendo. */
        FLEE,
        /** Cortejo en espiral (ButterflyCourtship). */
        COURT
    }

    /** Individuo: tamano y tinte los pone Creature; aca, lo propio de la mariposa (F3). */
    private static final float MALE_SHARE = 0.5f;
    private static final float WING_SHADE_MIN = 0.92f;
    private static final float FLAP_JITTER = 0.10f;
    private static final float TRAIT_MIN = 0.7f;
    private static final float TRAIT_RANGE = 0.6f;

    public final SpeciesDef.ButterflyVariety v;
    /**
     * Columna del atlas (orden de ButterflyAtlasRects.VARIETIES), que la resuelve el modelo la primera vez que la dibuja (el atlas es
     * del paquete render). -2 sin resolver; -1 si la variedad no tiene alas en el atlas.
     */
    public int atlasColumn = -2;
    public final boolean male;
    /** Brillo de las alas: solo oscurece (0.92 a 1). */
    public final float wingShade;
    public final float flapFactor;
    /** Multiplica los radios de huida (mas valiente = radio menor). */
    public final float boldness;
    /** Multiplica la duracion de DRIFT y FEED. */
    public final float restlessness;
    /** Altura preferida dentro del rango de la variedad (0 a 1). */
    public final float altitudePref;

    public Mode mode = Mode.DRIFT;
    int ticks;
    public float warmth;
    boolean sunny;
    boolean coldBiome;
    /** Posada sobre una superficie (c.normal) o en el aire. */
    public boolean perched;

    // Vuelo.
    public float vx;
    public float vy;
    public float vz;
    float flySpeed;
    float zigzagOffset;
    int zigzagTicks;
    int turnCooldown;
    public double groundY;
    int glideTicks;
    float goalHeading;

    // Alas: fase continua en ciclos (no se envuelve, se interpola entre ticks) y lo que la mezcla con la pose quieta.
    public double wingPhase;
    public double prevWingPhase;
    /** Frecuencia propia (Hz, dentro del rango de la variedad, +-10 %) y la del momento, que la persigue suavizada. */
    final float baseHz;
    public float flapHz;
    /** 1 aleteando, 0 quieta en holdAngle; y el valor del tick anterior. */
    public float flap;
    public float prevFlap;
    public float holdAngle;
    public float prevHoldAngle;
    /** Amplitud y frecuencia relativas del modo (posada en flor, tiritando). */
    public float amplitudeScale = 1f;
    public float prevAmplitudeScale = 1f;
    public boolean feeding;
    int shiverTicks;

    // Destino y memoria (claves de BlockPos).
    boolean hasTarget;
    double tx;
    double ty;
    double tz;
    int targetNormal = Surfaces.UP;
    final long[] memory;
    int memoryNext;
    int seekRetry;
    int roostSearch;
    boolean leaving;

    // Cortejo.
    public Creature partner;
    public boolean courtLeader;
    int courtTicks;
    float helixAngle;
    double courtBaseY;
    float courtRise;
    int suitors;

    ButterflyState(SpeciesDef species, VarietyDef variety, RandomSource rng) {
        SpeciesDef.Butterfly b = species.butterfly();
        this.v = b.varieties().get(variety.id());
        this.male = rng.nextFloat() < MALE_SHARE;
        this.wingShade = Mth.lerp(rng.nextFloat(), WING_SHADE_MIN, 1f);
        this.flapFactor = 1f + (rng.nextFloat() * 2f - 1f) * FLAP_JITTER;
        this.boldness = TRAIT_MIN + TRAIT_RANGE * rng.nextFloat();
        this.restlessness = TRAIT_MIN + TRAIT_RANGE * rng.nextFloat();
        this.altitudePref = rng.nextFloat();
        // La polilla no lleva calor (warmth null): queda siempre lista para volar.
        this.warmth = b.warmth() == null ? 1f : Mth.lerp(rng.nextFloat(), b.warmth().spawnMin(), b.warmth().spawnMax());
        this.memory = new long[b.diet().memory()];
        java.util.Arrays.fill(memory, Long.MIN_VALUE);
        this.baseHz = Mth.lerp(rng.nextFloat(), v.flapMin(), v.flapMax()) * flapFactor;
        this.flapHz = baseHz;
        this.wingPhase = rng.nextFloat();
        this.prevWingPhase = wingPhase;
        this.flap = 1f;
        this.prevFlap = 1f;
    }
}
