package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.item.StaffTeleportSpell;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The client can only request a toggle. The actual item never travels in a custom packet. */
public record StaffTeleportPayload() implements CustomPacketPayload {
    public static final StaffTeleportPayload REQUEST = new StaffTeleportPayload();
    private static final Type<StaffTeleportPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "staff_teleport"));
    @Override public Type<StaffTeleportPayload> type() { return TYPE; }

    public record Effect(int playerId, boolean recall) implements CustomPacketPayload {
        private static final Type<Effect> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "staff_teleport_effect"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Effect> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Effect::playerId, ByteBufCodecs.BOOL, Effect::recall, Effect::new);
        @Override public Type<Effect> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(TYPE, StreamCodec.unit(REQUEST), (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) StaffTeleportSpell.toggle(player);
        }).playToClient(Effect.TYPE, Effect.CODEC, (payload, context) -> {
            var owner = context.player().level().getEntity(payload.playerId());
            if (owner instanceof net.minecraft.world.entity.player.Player player) {
                com.mak.frieren.client.StaffTeleportClient.begin(player, payload.recall());
            }
        });
    }
}
