package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.ZoltraakFxPayload;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Map;

/** Each seal settles before its own hitscan tick, then passes its light to the beam. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ZoltraakVisuals {
    private static final ResourceLocation LENS_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/zoltraak_lens.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/zoltraak_glow.png");
    private static final RenderType GLOW_RENDER = RenderType.entityTranslucentEmissive(GLOW_TEX);
    private static final RenderType CIRCLE_RENDER = FrierenRenderTypes.ZOLTRAAK_CIRCLE;
    private static final RenderType LENS_RENDER = RenderType.entityTranslucentEmissive(LENS_TEX);
    private static final RenderType IMPACT_RENDER = FrierenRenderTypes.ZOLTRAAK_IMPACT;

    private static final int FIRST_BEAM_TICK = 4;
    private static final int STAGGER_TICKS = 2;
    private static final int BEAM_FX_TICKS = 8;
    private static final double FAN_FRONT = 2.6D;
    private static final double FAN_SPACING = 0.66D;
    /** Half-size of one rune circle at scale 1 (a 1.5-block circle, 2048px texture like the addon's). */
    private static final float CIRCLE_HALF = 0.74F;
    private static final int SEGMENTS = 16;

    private static final class Volley {
        final int casterId;
        final int targetId;
        final int level;
        final boolean dark;
        final int beams;
        final int ticks;
        final float scale;
        final Vec3 fallbackBase;
        final long born;
        /** 0 single, 1 rapid fan, 2 great. */
        final int mode;

        Volley(ZoltraakFxPayload p, long born) {
            this.casterId = p.casterId();
            this.targetId = p.targetId();
            this.level = p.level();
            this.dark = p.dark() != 0;
            this.beams = p.beams();
            this.ticks = p.ticks();
            this.scale = p.scale();
            this.fallbackBase = new Vec3(p.bx(), p.by(), p.bz());
            this.born = born;
            this.mode = p.mode();
        }

        int fireAge(int index) {
            return FIRST_BEAM_TICK + index * (mode == 1 ? STAGGER_TICKS : 0);
        }

        int beamTicks() {
            return mode == 2 ? 12 : BEAM_FX_TICKS;
        }
    }

    private static final Map<Integer, Volley> ACTIVE = ClientFxState.track(new LinkedHashMap<>());

    public static volatile int circlesDrawn;
    public static volatile int beamsDrawn;
    public static volatile int lensesDrawn;
    public static volatile int impactsDrawn;
    public static volatile int lastBeams = -1;
    public static volatile int lastLevel = -1;
    public static volatile boolean lastDark;
    public static volatile float lastScale = -1.0F;
    public static volatile int lastCasterId = -1;
    public static volatile long lastBorn = -1L;

    private ZoltraakVisuals() {}

    public static void accept(ZoltraakFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        ACTIVE.put(p.casterId(), new Volley(p, now));
        lastBeams = p.beams();
        lastLevel = p.level();
        lastDark = p.dark() != 0;
        lastScale = p.scale();
        lastCasterId = p.casterId();
        lastBorn = now;
        while (ACTIVE.size() > 16) {
            Integer first = ACTIVE.keySet().iterator().next();
            ACTIVE.remove(first);
        }
    }

    public static int activeVolleys() {
        return ACTIVE.size();
    }

    /** The caster's gaze frame: base point, right, up and forward, resolved live each frame. */
    private static final class Frame {
        Vec3 base, right, up, fwd;
    }

    private static Frame frame(Minecraft mc, Volley v, float partial) {
        Frame f = new Frame();
        Entity e = mc.level.getEntity(v.casterId);
        if (e instanceof LivingEntity caster) {
            Vec3 dir = caster.getViewVector(partial);
            if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
            f.fwd = dir.normalize();
            f.base = caster.getEyePosition(partial).add(f.fwd.scale(FAN_FRONT)).subtract(0, 0.12D, 0);
        } else {
            f.fwd = new Vec3(0, 0, 1);
            f.base = v.fallbackBase;
        }
        Vec3 right = f.fwd.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        f.right = right.normalize();
        f.up = f.right.cross(f.fwd).normalize();
        return f;
    }

    private static Vec3 circleCenter(Frame f, Volley v, int i) {
        if (v.mode != 1) return f.base; // single and great cast from one central circle
        double mid = (v.beams - 1) / 2.0D;
        double lateral = (i - mid) * FAN_SPACING * v.scale;
        double arc = Math.abs(i - mid);
        return f.base.add(f.right.scale(lateral)).subtract(f.fwd.scale(0.24D * v.scale * arc)).add(f.up.scale(0.08D * v.scale * arc));
    }

    private static Vec3 beamEnd(Minecraft mc, Volley v, Frame f, float partial) {
        Entity t = mc.level.getEntity(v.targetId);
        if (t instanceof LivingEntity living && living.isAlive()) {
            return living.getBoundingBox().getCenter();
        }
        return f.base.add(f.fwd.scale(10.0D + 2.0D * v.level));
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;
        long now = mc.level.getGameTime();
        ACTIVE.values().removeIf(v -> now - v.born > v.ticks + 2);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f matrix = event.getPoseStack().last().pose();
        int circles = 0, beams = 0, lenses = 0, impacts = 0;

        // 0. The glow and seal use the same per-shot envelope, even in a staggered volley.
        VertexConsumer glowVc = buffers.getBuffer(GLOW_RENDER);
        for (Volley v : ACTIVE.values()) {
            float age = Math.max(0F, (now - v.born) + partial);
            Frame f = frame(mc, v, partial);
            for (int i = 0; i < v.beams; i++) {
                float shot = age - v.fireAge(i);
                float pulse = pulse(shot);
                float light = sealLight(age, shot, v.ticks);
                int alpha = (int) ((45F + 68F * pulse) * light);
                if (alpha < 4) continue;
                Vec3 c = circleCenter(f, v, i).subtract(camera);
                billboard(glowVc, matrix, c, CIRCLE_HALF * (1.1F + 0.3F * pulse) * v.scale,
                        0F, v.dark ? 150 : 175, v.dark ? 100 : 210, 255, alpha);
            }
        }
        buffers.endBatch(GLOW_RENDER);

        // 1. Keep the seal still for the last tick of the wind-up. No idle spinning.
        VertexConsumer circleVc = buffers.getBuffer(CIRCLE_RENDER);
        for (Volley v : ACTIVE.values()) {
            float age = Math.max(0F, (now - v.born) + partial);
            Frame f = frame(mc, v, partial);
            float appear = ease(age / 2F);
            for (int i = 0; i < v.beams; i++) {
                float shot = age - v.fireAge(i);
                float lock = ease((shot + 3F) / 2F);
                float pulse = pulse(shot);
                Vec3 c = circleCenter(f, v, i).subtract(camera);
                float half = CIRCLE_HALF * v.scale * (0.46F + 0.46F * appear + 0.08F * lock
                        + 0.09F * ease(shot / 2F));
                float roll = (1F - lock) * (i % 2 == 0 ? -0.38F : 0.38F);
                int alpha = (int) (255F * sealLight(age, shot, v.ticks));
                if (planeQuad(circleVc, matrix, c, f.right, f.up, half, roll,
                        (int) (255F * lock), (int) (255F * pulse), v.dark ? 255 : 0, alpha)) circles++;
            }
        }
        buffers.endBatch(CIRCLE_RENDER);

        // 2. Switching render types can finish the shared buffer. Never retain both consumers.
        beams += drawBeams(mc, buffers, matrix, camera, now, partial, false);
        beams += drawBeams(mc, buffers, matrix, camera, now, partial, true);

        // 3. Lens flares at the muzzle and at the impact point.
        VertexConsumer lensVc = buffers.getBuffer(LENS_RENDER);
        for (Volley v : ACTIVE.values()) {
            float age = Math.max(0F, (now - v.born) + partial);
            Frame f = frame(mc, v, partial);
            Vec3 end = beamEnd(mc, v, f, partial);
            int r = v.dark ? 200 : 246, g = v.dark ? 150 : 251, b = 255;
            for (int i = 0; i < v.beams; i++) {
                float bAge = age - v.fireAge(i);
                float lensLife = v.mode == 2 ? 8F : 5F;
                if (bAge < 0F || bAge >= lensLife) continue;
                float k = bAge / lensLife;
                Vec3 start = circleCenter(f, v, i).subtract(camera);
                if (billboard(lensVc, matrix, start, 0.85F * v.scale * (1F - 0.62F * k), k * 0.28F, r, g, b,
                        (int) (255F * (1F - k)))) lenses++;
                Vec3 impact = end.subtract(camera);
                if (billboard(lensVc, matrix, impact, 1.05F * v.scale * (1F - 0.55F * k), -k * 0.4F + i, r, g, b,
                        (int) (225F * (1F - k) * (1F - k)))) lenses++;
            }
        }
        buffers.endBatch(LENS_RENDER);

        // 4. Impact bursts on the target.
        VertexConsumer impactVc = buffers.getBuffer(IMPACT_RENDER);
        for (Volley v : ACTIVE.values()) {
            float age = Math.max(0F, (now - v.born) + partial);
            Frame f = frame(mc, v, partial);
            Vec3 end = beamEnd(mc, v, f, partial).subtract(camera);
            int r = v.dark ? 190 : 244, g = v.dark ? 130 : 239, b = 255;
            for (int i = 0; i < v.beams; i++) {
                float bAge = age - v.fireAge(i);
                float impactLife = v.mode == 2 ? 8F : 5F;
                if (bAge < 0F || bAge >= impactLife) continue;
                float k = bAge / impactLife;
                if (billboard(impactVc, matrix, end, 1.3F * v.scale * (0.48F + 0.52F * ease(k * 2F)), k * 0.25F + i * 0.7F, r, g, b,
                        (int) (240F * (1F - k)), true)) impacts++;
            }
        }
        buffers.endBatch(IMPACT_RENDER);

        circlesDrawn += circles;
        beamsDrawn += beams;
        lensesDrawn += lenses;
        impactsDrawn += impacts;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static float pulse(float shot) {
        return ease(shot + 1F) * (1F - ease(shot / 2F));
    }

    private static float sealLight(float age, float shot, int ticks) {
        return ease(age / 2F) * (1F - 0.74F * ease(shot / 3F))
                * (1F - ease((shot - 3F) / 4F)) * ease((ticks - age) / 2F);
    }

    private static int drawBeams(Minecraft mc, MultiBufferSource.BufferSource buffers, Matrix4f matrix,
                                 Vec3 camera, long now, float partial, boolean dark) {
        RenderType type = dark ? FrierenRenderTypes.BLACK_ZOLTRAAK_BEAM : FrierenRenderTypes.ZOLTRAAK_BEAM;
        VertexConsumer beamVc = null;
        int beams = 0;
        for (Volley v : ACTIVE.values()) {
            if (v.dark != dark) continue;
            float age = Math.max(0F, (now - v.born) + partial);
            Frame f = frame(mc, v, partial);
            Vec3 end = beamEnd(mc, v, f, partial);
            for (int i = 0; i < v.beams; i++) {
                float bAge = age - v.fireAge(i);
                int beamTicks = v.beamTicks();
                if (bAge < 0F || bAge >= beamTicks) continue;
                if (beamVc == null) beamVc = buffers.getBuffer(type);
                Vec3 start = circleCenter(f, v, i);
                float fade = 1F - Mth.clamp((bAge - (beamTicks - 4F)) / 4F, 0F, 1F);
                // Bend: the beam bows up and to its side, more for the dark Zoltraak; the great beam is heavier and straighter.
                double mid = (v.beams - 1) / 2.0D;
                double bowBase = v.mode == 2 ? 0.24D : 0.42D;
                double bowUp = bowBase * v.scale * (v.dark ? 1.45D : 1.0D) * (1.0D + 0.12D * Math.abs(i - mid));
                double bowSide = 0.22D * v.scale * ((i % 2 == 0) ? 1.0D : -1.0D) * (v.dark ? 1.6D : 1.0D);
                Vec3 control = start.add(end).scale(0.5D)
                        .add(f.up.scale(bowUp)).add(f.right.scale(bowSide));
                float thick = v.mode == 2 ? 1.75F : 1.0F;
                SpellBeamRenderer.Profile profile = v.mode == 2
                        ? SpellBeamRenderer.Profile.GREAT
                        : (v.mode == 1 ? SpellBeamRenderer.Profile.RAPID : SpellBeamRenderer.Profile.ZOLTRAAK);
                SpellBeamRenderer.Path path = SpellBeamRenderer.Path.quadratic(
                        start.subtract(camera), control.subtract(camera), end.subtract(camera), SEGMENTS);
                beams += SpellBeamRenderer.render(beamVc, matrix, path, f.up, v.scale, thick,
                        profile, bAge, fade);
            }
        }
        if (beamVc != null) buffers.endBatch(type);
        return beams;
    }

    /** POSITION_TEX_COLOR: the seal packs timing in RGB; the impact uses a tint. */
    private static boolean planeQuad(VertexConsumer vc, Matrix4f matrix, Vec3 c, Vec3 right, Vec3 up,
                                     float half, float roll, int r, int g, int b, int alpha) {
        if (alpha < 4) return false;
        float cs = Mth.cos(roll), sn = Mth.sin(roll);
        Vec3 rx = right.scale(cs).add(up.scale(sn)).scale(half);
        Vec3 uy = up.scale(cs).subtract(right.scale(sn)).scale(half);
        spellVertex(vc, matrix, c.subtract(rx).add(uy), 0F, 0F, r, g, b, alpha);
        spellVertex(vc, matrix, c.add(rx).add(uy), 1F, 0F, r, g, b, alpha);
        spellVertex(vc, matrix, c.add(rx).subtract(uy), 1F, 1F, r, g, b, alpha);
        spellVertex(vc, matrix, c.subtract(rx).subtract(uy), 0F, 1F, r, g, b, alpha);
        return true;
    }

    private static void spellVertex(VertexConsumer vc, Matrix4f matrix, Vec3 p, float u, float v,
                                   int r, int g, int b, int alpha) {
        vc.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .setUv(u, v).setColor(r, g, b, alpha);
    }

    /** A camera-facing billboard in camera-relative coordinates. */
    private static boolean billboard(VertexConsumer vc, Matrix4f matrix, Vec3 c, float halfSize, float roll,
                                     int r, int g, int b, int alpha) {
        return billboard(vc, matrix, c, halfSize, roll, r, g, b, alpha, false);
    }

    private static boolean billboard(VertexConsumer vc, Matrix4f matrix, Vec3 c, float halfSize, float roll,
                                     int r, int g, int b, int alpha, boolean impact) {
        if (alpha < 4) return false;
        Vec3 view = c.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.normalize();
        Vec3 right = new Vec3(0, 1, 0).cross(view);
        if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = view.cross(right).normalize();
        if (impact) return planeQuad(vc, matrix, c, right, up, halfSize, roll, r, g, b, alpha);
        if (roll != 0F) {
            float cs = Mth.cos(roll), sn = Mth.sin(roll);
            Vec3 r2 = right.scale(cs).add(up.scale(sn));
            Vec3 u2 = up.scale(cs).subtract(right.scale(sn));
            right = r2;
            up = u2;
        }
        Vec3 rw = right.scale(halfSize), uh = up.scale(halfSize);
        vertex(vc, matrix, c.subtract(rw).add(uh), 0F, 0F, r, g, b, alpha);
        vertex(vc, matrix, c.add(rw).add(uh), 1F, 0F, r, g, b, alpha);
        vertex(vc, matrix, c.add(rw).subtract(uh), 1F, 1F, r, g, b, alpha);
        vertex(vc, matrix, c.subtract(rw).subtract(uh), 0F, 1F, r, g, b, alpha);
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
