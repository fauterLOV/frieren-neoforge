package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one Detoxification cast.
 *
 * Layout of the float array:
 * <pre>
 *   0..2   caster reference xyz (used only for the optional group-range cue)
 *   3      group-range cue radius: 0 for a self-cure, the ally's distance at
 *          level II, the group radius (6 blocks) at level III
 *   4      number of cured creatures
 *   5..    cured creature centers xyz, three floats each
 * </pre>
 */
public record DetoxFxPayload(float[] data) implements CustomPacketPayload {
    public static final int HEADER = 5;
    public static final int MAX_TARGETS = 16;

    public static final Type<DetoxFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "detox_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DetoxFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public DetoxFxPayload decode(RegistryFriendlyByteBuf buf) {
            int length = buf.readVarInt();
            float[] data = new float[Math.max(0, Math.min(length, HEADER + MAX_TARGETS * 3))];
            for (int i = 0; i < data.length; i++) data[i] = buf.readFloat();
            return new DetoxFxPayload(data);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, DetoxFxPayload payload) {
            int length = Math.min(payload.data.length, HEADER + MAX_TARGETS * 3);
            buf.writeVarInt(length);
            for (int i = 0; i < length; i++) buf.writeFloat(payload.data[i]);
        }
    };

    @Override
    public Type<DetoxFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.DetoxVisuals.addCast(payload.data())));
    }
}
