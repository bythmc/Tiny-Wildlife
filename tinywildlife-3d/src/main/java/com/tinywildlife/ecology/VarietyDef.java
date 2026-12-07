package com.tinywildlife.ecology;

import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

/** Variedad de una especie: color y rango de tamano, y donde le toca aparecer. */
public record VarietyDef(
        String id,
        float red,
        float green,
        float blue,
        float sizeMin,
        float sizeMax,
        float weight,
        Predicate<Holder<Biome>> biomes,
        Predicate<BlockState> grounds,
        Look look,
        SpeciesDef.Activity activity) {

    /** Actividad propia de la variedad (campo opcional "activity"; la polilla esfinge es crepuscular); null = la de la especie. */
    public SpeciesDef.Activity activityOr(SpeciesDef.Activity species) {
        return activity != null ? activity : species;
    }

    /**
     * Aspecto extra (solo la mosca). head, thorax, abdomen y legs: tinte propio de cada zona (null = el tinte base de la variedad).
     * sheen: color al que vira el cuerpo visto de canto (tornasol), con sheenStrength de 0 a 1; null = sin tornasol.
     * checkerAbdomen: abdomen de tablero en vez de bandas.
     */
    public record Look(float[] head, float[] thorax, float[] abdomen, float[] legs, float[] sheen, float sheenStrength,
                       boolean checkerAbdomen) {
    }

    public VarietyDef(String id, float red, float green, float blue, float sizeMin, float sizeMax, float weight,
                      Predicate<Holder<Biome>> biomes, Predicate<BlockState> grounds) {
        this(id, red, green, blue, sizeMin, sizeMax, weight, biomes, grounds, null, null);
    }

    /** La misma variedad con otro color (el de un individuo que toma el tinte del suelo). */
    public VarietyDef withTint(float red, float green, float blue) {
        return new VarietyDef(id, red, green, blue, sizeMin, sizeMax, weight, biomes, grounds, look, activity);
    }
}
