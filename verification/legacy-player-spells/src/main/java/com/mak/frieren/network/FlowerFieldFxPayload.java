package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one flower-field bloom wave: the ground ring
 * spreading from the caster's feet and the petals carried on its front. The
 * server still owns the blocks; clients only paint the wave with reworked
 * Iron's light textures, never vanilla particles.
 */
public record FlowerFieldFxPayload(double x, double y, double z, float radius, float phase, int ticks)
        implements CustomPacketPayload {
    public static final Type<FlowerFieldFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "flower_field_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FlowerFieldFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public FlowerFieldFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new FlowerFieldFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), Math.max(1, buf.readVarInt()));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, FlowerFieldFxPayload payload) {
            buf.writeDouble(payload.x());
            buf.writeDouble(payload.y());
            buf.writeDouble(payload.z());
            buf.writeFloat(payload.radius());
            buf.writeFloat(payload.phase());
            buf.writeVarInt(payload.ticks());
        }
    };

    @Override
    public Type<FlowerFieldFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.FlowerFieldVisuals.add(
                        payload.x(), payload.y(), payload.z(), payload.radius(), payload.phase(), payload.ticks())));
    }
}
