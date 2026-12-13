package com.mak.frieren.compat;

import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.MagicHelper;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastResult;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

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

        CastResult result = spell.canBeCastedBy(level, CastSource.SWORD, data, player);
        if (result == null || !result.isSuccess()) {
            if (result != null && result.message != null) return result.message.getString();
            return "каст отклонён";
        }
        if (!spell.checkPreCastConditions(player.level(), level, player, data)) {
            // The addon's own gate: Zoltraak refuses to start while a beam from
            // the same caster is still alive. That is a "wait a moment", not a
            // broken staff, so it has to say so.
            return "заряд ещё в полёте";
        }

        // Mana and cooldown stay Iron's business; only the animation is ours.
        if (CastSource.SWORD.consumesMana()) {
            data.setMana(Math.max(0.0F, data.getMana() - spell.getManaCost(level)));
        }
        spell.castSpell(player.level(), level, player, CastSource.SWORD, false);
        if (triggerCooldown) {
            MagicHelper.MAGIC_MANAGER.addCooldown(player, spell, CastSource.SWORD);
        }
        return null;
    }

    static boolean hasSpell(String id) {
        if (id == null || ResourceLocation.tryParse(id) == null) return false;
        AbstractSpell spell = SpellRegistry.getSpell(id);
        return spell != null && spell != SpellRegistry.none();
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

    static boolean cast(Entity caster, String namespace, String path, int level) {
        if (!(caster instanceof LivingEntity living)) return false;

        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, path);
        AbstractSpell spell = SpellRegistry.REGISTRY.get(id);
        if (spell == null) return false;

        Level level_ = living.level();
        if (level_.isClientSide()) return false;

        // Canon: her mana is the deepest there is. Without this the spell data
        // starts at zero and onCast quietly bails out while still looking successful.
        MagicData data = new MagicData();
        data.setMana(100000.0F);

        spell.onCast(level_, level, living, CastSource.MOB, data);
        return true;
    }
}
