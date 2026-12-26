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
 * Mikheit's analysis seal, drawn in the level pass when the server reports a
 * reading.
 *
 * The seal comes from {@code mikheit_seal.png}: a dashed outer ring, a diamond
 * frame and an eye-like centre star, all built from the soft glow falloff of
 * Iron's {@code ray/ribbon_glow.png}. A plain chest reads warm gold; a mimic
 * verdict layers violet and crimson. One seal hovers camera-facing above the
 * target with a counter-rotating inner copy and a flat ring resting on the lid,
 * opens over the first ticks and fades over the last third of its life.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class MikheitVisuals {
    private static final ResourceLocation SEAL_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/mikheit_seal.png");
    private static final RenderType SEAL_RENDER = RenderType.entityTranslucentEmissive(SEAL_TEX);

    private static final class Seal {
        final double x;
        final double y;
        final double z;
        final boolean mimic;
        final int ticks;
        final long born;
        final int seed;

        Seal(double x, double y, double z, boolean mimic, int ticks, long born, int seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.mimic = mimic;
            this.ticks = ticks;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Seal> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed = 1;

    /** Seal layers drawn so far; the client smoke test uses it to prove the pass ran. */
    public static int sealsDrawn;

    private MikheitVisuals() {}

    /** Called on the client when {@code frieren:mikheit_fx} arrives. */
    public static void add(double x, double y, double z, boolean mimic, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ACTIVE.add(new Seal(x, y, z, mimic, Math.max(1, ticks), mc.level.getGameTime(), nextSeed++));
        while (ACTIVE.size() > 16) ACTIVE.remove(0);
    }

    public static int activeSeals() {
        return ACTIVE.size();
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(s -> now - s.born > s.ticks + 2);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int drawn = 0;
        VertexConsumer vc = buffers.getBuffer(SEAL_RENDER);
        for (Seal seal : new ArrayList<>(ACTIVE)) {
            float age = Math.max(0.0F, (now - seal.born) + partial);
            drawn += drawSeal(vc, matrix, seal, age, camera);
        }
        buffers.endBatch(SEAL_RENDER);
        pose.popPose();
        sealsDrawn += drawn;
    }

    /** Draws one cast's seal layers; returns how many quads were emitted. */
    private static int drawSeal(VertexConsumer vc, Matrix4f matrix, Seal seal, float age, Vec3 camera) {
        if (age > seal.ticks + 2.0F) return 0;
        float fadeIn = Mth.clamp(age / 3.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((seal.ticks - age) / 9.0F, 0.0F, 1.0F);
        float env = fadeIn * fadeOut;
        if (env <= 0.02F) return 0;
        float open = StaffPoseMath.ease(Mth.clamp(age / 5.0F, 0.0F, 1.0F));

        Vec3 base = new Vec3(seal.x, seal.y, seal.z).subtract(camera);
        // Hover above the lid (or the mimic's lid) with a slow bob.
        Vec3 hover = base.add(0.0, 0.52 + 0.035 * Math.sin(age * 0.28), 0.0);
        Vec3 view = hover.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, -1) : hover.normalize();
        Vec3 right = view.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(view).normalize();

        float closing = Mth.clamp((age - seal.ticks + 10.0F) / 10.0F, 0.0F, 1.0F);
        float size = (0.42F + 0.42F * open) * (1.0F - 0.12F * closing);
        float spin = age * 0.11F + seal.seed * 0.7F;
        int alpha = (int) (242.0F * env);

        int outerR;
        int outerG;
        int outerB;
        int innerR;
        int innerG;
        int innerB;
        if (seal.mimic) {
            outerR = 172; outerG = 112; outerB = 255; // violet
            innerR = 255; innerG = 86; innerB = 112;  // crimson
        } else {
            outerR = 255; outerG = 232; outerB = 178; // warm gold
            innerR = 255; innerG = 250; innerB = 232; // white-gold
        }

        int layers = 0;
        // Camera-facing outer seal and a smaller counter-rotating inner copy.
        if (sealQuad(vc, matrix, hover, right, up, size, spin, outerR, outerG, outerB, alpha)) layers++;
        if (sealQuad(vc, matrix, hover, right, up, size * 0.62F, -spin * 1.5F + 0.4F,
                innerR, innerG, innerB, (int) (alpha * 0.85F))) layers++;
        // Flat ring resting just above the lid; rotating it about Y anchors the seal in 3D.
        Vec3 lid = base.add(0.0, 0.40, 0.0);
        Vec3 axisX = new Vec3(Math.cos(spin * 0.8), 0, Math.sin(spin * 0.8));
        Vec3 axisZ = new Vec3(-Math.sin(spin * 0.8), 0, Math.cos(spin * 0.8));
        if (sealQuad(vc, matrix, lid, axisX, axisZ, size * 0.86F, 0.0F,
                outerR, outerG, outerB, (int) (alpha * 0.60F))) layers++;
        return layers;
    }

    private static boolean sealQuad(VertexConsumer vc, Matrix4f matrix, Vec3 centre, Vec3 axisX, Vec3 axisY,
                                    float half, float angle, int red, int green, int blue, int alpha) {
        if (alpha < 6 || half <= 0.01F) return false;
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        // Rotate the square in the seal's own plane: (lx, ly) -> (lx*c - ly*s, lx*s + ly*c).
        Vec3 p0 = centre.add(axisX.scale((-c + s) * half)).add(axisY.scale((-s - c) * half)); // BL
        Vec3 p1 = centre.add(axisX.scale((c + s) * half)).add(axisY.scale((s - c) * half));   // BR
        Vec3 p2 = centre.add(axisX.scale((c - s) * half)).add(axisY.scale((s + c) * half));   // TR
        Vec3 p3 = centre.add(axisX.scale((-c - s) * half)).add(axisY.scale((-s + c) * half)); // TL
        quad(vc, matrix, p0, 0F, 1F, p1, 1F, 1F, p2, 1F, 0F, p3, 0F, 0F, red, green, blue, alpha);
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
}
