package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Rasgos de un saltador, sorteados al nacer: nerviosismo, si canta y si planea. El tamano y el tinte los sortea Creature con la variedad,
 * como en toda especie. Un solo nivel de nerviosismo con un desvio propio en cada rasgo: el que huye de lejos tambien tiende a
 * saltar solo mas seguido, pero no siempre. El cerebro (fase 4) lee estos valores; aca no hay comportamiento.
 */
public final class HopperTraits {
    /** Cuanto se aparta cada rasgo del nivel de nerviosismo del individuo (fraccion del rango). */
    private static final float TRAIT_SPREAD = 0.2f;
    private static final float TICKS_PER_SECOND = 20f;

    /** Bloques (de pie): si el jugador se acerca o corre a menos de esto, se congela y huye. */
    public final float fleeDistance;
    /** Probabilidad por tick de dar un salto espontaneo. */
    public final float hopPerTick;
    /** Solo los que cantan (los machos). */
    public final boolean sings;

    /** Abre las alas y planea en los saltos largos (solo en especies con `glide`). */
    public final boolean glider;

    private HopperTraits(float fleeDistance, float hopPerTick, boolean sings, boolean glider) {
        this.fleeDistance = fleeDistance;
        this.hopPerTick = hopPerTick;
        this.sings = sings;
        this.glider = glider;
    }

    static HopperTraits roll(SpeciesDef.Hopper hopper, RandomSource rng) {
        float nervousness = rng.nextFloat();
        float distance = trait(nervousness, rng);
        float hops = trait(nervousness, rng);
        boolean sings = rng.nextFloat() < hopper.song().chance();
        boolean glider = hopper.glide() != null && rng.nextFloat() < hopper.glide().chance();
        SpeciesDef.HopperNerves nerves = hopper.nerves();
        return new HopperTraits(
                // Cuanto mas nervioso, a mayor distancia huye y mas seguido salta.
                Mth.lerp(distance, nerves.fleeDistanceMin(), nerves.fleeDistanceMax()),
                Mth.lerp(hops, nerves.hopsMin(), nerves.hopsMax()) / TICKS_PER_SECOND,
                sings, glider);
    }

    private static float trait(float nervousness, RandomSource rng) {
        return Mth.clamp(nervousness + (rng.nextFloat() - 0.5f) * 2f * TRAIT_SPREAD, 0f, 1f);
    }
}
