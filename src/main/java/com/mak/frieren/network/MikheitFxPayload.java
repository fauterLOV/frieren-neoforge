package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one Mikheit analysis seal over the target.
 * {@code mimic} selects the crimson/violet verdict against the warm gold of a
 * plain chest reading. The server resolves the reading and the label; clients
 * only animate the seal.
 */
public record MikheitFxPayload(double x, double y, double z, boolean mimic, int ticks)
        implements CustomPacketPayload {
    public static final Type<MikheitFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "mikheit_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MikheitFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public MikheitFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new MikheitFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readBoolean(), Math.max(1, buf.readVarInt()));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, MikheitFxPayload payload) {
            buf.writeDouble(payload.x());
            buf.writeDouble(payload.y());
            buf.writeDouble(payload.z());
            buf.writeBoolean(payload.mimic());
            buf.writeVarInt(payload.ticks());
        }
    };

    @Override
    public Type<MikheitFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.MikheitVisuals.add(
                        payload.x(), payload.y(), payload.z(), payload.mimic(), payload.ticks())));
    }
}
