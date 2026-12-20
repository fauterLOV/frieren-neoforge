package com.mak.frieren.item;

import com.mak.frieren.client.StaffItemRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;
import java.util.Map;
import java.util.List;
import java.util.WeakHashMap;

import com.mak.frieren.compat.Compat;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.network.StaffShotPayload;
import com.mak.frieren.util.StaffAimState;
import net.neoforged.neoforge.network.PacketDistributor;

/** Her staff: a 3D weapon that also casts configured Iron's/addon spells. */
public class StaffItem extends SwordItem {

    /** Last time the "cannot cast" hint was shown, so it cannot spam. */
    private static final String HINT_TICK = "frieren.staff_hint_tick";
    // Server only. A held click owns exactly one action, even if Shift is released
    // before the mouse button, or a command changes the selected slot mid-use.
    private static final Map<ServerPlayer, Channel> CHANNELS = new WeakHashMap<>();
    private static final class Channel {
        final StaffSpellConfig.Slot slot;
        boolean fired;
        Channel(StaffSpellConfig.Slot slot) { this.slot = slot; }
    }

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
        // Predict the same held input for every slot. Only the server knows the
        // player's selected spell. Minecraft otherwise repeats a toggle every 4 ticks.
        player.startUsingItem(hand);
        if (!(player instanceof ServerPlayer server) || !player.isUsingItem()) {
            return InteractionResultHolder.consume(stack);
        }
        CHANNELS.remove(server);
        StaffSpellConfig.Slot slot = StaffSpellConfig.current(server);
        if (Sorganeil.isBound(server)) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
        } else if (SharpWire.isHung(server)) {
            player.displayClientMessage(Component.translatable("frieren.sharp_wire.hung"), true);
        } else if (!StaffSpellConfig.enabled()) {
            player.displayClientMessage(Component.literal("Заклинания посоха отключены в конфигурации."), true);
        } else if (player.isShiftKeyDown()) {
            var next = StaffSpellConfig.cycle(server);
            player.displayClientMessage(Component.literal(
                    next == null ? "Заклинаний в посохе нет." : "Заклинание: " + next.label()), true);
        } else if (slot == null) {
            player.displayClientMessage(Component.literal("Заклинаний в посохе нет."), true);
        } else if (SpellKnowledge.isOwnSpell(slot.id()) && !SpellKnowledge.learned(player, slot.id())) {
            player.displayClientMessage(Component.translatable("frieren.spell.not_learned",
                    Component.translatable(SpellKnowledge.nameKey(slot.id()))), true);
        } else if (StaffFlightSpell.isSpell(slot.id())) {
            StaffFlightSpell.toggle(server);
        } else if (StaffSpellConfig.FLOWERS.equals(slot.id())) {
            FlowerField.cast(server, slot.level());
        } else if (StaffSpellConfig.MIKHEIT.equals(slot.id())) {
            Mikheit.cast(server, hand);
        } else if (StaffSpellConfig.SORGANEIL.equals(slot.id())) {
            Sorganeil.cast(server, hand);
        } else if (StaffSpellConfig.REELSEIDEN.equals(slot.id())) {
            Reelseiden.cast(server, hand);
        } else if (StaffSpellConfig.JUDRAJIM.equals(slot.id())) {
            Judradjim.cast(server, hand);
        } else if (StaffSpellConfig.VOLLZANBEL.equals(slot.id())) {
            Vollzanbel.cast(server, hand, slot.level());
        } else if (StaffSpellConfig.DETOX.equals(slot.id())) {
            Detox.cast(server, hand, slot.level());
        } else if (StaffSpellConfig.DIAGNOSIS.equals(slot.id())) {
            Diagnosis.cast(server, hand);
        } else if (StaffSpellConfig.SHARP_WIRE.equals(slot.id())) {
            SharpWire.cast(server, hand, slot.level());
        } else if (StaffSpellConfig.IDENTIFY_POISON.equals(slot.id())) {
            IdentifyPoison.cast(server, hand);
        } else if (StaffSpellConfig.THREE_SPEARS.equals(slot.id())) {
            ThreeSpears.cast(server, hand, slot.level());
        } else if (StaffSpellConfig.NEPHTYR.equals(slot.id())) {
            Nephtyr.cast(server, hand, slot.level());
        } else if (StaffSpellConfig.CATASTRAVIA.equals(slot.id())) {
            Catastravia.cast(server, hand, slot.level());
        } else if (!Compat.ironSpellsLoaded()) {
            player.displayClientMessage(Component.literal("Iron's Spells не установлен — посох работает как оружие."), true);
        } else if (!Compat.hasSpell(slot.id())) {
            player.displayClientMessage(Component.literal("Неизвестное заклинание: " + slot.id()), true);
        } else if (StaffSpellConfig.DEFENSE.equals(slot.id())) {
            // One barrier per press. The addon supplies its cost, cooldown,
            // position and lifetime; the Zoltraak aim channel is not started.
            String failure = Compat.castFromStaff(server, stack, slot.id(), slot.level(), true,
                    hand == InteractionHand.MAIN_HAND ? "mainhand" : "offhand");
            if (failure != null) server.displayClientMessage(Component.literal(failure), true);
        } else {
            CHANNELS.put(server, new Channel(slot));
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(entity instanceof ServerPlayer player)) return;
        Channel channel = CHANNELS.get(player);
        if (channel == null) return;
        StaffSpellConfig.Slot slot = channel.slot;
        if (!player.isAlive() || player.isSpectator() || !StaffSpellConfig.enabled()
                || !slot.equals(StaffSpellConfig.current(player))) {
            player.stopUsingItem();
            return;
        }
        int elapsed = getUseDuration(stack, entity) - remaining;
        if (channel.fired) {
            StaffAimState.sustain(player);
            if (elapsed % 10 == 0) syncAim(player, true);
        }
        if (elapsed % 4 != 0) return;
        boolean zoltraak = slot.id().equals("frierenvoid:zoltraak") || slot.id().equals("frierenvoid:black_zoltraak");
        if (zoltraak && channel.fired && Compat.hasActiveZoltraak(player)) return;
        // Zoltraak already gates its next shot while a beam is alive. It is a
        // mana-limited firing series, not a five-second cooldown after each hit.
        String refusal = Compat.castFromStaff(player, stack, slot.id(), slot.level(), !zoltraak,
                player.getUsedItemHand() == InteractionHand.MAIN_HAND ? "mainhand" : "offhand");
        if (refusal == null) {
            channel.fired = true;
            StaffAimState.shot(player);
            syncAim(player, false);
        } else {
            long now = level.getGameTime();
            var hints = player.getPersistentData();
            if (!hints.contains(HINT_TICK) || now - hints.getLong(HINT_TICK) >= 40) {
                hints.putLong(HINT_TICK, now);
                player.displayClientMessage(Component.literal(refusal), true);
            }
        }
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player)) return;
        Channel channel = CHANNELS.remove(player);
        if (channel != null && channel.fired) {
            StaffAimState.sustain(player);
            syncAim(player, true); // count the last 1.5 seconds from button-up
        }
    }

    private static void syncAim(ServerPlayer player, boolean sustain) {
        if (!player.isFakePlayer()) PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new StaffShotPayload(player.getId(), sustain));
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
