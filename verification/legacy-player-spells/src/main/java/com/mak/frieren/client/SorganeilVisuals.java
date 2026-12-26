package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.effect.FrierenEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Sorganeil's three glowing loops, drawn in the level pass around every entity
 * that carries {@code frieren:sorganeil}.
 *
 * The ribbon is Iron's own {@code ray/ribbon_glow.png} reworked to a warm
 * white-gold and rendered through the same translucent emissive pass Iron's
 * rays use — no vanilla particle sprites, so the loops read as one continuous
 * band of light winding around the body, as in episode 20.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class SorganeilVisuals {
    private static final ResourceLocation RIBBON =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/sorganeil_ribbon.png");
    private static final RenderType RENDER = RenderType.entityTranslucentEmissive(RIBBON);
    private static final int SEGMENTS = 36;
    private static final int[] TILTS = {24, 52, 78};
    private static final int[] OFFSETS = {0, 60, 120};

    /** Rings drawn in the last pass; the client smoke test uses it to prove the pass ran. */
    public static int ringsDrawn;
    public static int targetsDrawn;

    /**
     * Entities the server told us are bound, with an expiry tick as a safety net.
     * Mob effects never reach the client in 1.21 (only players get the effect
     * packet), so the packet from Sorganeil is what makes mobs show the loops.
     */
    private static final java.util.Map<Integer, Long> MARKED = ClientFxState.track(new java.util.HashMap<>());
    private static final long MARK_TTL = 160L;

    private SorganeilVisuals() {}

    public static void setBound(int entityId, boolean bound) {
        if (!bound) {
            MARKED.remove(entityId);
            return;
        }
        var level = Minecraft.getInstance().level;
        long now = level == null ? 0L : level.getGameTime();
        MARKED.put(entityId, now + MARK_TTL);
    }

    public static boolean isMarked(int entityId) {
        Long until = MARKED.get(entityId);
        if (until == null) return false;
        var level = Minecraft.getInstance().level;
        long now = level == null ? 0L : level.getGameTime();
        if (until < now) {
            MARKED.remove(entityId);
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        if (!MARKED.isEmpty()) MARKED.values().removeIf(until -> until < now);

        List<LivingEntity> bound = null;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity living
                    && (MARKED.containsKey(entity.getId()) || living.hasEffect(FrierenEffects.SORGANEIL))) {
                if (bound == null) bound = new ArrayList<>();
                bound.add(living);
            }
        }
        if (bound == null) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer ribbon = buffers.getBuffer(RENDER);
        int rings = 0;
        for (LivingEntity target : bound) rings += drawLoops(pose, ribbon, target, partial, camera);
        buffers.endBatch(RENDER);
        ringsDrawn += rings;
        targetsDrawn = bound.size();
    }

    private static int drawLoops(PoseStack pose, VertexConsumer ribbon, LivingEntity target, float partial, Vec3 camera) {
        Vec3 at = target.getPosition(partial).subtract(camera);
        float width = target.getBbWidth();
        float height = target.getBbHeight();
        float radius = Math.max(width * 0.72F, height * 0.36F);
        float age = target.tickCount + partial;

        pose.pushPose();
        pose.translate(at.x, at.y + height * 0.52F, at.z);
        for (int ring = 0; ring < TILTS.length; ring++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(age * 4.5F + OFFSETS[ring]));
            pose.mulPose(Axis.XP.rotationDegrees(TILTS[ring]));
            pose.mulPose(Axis.ZP.rotationDegrees(age * 2.5F + OFFSETS[ring]));
            band(pose.last().pose(), ribbon, radius * (1.0F - ring * 0.04F), 0.055F + ring * 0.012F, age, ring);
            pose.popPose();
        }
        pose.popPose();
        return TILTS.length;
    }

    /** One ribbon loop: a strip of the glow texture wound around the ring plane. */
    private static void band(Matrix4f matrix, VertexConsumer ribbon, float radius, float halfWidth,
                             float age, int ring) {
        float pulse = 0.82F + 0.18F * Mth.sin(age * 0.42F + ring * 1.7F);
        int red = 255;
        int green = (int) (244 * pulse);
        int blue = (int) (196 * pulse);
        int alpha = (int) (232 * (0.72F + 0.28F * pulse));
        float flow = age * 0.018F + ring * 0.31F;
        float vRepeat = 2.0F;

        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / SEGMENTS);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / SEGMENTS);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float v0 = flow + (i / (float) SEGMENTS) * vRepeat;
            float v1 = flow + ((i + 1) / (float) SEGMENTS) * vRepeat;
            float outer = radius + halfWidth;
            float inner = radius - halfWidth;

            vertex(ribbon, matrix, c0 * outer, 0, s0 * outer, 0.0F, v0, red, green, blue, alpha);
            vertex(ribbon, matrix, c0 * inner, 0, s0 * inner, 1.0F, v0, red, green, blue, alpha);
            vertex(ribbon, matrix, c1 * inner, 0, s1 * inner, 1.0F, v1, red, green, blue, alpha);
            vertex(ribbon, matrix, c1 * outer, 0, s1 * outer, 0.0F, v1, red, green, blue, alpha);
        }
    }

    private static void vertex(VertexConsumer ribbon, Matrix4f matrix, float x, float y, float z,
                               float u, float v, int red, int green, int blue, int alpha) {
        ribbon.addVertex(matrix, x, y, z)
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
