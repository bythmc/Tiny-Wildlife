package com.tinywildlife.population;

import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.PlayerSense;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Aparicion natural de las saltadoras (el grillo). Cada intento corre las reglas de la mas barata a la mas cara y corta en la
 * primera que falla:
 *   1. suelo permitido (el de la especie);
 *   2. actividad: se sortea contra la actividad del momento (hora y lluvia), asi de noche sale seguido y de dia casi nunca;
 *   3. tope local y separacion minima (SpatialGrid);
 *   4. que no aparezca a la vista (regla del proyecto: lejos, fuera del cono de vision o tapado): lleva un rayo, por eso va
 *      despues de lo barato;
 *   5. peso por bioma, solo si paso todo lo anterior.
 * Sale solo o en grupos de 2 a 3 dispersos, sin pasar el tope local ni el global. El comando summon no pasa por aca.
 */
final class HopperSpawner {
    private final SpawnDirector director;
    private final SurfaceSpots spots;
    private final double[] samplePoint = new double[2];

    HopperSpawner(SpawnDirector director) {
        this.director = director;
        this.spots = new SurfaceSpots(director);
    }

    boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                       SpeciesDef species, float activity) {
        RandomSource rng = director.random();
        SpeciesDef.Spawn spawn = species.spawn();
        director.sampleAround(sense, spawn, samplePoint);
        double px = samplePoint[0];
        double pz = samplePoint[1];

        // Antes de las reglas: el punto tiene que estar cargado y tener superficie.
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }
        double top = spots.surfaceTop(manager, level, sense, px, pz);
        if (Double.isNaN(top)) {
            return false;
        }

        // 1. Suelo.
        BlockPos ground = spots.groundAt(level, px, top, pz);
        BlockState groundState = level.getBlockState(ground);
        if (!species.grounds().test(groundState)) {
            return false;
        }
        // 2. Actividad.
        if (rng.nextFloat() >= activity) {
            return false;
        }
        // 3. Tope local y separacion.
        if (manager.grid().count(px, pz, spawn.localRadius(), species) >= spawn.localCap()
                || manager.grid().anyWithin(px, pz, spawn.minSpacing())) {
            return false;
        }
        // 4. A la vista.
        if (!director.isHiddenFromPlayer(level, player, sense, px, top, pz)) {
            return false;
        }
        // 5. Bioma.
        Holder<Biome> biome = level.getBiome(ground);
        if (!species.biomes().test(biome) || rng.nextFloat() >= species.hopper().biomeWeights().at(biome)) {
            return false;
        }

        VarietyDef variety = director.chooseVariety(species, biome, groundState);
        manager.add(new Creature(species, variety, director.nextSerial(), rng.nextLong(), px, top, pz), level);
        spots.placeGroup(manager, level, species, px, top, pz, species.hopper().group(), spawn.minSpacing());
        return true;
    }
}
