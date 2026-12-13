package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

/**
 * Snapshot of the player's right-arm frame while the entity is being drawn.
 *
 * player-animation-lib exposes no way to ask for a bone matrix — its API only plays
 * animations, and its README says outright that the model does not support items.
 * But the animation is written into the same {@code ModelPart} objects the vanilla
 * model uses, so after the pose is applied the arm frame is readable from
 * {@code model.rightArm}. That is the same data, just not through their API.
 *
 * Captured during the entity pass, consumed by {@link StaffWorldPass} in the same
 * frame, so the first-person staff can sit in the hand that is actually on screen.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ArmCapture {

    private static final Matrix4f ARM = new Matrix4f();
    private static boolean fresh;

    private ArmCapture() {}

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        fresh = false;

        StaffRenderConfig.ensureLoaded();
        if (!StaffRenderConfig.fpFollowArm) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || event.getEntity() != mc.player) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;

        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        if (model.rightArm == null) return;

        PoseStack local = new PoseStack();
        model.rightArm.translateAndRotate(local);

        ARM.set(event.getPoseStack().last().pose()).mul(local.last().pose());
        fresh = true;
    }

    /** The arm frame for this frame, or null when nothing was captured. */
    public static Matrix4f take() {
        if (!fresh) return null;
        fresh = false;
        return ARM;
    }

    public static HumanoidArm hand() {
        return HumanoidArm.RIGHT;
    }
}
