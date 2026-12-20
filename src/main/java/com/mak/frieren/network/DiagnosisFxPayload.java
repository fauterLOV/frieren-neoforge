package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw the lime-green diagnostic orb over one patient.
 * {@code ill} marks a reading that found an illness; clients only animate the
 * orb, the verdict itself is carried by the server-side label and chat.
 */
public record DiagnosisFxPayload(double x, double y, double z, boolean ill, int ticks)
        implements CustomPacketPayload {
    public static final Type<DiagnosisFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "diagnosis_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DiagnosisFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public DiagnosisFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new DiagnosisFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readBoolean(), Math.max(1, buf.readVarInt()));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, DiagnosisFxPayload payload) {
            buf.writeDouble(payload.x());
            buf.writeDouble(payload.y());
            buf.writeDouble(payload.z());
            buf.writeBoolean(payload.ill());
            buf.writeVarInt(payload.ticks());
        }
    };

    @Override
    public Type<DiagnosisFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.DiagnosisVisuals.add(
                        payload.x(), payload.y(), payload.z(), payload.ill(), payload.ticks())));
    }
}
