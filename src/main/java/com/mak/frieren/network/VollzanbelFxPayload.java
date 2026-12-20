package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one Vollzanbel cast.
 *
 * Layout of the float array — the server-resolved cone plus who it hit:
 * <pre>
 *   0..2   origin xyz (caster's eyes)
 *   3..5   normalized direction xyz
 *   6      reach in blocks (level-scaled)
 *   7      tan of the horizontal half-angle (cone radius = reach * tanH)
 *   8      tan of the vertical half-angle (cone half-height = reach * tanV)
 *   9      visual scale factor relative to level I (reach / 9.0)
 *   10     target count
 *   11..   target centers xyz, three floats each
 * </pre>
 * The client only animates: the torrent's length, spread and every flame size
 * are derived from these values, never from hard-coded constants.
 */
public record VollzanbelFxPayload(float[] data) implements CustomPacketPayload {
    public static final int HEADER = 11;
    public static final int MAX_TARGETS = 32;

    public static final Type<VollzanbelFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "vollzanbel_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VollzanbelFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public VollzanbelFxPayload decode(RegistryFriendlyByteBuf buf) {
            int length = buf.readVarInt();
            float[] data = new float[Math.max(0, Math.min(length, HEADER + MAX_TARGETS * 3))];
            for (int i = 0; i < data.length; i++) data[i] = buf.readFloat();
            return new VollzanbelFxPayload(data);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, VollzanbelFxPayload payload) {
            int length = Math.min(payload.data.length, HEADER + MAX_TARGETS * 3);
            buf.writeVarInt(length);
            for (int i = 0; i < length; i++) buf.writeFloat(payload.data[i]);
        }
    };

    @Override
    public Type<VollzanbelFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.VollzanbelVisuals.addCast(payload.data())));
    }
}
