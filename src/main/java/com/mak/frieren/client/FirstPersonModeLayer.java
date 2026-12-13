package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Puts a do-nothing layer on top of the player's animation stack whose only job is
 * to report {@link FirstPersonMode#VANILLA}.
 *
 * Why: player-animation-lib cancels the vanilla first-person hand pass outright when
 * the top layer's mode is THIRD_PERSON_MODEL, which is what Iron's cast sets. Our
 * staff lives in that pass — so it was not hidden, it was never drawn, while the
 * model's arms were drawn by the library in the level pass and looked enormous next
 * to the camera.
 *
 * {@code AnimationStack.getFirstPersonMode} walks the layers from the top down and
 * returns the first one whose mode is enabled, so this layer wins without touching
 * the animation itself: the cast still plays, the bones are untouched, only the
 * first-person mode changes.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class FirstPersonModeLayer {

    private static net.minecraft.client.player.LocalPlayer addedFor;
    private static int heartbeat;

    private FirstPersonModeLayer() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!net.neoforged.fml.ModList.get().isLoaded("playeranimator")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            addedFor = null;
            return;
        }
        if (mc.player == addedFor) {
            // Independent of any drawing: what the game thinks the camera and the
            // hand are. If this never says FIRST_PERSON while the player is in first
            // person, the option read is wrong; if it does and no Staff draw line
            // appears, the hand pass really is not reaching the item.
            if (++heartbeat % 100 == 0) {
                FrierenMod.LOG.info("fp state: camera={} mainHand={}",
                        mc.options.getCameraType(), mc.player.getMainHandItem().getItem());
            }
            return;
        }

        try {
            AnimationStack stack = PlayerAnimationAccess.getPlayerAnimLayer(mc.player);
            // Integer.MAX_VALUE on purpose: the stack keeps layers sorted ascending
            // and reads them from the end, so only the highest priority is consulted
            // first. Iron's layer has priority 42; Fresh Player Port uses -10000.
            // This layer chooses the hand MODE, not the bone transforms.
            stack.addAnimLayer(Integer.MAX_VALUE, new Vanilla());
            addedFor = mc.player;

            // Report what the applier actually resolves, not what we asked for. The
            // previous attempt logged success while the mode stayed on
            // THIRD_PERSON_MODEL, which is a different fault from not being added.
            var applier = ((dev.kosmx.playerAnim.impl.IAnimatedPlayer) mc.player)
                    .playerAnimator_getAnimation();
            FrierenMod.LOG.info("First-person mode layer added: resolved mode = {}",
                    applier.getFirstPersonMode());
        } catch (Throwable missing) {
            FrierenMod.LOG.warn("Could not add the first-person mode layer", missing);
        }
    }

    /** Inert: contributes no transform and no pose, only the mode. */
    private static final class Vanilla implements IAnimation {
        @Override
        public boolean isActive() {
            // Only suppress the animation lib's first-person mode while the
            // staff is actually equipped. With an empty slot the library must
            // keep its normal mode, otherwise two hand passes overlap/shift.
            net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
            return player != null && player.getMainHandItem()
                    .is(com.mak.frieren.item.FrierenItems.STAFF.get());
        }

        @Override
        public Vec3f get3DTransform(String bone, TransformType type, float tick, Vec3f value) {
            return value;
        }

        @Override
        public void setupAnim(float tick) {}

        @Override
        public FirstPersonMode getFirstPersonMode(float tick) {
            return FirstPersonMode.VANILLA;
        }
    }
}
