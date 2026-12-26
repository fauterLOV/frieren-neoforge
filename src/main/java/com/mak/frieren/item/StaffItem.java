package com.mak.frieren.item;

import com.mak.frieren.client.StaffItemRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;
import java.util.List;

/** Our staff owns its model and passive controls. The grimoire and Spell Engine handle casts. */
public final class StaffItem extends dev.xelking.frieren.Frieren.Staff {
    public StaffItem() {
        super(2, 2100);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.frieren.staff.teleport", Component.keybind(StaffTeleportSpell.KEY))
                .withStyle(net.minecraft.ChatFormatting.AQUA));
    }

    /**
     * The name comes from lines.txt when it is there, so it can be changed without
     * touching the jar. Falls back to the translation key otherwise.
     */
    @Override
    public net.minecraft.network.chat.Component getName(net.minecraft.world.item.ItemStack stack) {
        String custom = com.mak.frieren.util.FrierenText.raw("item.frieren.staff");
        return custom != null ? net.minecraft.network.chat.Component.literal(custom) : super.getName(stack);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private StaffItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new StaffItemRenderer();
                return renderer;
            }

            /**
             * Takes over the first-person hand transform completely.
             *
             * This is the structural half of the "staff twitches" fix. Vanilla's
             * own path ends in applyItemArmAttackTransform, which rotates the held
             * item by up to 80 degrees across a swing; on a two-block staff that
             * is a whip, not a swing. Returning true here skips that whole block
             * (the item still renders, ItemInHandRenderer only skips the
             * transforms), so no future change to use() can reintroduce it.
             *
             * The translation is copied verbatim from applyItemArmTransform, so
             * with no swing in progress the pose is identical to vanilla's.
             */
            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose,
                                                   net.minecraft.client.player.LocalPlayer player,
                                                   net.minecraft.world.entity.HumanoidArm arm,
                                                   ItemStack stack, float partialTick,
                                                   float equipProcess, float swingProcess) {
                int side = arm == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
                pose.translate(side * 0.56F, -0.52F + equipProcess * -0.6F, -0.72F);

                // A hit should still read as a hit, so the swing survives — capped
                // at a twelfth of vanilla's amplitude, which the eye accepts on a
                // long shaft.
                if (swingProcess > 0.0F) {
                    float f = net.minecraft.util.Mth.sin(
                            net.minecraft.util.Mth.sqrt(swingProcess) * (float) Math.PI);
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(f * -16.0F));
                }
                return true;
            }
        });
    }

}
