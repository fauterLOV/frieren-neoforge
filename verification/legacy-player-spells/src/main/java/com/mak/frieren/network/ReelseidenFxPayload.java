package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one Reelseiden cut: the razor line that starts
 * at the caster's eyes, its direction and length, and how many creatures it hit.
 *
 * The server resolves the hit; the client only animates the cut. The line is
 * drawn as a world-space ribbon on reworked Iron's slash textures, so no
 * vanilla particle is involved.
 */
public record ReelseidenFxPayload(double x, double y, double z,
                                  float dx, float dy, float dz,
                                  float length, int hits) implements CustomPacketPayload {
    public static final Type<ReelseidenFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "reelseiden_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ReelseidenFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public ReelseidenFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new ReelseidenFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ReelseidenFxPayload payload) {
            buf.writeDouble(payload.x);
            buf.writeDouble(payload.y);
            buf.writeDouble(payload.z);
            buf.writeFloat(payload.dx);
            buf.writeFloat(payload.dy);
            buf.writeFloat(payload.dz);
            buf.writeFloat(payload.length);
            buf.writeVarInt(payload.hits);
        }
    };

    @Override
    public Type<ReelseidenFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.ReelseidenVisuals.addSlash(
                        payload.x, payload.y, payload.z,
                        payload.dx, payload.dy, payload.dz,
                        payload.length, payload.hits)));
    }
}
