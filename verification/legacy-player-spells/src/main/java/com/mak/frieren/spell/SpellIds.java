package com.mak.frieren.spell;

/**
 * Every spell id of the mod's own IP, reserved up front: the spells that
 * already exist, the own-IP reworks in the plan and the next anime spells in
 * the queue. A spell's item id is always {@code frieren:<path>} matching its
 * spell id, so scrolls, staff slots, commands and future crafts stay stable.
 */
public final class SpellIds {
    private SpellIds() {}

    // --- existing own spells ---
    public static final String FLIGHT = "frieren:flight";
    public static final String FLOWER_FIELD = "frieren:flower_field";
    public static final String MIKHEIT = "frieren:mikheit";
    public static final String SORGANEIL = "frieren:sorganeil";
    public static final String REELSEIDEN = "frieren:reelseiden";
    public static final String JUDRADJIM = "frieren:judradjim";
    public static final String VOLLZANBEL = "frieren:vollzanbel";
    public static final String DETOX = "frieren:detox";
    public static final String DIAGNOSIS = "frieren:diagnosis";
    public static final String SHARP_WIRE = "frieren:sharp_wire";
    public static final String IDENTIFY_POISON = "frieren:identify_poison";
    public static final String THREE_SPEARS = "frieren:three_spears";
    public static final String NEPHTYR = "frieren:nephtyr";
    public static final String CATASTRAVIA = "frieren:catastravia";

    // --- own-IP reworks in the plan (docs/OWN-IP.md) ---
    public static final String DEFENSE = "frieren:defense";
    public static final String DEFENSE_HEX = "frieren:defense_hex";
    public static final String ZOLTRAAK = "frieren:zoltraak";
    public static final String BLACK_ZOLTRAAK = "frieren:black_zoltraak";
    public static final String SINGULARITY = "frieren:singularity";
    public static final String AUSERLESE = "frieren:auserlese";

    // --- next anime spells in the queue ---
    public static final String REAMSTROHA = "frieren:reamstroha";
    public static final String DORAGATE = "frieren:doragate";
    public static final String JUBELADE = "frieren:jubelade";
    public static final String WALDGOSE = "frieren:waldgose";
    public static final String DAOSDORG = "frieren:daosdorg";
    public static final String CLONE_MAGIC = "frieren:clone_magic";
    public static final String HEIGHT_OF_MAGIC = "frieren:height_of_magic";
    public static final String NEBELADORA = "frieren:nebeladora";
    public static final String ERILFRACHTE = "frieren:erilfrachte";
    public static final String DIGARDNACHT = "frieren:digardnacht";
    public static final String MEDROZOBALT = "frieren:medrozobalt";
    public static final String JILWER = "frieren:jilwer";
    public static final String BARGLAND = "frieren:bargland";
    public static final String BARRIER_BREAK = "frieren:barrier_break";
    public static final String DISPEL_BARRIER = "frieren:dispel_barrier";
    public static final String RESTRAINT = "frieren:restraint";
    public static final String FORESIGHT = "frieren:foresight";
    public static final String TELEKINESIS = "frieren:telekinesis";
    public static final String REFLECTION = "frieren:reflection";
    public static final String AWAKENING = "frieren:awakening";
    public static final String SLEEPING_CURSE = "frieren:sleeping_curse";
    public static final String HEALING = "frieren:healing";
    public static final String AUTOPSY = "frieren:autopsy";
    public static final String MANA_DETECTION = "frieren:mana_detection";
    public static final String MANA_TRACE = "frieren:mana_trace";
    public static final String HUMAN_FORM = "frieren:human_form";
    public static final String GOLEM_MAGIC = "frieren:golem_magic";
}
