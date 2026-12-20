package com.mak.frieren.effect;

import com.mak.frieren.FrierenMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The hung state left on a Sharp Wire victim. It carries no ticking logic of
 * its own: {@link com.mak.frieren.item.SharpWire} keeps the target hoisted and
 * cuts it on the server.
 *
 * The attribute modifiers make the client's own movement prediction agree with
 * the server: speed and jump strength drop to zero, so a player yanked off the
 * ground does not rubber-band while the wire holds them.
 */
public final class SharpWireEffect extends MobEffect {
    public SharpWireEffect() {
        super(MobEffectCategory.HARMFUL, 0xB07CE8);
        addAttributeModifier(Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sharp_wire_speed"),
                -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.JUMP_STRENGTH,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sharp_wire_jump"),
                -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
