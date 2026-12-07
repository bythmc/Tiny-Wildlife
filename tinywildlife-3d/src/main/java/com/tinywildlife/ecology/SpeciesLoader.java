package com.tinywildlife.ecology;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.tinywildlife.TinyWildlife;
import com.tinywildlife.creature.Anatomies;
import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Behavior;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

/** Lee assets/&lt;namespace&gt;/wildlife_species/*.json. Un archivo roto se descarta sin tirar abajo el resto. */
public final class SpeciesLoader extends SimpleJsonResourceReloadListener {
    /** Tope del escaneo de agua cercana de las voladoras: es el paso mas caro de su aparicion. */
    private static final int MAX_WATER_RADIUS = 8;
    private static final int MAX_WATER_HEIGHT = 4;
    private static final String DIRECTORY = "wildlife_species";
    /** Polilla: sin temperatura minima de bioma (no usa calor). */
    private static final float NO_MIN_TEMPERATURE = -10f;

    public SpeciesLoader() {
        super(new Gson(), DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        Map<ResourceLocation, SpeciesDef> loaded = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            try {
                JsonObject root = GsonHelper.convertToJsonObject(file.getValue(), "species");
                loaded.put(file.getKey(), parse(file.getKey(), root));
            } catch (RuntimeException ex) {
                TinyWildlife.LOGGER.error("Especie {} ignorada: {}", file.getKey(), ex.getMessage());
            }
        }
        SpeciesRegistry.replace(loaded);
        TinyWildlife.LOGGER.info("Especies cargadas: {}", loaded.size());
    }

    private static SpeciesDef parse(ResourceLocation id, JsonObject root) {
        String behaviorName = GsonHelper.getAsString(root, "behavior");
        Behavior behavior = Behavior.byName(behaviorName);
        if (behavior == null) {
            throw new JsonParseException("behavior desconocido: " + behaviorName);
        }
        String anatomyName = GsonHelper.getAsString(root, "anatomy");
        Anatomy anatomy = Anatomies.byName(anatomyName);
        if (anatomy == null) {
            throw new JsonParseException("anatomy desconocida: " + anatomyName);
        }
        float bodyLength = GsonHelper.getAsFloat(root, "body_length");
        if (bodyLength <= 0f) {
            throw new JsonParseException("body_length tiene que ser mayor que 0");
        }

        JsonObject spawnJson = GsonHelper.getAsJsonObject(root, "spawn");
        SpeciesDef.Spawn spawn = new SpeciesDef.Spawn(
                GsonHelper.getAsFloat(spawnJson, "weight"),
                GsonHelper.getAsInt(spawnJson, "local_radius"),
                GsonHelper.getAsInt(spawnJson, "local_cap"),
                GsonHelper.getAsFloat(spawnJson, "min_spacing"),
                GsonHelper.getAsInt(spawnJson, "min_distance"),
                GsonHelper.getAsInt(spawnJson, "max_distance"),
                GsonHelper.getAsInt(spawnJson, "interval_ticks"));
        if (spawn.maxDistance() <= spawn.minDistance()) {
            throw new JsonParseException("max_distance tiene que ser mayor que min_distance");
        }

        SpeciesDef.Activity activity = parseActivity(GsonHelper.getAsJsonObject(root, "activity"));

        JsonObject paceJson = GsonHelper.getAsJsonObject(root, "pace");
        int[] stalk = intPair(paceJson, "stalk_ticks");
        int[] burst = intPair(paceJson, "burst_ticks");
        int[] pause = intPair(paceJson, "pause_ticks");
        SpeciesDef.Pace pace = new SpeciesDef.Pace(
                stalk[0], stalk[1], burst[0], burst[1], pause[0], pause[1],
                GsonHelper.getAsFloat(paceJson, "prowl_speed"),
                GsonHelper.getAsFloat(paceJson, "dash_speed"),
                GsonHelper.getAsFloat(paceJson, "flee_speed"),
                GsonHelper.getAsFloat(paceJson, "alert_radius"),
                GsonHelper.getAsFloat(paceJson, "panic_radius"));

        JsonObject climbJson = GsonHelper.getAsJsonObject(root, "climb");
        float climbChance = GsonHelper.getAsFloat(climbJson, "chance");
        float fleeChance = GsonHelper.getAsFloat(climbJson, "flee_chance");
        float speedFactor = GsonHelper.getAsFloat(climbJson, "speed_factor");
        if (climbChance < 0f || climbChance > 1f || fleeChance < 0f || fleeChance > 1f) {
            throw new JsonParseException("chance y flee_chance van de 0 a 1");
        }
        if (speedFactor <= 0f) {
            throw new JsonParseException("speed_factor tiene que ser mayor que 0");
        }
        List<String> excludedBlocks = strings(climbJson, "exclude");
        SpeciesDef.Climb climb = new SpeciesDef.Climb(
                climbChance,
                fleeChance,
                Math.max(0f, GsonHelper.getAsFloat(climbJson, "max_height")),
                GsonHelper.getAsBoolean(climbJson, "ceiling"),
                speedFactor,
                Matchers.blocks(strings(climbJson, "surfaces")),
                // Sin lista de exclusion no se excluye nada (a diferencia de las demas listas, vacia no es "todo").
                excludedBlocks.isEmpty() ? state -> false : Matchers.blocks(excludedBlocks));

        SpeciesDef.Altitude altitude = root.has("altitude")
                ? parseAltitude(GsonHelper.getAsJsonObject(root, "altitude"))
                : SpeciesDef.Altitude.ANY;
        SpeciesDef.Cave cave = root.has("cave") ? parseCave(GsonHelper.getAsJsonObject(root, "cave")) : null;
        SpeciesDef.Hang hang = root.has("hang") ? parseHang(GsonHelper.getAsJsonObject(root, "hang")) : null;
        if (behavior == Behavior.DANGLER) {
            if (cave == null || hang == null) {
                throw new JsonParseException("un dangler necesita cave y hang");
            }
            if (anatomy.dangle() == null) {
                throw new JsonParseException("la anatomia " + anatomyName + " no sabe colgar de un hilo");
            }
        } else if (hang != null) {
            throw new JsonParseException("hang solo sirve con behavior dangler");
        } else if (cave != null && behavior != Behavior.HOPPER) {
            throw new JsonParseException("cave solo sirve con behavior dangler o hopper");
        } else if (cave != null && cave.hangWeight() > 0f) {
            throw new JsonParseException("cave.hang_weight tiene que ser 0 en una saltadora (no cuelga de un hilo)");
        }
        SpeciesDef.Ambush ambush = root.has("ambush") ? parseAmbush(GsonHelper.getAsJsonObject(root, "ambush")) : null;
        if ((behavior == Behavior.AMBUSHER) != (ambush != null)) {
            throw new JsonParseException("ambush es obligatorio con behavior ambusher y solo sirve con ese");
        }
        SpeciesDef.Flyer flyer = root.has("flyer") ? parseFlyer(GsonHelper.getAsJsonObject(root, "flyer")) : null;
        if ((behavior == Behavior.FLYER) != (flyer != null)) {
            throw new JsonParseException("flyer es obligatorio con behavior flyer y solo sirve con ese");
        }
        SpeciesDef.Hopper hopper = root.has("hopper") ? parseHopper(GsonHelper.getAsJsonObject(root, "hopper")) : null;
        if ((behavior == Behavior.HOPPER) != (hopper != null)) {
            throw new JsonParseException("hopper es obligatorio con behavior hopper y solo sirve con ese");
        }

        List<VarietyDef> varieties = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(root, "varieties")) {
            varieties.add(parseVariety(GsonHelper.convertToJsonObject(element, "variety")));
        }
        if (varieties.isEmpty()) {
            throw new JsonParseException("la especie necesita al menos una variedad");
        }
        boolean moth = behavior == Behavior.MOTH;
        boolean bee = behavior == Behavior.BUMBLEBEE;
        boolean damsel = behavior == Behavior.DAMSELFLY;
        boolean odonate = behavior == Behavior.DRAGONFLY || damsel;
        boolean firefly = behavior == Behavior.FIREFLY;
        SpeciesDef.Butterfly butterfly = root.has("butterfly")
                ? parseButterfly(GsonHelper.getAsJsonObject(root, "butterfly"), varieties, moth, moth || bee || odonate) : null;
        if ((behavior == Behavior.BUTTERFLY || moth || bee || odonate) != (butterfly != null)) {
            throw new JsonParseException("butterfly es obligatorio con behavior butterfly, moth, bumblebee, dragonfly o damselfly y solo sirve con esos");
        }
        SpeciesDef.Dragonfly dragonflyDef = root.has("dragonfly")
                ? parseDragonfly(GsonHelper.getAsJsonObject(root, "dragonfly")) : null;
        if ((behavior == Behavior.DRAGONFLY) != (dragonflyDef != null)) {
            throw new JsonParseException("dragonfly es obligatorio con behavior dragonfly y solo sirve con ese");
        }
        SpeciesDef.Damselfly damselflyDef = root.has("damselfly")
                ? parseDamselfly(GsonHelper.getAsJsonObject(root, "damselfly"), varieties) : null;
        if (damsel != (damselflyDef != null)) {
            throw new JsonParseException("damselfly es obligatorio con behavior damselfly y solo sirve con ese");
        }
        SpeciesDef.Moth mothDef = root.has("moth") ? parseMoth(GsonHelper.getAsJsonObject(root, "moth"), varieties) : null;
        if (moth != (mothDef != null)) {
            throw new JsonParseException("moth es obligatorio con behavior moth y solo sirve con ese");
        }
        SpeciesDef.Bumblebee beeDef = root.has("bumblebee")
                ? parseBumblebee(GsonHelper.getAsJsonObject(root, "bumblebee")) : null;
        if (bee != (beeDef != null)) {
            throw new JsonParseException("bumblebee es obligatorio con behavior bumblebee y solo sirve con ese");
        }
        SpeciesDef.Firefly fireflyDef = root.has("firefly")
                ? parseFirefly(GsonHelper.getAsJsonObject(root, "firefly"), varieties) : null;
        if (firefly != (fireflyDef != null)) {
            throw new JsonParseException("firefly es obligatorio con behavior firefly y solo sirve con ese");
        }

        return new SpeciesDef(
                id,
                behavior,
                anatomy,
                bodyLength,
                Matchers.biomes(strings(root, "biomes")),
                Matchers.blocks(strings(root, "grounds")),
                spawn,
                activity,
                pace,
                climb,
                altitude,
                cave,
                hang,
                ambush,
                flyer,
                hopper,
                butterfly,
                mothDef,
                beeDef,
                dragonflyDef,
                damselflyDef,
                fireflyDef,
                root.has("prey") && GsonHelper.getAsBoolean(root, "prey"),
                List.copyOf(varieties));
    }

    private static SpeciesDef.Activity parseActivity(JsonObject json) {
        return new SpeciesDef.Activity(
                GsonHelper.getAsFloat(json, "dawn"),
                GsonHelper.getAsFloat(json, "day"),
                GsonHelper.getAsFloat(json, "dusk"),
                GsonHelper.getAsFloat(json, "night"),
                GsonHelper.getAsFloat(json, "rain"));
    }

    private static SpeciesDef.Moth parseMoth(JsonObject json, List<VarietyDef> varieties) {
        JsonObject l = GsonHelper.getAsJsonObject(json, "light");
        int checkTicks = GsonHelper.getAsInt(l, "check_ticks");
        int probe = GsonHelper.getAsInt(l, "probe_distance");
        int minLevel = GsonHelper.getAsInt(l, "min_level");
        int orbitLevel = GsonHelper.getAsInt(l, "orbit_level");
        if (checkTicks < 1 || probe < 1 || minLevel < 0 || orbitLevel <= minLevel || orbitLevel > 15) {
            throw new JsonParseException("light: check_ticks y probe_distance desde 1, 0 <= min_level < orbit_level <= 15");
        }
        SpeciesDef.MothLight light = new SpeciesDef.MothLight(checkTicks, probe, minLevel, orbitLevel, fraction(l, "attract"),
                fraction(l, "attract_no_diet"), positive(l, "range"));

        JsonObject o = GsonHelper.getAsJsonObject(json, "orbit");
        float[] angle = floatPair(o, "angle");
        float[] radius = floatPair(o, "radius");
        int[] ticks = intPair(o, "ticks");
        int[] cooldown = intPair(o, "cooldown_ticks");
        int[] rest = intPair(o, "rest_ticks");
        int tighten = GsonHelper.getAsInt(o, "tighten_ticks");
        int maxPerSource = GsonHelper.getAsInt(o, "max_per_source");
        if (tighten < 1 || maxPerSource < 1) {
            throw new JsonParseException("orbit: tighten_ticks y max_per_source desde 1");
        }
        // angle va [final, inicial]: el angulo con la fuente se cierra de 90 a 60 grados.
        SpeciesDef.MothOrbit orbit = new SpeciesDef.MothOrbit(angle[1], angle[0], tighten, radius[0], radius[1],
                GsonHelper.getAsFloat(o, "below"), ticks[0], ticks[1], cooldown[0], cooldown[1], maxPerSource,
                positive(o, "source_radius"), fraction(o, "rest_chance"), rest[0], rest[1], positive(o, "panic_factor"),
                positive(o, "alert_factor"));

        JsonObject f = GsonHelper.getAsJsonObject(json, "flash");
        int[] flashTicks = intPair(f, "ticks");
        SpeciesDef.Flash flash = new SpeciesDef.Flash(flashTicks[0], flashTicks[1], GsonHelper.getAsFloat(f, "fore_up"),
                GsonHelper.getAsFloat(f, "fore_back"));

        JsonObject v = GsonHelper.getAsJsonObject(json, "varieties");
        Map<String, SpeciesDef.MothVariety> table = new LinkedHashMap<>();
        for (VarietyDef variety : varieties) {
            if (!v.has(variety.id())) {
                throw new JsonParseException("moth.varieties no tiene la variedad " + variety.id());
            }
            JsonObject row = GsonHelper.getAsJsonObject(v, variety.id());
            String pose = GsonHelper.getAsString(row, "rest_pose");
            if (!pose.equals("roof") && !pose.equals("flat")) {
                throw new JsonParseException("rest_pose espera roof o flat: " + pose);
            }
            String diet = GsonHelper.getAsString(row, "diet");
            if (!diet.equals("flowers") && !diet.equals("none")) {
                throw new JsonParseException("diet de polilla espera flowers o none: " + diet);
            }
            float proboscis = GsonHelper.getAsFloat(row, "proboscis");
            if (proboscis < 0f) {
                throw new JsonParseException("proboscis no puede ser negativa");
            }
            table.put(variety.id(), new SpeciesDef.MothVariety(pose.equals("flat"), positive(row, "body_girth"),
                    diet.equals("flowers"), GsonHelper.getAsBoolean(row, "hover", false), proboscis,
                    GsonHelper.getAsBoolean(row, "flash", false)));
        }
        if (table.size() != v.size()) {
            throw new JsonParseException("moth.varieties tiene variedades que no estan en varieties");
        }
        return new SpeciesDef.Moth(light, orbit, flash, Map.copyOf(table));
    }

    private static SpeciesDef.Bumblebee parseBumblebee(JsonObject json) {
        JsonObject f = GsonHelper.getAsJsonObject(json, "flight");
        int[] hover = intPair(f, "hover_ticks");
        int dipTicks = GsonHelper.getAsInt(f, "dip_ticks");
        if (dipTicks < 1) {
            throw new JsonParseException("bumblebee.flight: dip_ticks desde 1");
        }
        SpeciesDef.BeeFlight flight = new SpeciesDef.BeeFlight(fraction(f, "accel"), fraction(f, "brake"),
                GsonHelper.getAsFloat(f, "arc"), hover[0], hover[1], GsonHelper.getAsFloat(f, "takeoff_dip"), dipTicks,
                positive(f, "home_speed"), positive(f, "home_far"), positive(f, "home_hidden"));

        JsonObject w = GsonHelper.getAsJsonObject(json, "flowers");
        List<String> favored = strings(w, "favored");
        int[] streak = intPair(w, "streak");
        float[] load = floatPair(w, "load");
        int claimTicks = GsonHelper.getAsInt(w, "claim_ticks");
        if (streak[0] < 1 || claimTicks < 0 || load[0] <= 0f) {
            throw new JsonParseException("bumblebee.flowers: streak desde 1, claim_ticks desde 0, load mayor que 0");
        }
        SpeciesDef.BeeFlowers flowers = new SpeciesDef.BeeFlowers(positive(w, "constancy"), positive(w, "favored_factor"),
                favored.isEmpty() ? state -> false : Matchers.blocks(favored), streak[0], streak[1], claimTicks, load[0], load[1]);

        JsonObject b = GsonHelper.getAsJsonObject(json, "buzz");
        int[] bursts = intPair(b, "bursts");
        int[] burstTicks = intPair(b, "ticks");
        SpeciesDef.Buzz buzz = new SpeciesDef.Buzz(bursts[0], bursts[1], burstTicks[0], burstTicks[1], fraction(b, "chance"));

        SpeciesDef.Threat threat = new SpeciesDef.Threat(positive(json, "threat_radius"), positive(json, "threat_crouch_radius"),
                GsonHelper.getAsInt(json, "threat_ticks"));

        JsonObject p = GsonHelper.getAsJsonObject(json, "pollen_colors");
        Map<net.minecraft.world.level.block.Block, Integer> pollen = new java.util.HashMap<>();
        int pollenDefault = 0xE0A21B;
        for (Map.Entry<String, JsonElement> entry : p.entrySet()) {
            int rgb = hexColor(GsonHelper.convertToString(entry.getValue(), entry.getKey()));
            if (entry.getKey().equals("default")) {
                pollenDefault = rgb;
                continue;
            }
            ResourceLocation blockId = ResourceLocation.tryParse(entry.getKey());
            if (blockId == null || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(blockId)) {
                throw new JsonParseException("pollen_colors: bloque desconocido " + entry.getKey());
            }
            pollen.put(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(blockId), rgb);
        }
        return new SpeciesDef.Bumblebee(flight, flowers, buzz, threat, Map.copyOf(pollen), pollenDefault);
    }

    private static SpeciesDef.Dragonfly parseDragonfly(JsonObject json) {
        JsonObject f = GsonHelper.getAsJsonObject(json, "flight");
        float[] waterAltitude = floatPair(f, "water_altitude");
        SpeciesDef.DragonFlight flight = new SpeciesDef.DragonFlight(fraction(f, "accel"), fraction(f, "brake"),
                positive(f, "turn_patrol"), positive(f, "turn_fast"), positive(f, "patrol_speed"), positive(f, "flee_speed"),
                waterAltitude[0], waterAltitude[1], positive(f, "hidden_distance"));

        JsonObject t = GsonHelper.getAsJsonObject(json, "territory");
        float[] radius = floatPair(t, "radius");
        float[] reach = floatPair(t, "patrol_reach");
        int[] endHover = intPair(t, "end_hover_ticks");
        int[] patrol = intPair(t, "patrol_ticks");
        int[] chase = intPair(t, "chase_ticks");
        int maxChases = GsonHelper.getAsInt(t, "max_chases");
        if (radius[0] <= 0f || reach[0] <= 0f || patrol[0] < 1 || chase[0] < 1 || maxChases < 0) {
            throw new JsonParseException("dragonfly.territory: radius y patrol_reach mayores que 0, patrol_ticks y chase_ticks desde 1");
        }
        SpeciesDef.Territory territory = new SpeciesDef.Territory(radius[0], radius[1], fraction(t, "male_share"), reach[0], reach[1],
                endHover[0], endHover[1], patrol[0], patrol[1], positive(t, "chase_speed"), chase[0], chase[1], maxChases);

        JsonObject h = GsonHelper.getAsJsonObject(json, "hunt");
        float[] sally = floatPair(h, "sally_range");
        int[] perch = intPair(h, "perch_ticks");
        int[] preyEvery = intPair(h, "prey_every_ticks");
        int[] settle = intPair(h, "settle_ticks");
        float[] preyHeight = floatPair(h, "prey_height");
        if (sally[0] <= 0f || perch[0] < 1 || preyEvery[0] < 1) {
            throw new JsonParseException("dragonfly.hunt: sally_range mayor que 0, perch_ticks y prey_every_ticks desde 1");
        }
        SpeciesDef.Hunt hunt = new SpeciesDef.Hunt(sally[0], sally[1], positive(h, "sally_speed"), perch[0], perch[1], preyEvery[0],
                preyEvery[1], fraction(h, "success"), GsonHelper.getAsInt(h, "pause_ticks"), settle[0], settle[1],
                positive(h, "prey_drift"), preyHeight[0], preyHeight[1]);

        JsonObject o = GsonHelper.getAsJsonObject(json, "oviposit");
        int[] dip = intPair(o, "dip_interval");
        int[] duration = intPair(o, "duration");
        if (dip[0] < 1 || duration[0] < 1) {
            throw new JsonParseException("dragonfly.oviposit: dip_interval y duration desde 1");
        }
        SpeciesDef.Oviposit oviposit = new SpeciesDef.Oviposit(fraction(o, "chance"), positive(o, "search_radius"),
                positive(o, "territory_bias"), positive(o, "height"), dip[0], dip[1], duration[0], duration[1]);

        JsonObject g = GsonHelper.getAsJsonObject(json, "guard");
        SpeciesDef.Guard guard = new SpeciesDef.Guard(positive(g, "radius"), positive(g, "distance"), positive(g, "height"));

        JsonObject w = GsonHelper.getAsJsonObject(json, "water");
        int maxDistance = GsonHelper.getAsInt(w, "max_distance");
        if (maxDistance < 1) {
            throw new JsonParseException("dragonfly.water: max_distance desde 1");
        }
        List<String> excluded = strings(w, "excluded_biome_tags");
        SpeciesDef.Water water = new SpeciesDef.Water(maxDistance, excluded.isEmpty() ? biome -> false : Matchers.biomes(excluded));

        List<String> perches = strings(json, "perches");
        if (perches.isEmpty()) {
            // Una lista vacia de Matchers es "todo vale": se posaria en el aire.
            throw new JsonParseException("dragonfly.perches no puede estar vacia");
        }
        return new SpeciesDef.Dragonfly(flight, territory, hunt, oviposit, guard, water, Matchers.blocks(perches));
    }

    /** Damisela: reusa Hunt y Water de la libelula (mismos nombres de campos y reglas). */
    private static SpeciesDef.Damselfly parseDamselfly(JsonObject json, List<VarietyDef> varieties) {
        JsonObject f = GsonHelper.getAsJsonObject(json, "flight");
        float[] flutter = floatPair(f, "flutter_range");
        if (flutter[0] <= 0f) {
            throw new JsonParseException("damselfly.flight: flutter_range mayor que 0");
        }
        SpeciesDef.DamselFlight flight = new SpeciesDef.DamselFlight(fraction(f, "accel"), fraction(f, "brake"),
                positive(f, "turn_max"), positive(f, "flutter_speed"), positive(f, "flee_speed"), flutter[0], flutter[1],
                GsonHelper.getAsFloat(f, "bob"), positive(f, "hidden_distance"));

        JsonObject t = GsonHelper.getAsJsonObject(json, "territory");
        float maleShare = fraction(t, "male_share");
        float perchHeight = positive(t, "perch_height");

        JsonObject h = GsonHelper.getAsJsonObject(json, "hunt");
        float[] sally = floatPair(h, "sally_range");
        int[] perch = intPair(h, "perch_ticks");
        int[] preyEvery = intPair(h, "prey_every_ticks");
        int[] settle = intPair(h, "settle_ticks");
        float[] preyHeight = floatPair(h, "prey_height");
        if (sally[0] <= 0f || perch[0] < 1 || preyEvery[0] < 1) {
            throw new JsonParseException("damselfly.hunt: sally_range mayor que 0, perch_ticks y prey_every_ticks desde 1");
        }
        SpeciesDef.Hunt hunt = new SpeciesDef.Hunt(sally[0], sally[1], positive(h, "sally_speed"), perch[0], perch[1], preyEvery[0],
                preyEvery[1], fraction(h, "success"), GsonHelper.getAsInt(h, "pause_ticks"), settle[0], settle[1],
                positive(h, "prey_drift"), preyHeight[0], preyHeight[1]);

        JsonObject d = GsonHelper.getAsJsonObject(json, "display");
        int[] displayTicks = intPair(d, "ticks");
        if (displayTicks[0] < 1) {
            throw new JsonParseException("damselfly.display: ticks desde 1");
        }
        SpeciesDef.Display display = new SpeciesDef.Display(positive(d, "radius"), displayTicks[0], displayTicks[1],
                positive(d, "abdomen_swing"));

        JsonObject o = GsonHelper.getAsJsonObject(json, "oviposit");
        int[] duration = intPair(o, "duration");
        int rippleEvery = GsonHelper.getAsInt(o, "ripple_every");
        List<String> plants = strings(o, "plants");
        if (duration[0] < 1 || rippleEvery < 1 || plants.isEmpty()) {
            throw new JsonParseException("damselfly.oviposit: duration y ripple_every desde 1, plants no vacia");
        }
        SpeciesDef.DamselOviposit oviposit = new SpeciesDef.DamselOviposit(fraction(o, "chance"), positive(o, "search_radius"),
                positive(o, "male_radius"), duration[0], duration[1], rippleEvery, Matchers.blocks(plants));

        JsonObject g = GsonHelper.getAsJsonObject(json, "guard");

        JsonObject r = GsonHelper.getAsJsonObject(json, "rest_fold");
        int[] open = intPair(r, "open_ticks");
        java.util.Set<String> openVarieties = new java.util.HashSet<>(strings(r, "open_varieties"));
        for (String id : openVarieties) {
            if (varieties.stream().noneMatch(v -> v.id().equals(id))) {
                throw new JsonParseException("damselfly.rest_fold.open_varieties: variedad desconocida " + id);
            }
        }
        SpeciesDef.RestFold restFold = new SpeciesDef.RestFold(GsonHelper.getAsFloat(r, "lift"), GsonHelper.getAsFloat(r, "sweep"),
                java.util.Set.copyOf(openVarieties), fraction(r, "open_chance"), open[0], open[1]);

        JsonObject w = GsonHelper.getAsJsonObject(json, "water");
        int maxDistance = GsonHelper.getAsInt(w, "max_distance");
        if (maxDistance < 1) {
            throw new JsonParseException("damselfly.water: max_distance desde 1");
        }
        List<String> excluded = strings(w, "excluded_biome_tags");
        SpeciesDef.Water water = new SpeciesDef.Water(maxDistance, excluded.isEmpty() ? biome -> false : Matchers.biomes(excluded));

        List<String> perches = strings(json, "perches");
        if (perches.isEmpty()) {
            throw new JsonParseException("damselfly.perches no puede estar vacia");
        }
        return new SpeciesDef.Damselfly(flight, maleShare, perchHeight, hunt, display, oviposit, positive(g, "radius"),
                positive(g, "distance"), restFold, water, Matchers.blocks(perches));
    }

    private static int hexColor(String hex) {
        if (!hex.matches("#[0-9a-fA-F]{6}")) {
            throw new JsonParseException("color invalido (se espera #RRGGBB): " + hex);
        }
        return Integer.parseInt(hex.substring(1), 16);
    }

    /**
     * moth: la polilla define su dieta en su bloque, asi que en la tabla diet y min_temperature son opcionales. noWarmth: polilla y
     * abejorro reusan este bloque sin warmth ni courtship.
     */
    private static SpeciesDef.Butterfly parseButterfly(JsonObject json, List<VarietyDef> varieties, boolean moth, boolean noWarmth) {
        JsonObject f = GsonHelper.getAsJsonObject(json, "flight");
        int[] zigzagTicks = intPair(f, "zigzag_ticks");
        float[] collisionTurn = floatPair(f, "collision_turn");
        int[] fleeTicks = intPair(f, "flee_ticks");
        SpeciesDef.ButterflyFlight flight = new SpeciesDef.ButterflyFlight(
                positive(f, "turn_max"), fraction(f, "speed_smoothing"), zigzagTicks[0], zigzagTicks[1],
                positive(f, "zigzag"), fraction(f, "pulse"), collisionTurn[0], collisionTurn[1],
                positive(f, "flee_speed_factor"), positive(f, "flee_zigzag"), fleeTicks[0], fleeTicks[1]);

        JsonObject w = GsonHelper.getAsJsonObject(json, "wings");
        float up = GsonHelper.getAsFloat(w, "up");
        float down = GsonHelper.getAsFloat(w, "down");
        if (up <= down) {
            throw new JsonParseException("wings: up tiene que superar a down");
        }
        SpeciesDef.ButterflyWings wings = new SpeciesDef.ButterflyWings(up, down, fraction(w, "downstroke"),
                GsonHelper.getAsFloat(w, "glide"), GsonHelper.getAsFloat(w, "rest"), GsonHelper.getAsFloat(w, "bask"),
                fraction(w, "outer_lag"), fraction(w, "hind_lag"), fraction(w, "amplitude_jitter"),
                GsonHelper.getAsFloat(w, "asymmetry"), GsonHelper.getAsFloat(w, "sweep"), fraction(w, "freq_smoothing"),
                positive(w, "feed_freq"), positive(w, "feed_amplitude"));

        JsonObject d = GsonHelper.getAsJsonObject(json, "diet");
        List<String> flowers = strings(d, "flowers");
        List<String> fruit = strings(d, "fruit");
        if (flowers.isEmpty() || fruit.isEmpty()) {
            // Una lista vacia de Matchers es "todo vale": la mariposa comeria piedra.
            throw new JsonParseException("diet: flowers y fruit no pueden estar vacias");
        }
        List<String> fruitRoost = strings(d, "fruit_roost");
        int[] feed = intPair(d, "feed_ticks");
        int[] fruitFeed = intPair(d, "fruit_feed_ticks");
        int samples = GsonHelper.getAsInt(d, "samples");
        int memory = GsonHelper.getAsInt(d, "memory");
        if (samples < 1 || memory < 0) {
            throw new JsonParseException("diet: samples desde 1 y memory desde 0");
        }
        SpeciesDef.Diet diet = new SpeciesDef.Diet(Matchers.blocks(flowers), Matchers.blocks(fruit),
                fruitRoost.isEmpty() ? state -> false : Matchers.blocks(fruitRoost),
                samples, positive(d, "radius"), memory, feed[0], feed[1], fruitFeed[0], fruitFeed[1]);

        if (noWarmth) {
            if (json.has("warmth") || json.has("courtship")) {
                throw new JsonParseException("polilla, abejorro y libelula no llevan warmth ni courtship");
            }
            return new SpeciesDef.Butterfly(flight, wings, diet, null, null, positive(json, "alert_run_radius"),
                    Map.copyOf(varietyTable(json, varieties, moth)));
        }
        JsonObject h = GsonHelper.getAsJsonObject(json, "warmth");
        float[] spawnWarmth = floatPair(h, "spawn");
        int skyLight = GsonHelper.getAsInt(h, "sky_light");
        if (spawnWarmth[1] > 1f || skyLight < 0 || skyLight > 15) {
            throw new JsonParseException("warmth: spawn hasta 1 y sky_light de 0 a 15");
        }
        SpeciesDef.Warmth warmth = new SpeciesDef.Warmth(positive(h, "sun_gain"), positive(h, "shade_loss"),
                positive(h, "cold_factor"), fraction(h, "fly_min"), spawnWarmth[0], spawnWarmth[1], skyLight);

        JsonObject c = GsonHelper.getAsJsonObject(json, "courtship");
        float[] rise = floatPair(c, "rise");
        int[] courtTicks = intPair(c, "ticks");
        int checkTicks = GsonHelper.getAsInt(c, "check_ticks");
        int maxPairs = GsonHelper.getAsInt(c, "max_pairs");
        if (checkTicks < 1 || maxPairs < 0) {
            throw new JsonParseException("courtship: check_ticks desde 1 y max_pairs desde 0");
        }
        SpeciesDef.Courtship courtship = new SpeciesDef.Courtship(checkTicks, fraction(c, "chance"),
                positive(c, "partner_radius"), positive(c, "helix_radius"), positive(c, "spin"), rise[0], rise[1],
                courtTicks[0], courtTicks[1], fraction(c, "min_warmth"), maxPairs, positive(c, "freq_factor"),
                positive(c, "join_radius"));

        return new SpeciesDef.Butterfly(flight, wings, diet, warmth, courtship, positive(json, "alert_run_radius"),
                Map.copyOf(varietyTable(json, varieties, false)));
    }

    private static Map<String, SpeciesDef.ButterflyVariety> varietyTable(JsonObject json, List<VarietyDef> varieties, boolean moth) {
        JsonObject v = GsonHelper.getAsJsonObject(json, "varieties");
        Map<String, SpeciesDef.ButterflyVariety> table = new LinkedHashMap<>();
        for (VarietyDef variety : varieties) {
            if (!v.has(variety.id())) {
                throw new JsonParseException("butterfly.varieties no tiene la variedad " + variety.id());
            }
            JsonObject row = GsonHelper.getAsJsonObject(v, variety.id());
            float[] altitude = floatPair(row, "altitude");
            float[] flap = floatPair(row, "flap_hz");
            // La polilla define su dieta en moth.varieties: aca come flores (o nada) y no mira la temperatura.
            String dietName = moth ? GsonHelper.getAsString(row, "diet", "flowers") : GsonHelper.getAsString(row, "diet");
            if (!dietName.equals("flowers") && !dietName.equals("fruit")) {
                throw new JsonParseException("diet de variedad espera flowers o fruit: " + dietName);
            }
            float span = positive(row, "span");
            if (span <= 0.2f) {
                // El largo del ala sale de (span - 0.2) / 2: con menos no queda ala.
                throw new JsonParseException("span tiene que superar 0.2");
            }
            table.put(variety.id(), new SpeciesDef.ButterflyVariety(span, positive(row, "cruise"), altitude[0], altitude[1],
                    flap[0], flap[1], fraction(row, "glide"), dietName.equals("fruit"),
                    moth ? GsonHelper.getAsFloat(row, "min_temperature", NO_MIN_TEMPERATURE)
                            : GsonHelper.getAsFloat(row, "min_temperature")));
        }
        if (table.size() != v.size()) {
            throw new JsonParseException("butterfly.varieties tiene variedades que no estan en varieties");
        }
        return table;
    }

    private static SpeciesDef.Firefly parseFirefly(JsonObject json, List<VarietyDef> varieties) {
        JsonObject f = GsonHelper.getAsJsonObject(json, "flight");
        SpeciesDef.FireflyFlight flight = new SpeciesDef.FireflyFlight(fraction(f, "accel"), fraction(f, "brake"),
                positive(f, "turn_max"), positive(f, "hidden_distance"));
        int avoidFrom = GsonHelper.getAsInt(json, "light_avoid_from");
        int dimTo = GsonHelper.getAsInt(json, "light_dim_to");
        int checkTicks = GsonHelper.getAsInt(json, "light_check_ticks");
        if (avoidFrom < 0 || dimTo <= avoidFrom || dimTo > 15 || checkTicks < 1) {
            throw new JsonParseException("firefly: 0 <= light_avoid_from < light_dim_to <= 15, light_check_ticks desde 1");
        }
        JsonObject e = GsonHelper.getAsJsonObject(json, "envelope");
        int[] rise = intPair(e, "rise_ms");
        int[] fall = intPair(e, "fall_ms");
        SpeciesDef.Envelope envelope = new SpeciesDef.Envelope(rise[0], rise[1], fall[0], fall[1], fraction(e, "jitter"));
        JsonObject j = GsonHelper.getAsJsonObject(json, "j_arc");
        SpeciesDef.JArc jArc = new SpeciesDef.JArc(positive(j, "down"), GsonHelper.getAsInt(j, "down_ticks"), positive(j, "up"),
                GsonHelper.getAsInt(j, "up_ticks"));
        JsonObject d = GsonHelper.getAsJsonObject(json, "drop");
        int[] still = intPair(d, "still_ticks");
        int fade = GsonHelper.getAsInt(d, "fade_ticks");
        if (fade < 1 || jArc.downTicks() < 1 || jArc.upTicks() < 1) {
            throw new JsonParseException("firefly: drop.fade_ticks y j_arc.*_ticks desde 1");
        }
        SpeciesDef.Drop drop = new SpeciesDef.Drop(fade, positive(d, "gravity"), still[0], still[1]);
        JsonObject g = GsonHelper.getAsJsonObject(json, "dialogue");
        int[] delay = intPair(g, "delay_ms");
        float[] land = floatPair(g, "land_distance");
        int[] stay = intPair(g, "stay_ticks");
        SpeciesDef.Dialogue dialogue = new SpeciesDef.Dialogue(positive(g, "radius"), fraction(g, "answer_chance"), delay[0],
                delay[1], GsonHelper.getAsInt(g, "refractory_ticks"), GsonHelper.getAsInt(g, "cluster_cap"), land[0], land[1],
                stay[0], stay[1], GsonHelper.getAsInt(g, "female_rest_ticks"));
        JsonObject s = GsonHelper.getAsJsonObject(json, "sync");
        float[] period = floatPair(s, "period_s");
        SpeciesDef.Sync sync = new SpeciesDef.Sync(positive(s, "cell"), positive(s, "coupling"), period[0], period[1],
                fraction(s, "period_jitter"), fraction(s, "skip_chance"));
        JsonObject h = GsonHelper.getAsJsonObject(json, "habitat");
        List<String> plants = strings(h, "plants");
        if (plants.isEmpty()) {
            throw new JsonParseException("firefly.habitat: plants no vacia");
        }
        java.util.Set<String> waterVarieties = java.util.Set.copyOf(strings(h, "water_varieties"));
        SpeciesDef.Habitat habitat = new SpeciesDef.Habitat(Matchers.blocks(plants), GsonHelper.getAsInt(h, "plant_radius"),
                positive(h, "plant_factor"), GsonHelper.getAsInt(h, "water_radius"), positive(h, "water_factor"), waterVarieties);
        List<String> perches = strings(json, "perches");
        if (perches.isEmpty()) {
            throw new JsonParseException("firefly: perches no vacia");
        }

        JsonObject table = GsonHelper.getAsJsonObject(json, "varieties");
        Map<String, SpeciesDef.FireflyVariety> out = new LinkedHashMap<>();
        for (VarietyDef v : varieties) {
            if (!table.has(v.id())) {
                throw new JsonParseException("firefly.varieties: falta la variedad " + v.id());
            }
            out.put(v.id(), parseFireflyVariety(GsonHelper.getAsJsonObject(table, v.id()), v.id()));
        }
        for (String id : waterVarieties) {
            if (!out.containsKey(id)) {
                throw new JsonParseException("firefly.habitat.water_varieties: variedad desconocida " + id);
            }
        }
        return new SpeciesDef.Firefly(flight, fraction(json, "female_share"), avoidFrom, dimTo, checkTicks,
                fraction(json, "swarm_pull"), positive(json, "swarm_max"), envelope, jArc, drop,
                fraction(json, "dawn_activity"), dialogue, sync, habitat, Matchers.blocks(perches), Map.copyOf(out));
    }

    private static SpeciesDef.FireflyVariety parseFireflyVariety(JsonObject v, String id) {
        String hex = GsonHelper.getAsString(GsonHelper.getAsJsonObject(v, "light"), "color");
        if (!hex.matches("#[0-9a-fA-F]{6}")) {
            throw new JsonParseException("firefly." + id + ".light.color invalido: " + hex);
        }
        int rgb = Integer.parseInt(hex.substring(1), 16);
        JsonObject p = GsonHelper.getAsJsonObject(v, "pattern");
        String type = GsonHelper.getAsString(p, "type");
        SpeciesDef.PatternKind kind = switch (type) {
            case "single" -> SpeciesDef.PatternKind.SINGLE;
            case "burst" -> SpeciesDef.PatternKind.BURST;
            case "glow" -> SpeciesDef.PatternKind.GLOW;
            default -> throw new JsonParseException("firefly." + id + ".pattern.type espera single, burst o glow: " + type);
        };
        int[] flash = intPair(p, "flash_ms");
        int[] dark = intPair(p, "dark_ms");
        int[] count = kind == SpeciesDef.PatternKind.BURST ? intPair(p, "count") : new int[] {1, 1};
        int spacing = kind == SpeciesDef.PatternKind.BURST ? GsonHelper.getAsInt(p, "spacing_ms") : 0;
        if (kind == SpeciesDef.PatternKind.BURST && spacing <= flash[1]) {
            throw new JsonParseException("firefly." + id + ".pattern: spacing_ms mayor que flash_ms");
        }
        int[] rise = p.has("rise_ms") ? intPair(p, "rise_ms") : new int[] {0, 0};
        int[] fall = p.has("fall_ms") ? intPair(p, "fall_ms") : new int[] {0, 0};
        float pulse = kind == SpeciesDef.PatternKind.GLOW ? fraction(p, "pulse") : 0f;
        SpeciesDef.Pattern pattern = new SpeciesDef.Pattern(kind, flash[0], flash[1], count[0], count[1], spacing, dark[0], dark[1],
                pulse, rise[0], rise[1], fall[0], fall[1]);
        float[] altitude = floatPair(v, "altitude");
        int localCap = GsonHelper.getAsInt(v, "local_cap");
        if (localCap < 1) {
            throw new JsonParseException("firefly." + id + ".local_cap desde 1");
        }
        boolean sync = GsonHelper.getAsBoolean(v, "sync", false);
        if (sync && kind != SpeciesDef.PatternKind.BURST) {
            throw new JsonParseException("firefly." + id + ": sync solo con pattern burst");
        }
        return new SpeciesDef.FireflyVariety(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, pattern,
                positive(v, "cruise"), altitude[0], altitude[1], localCap, GsonHelper.getAsFloat(v, "min_temperature"),
                GsonHelper.getAsBoolean(v, "females"), GsonHelper.getAsBoolean(v, "j_arc", false), sync);
    }

    private static float positive(JsonObject json, String key) {
        float value = GsonHelper.getAsFloat(json, key);
        if (value <= 0f) {
            throw new JsonParseException(key + " tiene que ser mayor que 0");
        }
        return value;
    }

    private static float fraction(JsonObject json, String key) {
        float value = GsonHelper.getAsFloat(json, key);
        if (value < 0f || value > 1f) {
            throw new JsonParseException(key + " va de 0 a 1");
        }
        return value;
    }

    private static SpeciesDef.Ambush parseAmbush(JsonObject json) {
        float buriedChance = GsonHelper.getAsFloat(json, "buried_chance");
        float detectRadius = GsonHelper.getAsFloat(json, "detect_radius");
        int minColumn = GsonHelper.getAsInt(json, "min_column");
        int waterRadius = GsonHelper.getAsInt(json, "water_radius");
        int waterHeight = GsonHelper.getAsInt(json, "water_height");
        float[] patience = floatPair(json, "patience");
        boolean valid = buriedChance >= 0f && buriedChance <= 1f && detectRadius > 0f && minColumn >= 1
                && waterRadius >= 0 && waterHeight >= 0;
        if (!valid) {
            throw new JsonParseException("ambush invalido: buried_chance de 0 a 1, detect_radius > 0, min_column >= 1, "
                    + "water_radius y water_height >= 0");
        }
        if (patience[0] <= 0f || patience[1] < patience[0]) {
            throw new JsonParseException("ambush invalido: patience espera [minimo, maximo] con minimo > 0");
        }
        return new SpeciesDef.Ambush(buriedChance, detectRadius, minColumn, waterRadius, waterHeight,
                patience[0], patience[1]);
    }

    private static SpeciesDef.Altitude parseAltitude(JsonObject json) {
        int minY = GsonHelper.getAsInt(json, "min_y");
        int maxY = GsonHelper.getAsInt(json, "max_y");
        int fade = GsonHelper.getAsInt(json, "fade");
        if (maxY <= minY || fade < 0) {
            throw new JsonParseException("altitude invalida: max_y tiene que superar a min_y y fade no puede ser negativo");
        }
        return new SpeciesDef.Altitude(minY, maxY, fade);
    }

    private static SpeciesDef.Cave parseCave(JsonObject json) {
        int minDepth = GsonHelper.getAsInt(json, "min_depth");
        int maxBlockLight = GsonHelper.getAsInt(json, "max_block_light");
        int ceilingScan = GsonHelper.getAsInt(json, "ceiling_scan");
        float hangWeight = GsonHelper.getAsFloat(json, "hang_weight");
        float perchWeight = GsonHelper.getAsFloat(json, "perch_weight");
        float groundWeight = GsonHelper.getAsFloat(json, "ground_weight");
        if (minDepth < 0 || maxBlockLight < 0 || maxBlockLight > 15 || ceilingScan < 4) {
            throw new JsonParseException("cave invalida: min_depth >= 0, max_block_light de 0 a 15, ceiling_scan >= 4");
        }
        if (hangWeight < 0f || perchWeight < 0f || groundWeight < 0f
                || hangWeight + perchWeight + groundWeight <= 0f) {
            throw new JsonParseException("cave invalida: los pesos de aparicion no pueden ser negativos ni sumar 0");
        }
        return new SpeciesDef.Cave(minDepth, maxBlockLight, ceilingScan, hangWeight, perchWeight, groundWeight);
    }

    private static SpeciesDef.Hang parseHang(JsonObject json) {
        float minDrop = GsonHelper.getAsFloat(json, "min_drop");
        float maxDrop = GsonHelper.getAsFloat(json, "max_drop");
        if (minDrop <= 0f || maxDrop < minDrop) {
            throw new JsonParseException("hang invalido: min_drop > 0 y max_drop >= min_drop");
        }
        float[] clearance = floatPair(json, "floor_clearance");
        float[] startle = floatPair(json, "startle_drop");
        int[] perch = intPair(json, "perch_ticks");
        float rappel = GsonHelper.getAsFloat(json, "rappel_speed");
        float startleSpeed = GsonHelper.getAsFloat(json, "startle_speed");
        float reel = GsonHelper.getAsFloat(json, "reel_speed");
        if (rappel <= 0f || startleSpeed <= 0f || reel <= 0f) {
            throw new JsonParseException("hang invalido: las velocidades tienen que ser positivas");
        }
        return new SpeciesDef.Hang(minDrop, maxDrop, clearance[0], clearance[1], perch[0], perch[1],
                startle[0], startle[1], rappel, startleSpeed, reel);
    }

    private static SpeciesDef.Flyer parseFlyer(JsonObject json) {
        JsonObject weights = GsonHelper.getAsJsonObject(json, "weights");
        float dry = GsonHelper.getAsFloat(weights, "dry");
        float wet = GsonHelper.getAsFloat(weights, "wet");
        if (dry < 0f || dry > 1f || wet < 0f || wet > 1f) {
            throw new JsonParseException("weights van de 0 a 1");
        }
        JsonObject warmth = GsonHelper.getAsJsonObject(json, "warmth");
        float coldBelow = GsonHelper.getAsFloat(warmth, "cold_below");
        float warmFrom = GsonHelper.getAsFloat(warmth, "warm_from");
        float coldFloor = GsonHelper.getAsFloat(warmth, "cold_floor");
        if (warmFrom <= coldBelow || coldFloor < 0f || coldFloor > 1f) {
            throw new JsonParseException("warmth: warm_from tiene que superar a cold_below y cold_floor va de 0 a 1");
        }
        JsonObject water = GsonHelper.getAsJsonObject(json, "near_water");
        int waterRadius = GsonHelper.getAsInt(water, "radius");
        int waterHeight = GsonHelper.getAsInt(water, "height");
        float waterBoost = GsonHelper.getAsFloat(water, "boost");
        if (waterRadius < 0 || waterRadius > MAX_WATER_RADIUS || waterHeight < 0 || waterHeight > MAX_WATER_HEIGHT
                || waterBoost < 1f) {
            throw new JsonParseException("near_water: radius de 0 a " + MAX_WATER_RADIUS + ", height de 0 a "
                    + MAX_WATER_HEIGHT + " y boost desde 1");
        }
        JsonObject group = GsonHelper.getAsJsonObject(json, "group");
        float groupChance = GsonHelper.getAsFloat(group, "chance");
        int groupMax = GsonHelper.getAsInt(group, "max");
        float groupRadius = GsonHelper.getAsFloat(group, "radius");
        if (groupChance < 0f || groupChance > 1f || groupMax < 1 || groupRadius <= 0f) {
            throw new JsonParseException("group: chance de 0 a 1, max desde 1 y radius mayor que 0");
        }
        JsonObject nerves = GsonHelper.getAsJsonObject(json, "nerves");
        float[] flee = floatPair(nerves, "flee_distance");
        float[] approach = floatPair(nerves, "flee_approach_speed");
        float[] takeoff = floatPair(nerves, "takeoff_per_second");
        return new SpeciesDef.Flyer(
                Matchers.biomes(strings(json, "wet_biomes")),
                dry, wet, coldBelow, warmFrom, coldFloor,
                waterRadius, waterHeight, waterBoost,
                groupChance, groupMax, groupRadius,
                new SpeciesDef.Nerves(flee[0], flee[1], approach[0], approach[1], takeoff[0], takeoff[1]),
                parseFlight(GsonHelper.getAsJsonObject(json, "flight")));
    }

    private static SpeciesDef.Hopper parseHopper(JsonObject json) {
        JsonObject jumpJson = GsonHelper.getAsJsonObject(json, "jump");
        float[] reach = floatPair(jumpJson, "reach");
        float[] height = floatPair(jumpJson, "height");
        int[] crouch = intPair(jumpJson, "crouch_ticks");
        float gravity = GsonHelper.getAsFloat(jumpJson, "gravity");
        if (gravity <= 0f) {
            throw new JsonParseException("jump.gravity tiene que ser mayor que 0");
        }
        JsonObject stepJson = GsonHelper.getAsJsonObject(jumpJson, "step");
        float stepRise = GsonHelper.getAsFloat(stepJson, "max_rise");
        float[] stepLift = floatPair(stepJson, "lift");
        float[] stepReach = floatPair(stepJson, "reach");
        if (stepRise <= 0.2f) {
            throw new JsonParseException("jump.step.max_rise tiene que ser mayor que 0.2 (lo que ya sube caminando)");
        }
        int[] freeze = intPair(json, "freeze_ticks");

        JsonObject chainJson = GsonHelper.getAsJsonObject(json, "flee_chain");
        int[] jumps = intPair(chainJson, "jumps");
        float zigzag = GsonHelper.getAsFloat(chainJson, "zigzag_degrees");
        if (zigzag <= 0f || zigzag > 90f) {
            throw new JsonParseException("zigzag_degrees va de mas de 0 a 90");
        }

        JsonObject songJson = GsonHelper.getAsJsonObject(json, "song");
        float songChance = GsonHelper.getAsFloat(songJson, "chance");
        float silenceRadius = GsonHelper.getAsFloat(songJson, "silence_radius");
        int[] pause = intPair(songJson, "pause_ticks");
        int[] sing = intPair(songJson, "sing_ticks");
        float rainSilence = GsonHelper.getAsFloat(songJson, "rain_silence");
        if (songChance < 0f || songChance > 1f || silenceRadius < 0f || rainSilence < 0f || rainSilence > 1f) {
            throw new JsonParseException("song: chance y rain_silence de 0 a 1, silence_radius desde 0");
        }

        JsonObject nervesJson = GsonHelper.getAsJsonObject(json, "nerves");
        float[] flee = floatPair(nervesJson, "flee_distance");
        float[] hops = floatPair(nervesJson, "hops_per_second");

        JsonObject playerJson = GsonHelper.getAsJsonObject(json, "player");
        float sneakFactor = GsonHelper.getAsFloat(playerJson, "sneak_factor");
        float stillIgnore = GsonHelper.getAsFloat(playerJson, "still_ignore_distance");
        if (sneakFactor <= 0f || sneakFactor > 1f || stillIgnore <= 0f) {
            throw new JsonParseException("player: sneak_factor de 0 (sin incluir) a 1 y still_ignore_distance mayor que 0");
        }

        JsonObject groupJson = GsonHelper.getAsJsonObject(json, "group");
        float groupChance = GsonHelper.getAsFloat(groupJson, "chance");
        int groupMax = GsonHelper.getAsInt(groupJson, "max");
        float groupRadius = GsonHelper.getAsFloat(groupJson, "radius");
        if (groupChance < 0f || groupChance > 1f || groupMax < 1 || groupRadius <= 0f) {
            throw new JsonParseException("group: chance de 0 a 1, max desde 1 y radius mayor que 0");
        }

        String sounds = GsonHelper.getAsString(json, "sounds");
        if (!SpeciesDef.HOPPER_SOUND_SETS.contains(sounds)) {
            throw new JsonParseException("sounds tiene que ser uno de " + SpeciesDef.HOPPER_SOUND_SETS);
        }
        return new SpeciesDef.Hopper(
                new SpeciesDef.Jump(reach[0], reach[1], height[0], height[1], crouch[0], crouch[1], gravity,
                        stepRise, stepLift[0], stepLift[1], stepReach[0], stepReach[1]),
                freeze[0], freeze[1],
                new SpeciesDef.FleeChain(jumps[0], jumps[1], (float) Math.toRadians(zigzag)),
                new SpeciesDef.Song(songChance, silenceRadius, pause[0], pause[1], sing[0], sing[1], rainSilence),
                new SpeciesDef.HopperNerves(flee[0], flee[1], hops[0], hops[1]),
                sneakFactor, stillIgnore,
                new SpeciesDef.Group(groupChance, groupMax, groupRadius),
                parseBiomeWeights(GsonHelper.getAsJsonObject(json, "biome_weights")),
                json.has("glide") ? parseGlide(GsonHelper.getAsJsonObject(json, "glide")) : null,
                sounds);
    }

    private static SpeciesDef.Glide parseGlide(JsonObject json) {
        float chance = GsonHelper.getAsFloat(json, "chance");
        float minReach = GsonHelper.getAsFloat(json, "min_reach");
        float gravityFactor = GsonHelper.getAsFloat(json, "gravity_factor");
        float sinkSpeed = GsonHelper.getAsFloat(json, "sink_speed");
        if (chance < 0f || chance > 1f || minReach <= 0f || gravityFactor <= 0f || gravityFactor > 1f || sinkSpeed <= 0f) {
            throw new JsonParseException("glide: chance de 0 a 1, min_reach y sink_speed mayores que 0, gravity_factor de 0 (sin incluir) a 1");
        }
        return new SpeciesDef.Glide(chance, minReach, gravityFactor, sinkSpeed);
    }

    private static SpeciesDef.BiomeWeights parseBiomeWeights(JsonObject json) {
        float fallback = GsonHelper.getAsFloat(json, "default");
        if (fallback < 0f || fallback > 1f) {
            throw new JsonParseException("biome_weights.default va de 0 a 1");
        }
        List<SpeciesDef.BiomeWeight> entries = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "entries")) {
            JsonObject entry = GsonHelper.convertToJsonObject(element, "biome_weights entry");
            List<String> biomes = strings(entry, "biomes");
            float weight = GsonHelper.getAsFloat(entry, "weight");
            if (biomes.isEmpty() || weight < 0f || weight > 1f) {
                throw new JsonParseException("biome_weights: cada entrada lleva biomes (no vacio) y weight de 0 a 1");
            }
            entries.add(new SpeciesDef.BiomeWeight(Matchers.biomes(biomes), weight));
        }
        return new SpeciesDef.BiomeWeights(List.copyOf(entries), fallback);
    }

    private static SpeciesDef.Flight parseFlight(JsonObject json) {
        float[] altitude = floatPair(json, "altitude");
        int[] turn = intPair(json, "turn_ticks");
        int[] flight = intPair(json, "flight_ticks");
        float orbitChance = GsonHelper.getAsFloat(json, "orbit_chance");
        float[] orbitRadius = floatPair(json, "orbit_radius");
        int[] orbit = intPair(json, "orbit_ticks");
        if (orbitChance < 0f || orbitChance > 1f) {
            throw new JsonParseException("orbit_chance va de 0 a 1");
        }
        return new SpeciesDef.Flight(altitude[0], altitude[1], turn[0], turn[1], flight[0], flight[1], orbitChance,
                orbitRadius[0], orbitRadius[1], orbit[0], orbit[1]);
    }

    private static VarietyDef parseVariety(JsonObject json) {
        String hex = GsonHelper.getAsString(json, "tint");
        if (!hex.matches("#[0-9a-fA-F]{6}")) {
            throw new JsonParseException("tint invalido: " + hex);
        }
        int rgb = Integer.parseInt(hex.substring(1), 16);
        JsonArray size = GsonHelper.getAsJsonArray(json, "size");
        if (size.size() != 2) {
            throw new JsonParseException("size espera [minimo, maximo]");
        }
        float sizeMin = size.get(0).getAsFloat();
        float sizeMax = size.get(1).getAsFloat();
        if (sizeMin <= 0f || sizeMax < sizeMin) {
            throw new JsonParseException("rango de size invalido");
        }
        float weight = GsonHelper.getAsFloat(json, "weight");
        if (weight <= 0f) {
            throw new JsonParseException("weight tiene que ser mayor que 0");
        }
        return new VarietyDef(
                GsonHelper.getAsString(json, "id"),
                ((rgb >> 16) & 0xFF) / 255f,
                ((rgb >> 8) & 0xFF) / 255f,
                (rgb & 0xFF) / 255f,
                sizeMin,
                sizeMax,
                weight,
                Matchers.biomes(strings(json, "biomes")),
                Matchers.blocks(strings(json, "grounds")),
                parseLook(json),
                json.has("activity") ? parseActivity(GsonHelper.getAsJsonObject(json, "activity")) : null);
    }

    /** Opcionales de la mosca: tint_head, tint_thorax, tint_abdomen, tint_legs, sheen, sheen_strength y abdomen_pattern. */
    private static VarietyDef.Look parseLook(JsonObject json) {
        float[] head = optionalRgb(json, "tint_head");
        float[] thorax = optionalRgb(json, "tint_thorax");
        float[] abdomen = optionalRgb(json, "tint_abdomen");
        float[] legs = optionalRgb(json, "tint_legs");
        float[] sheen = optionalRgb(json, "sheen");
        float sheenStrength = sheen == null ? 0f : GsonHelper.getAsFloat(json, "sheen_strength", 0.6f);
        if (sheenStrength < 0f || sheenStrength > 1f) {
            throw new JsonParseException("sheen_strength espera un valor entre 0 y 1");
        }
        String pattern = GsonHelper.getAsString(json, "abdomen_pattern", "bands");
        if (!pattern.equals("bands") && !pattern.equals("checker")) {
            throw new JsonParseException("abdomen_pattern espera bands o checker: " + pattern);
        }
        boolean checker = pattern.equals("checker");
        if (head == null && thorax == null && abdomen == null && legs == null && sheen == null && !checker) {
            return null;
        }
        return new VarietyDef.Look(head, thorax, abdomen, legs, sheen, sheenStrength, checker);
    }

    private static float[] optionalRgb(JsonObject json, String key) {
        if (!json.has(key)) {
            return null;
        }
        String hex = GsonHelper.getAsString(json, key);
        if (!hex.matches("#[0-9a-fA-F]{6}")) {
            throw new JsonParseException(key + " invalido: " + hex);
        }
        int rgb = Integer.parseInt(hex.substring(1), 16);
        return new float[] {((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f};
    }

    private static List<String> strings(JsonObject json, String key) {
        if (!json.has(key)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, key)) {
            out.add(GsonHelper.convertToString(element, key));
        }
        return out;
    }

    private static float[] floatPair(JsonObject json, String key) {
        JsonArray array = GsonHelper.getAsJsonArray(json, key);
        if (array.size() != 2) {
            throw new JsonParseException(key + " espera [minimo, maximo]");
        }
        float min = array.get(0).getAsFloat();
        float max = array.get(1).getAsFloat();
        if (min <= 0f || max < min) {
            throw new JsonParseException(key + " invalido");
        }
        return new float[] {min, max};
    }

    private static int[] intPair(JsonObject json, String key) {
        JsonArray array = GsonHelper.getAsJsonArray(json, key);
        if (array.size() != 2) {
            throw new JsonParseException(key + " espera [minimo, maximo]");
        }
        int min = array.get(0).getAsInt();
        int max = array.get(1).getAsInt();
        if (min < 1 || max < min) {
            throw new JsonParseException(key + " invalido");
        }
        return new int[] {min, max};
    }
}
