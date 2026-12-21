package com.mak.frieren.network;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Server → owner: which own spells this player has studied, so scroll tooltips
 * can show «изучено / не изучено» without trusting the client's own state.
 */
public record LearnedSpellsPayload(List<String> spells) implements CustomPacketPayload {
    public static final Type<LearnedSpellsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "learned_spells"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LearnedSpellsPayload> CODEC = new StreamCodec<>() {
        @Override
        public LearnedSpellsPayload decode(RegistryFriendlyByteBuf buf) {
            int n = buf.readVarInt();
            List<String> ids = new ArrayList<>(n);
            for (int i = 0; i < n; i++) ids.add(buf.readUtf(128));
            return new LearnedSpellsPayload(ids);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, LearnedSpellsPayload payload) {
            buf.writeVarInt(payload.spells().size());
            for (String id : payload.spells()) buf.writeUtf(id, 128);
        }
    };

    @Override
    public Type<LearnedSpellsPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> com.mak.frieren.item.SpellKnowledge.setClientLearned(payload.spells())));
    }
}
