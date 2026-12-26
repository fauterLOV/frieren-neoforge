package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Nephtyr swarm, drawn in the level pass when the server reports a cast.
 *
 * The anime scene (episode 21) shows a wide swarm of broad, flat pale-blue ice
 * blades hovering nearly horizontal around Lawine, then each blade streaking at the target and
 * bursting into ice splinters on impact. All art is reworked from Iron's
 * Spells assets (see tools/spell_textures.py): {@code nephtyr_blade.png} is a
 * flat diamond shard whose mottling is sampled from Iron's
 * {@code ice_spike.png}, {@code nephtyr_glow.png} is a pale-blue halo from the
 * {@code ray/ribbon_glow.png} falloff and {@code nephtyr_shatter.png} is
 * Iron's {@code icicle_projectile.png} enlarged x4 inside that halo.
 *
 * Timeline (30 ticks): blades k = 0..5 flash into a slowly turning ring of
 * radius ~2.1 blocks around the caster over ticks 0-6; blade k leaves the ring
 * at tick 6 + 2k and reaches the target 4 ticks later (ticks 10, 12, 14, 16,
 * 18, 20); each landing flashes a shatter and throws four small blade
 * splinters for 8 ticks; everything fades by tick 30. No vanilla particles.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class NephtyrVisuals {
    private static final ResourceLocation BLADE_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/nephtyr_blade.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/nephtyr_glow.png");
    private static final ResourceLocation SHATTER_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/nephtyr_shatter.png");
    private static final RenderType BLADE_RENDER = RenderType.entityTranslucentEmissive(BLADE_TEX);
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType SHATTER_RENDER = RenderType.entityTranslucentEmissive(SHATTER_TEX);

    /** Mirrors {@code Nephtyr.BLADE_COUNT}, {@code CONJURE_TICKS}, {@code STAGGER_TICKS} and the flight time. */
    private static final int BLADES = 6;
    private static final float CONJURE_TICKS = 6F;
    private static final float LAUNCH_STAGGER = 2F;
    private static final float FLIGHT_TICKS = 4F;
    private static final float SHATTER_TICKS = 8F;
    private static final float RING_RADIUS = 1.75F;
    private static final float APPEAR_STAGGER = 0.8F;

    private static final class Cast {
        final Vec3 center;
        final Vec3 aim;
        final int targetId;
        final int ticks;
        final float scale;
        final int level;
        final long born;
        final int seed;

        Cast(Vec3 center, Vec3 aim, int targetId, int ticks, float scale, int level, long born, int seed) {
            this.center = center;
            this.aim = aim;
            this.targetId = targetId;
            this.ticks = ticks;
            this.scale = scale;
            this.level = level;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int bladesDrawn;
    public static int glowsDrawn;
    public static int shattersDrawn;
    public static int shardsDrawn;
    public static int castsDrawn;

    /** Geometry of the most recent swarm; the smoke test compares it with the server. */
    public static volatile float lastScale = 1F;
    public static volatile int lastLevel = 1;
    public static volatile int lastTicks = 30;
    public static volatile int lastTargetId = -1;
    public static volatile double lastDistance = 0D;
    /** Level game time when the most recent swarm arrived; the smoke test times its frames from it. */
    public static volatile long lastBorn = -1L;

    private NephtyrVisuals() {}

    /** Called on the client when {@code frieren:nephtyr_fx} arrives. */
    public static void add(double cx, double cy, double cz, double tx, double ty, double tz,
                           int targetId, int ticks, float scale, int level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 center = new Vec3(cx, cy, cz);
        Vec3 aim = new Vec3(tx, ty, tz);
        ACTIVE.add(new Cast(center, aim, targetId, Math.max(1, ticks), Math.max(0.1F, scale), level,
                mc.level.getGameTime(), nextSeed++));
        lastScale = scale;
        lastLevel = level;
        lastTicks = ticks;
        lastTargetId = targetId;
        lastDistance = center.distanceTo(aim);
        lastBorn = mc.level.getGameTime();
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
        int blades = 0, glows = 0, shatters = 0, shards = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > cast.ticks) continue;
            casts++;
            Vec3 aim = aimPos(mc, cast);
            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            glows += drawGlows(glow, matrix, cast, age, aim, camera);
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer blade = buffers.getBuffer(BLADE_RENDER);
            blades += drawBlades(blade, matrix, cast, age, aim, camera);
            buffers.endBatch(BLADE_RENDER);

            VertexConsumer shatter = buffers.getBuffer(SHATTER_RENDER);
            shatters += drawShatters(shatter, matrix, cast, age, aim, camera);
            buffers.endBatch(SHATTER_RENDER);

            VertexConsumer shard = buffers.getBuffer(BLADE_RENDER);
            shards += drawShards(shard, matrix, cast, age, aim, camera);
            buffers.endBatch(BLADE_RENDER);
        }
        pose.popPose();
        bladesDrawn += blades;
        glowsDrawn += glows;
        shattersDrawn += shatters;
        shardsDrawn += shards;
        castsDrawn += casts;
    }

    /** The aim point follows the target entity while it lives, otherwise stays where it was at the cast. */
    private static Vec3 aimPos(Minecraft mc, Cast cast) {
        if (cast.targetId >= 0 && mc.level != null) {
            Entity e = mc.level.getEntity(cast.targetId);
            if (e != null && e.isAlive()) {
                return e.getBoundingBox().getCenter().add(0, e.getBbHeight() * 0.1D, 0);
            }
        }
        return cast.aim;
    }

    private static float launchAt(int blade) {
        return CONJURE_TICKS + blade * LAUNCH_STAGGER;
    }

    private static float landAt(int blade) {
        return launchAt(blade) + FLIGHT_TICKS;
    }

    /** Where blade k hovers in the ring around the caster at the given age. */
    private static Vec3 hoverPos(Cast cast, int blade, float age) {
        float appear = Mth.clamp((age - blade * APPEAR_STAGGER) / 2F, 0F, 1F);
        float angle = cast.seed * 0.7F + blade * ((float) Math.PI * 2F / BLADES) + age * 0.07F;
        float radius = RING_RADIUS * cast.scale * (0.72F + 0.28F * appear);
        float bob = (float) Math.sin(angle * 2F + age * 0.18F) * 0.28F * cast.scale;
        return cast.center.add(Math.cos(angle) * radius, bob, Math.sin(angle) * radius);
    }

    /** Point of blade k on its arc from the ring to the aim point. */
    private static Vec3 flightPos(Cast cast, Vec3 aim, int blade, float t) {
        Vec3 from = hoverPos(cast, blade, launchAt(blade));
        Vec3 mid = from.add(aim).scale(0.5D).add(0, 0.42D * cast.scale, 0);
        double inv = 1D - t;
        return from.scale(inv * inv).add(mid.scale(2D * inv * t)).add(aim.scale(t * t));
    }

    /** The frost gathering around the caster and a pale halo on every hovering or flying blade. */
    private static int drawGlows(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        if (age < CONJURE_TICKS + 2F) {
            float u = Mth.clamp(age / (CONJURE_TICKS + 2F), 0F, 1F);
            float alpha = 150F * (1F - u) * (1F - 0.3F * u);
            float size = (1.25F + 0.75F * u) * cast.scale;
            Vec3 pos = cast.center.subtract(cam);
            if (drawBillboard(vc, matrix, pos, size, size, 0F, 0F, 1F, 170, 224, 255, (int) alpha)) drawn++;
            if (drawBillboard(vc, matrix, pos, size * 0.45F, size * 0.45F, 0F, 0F, 1F, 240, 250, 255, (int) alpha)) drawn++;
        }
        for (int k = 0; k < BLADES; k++) {
            float launch = launchAt(k);
            float land = landAt(k);
            if (age >= k * APPEAR_STAGGER && age < launch) {
                float appear = Mth.clamp((age - k * APPEAR_STAGGER) / 2F, 0F, 1F);
                Vec3 p = hoverPos(cast, k, age).subtract(cam);
                float size = 0.50F * cast.scale * appear;
                if (drawBillboard(vc, matrix, p, size, size, 0F, 0F, 1F, 170, 224, 255, (int) (170F * appear))) drawn++;
            } else if (age >= launch && age < land) {
                float t = (age - launch) / FLIGHT_TICKS;
                Vec3 p = flightPos(cast, aim, k, Math.min(1F, t + 0.10F)).subtract(cam);
                float alpha = 190F * Mth.sin(t * (float) Math.PI);
                float size = 0.62F * cast.scale;
                if (drawBillboard(vc, matrix, p, size, size, 0F, 0F, 1F, 170, 224, 255, (int) alpha)) drawn++;
            }
        }
        return drawn;
    }

    /** The six flat ice blades: broad and horizontal while hovering, then stretched along their flight. */
    private static int drawBlades(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        float len = 1.65F * cast.scale;
        float halfWidth = len * 0.13F;
        for (int k = 0; k < BLADES; k++) {
            float launch = launchAt(k);
            float land = landAt(k);
            if (age >= k * APPEAR_STAGGER && age < launch) {
                float appear = Mth.clamp((age - k * APPEAR_STAGGER) / 2F, 0F, 1F);
                Vec3 p = hoverPos(cast, k, age).subtract(cam);
                float angle = cast.seed * 0.7F + k * ((float) Math.PI * 2F / BLADES) + age * 0.035F;
                float l = len * (0.68F + 0.32F * appear);
                if (drawHoverBlade(vc, matrix, p, angle, l, halfWidth * 1.7F,
                        235, 248, 255, (int) (248F * appear))) drawn++;
            } else if (age >= launch && age < land) {
                float t = (age - launch) / FLIGHT_TICKS;
                Vec3 pos = flightPos(cast, aim, k, t);
                Vec3 ahead = flightPos(cast, aim, k, Math.min(1F, t + 0.08F));
                Vec3 dir = ahead.subtract(pos);
                if (dir.lengthSqr() < 1.0E-8) dir = aim.subtract(cast.center);
                if (dir.lengthSqr() < 1.0E-8) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                Vec3 tip = pos.add(dir.scale(len * 0.35D)).subtract(cam);
                int alpha = (int) (250F * Mth.clamp((land - age) / 1.2F, 0F, 1F));
                if (drawBlade(vc, matrix, tip, dir, len, halfWidth, 235, 248, 255, alpha)) drawn++;
            }
        }
        return drawn;
    }

    private static boolean drawHoverBlade(VertexConsumer vc, Matrix4f matrix, Vec3 center, float angle,
                                          double length, double halfWidth, int red, int green, int blue, int alpha) {
        if (alpha < 4) return false;
        Vec3 axis = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
        Vec3 side = new Vec3(-axis.z, 0.0D, axis.x).scale(halfWidth);
        Vec3 half = axis.scale(length * 0.5D);
        Vec3 tip = center.add(half);
        Vec3 tail = center.subtract(half);
        vertex(vc, matrix, tip.add(side), 0F, 0F, red, green, blue, alpha);
        vertex(vc, matrix, tip.subtract(side), 1F, 0F, red, green, blue, alpha);
        vertex(vc, matrix, tail.subtract(side), 1F, 1F, red, green, blue, alpha);
        vertex(vc, matrix, tail.add(side), 0F, 1F, red, green, blue, alpha);
        return true;
    }

    /** Ice shatter flashes where each blade lands (8 ticks each). */
    private static int drawShatters(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        Vec3 pos = aim.subtract(cam);
        for (int k = 0; k < BLADES; k++) {
            float t = age - landAt(k);
            if (t < 0F || t >= SHATTER_TICKS) continue;
            float u = t / SHATTER_TICKS;
            float size = (0.74F + 0.52F * u) * cast.scale;
            float alpha = 240F * (1F - u) * (1F - 0.35F * u);
            float roll = 0.6F * k + cast.seed * 0.3F + 0.25F * u;
            if (drawBillboard(vc, matrix, pos, size, size, roll, 0F, 1F, 225, 245, 255, (int) alpha)) drawn++;
            if (u < 0.6F && drawBillboard(vc, matrix, pos, size * 0.42F, size * 0.42F, 0F, 0F, 1F, 245, 252, 255,
                    (int) (210F * (1F - u / 0.6F)))) drawn++;
        }
        return drawn;
    }

    /** Four small blade splinters flying outward from every landing. */
    private static int drawShards(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        for (int k = 0; k < BLADES; k++) {
            float t = age - landAt(k);
            if (t < 0F || t >= SHATTER_TICKS) continue;
            float u = t / SHATTER_TICKS;
            for (int s = 0; s < 4; s++) {
                double angle = k * 1.3D + s * (Math.PI / 2D) + cast.seed * 0.4D;
                double dist = (0.18D + 0.85D * u) * cast.scale;
                Vec3 p = aim.add(Math.cos(angle) * dist, (s - 1.5D) * 0.10D * cast.scale - 0.25D * u * u * cast.scale,
                        Math.sin(angle) * dist).subtract(cam);
                float half = 0.28F * cast.scale * (1F - 0.35F * u);
                float roll = (float) angle + u * 1.6F;
                int alpha = (int) (235F * (1F - u));
                if (drawBillboard(vc, matrix, p, half * 0.42F, half, roll, 0F, 1F, 235, 248, 255, alpha)) drawn++;
            }
        }
        return drawn;
    }

    /** A blade quad stretched along {@code dir}: texture V runs from the tip (0) to the tail (1). */
    private static boolean drawBlade(VertexConsumer vc, Matrix4f matrix, Vec3 tip, Vec3 dir, double length,
                                     double halfWidth, int r, int g, int b, int alpha) {
        if (alpha < 4) return false;
        Vec3 view = tip.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : tip.normalize();
        Vec3 side = dir.cross(view);
        if (side.lengthSqr() < 1.0E-5) side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-5) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(halfWidth);
        Vec3 tail = tip.subtract(dir.scale(length));
        vertex(vc, matrix, tip.add(side), 0F, 0F, r, g, b, alpha);
        vertex(vc, matrix, tip.subtract(side), 1F, 0F, r, g, b, alpha);
        vertex(vc, matrix, tail.subtract(side), 1F, 1F, r, g, b, alpha);
        vertex(vc, matrix, tail.add(side), 0F, 1F, r, g, b, alpha);
        return true;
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
