package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.RandomSource;

/**
 * Lo propio de la damisela, encima de ButterflyState, copia recortada de DragonflyState: modo, percha, presa, exhibicion, puesta
 * posada y guardia; y lo que dibuja el modelo (eslabones, plegado de alas, apertura del caloptérix, cabeceo de exhibicion, punta
 * hundida). Solo estado: decide DamselflyBrain, dibuja DamselflyModel.
 */
public final class DamselflyState {
    public enum Mode {
        /** Posada en su percha. De noche o con lluvia queda ahi (roosting). */
        PERCH,
        /** Revoloteo flojo hacia una percha (la propia o una nueva), con vaiven antes de posarse. */
        FLUTTER,
        /** Salida de caza corta contra una PreyTarget; vuelve a la misma percha. */
        SALLY,
        /** Macho posado: aleteo y cabeceo del abdomen ante otro macho de su variedad. */
        DISPLAY,
        /** Hembra: vuela a una planta junto al agua, se posa y pone con la punta hundida. */
        OVIPOSIT,
        /** Macho posado cerca de una hembra que pone. */
        GUARD,
        /** Huye del jugador en zigzag. */
        FLEE
    }

    static final int HISTORY = 8;
    public static final int SEGMENTS = DamselflyAnatomy.SEGMENTS;

    public final boolean male;
    public final PhantomPrey prey = new PhantomPrey();

    public Mode mode = Mode.PERCH;
    int ticks;
    boolean roosting;

    // Percha propia.
    boolean hasHome;
    double homeX;
    double homeY;
    double homeZ;
    int perchSearch;
    /** Suspendida antes de posarse: ticks que faltan (0 = todavia volando hacia la percha). */
    int settleTicks;
    boolean settling;

    // Superficie de abajo (MOTION_BLOCKING: cuenta el agua).
    public double surfaceY;
    boolean overWater;

    // Caza.
    int preyTimer;
    int sallyTicks;
    boolean sallyReturn;
    double pauseX;
    double pauseY;
    double pauseZ;

    // Exhibicion, puesta, guardia.
    /** Macho que la desplazo con su exhibicion: busca percha lejos de el. */
    public Creature displacedBy;
    public Creature partner;
    /** Modo al que vuelve al terminar la exhibicion (PERCH o GUARD). */
    Mode afterDisplay = Mode.PERCH;
    boolean laying;
    int travelTicks;
    double waterX;
    double waterZ;
    double waterSurface;
    int rippleTimer;
    int guardSearch;

    // Apertura de alas posada (caloptérix).
    int openTicks;

    // Pose (para dibujar).
    final float[] history = new float[HISTORY];
    int historyNext;
    public final float[] segmentYaw = new float[SEGMENTS];
    public final float[] prevSegmentYaw = new float[SEGMENTS];
    public float roll;
    public float prevRoll;
    public float bodyPitch;
    public float prevBodyPitch;
    /** 0 = alas en vuelo, 1 = plegadas sobre el abdomen. */
    public float fold;
    public float prevFold;
    /** Cabeceo de exhibicion (rad, ya con su onda) y punta hundida de la puesta (0..1). */
    public float displaySwing;
    public float prevDisplaySwing;
    public float dip;
    public float prevDip;
    /** Amplitud del aleteo relativa (1 en vuelo; menor al abrir posada). */
    public float amplitude;
    public float prevAmplitude;

    DamselflyState(SpeciesDef.Damselfly rules, RandomSource rng) {
        this.male = rng.nextFloat() < rules.maleShare();
    }

    /** Todos los machos defienden su percha (exhibicion, sin persecucion). */
    public boolean territorial() {
        return male;
    }
}
