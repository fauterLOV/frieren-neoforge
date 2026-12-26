package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.ReelseidenSlicePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Reelseiden's physical cut: creatures split into two halves and blocks burst
 * into fragments.
 *
 * <h2>Creatures</h2>
 * When the server reports that a creature died on the cut, its normal renderer
 * is run twice — once through {@link ClippingBufferSource} keeping the geometry
 * on one side of the cut plane, once keeping the other side. The two halves
 * slide apart, tilt and fall for a moment, then the dying entity is removed by
 * the server as usual. No custom shader, no mixin and no model replacement is
 * involved, so other renderers (EMF, Fresh Animations, armor layers, GeckoLib
 * when it fires {@link RenderLivingEvent}) keep working; renderers that never
 * fire the event simply fall back to the vanilla death animation.
 *
 * <h2>Blocks</h2>
 * For every block the server sliced away, a few small cubes textured with the
 * block's own particle sprite are thrown out of the cut, drift apart and fade.
 * They are pure client-side geometry drawn in the level pass, so the cut costs
 * no entities and no block updates of its own.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ReelseidenSlices {
    /** Ticks a sliced creature is drawn as two halves. */
    private static final int SLICE_LIFE = 18;
    private static final int FRAGMENT_LIFE = 14;
    // A clean cut should read as a brief edge flash. Large opaque cubes hide
    // the target and make the effect look like block debris, so keep only a
    // couple of fine chips from each sliced block.
    private static final int FRAGMENTS_PER_BLOCK = 2;
    private static final int MAX_FRAGMENTS = 48;
    private static final double FRAGMENT_GRAVITY = 0.05D;
    private static final RenderType FRAGMENT_RENDER = RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);

    private static final class Slice {
        final Vec3 point;
        final Vec3 normal;
        final long born;
        final int seed;

        Slice(Vec3 point, Vec3 normal, long born, int seed) {
            this.point = point;
            this.normal = normal;
            this.born = born;
            this.seed = seed;
        }
    }

    private static final class Fragment {
        final Vec3 start;
        final Vec3 vel;
        final float size;
        final float spin;
        final float axisX, axisY, axisZ;
        final long born;
        final int life;
        final int red, green, blue;
        final TextureAtlasSprite sprite;

        Fragment(Vec3 start, Vec3 vel, float size, float spin, float axisX, float axisY, float axisZ,
                 long born, int life, int red, int green, int blue, TextureAtlasSprite sprite) {
            this.start = start;
            this.vel = vel;
            this.size = size;
            this.spin = spin;
            this.axisX = axisX;
            this.axisY = axisY;
            this.axisZ = axisZ;
            this.born = born;
            this.life = life;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.sprite = sprite;
        }
    }

    private static final Map<Integer, Slice> SLICES = ClientFxState.track(new HashMap<>());
    private static final List<Fragment> FRAGMENTS = ClientFxState.track(new ArrayList<>());
    private static final float[] CORNERS = new float[24];
    private static final Vector3f TMP = new Vector3f();
    private static boolean renderingHalves;
    private static int nextSeed = 1;

    /** Halves drawn so far; the client smoke test uses it to prove slicing ran. */
    public static int halvesDrawn;
    public static int fragmentsDrawn;

    private ReelseidenSlices() {}

    /** Called on the client when {@code frieren:reelseiden_slice} arrives. */
    public static void accept(ReelseidenSlicePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (payload.entityId() >= 0) {
            Vec3 normal = new Vec3(payload.nx(), payload.ny(), payload.nz());
            if (normal.lengthSqr() < 1.0E-6) return;
            SLICES.put(payload.entityId(), new Slice(
                    new Vec3(payload.px(), payload.py(), payload.pz()), normal.normalize(), now, nextSeed++));
        } else if (payload.blocks().length > 0) {
            addBlockFragments(mc, payload, now);
        }
    }

    public static boolean isSliced(int entityId) {
        return SLICES.containsKey(entityId);
    }

    public static int activeSlices() {
        return SLICES.size();
    }

    public static int activeFragments() {
        return FRAGMENTS.size();
    }

    private static void addBlockFragments(Minecraft mc, ReelseidenSlicePayload payload, long now) {
        Vec3 normal = new Vec3(payload.nx(), payload.ny(), payload.nz());
        if (normal.lengthSqr() < 1.0E-6) normal = new Vec3(1, 0, 0);
        normal = normal.normalize();
        // Horizontal direction along the cut, so debris also drifts along the slash.
        Vec3 along = new Vec3(-normal.z, 0.0, normal.x);
        Random rng = new Random(now * 31L + payload.blocks().length * 131L);
        for (long packed : payload.blocks()) {
            BlockPos pos = BlockPos.of(packed);
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir()) continue;
            TextureAtlasSprite sprite;
            try {
                sprite = mc.getBlockRenderer().getBlockModel(state).getParticleIcon(ModelData.EMPTY);
            } catch (Throwable brokenModel) {
                continue;
            }
            Vec3 center = Vec3.atCenterOf(pos);
            for (int i = 0; i < FRAGMENTS_PER_BLOCK; i++) {
                double ox = (rng.nextDouble() - 0.5) * 0.80;
                double oy = (rng.nextDouble() - 0.5) * 0.80;
                double oz = (rng.nextDouble() - 0.5) * 0.80;
                Vec3 start = center.add(ox, oy, oz);
                double side = rng.nextBoolean() ? 1.0 : -1.0;
                double out = 0.05 + rng.nextDouble() * 0.09;
                double alongSpeed = (rng.nextDouble() - 0.5) * 0.14;
                Vec3 vel = normal.scale(side * out)
                        .add(along.scale(alongSpeed))
                        .add(0.0, 0.05 + rng.nextDouble() * 0.12, 0.0);
                float shade = 0.78F + rng.nextFloat() * 0.22F;
                int cr = (int) (255 * shade);
                int cg = (int) (255 * shade);
                int cb = (int) (255 * shade);
                float ax = rng.nextFloat() * 2F - 1F;
                float ay = rng.nextFloat() * 2F - 1F;
                float az = rng.nextFloat() * 2F - 1F;
                float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
                if (al < 0.01F) {
                    ax = 0F;
                    ay = 1F;
                    az = 0F;
                    al = 1F;
                }
                FRAGMENTS.add(new Fragment(start, vel, 0.022F + rng.nextFloat() * 0.025F,
                        (rng.nextFloat() - 0.5F) * 1.2F, ax / al, ay / al, az / al,
                        now, FRAGMENT_LIFE - 2 + rng.nextInt(5), cr, cg, cb, sprite));
            }
        }
        while (FRAGMENTS.size() > MAX_FRAGMENTS) FRAGMENTS.remove(0);
    }

    @SubscribeEvent
    @SuppressWarnings("rawtypes")
    public static void onLivingPre(RenderLivingEvent.Pre event) {
        if (renderingHalves || SLICES.isEmpty()) return;
        LivingEntity entity = event.getEntity();
        Slice slice = SLICES.get(entity.getId());
        if (slice == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        float age = (mc.level.getGameTime() - slice.born) + partial;
        if (entity.isRemoved() || age > SLICE_LIFE) {
            SLICES.remove(entity.getId());
            return;
        }
        event.setCanceled(true);
        renderHalves(event, slice, age, partial);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderHalves(RenderLivingEvent.Pre event, Slice slice, float age, float partial) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity entity = event.getEntity();
        LivingEntityRenderer renderer = event.getRenderer();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 point = slice.point.subtract(camera);
        Vec3 normal = slice.normal;
        Vec3 axis = normal.cross(new Vec3(0, 1, 0));
        if (axis.lengthSqr() < 1.0E-6) axis = new Vec3(1, 0, 0);
        axis = axis.normalize();
        float yaw = Mth.lerp(partial, entity.yRotO, entity.getYRot());
        int deathTime = entity.deathTime;
        // Keep the model upright: the halves fall on their own instead of playing the vanilla death roll.
        entity.deathTime = 0;
        renderingHalves = true;
        try {
            for (int side = -1; side <= 1; side += 2) {
                ClippingBufferSource source = new ClippingBufferSource(buffers, point, normal, side);
                pose.pushPose();
                pose.translate(point.x, point.y, point.z);
                float t = age;
                double slide = side * (0.03 + 0.055 * t + 0.003 * t * t);
                double fall = 0.5 * 0.02 * t * t;
                pose.translate(normal.x * slide, -fall, normal.z * slide);
                float tilt = side * Math.min(0.6F, 0.04F * t);
                pose.mulPose(new Quaternionf().rotationAxis(tilt, (float) axis.x, (float) axis.y, (float) axis.z));
                pose.translate(-point.x, -point.y, -point.z);
                try {
                    renderer.render(entity, yaw, partial, pose, source, light);
                    source.flush();
                    halvesDrawn++;
                } finally {
                    pose.popPose();
                }
            }
        } finally {
            renderingHalves = false;
            entity.deathTime = deathTime;
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (!SLICES.isEmpty()) {
            SLICES.values().removeIf(s -> now - s.born > SLICE_LIFE + 4);
        }
        if (FRAGMENTS.isEmpty()) return;
        FRAGMENTS.removeIf(f -> now - f.born > f.life);
        if (FRAGMENTS.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(FRAGMENT_RENDER);
        int count = 0;
        for (Fragment f : new ArrayList<>(FRAGMENTS)) {
            float age = Math.max(0F, (now - f.born) + partial);
            if (age > f.life) continue;
            double t = age;
            Vec3 pos = f.start.add(f.vel.scale(t)).add(0.0, -0.5 * FRAGMENT_GRAVITY * t * t, 0.0).subtract(camera);
            float fade = 1.0F - Mth.clamp((age - (f.life - 4.0F)) / 4.0F, 0.0F, 1.0F);
            int alpha = (int) (255 * fade);
            if (alpha < 8) continue;
            Quaternionf rot = new Quaternionf().rotationAxis(f.spin * age, f.axisX, f.axisY, f.axisZ);
            drawCube(vc, matrix, pos, f.size, rot, f.sprite, f.red, f.green, f.blue, alpha);
            count++;
        }
        buffers.endBatch(FRAGMENT_RENDER);
        pose.popPose();
        fragmentsDrawn += count;
    }

    private static void drawCube(VertexConsumer vc, Matrix4f matrix, Vec3 center, float half, Quaternionf rot,
                                 TextureAtlasSprite sprite, int red, int green, int blue, int alpha) {
        for (int i = 0; i < 8; i++) {
            float sx = (i & 1) == 0 ? -half : half;
            float sy = (i & 2) == 0 ? -half : half;
            float sz = (i & 4) == 0 ? -half : half;
            TMP.set(sx, sy, sz);
            rot.transform(TMP);
            CORNERS[i * 3] = (float) center.x + TMP.x;
            CORNERS[i * 3 + 1] = (float) center.y + TMP.y;
            CORNERS[i * 3 + 2] = (float) center.z + TMP.z;
        }
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        face(vc, matrix, 0, 2, 3, 1, u0, v0, u1, v1, red, green, blue, alpha);
        face(vc, matrix, 4, 5, 7, 6, u0, v0, u1, v1, red, green, blue, alpha);
        face(vc, matrix, 0, 1, 5, 4, u0, v0, u1, v1, red, green, blue, alpha);
        face(vc, matrix, 2, 6, 7, 3, u0, v0, u1, v1, red, green, blue, alpha);
        face(vc, matrix, 0, 4, 6, 2, u0, v0, u1, v1, red, green, blue, alpha);
        face(vc, matrix, 1, 3, 7, 5, u0, v0, u1, v1, red, green, blue, alpha);
    }

    private static void face(VertexConsumer vc, Matrix4f matrix, int a, int b, int c, int d,
                             float u0, float v0, float u1, float v1,
                             int red, int green, int blue, int alpha) {
        vertex(vc, matrix, a, u0, v1, red, green, blue, alpha);
        vertex(vc, matrix, b, u1, v1, red, green, blue, alpha);
        vertex(vc, matrix, c, u1, v0, red, green, blue, alpha);
        vertex(vc, matrix, d, u0, v0, red, green, blue, alpha);
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix, int corner, float u, float v,
                               int red, int green, int blue, int alpha) {
        vc.addVertex(matrix, CORNERS[corner * 3], CORNERS[corner * 3 + 1], CORNERS[corner * 3 + 2])
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
