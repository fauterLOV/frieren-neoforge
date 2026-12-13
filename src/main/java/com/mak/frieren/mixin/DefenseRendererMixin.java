package com.mak.frieren.mixin;

import com.mak.frieren.client.HoneycombWard;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client-only, optional. The addon still owns the spell, impacts and server collision. */
@Pseudo
@Mixin(targets = "com.frierenvoid.client.DefenseRenderer", remap = false)
public abstract class DefenseRendererMixin {
    @Inject(method = "render(Lcom/frierenvoid/DefenseEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void frieren$ward(@Coerce Entity barrier, float yaw, float partial, PoseStack stack,
                              MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (HoneycombWard.render(barrier, partial, stack, buffers)) ci.cancel();
    }
}
