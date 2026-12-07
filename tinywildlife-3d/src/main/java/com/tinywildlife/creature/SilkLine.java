package com.tinywildlife.creature;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * El hilo de una arana colgada: un punto de anclaje en el techo, un largo desplegado que sube y baja, y un pendulo
 * (dos angulos) en cuyo extremo cuelga la arana. Es parte de la entidad: nace, se mueve y desaparece con ella.
 *
 * El largo lo gobierna el cerebro con una velocidad objetivo; aca solo se integra. El pendulo usa la gravedad
 * de la caida de las aranas, asi un hilo largo se balancea mas lento que uno corto, como uno de verdad.
 */
public final class SilkLine {
    /** Misma gravedad que la caida de las aranas (SpiderBrain.GRAVITY). */
    private static final float PENDULUM_GRAVITY = 0.04f;
    /** Con un hilo mas corto que esto el pendulo se pondria demasiado rapido para integrarlo a 20 Hz. */
    private static final float MIN_SWING_LENGTH = 0.6f;
    /** Con 0.02 el vaiven tras un empujon se apaga en unos 5 segundos. */
    private static final float SWING_DAMPING = 0.02f;
    /** Corriente de aire: mueve despacio el punto de reposo del pendulo, unos 3 grados. */
    private static final float WIND_LEAN = 0.05f;
    private static final float WIND_RATE = 0.012f;
    private static final long WIND_SEED_X = 311L;
    private static final long WIND_SEED_Z = 733L;
    /** El seno de este angulo es ~0.52: mas abierto que eso el hilo estaria casi horizontal. */
    private static final float MAX_SWING = 0.55f;
    private static final float MAX_HORIZONTAL_SQ = 0.81f;
    /** Rebote elastico del largo al frenar de golpe: ~12 ticks de periodo y se apaga en ~50. */
    private static final float STRETCH_STIFFNESS = 0.25f;
    private static final float STRETCH_DAMPING = 0.12f;
    private static final float STOP_KICK = 0.6f;
    /** Un frenazo suave (rappel) no rebota; solo uno de caida. */
    private static final float STOP_MIN_SPEED = 0.05f;
    /** Contra un bloque el balanceo vuelve en sentido contrario y con poca fuerza. */
    private static final float WALL_BOUNCE = 0.4f;
    private static final float INITIAL_SWAY = 0.05f;
    /** Con que ganas alcanza la velocidad objetivo en un rappel tranquilo. */
    static final float NORMAL_GAIN = 0.15f;

    public final double anchorX;
    public final double anchorY;
    public final double anchorZ;
    /** Largo desplegado, en bloques. */
    public float length;
    /** Estiramiento elastico sobre el largo (positivo = mas largo). */
    public float stretch;
    /** Tope de largo segun el piso; lo recalcula el cerebro. */
    float maxLength;
    /** Velocidad del largo y a donde apunta (positivo = baja), y con que ganas la alcanza. */
    float speed;
    float goalSpeed;
    float gain = NORMAL_GAIN;

    private final float[] scratch = new float[3];
    private float stretchVelocity;
    private float swayX;
    private float swayZ;
    private float swayVelocityX;
    private float swayVelocityZ;

    SilkLine(double anchorX, double anchorY, double anchorZ, float length, float maxLength, RandomSource rng) {
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.length = length;
        this.maxLength = maxLength;
        this.swayX = (rng.nextFloat() - 0.5f) * 2f * INITIAL_SWAY;
        this.swayZ = (rng.nextFloat() - 0.5f) * 2f * INITIAL_SWAY;
    }

    /** Largo con el rebote: lo que mide el hilo ahora mismo. */
    public float reach() {
        return Math.max(0f, length + stretch);
    }

    /** Frena el largo de golpe. Si venia rapido, el hilo rebota. */
    void brake() {
        float hit = speed;
        speed = 0f;
        goalSpeed = 0f;
        if (hit > STOP_MIN_SPEED) {
            stretchVelocity += hit * STOP_KICK;
        }
    }

    /** Empuja el pendulo con la amplitud (radianes) que alcanzaria, en una direccion al azar. */
    void kick(float amplitude, RandomSource rng) {
        float direction = rng.nextFloat() * Angles.TAU;
        float velocity = amplitude * Mth.sqrt(PENDULUM_GRAVITY / Math.max(MIN_SWING_LENGTH, reach()));
        swayVelocityX += velocity * Mth.cos(direction);
        swayVelocityZ += velocity * Mth.sin(direction);
    }

    /** Avanza un tick y deja a la arana colgando en el extremo (c.x, c.y, c.z). */
    void tick(Creature c, Level level, Lattice lattice) {
        speed += (goalSpeed - speed) * gain;
        length += speed;
        if (length < 0f) {
            length = 0f;
            speed = 0f;
        } else if (length > maxLength) {
            float hit = speed;
            length = maxLength;
            if (speed > 0f) {
                speed = 0f;
                goalSpeed = Math.min(goalSpeed, 0f);
            }
            if (hit > STOP_MIN_SPEED) {
                stretchVelocity += hit * STOP_KICK;
            }
        }
        stretchVelocity += -STRETCH_STIFFNESS * stretch - STRETCH_DAMPING * stretchVelocity;
        stretch += stretchVelocity;

        float omegaSquared = PENDULUM_GRAVITY / Math.max(MIN_SWING_LENGTH, reach());
        float leanX = WIND_LEAN * Noise.smooth(c.noiseSeed + WIND_SEED_X, c.age * WIND_RATE);
        float leanZ = WIND_LEAN * Noise.smooth(c.noiseSeed + WIND_SEED_Z, c.age * WIND_RATE);
        float previousX = swayX;
        float previousZ = swayZ;
        swayVelocityX += -omegaSquared * (swayX - leanX) - SWING_DAMPING * swayVelocityX;
        swayVelocityZ += -omegaSquared * (swayZ - leanZ) - SWING_DAMPING * swayVelocityZ;
        swayX = limit(swayX + swayVelocityX);
        swayZ = limit(swayZ + swayVelocityZ);

        place(c);
        if (!lattice.isFree(level, Mth.floor(c.x), Mth.floor(c.y), Mth.floor(c.z))) {
            swayX = previousX;
            swayZ = previousZ;
            swayVelocityX *= -WALL_BOUNCE;
            swayVelocityZ *= -WALL_BOUNCE;
            place(c);
        }
    }

    /** Deja a la entidad en el extremo del hilo, sin avanzar la simulacion. */
    void place(Creature c) {
        direction(scratch);
        float r = reach();
        c.x = anchorX + scratch[0] * r;
        c.y = anchorY + scratch[1] * r;
        c.z = anchorZ + scratch[2] * r;
    }

    /** Direccion unitaria del hilo, del anclaje hacia la arana. */
    void direction(float[] out) {
        float dx = Mth.sin(swayX);
        float dz = Mth.sin(swayZ);
        float horizontalSq = dx * dx + dz * dz;
        if (horizontalSq > MAX_HORIZONTAL_SQ) {
            float scale = Mth.sqrt(MAX_HORIZONTAL_SQ / horizontalSq);
            dx *= scale;
            dz *= scale;
            horizontalSq = MAX_HORIZONTAL_SQ;
        }
        out[0] = dx;
        out[1] = -Mth.sqrt(1f - horizontalSq);
        out[2] = dz;
    }

    private static float limit(float angle) {
        return Mth.clamp(angle, -MAX_SWING, MAX_SWING);
    }
}
