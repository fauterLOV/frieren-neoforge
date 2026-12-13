package com.mak.frieren.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mak.frieren.entity.FrierenEntity;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The facets respond to the synced hit. Avoid a second white burst on top of them. */
@Pseudo
@Mixin(targets = "com.frierenvoid.DefenseEntity", remap = false)
public abstract class DefenseImpactMixin {
    @Shadow public abstract LivingEntity owner();

    @WrapOperation(method = "absorb", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private int frieren$quietContact(ServerLevel world, ParticleOptions effect, double x, double y, double z,
                                      int count, double dx, double dy, double dz, double speed, Operation<Integer> send) {
        LivingEntity caster = owner();
        if (effect == ParticleTypes.END_ROD && (caster instanceof FrierenEntity || caster instanceof Player)) return 0;
        return send.call(world, effect, x, y, z, count, dx, dy, dz, speed);
    }
}
