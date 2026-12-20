package com.mak.frieren.compat;

import com.mak.frieren.item.SharpWire;
import com.mak.frieren.item.Sorganeil;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Iron's-only listeners. This class is loaded by {@link Compat#registerIronHooks()}
 * only when Iron's Spells is installed, so its Iron's types never resolve otherwise.
 */
final class IronSpellHooks {
    private IronSpellHooks() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(IronSpellHooks::preCast);
    }

    /** A Sorganeil-bound or wire-hung caster cannot reach its mana: no Iron's spell may start. */
    private static void preCast(SpellPreCastEvent event) {
        if (Sorganeil.isBound(event.getEntity()) || SharpWire.isHung(event.getEntity())) event.setCanceled(true);
    }
}
