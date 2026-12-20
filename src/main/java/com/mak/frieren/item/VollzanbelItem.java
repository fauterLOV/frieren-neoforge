package com.mak.frieren.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/**
 * Vollzanbel as a standalone spell item: right-click unleashes a torrent of
 * hellfire at everything in the cone ahead. The scroll casts at level I; the
 * staff slot carries levels I–V (/frieren staff vollzanbel 1–5).
 */
public final class VollzanbelItem extends Item {
    public VollzanbelItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, "frieren:vollzanbel")) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            Vollzanbel.cast(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        tooltip.add(Component.translatable("item.frieren.vollzanbel.tooltip.use"));
        tooltip.add(Component.translatable("item.frieren.vollzanbel.tooltip.staff"));
        tooltip.add(Component.translatable("item.frieren.vollzanbel.tooltip.cone",
                num(Vollzanbel.reach(1)), num(Vollzanbel.halfAngle(1)), num(Vollzanbel.halfPitch(1)),
                num(Vollzanbel.spreadH(1)), num(Vollzanbel.damage(1)), Vollzanbel.burnSeconds(1)));
        tooltip.add(Component.translatable("item.frieren.vollzanbel.tooltip.scaling",
                num(Vollzanbel.reach(1)), num(Vollzanbel.reach(Vollzanbel.MAX_LEVEL)),
                num(Vollzanbel.spreadH(1)), num(Vollzanbel.spreadH(Vollzanbel.MAX_LEVEL)),
                num(Vollzanbel.damage(1)), num(Vollzanbel.damage(Vollzanbel.MAX_LEVEL)),
                Vollzanbel.burnSeconds(1), Vollzanbel.burnSeconds(Vollzanbel.MAX_LEVEL)));
        tooltip.add(Component.translatable("item.frieren.vollzanbel.tooltip.mana",
                (int) Vollzanbel.mana(1), (int) Vollzanbel.mana(Vollzanbel.MAX_LEVEL)));
        tooltip.add(Component.translatable("item.frieren.vollzanbel.tooltip.cooldown", Vollzanbel.cooldownSeconds(1)));
    }

    private static String num(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05
                ? String.format(Locale.ROOT, "%.0f", value)
                : String.format(Locale.ROOT, "%.1f", value);
    }
}
