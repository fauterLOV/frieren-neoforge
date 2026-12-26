package com.mak.frieren.item;

import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.network.StaffShotPayload;
import com.mak.frieren.util.StaffAimState;
import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.State;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.spell_engine.api.spell.event.SpellEvents;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Companion-specific gameplay and animation hooks. Spell Engine owns all casting and payment. */
public final class StaffMagic {
    private StaffMagic() {}

    public static void register() {
        SpellEvents.CASTING_ATTEMPT.PRE.register((SpellEvents.CastingAttemptEvent) args -> {
            if (args.caster() instanceof ServerPlayer player && FrierenEvents.isDowned(player.getUUID())
                    && args.spell().unwrapKey().map(k -> Catalog.get(k.location())).isPresent()) {
                return SpellCast.Attempt.none();
            }
            return null;
        });
        SpellEvents.SPELL_CAST.register((SpellEvents.SpellCastEvent) args -> {
            if (!(args.caster() instanceof ServerPlayer player) || !player.getMainHandItem().is(FrierenItems.STAFF.get())
                    || args.spell().unwrapKey().map(k -> Catalog.get(k.location())).isEmpty()) return;
            StaffAimState.shot(player);
            if (!player.isFakePlayer()) {
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new StaffShotPayload(player.getId(), false));
            }
        });
    }

    public static boolean casting(Player player) {
        if (!(player instanceof SpellCaster.Player caster)) return false;
        var process = caster.getSpellCastProcess();
        return process != null && Catalog.get(process.id()) != null;
    }

    // Free starting spells already work for all players. Only paid equivalents need carrying over.
    private static final Map<String, String> LEGACY = Map.ofEntries(
            Map.entry("frieren:black_zoltraak", "zoltraak_ancient"),
            Map.entry("frieren:catastravia", "catastravia"),
            Map.entry("frieren:detox", "antidote"),
            Map.entry("frieren:diagnosis", "diagnose"),
            Map.entry("frieren:identify_poison", "poison_test"),
            Map.entry("frieren:judradjim", "judradjim"),
            Map.entry("frieren:mikheit", "mikhait"),
            Map.entry("frieren:nephtyr", "nephtear"),
            Map.entry("frieren:reelseiden", "reelseiden"),
            Map.entry("frieren:sharp_wire", "wire"),
            Map.entry("frieren:sorganeil", "sorganeil"),
            Map.entry("frieren:three_spears", "spears"),
            Map.entry("frieren:vollzanbel", "vollzanbel"));

    static Set<String> equivalents(CompoundTag learned) {
        Set<String> spells = new LinkedHashSet<>();
        LEGACY.forEach((oldId, id) -> {
            if (learned.getBoolean(oldId) && Catalog.BY_ID.containsKey(id)) spells.add(id);
        });
        return spells;
    }

    public static void importLearnedSpells(ServerPlayer player) {
        var saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!saved.contains("frieren:learned_spells") || saved.getBoolean("frieren:grimoire_imported")) return;
        var spells = equivalents(saved.getCompound("frieren:learned_spells"));
        if (!spells.isEmpty()) State.importLearned(player, spells);
        saved.putBoolean("frieren:grimoire_imported", true);
    }
}
