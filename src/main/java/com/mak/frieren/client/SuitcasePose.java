package com.mak.frieren.client;

import net.minecraft.client.model.PlayerModel;

/** A weighted arm follows the stride slightly, but never the staff or ward. */
public final class SuitcasePose {
    private SuitcasePose() {}

    public static void carry(PlayerModel<?> model) {
        float sway = Math.clamp(model.leftLeg.xRot - model.rightLeg.xRot, -1.6F, 1.6F);
        model.leftArm.setRotation(-.035F - .075F * sway, 0, model.crouching ? -.34F : -.19F);
        model.leftSleeve.copyFrom(model.leftArm);
    }
}
