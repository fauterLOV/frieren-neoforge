package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw the pale cyan poison-reading glow over one
 * patient. {@code poisoned} marks a reading that found venom; clients only
 * animate the glow, the verdict itself is carried by the server-side label and
 * chat.
 */
public record IdentifyPoisonFxPayload(double x, double y, double z, boolean poisoned, int ticks)
        implements CustomPacketPayload {
    public static final Type<IdentifyPoisonFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "identify_poison_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, IdentifyPoisonFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public IdentifyPoisonFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new IdentifyPoisonFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readBoolean(), Math.max(1, buf.readVarInt()));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, IdentifyPoisonFxPayload payload) {
            buf.writeDouble(payload.x());
            buf.writeDouble(payload.y());
            buf.writeDouble(payload.z());
            buf.writeBoolean(payload.poisoned());
            buf.writeVarInt(payload.ticks());
        }
    };

    @Override
    public Type<IdentifyPoisonFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.IdentifyPoisonVisuals.add(
                        payload.x(), payload.y(), payload.z(), payload.poisoned(), payload.ticks())));
    }
}
