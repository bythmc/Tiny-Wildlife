package com.tinywildlife.creature;

import net.minecraft.world.level.Level;

/** Reparte cada entidad al cerebro que le toca segun el comportamiento de su especie. */
public final class Brains {
    private Brains() {
    }

    static void start(Creature c) {
        switch (c.species.behavior()) {
            case STALKER -> {
                SpiderBrain.start(c);
                SpiderBrain.updateFrame(c, true);
            }
            case DANGLER -> CaveWeaverBrain.start(c);
            case AMBUSHER -> AmbusherBrain.start(c);
            case FLYER -> FlyBrain.start(c);
            case HOPPER -> HopperBrain.start(c);
            case BUTTERFLY -> ButterflyBrain.start(c);
            case MOTH -> MothBrain.start(c);
            case BUMBLEBEE -> BumblebeeBrain.start(c);
            case DRAGONFLY -> DragonflyBrain.start(c);
            case DAMSELFLY -> DamselflyBrain.start(c);
            case FIREFLY -> FireflyBrain.start(c);
        }
    }

    /** Una saltadora de cueva recien construida pasa a caminar bajo el techo (cara de abajo del bloque en ceilingY). */
    public static void perchOnCeiling(Creature c, double ax, double ceilingY, double az) {
        HopperBrain.perchOnCeiling(c, ax, ceilingY, az);
    }

    public static void tick(Creature c, Level level, PlayerSense player, float activity,
                            GroundProbe probe, Lattice lattice) {
        switch (c.species.behavior()) {
            case STALKER -> SpiderBrain.tick(c, level, player, activity, probe, lattice);
            case DANGLER -> CaveWeaverBrain.tick(c, level, player, activity, probe, lattice);
            case AMBUSHER -> AmbusherBrain.tick(c, level, player, activity, probe, lattice);
            case FLYER -> FlyBrain.tick(c, level, player, activity, probe, lattice);
            case HOPPER -> HopperBrain.tick(c, level, player, activity, probe, lattice);
            case BUTTERFLY -> ButterflyBrain.tick(c, level, player, activity, probe, lattice);
            case MOTH -> MothBrain.tick(c, level, player, activity, probe, lattice);
            case BUMBLEBEE -> BumblebeeBrain.tick(c, level, player, activity, probe);
            case DRAGONFLY -> DragonflyBrain.tick(c, level, player, activity, probe);
            case DAMSELFLY -> DamselflyBrain.tick(c, level, player, activity, probe);
            case FIREFLY -> FireflyBrain.tick(c, level, player, activity, probe);
        }
    }
}
