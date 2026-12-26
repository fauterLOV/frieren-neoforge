package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.VollzanbelFxPayload;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

import static com.mak.frieren.client.SpellInk.ramp;
import static com.mak.frieren.client.SpellInk.sample;

/** Swept world-space flame volumes, with separate pigment and additive heat passes. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class VollzanbelVisuals {
    private static final RenderType MATERIAL = FrierenRenderTypes.VOLLZANBEL;
    private static final RenderType LIGHT = FrierenRenderTypes.VOLLZANBEL_LIGHT;
    private static final int LIFE = 26;
    private static final int IGNITION = 0, FLAME = 1, CINDER = 2, BLOSSOM = 3, ASH = 4;
    private static final int HEAT_FLOW = 5, HEAT_MARK = 6, PLUME = 7;
    private static final int STEPS = 24;
    private static final List<Cast> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed = 1;

    // Keep the smoke-test API: a puff is now an ash curl, a streak a flying cinder.
    public static int puffsDrawn, tonguesDrawn, streaksDrawn, orbsDrawn, burstsDrawn, castsDrawn;
    public static volatile float lastReach = -1F, lastTanH = -1F, lastTanV = -1F, lastScale = -1F;
    public static volatile int lastTargets = -1;

    private VollzanbelVisuals() {}

    private record Cast(Vec3 origin, Vec3 dir, Vec3 side, Vec3 up, float reach, float tanH, float tanV,
                        float scale, Vec3[] targets, long born, int key) {
        Vec3 point(double along, double lateral, double vertical) {
            double d = along * reach;
            return origin.add(dir.scale(d)).add(side.scale(d * tanH * lateral)).add(up.scale(d * tanV * vertical));
        }
    }

    public static void addCast(float[] data) {
        Minecraft mc = Minecraft.getInstance();
        int header = VollzanbelFxPayload.HEADER;
        if (mc.level == null || data.length < header) return;
        Vec3 origin = new Vec3(data[0], data[1], data[2]);
        Vec3 dir = new Vec3(data[3], data[4], data[5]).normalize();
        if (dir.lengthSqr() < 0.5) return;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir).normalize();
        int count = Math.max(0, Math.min(Math.min((int) data[10], VollzanbelFxPayload.MAX_TARGETS),
                (data.length - header) / 3));
        Vec3[] targets = new Vec3[count];
        for (int i = 0; i < count; i++) {
            int at = header + i * 3;
            targets[i] = new Vec3(data[at], data[at + 1], data[at + 2]);
        }
        lastReach = Math.max(1F, data[6]);
        lastTanH = Math.max(0.05F, data[7]);
        lastTanV = Math.max(0.05F, data[8]);
        lastScale = Math.max(0.1F, data[9]);
        lastTargets = count;
        ACTIVE.add(new Cast(origin, dir, side, up, lastReach, lastTanH, lastTanV, lastScale,
                targets, mc.level.getGameTime(), nextSeed++));
        if (ACTIVE.size() > 8) ACTIVE.remove(0);
    }

    public static int activeCasts() {
        return ACTIVE.size();
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(cast -> now - cast.born >= LIFE);
        if (ACTIVE.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f pose = event.getPoseStack().last().pose();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(MATERIAL);
        for (Cast cast : ACTIVE) {
            float age = Math.max(0F, (now - cast.born) + partial);
            draw(new SpellInk(out, pose, camera, age), cast, age, camera, false);
            castsDrawn++;
        }
        buffers.endBatch(MATERIAL);
        VertexConsumer heat = buffers.getBuffer(LIGHT);
        for (Cast cast : ACTIVE) {
            float age = Math.max(0F, (now - cast.born) + partial);
            draw(new SpellInk(heat, pose, camera, age), cast, age, camera, true);
        }
        buffers.endBatch(LIGHT);
    }

    private static void draw(SpellInk ink, Cast c, float age, Vec3 camera, boolean heat) {
        // Looking down the cone, keep the reticle clear while the outer folds pass it.
        boolean inside = c.origin.distanceToSqr(camera) < 2.25;
        float light = inside ? 0.62F : 1F;
        float release = ramp((age - 0.35F) / 2.65F);
        float tail = ramp((age - 9F) / 10F);
        float burn = ramp(age / 1.25F) * (1F - ramp((age - 8F) / 11F));
        float size = c.scale;

        // Dark curls trail the advancing front rather than covering the hot vein.
        for (int i = 0; !heat && i < 9; i++) {
            float t = (age - 1.6F - 7F * sample(c.key, 90 + i)) / 15F;
            if (t <= 0 || t >= 1) continue;
            float seed = sample(c.key, 50 + i);
            double a = seed * Math.PI * 2 + t * 0.5;
            Vec3 point = c.point(0.3 + 0.65 * (1 - (1 - t)*(1 - t)), 0.61*Math.cos(a),
                    0.5*Math.sin(a) + 0.33*t);
            float alpha = 0.62F * ramp(t * 4F) * ramp((1F - t) * 1.6F);
            Vec3[] curl = new Vec3[9];
            for (int j = 0; j < curl.length; j++) {
                double q = j / 8.0, turn = a + q * Math.PI * 1.2;
                curl[j] = point.add(c.side.scale(Math.cos(turn) * size * 0.42 * q))
                        .add(c.up.scale(size * (q * 0.75 + Math.sin(turn) * 0.3 * q)));
            }
            if (ink.tube(curl, size * (0.18F + 0.13F*t), 0.04F*size, ASH, seed, alpha * light, 6)) puffsDrawn++;
        }

        if (release > 0.01F && burn > 0.01F) {
            // Spatial folds retain their silhouette when the observer moves around the cone.
            for (int i = 0; i < 12; i++) {
                boolean axis = i == 11;
                float seed = sample(c.key, i + 7);
                float spread = axis ? 0.07F : i < 8 ? 0.81F : 0.37F;
                float end = release * (axis ? 1F : 0.72F + 0.28F*seed);
                float start = Math.min(1.05F / c.reach, end * 0.9F) + 0.85F * tail;
                if (end - start < 0.025F) continue;
                Vec3[] path = new Vec3[STEPS + 1];
                for (int k = 0; k <= STEPS; k++) {
                    float u = k / (float) STEPS;
                    float along = start + u*(end - start);
                    double phase = (i < 8 ? i * Math.PI / 4 : i * Math.PI * 2 / 3)
                            + 0.45 * Math.sin(4.2*u - 0.23*age) + 0.2 * seed;
                    double reach = spread * (0.50 + 0.48*u + 0.10*Math.sin(8*u - 0.43*age + seed*6.28));
                    path[k] = c.point(along, Math.cos(phase)*reach, Math.sin(phase)*reach + 0.10*u*u);
                }
                float half = size * (axis ? 0.66F : 0.30F + 0.23F*seed);
                half *= 0.15F + 0.85F * ramp((end - start) * 1.85F);
                float alpha = burn * (inside && axis ? 0.18F : light) * (i < 8 ? 0.85F : 1F);
                if (heat) {
                    ink.stroke(path, 0.21F*size, half*2.6F, HEAT_FLOW, seed, alpha*0.025F);
                    ink.tube(path, 0.12F*size, half*0.38F, HEAT_FLOW, seed, alpha*0.045F, 6);
                } else {
                    if (ink.tube(path, 0.15F*size, half, FLAME, seed, alpha, 10)) tonguesDrawn++;
                    // Broad torn sheets connect the volume folds without replacing them.
                    if (!axis) ink.stroke(path, 0.12F*size, half*2.3F, PLUME, seed, alpha*0.56F);
                }
            }
        }
        float charge = (1F - ramp((age - 2F) / 5F)) * light;
        if (charge > 0.01F && ink.mark(c.origin.add(c.dir.scale(1.1)), (0.18F + 0.29F*ramp(age / 2F))
                * (inside ? 0.68F : size), heat ? HEAT_MARK : IGNITION, 0F, heat ? charge*0.025F : charge) && !heat) orbsDrawn++;

        // A miss gets a single break-up at the far end, never a fictitious target.
        for (int i = 0; i < Math.max(1, c.targets.length); i++) {
            Vec3 hit = c.targets.length == 0 ? c.point(1, 0, 0) : c.targets[i];
            float arrival = (float) Math.min(1.0, hit.distanceTo(c.origin) / c.reach) * 2.65F + 0.35F;
            float t = age - arrival;
            if (t < 0F || t > 9F) continue;
            // Bridge the nearest part of the jet to this exact impact, even for off-axis hits.
            Vec3 delta = hit.subtract(c.origin);
            double forward = delta.dot(c.dir);
            if (forward > 0.45 && t < 6F) {
                Vec3 base = c.origin.add(c.dir.scale(forward * 0.48)).add(delta.scale(0.08));
                Vec3[] lick = new Vec3[9];
                float seed = sample(c.key, 160 + i);
                for (int j = 0; j <= 8; j++) {
                    float q = j / 8F;
                    double curl = Math.sin(q*Math.PI) * Math.sin(5*q - age*0.58 + 6.28*seed);
                    lick[j] = base.lerp(hit, q).add(c.up.scale(0.35*size*curl));
                }
                float strength = (1F - ramp(t/6F)) * light;
                if (heat) ink.stroke(lick, 0.40F*size, 0.80F*size, HEAT_FLOW, seed, strength*0.020F);
                else if (ink.tube(lick, 0.27F*size, 0.40F*size, FLAME, seed, strength, 8)) tonguesDrawn++;
            }
            float alpha = (1F - ramp(t / 9F)) * (inside ? 0.73F : 1F);
            if (ink.mark(hit, size * (0.28F + 0.40F*ramp(t/3F)), heat ? HEAT_MARK : BLOSSOM,
                    sample(c.key, 160 + i), heat ? alpha*0.025F : alpha*0.8F) && !heat) burstsDrawn++;
        }
        for (int i = 0; !heat && i < 32; i++) {
            float t = (age - 0.45F - sample(c.key, 200 + i)*10.5F) / 14F;
            if (t <= 0F || t >= 1F) continue;
            float seed = sample(c.key, 240 + i);
            double a = seed * 2*Math.PI;
            double d = 0.11 + 0.85*(1 - (1-t)*(1-t));
            double x = Math.cos(a)*0.95, y = Math.sin(a)*0.81 + t*0.32;
            Vec3 from = c.point(d - 0.095*(1-t), x, y - t*0.04);
            Vec3 to = c.point(d, x, y);
            if (ink.stroke(new Vec3[]{from, to}, 0.060F*size, 0.022F*size, CINDER,
                    seed, ramp(t*5F)*ramp((1-t)*2F))) streaksDrawn++;
        }
    }
}
