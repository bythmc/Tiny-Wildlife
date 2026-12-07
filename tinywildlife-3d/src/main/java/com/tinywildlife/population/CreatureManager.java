package com.tinywildlife.population;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Brains;
import com.tinywildlife.creature.ButterflyCourtship;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.GroundProbe;
import com.tinywildlife.creature.Lattice;
import com.tinywildlife.creature.PlayerSense;
import com.tinywildlife.creature.SandFx;
import com.tinywildlife.creature.Surfaces;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.SpeciesRegistry;
import com.tinywildlife.ecology.VarietyDef;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Dueno de todas las entidades vivas: las crea, las hace pensar cada tick y las suelta cuando sobran. */
public final class CreatureManager {
    private static final int CONFIG_REFRESH_TICKS = 20;
    /** La luz de un bloque cambia poco: con 10 ticks entre muestras alcanza y se ahorran consultas. */
    private static final int LIGHT_REFRESH_TICKS = 10;
    /** Se sueltan un poco mas alla de lo que se dibuja, para que no desaparezcan justo en el borde. */
    private static final int DESPAWN_MARGIN = 16;
    private static final double LIGHT_SAMPLE_LIFT = 0.1;

    private final ArrayList<Creature> creatures = new ArrayList<>();
    private final SpatialGrid grid = new SpatialGrid();
    private final GroundProbe probe = new GroundProbe();
    private final Lattice lattice = new Lattice();
    private final PlayerSense sense = new PlayerSense();
    private final SpawnDirector director = new SpawnDirector();
    private final ArrayList<SpeciesDef> enabled = new ArrayList<>();
    private final HashSet<ResourceLocation> disabledIds = new HashSet<>();
    private final BlockPos.MutableBlockPos lightCursor = new BlockPos.MutableBlockPos();

    private Level level;
    private int speciesGeneration = -1;
    private int tickCounter;

    public List<Creature> all() {
        return creatures;
    }

    public int size() {
        return creatures.size();
    }

    public void clear() {
        creatures.clear();
        SandFx.INSTANCE.clear();
        level = null;
    }

    /** Quita las de una especie (o todas con null) y devuelve cuantas. */
    public int clear(SpeciesDef species) {
        int before = creatures.size();
        if (species == null) {
            creatures.clear();
        } else {
            creatures.removeIf(c -> c.species == species);
        }
        if (species == null || species.ambush() != null) {
            SandFx.INSTANCE.clear();
        }
        return before - creatures.size();
    }

    public int summon(SpeciesDef species, int amount) {
        return summon(species, null, amount);
    }

    /** Con variety distinto de null, todas salen de esa variedad (el comando ya valido que exista). */
    public int summon(SpeciesDef species, VarietyDef variety, int amount) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            return 0;
        }
        bind(mc.level);
        sense.update(player);
        return director.summon(this, mc.level, player, sense, species, variety, amount);
    }

    public void tick(Minecraft mc) {
        Level current = mc.level;
        LocalPlayer player = mc.player;
        if (current == null || player == null || !ClientConfig.ENABLED.get()) {
            if (!creatures.isEmpty()) {
                creatures.clear();
            }
            SandFx.INSTANCE.clear();
            level = null;
            return;
        }
        bind(current);
        if (tickCounter++ % CONFIG_REFRESH_TICKS == 0) {
            refreshEnabled();
        }

        sense.update(player);
        grid.rebuild(creatures);
        ButterflyCourtship.tick(creatures, grid, current);
        director.tick(this, current, player, sense);

        float rain = current.getRainLevel(1f);
        long dayTime = current.getDayTime();
        double despawn = ClientConfig.RENDER_DISTANCE.get() + DESPAWN_MARGIN;
        double despawnSq = despawn * despawn;

        for (int i = creatures.size() - 1; i >= 0; i--) {
            Creature c = creatures.get(i);
            float activity = c.variety.activityOr(c.species.activity()).at(dayTime, rain);
            Brains.tick(c, current, sense, activity, probe, lattice);

            // En 3D: una arana en una torre alta tambien se suelta cuando queda lejos.
            double dx = c.x - sense.x;
            double dy = c.y - sense.y;
            double dz = c.z - sense.z;
            if (c.removed || dx * dx + dy * dy + dz * dz > despawnSq || disabledIds.contains(c.species.id())) {
                creatures.remove(i);
                continue;
            }
            if ((c.age + c.serial) % LIGHT_REFRESH_TICKS == 0) {
                // En la celda de aire frente a la superficie: en un techo o una pared, sobre el bloque saldria negra.
                lightCursor.set(c.x + Surfaces.NX[c.normal] * LIGHT_SAMPLE_LIFT,
                        c.y + Surfaces.NY[c.normal] * LIGHT_SAMPLE_LIFT,
                        c.z + Surfaces.NZ[c.normal] * LIGHT_SAMPLE_LIFT);
                c.light = LevelRenderer.getLightColor(current, lightCursor);
            }
        }
        SandFx.INSTANCE.tick(current);
    }

    void add(Creature creature, Level target) {
        lightCursor.set(creature.x, creature.y + LIGHT_SAMPLE_LIFT, creature.z);
        creature.light = LevelRenderer.getLightColor(target, lightCursor);
        creatures.add(creature);
        grid.insert(creature);
    }

    SpatialGrid grid() {
        return grid;
    }

    GroundProbe probe() {
        return probe;
    }

    Lattice lattice() {
        return lattice;
    }

    List<SpeciesDef> enabledSpecies() {
        return enabled;
    }

    /** Cambio de mundo o recarga de datos: las entidades viejas apuntan a especies que ya no existen. */
    private void bind(Level current) {
        int generation = SpeciesRegistry.generation();
        if (current != level || generation != speciesGeneration) {
            creatures.clear();
            SandFx.INSTANCE.clear();
            ButterflyCourtship.reset();
            director.reset();
            level = current;
            speciesGeneration = generation;
            refreshEnabled();
        }
    }

    private void refreshEnabled() {
        disabledIds.clear();
        for (String raw : ClientConfig.DISABLED_SPECIES.get()) {
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id != null) {
                disabledIds.add(id);
            }
        }
        enabled.clear();
        for (SpeciesDef def : SpeciesRegistry.all()) {
            if (!disabledIds.contains(def.id())) {
                enabled.add(def);
            }
        }
    }
}
