package com.tinywildlife.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tinywildlife.TinyWildlife;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.web.Web;
import com.tinywildlife.web.WebManager;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Dibuja las telaranas en un lote propio, despues de las aranas. Cada tela es un triangulo plano que cruza la
 * esquina en diagonal: sus tres puntas se prenden de las aristas que salen del vertice. Se arma con tres
 * sectores, uno por lado, cada uno con un cuarto de tela del atlas: los hilos salen del centro hacia las puntas.
 */
public final class WebRenderer {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/web.png");

    private static final int ATLAS_SIZE = 64;
    private static final int CELL = 32;
    private static final float INSET = 0.02f;
    /** Se aparta un pelo de las paredes para no parpadear contra los bloques (z-fighting). */
    private static final float TIP_LIFT = 0.01f;
    private static final float THIRD = 1f / 3f;
    private static final float INV_SQRT3 = 0.57735027f;
    /** Blanco con un poco de azul, como una tela vieja. */
    private static final int TINT_RED = 235;
    private static final int TINT_GREEN = 240;
    private static final int TINT_BLUE = 255;
    /** Con las puntas a un radio del vertice, la silueta no pasa de 1.5 radios. */
    private static final float CULL_RADIUS_FACTOR = 1.5f;

    private final Emitter emitter = new Emitter();
    private final float[] quad = new float[12];
    private final float[] uv = new float[8];
    /** Posicion, relativa a la camara, de las tres puntas y del centro del triangulo. */
    private final float[] tipPoint = new float[9];
    private final float[] center = new float[3];
    private final float[] normal = new float[3];
    private final float[] cellUv = new float[6];


    public void render(RenderLevelStageEvent event, WebManager webs) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        List<Web> list = webs.all();
        if (list.isEmpty()) {
            return;
        }

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        Matrix4f projection = event.getProjectionMatrix();
        float tanX = 1f / projection.m00();
        float tanY = 1f / projection.m11();
        Vector3f look = camera.getLookVector();
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        float maxDist = ClientConfig.WEB_RENDER_DISTANCE.get();
        float maxDistSq = maxDist * maxDist;

        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(TEXTURE);
        VertexConsumer consumer = null;

        for (int i = 0; i < list.size(); i++) {
            Web web = list.get(i);
            float ox = (float) (web.vertexX - cam.x);
            float oy = (float) (web.vertexY - cam.y);
            float oz = (float) (web.vertexZ - cam.z);
            float distSq = ox * ox + oy * oy + oz * oz;
            if (distSq > maxDistSq) {
                continue;
            }
            float reach = web.radius * CULL_RADIUS_FACTOR;
            float depth = ox * look.x() + oy * look.y() + oz * look.z();
            if (depth < -reach) {
                continue;
            }
            float ahead = Math.max(depth, 0f);
            if (Math.abs(ox * left.x() + oy * left.y() + oz * left.z()) > ahead * tanX + reach) {
                continue;
            }
            if (Math.abs(ox * up.x() + oy * up.y() + oz * up.z()) > ahead * tanY + reach) {
                continue;
            }

            if (consumer == null) {
                consumer = buffers.getBuffer(type);
                emitter.begin(consumer, pose);
            }
            emitter.setPlain(web.light, TINT_RED, TINT_GREEN, TINT_BLUE, ox, oy, oz, Mth.sqrt(distSq));
            drawSheet(web, ox, oy, oz);
        }
        if (consumer != null) {
            buffers.endBatch(type);
        }
    }

    /**
     * La tela de una esquina. Las puntas salen del vertice por las tres aristas, hacia el aire; el centro es el
     * promedio de las tres. Cada sector es el triangulo centro, punta, punta siguiente, todo en el mismo plano.
     */
    private void drawSheet(Web web, float ox, float oy, float oz) {
        center[0] = 0f;
        center[1] = 0f;
        center[2] = 0f;
        for (int a = 0; a < 3; a++) {
            float edge = -web.sign(a);
            tipPoint[a * 3] = ox;
            tipPoint[a * 3 + 1] = oy;
            tipPoint[a * 3 + 2] = oz;
            tipPoint[a * 3 + a] += edge * web.tip[a];
            normal[a] = edge * INV_SQRT3;
        }
        for (int a = 0; a < 3; a++) {
            for (int k = 0; k < 3; k++) {
                tipPoint[a * 3 + k] += normal[k] * TIP_LIFT;
                center[k] += tipPoint[a * 3 + k] * THIRD;
            }
        }
        for (int sector = 0; sector < 3; sector++) {
            int first = sector * 3;
            int second = ((sector + 1) % 3) * 3;
            sectorUv(web.variant[sector], web.flip[sector]);
            // Un triangulo se manda como un cuadrilatero con el ultimo vertice repetido.
            System.arraycopy(center, 0, quad, 0, 3);
            System.arraycopy(tipPoint, first, quad, 3, 3);
            System.arraycopy(tipPoint, second, quad, 6, 3);
            System.arraycopy(tipPoint, second, quad, 9, 3);
            System.arraycopy(cellUv, 0, uv, 0, 6);
            uv[6] = cellUv[4];
            uv[7] = cellUv[5];
            emitter.quadUv(quad, uv, 1f);
        }
    }

    /** Del atlas: la esquina (u0, v0) de la celda es el centro del sector; "flip" intercambia las dos puntas. */
    private void sectorUv(int variant, boolean flip) {
        float u0 = ((variant % 2) * CELL + INSET) / ATLAS_SIZE;
        float v0 = ((variant / 2) * CELL + INSET) / ATLAS_SIZE;
        float u1 = ((variant % 2) * CELL + CELL - INSET) / ATLAS_SIZE;
        float v1 = ((variant / 2) * CELL + CELL - INSET) / ATLAS_SIZE;
        cellUv[0] = u0;
        cellUv[1] = v0;
        cellUv[2] = flip ? u0 : u1;
        cellUv[3] = flip ? v1 : v0;
        cellUv[4] = flip ? u1 : u0;
        cellUv[5] = flip ? v0 : v1;
    }
}
