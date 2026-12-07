package com.tinywildlife.ecology;

import com.tinywildlife.TinyWildlife;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Convierte listas de ids ("minecraft:plains", "#minecraft:dirt") en predicados. Lista vacia = todo vale. */
public final class Matchers {
    private Matchers() {
    }

    public static Predicate<Holder<Biome>> biomes(List<String> entries) {
        if (entries.isEmpty()) {
            return biome -> true;
        }
        List<Predicate<Holder<Biome>>> parts = new ArrayList<>();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                TagKey<Biome> tag = TagKey.create(Registries.BIOME, new ResourceLocation(entry.substring(1)));
                parts.add(biome -> biome.is(tag));
            } else {
                ResourceLocation id = new ResourceLocation(entry);
                parts.add(biome -> biome.is(id));
            }
        }
        return biome -> {
            for (int i = 0; i < parts.size(); i++) {
                if (parts.get(i).test(biome)) {
                    return true;
                }
            }
            return false;
        };
    }

    /**
     * Hay suelo permitido en los (minColumn - 1) bloques de abajo de "top" (el de la punta ya se probo).
     * scratch es un cursor que se pisa.
     */
    public static boolean hasColumn(BlockGetter level, BlockPos top, Predicate<BlockState> grounds, int minColumn,
                                    BlockPos.MutableBlockPos scratch) {
        for (int depth = 1; depth < minColumn; depth++) {
            scratch.set(top.getX(), top.getY() - depth, top.getZ());
            if (!grounds.test(level.getBlockState(scratch))) {
                return false;
            }
        }
        return true;
    }

    public static Predicate<BlockState> blocks(List<String> entries) {
        if (entries.isEmpty()) {
            return state -> true;
        }
        List<Predicate<BlockState>> parts = new ArrayList<>();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                TagKey<Block> tag = TagKey.create(Registries.BLOCK, new ResourceLocation(entry.substring(1)));
                parts.add(state -> state.is(tag));
            } else {
                ResourceLocation id = new ResourceLocation(entry);
                Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
                if (block == null) {
                    TinyWildlife.LOGGER.warn("Bloque desconocido en una especie: {}", entry);
                    continue;
                }
                parts.add(state -> state.is(block));
            }
        }
        return state -> {
            for (int i = 0; i < parts.size(); i++) {
                if (parts.get(i).test(state)) {
                    return true;
                }
            }
            return false;
        };
    }
}
