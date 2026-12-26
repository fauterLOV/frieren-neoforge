package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.DetoxFxPayload;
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
 * Detoxification's mint-jade healing light, drawn in the level pass when the
 * server reports a cast.
 *
 * The episode 13 frame shows Sein's praying hand beside Stark's face while a
 * soft green light falls across the patient's skin. All art is reworked from
 * Iron's Spells assets (see tools/spell_textures.py), no new artwork:
 * {@code detox_aura.png} is Iron's green {@code acid_orb/acid_orb.png} swirl
 * at its native 16x16 resolution, recoloured to mint-jade and masked round by
 * the {@code ray/ribbon_glow.png} falloff (no blur upscale); {@code detox_glow.png} is a radial
 * mint-white core with a jade halo from the same falloff; {@code detox_ring.png}
 * is a mint ground ring strip built from it.
 *
 * Timeline (24 ticks): a restrained jade glow gathers on each cured creature
 * with two slow, overlapping aura layers and a few rising motes. The optional
 * level-III ground band is only a faint range cue for this mod's group-cast
 * extension; it is not presented as part of the anime spell. No vanilla
 * particles are involved.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class DetoxVisuals {
    private static final ResourceLocation AURA_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/detox_aura.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/detox_glow.png");
    private static final ResourceLocation RING_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/detox_ring.png");
    private static final RenderType AURA_RENDER = RenderType.entityTranslucentEmissive(AURA_TEX);
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType RING_RENDER = RenderType.entityTranslucentEmissive(RING_TEX);

    private static final int LIFE = 24;
    private static final int SPARKS = 5;
    private static final float TARGET_DELAY = 1.5F;

    private static final class Cast {
        final Vec3 origin;
        final float ringRadius;
        final Vec3[] targets;
        final long born;
        final int seed;

        Cast(Vec3 origin, float ringRadius, Vec3[] targets, long born, int seed) {
            this.origin = origin;
            this.ringRadius = ringRadius;
            this.targets = targets;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int aurasDrawn;
    public static int glowsDrawn;
    public static int ringsDrawn;
    public static int sparksDrawn;
    public static int castsDrawn;

    /** Footprint of the most recent cast packet; the smoke test compares it with the server values. */
    public static volatile float lastRadius = -1F;
    public static volatile int lastTargets = -1;

    private DetoxVisuals() {}

    /** Called on the client when {@code frieren:detox_fx} arrives. */
    public static void addCast(float[] data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data.length < DetoxFxPayload.HEADER) return;
        Vec3 origin = new Vec3(data[0], data[1], data[2]);
        float radius = Math.max(0F, data[3]);
        int count = Math.max(0, Math.min(DetoxFxPayload.MAX_TARGETS, (int) data[4]));
        count = Math.min(count, (data.length - DetoxFxPayload.HEADER) / 3);
        Vec3[] targets = new Vec3[count];
        for (int i = 0; i < count; i++) {
            int o = DetoxFxPayload.HEADER + i * 3;
            targets[i] = new Vec3(data[o], data[o + 1], data[o + 2]);
        }
        ACTIVE.add(new Cast(origin, radius, targets, mc.level.getGameTime(), nextSeed++));
        lastRadius = radius;
        lastTargets = count;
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
        ACTIVE.removeIf(c -> now - c.born > LIFE);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int auras = 0, glows = 0, rings = 0, sparks = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > LIFE) continue;
            casts++;
            VertexConsumer ring = buffers.getBuffer(RING_RENDER);
            rings += drawRing(ring, matrix, cast, age, camera);
            buffers.endBatch(RING_RENDER);

            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            int[] g = drawGlows(glow, matrix, cast, age, camera);
            glows += g[0];
            sparks += g[1];
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer aura = buffers.getBuffer(AURA_RENDER);
            auras += drawAuras(aura, matrix, cast, age, camera);
            buffers.endBatch(AURA_RENDER);
        }
        pose.popPose();
        aurasDrawn += auras;
        glowsDrawn += glows;
        ringsDrawn += rings;
        sparksDrawn += sparks;
        castsDrawn += casts;
    }

    /** Soft local light on each cured creature, with a small number of rising motes. */
    private static int[] drawGlows(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int glows = 0, sparks = 0;
        float t = age - TARGET_DELAY;
        if (t < 0F) return new int[]{0, 0};
        float grow = Mth.clamp(t / 3F, 0F, 1F);
        float fade = 1F - Mth.clamp((t - 12F) / 6F, 0F, 1F);
        if (fade <= 0.02F) return new int[]{0, 0};
        float pulse = 0.97F + 0.03F * Mth.sin(t * 1.2F);
        float size = (0.46F + 0.10F * grow) * pulse;
        for (int i = 0; i < cast.targets.length; i++) {
            // The server sends each entity's box centre. Lift the light toward
            // Stark's face/Sein's hand level, where the episode 13 glow sits.
            Vec3 target = recipientPos(cast.targets[i]);
            Vec3 c = target.subtract(cam);
            if (drawBillboard(vc, matrix, c, size * 1.18F, size * 1.18F, 0F, 0F, 1F,
                    145, 235, 184, (int) (118 * fade))) glows++;
            if (drawBillboard(vc, matrix, c, size * 0.52F, size * 0.52F, 0F, 0F, 1F,
                    236, 255, 244, (int) (165 * fade * grow))) glows++;
            for (int k = 0; k < SPARKS; k++) {
                float h1 = hash(cast.seed, i * 17 + k, 11);
                float h2 = hash(cast.seed, i * 17 + k, 12);
                float h3 = hash(cast.seed, i * 17 + k, 13);
                float h4 = hash(cast.seed, i * 17 + k, 14);
                float local = t - (1F + h1 * 4F);
                if (local < 0F) continue;
                float life = 8F + h2 * 6F;
                if (local > life) continue;
                float u = local / life;
                float ang = h3 * (float) (Math.PI * 2) + local * (0.07F + 0.05F * h4);
                float rad = 0.12F + 0.12F * h2;
                Vec3 p = target.add(Math.cos(ang) * rad, 0.18F + local * 0.035F,
                        Math.sin(ang) * rad).subtract(cam);
                float moteSize = 0.045F + 0.035F * h1;
                int alpha = (int) (190 * Math.pow(1F - u, 1.3F) * Math.min(1F, local / 2F));
                if (drawBillboard(vc, matrix, p, moteSize, moteSize, 0F, 0F, 1F, 200, 255, 225, alpha)) sparks++;
            }
        }
        return new int[]{glows, sparks};
    }

    /** Two subtle overlapping aura layers at each recipient, never a caster-sized sphere. */
    private static int drawAuras(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float t = age - TARGET_DELAY;
        if (t < 0F) return 0;
        float fade = 1F - Mth.clamp((t - 12F) / 6F, 0F, 1F);
        if (fade <= 0.02F) return 0;
        float size = 0.47F + 0.08F * Mth.clamp(t / 3F, 0F, 1F);
        for (int i = 0; i < cast.targets.length; i++) {
            Vec3 c = recipientPos(cast.targets[i]).subtract(cam);
            double spin = t * 0.045F * (i % 2 == 0 ? 1F : -1F);
            if (drawBillboard(vc, matrix, c, size, size * 1.08F, spin, 0F, 1F,
                    176, 244, 206, (int) (118 * fade))) drawn++;
            if (drawBillboard(vc, matrix, c, size * 0.62F, size * 0.72F, -spin * 1.2F, 0F, 1F,
                    236, 255, 244, (int) (82 * fade))) drawn++;
        }
        return drawn;
    }

    /** Put the soft aura at upper-body height; payload coordinates are entity-box centres. */
    private static Vec3 recipientPos(Vec3 boxCentre) {
        return boxCentre.add(0, 0.30D, 0);
    }

    /** Faint radius cue for the mod's group cure; single-target casts have none. */
    private static int drawRing(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        if (cast.ringRadius < 0.5F) return 0;
        float t = Mth.clamp(age / 14F, 0F, 1F);
        float fade = 1F - Mth.clamp((age - 12F) / 6F, 0F, 1F);
        if (fade <= 0.03F) return 0;
        float ease = 1F - (1F - t) * (1F - t);
        float radius = 0.5F + (cast.ringRadius - 0.5F) * ease;
        Vec3 centre = new Vec3(cast.origin.x, cast.origin.y - 1.03F, cast.origin.z).subtract(cam);
        int alpha = (int) (58 * fade * (0.4F + 0.6F * (1F - t)));
        ring(vc, matrix, centre, radius, 0.10F, 190, 252, 218, alpha, cast.ringRadius);
        return 1;
    }

    /** One horizontal ring strip; U runs across the strip so the glow falloff fades both edges. */
    private static void ring(VertexConsumer vc, Matrix4f matrix, Vec3 centre, float radius, float halfWidth,
                             int red, int green, int blue, int alpha, float castRadius) {
        float inner = Math.max(0.0F, radius - halfWidth);
        float outer = radius + halfWidth;
        float y = (float) centre.y + 0.035F;
        float cx = (float) centre.x;
        float cz = (float) centre.z;
        int segments = Mth.clamp(Math.round(castRadius * 14.0F), 48, 160);
        float prevSin = 0.0F;
        float prevCos = 1.0F;
        for (int i = 1; i <= segments; i++) {
            float angle = (float) (Math.PI * 2.0 * i / segments);
            float sin = (float) Math.sin(angle);
            float cos = (float) Math.cos(angle);
            vertex(vc, matrix, new Vec3(cx + prevCos * inner, y, cz + prevSin * inner), 0.0F, 0.5F, red, green, blue, alpha);
            vertex(vc, matrix, new Vec3(cx + prevCos * outer, y, cz + prevSin * outer), 1.0F, 0.5F, red, green, blue, alpha);
            vertex(vc, matrix, new Vec3(cx + cos * outer, y, cz + sin * outer), 1.0F, 0.5F, red, green, blue, alpha);
            vertex(vc, matrix, new Vec3(cx + cos * inner, y, cz + sin * inner), 0.0F, 0.5F, red, green, blue, alpha);
            prevSin = sin;
            prevCos = cos;
        }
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
        quad(vc, matrix, tl, u0, 0F, tr, u1, 0F, br, u1, 1F, bl, u0, 1F, r, g, b, alpha);
        return true;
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
