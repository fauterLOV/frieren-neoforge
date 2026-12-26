package com.mak.frieren.item;

import dev.xelking.frieren.Catalog;
import net.minecraft.nbt.CompoundTag;

import java.util.Set;

/** Check migration against the actual grimoire catalog without starting Minecraft. */
public final class StaffMigrationSmoke {
    public static void main(String[] args) {
        CompoundTag old = new CompoundTag();
        old.putBoolean("frieren:flight", true);
        old.putBoolean("frieren:defense", true);
        old.putBoolean("frieren:flower_field", true);
        old.putBoolean("frieren:zoltraak", true);
        old.putBoolean("frieren:diagnosis", false);
        old.putBoolean("other_mod:diagnosis", true);
        old.putBoolean("frieren:unknown", true);
        if (!StaffMagic.equivalents(old).isEmpty()) throw new AssertionError("Granted unrelated magic");
        for (String id : Set.of("flight", "barrier", "meadow", "zoltraak")) {
            if (Catalog.BY_ID.get(id).price() != 0 || !Catalog.START.contains(id)) {
                throw new AssertionError("Missing free equivalent " + id);
            }
        }

        old.putBoolean("frieren:diagnosis", true);
        if (!StaffMagic.equivalents(old).equals(Set.of("diagnose"))) throw new AssertionError("Diagnosis transfer");
        for (String id : Set.of("black_zoltraak", "catastravia", "detox", "identify_poison", "judradjim", "mikheit",
                "nephtyr", "reelseiden", "sharp_wire", "sorganeil", "three_spears", "vollzanbel")) {
            old.putBoolean("frieren:" + id, true);
        }
        var expected = Set.of("zoltraak_ancient", "catastravia", "antidote", "diagnose", "poison_test", "judradjim",
                "mikhait", "nephtear", "reelseiden", "wire", "sorganeil", "spears", "vollzanbel");
        var before = old.copy();
        for (int login = 0; login < 2; login++) {
            var result = StaffMagic.equivalents(old);
            if (!result.equals(expected) || result.stream().anyMatch(id -> Catalog.BY_ID.get(id).price() <= 0)) {
                throw new AssertionError("Unexpected spell transfer " + result);
            }
            if (!old.equals(before)) throw new AssertionError("Changed source NBT");
        }
        System.out.println("MIGRATION_PASS 13 paid spells, 4 starter equivalents, unknown and unset flags ignored");
    }
}
