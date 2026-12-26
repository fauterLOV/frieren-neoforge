package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Tells nearby clients that an entity is (or is no longer) held by Sorganeil.
 *
 * Vanilla 1.21 only sends {@code ClientboundUpdateMobEffectPacket} for players:
 * a mob's effect stays on the server (its particles travel through synched
 * entity data instead), so the client cannot use {@code hasEffect} to decide
 * whether to draw the loops. This packet carries that state explicitly.
 */
public record SorganeilSyncPayload(int entityId, boolean bound) implements CustomPacketPayload {
    public static final Type<SorganeilSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "sorganeil_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SorganeilSyncPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SorganeilSyncPayload::entityId,
            ByteBufCodecs.BOOL, SorganeilSyncPayload::bound,
            SorganeilSyncPayload::new);

    @Override
    public Type<SorganeilSyncPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() ->
                        com.mak.frieren.client.SorganeilVisuals.setBound(payload.entityId(), payload.bound())));
    }
}
