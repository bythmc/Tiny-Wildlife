package com.tinywildlife.web;

import com.tinywildlife.TinyWildlife;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Lattice;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/** Dueno de las telaranas vivas. Solo por comando por ahora: no hay aparicion natural. */
public final class WebManager {
    public static final ResourceLocation ID = new ResourceLocation(TinyWildlife.MOD_ID, "corner_cobweb");

    public static final int PLACED = 1;
    public static final int NO_CORNER = 0;
    public static final int AT_CAP = -1;
    public static final int DISABLED = -2;

    /** Mirar que los tres bloques de apoyo sigan en pie cada 30 ticks (1.5 s) alcanza para que se suelte pronto. */
    private static final int SUPPORT_CHECK_TICKS = 30;
    private static final int LIGHT_REFRESH_TICKS = 10;
    /** Dos telas a menos de 1.5 bloques se amontonan y parpadean entre si. */
    private static final double MIN_SEPARATION_SQ = 1.5 * 1.5;

    private final ArrayList<Web> webs = new ArrayList<>();
    private final Long2ObjectOpenHashMap<Web> byVertex = new Long2ObjectOpenHashMap<>();
    private final Lattice lattice = new Lattice();
    private final WebPlacer placer = new WebPlacer(lattice);
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final RandomSource rng = RandomSource.create();

    private Level level;
    private int tickCounter;
    private int nextSerial;

    /** El comando acepta "corner_cobweb" suelto: el namespace por defecto del argumento es "minecraft". */
    public static boolean isWebId(ResourceLocation id) {
        return id.getPath().equals(ID.getPath())
                && (id.getNamespace().equals(ID.getNamespace()) || id.getNamespace().equals("minecraft"));
    }

    public List<Web> all() {
        return webs;
    }

    public int size() {
        return webs.size();
    }

    /** Quita todas y devuelve cuantas eran. */
    public int clear() {
        int count = webs.size();
        webs.clear();
        byVertex.clear();
        return count;
    }

    /** Invoca una tela sobre la mejor esquina visible. Devuelve PLACED, NO_CORNER, AT_CAP o DISABLED. */
    public int summon(Minecraft mc) {
        if (!ClientConfig.WEBS_ENABLED.get()) {
            return DISABLED;
        }
        Level current = mc.level;
        LocalPlayer player = mc.player;
        if (current == null || player == null) {
            return NO_CORNER;
        }
        bind(current);
        if (webs.size() >= ClientConfig.MAX_WEBS.get()) {
            return AT_CAP;
        }
        Web web = placer.findVisibleCorner(current, player, this, nextSerial, rng.nextLong());
        if (web == null) {
            return NO_CORNER;
        }
        nextSerial++;
        refreshLight(web, current);
        webs.add(web);
        byVertex.put(web.vertexKey(), web);
        return PLACED;
    }

    /** Ya hay una tela en ese vertice, o una demasiado cerca. */
    boolean occupied(int vx, int vy, int vz) {
        if (byVertex.containsKey(BlockPos.asLong(vx, vy, vz))) {
            return true;
        }
        for (int i = 0; i < webs.size(); i++) {
            Web other = webs.get(i);
            double dx = other.vertexX - vx;
            double dy = other.vertexY - vy;
            double dz = other.vertexZ - vz;
            if (dx * dx + dy * dy + dz * dz < MIN_SEPARATION_SQ) {
                return true;
            }
        }
        return false;
    }

    public void tick(Minecraft mc) {
        Level current = mc.level;
        if (current == null || mc.player == null || !ClientConfig.WEBS_ENABLED.get()) {
            if (!webs.isEmpty()) {
                clear();
            }
            level = null;
            return;
        }
        bind(current);
        tickCounter++;
        for (int i = webs.size() - 1; i >= 0; i--) {
            Web web = webs.get(i);
            if ((tickCounter + web.serial) % SUPPORT_CHECK_TICKS == 0 && !supported(web, current)) {
                // Si se rompe un bloque de la esquina, la tela se cae. (Falta el desvanecimiento corto.)
                byVertex.remove(web.vertexKey());
                webs.remove(i);
                continue;
            }
            if ((tickCounter + web.serial) % LIGHT_REFRESH_TICKS == 0) {
                refreshLight(web, current);
            }
        }
    }

    private boolean supported(Web web, Level current) {
        if (!lattice.isFree(current, web.airX, web.airY, web.airZ)) {
            return false;
        }
        // Mismo criterio que al elegir la esquina: bloque entero, sin fluido.
        return lattice.isFullSurface(current, state -> false, web.airX + web.signX, web.airY, web.airZ)
                && lattice.isFullSurface(current, state -> false, web.airX, web.airY + web.signY, web.airZ)
                && lattice.isFullSurface(current, state -> false, web.airX, web.airY, web.airZ + web.signZ);
    }

    private void refreshLight(Web web, Level current) {
        web.light = LevelRenderer.getLightColor(current, cursor.set(web.airX, web.airY, web.airZ));
    }

    private void bind(Level current) {
        if (current != level) {
            clear();
            level = current;
        }
    }
}
