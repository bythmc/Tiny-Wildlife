package com.tinywildlife.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Anatomies;
import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.SandFx;
import com.tinywildlife.population.CreatureManager;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Dibuja todas las entidades despues de las de vanilla: un lote de sombras y un lote de cuerpos por cada atlas.
 * Descarta por distancia y por campo de vision a mano: Frustum.isVisible pide un AABB por entidad por cuadro.
 */
public final class SpiderRenderer {
    /** Con las patas abiertas la silueta mide el alcance de la pata mas ~0.3 largos de cuerpo desde el centro. */
    private static final float CULL_MARGIN_BODIES = 0.3f;
    /** Con mas de esto de enterrada, la sombra ya no se ve: la tapa el monticulo. */
    private static final float BURIED_NO_SHADOW = 0.5f;

    /**
     * Por cada visible: x, y, z del cuerpo dibujado (relativos a la camara), distancia, y x, y, z logicos
     * (sin el desplazamiento de una esquina), que es donde esta de verdad la superficie para la sombra.
     */
    private static final int STRIDE = 7;
    private static final int INITIAL_CAPACITY = 64;

    private final SpiderModel model = new SpiderModel();
    private final Emitter emitter = new Emitter();
    private final SandFxRenderer sandFx = new SandFxRenderer();
    // Reutilizados entre cuadros para no crear listas por cuadro.
    private int[] visibleIndex = new int[INITIAL_CAPACITY];
    private float[] visibleOffset = new float[INITIAL_CAPACITY * STRIDE];

    public void render(RenderLevelStageEvent event, CreatureManager manager) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        List<Creature> creatures = manager.all();
        SandFx fx = SandFx.INSTANCE;
        if (creatures.isEmpty() && !fx.active()) {
            return;
        }

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float partialTick = event.getPartialTick();
        Matrix4f pose = event.getPoseStack().last().pose();

        int visible = collectVisible(creatures, event, camera, cam, partialTick);
        if (visible == 0 && !fx.active()) {
            return;
        }

        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();

        // Lo que va sobre el suelo (marcas y monticulos), antes que las sombras y los cuerpos.
        sandFx.drawGround(emitter, buffers, pose, creatures, visibleIndex, visibleOffset, STRIDE, visible, cam,
                partialTick, ClientConfig.RENDER_DISTANCE.get());

        // Las sombras van primero y en su propio lote: usan mezcla translucida y el cuerpo no. Un lote por textura de
        // sombra. La que cuelga no tiene superficie debajo: no lleva sombra.
        List<Anatomy> anatomies = Anatomies.all();
        for (int k = 0; k < anatomies.size(); k++) {
            Anatomy anatomy = anatomies.get(k);
            if (!anyShadowed(creatures, visible, anatomy)) {
                continue;
            }
            RenderType shadowType = RenderType.entityShadow(anatomy.shadow().texture());
            VertexConsumer shadows = buffers.getBuffer(shadowType);
            emitter.begin(shadows, pose);
            for (int n = 0; n < visible; n++) {
                Creature c = creatures.get(visibleIndex[n]);
                if (c.species.anatomy() != anatomy || !castsShadow(c)) {
                    continue;
                }
                int o = n * STRIDE;
                model.drawShadow(emitter, c, partialTick, visibleOffset[o + 4], visibleOffset[o + 5],
                        visibleOffset[o + 6]);
            }
            buffers.endBatch(shadowType);
        }

        // Un lote por atlas: cada especie tiene su textura.
        for (int k = 0; k < anatomies.size(); k++) {
            Anatomy anatomy = anatomies.get(k);
            if (!anyVisible(creatures, visible, anatomy)) {
                continue;
            }
            RenderType bodyType = RenderType.entityCutoutNoCull(anatomy.texture());
            VertexConsumer bodies = buffers.getBuffer(bodyType);
            emitter.begin(bodies, pose);
            for (int n = 0; n < visible; n++) {
                Creature c = creatures.get(visibleIndex[n]);
                if (c.species.anatomy() != anatomy) {
                    continue;
                }
                int o = n * STRIDE;
                float ox = visibleOffset[o];
                float oy = visibleOffset[o + 1];
                float oz = visibleOffset[o + 2];
                float dist = visibleOffset[o + 3];
                float legReach = c.size * anatomy.legs().reach();
                int lod = dist < legReach * anatomy.lod().fullReaches() ? SpiderModel.LOD_FULL
                        : dist < legReach * anatomy.lod().simpleReaches() ? SpiderModel.LOD_SIMPLE
                        : SpiderModel.LOD_BODY_ONLY;
                emitter.setCreature(c, ox, oy, oz, dist);
                model.draw(emitter, c, partialTick, ox, oy, oz, cam.x, cam.y, cam.z, dist, lod);
            }
            buffers.endBatch(bodyType);
        }

        sandFx.drawGrains(emitter, buffers, pose, camera, cam, partialTick);
    }

    /** La que cuelga no tiene superficie debajo, y la casi enterrada ya tiene el monticulo. */
    private static boolean castsShadow(Creature c) {
        return !c.isDangling() && c.buried <= BURIED_NO_SHADOW;
    }

    private boolean anyShadowed(List<Creature> creatures, int visible, Anatomy anatomy) {
        for (int n = 0; n < visible; n++) {
            Creature c = creatures.get(visibleIndex[n]);
            if (c.species.anatomy() == anatomy && castsShadow(c)) {
                return true;
            }
        }
        return false;
    }

    private boolean anyVisible(List<Creature> creatures, int visible, Anatomy anatomy) {
        for (int n = 0; n < visible; n++) {
            if (creatures.get(visibleIndex[n]).species.anatomy() == anatomy) {
                return true;
            }
        }
        return false;
    }

    /** Llena visibleIndex y visibleOffset con las entidades que entran en pantalla; devuelve cuantas son. */
    private int collectVisible(List<Creature> creatures, RenderLevelStageEvent event, Camera camera,
                               Vec3 cam, float partialTick) {
        ensureCapacity(creatures.size());
        Matrix4f projection = event.getProjectionMatrix();
        // m00 y m11 de la proyeccion son 1/tan de la mitad del campo de vision: trae el zoom y los efectos.
        float tanX = 1f / projection.m00();
        float tanY = 1f / projection.m11();
        Vector3f look = camera.getLookVector();
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        float maxDist = ClientConfig.RENDER_DISTANCE.get();
        float maxDistSq = maxDist * maxDist;

        int count = 0;
        for (int i = 0; i < creatures.size(); i++) {
            Creature c = creatures.get(i);
            float lx = (float) (Mth.lerp((double) partialTick, c.prevX, c.x) - cam.x);
            float ly = (float) (Mth.lerp((double) partialTick, c.prevY, c.y) - cam.y);
            float lz = (float) (Mth.lerp((double) partialTick, c.prevZ, c.z) - cam.z);
            float ox = lx + (float) Mth.lerp((double) partialTick, c.prevOffsetX, c.offsetX);
            float oy = ly + (float) Mth.lerp((double) partialTick, c.prevOffsetY, c.offsetY);
            float oz = lz + (float) Mth.lerp((double) partialTick, c.prevOffsetZ, c.offsetZ);
            float distSq = ox * ox + oy * oy + oz * oz;
            if (distSq > maxDistSq) {
                continue;
            }

            // El hilo de la que cuelga sube hasta el techo: cuenta para no cortarla con el hilo todavia a la vista.
            float reach = c.size * (c.species.anatomy().legs().reach() + CULL_MARGIN_BODIES)
                    + (c.silk != null ? c.silk.reach() : 0f);
            float depth = ox * look.x() + oy * look.y() + oz * look.z();
            if (depth < -reach) {
                continue;
            }
            float ahead = Math.max(depth, 0f);
            float sideways = ox * left.x() + oy * left.y() + oz * left.z();
            if (Math.abs(sideways) > ahead * tanX + reach) {
                continue;
            }
            float vertical = ox * up.x() + oy * up.y() + oz * up.z();
            if (Math.abs(vertical) > ahead * tanY + reach) {
                continue;
            }

            int o = count * STRIDE;
            visibleIndex[count] = i;
            visibleOffset[o] = ox;
            visibleOffset[o + 1] = oy;
            visibleOffset[o + 2] = oz;
            visibleOffset[o + 3] = Mth.sqrt(distSq);
            visibleOffset[o + 4] = lx;
            visibleOffset[o + 5] = ly;
            visibleOffset[o + 6] = lz;
            count++;
        }
        return count;
    }

    private void ensureCapacity(int needed) {
        if (needed > visibleIndex.length) {
            int capacity = Math.max(needed, visibleIndex.length * 2);
            visibleIndex = Arrays.copyOf(visibleIndex, capacity);
            visibleOffset = Arrays.copyOf(visibleOffset, capacity * STRIDE);
        }
    }
}
