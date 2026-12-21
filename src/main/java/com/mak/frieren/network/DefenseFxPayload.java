package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Server → nearby clients: one defensive barrier's state. {@link #FLAG_START}
 * raises the sphere, {@link #FLAG_HIT} lowers its capacity and marks the hit
 * point for the flash, {@link #FLAG_EXPIRED} fades it out and
 * {@link #FLAG_SHATTERED} breaks it into shards. Geometry (centre, radius) is
 * resolved by the server; the client also follows the caster entity so the
 * sphere stays in front of the gaze.
 */
public record DefenseFxPayload(int casterId, int flag, double x, double y, double z,
                               float radius, float ratio, int ticks, int level,
                               double hitX, double hitY, double hitZ,
                               int form, int plateMask, int hitPlate, float plateRatio)
        implements CustomPacketPayload {
    public static final int FLAG_START = 0;
    public static final int FLAG_HIT = 1;
    public static final int FLAG_EXPIRED = 2;
    public static final int FLAG_SHATTERED = 3;

    public static final Type<DefenseFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "defense_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DefenseFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public DefenseFxPayload decode(RegistryFriendlyByteBuf buf) {
            int casterId = buf.readVarInt();
            int flag = buf.readVarInt();
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            float radius = buf.readFloat(), ratio = buf.readFloat();
            int ticks = Math.max(1, buf.readVarInt());
            int level = buf.readVarInt();
            double hx = buf.readDouble(), hy = buf.readDouble(), hz = buf.readDouble();
            int form = buf.readVarInt();
            int plateMask = buf.readVarInt();
            int hitPlate = buf.readVarInt() - 1;
            float plateRatio = buf.readFloat();
            return new DefenseFxPayload(casterId, flag, x, y, z, radius, ratio, ticks, level, hx, hy, hz,
                    form, plateMask, hitPlate, plateRatio);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, DefenseFxPayload p) {
            buf.writeVarInt(p.casterId());
            buf.writeVarInt(p.flag());
            buf.writeDouble(p.x());
            buf.writeDouble(p.y());
            buf.writeDouble(p.z());
            buf.writeFloat(p.radius());
            buf.writeFloat(p.ratio());
            buf.writeVarInt(p.ticks());
            buf.writeVarInt(p.level());
            buf.writeDouble(p.hitX());
            buf.writeDouble(p.hitY());
            buf.writeDouble(p.hitZ());
            buf.writeVarInt(p.form());
            buf.writeVarInt(p.plateMask());
            buf.writeVarInt(p.hitPlate() + 1);
            buf.writeFloat(p.plateRatio());
        }
    };

    @Override
    public Type<DefenseFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.DefenseVisuals.accept(payload)));
    }
}
