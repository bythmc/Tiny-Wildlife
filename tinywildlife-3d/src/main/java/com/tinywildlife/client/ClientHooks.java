package com.tinywildlife.client;

import com.tinywildlife.command.WildlifeCommand;
import com.tinywildlife.ecology.SpeciesLoader;
import com.tinywildlife.population.CreatureManager;
import com.tinywildlife.render.InsectRenderer;
import com.tinywildlife.render.SpiderRenderer;
import com.tinywildlife.render.WebRenderer;
import com.tinywildlife.web.WebManager;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** Enganches del cliente. Esta clase solo se carga en el cliente, nunca en un servidor dedicado. */
public final class ClientHooks {
    private static final CreatureManager MANAGER = new CreatureManager();
    private static final SpiderRenderer RENDERER = new SpiderRenderer();
    private static final InsectRenderer FLY_RENDERER = InsectRenderer.forFlies();
    private static final InsectRenderer CRICKET_RENDERER = InsectRenderer.forCrickets();
    private static final InsectRenderer CAVE_CRICKET_RENDERER = InsectRenderer.forCaveCrickets();
    private static final InsectRenderer GRASSHOPPER_RENDERER = InsectRenderer.forGrasshoppers();
    private static final InsectRenderer BUTTERFLY_RENDERER = InsectRenderer.forButterflies();
    private static final InsectRenderer MOTH_RENDERER = InsectRenderer.forMoths();
    private static final InsectRenderer BUMBLEBEE_RENDERER = InsectRenderer.forBumblebees();
    private static final InsectRenderer DRAGONFLY_RENDERER = InsectRenderer.forDragonflies();
    private static final InsectRenderer DAMSELFLY_RENDERER = InsectRenderer.forDamselflies();
    private static final InsectRenderer FIREFLY_RENDERER = InsectRenderer.forFireflies();
    private static final WebManager WEBS = new WebManager();
    private static final WebRenderer WEB_RENDERER = new WebRenderer();

    private ClientHooks() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ClientHooks::onRegisterReloadListeners);

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.addListener(ClientHooks::onClientTick);
        forgeBus.addListener(ClientHooks::onRenderLevel);
        forgeBus.addListener(ClientHooks::onRegisterCommands);
        forgeBus.addListener(ClientHooks::onLoggingOut);
    }

    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SpeciesLoader());
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        MANAGER.tick(mc);
        WEBS.tick(mc);
    }

    private static void onRenderLevel(RenderLevelStageEvent event) {
        RENDERER.render(event, MANAGER);
        FLY_RENDERER.render(event, MANAGER);
        CRICKET_RENDERER.render(event, MANAGER);
        CAVE_CRICKET_RENDERER.render(event, MANAGER);
        GRASSHOPPER_RENDERER.render(event, MANAGER);
        BUTTERFLY_RENDERER.render(event, MANAGER);
        MOTH_RENDERER.render(event, MANAGER);
        BUMBLEBEE_RENDERER.render(event, MANAGER);
        DRAGONFLY_RENDERER.render(event, MANAGER);
        DAMSELFLY_RENDERER.render(event, MANAGER);
        FIREFLY_RENDERER.render(event, MANAGER);
        WEB_RENDERER.render(event, WEBS);
    }

    private static void onRegisterCommands(RegisterClientCommandsEvent event) {
        WildlifeCommand.register(event.getDispatcher(), MANAGER, WEBS);
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        MANAGER.clear();
        WEBS.clear();
    }
}
