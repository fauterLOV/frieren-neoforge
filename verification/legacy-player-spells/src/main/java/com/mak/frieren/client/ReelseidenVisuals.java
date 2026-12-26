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
 * Reelseiden's cut, drawn in the level pass when the server reports one.
 *
 * The spell itself is invisible until it lands; what the eye sees is one
 * razor-thin white-gold line racing along the caster's look vector, a quick
 * crescent blade trail at its leading edge and warm embers peeling off the
 * cut — the way the tree trunks come apart in episode 20.
 *
 * Every texture is Iron's own slash art reworked to the anime palette:
 * {@code reelseiden_slash.png} from {@code blood_slash/slash.png} (thinned to
 * a razor crescent), {@code reelseiden_line.png} from {@code ray/solid.png}
 * and {@code reelseiden_ember.png} from {@code ray/solid.png}. No vanilla
 * particle sprites are used.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ReelseidenVisuals {
    private static final ResourceLocation SLASH_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/reelseiden_slash.png");
    private static final ResourceLocation LINE_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/reelseiden_line.png");
    private static final ResourceLocation EMBER_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/reelseiden_ember.png");
    private static final RenderType SLASH_RENDER = RenderType.entityTranslucentEmissive(SLASH_TEX);
    private static final RenderType LINE_RENDER = RenderType.entityTranslucentEmissive(LINE_TEX);
    private static final RenderType EMBER_RENDER = RenderType.entityTranslucentEmissive(EMBER_TEX);

    /** Ticks a cut stays on screen. */
    private static final int LIFE = 12;
    /** Ticks the line takes to reach its full length. */
    private static final int GROW = 2;
    private static final int EMBERS = 16;

    private static final class Cut {
        final Vec3 from;
        final Vec3 dir;
        final float length;
        final int hits;
        final long born;
        final int seed;

        Cut(Vec3 from, Vec3 dir, float length, int hits, long born, int seed) {
            this.from = from;
            this.dir = dir;
            this.length = length;
            this.hits = hits;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cut> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed = 1;

    /** Razor lines drawn in the last pass; the client smoke test uses it to prove the pass ran. */
    public static int slashesDrawn;
    public static int embersDrawn;

    private ReelseidenVisuals() {}

    /** Called on the client when {@code frieren:reelseiden_fx} arrives. */
    public static void addSlash(double x, double y, double z, float dx, float dy, float dz, float length, int hits) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 dir = new Vec3(dx, dy, dz);
        if (dir.lengthSqr() < 1.0E-6) return;
        ACTIVE.add(new Cut(new Vec3(x, y, z), dir.normalize(), Math.max(0.5F, length), hits,
                mc.level.getGameTime(), nextSeed++));
        while (ACTIVE.size() > 32) ACTIVE.remove(0);
    }

    /** Cuts still on screen; the smoke test waits for the effect to play out. */
    public static int activeCuts() {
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

        int drawn = 0;
        int emberCount = 0;
        for (Cut cut : new ArrayList<>(ACTIVE)) {
            float age = Math.max(0F, (now - cut.born) + partial);
            if (age > LIFE) continue;
            // The buffer source shares one arena between render types: fetch, fill and
            // flush each layer before asking for the next one.
            VertexConsumer lines = buffers.getBuffer(LINE_RENDER);
            drawn += drawLine(matrix, lines, cut, age, camera);
            buffers.endBatch(LINE_RENDER);

            VertexConsumer arcs = buffers.getBuffer(SLASH_RENDER);
            drawArc(matrix, arcs, cut, age, camera);
            buffers.endBatch(SLASH_RENDER);

            VertexConsumer embers = buffers.getBuffer(EMBER_RENDER);
            emberCount += drawEmbers(matrix, embers, cut, age, camera);
            buffers.endBatch(EMBER_RENDER);
        }
        pose.popPose();
        slashesDrawn += drawn;
        embersDrawn += emberCount;
    }

    /** Length of the cut visible at this age, in blocks. */
    private static float visibleLength(Cut cut, float age) {
        return Math.max(0.4F, cut.length * Mth.clamp(age / GROW, 0.0F, 1.0F));
    }

    /** Brightness of the cut: full while slicing, then a quick fade. */
    private static int cutAlpha(float age) {
        float fade = 1.0F - Mth.clamp((age - 3.0F) / (LIFE - 3.0F), 0.0F, 1.0F);
        return (int) (255 * fade * fade);
    }

    /** Draws the camera-facing razor ribbon; returns 1 when a quad was emitted. */
    private static int drawLine(Matrix4f matrix, VertexConsumer lines, Cut cut, float age, Vec3 camera) {
        int alpha = cutAlpha(age);
        if (alpha < 4) return 0;
        Vec3 start = cut.from.subtract(camera);
        Vec3 dir = cut.dir;
        Vec3 end = start.add(dir.scale(visibleLength(cut, age)));
        Vec3 mid = start.add(end).scale(0.5);
        Vec3 toMid = mid.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : mid.normalize();
        Vec3 side = dir.cross(toMid);
        if (side.lengthSqr() < 1.0E-6) side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        float half = 0.045F + 0.025F * Mth.clamp(1.0F - age / 4.0F, 0.0F, 1.0F);
        Vec3 sA = start.add(side.scale(half));
        Vec3 sB = start.subtract(side.scale(half));
        Vec3 eA = end.add(side.scale(half));
        Vec3 eB = end.subtract(side.scale(half));
        quad(lines, matrix,
                sA, 0F, 0F, sB, 1F, 0F, eB, 1F, 1F, eA, 0F, 1F,
                255, 250, 236, alpha);
        return 1;
    }

    /** Draws the crescent blade trail at the leading edge during the first half of the lifetime. */
    private static void drawArc(Matrix4f matrix, VertexConsumer arcs, Cut cut, float age, Vec3 camera) {
        if (age >= 7.0F) return;
        float arcFade = 1.0F - Mth.clamp(age / 6.0F, 0.0F, 1.0F);
        int arcAlpha = (int) (235 * arcFade * arcFade);
        if (arcAlpha <= 4) return;
        Vec3 start = cut.from.subtract(camera);
        Vec3 dir = cut.dir;
        Vec3 lead = start.add(dir.scale(visibleLength(cut, age)));
        Vec3 view = lead.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : lead.normalize();
        Vec3 up = dir.subtract(view.scale(dir.dot(view)));
        if (up.lengthSqr() < 1.0E-4) up = dir.cross(view);
        if (up.lengthSqr() < 1.0E-4) up = new Vec3(0, 1, 0);
        up = up.normalize();
        Vec3 right = up.cross(view);
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        float w = 1.05F + 0.30F * age;
        float h = 0.58F + 0.20F * age;
        Vec3 c = lead.add(dir.scale(0.15));
        Vec3 tl = c.add(up.scale(h)).subtract(right.scale(w));
        Vec3 tr = c.add(up.scale(h)).add(right.scale(w));
        Vec3 br = c.subtract(up.scale(h)).add(right.scale(w));
        Vec3 bl = c.subtract(up.scale(h)).subtract(right.scale(w));
        quad(arcs, matrix,
                bl, 0F, 1F, br, 1F, 1F, tr, 1F, 0F, tl, 0F, 0F,
                255, 255, 255, arcAlpha);
    }

    /** Draws warm embers peeling off the cut; returns how many were emitted. */
    private static int drawEmbers(Matrix4f matrix, VertexConsumer embers, Cut cut, float age, Vec3 camera) {
        float emberFade = 1.0F - Mth.clamp((age - 2.0F) / (LIFE - 2.0F), 0.0F, 1.0F);
        if (emberFade <= 0.02F) return 0;
        Vec3 start = cut.from.subtract(camera);
        Vec3 dir = cut.dir;
        float visible = visibleLength(cut, age);
        Vec3 perpA = dir.cross(new Vec3(0, 1, 0));
        if (perpA.lengthSqr() < 1.0E-4) perpA = new Vec3(1, 0, 0);
        perpA = perpA.normalize();
        Vec3 perpB = dir.cross(perpA).normalize();
        int count = 0;
        for (int i = 0; i < EMBERS; i++) {
            float h1 = hash(cut.seed, i, 1);
            float h2 = hash(cut.seed, i, 2);
            float h3 = hash(cut.seed, i, 3);
            float t = (i + 0.5F + (h1 - 0.5F) * 0.6F) / EMBERS;
            Vec3 base = start.add(dir.scale(visible * t));
            double angle = h2 * Math.PI * 2.0;
            float spread = 0.05F + 0.055F * age * (0.4F + h3) + 0.02F * (i % 4);
            Vec3 pos = base.add(perpA.scale(Math.cos(angle) * spread))
                    .add(perpB.scale(Math.sin(angle) * spread))
                    .add(0.0, 0.015F * age * (h3 + 0.3F), 0.0);
            float size = (0.045F + 0.055F * h1) * (1.0F - 0.45F * Mth.clamp(age / LIFE, 0.0F, 1.0F));
            int emberAlpha = (int) (255 * emberFade * (0.55F + 0.45F * h2));
            if (emberAlpha < 6) continue;
            Vec3 view = pos.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : pos.normalize();
            Vec3 r = new Vec3(0, 1, 0).cross(view);
            if (r.lengthSqr() < 1.0E-5) r = new Vec3(1, 0, 0);
            r = r.normalize();
            Vec3 u = view.cross(r).normalize();
            Vec3 p0 = pos.subtract(r.scale(size)).subtract(u.scale(size));
            Vec3 p1 = pos.add(r.scale(size)).subtract(u.scale(size));
            Vec3 p2 = pos.add(r.scale(size)).add(u.scale(size));
            Vec3 p3 = pos.subtract(r.scale(size)).add(u.scale(size));
            quad(embers, matrix,
                    p0, 0F, 1F, p1, 1F, 1F, p2, 1F, 0F, p3, 0F, 0F,
                    255, 214, 132, emberAlpha);
            count++;
        }
        return count;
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

    /** Small deterministic hash in [0, 1) so every cut scatters its embers the same way. */
    private static float hash(int seed, int index, int salt) {
        int h = seed * 374761393 + index * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7fffffff) / (float) 0x7fffffff;
    }
}
