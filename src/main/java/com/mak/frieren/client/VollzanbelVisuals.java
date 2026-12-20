package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.VollzanbelFxPayload;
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
 * Vollzanbel's hellfire torrent, drawn in the level pass when the server
 * reports a cast.
 *
 * All art is reworked from Iron's Spells assets (see tools/spell_textures.py):
 * {@code vollzanbel_orb.png} is a white-pink core with a lavender halo built
 * from {@code ray/ribbon_glow.png}; {@code vollzanbel_tongue.png} recolours
 * Iron's {@code flame.png} frames into crimson, indigo and dark-hearted flame
 * licks at their native 16x32 size; {@code vollzanbel_puff.png} does the same
 * for Iron's {@code fireball/fire_4..7.png} clusters (native 48x24 frames, no
 * blurring upscale);
 * {@code vollzanbel_streak.png} is a white-pink slash carried by the falloff of
 * {@code ribbon_glow.png} and the droplet profile of {@code fire_riptide.png}.
 *
 * The cast packet carries the cone the server resolved (origin, direction,
 * reach, both cone slopes and the scale factor). Every length, lateral offset
 * and flame size below is derived from those values: the stream is exactly
 * {@code reach} long, its lateral spread at distance {@code d} is
 * {@code d * tanH} by {@code d * tanV}, and every flame is sized by
 * {@code scale}. A level-V torrent is therefore longer and wider on screen than
 * a level-I one, matching the area that was actually scorched.
 *
 * Timeline (26 ticks): a white-pink orb flashes at the caster (0–8), then the
 * torrent rushes forward with puffs, licking tongues and bright diagonal
 * slashes; from tick 3 every struck target (or the far end of the cone when
 * nothing was hit) is engulfed by a flash, swirling puffs and climbing flames;
 * from tick 7 red embers drift up and out as the torrent dies.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class VollzanbelVisuals {
    private static final ResourceLocation TONGUE_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/vollzanbel_tongue.png");
    private static final ResourceLocation PUFF_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/vollzanbel_puff.png");
    private static final ResourceLocation STREAK_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/vollzanbel_streak.png");
    private static final ResourceLocation ORB_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/vollzanbel_orb.png");
    private static final RenderType TONGUE_RENDER = RenderType.entityTranslucentEmissive(TONGUE_TEX);
    private static final RenderType PUFF_RENDER = RenderType.entityTranslucentEmissive(PUFF_TEX);
    private static final RenderType STREAK_RENDER = RenderType.entityTranslucentEmissive(STREAK_TEX);
    private static final RenderType ORB_RENDER = RenderType.entityTranslucentEmissive(ORB_TEX);

    private static final int LIFE = 26;
    private static final int PUFFS = 30;
    private static final int TONGUES = 26;
    private static final int STREAKS = 18;
    private static final int EMBERS = 22;
    private static final int BURST_PUFFS = 3;
    private static final int BURST_TONGUES = 2;

    private static final class Cast {
        final Vec3 origin;
        final Vec3 dir;
        final Vec3 right;
        final Vec3 up;
        final Vec3[] bursts;
        final float reach;
        final float tanH;
        final float tanV;
        final float scale;
        final int targets;
        final long born;
        final int seed;

        Cast(Vec3 origin, Vec3 dir, float reach, float tanH, float tanV, float scale,
             Vec3[] targets, long born, int seed) {
            this.origin = origin;
            this.dir = dir;
            this.reach = reach;
            this.tanH = tanH;
            this.tanV = tanV;
            this.scale = scale;
            this.targets = targets.length;
            Vec3 r = dir.cross(new Vec3(0, 1, 0));
            if (r.lengthSqr() < 1.0E-6) r = new Vec3(1, 0, 0);
            this.right = r.normalize();
            this.up = this.right.cross(dir).normalize();
            if (targets.length > 0) {
                this.bursts = targets;
            } else {
                // Nothing was hit: the torrent still breaks apart at the far
                // end of the cone the server resolved.
                this.bursts = new Vec3[]{origin.add(dir.scale(reach))};
            }
            this.born = born;
            this.seed = seed;
        }
    }

    private static final List<Cast> ACTIVE = new ArrayList<>();
    private static int nextSeed = 1;

    /** Counters for the client smoke test: prove the pass ran and what it drew. */
    public static int puffsDrawn;
    public static int tonguesDrawn;
    public static int streaksDrawn;
    public static int orbsDrawn;
    public static int burstsDrawn;
    public static int castsDrawn;

    /** Geometry of the most recent cast packet; the smoke test compares it with the server values. */
    public static volatile float lastReach = -1F;
    public static volatile float lastTanH = -1F;
    public static volatile float lastTanV = -1F;
    public static volatile float lastScale = -1F;
    public static volatile int lastTargets = -1;

    private VollzanbelVisuals() {}

    /** Called on the client when {@code frieren:vollzanbel_fx} arrives. */
    public static void addCast(float[] data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data.length < VollzanbelFxPayload.HEADER) return;
        Vec3 origin = new Vec3(data[0], data[1], data[2]);
        Vec3 dir = new Vec3(data[3], data[4], data[5]);
        if (dir.lengthSqr() < 1.0E-6) dir = new Vec3(0, 0, -1);
        dir = dir.normalize();
        float reach = Math.max(1.0F, data[6]);
        float tanH = Math.max(0.05F, data[7]);
        float tanV = Math.max(0.05F, data[8]);
        float scale = Math.max(0.1F, data[9]);
        int count = Math.max(0, Math.min(VollzanbelFxPayload.MAX_TARGETS, (int) data[10]));
        count = Math.min(count, (data.length - VollzanbelFxPayload.HEADER) / 3);
        Vec3[] targets = new Vec3[count];
        for (int i = 0; i < count; i++) {
            int o = VollzanbelFxPayload.HEADER + i * 3;
            targets[i] = new Vec3(data[o], data[o + 1], data[o + 2]);
        }
        ACTIVE.add(new Cast(origin, dir, reach, tanH, tanV, scale, targets, mc.level.getGameTime(), nextSeed++));
        lastReach = reach;
        lastTanH = tanH;
        lastTanV = tanV;
        lastScale = scale;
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
        int puffs = 0, tongues = 0, streaks = 0, orbs = 0, bursts = 0, casts = 0;
        for (Cast cast : new ArrayList<>(ACTIVE)) {
            float age = (now - cast.born) + partial;
            if (age < 0F || age > LIFE) continue;
            casts++;
            // The buffer source shares one arena between render types: draw and
            // flush each type before taking the next buffer.
            VertexConsumer orb = buffers.getBuffer(ORB_RENDER);
            orbs += drawOrbs(orb, matrix, cast, age, camera);
            bursts += cast.bursts.length;
            buffers.endBatch(ORB_RENDER);

            VertexConsumer puff = buffers.getBuffer(PUFF_RENDER);
            puffs += drawPuffs(puff, matrix, cast, age, camera);
            buffers.endBatch(PUFF_RENDER);

            VertexConsumer tongue = buffers.getBuffer(TONGUE_RENDER);
            tongues += drawTongues(tongue, matrix, cast, age, camera);
            buffers.endBatch(TONGUE_RENDER);

            VertexConsumer streak = buffers.getBuffer(STREAK_RENDER);
            streaks += drawStreaks(streak, matrix, cast, age, camera);
            buffers.endBatch(STREAK_RENDER);
        }
        pose.popPose();
        orbsDrawn += orbs;
        puffsDrawn += puffs;
        tonguesDrawn += tongues;
        streaksDrawn += streaks;
        burstsDrawn += bursts;
        castsDrawn += casts;
    }

    /** Orb at the caster, impact flashes on the targets and closing red embers. */
    private static int drawOrbs(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float global = 1F - Mth.clamp((age - (LIFE - 6)) / 6F, 0F, 1F);
        if (age <= 8F) {
            float grow = Mth.clamp(age / 3F, 0F, 1F);
            float fade = 1F - Mth.clamp((age - 4F) / 4F, 0F, 1F);
            float pulse = 0.9F + 0.1F * Mth.sin(age * 2.4F);
            float size = (0.55F + 0.7F * grow) * cast.scale * pulse;
            Vec3 pos = cast.origin.add(cast.dir.scale(0.35F + 0.4F * grow)).subtract(cam);
            if (drawBillboard(vc, matrix, pos, size, size, age * 0.6F, 0F, 1F, 255, 234, 246, (int) (245 * fade))) drawn++;
            if (drawBillboard(vc, matrix, pos, size * 0.6F, size * 0.6F, -age * 0.8F, 0F, 1F, 255, 255, 255, (int) (255 * fade))) drawn++;
        }
        if (age >= 3F) {
            float t = age - 3F;
            float fade = 1F - Mth.clamp(t / 10F, 0F, 1F);
            if (fade > 0.02F) {
                for (int i = 0; i < cast.bursts.length; i++) {
                    Vec3 c = cast.bursts[i].subtract(cam);
                    float size = (1.05F + 0.38F * t) * cast.scale * (0.85F + 0.15F * hash(cast.seed, i, 41));
                    if (drawBillboard(vc, matrix, c, size, size, t * 0.35F + i, 0F, 1F, 255, 214, 236, (int) (230 * fade * fade))) drawn++;
                    if (drawBillboard(vc, matrix, c.add(0, 0.15F * cast.scale, 0), size * 0.62F, size * 0.62F,
                            -t * 0.5F + i, 0F, 1F, 255, 255, 255, (int) (235 * fade * fade))) drawn++;
                }
            }
        }
        for (int i = 0; i < EMBERS; i++) {
            float delay = 7F + hash(cast.seed, i, 61) * 8F;
            float t = age - delay;
            if (t < 0F) continue;
            float life = (LIFE - delay) * (0.7F + 0.3F * hash(cast.seed, i, 62));
            float u = t / life;
            if (u > 1F) continue;
            float d = cast.reach * (0.18F + 0.72F * hash(cast.seed, i, 63));
            float ang = hash(cast.seed, i, 64) * (float) (Math.PI * 2) + t * 0.07F;
            float frac = 0.15F + 0.8F * hash(cast.seed, i, 65);
            Vec3 p = cast.origin.add(cast.dir.scale(d))
                    .add(cast.right.scale(Math.cos(ang) * frac * d * cast.tanH))
                    .add(cast.up.scale(Math.sin(ang) * frac * d * cast.tanV));
            p = p.add(cast.up.scale(t * 0.045F * (0.5F + hash(cast.seed, i, 66))))
                    .add(cast.dir.scale(t * 0.03F))
                    .subtract(cam);
            float size = (0.10F + 0.10F * hash(cast.seed, i, 67)) * cast.scale * (1F + u * 0.6F);
            int alpha = (int) (235 * Math.pow(1F - u, 1.4F) * Math.min(1F, t / 1.5F) * global);
            if (drawBillboard(vc, matrix, p, size, size, t * 0.15F, 0F, 1F, 255, 140, 152, alpha)) drawn++;
        }
        return drawn;
    }

    /** Billowing clouds carried forward through the cone, plus targets engulfed on impact. */
    private static int drawPuffs(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float global = 1F - Mth.clamp((age - (LIFE - 5)) / 5F, 0F, 1F);
        for (int i = 0; i < PUFFS; i++) {
            float h1 = hash(cast.seed, i, 1), h2 = hash(cast.seed, i, 2), h3 = hash(cast.seed, i, 3);
            float h4 = hash(cast.seed, i, 4), h5 = hash(cast.seed, i, 5), h6 = hash(cast.seed, i, 6);
            float delay = h1 * 3.5F;
            float t = (age - delay) / (14F + h2 * 7F);
            if (t < 0F || t > 1.3F) continue;
            float travel = Mth.clamp(t, 0F, 1F);
            float ease = 1F - (1F - travel) * (1F - travel);
            float d = cast.reach * (0.05F + 0.95F * h3) * ease;
            float ang = h4 * (float) (Math.PI * 2)
                    + age * (0.05F + 0.07F * h5) * (h2 < 0.5F ? 1F : -1F)
                    + travel * (h6 - 0.5F) * 1.4F;
            // Every third puff is a dark indigo heart mass riding the axis; the rest
            // are crimson and pale-pink billows around it, as in the anime torrent.
            boolean heart = i % 3 == 0;
            float frac = heart ? 0.05F + 0.28F * h5 : 0.30F + 0.66F * (float) Math.sqrt(h5);
            Vec3 pos = cast.origin.add(cast.dir.scale(d))
                    .add(cast.right.scale(Math.cos(ang) * frac * d * cast.tanH))
                    .add(cast.up.scale(Math.sin(ang) * frac * d * cast.tanV));
            pos = pos.add(cast.up.scale(0.05F * cast.scale * age * (0.4F + h6)));
            float size = (0.62F + 0.105F * d) * cast.scale * (heart ? 1.22F : 1F);
            float halfW = size * (1F + 0.4F * Mth.clamp(t - 1F, 0F, 0.3F));
            float halfH = halfW * 0.5F;
            // Iron's 4-frame fireball sheet: frames 0/2 are recoloured as dark
            // indigo hearts, frames 1/3 as crimson and pale-pink billows.
            int frame = heart ? ((i / 3 + (int) (age * 0.22F)) & 1) * 2 : 1 + (((i + (int) (age * 0.32F)) & 1) * 2);
            float u0 = frame * 0.25F;
            int alpha = (int) ((heart ? 228 : 200) * Mth.clamp((age - delay) / 2F, 0F, 1F)
                    * (1F - Mth.clamp((t - 0.78F) / 0.5F, 0F, 1F)) * global);
            double roll = (h4 - 0.5F) * 1.2F + age * (h3 - 0.5F) * 0.12F;
            int r = heart ? 206 : 255;
            int g = heart ? 196 : 228;
            int b = heart ? 240 : 236;
            if (drawBillboard(vc, matrix, pos.subtract(cam), halfW, halfH, roll, u0, u0 + 0.25F, r, g, b, alpha)) drawn++;
        }
        if (age >= 3.5F) {
            float t = age - 3.5F;
            float fade = (1F - Mth.clamp(t / 11F, 0F, 1F)) * global;
            if (fade > 0.03F) {
                for (int b = 0; b < cast.bursts.length; b++) {
                    Vec3 center = cast.bursts[b];
                    for (int k = 0; k < BURST_PUFFS; k++) {
                        float h = hash(cast.seed, b * 7 + k, 21);
                        float ang = k * (float) (Math.PI * 2 / 3) + t * (0.12F + 0.05F * h) + h * 2F;
                        float rad = (0.45F + 0.25F * h) * cast.scale * (0.8F + 0.05F * t);
                        Vec3 pos = center
                                .add(cast.right.scale(Math.cos(ang) * rad))
                                .add(cast.dir.scale(Math.sin(ang) * rad))
                                .add(cast.up.scale((-0.35F + 0.09F * t + 0.2F * h) * cast.scale));
                        float size = (0.85F + 0.055F * t) * cast.scale * (0.85F + 0.3F * h);
                        int frame = (k + (int) (age * 0.4F)) & 3;
                        float u0 = frame * 0.25F;
                        int alpha = (int) (215 * fade * fade);
                        if (drawBillboard(vc, matrix, pos.subtract(cam), size, size * 0.5F, ang + t * 0.2F,
                                u0, u0 + 0.25F, 255, 238, 244, alpha)) drawn++;
                    }
                }
            }
        }
        return drawn;
    }

    /** Flame tongues licking along the stream and climbing out of engulfed targets. */
    private static int drawTongues(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float global = 1F - Mth.clamp((age - (LIFE - 6)) / 6F, 0F, 1F);
        for (int i = 0; i < TONGUES; i++) {
            float h1 = hash(cast.seed, i, 11), h2 = hash(cast.seed, i, 12), h3 = hash(cast.seed, i, 13);
            float h4 = hash(cast.seed, i, 14), h5 = hash(cast.seed, i, 15);
            float delay = h1 * 4F;
            float t = age - delay;
            if (t < 0F) continue;
            float advance = t * 0.24F * cast.scale;
            float along = Math.min(cast.reach * 0.96F, 0.35F + advance + h4 * cast.reach * 0.18F);
            float ang = h2 * (float) (Math.PI * 2) + t * (h5 - 0.5F) * 0.16F;
            float frac = 0.15F + 0.75F * h3;
            Vec3 base = cast.origin.add(cast.dir.scale(along))
                    .add(cast.right.scale(Math.cos(ang) * frac * along * cast.tanH))
                    .add(cast.up.scale(Math.sin(ang) * frac * along * cast.tanV));
            Vec3 fan = cast.dir
                    .add(cast.right.scale((h4 - 0.5F) * 0.9F * cast.tanH))
                    .add(cast.up.scale((h5 - 0.5F) * 0.7F * cast.tanV));
            if (fan.lengthSqr() < 1.0E-6) fan = cast.dir;
            fan = fan.normalize();
            float stretch = 0.82F + 0.22F * Mth.sin(age * 0.8F + h1 * 6.28F);
            float len = Math.min(cast.reach - along * 0.6F, cast.reach * (0.30F + 0.26F * h2) * stretch);
            if (len < 0.3F) continue;
            float halfW = 0.40F * cast.scale * (0.75F + 0.5F * h3);
            int frame = (i + (int) (age * 0.36F)) & 3;
            float u0 = frame * 0.25F;
            int alpha = (int) (238 * Mth.clamp(t / 2F, 0F, 1F)
                    * (1F - Mth.clamp((age - (LIFE - 7)) / 7F, 0F, 1F)) * global);
            if (alpha < 4) continue;
            double roll = (h1 - 0.5F) * 1.5F + Mth.sin(age * 0.22F + h3 * 6.28F) * 0.35F;
            int r = frame == 0 ? 255 : frame == 2 ? 245 : 238;
            int g = frame == 0 ? 244 : frame == 2 ? 236 : 230;
            int b = frame == 0 ? 248 : 255;
            if (drawStreamTongue(vc, matrix, base.subtract(cam), fan, len, halfW, roll, u0, u0 + 0.25F, r, g, b, alpha)) drawn++;
        }
        if (age >= 4F) {
            float t = age - 4F;
            float fade = (1F - Mth.clamp(t / 12F, 0F, 1F)) * global;
            if (fade > 0.03F) {
                for (int b = 0; b < cast.bursts.length; b++) {
                    Vec3 center = cast.bursts[b];
                    for (int k = 0; k < BURST_TONGUES; k++) {
                        float h = hash(cast.seed, b * 11 + k, 25);
                        float side = (k == 0 ? -1F : 1F) * (0.28F + 0.18F * h) * cast.scale;
                        Vec3 base = center.add(cast.right.scale(side))
                                .add(cast.dir.scale((h - 0.5F) * 0.4F * cast.scale))
                                .add(cast.up.scale(-0.55F * cast.scale));
                        Vec3 fan = cast.up.scale(1.0F)
                                .add(cast.right.scale(side * 0.5F))
                                .add(cast.dir.scale((h - 0.5F) * 0.35F));
                        fan = fan.normalize();
                        float stretch = 0.85F + 0.2F * Mth.sin(age * 0.9F + h * 6.28F);
                        float len = (2.1F + 0.7F * h) * cast.scale * stretch;
                        float halfW = 0.52F * cast.scale * (0.85F + 0.3F * h);
                        int frame = (k + b + (int) (age * 0.38F)) & 3;
                        float u0 = frame * 0.25F;
                        int alpha = (int) (232 * fade * fade);
                        if (drawStreamTongue(vc, matrix, base.subtract(cam), fan, len, halfW, h * 3F + t * 0.1F,
                                u0, u0 + 0.25F, 255, 240, 246, alpha)) drawn++;
                    }
                }
            }
        }
        return drawn;
    }

    /** Fast white-pink slashes that stitch the cone together. */
    private static int drawStreaks(VertexConsumer vc, Matrix4f matrix, Cast cast, float age, Vec3 cam) {
        int drawn = 0;
        float global = 1F - Mth.clamp((age - (LIFE - 6)) / 6F, 0F, 1F);
        for (int i = 0; i < STREAKS; i++) {
            float h1 = hash(cast.seed, i, 31), h2 = hash(cast.seed, i, 32), h3 = hash(cast.seed, i, 33);
            float h4 = hash(cast.seed, i, 34), h5 = hash(cast.seed, i, 35);
            float delay = h1 * 2F;
            float t = (age - delay) / (6.5F + 3.5F * h2);
            if (t < 0F || t > 1.2F) continue;
            float d = Math.min(cast.reach * 1.02F, cast.reach * (0.08F + 0.55F * h3 + 0.55F * t));
            float ang = h4 * (float) (Math.PI * 2) + t * 1.3F;
            float frac = 0.12F + 0.8F * h5;
            Vec3 center = cast.origin.add(cast.dir.scale(d))
                    .add(cast.right.scale(Math.cos(ang) * frac * d * cast.tanH))
                    .add(cast.up.scale(Math.sin(ang) * frac * d * cast.tanV));
            // Bold white slashes cutting diagonally across the stream, as in the close-up frames.
            Vec3 fan = cast.dir
                    .add(cast.right.scale((h2 - 0.5F) * 1.5F))
                    .add(cast.up.scale((h3 - 0.5F) * 1.0F));
            fan = fan.normalize();
            float len = (2.4F + 3.0F * h1) * cast.scale;
            float halfW = 0.14F * cast.scale * (0.7F + 0.6F * h2);
            float envelope = Mth.sin((float) Math.PI * Mth.clamp(t / 1.2F, 0F, 1F));
            int alpha = (int) (255 * Math.pow(Math.max(0F, envelope), 0.5F) * global);
            double roll = (h4 - 0.5F) * 1.2F;
            if (drawSlash(vc, matrix, center.subtract(cam), fan, len, halfW, roll, 255, 246, 252, alpha)) drawn++;
        }
        return drawn;
    }

    /**
     * Keeps the flame readable from the caster's own eyes: billboards within about
     * a block fade out and reach full strength three blocks away, so a first-person
     * cast shows the torrent rushing ahead instead of filling the screen with quads.
     * The third-person camera sits well outside this range and is unaffected.
     */
    private static int nearFade(Vec3 relativeToCamera, int alpha) {
        float dist = (float) relativeToCamera.length();
        float fade = Mth.clamp((dist - 0.9F) / 2.2F, 0.06F, 1F);
        return (int) (alpha * fade);
    }

    private static boolean drawStreamTongue(VertexConsumer vc, Matrix4f matrix, Vec3 base, Vec3 fan, float len, float halfW,
                                            double roll, float u0, float u1, int r, int g, int b, int alpha) {
        if (alpha < 4) return false;
        Vec3 mid = base.add(fan.scale(len * 0.5));
        alpha = nearFade(mid, alpha);
        if (alpha < 4) return false;
        Vec3 view = mid.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : mid.normalize();
        Vec3 side = fan.cross(view);
        if (side.lengthSqr() < 1.0E-5) side = fan.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-5) side = new Vec3(1, 0, 0);
        side = side.normalize();
        if (roll != 0) side = rotate(side, fan, roll);
        Vec3 tip = base.add(fan.scale(len));
        Vec3 tl = tip.subtract(side.scale(halfW * 1.12));
        Vec3 tr = tip.add(side.scale(halfW * 1.12));
        Vec3 br = base.add(side.scale(halfW));
        Vec3 bl = base.subtract(side.scale(halfW));
        quad(vc, matrix, tl, u0, 0F, tr, u1, 0F, br, u1, 1F, bl, u0, 1F, r, g, b, alpha);
        return true;
    }

    private static boolean drawSlash(VertexConsumer vc, Matrix4f matrix, Vec3 center, Vec3 fan, float len, float halfW,
                                     double roll, int r, int g, int b, int alpha) {
        if (alpha < 4) return false;
        alpha = nearFade(center, alpha);
        if (alpha < 4) return false;
        Vec3 view = center.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : center.normalize();
        Vec3 side = fan.cross(view);
        if (side.lengthSqr() < 1.0E-5) side = fan.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-5) side = new Vec3(1, 0, 0);
        side = side.normalize();
        if (roll != 0) side = rotate(side, fan, roll);
        Vec3 back = center.subtract(fan.scale(len * 0.5));
        Vec3 front = center.add(fan.scale(len * 0.5));
        Vec3 backL = back.subtract(side.scale(halfW)), backR = back.add(side.scale(halfW));
        Vec3 frontL = front.subtract(side.scale(halfW)), frontR = front.add(side.scale(halfW));
        quad(vc, matrix, frontL, 0F, 0F, frontR, 1F, 0F, backR, 1F, 1F, backL, 0F, 1F, r, g, b, alpha);
        return true;
    }

    /** A camera-facing billboard quad in camera-relative coordinates. */
    private static boolean drawBillboard(VertexConsumer vc, Matrix4f matrix, Vec3 c, double halfW, double halfH,
                                         double roll, float u0, float u1, int r, int g, int b, int alpha) {
        if (alpha < 4) return false;
        alpha = nearFade(c, alpha);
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

    private static Vec3 rotate(Vec3 v, Vec3 axis, double angle) {
        double cs = Math.cos(angle), sn = Math.sin(angle);
        return v.scale(cs).add(axis.cross(v).scale(sn)).add(axis.scale(axis.dot(v) * (1.0 - cs)));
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
