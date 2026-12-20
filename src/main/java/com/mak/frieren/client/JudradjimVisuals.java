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
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Judradjim's violet lightning fan, drawn in the level pass when the server
 * reports a cast.
 *
 * Every arc is a jagged ribbon of reworked Iron's electric-beam art: a
 * white-pink core on {@code judradjim_bolt.png} (from {@code electric_beams/beam_1.png}),
 * a wide violet aura on {@code judradjim_glow.png}, and a radial impact flash
 * on {@code judradjim_flash.png}. The joints of each bolt are re-rolled every
 * other tick so the arcs crackle and flicker like in episode 25; no vanilla
 * particle sprites are involved.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class JudradjimVisuals {
    private static final ResourceLocation BOLT_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/judradjim_bolt.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/judradjim_glow.png");
    private static final ResourceLocation FLASH_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/judradjim_flash.png");
    private static final RenderType BOLT_RENDER = RenderType.entityTranslucentEmissive(BOLT_TEX);
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType FLASH_RENDER = RenderType.entityTranslucentEmissive(FLASH_TEX);

    private static final int LIFE = 11;
    private static final int JAGGED = 7;

    private static final class Arc {
        final Vec3 start;
        final Vec3 end;

        Arc(Vec3 start, Vec3 end) {
            this.start = start;
            this.end = end;
        }
    }

    private static final class Cast {
        final Arc[] arcs;
        final long born;
        final int seed;

        Cast(Arc[] arcs, long born, int seed) {
            this.arcs = arcs;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = new ArrayList<>();
    private static int nextSeed = 1;

    /** Lightning arcs drawn so far; the client smoke test uses it to prove the pass ran. */
    public static int boltsDrawn;
    public static int castsDrawn;

    private JudradjimVisuals() {}

    /** Called on the client when {@code frieren:judradjim_fx} arrives. */
    public static void addCast(float[] segments) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || segments.length < 6) return;
        int count = segments.length / 6;
        Arc[] arcs = new Arc[count];
        for (int i = 0; i < count; i++) {
            int o = i * 6;
            arcs[i] = new Arc(new Vec3(segments[o], segments[o + 1], segments[o + 2]),
                    new Vec3(segments[o + 3], segments[o + 4], segments[o + 5]));
        }
        ACTIVE.add(new Cast(arcs, mc.level.getGameTime(), nextSeed++));
        while (ACTIVE.size() > 16) ACTIVE.remove(0);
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
        ACTIVE.removeIf(c -> now - c.born > LIFE);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int bolts = 0;
        int casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = Math.max(0F, (now - cast.born) + partial);
            if (age > LIFE) continue;
            casts++;
            // The buffer source shares one arena between render types: draw and
            // flush the aura, the core and the impact flash one after another.
            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            for (Arc arc : cast.arcs) drawRibbon(glow, matrix, arc, age, camera, cast.seed, true);
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer core = buffers.getBuffer(BOLT_RENDER);
            for (Arc arc : cast.arcs) {
                drawRibbon(core, matrix, arc, age, camera, cast.seed, false);
                bolts++;
            }
            buffers.endBatch(BOLT_RENDER);

            VertexConsumer flash = buffers.getBuffer(FLASH_RENDER);
            for (Arc arc : cast.arcs) drawFlash(flash, matrix, arc, age, camera);
            buffers.endBatch(FLASH_RENDER);
        }
        pose.popPose();
        boltsDrawn += bolts;
        castsDrawn += casts;
    }

    /** One jagged bolt ribbon: a camera-facing strip split into jittered joints. */
    private static void drawRibbon(VertexConsumer vc, Matrix4f matrix, Arc arc, float age, Vec3 camera,
                                   int seed, boolean glow) {
        Vec3 a = arc.start.subtract(camera);
        Vec3 b = arc.end.subtract(camera);
        Vec3 delta = b.subtract(a);
        double length = delta.length();
        if (length < 0.05) return;
        Vec3 dir = delta.scale(1.0 / length);
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 view = mid.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : mid.normalize();
        Vec3 side = dir.cross(view);
        if (side.lengthSqr() < 1.0E-6) side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        int tick = (int) (age / 2.0F);
        float fade = 1.0F - Mth.clamp((age - 6.0F) / (LIFE - 6.0F), 0.0F, 1.0F);
        float flicker = 0.74F + 0.26F * hash(seed, tick, 7);
        int alpha = (int) ((glow ? 185 : 255) * fade * flicker);
        if (alpha < 6) return;

        float half = glow ? 0.44F : 0.105F;
        int red = glow ? 190 : 255;
        int green = glow ? 130 : 240;
        int blue = 255;
        float amp = Math.min(0.62F, (float) length * 0.10F) * (glow ? 0.7F : 1.0F);
        Vec3 prev = a;
        float v0 = age * 0.12F;
        for (int i = 1; i <= JAGGED; i++) {
            float t = i / (float) JAGGED;
            Vec3 p = a.add(delta.scale(t));
            if (i < JAGGED) {
                float j = (hash(seed + i * 31, tick, 3) - 0.5F) * 2.0F * amp;
                float j2 = (hash(seed + i * 17, tick, 5) - 0.5F) * amp * 0.4F;
                p = p.add(side.scale(j)).add(up.scale(j2));
            }
            float v1 = v0 + (float) (length / JAGGED) * 0.9F;
            Vec3 pA = prev.add(side.scale(half));
            Vec3 pB = prev.subtract(side.scale(half));
            Vec3 qA = p.add(side.scale(half));
            Vec3 qB = p.subtract(side.scale(half));
            quad(vc, matrix, pA, 0F, v0, pB, 1F, v0, qB, 1F, v1, qA, 0F, v1, red, green, blue, alpha);
            prev = p;
            v0 = v1;
        }
    }

    /** Radial impact flash at the end of an arc. */
    private static void drawFlash(VertexConsumer vc, Matrix4f matrix, Arc arc, float age, Vec3 camera) {
        Vec3 c = arc.end.subtract(camera);
        float fade = 1.0F - Mth.clamp(age / 8.0F, 0.0F, 1.0F);
        int alpha = (int) (255 * fade * fade);
        if (alpha < 6) return;
        Vec3 view = c.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.normalize();
        Vec3 r = new Vec3(0, 1, 0).cross(view);
        if (r.lengthSqr() < 1.0E-5) r = new Vec3(1, 0, 0);
        r = r.normalize();
        Vec3 u = view.cross(r).normalize();
        float size = 0.75F + 0.26F * age;
        Vec3 p0 = c.subtract(r.scale(size)).subtract(u.scale(size));
        Vec3 p1 = c.add(r.scale(size)).subtract(u.scale(size));
        Vec3 p2 = c.add(r.scale(size)).add(u.scale(size));
        Vec3 p3 = c.subtract(r.scale(size)).add(u.scale(size));
        quad(vc, matrix, p0, 0F, 1F, p1, 1F, 1F, p2, 1F, 0F, p3, 0F, 0F, 235, 205, 255, alpha);
    }

    private static void quad(VertexConsumer vc, Matrix4f matrix,
                             Vec3 p0, float u0, float v0,
                             Vec3 p1, float u1, float v1,
                             Vec3 p2, float u2, float v2,
                             Vec3 p3, float u3, float v3,
                             int red, int green, int blue, int alpha) {
        vertex(vc, matrix, p0, u0, v0, red, green, blue, alpha);
        vertex(vc, matrix, p1, u1, v1, red, green, blue, alpha);
        vertex(vc, matrix, p2, u2, v2, red, green, blue, alpha);
        vertex(vc, matrix, p3, u3, v3, red, green, blue, alpha);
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

    private static float hash(int seed, int index, int salt) {
        int h = seed * 374761393 + index * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7fffffff) / (float) 0x7fffffff;
    }
}
