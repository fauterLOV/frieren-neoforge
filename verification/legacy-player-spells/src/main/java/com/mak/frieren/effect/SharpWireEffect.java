package com.mak.frieren.effect;

import com.mak.frieren.FrierenMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The tethered state left on a Sharp Wire victim. It carries no ticking logic
 * of its own: {@link com.mak.frieren.item.SharpWire} applies horizontal line
 * tension and cuts the target on the server.
 *
 * The attribute modifiers make the target sluggish without pinning it. The
 * server-owned tether supplies the pull; vanilla movement and gravity remain
 * active, so the wire cannot suspend a creature.
 */
public final class SharpWireEffect extends MobEffect {
    public SharpWireEffect() {
        super(MobEffectCategory.HARMFUL, 0xB07CE8);
        addAttributeModifier(Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sharp_wire_speed"),
                -0.45D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.JUMP_STRENGTH,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sharp_wire_jump"),
                -0.60D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
