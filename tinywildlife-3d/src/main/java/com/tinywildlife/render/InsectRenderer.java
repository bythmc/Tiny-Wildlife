package com.tinywildlife.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Behavior;
import com.tinywildlife.creature.BumblebeeAnatomy;
import com.tinywildlife.creature.ButterflyAnatomy;
import com.tinywildlife.creature.CaveCricketAnatomy;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.CricketAnatomy;
import com.tinywildlife.creature.DamselflyAnatomy;
import com.tinywildlife.creature.DragonflyAnatomy;
import com.tinywildlife.creature.FireflyAnatomy;
import com.tinywildlife.creature.FlyAnatomy;
import com.tinywildlife.creature.GrasshopperAnatomy;
import com.tinywildlife.creature.InsectAnatomy;
import com.tinywildlife.creature.MothAnatomy;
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
 * Dibuja los insectos de una especie de anatomia (moscas, grillos, saltamontes) despues de las entidades de vanilla y de las aranas: un lote de sombras,
 * uno de cuerpos y patas (recorte) y, si el modelo tiene alas, uno de alas (translucido, aparte porque la membrana lleva alfa).
 * Descarta por distancia y por campo de vision a mano, como SpiderRenderer. Hay uno por anatomia: cada una tiene su atlas.
 */
public final class InsectRenderer {
    /** Mosca: el cuerpo mide 1 S y las alas 1.1 S; con el cuerpo en el centro, la silueta llega a ~1.2 S. */
    private static final float FLY_CULL_MARGIN = 1.2f;
    /** Grillo: antenas de 1 S hacia adelante, cercos y patas traseras estiradas en el salto, desde el punto de contacto. */
    private static final float CRICKET_CULL_MARGIN = 1.8f;
    /** Grillo de cueva: antenas de 3.6 S, patas traseras de 2.4 S estiradas en el salto, desde el punto de contacto. */
    private static final float CAVE_CRICKET_CULL_MARGIN = 4.0f;
    /** Saltamontes: antenas de 0.5 S, alas abiertas de 0.75 S de envergadura y patas traseras estiradas en el salto. */
    private static final float GRASSHOPPER_CULL_MARGIN = 1.9f;
    /** Mariposa: media envergadura de la morfo (3.6 / 2 S) mas las antenas; desde el centro del torax. */
    private static final float BUTTERFLY_CULL_MARGIN = 2.2f;
    /** Polilla: media envergadura del atlas (4.6 / 2 S) y la cola de la luna; desde el centro del torax. */
    private static final float MOTH_CULL_MARGIN = 2.8f;
    /** Abejorro: abanico de 0.75 S por lado mas el polen que cae (hasta ~0.6 bloques bajo la flor); desde el centro del torax. */
    private static final float BUMBLEBEE_CULL_MARGIN = 3.0f;
    /** Libelula: abdomen de 0.82 S atras del centro del torax y media envergadura de 0.65 S; mas las ondas (0.35 bl, ~0.8 S). */
    private static final float DRAGONFLY_CULL_MARGIN = 1.6f;
    /** Damisela: abdomen de 0.80 S atras del centro del torax y alas de 0.45 S; mas las ondas (0.35 bl, ~1 S). */
    private static final float DAMSELFLY_CULL_MARGIN = 1.8f;
    /** Luciernaga: halo de hasta 0.8 bl con el cuerpo de 0.2 bl; desde el centro del torax. */
    private static final float FIREFLY_CULL_MARGIN = 4.5f;
    /** Tope de halos por cuadro (los mas cercanos). */
    private static final int MAX_HALOS = 64;
    /** Por cada visible: x, y, z del cuerpo dibujado (relativos a la camara), distancia, y x, y, z logicos (para la sombra). */
    private static final int STRIDE = 7;
    private static final int INITIAL_CAPACITY = 64;

    private final Behavior behavior;
    private final InsectModel model;
    private final InsectAnatomy spec;
    private final float cullMargin;
    private final Emitter emitter = new Emitter();
    // Reutilizados entre cuadros para no crear listas por cuadro.
    private int[] visibleIndex = new int[INITIAL_CAPACITY];
    private float[] visibleOffset = new float[INITIAL_CAPACITY * STRIDE];
    private int[] haloSlot = new int[INITIAL_CAPACITY];
    private float[] haloDist = new float[INITIAL_CAPACITY];

    private InsectRenderer(Behavior behavior, InsectModel model, InsectAnatomy spec, float cullMargin) {
        this.behavior = behavior;
        this.model = model;
        this.spec = spec;
        this.cullMargin = cullMargin;
    }

    public static InsectRenderer forFlies() {
        return new InsectRenderer(Behavior.FLYER, new FlyModel(), FlyAnatomy.SPEC, FLY_CULL_MARGIN);
    }

    public static InsectRenderer forCrickets() {
        return new InsectRenderer(Behavior.HOPPER, new CricketModel(), CricketAnatomy.SPEC, CRICKET_CULL_MARGIN);
    }

    public static InsectRenderer forCaveCrickets() {
        return new InsectRenderer(Behavior.HOPPER, new CaveCricketModel(), CaveCricketAnatomy.SPEC, CAVE_CRICKET_CULL_MARGIN);
    }

    public static InsectRenderer forButterflies() {
        return new InsectRenderer(Behavior.BUTTERFLY, new ButterflyModel(), ButterflyAnatomy.SPEC, BUTTERFLY_CULL_MARGIN);
    }

    public static InsectRenderer forMoths() {
        return new InsectRenderer(Behavior.MOTH, new MothModel(), MothAnatomy.SPEC, MOTH_CULL_MARGIN);
    }

    public static InsectRenderer forBumblebees() {
        return new InsectRenderer(Behavior.BUMBLEBEE, new BumblebeeModel(), BumblebeeAnatomy.SPEC, BUMBLEBEE_CULL_MARGIN);
    }

    public static InsectRenderer forDragonflies() {
        return new InsectRenderer(Behavior.DRAGONFLY, new DragonflyModel(), DragonflyAnatomy.SPEC, DRAGONFLY_CULL_MARGIN);
    }

    public static InsectRenderer forDamselflies() {
        return new InsectRenderer(Behavior.DAMSELFLY, new DamselflyModel(), DamselflyAnatomy.SPEC, DAMSELFLY_CULL_MARGIN);
    }

    public static InsectRenderer forFireflies() {
        return new InsectRenderer(Behavior.FIREFLY, new FireflyModel(), FireflyAnatomy.SPEC, FIREFLY_CULL_MARGIN);
    }

    public static InsectRenderer forGrasshoppers() {
        return new InsectRenderer(Behavior.HOPPER, new GrasshopperModel(), GrasshopperAnatomy.SPEC, GRASSHOPPER_CULL_MARGIN);
    }

    public void render(RenderLevelStageEvent event, CreatureManager manager) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        List<Creature> creatures = manager.all();
        if (creatures.isEmpty()) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float partialTick = event.getPartialTick();
        Matrix4f pose = event.getPoseStack().last().pose();

        int visible = collectVisible(creatures, event, camera, cam, partialTick);
        if (visible == 0) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Anatomy anatomy = spec.base();

        // Sombras, en su propio lote (mezcla translucida).
        RenderType shadowType = RenderType.entityShadow(anatomy.shadow().texture());
        VertexConsumer shadows = buffers.getBuffer(shadowType);
        emitter.begin(shadows, pose);
        for (int n = 0; n < visible; n++) {
            Creature c = creatures.get(visibleIndex[n]);
            int o = n * STRIDE;
            model.drawShadow(emitter, c, partialTick, visibleOffset[o + 4], visibleOffset[o + 5], visibleOffset[o + 6]);
        }
        buffers.endBatch(shadowType);

        // Cuerpos y patas.
        RenderType bodyType = RenderType.entityCutoutNoCull(anatomy.texture());
        VertexConsumer bodies = buffers.getBuffer(bodyType);
        emitter.begin(bodies, pose);
        for (int n = 0; n < visible; n++) {
            Creature c = creatures.get(visibleIndex[n]);
            int o = n * STRIDE;
            float ox = visibleOffset[o];
            float oy = visibleOffset[o + 1];
            float oz = visibleOffset[o + 2];
            float dist = visibleOffset[o + 3];
            emitter.setCreature(c, ox, oy, oz, dist);
            model.draw(emitter, c, partialTick, ox, oy, oz, dist, levelOfDetail(c, dist, anatomy));
        }
        buffers.endBatch(bodyType);

        if (model.hasHalos() && ClientConfig.FIREFLY_HALO.get()) {
            drawHalos(creatures, visible, buffers, pose, partialTick, anatomy);
        }
        if (!model.hasWings()) {
            return;
        }
        // Alas, al final: translucidas, sobre lo que ya esta dibujado.
        RenderType wingType = RenderType.entityTranslucent(anatomy.texture());
        VertexConsumer wings = buffers.getBuffer(wingType);
        emitter.begin(wings, pose);
        for (int n = 0; n < visible; n++) {
            Creature c = creatures.get(visibleIndex[n]);
            int o = n * STRIDE;
            model.drawWings(emitter, c, partialTick, visibleOffset[o], visibleOffset[o + 1], visibleOffset[o + 2],
                    visibleOffset[o + 3], levelOfDetail(c, visibleOffset[o + 3], anatomy));
        }
        buffers.endBatch(wingType);
    }

    /**
     * Halos: tercer lote, despues del cuerpo, aditivo (RenderType.eyes: suma el color, no escribe profundidad, ignora la luz del
     * mundo). Solo los MAX_HALOS mas cercanos con luz: seleccion parcial sobre arreglos reusados, sin asignaciones.
     */
    private void drawHalos(List<Creature> creatures, int visible, MultiBufferSource.BufferSource buffers, Matrix4f pose,
                           float partialTick, Anatomy anatomy) {
        int count = 0;
        for (int n = 0; n < visible; n++) {
            if (model.haloIntensity(creatures.get(visibleIndex[n]), partialTick) > 0f) {
                haloSlot[count] = n;
                haloDist[count] = visibleOffset[n * STRIDE + 3];
                count++;
            }
        }
        if (count == 0) {
            return;
        }
        int drawn = Math.min(count, MAX_HALOS);
        if (count > MAX_HALOS) {
            for (int k = 0; k < drawn; k++) {
                int best = k;
                for (int m = k + 1; m < count; m++) {
                    if (haloDist[m] < haloDist[best]) {
                        best = m;
                    }
                }
                int slot = haloSlot[k];
                float d = haloDist[k];
                haloSlot[k] = haloSlot[best];
                haloDist[k] = haloDist[best];
                haloSlot[best] = slot;
                haloDist[best] = d;
            }
        }
        model.prepareHalos();
        RenderType haloType = RenderType.eyes(anatomy.texture());
        VertexConsumer halos = buffers.getBuffer(haloType);
        emitter.begin(halos, pose);
        for (int k = 0; k < drawn; k++) {
            int n = haloSlot[k];
            Creature c = creatures.get(visibleIndex[n]);
            int o = n * STRIDE;
            float ox = visibleOffset[o];
            float oy = visibleOffset[o + 1];
            float oz = visibleOffset[o + 2];
            float dist = visibleOffset[o + 3];
            emitter.setCreature(c, ox, oy, oz, dist);
            model.drawHalo(emitter, c, partialTick, ox, oy, oz, dist);
        }
        buffers.endBatch(haloType);
    }

    private static int levelOfDetail(Creature c, float dist, Anatomy anatomy) {
        float legReach = c.size * anatomy.legs().reach();
        return dist < legReach * anatomy.lod().fullReaches() ? InsectModel.LOD_FULL
                : dist < legReach * anatomy.lod().simpleReaches() ? InsectModel.LOD_SIMPLE
                : InsectModel.LOD_BODY_ONLY;
    }

    /** Llena visibleIndex y visibleOffset con las moscas que entran en pantalla; devuelve cuantas son. */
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
            if (c.species.behavior() != behavior || c.species.anatomy() != spec.base()) {
                continue;
            }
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

            float reach = c.size * cullMargin;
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
            haloSlot = Arrays.copyOf(haloSlot, capacity);
            haloDist = Arrays.copyOf(haloDist, capacity);
        }
    }
}
