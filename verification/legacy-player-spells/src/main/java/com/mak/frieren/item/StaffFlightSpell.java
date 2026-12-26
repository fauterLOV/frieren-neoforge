package com.mak.frieren.item;

import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.event.FrierenEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Only knowledge survives respawn. The flight grant is transient, server-side and scoped to this staff. */
public final class StaffFlightSpell {
    public static final String SPELL_ID = "frieren:flight";
    private static final AttributeModifier FLIGHT = new AttributeModifier(ResourceLocation.parse(SPELL_ID),
            1, AttributeModifier.Operation.ADD_VALUE);
    private static final Map<ServerPlayer, Float> TICK_COST = com.mak.frieren.spell.SpellState.track(new WeakHashMap<>());

    private StaffFlightSpell() {}

    public static boolean isSpell(String id) {
        return SPELL_ID.equals(id);
    }

    public static boolean learned(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(SPELL_ID);
    }

    static boolean learn(ServerPlayer player) {
        if (learned(player)) return false;
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putBoolean(SPELL_ID, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        return true;
    }

    public static boolean active(Player player) {
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        return flight != null && flight.hasModifier(FLIGHT.id());
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isPassenger() && !player.isSleeping()
                && !FrierenEvents.isDowned(player.getUUID()) && StaffSpellConfig.enabled()
                && (player.getMainHandItem().is(FrierenItems.STAFF.get())
                || player.getOffhandItem().is(FrierenItems.STAFF.get()));
    }

    static void toggle(ServerPlayer player) {
        if (Sorganeil.isBound(player)) {
            player.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return;
        }
        if (active(player)) {
            stop(player);
            player.displayClientMessage(Component.translatable("frieren.flight.disabled"), true);
            return;
        }
        if (!eligible(player) || player.isSpectator()) return;
        if (!learned(player)) {
            player.displayClientMessage(Component.translatable("frieren.flight.locked"), true);
            return;
        }
        if (player.mayFly()) {
            player.displayClientMessage(Component.translatable("frieren.flight.available"), true);
            return;
        }
        float rate = com.mak.frieren.mana.FrierenMana.FLIGHT_PER_SECOND;
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null || !(rate > 0) || !Float.isFinite(rate)) {
            player.displayClientMessage(Component.translatable("frieren.flight.unavailable"), true);
            return;
        }
        if (!com.mak.frieren.mana.FrierenMana.has(player, rate / 20.0D)) {
            player.displayClientMessage(Component.translatable("frieren.flight.no_mana"), true);
            return;
        }
        flight.addTransientModifier(FLIGHT);
        TICK_COST.put(player, rate / 20F);
        player.fallDistance = 0;
        player.getAbilities().flying = true;
        // LocalPlayer cancels flight on the first grounded tick. The velocity
        // must arrive in the SAME client tick as the permission and flying bit;
        // waiting for ServerEntity's next hurtMarked flush loses that race.
        var velocity = player.getDeltaMovement();
        player.setDeltaMovement(velocity.x, player.onGround() ? .18 : 0, velocity.z);
        if (!player.isFakePlayer()) {
            player.connection.send(new ClientboundBundlePacket(List.of(
                    new ClientboundUpdateAttributesPacket(player.getId(), List.of(flight)),
                    new ClientboundSetEntityMotionPacket(player),
                    new ClientboundPlayerAbilitiesPacket(player.getAbilities()))));
        }
        player.displayClientMessage(Component.translatable("frieren.flight.enabled",
                java.math.BigDecimal.valueOf(rate).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()), true);
    }

    public static void tick(ServerPlayer player) {
        Float cost = TICK_COST.get(player);
        if (cost == null) return;
        if (!eligible(player) || player.isCreative() || player.isSpectator() || !active(player)
                || !player.getAbilities().flying) {
            stop(player);
            return;
        }
        if (!player.onGround()) {
            boolean paid = com.mak.frieren.mana.FrierenMana.spend(player, cost);
            // Do not leave the grant active for one unpaid tick after the last
            // affordable slice. This also makes an exactly-paid final tick end
            // flight immediately instead of waiting for the next server tick.
            if (!paid || com.mak.frieren.mana.FrierenMana.current(player) <= 1.0E-4D) {
                stop(player);
                player.displayClientMessage(Component.translatable("frieren.flight.empty"), true);
            }
        }
    }

    public static void stop(ServerPlayer player) {
        TICK_COST.remove(player);
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight != null && flight.removeModifier(FLIGHT.id()) && !player.mayFly()) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
    }
}
