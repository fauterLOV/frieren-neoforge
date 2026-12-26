package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw one Zoltraak volley: the caster entity id (the
 * client resolves the circle fan from the live gaze), the target entity id,
 * the staff level, the dark (Qual) palette flag, the circle/beam count, the
 * volley lifetime, the circle scale and the fallback fan centre. The server
 * resolves all damage; clients only draw the circles, curved beams and flares.
 */
public record ZoltraakFxPayload(int casterId, int targetId, int level, int dark, int beams, int ticks,
                                float scale, double bx, double by, double bz, int mode)
        implements CustomPacketPayload {
    public static final Type<ZoltraakFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "zoltraak_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ZoltraakFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public ZoltraakFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new ZoltraakFxPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    Math.max(1, buf.readVarInt()), Math.max(1, buf.readVarInt()), buf.readFloat(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ZoltraakFxPayload p) {
            buf.writeVarInt(p.casterId());
            buf.writeVarInt(p.targetId());
            buf.writeVarInt(p.level());
            buf.writeVarInt(p.dark());
            buf.writeVarInt(p.beams());
            buf.writeVarInt(p.ticks());
            buf.writeFloat(p.scale());
            buf.writeDouble(p.bx());
            buf.writeDouble(p.by());
            buf.writeDouble(p.bz());
            buf.writeVarInt(p.mode());
        }
    };

    @Override
    public Type<ZoltraakFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.ZoltraakVisuals.accept(payload)));
    }
}
