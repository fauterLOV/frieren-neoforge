package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.SharpWireFxPayload;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sharp Wire's taut violet thread, drawn in the level pass while the server
 * reports a victim hanging on it.
 *
 * The anime frame (episode 8) shows Draht holding a hair-thin wire in his
 * hand; it runs from his grip up over the beam and then straight down to the
 * victim's neck, where it wraps in a small coil. The thread is held in the
 * caster's hand: every frame the hand anchor is resolved from the caster
 * entity's live eye position and view direction (the packet's hand anchor is
 * only the fallback), so the wire stays in the caster's hand as they move and
 * turn. The victim is bound where it stands unless the caster pulls the thread
 * up (looks up), in which case the top anchor rises with the victim. Every
 * texture is reworked from Iron's Spells art (see tools/spell_textures.py):
 * {@code sharp_wire_thread.png} takes the {@code ray/ribbon_glow.png} falloff
 * into a crisp lavender-white core with a magenta-violet fringe, and
 * {@code sharp_wire_glint.png} is a radial sparkle from the same profile. No
 * vanilla particles are used.
 *
 * Every tenth tick the thread shivers and a glint bites at the neck; when the
 * wire snaps the thread flashes and fades out.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class SharpWireVisuals {
    private static final ResourceLocation THREAD_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/sharp_wire_thread.png");
    private static final ResourceLocation GLINT_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/sharp_wire_glint.png");
    private static final RenderType THREAD_RENDER = RenderType.entityTranslucentEmissive(THREAD_TEX);
    private static final RenderType GLINT_RENDER = RenderType.entityTranslucentEmissive(GLINT_TEX);

    private static final int PULSE_TICKS = 10;
    private static final int RELEASE_FADE = 8;
    private static final int COIL_SEGMENTS = 20;
    /** How far above the victim's head the thread loops over (matches {@code SharpWire.ANCHOR_ABOVE}). */
    private static final double TOP_ABOVE = 0.9D;

    private static final class Wire {
        final int targetId;
        final int casterId;
        final Vec3 hand;
        final Vec3 top;
        final float lift;
        final float scale;
        final float length;
        final int ticks;
        final int level;
        final long born;
        final int seed;
        long releasedAt = -1L;

        Wire(SharpWireFxPayload p, long born, int seed) {
            this.targetId = p.targetId();
            this.casterId = p.casterId();
            this.hand = new Vec3(p.handX(), p.handY(), p.handZ());
            this.top = new Vec3(p.topX(), p.topY(), p.topZ());
            this.lift = p.lift();
            this.scale = p.scale();
            this.length = p.length();
            this.ticks = p.ticks();
            this.level = p.level();
            this.born = born;
            this.seed = seed;
        }
    }

    /** One wire resolved for the current frame, shared by the thread and glint passes. */
    private static final class Drawn {
        final Wire wire;
        final Vec3 hand;
        final Vec3 top;
        final Vec3 neck;
        final boolean hasTarget;
        final float height;
        final float radius;
        final float age;
        final float fade;
        final float pulseAge;
        final float releaseAge;

        Drawn(Wire wire, Vec3 hand, Vec3 top, Vec3 neck, boolean hasTarget, float height, float radius,
              float age, float fade, float pulseAge, float releaseAge) {
            this.wire = wire;
            this.hand = hand;
            this.top = top;
            this.neck = neck;
            this.hasTarget = hasTarget;
            this.height = height;
            this.radius = radius;
            this.age = age;
            this.fade = fade;
            this.pulseAge = pulseAge;
            this.releaseAge = releaseAge;
        }
    }

    private static final Map<Integer, Wire> ACTIVE = new LinkedHashMap<>();
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int wiresDrawn;
    public static int segmentsDrawn;
    public static int coilsDrawn;
    public static int glintsDrawn;
    public static int targetsDrawn;

    /** Geometry of the most recent cast as the client received it; the smoke test compares it with the server. */
    public static volatile float lastLength;
    public static volatile float lastLift;
    public static volatile float lastScale;
    public static volatile int lastLevel;
    public static volatile int lastTicks;
    public static volatile int lastTargetId = -1;
    /** Where the client actually saw the victim (feet Y) and the top anchor, camera-relative maths aside. */
    public static volatile double lastFeetY = Double.NaN;
    public static volatile double lastTopY = Double.NaN;
    /** Where the client drew the thread's origin (the caster's hand) and which caster it followed. */
    public static volatile double lastHandX = Double.NaN;
    public static volatile double lastHandY = Double.NaN;
    public static volatile double lastHandZ = Double.NaN;
    public static volatile int lastCasterId = -1;
    /** Client game time of the most recent cast packet, so probes can time frames by the wire's age. */
    public static volatile long lastBorn = -1L;

    private SharpWireVisuals() {}

    /** Called on the client when {@code frieren:sharp_wire_fx} arrives for a new cast. */
    public static void add(SharpWireFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Wire wire = new Wire(p, mc.level.getGameTime(), nextSeed++);
        ACTIVE.put(p.targetId(), wire);
        lastLength = p.length();
        lastLift = p.lift();
        lastScale = p.scale();
        lastLevel = p.level();
        lastTicks = p.ticks();
        lastTargetId = p.targetId();
        lastCasterId = p.casterId();
        lastBorn = wire.born;
        while (ACTIVE.size() > 16) {
            Integer first = ACTIVE.keySet().iterator().next();
            ACTIVE.remove(first);
        }
    }

    /** Called on the client when the server reports the wire snapped. */
    public static void snap(int targetId) {
        Wire wire = ACTIVE.get(targetId);
        if (wire == null || wire.releasedAt >= 0) return;
        var level = Minecraft.getInstance().level;
        wire.releasedAt = level == null ? 0L : level.getGameTime();
    }

    public static int activeWires() {
        return ACTIVE.size();
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;
        long now = mc.level.getGameTime();
        ACTIVE.values().removeIf(w -> (w.releasedAt >= 0 && now - w.releasedAt > RELEASE_FADE)
                || now - w.born > w.ticks + 60);
        if (ACTIVE.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        List<Drawn> drawn = new ArrayList<>();
        for (Wire wire : new ArrayList<>(ACTIVE.values())) {
            float age = Math.max(0F, (now - wire.born) + partial);
            float fade = 1F;
            float releaseAge = -1F;
            if (wire.releasedAt >= 0) {
                releaseAge = Math.max(0F, (now - wire.releasedAt) + partial);
                fade = 1F - Mth.clamp(releaseAge / RELEASE_FADE, 0F, 1F);
                if (fade <= 0.02F) continue;
            }
            // The thread is held in the caster's hand: follow the live hand, fall back to the packet anchor.
            Entity casterEntity = mc.level.getEntity(wire.casterId);
            Vec3 handWorld = casterEntity instanceof LivingEntity caster
                    ? handAnchor(caster, partial) : wire.hand;
            lastHandX = handWorld.x;
            lastHandY = handWorld.y;
            lastHandZ = handWorld.z;
            Vec3 hand = handWorld.subtract(camera);
            Entity entity = mc.level.getEntity(wire.targetId);
            LivingEntity target = entity instanceof LivingEntity living && living.isAlive() ? living : null;
            // The loop above the victim moves with the victim: it rises when the caster pulls the thread up.
            Vec3 topWorld = target != null
                    ? target.getPosition(partial).add(0, target.getBbHeight() + TOP_ABOVE, 0) : wire.top;
            Vec3 top = topWorld.subtract(camera);
            Vec3 neck = top;
            float height = 0F, radius = 0F;
            if (target != null) {
                Vec3 feet = target.getPosition(partial);
                lastFeetY = feet.y;
                lastTopY = topWorld.y;
                height = target.getBbHeight();
                radius = target.getBbWidth() * 0.55F + 0.04F;
                neck = feet.add(0, height * 0.80D, 0).subtract(camera);
            }
            float pulseAge = releaseAge >= 0 ? -1F : age % PULSE_TICKS;
            drawn.add(new Drawn(wire, hand, top, neck, target != null, height, radius,
                    age, fade, pulseAge, releaseAge));
        }
        if (drawn.isEmpty()) return;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int segs = 0, coils = 0, glints = 0;

        // The buffer source shares one arena between render types: flush the
        // thread/coil pass, then the glint pass.
        VertexConsumer thread = buffers.getBuffer(THREAD_RENDER);
        for (Drawn d : drawn) segs += drawThreads(thread, matrix, d, mc);
        for (Drawn d : drawn) coils += drawCoils(thread, matrix, d);
        buffers.endBatch(THREAD_RENDER);

        VertexConsumer glint = buffers.getBuffer(GLINT_RENDER);
        for (Drawn d : drawn) glints += drawGlints(glint, matrix, d);
        buffers.endBatch(GLINT_RENDER);

        pose.popPose();
        wiresDrawn += drawn.size();
        segmentsDrawn += segs;
        coilsDrawn += coils;
        glintsDrawn += glints;
        targetsDrawn = drawn.size();
    }

    /** The caster's hand anchor for this frame: forward and right of the eyes, as the thread leaves the grip. */
    private static Vec3 handAnchor(LivingEntity caster, float partial) {
        Vec3 eye = caster.getEyePosition(partial);
        Vec3 dir = caster.getViewVector(partial);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        return eye.add(dir.scale(0.45D)).add(right.scale(0.32D)).subtract(0, 0.32D, 0);
    }

    /** Hand-to-anchor wire and the vertical drop to the victim's neck: a soft halo ribbon and a crisp core. */
    private static int drawThreads(VertexConsumer vc, Matrix4f matrix, Drawn d, Minecraft mc) {
        float scale = d.wire.scale;
        int segs = 0;
        // Every tenth tick the wire shivers while it tightens.
        float shiver = 0F;
        if (d.pulseAge >= 0F && d.pulseAge < 4F) {
            float k = 1F - d.pulseAge / 4F;
            shiver = 0.010F * scale * k * (float) Math.sin((d.age + d.wire.seed) * 2.7F);
        }
        segs += ribbon(vc, matrix, d.hand, d.top, 0.055F * scale, 190, 130, 255, (int) (58 * d.fade), shiver);
        segs += ribbon(vc, matrix, d.hand, d.top, 0.013F * scale, 248, 240, 255, (int) (242 * d.fade), shiver);
        if (d.hasTarget) {
            segs += ribbon(vc, matrix, d.top, d.neck, 0.055F * scale, 190, 130, 255, (int) (58 * d.fade), -shiver);
            segs += ribbon(vc, matrix, d.top, d.neck, 0.013F * scale, 248, 240, 255, (int) (242 * d.fade), -shiver);
        }
        return segs;
    }

    /** Two thin coils of wire wound around the victim's neck, as in the frame. */
    private static int drawCoils(VertexConsumer vc, Matrix4f matrix, Drawn d) {
        if (!d.hasTarget) return 0;
        float scale = d.wire.scale;
        int coils = 0;
        for (int ring = 0; ring < 2; ring++) {
            Vec3 centre = d.neck.add(0, d.height * (ring == 0 ? 0.0F : -0.09F), 0);
            float tilt = ring == 0 ? 0.16F : -0.22F;
            float phase = d.age * 0.05F + ring * 1.3F + d.wire.seed;
            band(vc, matrix, centre, d.radius, tilt, phase, 0.045F * scale, 190, 130, 255, (int) (64 * d.fade));
            band(vc, matrix, centre, d.radius, tilt, phase, 0.012F * scale, 248, 240, 255, (int) (238 * d.fade));
            coils++;
        }
        return coils;
    }

    /** A glint on the neck at every pulse, a spark at the anchor on cast and a flash when the wire snaps. */
    private static int drawGlints(VertexConsumer vc, Matrix4f matrix, Drawn d) {
        float scale = d.wire.scale;
        int glints = 0;
        if (d.releaseAge >= 0F) {
            if (d.releaseAge < 5F) {
                float k = d.releaseAge / 5F;
                float size = (0.16F + 0.20F * k) * scale;
                glints += drawBillboard(vc, matrix, d.neck, size, 0F, 236, 214, 255, (int) (220 * (1F - k) * d.fade)) ? 1 : 0;
            }
            return glints;
        }
        if (d.age < 5F) {
            float k = d.age / 5F;
            glints += drawBillboard(vc, matrix, d.top, (0.14F + 0.16F * k) * scale, d.age * 0.4F,
                    236, 214, 255, (int) (210 * (1F - k))) ? 1 : 0;
        }
        if (d.hasTarget && d.pulseAge >= 0F && d.pulseAge < 4F) {
            float k = d.pulseAge / 4F;
            float size = (0.12F + 0.14F * k) * scale;
            glints += drawBillboard(vc, matrix, d.neck, size, d.age * 0.3F + d.wire.seed,
                    246, 232, 255, (int) (235 * (1F - k) * d.fade)) ? 1 : 0;
        }
        return glints;
    }

    /**
     * A camera-facing strip from {@code a} to {@code b}. The thread texture is
     * mapped across the strip (bright core in the middle rows) and the shiver
     * bends the strip at its midpoint so the wire visibly trembles.
     */
    private static int ribbon(VertexConsumer vc, Matrix4f matrix, Vec3 a, Vec3 b, float halfWidth,
                              int r, int g, int bl, int alpha, float shiver) {
        Vec3 delta = b.subtract(a);
        double length = delta.length();
        if (length < 0.03 || alpha < 4) return 0;
        Vec3 dir = delta.scale(1.0 / length);
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 view = mid.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : mid.normalize();
        Vec3 side = dir.cross(view);
        if (side.lengthSqr() < 1.0E-6) side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        int segs = 0;
        if (Math.abs(shiver) < 1.0E-4) {
            strip(vc, matrix, a, b, side, halfWidth, r, g, bl, alpha);
            segs++;
        } else {
            Vec3 bend = a.add(delta.scale(0.5)).add(side.scale(shiver));
            strip(vc, matrix, a, bend, side, halfWidth, r, g, bl, alpha);
            strip(vc, matrix, bend, b, side, halfWidth, r, g, bl, alpha);
            segs += 2;
        }
        return segs;
    }

    private static void strip(VertexConsumer vc, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 side, float halfWidth,
                              int r, int g, int bl, int alpha) {
        Vec3 aL = a.add(side.scale(halfWidth));
        Vec3 aR = a.subtract(side.scale(halfWidth));
        Vec3 bL = b.add(side.scale(halfWidth));
        Vec3 bR = b.subtract(side.scale(halfWidth));
        vertex(vc, matrix, aL, 0F, 0F, r, g, bl, alpha);
        vertex(vc, matrix, bL, 1F, 0F, r, g, bl, alpha);
        vertex(vc, matrix, bR, 1F, 1F, r, g, bl, alpha);
        vertex(vc, matrix, aR, 0F, 1F, r, g, bl, alpha);
    }

    /** One wire loop around the neck: a vertical ribbon bent into a tilted ring. */
    private static void band(VertexConsumer vc, Matrix4f matrix, Vec3 centre, float radius, float tilt, float phase,
                             float halfWidth, int r, int g, int bl, int alpha) {
        for (int i = 0; i < COIL_SEGMENTS; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / COIL_SEGMENTS);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / COIL_SEGMENTS);
            Vec3 p0 = ringPoint(centre, radius, tilt, phase, a0);
            Vec3 p1 = ringPoint(centre, radius, tilt, phase, a1);
            vertex(vc, matrix, p0.add(0, halfWidth, 0), 0F, 0F, r, g, bl, alpha);
            vertex(vc, matrix, p1.add(0, halfWidth, 0), 1F, 0F, r, g, bl, alpha);
            vertex(vc, matrix, p1.subtract(0, halfWidth, 0), 1F, 1F, r, g, bl, alpha);
            vertex(vc, matrix, p0.subtract(0, halfWidth, 0), 0F, 1F, r, g, bl, alpha);
        }
    }

    private static Vec3 ringPoint(Vec3 centre, float radius, float tilt, float phase, float angle) {
        double x = Math.cos(angle) * radius;
        double z = Math.sin(angle) * radius;
        double y = Math.sin(angle + phase) * radius * tilt;
        return centre.add(x, y, z);
    }

    /** A camera-facing glint billboard in camera-relative coordinates. */
    private static boolean drawBillboard(VertexConsumer vc, Matrix4f matrix, Vec3 c, float halfSize,
                                         float roll, int r, int g, int bl, int alpha) {
        if (alpha < 4) return false;
        Vec3 view = c.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.normalize();
        Vec3 right = new Vec3(0, 1, 0).cross(view);
        if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = view.cross(right).normalize();
        if (roll != 0F) {
            float cs = Mth.cos(roll), sn = Mth.sin(roll);
            Vec3 r2 = right.scale(cs).add(up.scale(sn));
            Vec3 u2 = up.scale(cs).subtract(right.scale(sn));
            right = r2;
            up = u2;
        }
        Vec3 rw = right.scale(halfSize), uh = up.scale(halfSize);
        vertex(vc, matrix, c.subtract(rw).add(uh), 0F, 0F, r, g, bl, alpha);
        vertex(vc, matrix, c.add(rw).add(uh), 1F, 0F, r, g, bl, alpha);
        vertex(vc, matrix, c.add(rw).subtract(uh), 1F, 1F, r, g, bl, alpha);
        vertex(vc, matrix, c.subtract(rw).subtract(uh), 0F, 1F, r, g, bl, alpha);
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
