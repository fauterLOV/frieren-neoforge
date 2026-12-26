package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw the Three Spears volley: the origin at the
 * caster's raised hand, the aim point on the target, the target entity id so
 * the spears can follow it in flight, the lifetime, the visual scale and the
 * staff level. The server resolves all damage; clients only draw.
 */
public record ThreeSpearsFxPayload(double ox, double oy, double oz, double tx, double ty, double tz,
                                   int targetId, int ticks, float scale, int level)
        implements CustomPacketPayload {
    public static final Type<ThreeSpearsFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "three_spears_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ThreeSpearsFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public ThreeSpearsFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new ThreeSpearsFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(),
                    Math.max(1, buf.readVarInt()), buf.readFloat(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ThreeSpearsFxPayload payload) {
            buf.writeDouble(payload.ox());
            buf.writeDouble(payload.oy());
            buf.writeDouble(payload.oz());
            buf.writeDouble(payload.tx());
            buf.writeDouble(payload.ty());
            buf.writeDouble(payload.tz());
            buf.writeVarInt(payload.targetId());
            buf.writeVarInt(payload.ticks());
            buf.writeFloat(payload.scale());
            buf.writeVarInt(payload.level());
        }
    };

    @Override
    public Type<ThreeSpearsFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.ThreeSpearsVisuals.add(
                        payload.ox(), payload.oy(), payload.oz(), payload.tx(), payload.ty(), payload.tz(),
                        payload.targetId(), payload.ticks(), payload.scale(), payload.level())));
    }
}
