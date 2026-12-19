package com.mak.frieren.compat;

import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.ai.SpellJudgment;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastResult;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Direct references to Iron's Spells live here and nowhere else, so that this
 * class is only ever loaded when the mod is actually installed.
 */
final class IronSpellsCompat {

    private IronSpellsCompat() {}

    /**
     * Casts one configured template through Iron's own pipeline.
     *
     * Returns null on success, or the reason it was refused — Iron's own wording,
     * so "not learned" and "on cooldown" are not all reported as "no mana".
     *
     * Note the call at the end: {@code castSpell}, not {@code onCast}. Iron's runs
     * attemptInitiateCast -> castSpell -> onCast, and addons override castSpell to
     * do their real work (Zoltraak spawns its beam there). Calling onCast directly
     * skipped that entirely, which is why a staff cast could pass every check and
     * still do nothing.
     */
    static String castFromStaff(ServerPlayer player, ItemStack stack, String id,
                                int level, boolean triggerCooldown, String equipmentSlot) {
        AbstractSpell spell = SpellRegistry.getSpell(id);
        if (spell == null || spell == SpellRegistry.none()) return "неизвестное заклинание: " + id;

        MagicData data = MagicData.getPlayerMagicData(player);
        if (data == null) return "нет магических данных";
        if (data.isCasting()) return "уже идёт каст";

        // A staff is a mana focus, not a sword proc. Respect learning, mana,
        // adventure restrictions and any existing cooldowns through Iron's API.
        CastResult result = spell.canBeCastedBy(level, CastSource.SPELLBOOK, data, player);
        if (result == null || !result.isSuccess()) {
            if (result != null && result.message != null) return result.message.getString();
            return "каст отклонён";
        }
        if (!spell.checkPreCastConditions(player.level(), level, player, data)) {
            if (com.mak.frieren.config.StaffSpellConfig.DEFENSE.equals(id)) return "Защитный барьер уже активен";
            // The addon's own gate: Zoltraak refuses to start while a beam from
            // the same caster is still alive. That is a "wait a moment", not a
            // broken staff, so it has to say so.
            return "заряд ещё в полёте";
        }
        var preCast = new io.redspace.ironsspellbooks.api.events.SpellPreCastEvent(
                player, spell.getSpellId(), level, spell.getSchoolType(), CastSource.SPELLBOOK);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(preCast).isCanceled()) {
            return "каст отменён";
        }

        // castSpell owns payment, event modifiers, creative rules and mana sync.
        // Do NOT subtract mana here: that used to charge twice for each shot.
        spell.castSpell(player.level(), level, player, CastSource.SPELLBOOK, triggerCooldown);
        // The addon's void castSpell can reject LARGE's double mana cost after
        // canBeCastedBy passed. A returned method is not proof of a fired shot.
        if ((id.equals("frierenvoid:zoltraak") || id.equals("frierenvoid:black_zoltraak"))
                && !Compat.hasActiveZoltraak(player)) return "каст отклонён: заряд не создан";
        return null;
    }

    static boolean hasSpell(String id) {
        if (id == null || ResourceLocation.tryParse(id) == null) return false;
        AbstractSpell spell = SpellRegistry.getSpell(id);
        return spell != null && spell != SpellRegistry.none();
    }

    /** Drops an Iron's cast in progress. Sorganeil calls this every tick while it holds a target. */
    static void interruptCast(LivingEntity entity) {
        MagicData data = MagicData.getPlayerMagicData(entity);
        if (data != null && data.isCasting()) data.resetCastingState();
    }

    // Iron's 3.16.4 Angel Wings lasts floor(spell power) seconds. Use its
    // configured level-one price over that time, without casting a second spell.
    static float flightRate(ServerPlayer player) {
        if (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.ADVENTURE
                && io.redspace.ironsspellbooks.config.ServerConfigs.DISABLE_ADVENTURE_MODE_CASTING.get()) return 0;
        AbstractSpell wings = SpellRegistry.ANGEL_WINGS_SPELL.get();
        int seconds = (int) wings.getSpellPower(1, player);
        return seconds > 0 ? wings.getManaCost(1) / (float) seconds : 0;
    }

    static boolean debitMana(ServerPlayer player, float cost, boolean spend, boolean allowZero) {
        MagicData data = MagicData.getPlayerMagicData(player);
        if (data == null || !Float.isFinite(cost) || cost <= 0) return false;
        float before = data.getMana();
        if (!Float.isFinite(before) || before <= 0) return false;
        if (!spend) return before >= cost;
        data.setMana(Math.max(0, before - cost));
        float after = data.getMana();
        // setMana posts ChangeManaEvent but doesn't send the HUD update.
        if (!player.isFakePlayer() && (int) after != (int) before)
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new io.redspace.ironsspellbooks.network.SyncManaPacket(data));
        return (allowZero || after > 0.0001F) && after < before;
    }

    /**
     * Puts the addon's spells into our creative tab as ready scrolls, so they sit
     * next to the staff instead of being buried in Iron's own tab.
     *
     * Scrolls are Iron's own item with a spell container component — the same
     * thing its creative tab builds, so they behave exactly like the originals.
     */
    static void addSpellScrolls(net.minecraft.world.item.CreativeModeTab.Output output, String namespace) {
        java.util.List<ResourceLocation> ids = new java.util.ArrayList<>(SpellRegistry.REGISTRY.keySet());
        ids.sort(java.util.Comparator.comparing(ResourceLocation::toString));

        for (ResourceLocation id : ids) {
            if (!namespace.equals(id.getNamespace())) continue;
            // Black Zoltraak is the same spell in its demonic colour — one scroll
            // of it is enough, otherwise the tab shows a duplicate.
            if (id.getPath().contains("black")) continue;

            AbstractSpell spell = SpellRegistry.REGISTRY.get(id);
            if (spell == null) continue;

            ItemStack stack = new ItemStack(io.redspace.ironsspellbooks.registries.ItemRegistry.SCROLL.get());
            io.redspace.ironsspellbooks.api.spells.ISpellContainer.createScrollContainer(spell, 1, stack);
            output.accept(stack);
        }
    }

    static boolean castCompanionSpell(FrierenEntity caster, String id, LivingEntity enemy, float incomingHit) {
        if (!(caster.level() instanceof ServerLevel world)) return false;
        AbstractSpell spell = SpellRegistry.getSpell(id);
        if (spell == null || spell == SpellRegistry.none() || !spell.isEnabled()) return false;
        int min = spell.getMinLevel(), max = spell.getMaxLevel();
        if (min < 1 || max < min) return false;
        boolean ward = StaffSpellConfig.DEFENSE.equals(id);
        int level = SpellJudgment.choose(caster, enemy, ward, incomingHit, min, max, spell.getSpellPower(min, caster));
        com.mak.frieren.FrierenMod.LOG.debug("Frieren chose {} level {}/{} against {}", id, level, max, enemy.getType());

        // Canon: her mana is the deepest there is. Without this the spell data
        // starts at zero and onCast quietly bails out while still looking successful.
        MagicData data = new MagicData();
        data.setMana(100000.0F);

        if (!spell.checkPreCastConditions(world, level, caster, data)) return false;
        if (StaffSpellConfig.ZOLTRAAK.equals(id)) {
            // launch takes power, not a level. It applies the mode multiplier itself.
            float power = spell.getSpellPower(level, caster);
            return Float.isFinite(power) && power > 0 && Compat.launchZoltraak(world, caster, power);
        }
        spell.onCast(world, level, caster, CastSource.MOB, data);
        return true;
    }
}
