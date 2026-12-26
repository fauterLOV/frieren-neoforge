package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one Judradjim cast: a list of lightning arcs.
 * Every segment is six floats — start xyz and end xyz — so the same packet
 * carries both the fan from the caster to the targets and the short chain arcs
 * between them. The server resolves who was struck; clients only animate it.
 */
public record JudradjimFxPayload(float[] segments) implements CustomPacketPayload {
    public static final Type<JudradjimFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "judradjim_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JudradjimFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public JudradjimFxPayload decode(RegistryFriendlyByteBuf buf) {
            int count = buf.readVarInt();
            float[] segments = new float[Math.max(0, Math.min(count, 64)) * 6];
            for (int i = 0; i < segments.length; i++) segments[i] = buf.readFloat();
            return new JudradjimFxPayload(segments);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, JudradjimFxPayload payload) {
            int count = payload.segments.length / 6;
            buf.writeVarInt(count);
            for (int i = 0; i < count * 6; i++) buf.writeFloat(payload.segments[i]);
        }
    };

    @Override
    public Type<JudradjimFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.JudradjimVisuals.addCast(payload.segments())));
    }
}
