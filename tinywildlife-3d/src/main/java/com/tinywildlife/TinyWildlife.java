package com.tinywildlife;

import com.mojang.logging.LogUtils;
import com.tinywildlife.client.ClientHooks;
import com.tinywildlife.config.ClientConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

@Mod(TinyWildlife.MOD_ID)
public final class TinyWildlife {
    public static final String MOD_ID = "tinywildlife";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TinyWildlife() {
        // Mod solo de cliente: en un servidor dedicado no se registra nada.
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        ClientHooks.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
