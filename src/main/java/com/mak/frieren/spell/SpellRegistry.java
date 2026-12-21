package com.mak.frieren.spell;

import com.mak.frieren.item.Catastravia;
import com.mak.frieren.item.Defense;
import com.mak.frieren.item.Detox;
import com.mak.frieren.item.Diagnosis;
import com.mak.frieren.item.FlowerField;
import com.mak.frieren.item.IdentifyPoison;
import com.mak.frieren.item.Judradjim;
import com.mak.frieren.item.Mikheit;
import com.mak.frieren.item.Nephtyr;
import com.mak.frieren.item.Reelseiden;
import com.mak.frieren.item.SharpWire;
import com.mak.frieren.item.Sorganeil;
import com.mak.frieren.item.ThreeSpears;
import com.mak.frieren.item.Vollzanbel;
import com.mak.frieren.item.Zoltraak;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The mod's own spell registry: every own spell id with its cast channel, level
 * cap and status. Implemented spells carry a cast entry point used by the
 * staff, the scrolls and the commands; planned spells ({@link SpellIds}) are
 * already reserved with their channel and level cap so scrolls, staff slots,
 * commands and docs can be prepared before their mechanics land. Flight is a
 * toggle rather than a cast and stays in {@code StaffFlightSpell}.
 */
public final class SpellRegistry {
    public enum Status { IMPLEMENTED, PLANNED }

    /** One registered id: channel from the anime scene, level cap and (for implemented spells) the cast. */
    public record SpellDefinition(String id, SpellChannel channel, int maxLevel, Status status, FrierenSpell spell) {
        public boolean implemented() {
            return spell != null;
        }
    }

    private static final Map<String, SpellDefinition> ALL = new LinkedHashMap<>();

    static {
        // Implemented own spells.
        implemented(Catastravia.SPELL_ID, SpellChannel.STAFF, Catastravia.MAX_LEVEL, Catastravia::cast);
        implemented(Nephtyr.SPELL_ID, SpellChannel.STAFF, Nephtyr.MAX_LEVEL, Nephtyr::cast);
        implemented(ThreeSpears.SPELL_ID, SpellChannel.HAND, ThreeSpears.MAX_LEVEL, ThreeSpears::cast);
        implemented(SharpWire.SPELL_ID, SpellChannel.HAND, SharpWire.MAX_LEVEL, SharpWire::cast);
        implemented(IdentifyPoison.SPELL_ID, SpellChannel.HAND, 1, (p, h, lv) -> IdentifyPoison.cast(p, h));
        implemented(Detox.SPELL_ID, SpellChannel.HAND, Detox.MAX_LEVEL, Detox::cast);
        implemented(Diagnosis.SPELL_ID, SpellChannel.HAND, 1, (p, h, lv) -> Diagnosis.cast(p, h));
        implemented(Vollzanbel.SPELL_ID, SpellChannel.STAFF, Vollzanbel.MAX_LEVEL, Vollzanbel::cast);
        implemented(Judradjim.SPELL_ID, SpellChannel.STAFF, 1, (p, h, lv) -> Judradjim.cast(p, h));
        implemented(Reelseiden.SPELL_ID, SpellChannel.HAND, 1, (p, h, lv) -> Reelseiden.cast(p, h));
        implemented(Sorganeil.SPELL_ID, SpellChannel.GAZE, 1, (p, h, lv) -> Sorganeil.cast(p, h));
        implemented(Mikheit.SPELL_ID, SpellChannel.HAND, 1, (p, h, lv) -> Mikheit.cast(p, h));
        implemented(FlowerField.SPELL_ID, SpellChannel.HAND, FlowerField.MAX_LEVEL, (p, h, lv) -> FlowerField.cast(p, lv));
        implemented(Defense.SPELL_ID, SpellChannel.STAFF, Defense.MAX_LEVEL, Defense::cast);
        implemented(Defense.HEX_SPELL_ID, SpellChannel.STAFF, Defense.MAX_LEVEL, Defense::castHexes);
        implemented(Zoltraak.SPELL_ID, SpellChannel.STAFF, Zoltraak.MAX_LEVEL, Zoltraak::cast);
        implemented(Zoltraak.BLACK_SPELL_ID, SpellChannel.STAFF, Zoltraak.MAX_LEVEL, Zoltraak::castBlack);

        // Own-IP reworks in docs/OWN-IP.md.
        planned(SpellIds.SINGULARITY, SpellChannel.STAFF, 1);
        planned(SpellIds.AUSERLESE, SpellChannel.HAND, 1);

        // Next anime spells in the queue (docs/SPELLS-ANIME.md).
        planned(SpellIds.REAMSTROHA, SpellChannel.STAFF, 3);
        planned(SpellIds.DORAGATE, SpellChannel.STAFF, 3);
        planned(SpellIds.JUBELADE, SpellChannel.STAFF, 3);
        planned(SpellIds.WALDGOSE, SpellChannel.STAFF, 3);
        planned(SpellIds.DAOSDORG, SpellChannel.STAFF, 1);
        planned(SpellIds.CLONE_MAGIC, SpellChannel.STAFF, 1);
        planned(SpellIds.HEIGHT_OF_MAGIC, SpellChannel.STAFF, 1);
        planned(SpellIds.NEBELADORA, SpellChannel.STAFF, 1);
        planned(SpellIds.ERILFRACHTE, SpellChannel.STAFF, 1);
        planned(SpellIds.DIGARDNACHT, SpellChannel.STAFF, 1);
        planned(SpellIds.MEDROZOBALT, SpellChannel.STAFF, 3);
        planned(SpellIds.JILWER, SpellChannel.HAND, 1);
        planned(SpellIds.BARGLAND, SpellChannel.STAFF, 1);
        planned(SpellIds.BARRIER_BREAK, SpellChannel.HAND, 1);
        planned(SpellIds.DISPEL_BARRIER, SpellChannel.HAND, 1);
        planned(SpellIds.RESTRAINT, SpellChannel.HAND, 1);
        planned(SpellIds.FORESIGHT, SpellChannel.GAZE, 1);
        planned(SpellIds.TELEKINESIS, SpellChannel.HAND, 1);
        planned(SpellIds.REFLECTION, SpellChannel.STAFF, 1);
        planned(SpellIds.AWAKENING, SpellChannel.HAND, 1);
        planned(SpellIds.SLEEPING_CURSE, SpellChannel.HAND, 1);
        planned(SpellIds.HEALING, SpellChannel.HAND, 3);
        planned(SpellIds.AUTOPSY, SpellChannel.HAND, 1);
        planned(SpellIds.MANA_DETECTION, SpellChannel.GAZE, 1);
        planned(SpellIds.MANA_TRACE, SpellChannel.GAZE, 1);
        planned(SpellIds.HUMAN_FORM, SpellChannel.HAND, 1);
        planned(SpellIds.GOLEM_MAGIC, SpellChannel.STAFF, 1);
    }

    private SpellRegistry() {}

    private static void implemented(String id, SpellChannel channel, int maxLevel, CastFn cast) {
        ALL.put(id, new SpellDefinition(id, channel, maxLevel, Status.IMPLEMENTED, new SimpleSpell(id, channel, maxLevel, cast)));
    }

    private static void planned(String id, SpellChannel channel, int maxLevel) {
        ALL.put(id, new SpellDefinition(id, channel, maxLevel, Status.PLANNED, null));
    }

    /** The implemented own spell under {@code id}, or null for planned, Iron's, addon or unknown ids. */
    public static FrierenSpell own(String id) {
        SpellDefinition def = id == null ? null : ALL.get(id);
        return def == null ? null : def.spell();
    }

    /** Any registered definition (implemented or planned), or null. */
    public static SpellDefinition definition(String id) {
        return id == null ? null : ALL.get(id);
    }

    public static boolean isOwn(String id) {
        return own(id) != null;
    }

    public static boolean isPlanned(String id) {
        SpellDefinition def = definition(id);
        return def != null && def.status() == Status.PLANNED;
    }

    public static Collection<SpellDefinition> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    public static List<SpellDefinition> plannedSpells() {
        List<SpellDefinition> out = new ArrayList<>();
        for (SpellDefinition def : ALL.values()) if (def.status() == Status.PLANNED) out.add(def);
        return out;
    }

    @FunctionalInterface
    private interface CastFn {
        void cast(ServerPlayer caster, InteractionHand hand, int level);
    }

    private record SimpleSpell(String id, SpellChannel channel, int maxLevel, CastFn fn) implements FrierenSpell {
        @Override
        public void cast(ServerPlayer caster, InteractionHand hand, int level) {
            fn.cast(caster, hand, Math.max(1, Math.min(maxLevel, level)));
        }
    }
}
