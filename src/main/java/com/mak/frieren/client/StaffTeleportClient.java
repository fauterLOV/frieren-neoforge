package com.mak.frieren.client;

import com.google.common.collect.MapMaker;
import com.mak.frieren.FrierenMod;
import com.mak.frieren.item.FrierenItems;
import com.mak.frieren.item.StaffTeleportSpell;
import com.mak.frieren.network.StaffTeleportPayload;
import com.mak.frieren.util.StaffAimState;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.Map;

/** Client-only visual clock. Inventory and success/failure messages come from the server. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, value = Dist.CLIENT)
public final class StaffTeleportClient {
    public static final KeyMapping TELEPORT = new KeyMapping(StaffTeleportSpell.KEY, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "itemGroup.frieren");
    private static boolean held;
    private static final class Effect {
        final int start;
        final boolean recall;
        int bursts;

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
        if (EFFECTS.isEmpty() || mc.level == null || !(mc.level.getEntity(ownerId) instanceof Player owner)) {
            mesh.render(pose, buffers, light);
            return;
        }
        Effect effect = EFFECTS.get(owner);
        if (effect == null) {
            mesh.render(pose, buffers, light);
            return;
        }
        float elapsed = owner.tickCount - effect.start + mc.getTimer().getGameTimeDeltaPartialTick(false);
        float progress = StaffPoseMath.ease(elapsed / StaffTeleportSpell.TICKS);
        float hidden = effect.recall ? 1 - progress : progress;
        if (hidden <= 0) {
            mesh.render(pose, buffers, light);
            return;
        }
        if (hidden >= 1) return;
        pose.pushPose();
        pose.translate(0, .23F * hidden, 0);
        float size = 1 - hidden;
        pose.scale(size, size, size);
        // Four bursts on the actual animated shaft, never once per camera pass.
        // The same vanilla 12 end rods and 8 soul flames as Frieren's summon.
        while (effect.bursts < 4 && elapsed >= 1 + 2 * effect.bursts) {
            effect.bursts++;
            sparks(mc, owner, pose);
        }
        mesh.render(pose, buffers, light);
        pose.popPose();
    }

    private static void sparks(Minecraft mc, Player owner, PoseStack pose) {
        var camera = mc.gameRenderer.getMainCamera();
        var origin = camera.getPosition();
        var density = mc.options.particles().get();
        if (density == ParticleStatus.MINIMAL || owner.distanceToSqr(origin) > 32 * 32) return;
        var rng = owner.getRandom();
        boolean viewSpace = owner == mc.player && mc.options.getCameraType().isFirstPerson()
                && !StaffRenderConfig.fpOwnArm && !StaffRenderConfig.fpWorldPass;
        for (int i = 0; i < 5; i++) {
            if (density == ParticleStatus.DECREASED && rng.nextInt(3) == 0) continue;
            Vector3f p = pose.last().pose().transformPosition(new Vector3f(0, .10F + rng.nextFloat() * .96F, 0));
            if (viewSpace) p.rotate(camera.rotation());
            double speed = i < 3 ? .02 : .01;
            var spark = mc.particleEngine.createParticle(i < 3 ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME,
                    origin.x + p.x + rng.nextGaussian() * .075, origin.y + p.y + rng.nextGaussian() * .10,
                    origin.z + p.z + rng.nextGaussian() * .075, rng.nextGaussian() * speed,
                    rng.nextGaussian() * speed, rng.nextGaussian() * speed);
            if (spark != null) spark.scale(.98F);
        }
    }
}
