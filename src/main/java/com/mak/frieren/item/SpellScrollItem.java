package com.mak.frieren.item;

import com.mak.frieren.spell.SpellRegistry;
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

/**
 * The mod's own spell scroll: a rolled parchment with the spell's seal. Shift +
 * use studies the scroll (learns the spell for good, the scroll is used up in
 * survival); a plain use casts the spell directly at the scroll's level without
 * the staff, exactly as before. The staff can cast the spell only once it has
 * been studied ({@link SpellKnowledge}).
 */
public class SpellScrollItem extends Item {
    private final String spellId;

    public SpellScrollItem(String spellId, Rarity rarity) {
        super(new Item.Properties().stacksTo(1).rarity(rarity));
        this.spellId = spellId;
    }

    public SpellScrollItem(String spellId, Rarity rarity, java.util.function.UnaryOperator<Item.Properties> customizer) {
        super(customizer.apply(new Item.Properties().stacksTo(1).rarity(rarity)));
        this.spellId = spellId;
    }

    public String spellId() {
        return spellId;
    }

    /** Level a plain scroll use casts at (Flower Field reads its data component). */
    protected int scrollLevel(ItemStack stack) {
        return 1;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (SpellKnowledge.handleScrollUse(server, hand, spellId)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            SpellRegistry.own(spellId).cast(server, hand, scrollLevel(stack));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(SpellKnowledge.learnedOnClient(spellId)
                ? "item.frieren.spell.tooltip.studied" : "item.frieren.spell.tooltip.unstudied"));
        tooltip.add(Component.translatable("item.frieren.spell.tooltip.study"));
        appendStats(stack, tooltip);
    }

    /** Per-spell stat lines (use hint, damage, reach, mana, cooldown). */
    protected void appendStats(ItemStack stack, List<Component> tooltip) {
    }
}
