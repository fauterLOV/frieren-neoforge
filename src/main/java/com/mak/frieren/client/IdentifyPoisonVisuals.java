package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.IdentifyPoisonFxPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Identify Poison's pale cyan reading glow, drawn in the level pass when the
 * server reports a cast.
 *
 * The anime frame (episode 13) shows Frieren's hand glowing soft blue around
 * Stark's bitten arm, with tiny droplets of light drifting inside it. All art
 * is reworked from Iron's Spells assets (see tools/spell_textures.py):
 * {@code identify_glow.png}, {@code identify_ring.png} and
 * {@code identify_spark.png} are built from the {@code ray/ribbon_glow.png}
 * falloff profile.
 *
 * Timeline (26 ticks): the cyan halo fades in over the patient's chest and
 * breathes, four droplets of light spiral upward around it, two thin ripple
 * rings spread outward at ticks 2 and 8, then the light fades out. No vanilla
 * particles are used.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class IdentifyPoisonVisuals {
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/identify_glow.png");
    private static final ResourceLocation RING_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/identify_ring.png");
    private static final ResourceLocation SPARK_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/identify_spark.png");
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType RING_RENDER = RenderType.entityTranslucentEmissive(RING_TEX);
    private static final RenderType SPARK_RENDER = RenderType.entityTranslucentEmissive(SPARK_TEX);

    private static final class Cast {
        final Vec3 centre;
        final boolean poisoned;
        final int ticks;
        final long born;
        final int seed;

        Cast(Vec3 centre, boolean poisoned, int ticks, long born, int seed) {
            this.centre = centre;
            this.poisoned = poisoned;
            this.ticks = ticks;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = new ArrayList<>();
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int glowsDrawn;
    public static int ringsDrawn;
    public static int sparksDrawn;
    public static int castsDrawn;

    /** Whether the most recent reading found venom; the smoke test compares it with the server. */
    public static volatile boolean lastPoisoned = false;

    private IdentifyPoisonVisuals() {}

    /** Called on the client when {@code frieren:identify_poison_fx} arrives. */
    public static void add(double x, double y, double z, boolean poisoned, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ACTIVE.add(new Cast(new Vec3(x, y, z), poisoned, Math.max(1, ticks), mc.level.getGameTime(), nextSeed++));
        lastPoisoned = poisoned;
        while (ACTIVE.size() > 8) ACTIVE.remove(0);
    }

    public static int activeCasts() {
        return ACTIVE.size();
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(c -> now - c.born > c.ticks);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int glows = 0, rings = 0, sparks = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > cast.ticks) continue;
            casts++;
            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            glows += drawGlow(glow, matrix, cast, age, camera);
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer ring = buffers.getBuffer(RING_RENDER);
            rings += drawRings(ring, matrix, cast, age, camera);
            buffers.endBatch(RING_RENDER);

            VertexConsumer spark = buffers.getBuffer(SPARK_RENDER);
            sparks += drawDroplets(spark, matrix, cast, age, camera);
            buffers.endBatch(SPARK_RENDER);
        }
        pose.popPose();
        glowsDrawn += glows;
        ringsDrawn += rings;
        sparksDrawn += sparks;
        castsDrawn += casts;
    }

    /** The soft cyan halo with a white-blue core. */
    private static int drawGlow(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float grow = Mth.clamp(age / 4F, 0F, 1F);
        float fade = 1F - Mth.clamp((age - (cast.ticks - 9F)) / 9F, 0F, 1F);
        if (fade <= 0.02F) return 0;
        Vec3 pos = glowPos(cast, age).subtract(cam);
        float breathe = 0.95F + 0.05F * Mth.sin(age * 1.2F + cast.seed);
        int r = cast.poisoned ? 118 : 176;
        int g = cast.poisoned ? 208 : 226;
        int b = cast.poisoned ? 255 : 250;
        float size = (1.10F + 0.20F * grow) * breathe;
        if (drawBillboard(vc, matrix, pos, size, size, 0F, 0F, 1F, r, g, b, (int) (175 * fade * grow))) drawn++;
        if (drawBillboard(vc, matrix, pos, size * 0.42F, size * 0.42F, 0F, 0F, 1F, 236, 250, 255,
                (int) (215 * fade * grow))) drawn++;
        return drawn;
    }

    /** Two thin cyan ripple rings spreading from the reading point. */
    private static int drawRings(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float fade = 1F - Mth.clamp((age - (cast.ticks - 9F)) / 9F, 0F, 1F);
        if (fade <= 0.02F) return 0;
        Vec3 pos = glowPos(cast, age).subtract(cam);
        float[] starts = {2F, 8F};
        float[] spans = {10F, 10F};
        float[] sizes = {0.62F, 0.46F};
        for (int i = 0; i < starts.length; i++) {
            float t = age - starts[i];
            if (t < 0F || t > spans[i]) continue;
            float u = t / spans[i];
            float ringSize = sizes[i] + (i == 0 ? 1.70F : 1.40F) * u;
            int alpha = (int) ((i == 0 ? 165 : 125) * (1F - u) * (1F - u) * fade);
            if (drawBillboard(vc, matrix, pos, ringSize, ringSize, 0F, 0F, 1F, 150, 224, 255, alpha)) drawn++;
        }
        return drawn;
    }

    /** Four droplets of light spiralling upward around the reading point. */
    private static int drawDroplets(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float grow = Mth.clamp(age / 4F, 0F, 1F);
        float fade = 1F - Mth.clamp((age - (cast.ticks - 9F)) / 9F, 0F, 1F);
        if (fade <= 0.02F) return 0;
        Vec3 centre = glowPos(cast, age);
        for (int k = 0; k < 4; k++) {
            double dir = k % 2 == 0 ? 1.0 : -1.0;
            double ang = dir * age * 0.15F + k * (Math.PI * 0.5) + cast.seed * 0.7;
            double rad = (0.40 + 0.06 * (k % 2)) * grow;
            double rise = (-0.22 + 0.72 * (age / cast.ticks)) + 0.04 * Mth.sin(age * 0.5F + k);
            Vec3 p = centre.add(Math.cos(ang) * rad, rise, Math.sin(ang) * rad).subtract(cam);
            float size = (0.15F + 0.04F * (k % 2)) * grow;
            int alpha = (int) (225 * fade * grow * (0.75F + 0.25F * Mth.sin(age * 0.4F + k)));
            if (drawBillboard(vc, matrix, p, size, size, 0F, 0F, 1F, 196, 240, 255, alpha)) drawn++;
        }
        return drawn;
    }

    private static Vec3 glowPos(Cast cast, float age) {
        return cast.centre.add(0, 0.04F * Mth.sin(age * 0.26F + cast.seed), 0);
    }

    /** A camera-facing billboard quad in camera-relative coordinates. */
    private static boolean drawBillboard(VertexConsumer vc, Matrix4f matrix, Vec3 c, double halfW, double halfH,
                                         double roll, float u0, float u1, int r, int g, int b, int alpha) {
        if (alpha < 4) return false;
        Vec3 view = c.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.normalize();
        Vec3 right = new Vec3(0, 1, 0).cross(view);
        if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = view.cross(right).normalize();
        if (roll != 0) {
            double cs = Math.cos(roll), sn = Math.sin(roll);
            Vec3 r2 = right.scale(cs).add(up.scale(sn));
            Vec3 u2 = up.scale(cs).subtract(right.scale(sn));
            right = r2;
            up = u2;
        }
        Vec3 rw = right.scale(halfW), uh = up.scale(halfH);
        Vec3 tl = c.subtract(rw).add(uh);
        Vec3 tr = c.add(rw).add(uh);
        Vec3 br = c.add(rw).subtract(uh);
        Vec3 bl = c.subtract(rw).subtract(uh);
        vertex(vc, matrix, tl, u0, 0F, r, g, b, alpha);
        vertex(vc, matrix, tr, u1, 0F, r, g, b, alpha);
        vertex(vc, matrix, br, u1, 1F, r, g, b, alpha);
        vertex(vc, matrix, bl, u0, 1F, r, g, b, alpha);
        return true;
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix, Vec3 p, float u, float v,
                               int red, int green, int blue, int alpha) {
        vc.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
