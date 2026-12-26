package com.mak.frieren.spell;

import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.item.SharpWire;
import com.mak.frieren.item.Sorganeil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The shared opening checks of every own spell cast: a dead, spectating or
 * downed caster is silently ignored; a caster held by Sorganeil or caught in a
 * Sharp Wire is refused with the usual action-bar line. Nothing is spent.
 */
public final class SpellGuard {
    private SpellGuard() {}

    /** True when the cast must stop here. */
    public static boolean refuses(ServerPlayer caster) {
        if (!caster.isAlive() || caster.isSpectator() || FrierenEvents.isDowned(caster.getUUID())) return true;
        if (Sorganeil.isBound(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sorganeil.bound"), true);
            return true;
        }
        if (SharpWire.isTethered(caster)) {
            caster.displayClientMessage(Component.translatable("frieren.sharp_wire.tethered"), true);
            return true;
        }
        return false;
    }
}
