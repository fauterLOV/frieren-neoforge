package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.util.StaffAimState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server-confirmed shot, never a client request to spend mana or deal damage. */
public record StaffShotPayload(int entityId, boolean sustain) implements CustomPacketPayload {
    public static final Type<StaffShotPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "staff_shot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StaffShotPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, StaffShotPayload::entityId,
                    ByteBufCodecs.BOOL, StaffShotPayload::sustain, StaffShotPayload::new);
    @Override public Type<StaffShotPayload> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            var entity = context.player().level().getEntity(payload.entityId());
            if (entity instanceof LivingEntity living) {
                if (payload.sustain()) StaffAimState.sustain(living);
                else StaffAimState.shot(living);
            }
        }));
    }
}
