package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Lo propio de la libelula, encima de ButterflyState (alas, tabla de la variedad, individuo, vuelo basico): modo, percha, territorio,
 * patrulla, presa, persecucion, puesta y guardia; y lo que dibuja el modelo (eslabones del abdomen, alabeo, alas atras, toque).
 * Solo estado: decide DragonflyBrain, dibuja DragonflyModel.
 */
public final class DragonflyState {
    public enum Mode {
        /** Posada en su percha (o volviendo a ella). De noche o con lluvia queda ahi (roosting). */
        PERCH,
        /** Salida de caza contra una PreyTarget, con intercepcion. */
        SALLY,
        /** Macho territorial: ida y vuelta entre dos extremos sobre el agua. */
        PATROL,
        /** Suspendida en un punto (extremo de patrulla, pausa tras la caza, vaiven antes de posarse); luego sigue con next. */
        HOVER,
        /** Macho residente persiguiendo a un intruso de su variedad. */
        CHASE,
        /** Hembra poniendo: vuelo bajo sobre el agua con toques del abdomen; despues se va. */
        OVIPOSIT,
        /** Macho suspendido junto a una hembra que pone. */
        GUARD,
        /** Huye del jugador (o del residente que la persigue) en zigzag. */
        FLEE
    }

    /** Que sigue a un HOVER. */
    public enum After {
        LAND,
        PATROL,
        RETURN
    }

    /** Historia del rumbo para que cada eslabon siga al anterior con 2 ticks de retraso. */
    static final int HISTORY = 8;
    public static final int SEGMENTS = DragonflyAnatomy.SEGMENTS;

    public final boolean male;
    public final float territoryRadius;
    public final PhantomPrey prey = new PhantomPrey();

    public Mode mode = Mode.PERCH;
    After next = After.RETURN;
    int ticks;
    boolean roosting;

    // Percha propia.
    boolean hasHome;
    double homeX;
    double homeY;
    double homeZ;
    int perchSearch;

    // Superficie de abajo (MOTION_BLOCKING: cuenta el agua) y si es agua.
    public double surfaceY;
    boolean overWater;

    // Territorio y patrulla: centro sobre el agua y dos extremos.
    double centerX;
    double centerZ;
    double endAX;
    double endAZ;
    double endBX;
    double endBZ;
    boolean towardB;
    boolean hasPatrol;
    int patrolTicks;

    // Suspension.
    double hoverX;
    double hoverY;
    double hoverZ;

    // Caza.
    int preyTimer;
    int sallyTicks;

    // Persecucion, guardia y huida.
    public Creature chaseTarget;
    public Creature chasedBy;
    public Creature partner;
    boolean returnToGuard;
    float guardAngle;
    int clatterTimer;

    // Puesta.
    double eggX;
    double eggZ;
    double eggSurface;
    boolean laying;
    boolean leaving;
    float leaveHeading;
    int dipTimer;
    int dipTicks;
    /** Ya toco el agua en este toque (una onda por toque). */
    boolean touched;
    int travelTicks;

    // Pose (para dibujar): eslabones, alabeo, cabeceo del cuerpo, alas atras, suspension, toque del abdomen.
    final float[] history = new float[HISTORY];
    int historyNext;
    public final float[] segmentYaw = new float[SEGMENTS];
    public final float[] prevSegmentYaw = new float[SEGMENTS];
    public float roll;
    public float prevRoll;
    public float bodyPitch;
    public float prevBodyPitch;
    public float wingBack;
    public float prevWingBack;
    public float hover;
    public float prevHover;
    public float dip;
    public float prevDip;

    DragonflyState(SpeciesDef.Dragonfly rules, RandomSource rng) {
        SpeciesDef.Territory t = rules.territory();
        this.male = rng.nextFloat() < t.maleShare();
        this.territoryRadius = Mth.lerp(rng.nextFloat(), t.radiusMin(), t.radiusMax());
        this.guardAngle = rng.nextFloat() * Angles.TAU;
    }

    /** Macho con territorio (todos los machos lo son: "solo los machos son territoriales"). */
    public boolean territorial() {
        return male;
    }
}
