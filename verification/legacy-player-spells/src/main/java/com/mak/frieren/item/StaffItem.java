package com.mak.frieren.item;

import com.mak.frieren.client.StaffItemRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;
import java.util.List;
import com.mak.frieren.config.StaffSpellConfig;

/** Her staff: a 3D weapon that casts spells registered by this mod. */
public class StaffItem extends SwordItem {

    public StaffItem() {
        super(Tiers.IRON, new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.frieren.staff.teleport", Component.keybind(StaffTeleportSpell.KEY))
                .withStyle(net.minecraft.ChatFormatting.AQUA));
    }

    /**
     * Right click casts the selected template; crouch + right click cycles slots.
     * The template list lives in config/frieren/staff_spells.json.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isUsingItem()) return InteractionResultHolder.consume(stack);
        if (!(player instanceof ServerPlayer server)) {
            return InteractionResultHolder.consume(stack);
        }
        StaffSpellConfig.Slot slot = StaffSpellConfig.current(server);
        if (Sorganeil.isBound(server)) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
        } else if (SharpWire.isTethered(server)) {
            player.displayClientMessage(Component.translatable("frieren.sharp_wire.tethered"), true);
        } else if (!StaffSpellConfig.enabled()) {
            player.displayClientMessage(Component.translatable("frieren.staff.disabled"), true);
        } else if (player.isShiftKeyDown()) {
            var next = StaffSpellConfig.cycle(server);
            player.displayClientMessage(next == null ? Component.translatable("frieren.staff.empty")
                    : Component.translatable("frieren.staff.selected", next.label()), true);
        } else if (slot == null) {
            player.displayClientMessage(Component.translatable("frieren.staff.empty"), true);
        } else if (SpellKnowledge.isOwnSpell(slot.id()) && !SpellKnowledge.learned(player, slot.id())) {
            player.displayClientMessage(Component.translatable("frieren.spell.not_learned",
                    Component.translatable(SpellKnowledge.nameKey(slot.id()))), true);
        } else if (StaffFlightSpell.isSpell(slot.id())) {
            StaffFlightSpell.toggle(server);
        } else if (com.mak.frieren.spell.SpellRegistry.own(slot.id()) != null) {
            com.mak.frieren.spell.SpellRegistry.own(slot.id()).cast(server, hand, slot.level());
        } else {
            player.displayClientMessage(Component.translatable("frieren.staff.unknown", slot.id()), true);
        }
        return InteractionResultHolder.consume(stack);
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
