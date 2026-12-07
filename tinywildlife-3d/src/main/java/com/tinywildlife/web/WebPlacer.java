package com.tinywildlife.web;

import com.tinywildlife.creature.Lattice;
import com.tinywildlife.ecology.Matchers;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Busca una esquina de tres caras a la vista del jugador. Tira rayos en abanico dentro del campo de vision, mira las
 * celdas de aire vecinas a cada impacto y se queda con la que mejor cae sobre la mirada. Solo se usa al invocar
 * por comando, asi que no se preocupa por el costo.
 */
final class WebPlacer {
    private static final float REACH = 14f;
    /** 11 x 7 rayos cada 6 grados: +-30 de giro y +-18 de cabeceo. */
    private static final float YAW_RANGE = 30f;
    private static final float PITCH_RANGE = 18f;
    private static final float RAY_STEP = 6f;
    /** La esquina tiene que caer a menos de 40 grados de la mirada. */
    private static final double MAX_ANGLE_COS = Math.cos(Math.toRadians(40.0));
    /** A igualdad de mirada, la esquina alta (techo y dos paredes) es la mas realista. */
    private static final double CEILING_BONUS = 0.03;

    /** Las telas no se tienden sobre hielo ni vidrio. */
    private static final List<String> EXCLUDED = List.of(
            "minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:frosted_ice", "#forge:glass");
    private static Predicate<BlockState> excluded;

    private final Lattice lattice;

    WebPlacer(Lattice lattice) {
        this.lattice = lattice;
    }

    /** Devuelve una tela nueva sobre la mejor esquina visible, o null si no hay ninguna. */
    Web findVisibleCorner(Level level, LocalPlayer player, WebManager webs, int serial, long seed) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        HashSet<Long> seen = new HashSet<>();
        Candidate best = null;

        for (float dyaw = -YAW_RANGE; dyaw <= YAW_RANGE + 0.01f; dyaw += RAY_STEP) {
            for (float dpitch = -PITCH_RANGE; dpitch <= PITCH_RANGE + 0.01f; dpitch += RAY_STEP) {
                Vec3 dir = direction(yaw + dyaw, pitch + dpitch);
                ClipContext ray = new ClipContext(eye, eye.add(dir.scale(REACH)), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, player);
                BlockHitResult hit = level.clip(ray);
                if (hit.getType() != HitResult.Type.BLOCK) {
                    continue;
                }
                BlockPos air = hit.getBlockPos().relative(hit.getDirection());
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oy = -1; oy <= 1; oy++) {
                        for (int oz = -1; oz <= 1; oz++) {
                            int x = air.getX() + ox;
                            int y = air.getY() + oy;
                            int z = air.getZ() + oz;
                            if (seen.add(BlockPos.asLong(x, y, z))) {
                                best = better(best, evaluate(level, player, webs, eye, look, x, y, z));
                            }
                        }
                    }
                }
            }
        }
        if (best == null) {
            return null;
        }
        return new Web(best.x(), best.y(), best.z(), best.sx(), best.sy(), best.sz(), serial, seed);
    }

    private Candidate evaluate(Level level, LocalPlayer player, WebManager webs, Vec3 eye, Vec3 look,
                               int x, int y, int z) {
        if (!lattice.isFree(level, x, y, z)) {
            return null;
        }
        Vec3 center = new Vec3(x + 0.5, y + 0.5, z + 0.5);
        Vec3 toCell = center.subtract(eye);
        double length = toCell.length();
        if (length < 1e-3 || length > REACH) {
            return null;
        }
        double facing = toCell.dot(look) / length;
        if (facing < MAX_ANGLE_COS) {
            return null;
        }

        Candidate found = null;
        boolean visibilityKnown = false;
        boolean visible = false;
        for (int sy = -1; sy <= 1; sy += 2) {
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    if (!solid(level, x + sx, y, z) || !solid(level, x, y + sy, z) || !solid(level, x, y, z + sz)) {
                        continue;
                    }
                    // Una celda libre en la diagonal opuesta: si no, la tela quedaria en una rendija.
                    if (!lattice.isFree(level, x - sx, y - sy, z - sz)) {
                        continue;
                    }
                    int vx = x + (sx > 0 ? 1 : 0);
                    int vy = y + (sy > 0 ? 1 : 0);
                    int vz = z + (sz > 0 ? 1 : 0);
                    if (webs.occupied(vx, vy, vz)) {
                        continue;
                    }
                    if (!visibilityKnown) {
                        ClipContext toCenter = new ClipContext(eye, center, ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE, player);
                        visible = level.clip(toCenter).getType() == HitResult.Type.MISS;
                        visibilityKnown = true;
                    }
                    if (!visible) {
                        return null;
                    }
                    double score = facing + (sy > 0 ? CEILING_BONUS : 0.0);
                    if (found == null || score > found.score()) {
                        found = new Candidate(x, y, z, sx, sy, sz, score);
                    }
                }
            }
        }
        return found;
    }

    private boolean solid(Level level, int x, int y, int z) {
        return lattice.isFullSurface(level, excludedBlocks(), x, y, z);
    }

    private static Predicate<BlockState> excludedBlocks() {
        if (excluded == null) {
            excluded = Matchers.blocks(EXCLUDED);
        }
        return excluded;
    }

    private static Candidate better(Candidate a, Candidate b) {
        if (b == null) {
            return a;
        }
        return a == null || b.score() > a.score() ? b : a;
    }

    /** Convencion de Minecraft: giro 0 mira hacia +Z; cabeceo positivo mira hacia abajo. */
    private static Vec3 direction(float yaw, float pitch) {
        float yawRad = yaw * Mth.DEG_TO_RAD;
        float pitchRad = pitch * Mth.DEG_TO_RAD;
        float flat = Mth.cos(pitchRad);
        return new Vec3(-Mth.sin(yawRad) * flat, -Mth.sin(pitchRad), Mth.cos(yawRad) * flat);
    }

    private record Candidate(int x, int y, int z, int sx, int sy, int sz, double score) {
    }
}
