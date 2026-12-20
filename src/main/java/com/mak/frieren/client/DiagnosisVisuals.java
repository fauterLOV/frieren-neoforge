package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.DiagnosisFxPayload;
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
 * Diagnosis's lime-green orb, drawn in the level pass when the server reports
 * a reading.
 *
 * The anime frame (episode 17) shows Frieren holding a hand out while a round
 * translucent green orb hovers over the sick Fern. All art is reworked from
 * Iron's Spells assets at native resolution (see tools/spell_textures.py):
 * {@code diagnosis_swirl.png} is Iron's animated {@code acid_orb/swirl_0..10.png}
 * sheet (11 frames of 16x16) recoloured lime-green; {@code diagnosis_glow.png}
 * is a soft radial lime halo from the {@code ray/ribbon_glow.png} falloff.
 *
 * Timeline (26 ticks): the orb fades in over the patient, bobs gently, six
 * small swirl sprites from Iron's sheet orbit it in two directions, a soft
 * scan pulse expands once, then the orb fades out. No vanilla particles are used.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class DiagnosisVisuals {
    private static final ResourceLocation SWIRL_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/diagnosis_swirl.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/diagnosis_glow.png");
    private static final RenderType SWIRL_RENDER = RenderType.entityTranslucentEmissive(SWIRL_TEX);
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);

    private static final int FRAMES = 11;

    private static final class Cast {
        final Vec3 centre;
        final boolean ill;
        final int ticks;
        final long born;
        final int seed;

        Cast(Vec3 centre, boolean ill, int ticks, long born, int seed) {
            this.centre = centre;
            this.ill = ill;
            this.ticks = ticks;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = new ArrayList<>();
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int orbsDrawn;
    public static int glowsDrawn;
    public static int castsDrawn;

    /** Whether the most recent reading found an illness; the smoke test compares it with the server. */
    public static volatile boolean lastIll = false;

    private DiagnosisVisuals() {}

    /** Called on the client when {@code frieren:diagnosis_fx} arrives. */
    public static void add(double x, double y, double z, boolean ill, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ACTIVE.add(new Cast(new Vec3(x, y, z), ill, Math.max(1, ticks), mc.level.getGameTime(), nextSeed++));
        lastIll = ill;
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
        int orbs = 0, glows = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > cast.ticks) continue;
            casts++;
            VertexConsumer glow = buffers.getBuffer(GLOW_RENDER);
            glows += drawGlow(glow, matrix, cast, age, camera);
            buffers.endBatch(GLOW_RENDER);

            VertexConsumer swirl = buffers.getBuffer(SWIRL_RENDER);
            orbs += drawSwirls(swirl, matrix, cast, age, camera);
            buffers.endBatch(SWIRL_RENDER);
        }
        pose.popPose();
        orbsDrawn += orbs;
        glowsDrawn += glows;
        castsDrawn += casts;
    }

    /** The soft halo behind the orb plus one expanding scan pulse. */
    private static int drawGlow(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float grow = Mth.clamp(age / 4F, 0F, 1F);
        float fade = 1F - Mth.clamp((age - (cast.ticks - 9F)) / 9F, 0F, 1F);
        if (fade <= 0.02F) return 0;
        Vec3 pos = orbPos(cast, age).subtract(cam);
        float pulse = 0.95F + 0.05F * Mth.sin(age * 1.3F + cast.seed);
        int r = cast.ill ? 176 : 198;
        int g = cast.ill ? 244 : 250;
        int b = cast.ill ? 104 : 164;
        float size = (0.98F + 0.14F * grow) * pulse;
        if (drawBillboard(vc, matrix, pos, size, size, 0F, 0F, 1F, r, g, b, (int) (185 * fade * grow))) drawn++;
        if (drawBillboard(vc, matrix, pos, size * 0.44F, size * 0.44F, 0F, 0F, 1F, 242, 255, 214, (int) (220 * fade * grow))) drawn++;
        float scan = age - 3F;
        if (scan >= 0F && scan <= 10F) {
            float u = scan / 10F;
            float ringSize = 0.9F + 2.0F * u;
            if (drawBillboard(vc, matrix, pos, ringSize, ringSize, 0F, 0F, 1F, 196, 252, 138,
                    (int) (64 * (1F - u) * (1F - u) * fade))) drawn++;
        }
        return drawn;
    }

    /** Small Iron's swirl sprites orbiting the orb in two directions, cycling the 11-frame sheet. */
    private static int drawSwirls(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float grow = Mth.clamp(age / 4F, 0F, 1F);
        float fade = 1F - Mth.clamp((age - (cast.ticks - 9F)) / 9F, 0F, 1F);
        if (fade <= 0.02F) return 0;
        Vec3 centre = orbPos(cast, age);
        int base = (int) (age * 0.5F);
        for (int k = 0; k < 6; k++) {
            int frame = Math.floorMod(base + k * 2, FRAMES);
            float u0 = frame / (float) FRAMES;
            float u1 = (frame + 1) / (float) FRAMES;
            double dir = k % 2 == 0 ? 1.0 : -1.0;
            double ang = dir * age * 0.13F + k * (Math.PI * 2.0 / 6.0) + cast.seed * 0.7;
            double rad = (0.30 + 0.06 * (k % 3)) * grow;
            Vec3 p = centre.add(Math.cos(ang) * rad, Math.sin(ang * 1.4 + k) * 0.15 * grow, Math.sin(ang) * rad).subtract(cam);
            float size = (0.20F + 0.05F * (k % 2)) * grow;
            if (drawBillboard(vc, matrix, p, size, size, ang * 0.7 + k, u0, u1, 236, 255, 190, (int) (220 * fade * grow))) drawn++;
        }
        return drawn;
    }

    private static Vec3 orbPos(Cast cast, float age) {
        return cast.centre.add(0, 0.05F * Mth.sin(age * 0.28F + cast.seed), 0);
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
