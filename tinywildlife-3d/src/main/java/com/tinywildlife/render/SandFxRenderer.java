package com.tinywildlife.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tinywildlife.TinyWildlife;
import com.tinywildlife.creature.Angles;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.SandFx;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Lo que la arenera deja en el suelo y en el aire: marcas de arena removida, el monticulo que la tapa y los granos que
 * saltan. Los quads del suelo van en un lote translucido; los granos, en uno recortado.
 */
final class SandFxRenderer {
    private static final ResourceLocation MOUND =
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/sand_mound.png");
    private static final ResourceLocation DISTURBED =
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/sand_disturbed.png");
    private static final AtlasRects.Rect WHOLE = new AtlasRects.Rect(0f, 0f, 1f, 1f);
    private static final int GRAIN_CELLS_PER_SIDE = 4;
    private static final int GRAIN_CELL_TEXELS = 4;
    private static final int GRAIN_FIRST_TEXEL = 8;
    private static final int MOUND_TEXELS = 32;
    /** Cuadrados de 4 texels del centro del monticulo, donde hay mas arena opaca: cada grano toma uno. */
    private static final AtlasRects.Rect[] GRAIN_CELLS = grainCells();

    /** Un poco sobre el bloque para que el quad no se pierda en el suelo (a distancia, 0.004 alcanza). */
    private static final float GROUND_LIFT = 0.004f;
    /** Lado del monticulo, en largos de cuerpo; crece desde MOUND_MIN_SCALE al enterrarse. */
    private static final float MOUND_SIZE = 1.15f;
    private static final float MOUND_MIN_SCALE = 0.35f;
    private static final float MOUND_ALPHA_GAIN = 1.6f;
    private static final float MOUND_MIN_BURIED = 0.02f;
    private static final float MARK_MAX_ALPHA = 0.8f;
    private static final float SEED_TO_TURNS = 1f / 1024f;

    private final float[] quad = new float[12];

    private static AtlasRects.Rect[] grainCells() {
        AtlasRects.Rect[] cells = new AtlasRects.Rect[GRAIN_CELLS_PER_SIDE * GRAIN_CELLS_PER_SIDE];
        for (int gy = 0; gy < GRAIN_CELLS_PER_SIDE; gy++) {
            for (int gx = 0; gx < GRAIN_CELLS_PER_SIDE; gx++) {
                float x = GRAIN_FIRST_TEXEL + gx * GRAIN_CELL_TEXELS;
                float y = GRAIN_FIRST_TEXEL + gy * GRAIN_CELL_TEXELS;
                cells[gy * GRAIN_CELLS_PER_SIDE + gx] = new AtlasRects.Rect(x / MOUND_TEXELS, y / MOUND_TEXELS,
                        (x + GRAIN_CELL_TEXELS) / MOUND_TEXELS, (y + GRAIN_CELL_TEXELS) / MOUND_TEXELS);
            }
        }
        return cells;
    }

    /** Marcas (de a una, con su propio alfa) y monticulos de las que estan enterrandose o enterradas. */
    void drawGround(Emitter em, MultiBufferSource.BufferSource buffers, Matrix4f pose, List<Creature> creatures,
                    int[] visibleIndex, float[] visibleOffset, int stride, int visible, Vec3 cam,
                    float partialTick, float maxDist) {
        drawMarks(em, buffers, pose, cam, maxDist);

        RenderType moundType = RenderType.entityTranslucent(MOUND);
        boolean begun = false;
        for (int n = 0; n < visible; n++) {
            Creature c = creatures.get(visibleIndex[n]);
            if (c.species.anatomy().burrow() == null || c.lostGround()) {
                continue;
            }
            float buried = Mth.lerp(partialTick, c.prevBuried, c.buried);
            if (buried <= MOUND_MIN_BURIED) {
                continue;
            }
            if (!begun) {
                em.begin(buffers.getBuffer(moundType), pose);
                begun = true;
            }
            int o = n * stride;
            float x = visibleOffset[o + 4];
            float y = visibleOffset[o + 5];
            float z = visibleOffset[o + 6];
            em.setCreature(c, x, y, z, visibleOffset[o + 3]);
            em.setAlpha(Math.round(255f * Mth.clamp(buried * MOUND_ALPHA_GAIN, 0f, 1f)));
            float half = 0.5f * MOUND_SIZE * c.size * (MOUND_MIN_SCALE + (1f - MOUND_MIN_SCALE) * buried);
            float angle = (c.noiseSeed & 1023L) * SEED_TO_TURNS * Angles.TAU;
            flatQuad(x, y + GROUND_LIFT, z, half, angle);
            em.quad(quad, WHOLE);
        }
        if (begun) {
            buffers.endBatch(moundType);
        }
    }

    private void drawMarks(Emitter em, MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 cam,
                           float maxDist) {
        SandFx fx = SandFx.INSTANCE;
        RenderType markType = RenderType.entityTranslucent(DISTURBED);
        boolean begun = false;
        for (int i = 0; i < SandFx.MAX_MARKS; i++) {
            if (fx.markLife[i] <= 0) {
                continue;
            }
            float x = (float) (fx.markX[i] - cam.x);
            float y = (float) (fx.markY[i] - cam.y);
            float z = (float) (fx.markZ[i] - cam.z);
            float dist = Mth.sqrt(x * x + y * y + z * z);
            if (dist > maxDist) {
                continue;
            }
            if (!begun) {
                VertexConsumer consumer = buffers.getBuffer(markType);
                em.begin(consumer, pose);
                begun = true;
            }
            float fade = 1f - fx.markAge[i] / (float) fx.markLife[i];
            em.setPlain(fx.markLight[i], Math.round(fx.markRed[i] * 255f), Math.round(fx.markGreen[i] * 255f),
                    Math.round(fx.markBlue[i] * 255f), x, y, z, dist);
            em.setAlpha(Math.round(255f * MARK_MAX_ALPHA * fade));
            flatQuad(x, y + GROUND_LIFT, z, 0.5f * fx.markSize[i], fx.markAngle[i]);
            em.quad(quad, WHOLE);
        }
        if (begun) {
            buffers.endBatch(markType);
        }
    }

    /** Granos: cuadraditos que miran a la camara. */
    void drawGrains(Emitter em, MultiBufferSource.BufferSource buffers, Matrix4f pose, Camera camera, Vec3 cam,
                    float partialTick) {
        SandFx fx = SandFx.INSTANCE;
        RenderType grainType = RenderType.entityCutoutNoCull(MOUND);
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        boolean begun = false;
        for (int i = 0; i < SandFx.MAX_GRAINS; i++) {
            if (fx.grainLife[i] <= 0) {
                continue;
            }
            if (!begun) {
                em.begin(buffers.getBuffer(grainType), pose);
                begun = true;
            }
            float x = (float) (fx.grainX[i] - cam.x) + fx.grainVx[i] * partialTick;
            float y = (float) (fx.grainY[i] - cam.y) + fx.grainVy[i] * partialTick;
            float z = (float) (fx.grainZ[i] - cam.z) + fx.grainVz[i] * partialTick;
            float dist = Mth.sqrt(x * x + y * y + z * z);
            em.setPlain(fx.grainLight[i], Math.round(fx.grainRed[i] * 255f), Math.round(fx.grainGreen[i] * 255f),
                    Math.round(fx.grainBlue[i] * 255f), x, y, z, dist);
            float h = fx.grainHalfSize[i];
            float lx = left.x() * h;
            float ly = left.y() * h;
            float lz = left.z() * h;
            float ux = up.x() * h;
            float uy = up.y() * h;
            float uz = up.z() * h;
            quad[0] = x + lx + ux;
            quad[1] = y + ly + uy;
            quad[2] = z + lz + uz;
            quad[3] = x - lx + ux;
            quad[4] = y - ly + uy;
            quad[5] = z - lz + uz;
            quad[6] = x - lx - ux;
            quad[7] = y - ly - uy;
            quad[8] = z - lz - uz;
            quad[9] = x + lx - ux;
            quad[10] = y + ly - uy;
            quad[11] = z + lz - uz;
            em.quad(quad, GRAIN_CELLS[i & (GRAIN_CELLS.length - 1)]);
        }
        if (begun) {
            buffers.endBatch(grainType);
        }
    }

    /** Cuadrado horizontal de medio lado "half", girado "angle" alrededor de su centro. */
    private void flatQuad(float cx, float cy, float cz, float half, float angle) {
        float cos = Mth.cos(angle) * half;
        float sin = Mth.sin(angle) * half;
        quad[0] = cx - cos + sin;
        quad[1] = cy;
        quad[2] = cz - sin - cos;
        quad[3] = cx + cos + sin;
        quad[4] = cy;
        quad[5] = cz + sin - cos;
        quad[6] = cx + cos - sin;
        quad[7] = cy;
        quad[8] = cz + sin + cos;
        quad[9] = cx - cos - sin;
        quad[10] = cy;
        quad[11] = cz - sin + cos;
    }
}
