package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw the Nephtyr swarm: the centre of the blade ring
 * around the caster, the aim point on the target, the target entity id so the
 * blades can follow it in flight, the lifetime, the visual scale and the staff
 * level. The server resolves all damage; clients only draw.
 */
public record NephtyrFxPayload(double cx, double cy, double cz, double tx, double ty, double tz,
                               int targetId, int ticks, float scale, int level)
        implements CustomPacketPayload {
    public static final Type<NephtyrFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "nephtyr_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NephtyrFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public NephtyrFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new NephtyrFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(),
                    Math.max(1, buf.readVarInt()), buf.readFloat(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, NephtyrFxPayload payload) {
            buf.writeDouble(payload.cx());
            buf.writeDouble(payload.cy());
            buf.writeDouble(payload.cz());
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
    public Type<NephtyrFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.NephtyrVisuals.add(
                        payload.cx(), payload.cy(), payload.cz(), payload.tx(), payload.ty(), payload.tz(),
                        payload.targetId(), payload.ticks(), payload.scale(), payload.level())));
    }
}
