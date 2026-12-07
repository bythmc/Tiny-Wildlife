package com.tinywildlife.ecology;

import com.tinywildlife.TinyWildlife;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public final class SpeciesRegistry {
    private static volatile Map<ResourceLocation, SpeciesDef> byId = Map.of();
    private static volatile int generation;

    private SpeciesRegistry() {
    }

    static void replace(Map<ResourceLocation, SpeciesDef> loaded) {
        byId = Collections.unmodifiableMap(new LinkedHashMap<>(loaded));
        generation++;
    }

    public static Collection<SpeciesDef> all() {
        return byId.values();
    }

    /** Cambia cada vez que se recargan los datos; quien guarde especies viejas debe soltarlas. */
    public static int generation() {
        return generation;
    }

    /** Acepta "wolf_spider" suelto: el comando entrega el namespace "minecraft" por defecto. */
    public static SpeciesDef find(ResourceLocation id) {
        SpeciesDef def = byId.get(id);
        if (def == null && id.getNamespace().equals("minecraft")) {
            def = byId.get(new ResourceLocation(TinyWildlife.MOD_ID, id.getPath()));
        }
        return def;
    }
}
