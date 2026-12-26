package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw the Catastravia barrage: the centre of the star
 * ring around the caster, the aim point on the target, the target entity id so
 * the arrows can follow it in flight, the arrow count, the lifetime, the blast
 * radius, the visual scale and the staff level. The server resolves all
 * damage; clients only draw.
 */
public record CatastraviaFxPayload(double cx, double cy, double cz, double tx, double ty, double tz,
                                   int targetId, int arrows, int ticks, float radius, float scale, int level)
        implements CustomPacketPayload {
    public static final Type<CatastraviaFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "catastravia_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CatastraviaFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public CatastraviaFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new CatastraviaFxPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(),
                    Math.max(1, buf.readVarInt()), Math.max(1, buf.readVarInt()),
                    buf.readFloat(), buf.readFloat(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, CatastraviaFxPayload payload) {
            buf.writeDouble(payload.cx());
            buf.writeDouble(payload.cy());
            buf.writeDouble(payload.cz());
            buf.writeDouble(payload.tx());
            buf.writeDouble(payload.ty());
            buf.writeDouble(payload.tz());
            buf.writeVarInt(payload.targetId());
            buf.writeVarInt(payload.arrows());
            buf.writeVarInt(payload.ticks());
            buf.writeFloat(payload.radius());
            buf.writeFloat(payload.scale());
            buf.writeVarInt(payload.level());
        }
    };

    @Override
    public Type<CatastraviaFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.CatastraviaVisuals.add(
                        payload.cx(), payload.cy(), payload.cz(), payload.tx(), payload.ty(), payload.tz(),
                        payload.targetId(), payload.arrows(), payload.ticks(), payload.radius(),
                        payload.scale(), payload.level())));
    }
}
