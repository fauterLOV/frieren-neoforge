package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Server → owner: the player's own mana pool (current and capacity) for the
 * HUD. The server is authoritative; the client only displays the synced values.
 */
public record ManaSyncPayload(float mana, float max) implements CustomPacketPayload {
    public static final Type<ManaSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "mana_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ManaSyncPayload> CODEC = new StreamCodec<>() {
        @Override
        public ManaSyncPayload decode(RegistryFriendlyByteBuf buf) {
            return new ManaSyncPayload(buf.readFloat(), buf.readFloat());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ManaSyncPayload payload) {
            buf.writeFloat(payload.mana());
            buf.writeFloat(payload.max());
        }
    };

    @Override
    public Type<ManaSyncPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.ClientMana.set(payload.mana(), payload.max())));
    }
}
