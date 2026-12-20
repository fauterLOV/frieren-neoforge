package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Reelseiden's physical cut, sent to nearby clients.
 *
 * Two uses of the same packet:
 * <ul>
 *   <li>{@code entityId >= 0}: a creature died on the cut — the client splits its
 *   model along the plane through {@code (px, py, pz)} with normal {@code (nx, ny, nz)}
 *   and lets the two halves fall apart;</li>
 *   <li>{@code entityId == -1}: the blocks in {@code blocks} were sliced away —
 *   the client throws small textured fragments out of every one of them.</li>
 * </ul>
 * Everything is resolved on the server; clients only animate the result.
 */
public record ReelseidenSlicePayload(int entityId, double px, double py, double pz,
                                     float nx, float ny, float nz, long[] blocks) implements CustomPacketPayload {
    public static final Type<ReelseidenSlicePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "reelseiden_slice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ReelseidenSlicePayload> CODEC = new StreamCodec<>() {
        @Override
        public ReelseidenSlicePayload decode(RegistryFriendlyByteBuf buf) {
            int id = buf.readVarInt();
            double px = buf.readDouble();
            double py = buf.readDouble();
            double pz = buf.readDouble();
            float nx = buf.readFloat();
            float ny = buf.readFloat();
            float nz = buf.readFloat();
            int count = buf.readVarInt();
            long[] blocks = new long[Math.max(0, Math.min(count, 64))];
            for (int i = 0; i < blocks.length; i++) blocks[i] = buf.readLong();
            return new ReelseidenSlicePayload(id, px, py, pz, nx, ny, nz, blocks);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ReelseidenSlicePayload payload) {
            buf.writeVarInt(payload.entityId);
            buf.writeDouble(payload.px);
            buf.writeDouble(payload.py);
            buf.writeDouble(payload.pz);
            buf.writeFloat(payload.nx);
            buf.writeFloat(payload.ny);
            buf.writeFloat(payload.nz);
            buf.writeVarInt(payload.blocks.length);
            for (long block : payload.blocks) buf.writeLong(block);
        }
    };

    @Override
    public Type<ReelseidenSlicePayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.client.ReelseidenSlices.accept(payload)));
    }
}
