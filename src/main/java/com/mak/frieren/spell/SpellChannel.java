package com.mak.frieren.spell;

/**
 * Where a spell leaves the caster, taken from its anime scene: the hand, the
 * staff (gem / raised staff) or the gaze. The channel is recorded per spell so
 * future animations, anchors and tooltips follow the lore.
 */
public enum SpellChannel {
    /** The spell leaves the caster's hand (Draht's wire, Sein's light, Übel's slash). */
    HAND,
    /** The spell goes through the staff held in hand (Denken's stars, Lawine's blades, Zoltraak). */
    STAFF,
    /** The spell is cast by looking at the target (Sorganeil). */
    GAZE
}
