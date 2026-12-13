package com.mak.frieren.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Server-side tuning. Everything here is "how she behaves", not "what she thinks".
 */
public final class FrierenConfig {

    public static final ModConfigSpec SPEC;
    public static final FrierenConfig INSTANCE;

    static {
        Pair<FrierenConfig, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(FrierenConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    public final ModConfigSpec.BooleanValue announceRites;
    public final ModConfigSpec.BooleanValue graveMarkers;
    public final ModConfigSpec.IntValue soulCooldownTicks;
    public final ModConfigSpec.DoubleValue soulSearchRadius;
    public final ModConfigSpec.BooleanValue canDie;
    public final ModConfigSpec.BooleanValue spellChargesEnabled;
    public final ModConfigSpec.BooleanValue mimics;
    public final ModConfigSpec.BooleanValue spawnOnWorldStart;
    public final ModConfigSpec.BooleanValue autoDefense;
    public final ModConfigSpec.DoubleValue strongEnemyHealth;
    public final ModConfigSpec.DoubleValue strongHitDamage;

    private FrierenConfig(ModConfigSpec.Builder b) {
        b.comment("How Frieren behaves on this server.").push("frieren");

        announceRites = b
                .comment("Print a line in chat when she guides a soul to its final rest.")
                .define("announceRites", true);

        graveMarkers = b
                .comment("Leave a small marker where a soul was guided (a flower, when there is grass to plant it in).")
                .define("graveMarkers", true);

        soulCooldownTicks = b
                .comment("Minimum ticks between soul guidances. Default 1200 (one minute).")
                .defineInRange("soulCooldownTicks", 1200, 0, 24000);

        soulSearchRadius = b
                .comment("How far she will notice a fallen soul.")
                .defineInRange("soulSearchRadius", 24.0D, 4.0D, 64.0D);

        canDie = b
                .comment("If false she never dies; she kneels and returns after a while.")
                .define("canDie", false);

        spellChargesEnabled = b
                .comment("Require a 'Zoltraak Charge' item to cast magic when Iron's Spells is not installed.")
                .define("spellChargesEnabled", true);

        mimics = b
                .comment("Let her fall for mimics: she walks up to one and gets swallowed until you kill it.")
                .define("fallForMimics", true);

        spawnOnWorldStart = b
                .comment("She is already in the world when the first player arrives, and there is only ever one of her.")
                .define("spawnOnWorldStart", true);

        b.push("defense");
        autoDefense = b.comment("Automatically use Defensive Magic when Frieren Spells is available.")
                .define("enabled", true);
        strongEnemyHealth = b.comment("Maximum health in HP that qualifies a mob for piercing the extra close-range guard. Bosses always qualify.")
                .defineInRange("strongEnemyHealth", 100D, 1D, 1000000D);
        strongHitDamage = b.comment("Individual hits at or above this damage in HP also count as very strong.")
                .defineInRange("strongHitDamage", 20D, 1D, 1000000D);
        b.pop();

        b.pop();
    }

    public static boolean announce() {
        return SPEC.isLoaded() ? INSTANCE.announceRites.get() : true;
    }

    public static boolean markers() {
        return SPEC.isLoaded() ? INSTANCE.graveMarkers.get() : true;
    }

    public static int soulCooldown() {
        return SPEC.isLoaded() ? INSTANCE.soulCooldownTicks.get() : 1200;
    }

    public static double soulRadius() {
        return SPEC.isLoaded() ? INSTANCE.soulSearchRadius.get() : 24.0D;
    }

    public static boolean canDie() {
        return SPEC.isLoaded() ? INSTANCE.canDie.get() : false;
    }

    public static boolean charges() {
        return SPEC.isLoaded() ? INSTANCE.spellChargesEnabled.get() : true;
    }

    public static boolean mimics() {
        return SPEC.isLoaded() ? INSTANCE.mimics.get() : true;
    }

    public static boolean spawnOnWorldStart() {
        return SPEC.isLoaded() ? INSTANCE.spawnOnWorldStart.get() : true;
    }

    public static boolean autoDefense() { return !SPEC.isLoaded() || INSTANCE.autoDefense.get(); }
    public static double strongEnemyHealth() { return SPEC.isLoaded() ? INSTANCE.strongEnemyHealth.get() : 100D; }
    public static double strongHitDamage() { return SPEC.isLoaded() ? INSTANCE.strongHitDamage.get() : 20D; }
}
