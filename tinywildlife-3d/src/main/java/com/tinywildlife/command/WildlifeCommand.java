package com.tinywildlife.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.tinywildlife.creature.FireflyState;
import com.tinywildlife.ecology.VarietyDef;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.SpeciesRegistry;
import com.tinywildlife.population.CreatureManager;
import com.tinywildlife.web.WebManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** /tinywildlife summon entity [amount] | [variety [amount] | [sex [amount]]], clear [entity]. Corre en el cliente: no toca ningun servidor. */
public final class WildlifeCommand {
    private static final int MAX_SUMMON = 64;
    /** corner_cobweb: una por comando. Pedir mas no suma, y se avisa. */
    private static final int WEB_LIMIT = 1;

    private static final SuggestionProvider<CommandSourceStack> SPECIES_IDS = (context, builder) -> {
        List<ResourceLocation> ids = new ArrayList<>();
        for (SpeciesDef def : SpeciesRegistry.all()) {
            ids.add(def.id());
        }
        ids.add(WebManager.ID);
        return SharedSuggestionProvider.suggestResource(ids, builder);
    };

    /** Variedades de la especie ya escrita en el comando (si existe). */
    private static final SuggestionProvider<CommandSourceStack> VARIETY_IDS = (context, builder) -> {
        SpeciesDef species = SpeciesRegistry.find(ResourceLocationArgument.getId(context, "entity"));
        List<String> ids = new ArrayList<>();
        if (species != null) {
            for (VarietyDef v : species.varieties()) {
                ids.add(v.id());
            }
        }
        return SharedSuggestionProvider.suggest(ids, builder);
    };

    /** Sexo (solo la luciernaga lo usa): macho/male o hembra/female. */
    private static final SuggestionProvider<CommandSourceStack> SEXES = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("macho", "hembra"), builder);

    private WildlifeCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CreatureManager manager,
                                WebManager webs) {
        dispatcher.register(Commands.literal("tinywildlife")
                .then(Commands.literal("summon")
                        .then(Commands.argument("entity", ResourceLocationArgument.id())
                                .suggests(SPECIES_IDS)
                                .executes(ctx -> summon(ctx, manager, webs, null, null, 1))
                                // amount va antes que variety: con "3" ganan los dos al parsear y brigadier se queda con el primero.
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, MAX_SUMMON))
                                        .executes(ctx -> summon(ctx, manager, webs, null, null,
                                                IntegerArgumentType.getInteger(ctx, "amount"))))
                                .then(Commands.argument("variety", StringArgumentType.word())
                                        .suggests(VARIETY_IDS)
                                        .executes(ctx -> summon(ctx, manager, webs,
                                                StringArgumentType.getString(ctx, "variety"), null, 1))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, MAX_SUMMON))
                                                .executes(ctx -> summon(ctx, manager, webs,
                                                        StringArgumentType.getString(ctx, "variety"), null,
                                                        IntegerArgumentType.getInteger(ctx, "amount"))))
                                        // amount va antes que sex por lo mismo que arriba: "3" tambien es una palabra.
                                        .then(Commands.argument("sex", StringArgumentType.word())
                                                .suggests(SEXES)
                                                .executes(ctx -> summon(ctx, manager, webs,
                                                        StringArgumentType.getString(ctx, "variety"),
                                                        StringArgumentType.getString(ctx, "sex"), 1))
                                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, MAX_SUMMON))
                                                        .executes(ctx -> summon(ctx, manager, webs,
                                                                StringArgumentType.getString(ctx, "variety"),
                                                                StringArgumentType.getString(ctx, "sex"),
                                                                IntegerArgumentType.getInteger(ctx, "amount"))))))))
                .then(Commands.literal("clear")
                        .executes(ctx -> clear(manager, webs, null))
                        .then(Commands.argument("entity", ResourceLocationArgument.id())
                                .suggests(SPECIES_IDS)
                                .executes(ctx -> clear(manager, webs,
                                        ResourceLocationArgument.getId(ctx, "entity"))))));
    }

    private static int summon(CommandContext<CommandSourceStack> ctx, CreatureManager manager, WebManager webs,
                              String varietyId, String sexId, int amount) {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "entity");
        if (WebManager.isWebId(id)) {
            return summonWeb(webs, amount);
        }
        SpeciesDef species = SpeciesRegistry.find(id);
        if (species == null) {
            say(Component.translatable("command.tinywildlife.unknown_species", id.toString()));
            return 0;
        }
        VarietyDef variety = null;
        if (varietyId != null) {
            for (VarietyDef v : species.varieties()) {
                if (v.id().equals(varietyId)) {
                    variety = v;
                }
            }
            if (variety == null) {
                say(Component.translatable("command.tinywildlife.unknown_variety", varietyId));
                return 0;
            }
        }
        int sex = -1;
        if (sexId != null) {
            sex = switch (sexId) {
                case "macho", "male" -> 0;
                case "hembra", "female" -> 1;
                default -> -2;
            };
            if (sex == -2) {
                say(Component.translatable("command.tinywildlife.unknown_sex", sexId));
                return 0;
            }
        }
        int placed;
        FireflyState.forceSex(sex);
        try {
            placed = manager.summon(species, variety, amount);
        } finally {
            FireflyState.forceSex(-1);
        }
        if (placed == 0) {
            say(Component.translatable(species.hang() != null
                    ? "command.tinywildlife.no_ceiling" : "command.tinywildlife.no_ground"));
            return 0;
        }
        say(Component.translatable("command.tinywildlife.summoned", placed, speciesName(species)));
        return placed;
    }

    /** Una telarana por comando, y solo si hay una esquina de tres caras a la vista. */
    private static int summonWeb(WebManager webs, int amount) {
        if (amount > WEB_LIMIT) {
            say(Component.translatable("command.tinywildlife.web_limit", WEB_LIMIT));
        }
        int result = webs.summon(Minecraft.getInstance());
        switch (result) {
            case WebManager.PLACED -> say(Component.translatable("command.tinywildlife.web_placed"));
            case WebManager.AT_CAP -> say(Component.translatable("command.tinywildlife.web_cap", webs.size()));
            case WebManager.DISABLED -> say(Component.translatable("command.tinywildlife.webs_off"));
            default -> say(Component.translatable("command.tinywildlife.no_corner"));
        }
        return result == WebManager.PLACED ? 1 : 0;
    }

    private static int clear(CreatureManager manager, WebManager webs, ResourceLocation id) {
        if (id != null && WebManager.isWebId(id)) {
            int removedWebs = webs.clear();
            say(Component.translatable("command.tinywildlife.webs_cleared", removedWebs));
            return removedWebs;
        }
        SpeciesDef species = null;
        if (id != null) {
            species = SpeciesRegistry.find(id);
            if (species == null) {
                say(Component.translatable("command.tinywildlife.unknown_species", id.toString()));
                return 0;
            }
        }
        int removed = manager.clear(species);
        say(Component.translatable("command.tinywildlife.cleared", removed));
        if (id == null) {
            // Sin argumento se limpia todo lo de Tiny Wildlife, telaranas incluidas.
            int removedWebs = webs.clear();
            say(Component.translatable("command.tinywildlife.webs_cleared", removedWebs));
            return removed + removedWebs;
        }
        return removed;
    }

    private static Component speciesName(SpeciesDef species) {
        ResourceLocation id = species.id();
        return Component.translatable("species." + id.getNamespace() + "." + id.getPath());
    }

    private static void say(Component message) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(message, false);
        }
    }
}
