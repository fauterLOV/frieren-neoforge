package com.mak.frieren.client;

import com.google.common.collect.MapMaker;
import com.mak.frieren.FrierenMod;
import com.mak.frieren.item.FrierenItems;
import com.mak.frieren.item.StaffTeleportSpell;
import com.mak.frieren.network.StaffTeleportPayload;
import com.mak.frieren.util.StaffAimState;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Map;

/** Client-only visual clock. Inventory and success/failure messages come from the server. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, value = Dist.CLIENT)
public final class StaffTeleportClient {
    public static final KeyMapping TELEPORT = new KeyMapping(StaffTeleportSpell.KEY, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "itemGroup.frieren");
    private static final ResourceLocation SEAL_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/teleport_seal.png");
    private static final ResourceLocation STREAK_TEX =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/teleport_streak.png");
    private static final RenderType SEAL_RENDER = RenderType.entityTranslucentEmissive(SEAL_TEX);
    private static final RenderType STREAK_RENDER = RenderType.entityTranslucentEmissive(STREAK_TEX);
    private static final int STREAKS = 14;

    /** Teleport seals drawn so far; the client smoke test uses it to prove the recall effect ran. */
    public static int sealsDrawn;

    private static boolean held;
    private static final class Effect {
        final int start;
        final boolean recall;
        /** World-space gem position captured from the held staff pose on the last drawn frame. */
        double gx, gy, gz;
        boolean anchored;

        Effect(int start, boolean recall) {
            this.start = start;
            this.recall = recall;
        }
    }
    private static final Map<Player, Effect> EFFECTS = new MapMaker().weakKeys().makeMap();

    private StaffTeleportClient() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        boolean pressed = false;
        while (TELEPORT.consumeClick()) pressed = true;
        if (pressed && !held && mc.player != null && mc.screen == null && mc.getOverlay() == null
                && !mc.player.isSpectator() && mc.player.isAlive()) {
            PacketDistributor.sendToServer(StaffTeleportPayload.REQUEST);
        }
        // GLFW auto-repeat produces clicks, too. One physical press = one toggle.
        held = TELEPORT.isDown();
        if (!EFFECTS.isEmpty()) EFFECTS.entrySet().removeIf(entry -> {
            Player player = entry.getKey();
            int age = player.tickCount - entry.getValue().start;
            return player.level() != mc.level || age > StaffTeleportSpell.TICKS + 3
                    || (age > 1 && !player.getMainHandItem().is(FrierenItems.STAFF.get()))
                    || (!entry.getValue().recall && player.isUsingItem());
        });
    }

    public static void begin(Player player, boolean recall) {
        if (recall) StaffAimState.clear(player);
        EFFECTS.put(player, new Effect(player.tickCount, recall));
    }

    /** Called in mesh space by the first- and third-person passes, never for inventory icons. */
    static void renderHeld(PoseStack pose, MultiBufferSource buffers, int light, int ownerId) {
        var mc = Minecraft.getInstance();
        var mesh = StaffModel.get();
        Player owner = mc.level != null && mc.level.getEntity(ownerId) instanceof Player p ? p : null;
        Effect effect = owner == null ? null : EFFECTS.get(owner);
        if (effect == null) {
            mesh.render(pose, buffers, light);
            return;
        }
        float elapsed = owner.tickCount - effect.start + mc.getTimer().getGameTimeDeltaPartialTick(false);
        float progress = StaffPoseMath.ease(elapsed / StaffTeleportSpell.TICKS);
        float hidden = effect.recall ? 1 - progress : progress;
        // Remember where the shrinking crystal sits in the world; the level pass draws the seal around it.
        float sx = Mth.clamp(1 - hidden, 0.0F, 1.0F);
        float gy = mesh.gemY() * mesh.unit() * sx + 0.23F * hidden;
        Vector3f gem = new Vector3f(-2.5F * mesh.unit() * sx, gy, 0.0F).mulPosition(pose.last().pose());
        Vec3 cam = mc.getEntityRenderDispatcher().camera.getPosition();
        effect.gx = gem.x + cam.x;
        effect.gy = gem.y + cam.y;
        effect.gz = gem.z + cam.z;
        effect.anchored = true;

        if (hidden <= 0) {
            mesh.render(pose, buffers, light);
            return;
        }
        if (hidden >= 1) return;
        pose.pushPose();
        pose.translate(0, .23F * hidden, 0);
        float size = 1 - hidden;
        pose.scale(size, size, size);
        mesh.render(pose, buffers, light);
        pose.popPose();
    }

    /**
     * Dismissal/recall seal around the staff's crystal, drawn in the level pass so it
     * faces the camera from every view. {@code teleport_seal.png} is a golden-white
     * double circle that unfolds, spins and fades, with short rising motes of
     * {@code teleport_streak.png} around it. Both textures are reworked from Iron's
     * ribbon-glow art; no vanilla particles are involved.
     */
    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || EFFECTS.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int layers = 0;

        for (Map.Entry<Player, Effect> entry : new ArrayList<>(EFFECTS.entrySet())) {
            Player owner = entry.getKey();
            Effect effect = entry.getValue();
            if (owner.level() != mc.level) continue;
            float elapsed = owner.tickCount - effect.start + partial;
            float open = StaffPoseMath.ease(Mth.clamp(elapsed / 2.5F, 0.0F, 1.0F));
            float closing = Mth.clamp((elapsed - 6.5F) / 3.5F, 0.0F, 1.0F);
            float env = Mth.clamp(elapsed / 1.2F, 0.0F, 1.0F)
                    * Mth.clamp((StaffTeleportSpell.TICKS + 1.2F - elapsed) / 2.6F, 0.0F, 1.0F);
            if (env <= 0.01F) continue;

            Vec3 gemWorld = effect.anchored ? new Vec3(effect.gx, effect.gy, effect.gz)
                    : owner.getEyePosition(partial).add(owner.getLookAngle().scale(0.45));
            Vec3 centre = gemWorld.subtract(camera);
            Vec3 view = centre.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, -1) : centre.normalize();
            Vec3 right = view.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = right.cross(view).normalize();

            float radius = (0.38F + 0.12F * open) * (1.0F - 0.22F * closing);
            float spin = elapsed * (effect.recall ? -0.18F : 0.18F) + (effect.recall ? 0.6F : 0.0F);
            int alpha = (int) (245.0F * env);

            VertexConsumer seal = buffers.getBuffer(SEAL_RENDER);
            if (sealQuad(seal, matrix, centre, right, up, radius, spin, 255, 236, 190, alpha)) layers++;
            if (sealQuad(seal, matrix, centre, right, up, radius * 0.62F, -spin * 1.45F + 0.5F,
                    255, 250, 228, (int) (alpha * 0.85F))) layers++;
            buffers.endBatch(SEAL_RENDER);

            VertexConsumer streak = buffers.getBuffer(STREAK_RENDER);
            int seed = owner.getId() * 31 + (effect.recall ? 7919 : 0);
            for (int i = 0; i < STREAKS; i++) {
                float h1 = hash(seed, i, 1);
                float h2 = hash(seed, i, 2);
                float h3 = hash(seed, i, 3);
                float phase = (elapsed * (0.075F + 0.05F * h1) + h2) % 1.0F;
                float angle = (i + 0.35F * h3) / STREAKS * (float) (Math.PI * 2.0) + elapsed * 0.05F;
                float ring = radius * (0.55F + 0.65F * h3 * open);
                float length = 0.26F + 0.34F * h1;
                double dx = Math.cos(angle) * ring;
                double dy = Math.sin(angle) * ring * 0.55F - 0.10F + phase * length;
                float half = 0.045F + 0.03F * h2;
                int a = (int) (235.0F * env * (float) Math.sin(Math.PI * phase) * (0.6F + 0.4F * h2));
                if (a < 6) continue;
                Vec3 rise = up.scale(length);
                Vec3 across = right.scale(half);
                Vec3 bottom = centre.add(right.scale(dx)).add(up.scale(dy));
                Vec3 top = bottom.add(rise);
                quad(streak, matrix, bottom.subtract(across), 0F, 1F, bottom.add(across), 1F, 1F,
                        top.add(across), 1F, 0F, top.subtract(across), 0F, 0F, 255, 238, 198, a);
            }
            buffers.endBatch(STREAK_RENDER);
        }
        pose.popPose();
        sealsDrawn += layers;
    }

    /** One rotated square of the seal texture centred on {@code centre} in camera-relative world space. */
    private static boolean sealQuad(VertexConsumer vc, Matrix4f matrix, Vec3 centre, Vec3 axisX, Vec3 axisY,
                                    float half, float angle, int red, int green, int blue, int alpha) {
        if (alpha < 6 || half <= 0.01F) return false;
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        // (lx, ly) -> (lx*c - ly*s, lx*s + ly*c)
        Vec3 p0 = centre.add(axisX.scale((-c + s) * half)).add(axisY.scale((-s - c) * half));
        Vec3 p1 = centre.add(axisX.scale((c + s) * half)).add(axisY.scale((s - c) * half));
        Vec3 p2 = centre.add(axisX.scale((c - s) * half)).add(axisY.scale((s + c) * half));
        Vec3 p3 = centre.add(axisX.scale((-c - s) * half)).add(axisY.scale((-s + c) * half));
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

    private static float hash(int seed, int index, int salt) {
        int h = seed * 374761393 + index * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7fffffff) / (float) 0x7fffffff;
    }
}
