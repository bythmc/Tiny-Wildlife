package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Nerviosismo de una mosca, sorteado al nacer. Un solo nivel de nerviosismo, con un desvio propio en cada rasgo: la que despega
 * de lejos tambien tiende a despegar sola mas seguido y a asustarse con acercamientos lentos, pero no siempre.
 * El cerebro (fase 4) lee estos valores; aca no hay comportamiento.
 */
public final class FlyTraits {
    /** Cuanto se aparta cada rasgo del nivel de nerviosismo del individuo (fraccion del rango). */
    private static final float TRAIT_SPREAD = 0.2f;
    private static final float TICKS_PER_SECOND = 20f;

    /** Bloques: si algo se acerca a menos de esto, despega. */
    public final float fleeDistance;
    /** Bloques por tick: si algo se acerca a mas de esto, despega. */
    public final float fleeApproachSpeed;
    /** Probabilidad por tick de despegar sin motivo aparente. */
    public final float takeoffPerTick;

    private FlyTraits(float fleeDistance, float fleeApproachSpeed, float takeoffPerTick) {
        this.fleeDistance = fleeDistance;
        this.fleeApproachSpeed = fleeApproachSpeed;
        this.takeoffPerTick = takeoffPerTick;
    }

    static FlyTraits roll(SpeciesDef.Nerves nerves, RandomSource rng) {
        float nervousness = rng.nextFloat();
        float distance = trait(nervousness, rng);
        float approach = trait(nervousness, rng);
        float takeoff = trait(nervousness, rng);
        return new FlyTraits(
                Mth.lerp(distance, nerves.fleeDistanceMin(), nerves.fleeDistanceMax()),
                // Cuanto mas nerviosa, con menos velocidad de acercamiento se asusta.
                Mth.lerp(approach, nerves.approachSpeedMax(), nerves.approachSpeedMin()),
                Mth.lerp(takeoff, nerves.takeoffMin(), nerves.takeoffMax()) / TICKS_PER_SECOND);
    }

    private static float trait(float nervousness, RandomSource rng) {
        return Mth.clamp(nervousness + (rng.nextFloat() - 0.5f) * 2f * TRAIT_SPREAD, 0f, 1f);
    }
}
