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
 * The flower field blooming outward from the caster's feet, drawn in the level
 * pass when the server reports a cast.
 *
 * A low ring of {@code flower_wave.png} (the soft cross-section of Iron's
 * {@code ray/ribbon_glow.png}, tinted pink-gold) rolls over the ground at the
 * same speed as the server places the flowers. Petals of {@code flower_petal.png}
 * (a petal reshaped from the crescent alpha of Iron's {@code blood_slash/slash.png})
 * wait on the ground until the front reaches them, then peel off, swirl and fade
 * upward. No vanilla particle sprites are involved.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class FlowerFieldVisuals {
    private static final ResourceLocation WAVE_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/flower_wave.png");
    private static final ResourceLocation PETAL_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/flower_petal.png");
    private static final RenderType WAVE_RENDER = RenderType.entityTranslucentEmissive(WAVE_TEX);
    private static final RenderType PETAL_RENDER = RenderType.entityTranslucentEmissive(PETAL_TEX);

    /** How long the petals keep drifting after the bloom wave has reached the edge. */
    private static final int LINGER = 60;
    private static final int RING_SEGMENTS = 64;
    private static final int MAX_PETALS = 320;

    private static final class Field {
        final double x;
        final double y;
        final double z;
        final float radius;
        final float phase;
        final int ticks;
        final long born;
        final int seed;

        Field(double x, double y, double z, float radius, float phase, int ticks, long born, int seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.phase = phase;
            this.ticks = ticks;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Field> ACTIVE = new ArrayList<>();
    private static int nextSeed = 1;

    /** Ground rings and petals emitted so far; the client smoke test uses them to prove the pass ran. */
    public static int wavesDrawn;
    public static int petalsDrawn;

    private FlowerFieldVisuals() {}

    /** Called on the client when {@code frieren:flower_field_fx} arrives. */
    public static void add(double x, double y, double z, float radius, float phase, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ACTIVE.add(new Field(x, y, z, Math.max(1.0F, radius), phase, Math.max(1, ticks),
                mc.level.getGameTime(), nextSeed++));
        while (ACTIVE.size() > 8) ACTIVE.remove(0);
    }

    public static int activeFields() {
        return ACTIVE.size();
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(f -> now - f.born > f.ticks + LINGER + 2);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int waves = 0;
        int petals = 0;
        for (Field field : new ArrayList<>(ACTIVE)) {
            float age = Math.max(0.0F, (now - field.born) + partial);
            if (age > field.ticks + LINGER) continue;
            // The buffer source shares one arena between render types: fetch, fill and
            // flush each layer before asking for the next one.
            VertexConsumer wave = buffers.getBuffer(WAVE_RENDER);
            waves += drawWave(wave, matrix, field, age, camera);
            buffers.endBatch(WAVE_RENDER);

            VertexConsumer petal = buffers.getBuffer(PETAL_RENDER);
            petals += drawPetals(petal, matrix, field, age, camera);
            buffers.endBatch(PETAL_RENDER);
        }
        pose.popPose();
        wavesDrawn += waves;
        petalsDrawn += petals;
    }

    /** Draws the ground ring at the wave front; returns how many rings were emitted. */
    private static int drawWave(VertexConsumer vc, Matrix4f matrix, Field field, float age, Vec3 camera) {
        float fade = 1.0F - Mth.clamp((age - field.ticks) / 10.0F, 0.0F, 1.0F);
        float grow = Mth.clamp(age / 2.0F, 0.0F, 1.0F);
        int alpha = (int) (205.0F * fade * grow);
        if (alpha < 6) return 0;
        float reach = field.radius * Mth.clamp(age / field.ticks, 0.0F, 1.0F);
        if (reach < 0.15F) return 0;
        Vec3 centre = new Vec3(field.x, field.y, field.z).subtract(camera);
        // Main front: a soft strip centred on the wave radius, lying on the grass.
        ring(vc, matrix, centre, reach, 0.34F, 255, 214, 230, (int) (alpha * 0.72F), field.radius);
        // A thinner echo trailing behind the front gives the wave some thickness.
        float trail = reach - 0.72F;
        if (trail > 0.35F) ring(vc, matrix, centre, trail, 0.20F, 255, 188, 218, (int) (alpha * 0.34F), field.radius);
        return 1;
    }

    /**
     * One horizontal ring strip. U runs across the strip so the ribbon-glow
     * falloff fades both edges; V stays at the bright middle of the texture.
     * Segment count follows the radius so a wide field keeps a round edge.
     */
    private static void ring(VertexConsumer vc, Matrix4f matrix, Vec3 centre, float radius, float halfWidth,
                             int red, int green, int blue, int alpha, float fieldRadius) {
        float inner = Math.max(0.0F, radius - halfWidth);
        float outer = radius + halfWidth;
        float y = (float) centre.y + 0.035F;
        float cx = (float) centre.x;
        float cz = (float) centre.z;
        int segments = Mth.clamp(Math.round(fieldRadius * 16.0F), 72, 320);
        float prevSin = 0.0F;
        float prevCos = 1.0F;
        for (int i = 1; i <= segments; i++) {
            float angle = (float) (Math.PI * 2.0 * i / segments);
            float sin = (float) Math.sin(angle);
            float cos = (float) Math.cos(angle);
            vertex(vc, matrix, cx + prevCos * inner, y, cz + prevSin * inner, 0.0F, 0.5F, red, green, blue, alpha);
            vertex(vc, matrix, cx + prevCos * outer, y, cz + prevSin * outer, 1.0F, 0.5F, red, green, blue, alpha);
            vertex(vc, matrix, cx + cos * outer, y, cz + sin * outer, 1.0F, 0.5F, red, green, blue, alpha);
            vertex(vc, matrix, cx + cos * inner, y, cz + sin * inner, 0.0F, 0.5F, red, green, blue, alpha);
            prevSin = sin;
            prevCos = cos;
        }
    }

    /** Deterministic petals scattered over the whole disk; returns how many quads were emitted. */
    private static int drawPetals(VertexConsumer vc, Matrix4f matrix, Field field, float age, Vec3 camera) {
        int count = Mth.clamp(Math.round(field.radius * field.radius * 2.0F), 32, MAX_PETALS);
        int drawn = 0;
        for (int i = 0; i < count; i++) {
            float h1 = hash(field.seed, i, 1);
            float h2 = hash(field.seed, i, 2);
            float h3 = hash(field.seed, i, 3);
            float h4 = hash(field.seed, i, 4);
            float h5 = hash(field.seed, i, 5);
            // Uniform over the disk: most petals wait near the edge until the wave arrives.
            float rho = field.radius * (float) Math.sqrt((i + 0.5F) / count);
            rho = Math.min(field.radius, rho * (0.94F + 0.06F * h1) + 0.05F);
            float activated = field.ticks * (rho / field.radius) + 3.0F * h3;
            float local = age - activated;
            if (local < 0.0F) continue;
            float life = 50.0F + 25.0F * h3;
            if (local > life) continue;

            float fadeIn = Mth.clamp(local / 4.0F, 0.0F, 1.0F);
            float fadeOut = Mth.clamp((life - local) / 26.0F, 0.0F, 1.0F);
            float alpha = 170.0F * fadeIn * fadeOut * (0.55F + 0.45F * h2);
            if (alpha < 6.0F) continue;

            // A petal waits at its spot on the ground, then peels off as the front passes,
            // swirling around the centre and drifting upward with a slow sway.
            float theta0 = h2 * (float) (Math.PI * 2.0);
            float dir = h4 < 0.5F ? -1.0F : 1.0F;
            float theta = theta0 + dir * (0.010F + 0.015F * h5) * local;
            float orbit = rho + (0.004F + 0.008F * h1) * local;
            float sway = 0.22F * (float) Math.sin(local * 0.105F + h1 * 6.28F);
            double wx = field.x + Math.cos(theta) * orbit + Math.cos(theta0 + 1.3F) * sway;
            double wz = field.z + Math.sin(theta) * orbit + Math.sin(theta0 + 1.3F) * sway;
            double wy = field.y + 0.18 + (0.022F + 0.038F * h5) * local
                    + 0.16F * (float) Math.sin(local * 0.13F + h3 * 6.28F);
            Vec3 pos = new Vec3(wx, wy, wz).subtract(camera);

            Vec3 view = pos.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : pos.normalize();
            Vec3 right = new Vec3(0, 1, 0).cross(view);
            if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = view.cross(right).normalize();
            float spin = h4 * 6.28F + local * (0.09F + 0.11F * h3) * dir;
            float cs = (float) Math.cos(spin);
            float sn = (float) Math.sin(spin);
            Vec3 rAxis = right.scale(cs).add(up.scale(sn));
            Vec3 uAxis = up.scale(cs).subtract(right.scale(sn));
            // Flutter: the petal tumbles about its length, so its width breathes.
            float flutter = 0.38F + 0.62F * Math.abs((float) Math.cos(local * 0.14F + h1 * 6.28F));
            float size = (0.085F + 0.06F * h1)
                    * (0.70F + 0.30F * (float) Math.sin(Math.PI * Mth.clamp(local / life, 0.0F, 1.0F)));
            float w = size * flutter;
            Vec3 p0 = pos.subtract(rAxis.scale(w)).subtract(uAxis.scale(size));
            Vec3 p1 = pos.add(rAxis.scale(w)).subtract(uAxis.scale(size));
            Vec3 p2 = pos.add(rAxis.scale(w)).add(uAxis.scale(size));
            Vec3 p3 = pos.subtract(rAxis.scale(w)).add(uAxis.scale(size));

            int pr;
            int pg;
            int pb;
            if (h5 < 0.42F) {
                pr = 255; pg = 214; pb = 232; // pink
            } else if (h5 < 0.72F) {
                pr = 255; pg = 248; pb = 250; // white
            } else if (h5 < 0.90F) {
                pr = 255; pg = 228; pb = 168; // warm gold
            } else {
                pr = 255; pg = 192; pb = 214; // deeper pink
            }
            quad(vc, matrix, p0, 0F, 1F, p1, 1F, 1F, p2, 1F, 0F, p3, 0F, 0F, pr, pg, pb, (int) alpha);
            drawn++;
        }
        return drawn;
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

    private static void vertex(VertexConsumer vc, Matrix4f matrix, float x, float y, float z, float u, float v,
                               int red, int green, int blue, int alpha) {
        vc.addVertex(matrix, x, y, z)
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
