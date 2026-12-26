package com.mak.frieren.spell;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/**
 * One of the mod's own spells: the registry entry used by the staff, the
 * scrolls and the commands. Implementations are the existing static spell
 * classes wrapped by {@link SpellRegistry}.
 */
public interface FrierenSpell {
    /** Spell id, e.g. {@code frieren:catastravia}. */
    String id();

    /** Cast channel from the anime scene. */
    SpellChannel channel();

    /** Highest level the staff slot accepts. */
    int maxLevel();

    /** Casts at {@code level} (1..maxLevel); the spell itself validates and reports refusals. */
    void cast(ServerPlayer caster, InteractionHand hand, int level);

    /** Casts at level I. */
    default void cast(ServerPlayer caster, InteractionHand hand) {
        cast(caster, hand, 1);
    }
}
