package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients to draw (or snap) one Sharp Wire.
 *
 * On cast the packet carries the resolved geometry: the caster's hand anchor,
 * the top anchor above the victim, the actual lift, the visual scale, the wire
 * length and how long the wire will hold — clients draw exactly what the
 * server hung, never a fixed-size effect. On release only the target id and
 * the flag are meaningful; the client fades the wire out and lets it snap.
 */
public record SharpWireFxPayload(int targetId, boolean release,
                                 double handX, double handY, double handZ,
                                 double topX, double topY, double topZ,
                                 float lift, float scale, float length, int ticks, int level)
        implements CustomPacketPayload {
    public static final Type<SharpWireFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sharp_wire_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SharpWireFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public SharpWireFxPayload decode(RegistryFriendlyByteBuf buf) {
            int targetId = buf.readVarInt();
            boolean release = buf.readBoolean();
            double hx = buf.readDouble(), hy = buf.readDouble(), hz = buf.readDouble();
            double tx = buf.readDouble(), ty = buf.readDouble(), tz = buf.readDouble();
            float lift = buf.readFloat(), scale = buf.readFloat(), length = buf.readFloat();
            int ticks = Math.max(1, buf.readVarInt());
            int level = buf.readVarInt();
            return new SharpWireFxPayload(targetId, release, hx, hy, hz, tx, ty, tz, lift, scale, length, ticks, level);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SharpWireFxPayload payload) {
            buf.writeVarInt(payload.targetId());
            buf.writeBoolean(payload.release());
            buf.writeDouble(payload.handX());
            buf.writeDouble(payload.handY());
            buf.writeDouble(payload.handZ());
            buf.writeDouble(payload.topX());
            buf.writeDouble(payload.topY());
            buf.writeDouble(payload.topZ());
            buf.writeFloat(payload.lift());
            buf.writeFloat(payload.scale());
            buf.writeFloat(payload.length());
            buf.writeVarInt(payload.ticks());
            buf.writeVarInt(payload.level());
        }
    };

    /** A snap: the wire lets the victim go and fades out on clients. */
    public static SharpWireFxPayload release(int targetId) {
        return new SharpWireFxPayload(targetId, true, 0, 0, 0, 0, 0, 0, 0F, 1F, 0F, 1, 1);
    }

    @Override
    public Type<SharpWireFxPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (payload.release()) {
                        com.mak.frieren.client.SharpWireVisuals.snap(payload.targetId());
                    } else {
                        com.mak.frieren.client.SharpWireVisuals.add(payload);
                    }
                }));
    }
}
