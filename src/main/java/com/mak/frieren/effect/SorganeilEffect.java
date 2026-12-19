package com.mak.frieren.effect;

import com.mak.frieren.FrierenMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The bound state left on a Sorganeil target. It carries no ticking logic of
 * its own: {@link com.mak.frieren.item.Sorganeil} keeps the target anchored
 * and cancels its casts on the server.
 *
 * The attribute modifiers make the client's own movement prediction agree with
 * the server: speed and jump strength drop to zero, so the target stops on the
 * spot instead of rubber-banding while the caster holds it in view.
 */
public final class SorganeilEffect extends MobEffect {
    public SorganeilEffect() {
        super(MobEffectCategory.HARMFUL, 0xF3E2A2);
        addAttributeModifier(Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sorganeil_speed"),
                -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.JUMP_STRENGTH,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sorganeil_jump"),
                -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
