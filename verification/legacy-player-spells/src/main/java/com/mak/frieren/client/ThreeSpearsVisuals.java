package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.ThreeSpearsFxPayload;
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
 * Three Spears of the Goddess volley, drawn in the level pass when the server
 * reports a cast.
 *
 * The anime scene (episode 15) shows golden light gathering in Sein's hands and
 * three long golden-white spears streaking diagonally into the Chaos Flower,
 * each landing in a short golden star-flash. All art is reworked from Iron's
 * Spells assets (see tools/spell_textures.py): {@code three_spears_spear.png}
 * is a long leaf-headed spear built from the {@code ray/ribbon_glow.png}
 * falloff, {@code three_spears_glow.png} is a golden halo from the same
 * profile, {@code three_spears_burst.png} is Iron's {@code lens_flare.png}
 * recoloured gold inside that halo.
 *
 * Timeline (26 ticks): the hand glow flashes over the first 6 ticks; spears
 * k = 0, 1, 2 leave the hand at ticks 0, 3, 6 from a left/centre/right fan and
 * reach the target 4 ticks later (ticks 4, 7, 10); each landing flashes a
 * golden star on the target for 8 ticks; everything fades by tick 26. No
 * vanilla particles are used.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ThreeSpearsVisuals {
    private static final ResourceLocation SPEAR_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/three_spears_spear.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/three_spears_glow.png");
    private static final ResourceLocation BURST_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/three_spears_burst.png");
    private static final RenderType SPEAR_RENDER = RenderType.entityTranslucentEmissive(SPEAR_TEX);
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType BURST_RENDER = RenderType.entityTranslucentEmissive(BURST_TEX);

    /** Mirrors {@code ThreeSpears.SPEAR_COUNT}, {@code STAGGER_TICKS} and {@code FIRST_HIT_TICKS}. */
    private static final int SPEARS = 3;
    private static final float LAUNCH_STAGGER = 3F;
    private static final float FLIGHT_TICKS = 4F;
    private static final float BURST_TICKS = 8F;

    private static final class Cast {
        final Vec3 origin;
        final Vec3 aim;
        final int targetId;
        final int ticks;
        final float scale;
        final int level;
        final long born;
        final int seed;

        Cast(Vec3 origin, Vec3 aim, int targetId, int ticks, float scale, int level, long born, int seed) {
            this.origin = origin;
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
    public static int spearsDrawn;
    public static int glowsDrawn;
    public static int burstsDrawn;
    public static int castsDrawn;

    /** Geometry of the most recent volley; the smoke test compares it with the server. */
    public static volatile float lastScale = 1F;
    public static volatile int lastLevel = 1;
    public static volatile int lastTicks = 26;
    public static volatile int lastTargetId = -1;
    public static volatile double lastDistance = 0D;
    /** Level game time when the most recent volley arrived; the smoke test times its frames from it. */
    public static volatile long lastBorn = -1L;

    private ThreeSpearsVisuals() {}

    /** Called on the client when {@code frieren:three_spears_fx} arrives. */
    public static void add(double ox, double oy, double oz, double tx, double ty, double tz,
                           int targetId, int ticks, float scale, int level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 origin = new Vec3(ox, oy, oz);
        Vec3 aim = new Vec3(tx, ty, tz);
        ACTIVE.add(new Cast(origin, aim, targetId, Math.max(1, ticks), Math.max(0.1F, scale), level,
                mc.level.getGameTime(), nextSeed++));
        lastScale = scale;
        lastLevel = level;
        lastTicks = ticks;
        lastTargetId = targetId;
        lastDistance = origin.distanceTo(aim);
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
        int spears = 0, glows = 0, bursts = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > cast.ticks) continue;
            casts++;
            Vec3 aim = aimPos(mc, cast);
            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            glows += drawGlows(glow, matrix, cast, age, aim, camera);
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer spear = buffers.getBuffer(SPEAR_RENDER);
            spears += drawSpears(spear, matrix, cast, age, aim, camera);
            buffers.endBatch(SPEAR_RENDER);

            VertexConsumer burst = buffers.getBuffer(BURST_RENDER);
            bursts += drawBursts(burst, matrix, cast, age, aim, camera);
            buffers.endBatch(BURST_RENDER);
        }
        pose.popPose();
        spearsDrawn += spears;
        glowsDrawn += glows;
        burstsDrawn += bursts;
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

    /** The golden gathering of light in the caster's hand (ticks 0-6) and a soft halo on each spear head. */
    private static int drawGlows(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        if (age < 6F) {
            float u = age / 6F;
            float grow = 0.55F + 0.45F * u;
            float alpha = 235F * (1F - u) * (1F - u);
            Vec3 pos = cast.origin.subtract(cam);
            float size = 1.35F * cast.scale * grow;
            if (drawBillboard(vc, matrix, pos, size, size, 0F, 0F, 1F, 255, 214, 118, (int) alpha)) drawn++;
            if (drawBillboard(vc, matrix, pos, size * 0.5F, size * 0.5F, 0F, 0F, 1F, 255, 250, 228, (int) alpha)) drawn++;
        }
        for (int k = 0; k < SPEARS; k++) {
            float start = k * LAUNCH_STAGGER;
            float land = start + FLIGHT_TICKS;
            if (age < start || age >= land) continue;
            float t = (age - start) / FLIGHT_TICKS;
            Vec3 p = flightPos(cast, aim, k, Math.min(1F, t + 0.14F)).subtract(cam);
            float alpha = 180F * Mth.sin(t * (float) Math.PI);
            float size = 0.8F * cast.scale;
            if (drawBillboard(vc, matrix, p, size, size, 0F, 0F, 1F, 255, 222, 132, (int) alpha)) drawn++;
        }
        return drawn;
    }

    /** The three spears: long golden shafts stretched along their velocity, tip first. */
    private static int drawSpears(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        for (int k = 0; k < SPEARS; k++) {
            float start = k * LAUNCH_STAGGER;
            float land = start + FLIGHT_TICKS;
            if (age < start || age >= land) continue;
            float t = (age - start) / FLIGHT_TICKS;
            Vec3 pos = flightPos(cast, aim, k, t);
            Vec3 ahead = flightPos(cast, aim, k, Math.min(1F, t + 0.08F));
            Vec3 dir = ahead.subtract(pos);
            if (dir.lengthSqr() < 1.0E-8) dir = aim.subtract(cast.origin);
            if (dir.lengthSqr() < 1.0E-8) dir = new Vec3(0, 0, 1);
            dir = dir.normalize();
            float len = 3.0F * cast.scale;
            float halfWidth = 0.32F * cast.scale;
            // the head leads the point by a third of the length, the shaft trails behind
            Vec3 tip = pos.add(dir.scale(len * 0.35D)).subtract(cam);
            int alpha = (int) (250F * Mth.clamp((land - age) / 1.2F, 0F, 1F));
            if (drawSpear(vc, matrix, tip, dir, len, halfWidth, 255, 250, 228, alpha)) drawn++;
        }
        return drawn;
    }

    /** Golden star-flashes where each spear lands (8 ticks each). */
    private static int drawBursts(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 aim, Vec3 cam) {
        int drawn = 0;
        Vec3 pos = aim.subtract(cam);
        for (int k = 0; k < SPEARS; k++) {
            float land = k * LAUNCH_STAGGER + FLIGHT_TICKS;
            float t = age - land;
            if (t < 0F || t >= BURST_TICKS) continue;
            float u = t / BURST_TICKS;
            float size = (0.95F + 0.70F * u) * cast.scale;
            float alpha = 245F * (1F - u) * (1F - 0.35F * u);
            float roll = 0.5F * k + cast.seed * 0.3F + 0.25F * u;
            if (drawBillboard(vc, matrix, pos, size, size, roll, 0F, 1F, 255, 236, 176, (int) alpha)) drawn++;
            if (u < 0.65F && drawBillboard(vc, matrix, pos, size * 0.52F, size * 0.52F, 0F, 0F, 1F, 255, 252, 232,
                    (int) (240F * (1F - u / 0.65F)))) drawn++;
        }
        return drawn;
    }

    /**
     * Point of spear k along its flight: a quadratic arc from a fan offset around
     * the raised hand to the aim point, bowing slightly upward and outward.
     */
    private static Vec3 flightPos(Cast cast, Vec3 aim, int k, float t) {
        Vec3 toAim = aim.subtract(cast.origin);
        Vec3 fwd = toAim.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : toAim.normalize();
        Vec3 right = fwd.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(fwd).normalize();
        double side = (k - 1) * 0.42D * cast.scale;
        double lift = (k == 1 ? 0.12D : -0.10D + 0.06D * k) * cast.scale;
        Vec3 from = cast.origin.add(right.scale(side)).add(up.scale(lift)).add(fwd.scale(k == 1 ? 0.0D : 0.12D));
        Vec3 mid = from.add(aim).scale(0.5D).add(up.scale(0.32D * cast.scale)).add(right.scale(side * 0.8D));
        double inv = 1D - t;
        return from.scale(inv * inv).add(mid.scale(2D * inv * t)).add(aim.scale(t * t));
    }

    /** A spear quad stretched along {@code dir}: texture V runs from the tip (0) to the tail (1). */
    private static boolean drawSpear(VertexConsumer vc, Matrix4f matrix, Vec3 tip, Vec3 dir, double length,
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
