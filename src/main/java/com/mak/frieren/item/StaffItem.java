package com.mak.frieren.item;

import com.mak.frieren.client.StaffItemRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

import com.mak.frieren.compat.Compat;
import com.mak.frieren.config.StaffSpellConfig;

/** Her staff: a 3D weapon that also casts configured Iron's/addon spells. */
public class StaffItem extends SwordItem {

    /** Last time the "cannot cast" hint was shown, so it cannot spam. */
    private static long lastRefusalHint;

    public StaffItem() {
        super(Tiers.IRON, new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    }

    /**
     * Right click casts the selected template; crouch + right click cycles slots.
     * The template list lives in config/frieren/staff_spells.json.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide() && player instanceof ServerPlayer server) {
            StaffSpellConfig.load();
            if (!StaffSpellConfig.enabled()) return InteractionResultHolder.fail(stack);

            if (player.isShiftKeyDown()) {
                StaffSpellConfig.Slot next = StaffSpellConfig.cycle();
                player.displayClientMessage(Component.literal(
                        next == null ? "Заклинаний в посохе нет." : "Заклинание: " + next.label()), false);
                return InteractionResultHolder.fail(stack);
            }

            StaffSpellConfig.Slot slot = StaffSpellConfig.current();
            if (slot == null) {
                player.displayClientMessage(Component.literal("Заклинаний в посохе нет."), false);
                return InteractionResultHolder.fail(stack);
            }

            if (!Compat.ironSpellsLoaded()) {
                player.displayClientMessage(Component.literal(
                        "Iron's Spells не установлен — посох работает как оружие."), false);
                return InteractionResultHolder.fail(stack);
            }

            if (!Compat.hasSpell(slot.id())) {
                player.displayClientMessage(Component.literal("Неизвестное заклинание: " + slot.id()), false);
                return InteractionResultHolder.fail(stack);
            }

            // null means the spell actually started; anything else is Iron's own
            // wording for why it did not ("не изучено", "перезарядка", ...).
            String refusal = Compat.castFromStaff(server, stack, slot.id(), slot.level(), true,
                    hand == InteractionHand.MAIN_HAND ? "mainhand" : "offhand");

            if (refusal != null) {
                // Was a chat line on every failed click, so holding the button
                // buried the dialogue under four identical messages. The reason
                // still matters, so it goes to the action bar and no more than
                // once every two seconds.
                long now = System.currentTimeMillis();
                if (now - lastRefusalHint > 2000L) {
                    lastRefusalHint = now;
                    player.displayClientMessage(Component.literal(refusal), true);
                }
            }

            // FAIL, not SUCCESS. A SUCCESS makes Minecraft swing the hand, and
            // that swing drags the held item through
            // applyItemArmAttackTransform — up to 80° of rotation over six ticks.
            // On a two-block staff that reads as the shaft jerking wildly on
            // every click, which is exactly what it looked like. The cast has its
            // own beat in StaffItemRenderer; it does not need a sword swing too.
            return InteractionResultHolder.fail(stack);
        }

        return InteractionResultHolder.fail(stack);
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
