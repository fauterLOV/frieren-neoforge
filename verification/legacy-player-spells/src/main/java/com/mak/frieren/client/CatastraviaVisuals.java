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
 * Catastravia barrage, drawn in the level pass when the server reports a cast.
 *
 * The anime scene (episode 21) shows a wide ring of golden-white four-pointed
 * stars lighting up around Denken, then every star dropping on the target as
 * an arrow of light and bursting in a four-pointed flash. All art is reworked
 * from Iron's Spells assets (see tools/spell_textures.py):
 * {@code catastravia_star.png} is Iron's white {@code lens_flare.png} cross
 * enlarged with a rotated second cross, a golden core from
 * {@code guiding_bolt/guiding_bolt.png} and a halo from
 * {@code ray/ribbon_glow.png}; {@code catastravia_arrow.png} is a golden arrow
 * with the ribbon falloff across its width; {@code catastravia_burst.png} is
 * the stretched lens_flare flash; {@code catastravia_glow.png} and
 * {@code catastravia_ring.png} are a warm halo and a shockwave ring.
 *
 * Timeline (28 ticks): star k = 0..arrows-1 flashes into a broad ground-level
 * ring around the caster, leaves at tick 4 + 2k and reaches the target 4 ticks later (ticks 8,
 * 10, 12, 14, 16, 18, 20); each landing flashes a burst for 9 ticks, throws a
 * shockwave ring and four star sparks, and after the last arrow a larger final
 * burst closes the barrage. No vanilla particles.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class CatastraviaVisuals {
    private static final ResourceLocation STAR_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/catastravia_star.png");
    private static final ResourceLocation ARROW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/catastravia_arrow.png");
    private static final ResourceLocation BURST_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/catastravia_burst.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/catastravia_glow.png");
    private static final ResourceLocation RING_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/catastravia_ring.png");
    private static final RenderType STAR_RENDER = RenderType.entityTranslucentEmissive(STAR_TEX);
    private static final RenderType ARROW_RENDER = RenderType.entityTranslucentEmissive(ARROW_TEX);
    private static final RenderType BURST_RENDER = RenderType.entityTranslucentEmissive(BURST_TEX);
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType RING_RENDER = RenderType.entityTranslucentEmissive(RING_TEX);

    /** Mirrors {@code Catastravia.FIRST_HIT_TICKS}, {@code STAGGER_TICKS} and the flight time. */
    private static final float LAUNCH_BASE = 4F;
    private static final float LAUNCH_STAGGER = 2F;
    private static final float FLIGHT_TICKS = 4F;
    private static final float CONJURE_TICKS = 5F;
    private static final float BURST_TICKS = 9F;
    private static final float RING_TICKS = 10F;
    private static final float SPARK_TICKS = 7F;
    private static final float FINAL_TICKS = 12F;
    private static final float RING_RADIUS = 2.3F;
    private static final float RING_HEIGHT = -0.80F;
    private static final float APPEAR_STAGGER = 0.55F;

    private static final class Cast {
        final Vec3 center;
        final Vec3 aim;
        final int targetId;
        final int arrows;
        final int ticks;
        final float radius;
        final float scale;
        final int level;
        final long born;
        final int seed;

        Cast(Vec3 center, Vec3 aim, int targetId, int arrows, int ticks, float radius, float scale, int level,
             long born, int seed) {
            this.center = center;
            this.aim = aim;
            this.targetId = targetId;
            this.arrows = arrows;
            this.ticks = ticks;
            this.radius = radius;
            this.scale = scale;
            this.level = level;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int starsDrawn;
    public static int arrowsDrawn;
    public static int burstsDrawn;
    public static int ringsDrawn;
    public static int sparksDrawn;
    public static int castsDrawn;

    /** Geometry of the most recent barrage; the smoke test compares it with the server. */
    public static volatile float lastScale = 1F;
    public static volatile int lastLevel = 1;
    public static volatile int lastTicks = 28;
    public static volatile int lastTargetId = -1;
    public static volatile int lastArrows = 0;
    public static volatile float lastRadius = 0F;
    public static volatile double lastDistance = 0D;
    /** Level game time when the most recent barrage arrived; the smoke test times its frames from it. */
    public static volatile long lastBorn = -1L;

    private CatastraviaVisuals() {}

    /** Called on the client when {@code frieren:catastravia_fx} arrives. */
    public static void add(double cx, double cy, double cz, double tx, double ty, double tz,
                           int targetId, int arrows, int ticks, float radius, float scale, int level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 center = new Vec3(cx, cy, cz);
        Vec3 aim = new Vec3(tx, ty, tz);
        ACTIVE.add(new Cast(center, aim, targetId, Math.max(1, arrows), Math.max(1, ticks),
                Math.max(0.5F, radius), Math.max(0.1F, scale), level, mc.level.getGameTime(), nextSeed++));
        lastScale = scale;
        lastLevel = level;
        lastTicks = ticks;
        lastTargetId = targetId;
        lastArrows = arrows;
        lastRadius = radius;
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
        int stars = 0, arrows = 0, bursts = 0, rings = 0, sparks = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > cast.ticks) continue;
            casts++;
            Vec3 aim = aimPos(mc, cast);
            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            drawGlows(glow, matrix, cast, age, aim, camera);
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer star = buffers.getBuffer(STAR_RENDER);
            stars += drawStars(star, matrix, cast, age, camera);
            buffers.endBatch(STAR_RENDER);

            VertexConsumer arrow = buffers.getBuffer(ARROW_RENDER);
            arrows += drawArrows(arrow, matrix, cast, age, aim, camera);
            buffers.endBatch(ARROW_RENDER);

            VertexConsumer burst = buffers.getBuffer(BURST_RENDER);
            bursts += drawBursts(burst, matrix, cast, age, aim, camera);
            buffers.endBatch(BURST_RENDER);

            VertexConsumer ring = buffers.getBuffer(RING_RENDER);
            rings += drawRings(ring, matrix, cast, age, aim, camera);
            buffers.endBatch(RING_RENDER);

            VertexConsumer spark = buffers.getBuffer(STAR_RENDER);
            sparks += drawSparks(spark, matrix, cast, age, aim, camera);
            buffers.endBatch(STAR_RENDER);
        }
        pose.popPose();
        starsDrawn += stars;
        arrowsDrawn += arrows;
        burstsDrawn += bursts;
        ringsDrawn += rings;
        sparksDrawn += sparks;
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

    private static float launchAt(int star) {
        return LAUNCH_BASE + star * LAUNCH_STAGGER;
    }

    private static float landAt(int star) {
        return launchAt(star) + FLIGHT_TICKS;
    }

    /** Where star k hovers in the ring above the caster at the given age. */
    private static Vec3 hoverPos(Cast cast, int star, float age) {
        float appear = Mth.clamp((age - star * APPEAR_STAGGER) / 1.6F, 0F, 1F);
        float angle = cast.seed * 0.9F + star * ((float) Math.PI * 2F / cast.arrows) + age * 0.05F;
        float radius = RING_RADIUS * cast.scale * (0.78F + 0.22F * appear);
        float bob = (float) Math.sin(age * 0.18F + star * 1.3F) * 0.06F * cast.scale;
        return cast.center.add(Math.cos(angle) * radius,
                (RING_HEIGHT + 0.15F) * cast.scale + bob, Math.sin(angle) * radius);
    }

    /** Point of arrow k on its arc from the ring down to the aim point. */
    private static Vec3 flightPos(Cast cast, Vec3 aim, int star, float t) {
        Vec3 from = hoverPos(cast, star, launchAt(star));
        Vec3 mid = from.add(aim).scale(0.5D).add(0, 0.55D * cast.scale, 0);
        double inv = 1D - t;
        return from.scale(inv * inv).add(mid.scale(2D * inv * t)).add(aim.scale(t * t));
    }

    /** Warm halo on the gathering stars, in flight and a soft bloom around the caster's ring. */
    private static void drawGlows(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        if (age < CONJURE_TICKS + 2F) {
            float u = Mth.clamp(age / (CONJURE_TICKS + 2F), 0F, 1F);
            float alpha = 135F * (1F - u) * (1F - 0.3F * u);
            float size = (1.5F + 1.0F * u) * cast.scale;
            Vec3 pos = cast.center.add(0, RING_HEIGHT * cast.scale, 0).subtract(cam);
            drawBillboard(vc, matrix, pos, size, size, 0F, 0F, 1F, 255, 214, 128, (int) alpha);
        }
        for (int k = 0; k < cast.arrows; k++) {
            float launch = launchAt(k);
            float land = landAt(k);
            if (age >= k * APPEAR_STAGGER && age < launch) {
                float appear = Mth.clamp((age - k * APPEAR_STAGGER) / 1.6F, 0F, 1F);
                Vec3 p = hoverPos(cast, k, age).subtract(cam);
                float size = 0.62F * cast.scale * appear;
                drawBillboard(vc, matrix, p, size, size, 0F, 0F, 1F, 255, 222, 140, (int) (165F * appear));
            } else if (age >= launch && age < land) {
                float t = (age - launch) / FLIGHT_TICKS;
                Vec3 p = flightPos(cast, aim, k, Math.min(1F, t + 0.10F)).subtract(cam);
                float alpha = 185F * Mth.sin(t * (float) Math.PI);
                float size = 0.60F * cast.scale;
                drawBillboard(vc, matrix, p, size, size, 0F, 0F, 1F, 255, 222, 140, (int) alpha);
            }
        }
    }

    /** The four-pointed stars hovering above the caster, then shooting off as arrows. */
    private static int drawStars(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        for (int k = 0; k < cast.arrows; k++) {
            float launch = launchAt(k);
            if (age < k * APPEAR_STAGGER || age >= launch) continue;
            float appear = Mth.clamp((age - k * APPEAR_STAGGER) / 1.6F, 0F, 1F);
            Vec3 p = hoverPos(cast, k, age).subtract(cam);
            float half = 0.62F * cast.scale * (0.55F + 0.45F * appear);
            float roll = 0.22F * Mth.sin(age * 0.22F + k * 1.1F);
            int alpha = (int) (250F * appear);
            if (drawBillboard(vc, matrix, p, half, half, roll, 0F, 1F, 255, 240, 190, alpha)) drawn++;
            if (drawBillboard(vc, matrix, p, half * 0.55F, half * 0.55F, roll + 0.4F, 0F, 1F, 255, 252, 232,
                    Math.min(255, alpha + 5))) drawn++;
        }
        return drawn;
    }

    /** Arrows of light stretched along their flight from the star ring to the target. */
    private static int drawArrows(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        float len = 1.9F * cast.scale;
        float halfWidth = len * 0.14F;
        for (int k = 0; k < cast.arrows; k++) {
            float launch = launchAt(k);
            float land = landAt(k);
            if (age < launch || age >= land) continue;
            float t = (age - launch) / FLIGHT_TICKS;
            Vec3 pos = flightPos(cast, aim, k, t);
            Vec3 ahead = flightPos(cast, aim, k, Math.min(1F, t + 0.08F));
            Vec3 dir = ahead.subtract(pos);
            if (dir.lengthSqr() < 1.0E-8) dir = aim.subtract(cast.center);
            if (dir.lengthSqr() < 1.0E-8) dir = new Vec3(0, 0, 1);
            dir = dir.normalize();
            Vec3 tip = pos.add(dir.scale(len * 0.35D)).subtract(cam);
            int alpha = (int) (250F * Mth.clamp((land - age) / 1.0F, 0F, 1F));
            if (drawBlade(vc, matrix, tip, dir, len, halfWidth, 255, 236, 176, alpha)) drawn++;
        }
        return drawn;
    }

    /** Four-pointed bursts where the arrows land, plus one larger closing burst after the last arrow. */
    private static int drawBursts(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        Vec3 pos = aim.subtract(cam);
        for (int k = 0; k < cast.arrows; k++) {
            float t = age - landAt(k);
            if (t < 0F || t >= BURST_TICKS) continue;
            float u = t / BURST_TICKS;
            float size = (0.85F + 0.95F * u) * cast.scale;
            float alpha = 250F * (float) Math.pow(1F - u, 1.2);
            float roll = 0.35F * k + cast.seed * 0.3F + 0.18F * u;
            if (drawBillboard(vc, matrix, pos, size, size, roll, 0F, 1F, 255, 236, 176, (int) alpha)) drawn++;
            if (u < 0.5F && drawBillboard(vc, matrix, pos, size * 0.45F, size * 0.45F, roll + 0.5F, 0F, 1F,
                    255, 250, 225, (int) (225F * (1F - u / 0.5F)))) drawn++;
        }
        float finalAt = landAt(cast.arrows - 1);
        float tf = age - finalAt;
        if (tf >= 0F && tf < FINAL_TICKS) {
            float u = tf / FINAL_TICKS;
            float size = (1.55F + 1.55F * u) * cast.scale;
            float alpha = 255F * (1F - u) * (1F - 0.25F * u);
            float roll = cast.seed * 0.2F + 0.15F * u;
            if (drawBillboard(vc, matrix, pos, size, size, roll, 0F, 1F, 255, 244, 200, (int) alpha)) drawn++;
            if (u < 0.55F && drawBillboard(vc, matrix, pos, size * 0.42F, size * 0.42F, roll + 0.6F, 0F, 1F,
                    255, 252, 236, (int) (240F * (1F - u / 0.55F)))) drawn++;
        }
        return drawn;
    }

    /** Expanding shockwave ring around each landing. */
    private static int drawRings(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        Vec3 pos = aim.subtract(cam);
        for (int k = 0; k < cast.arrows; k++) {
            float t = age - landAt(k);
            if (t < 0F || t >= RING_TICKS) continue;
            float u = t / RING_TICKS;
            // The ring texture is an annulus at 0.72 of the quad half-size: scale it so the ring reaches the blast radius.
            float half = (0.55F + (cast.radius * 1.38F - 0.55F) * u) * cast.scale;
            float alpha = 215F * (1F - u) * (1F - 0.25F * u);
            if (drawBillboard(vc, matrix, pos, half, half, 0F, 0F, 1F, 255, 228, 152, (int) alpha)) drawn++;
        }
        float tf = age - landAt(cast.arrows - 1);
        if (tf >= 0F && tf < FINAL_TICKS + 2F) {
            float u = tf / (FINAL_TICKS + 2F);
            float half = (0.7F + (cast.radius * 1.9F - 0.7F) * u) * cast.scale;
            float alpha = 230F * (1F - u);
            if (drawBillboard(vc, matrix, pos, half, half, 0F, 0F, 1F, 255, 236, 176, (int) alpha)) drawn++;
        }
        return drawn;
    }

    /** Four small star sparks thrown outward from every landing. */
    private static int drawSparks(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        for (int k = 0; k < cast.arrows; k++) {
            float t = age - landAt(k);
            if (t < 0F || t >= SPARK_TICKS) continue;
            float u = t / SPARK_TICKS;
            for (int s = 0; s < 4; s++) {
                double angle = k * 1.1D + s * (Math.PI / 2D) + cast.seed * 0.5D;
                double dist = (0.30D + 0.95D * u) * cast.radius;
                double lift = 0.55D * u * (1D - u) * cast.radius;
                Vec3 p = aim.add(Math.cos(angle) * dist, lift, Math.sin(angle) * dist).subtract(cam);
                float half = 0.24F * cast.scale * (1F - 0.35F * u);
                float roll = (float) angle + u * 1.4F;
                int alpha = (int) (240F * (1F - u));
                if (drawBillboard(vc, matrix, p, half, half, roll, 0F, 1F, 255, 240, 190, alpha)) drawn++;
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
