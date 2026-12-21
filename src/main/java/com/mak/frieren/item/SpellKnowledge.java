package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.network.LearnedSpellsPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which spells a player has studied from scrolls.
 *
 * The mod's own spells follow the flight scroll: a spell must be studied before
 * it can be cast through the staff. Studying is done on the spell's own scroll
 * with Shift + use — the scroll is used up in survival (kept in creative) and
 * the spell stays learned on the player's persisted NBT, so it survives death
 * and relogin. A plain use of the scroll keeps casting the spell directly as
 * before, without the staff and without studying.
 *
 * Flight keeps its original {@code frieren:flight} flag so existing saves stay
 * valid; it is treated as learned when either flag is set. The learned set is
 * mirrored to the owner's client for scroll tooltips.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class SpellKnowledge {
    private static final String ROOT = "frieren:learned_spells";

    /** Every spell that can be studied and then cast through the staff. */
    private static final String[] OWN_SPELLS = {
            StaffFlightSpell.SPELL_ID,
            StaffSpellConfig.FLOWERS,
            StaffSpellConfig.MIKHEIT,
            StaffSpellConfig.SORGANEIL,
            StaffSpellConfig.REELSEIDEN,
            StaffSpellConfig.JUDRAJIM,
            StaffSpellConfig.VOLLZANBEL,
            StaffSpellConfig.DETOX,
            StaffSpellConfig.DIAGNOSIS,
            StaffSpellConfig.SHARP_WIRE,
            StaffSpellConfig.IDENTIFY_POISON,
            StaffSpellConfig.THREE_SPEARS,
            StaffSpellConfig.NEPHTYR,
            StaffSpellConfig.CATASTRAVIA,
            StaffSpellConfig.OWN_DEFENSE,
            Zoltraak.SPELL_ID,
            Zoltraak.BLACK_SPELL_ID
    };

    /** Client-side mirror of the owner's learned set, filled by {@code frieren:learned_spells}. */
    private static final Set<String> CLIENT_LEARNED = new HashSet<>();

    private SpellKnowledge() {}

    public static String[] ownSpells() {
        return OWN_SPELLS.clone();
    }

    public static boolean isOwnSpell(String spellId) {
        if (spellId == null) return false;
        if (Defense.HEX_SPELL_ID.equals(spellId)) return true; // second form of the defense spell
        for (String id : OWN_SPELLS) {
            if (id.equals(spellId)) return true;
        }
        return false;
    }

    /** Translation key of a spell's display name, e.g. {@code spell.frieren.catastravia}. */
    public static String nameKey(String spellId) {
        return "spell." + spellId.replace(':', '.');
    }

    /** True once the player has studied the spell's scroll (or flight's teaching scroll). */
    public static boolean learned(Player player, String spellId) {
        if (player == null || spellId == null) return false;
        if (StaffFlightSpell.SPELL_ID.equals(spellId) && StaffFlightSpell.learned(player)) return true;
        // studying the defensive magic scroll teaches both of its forms
        if (Defense.HEX_SPELL_ID.equals(spellId)) spellId = Defense.SPELL_ID;
        return persisted(player).getCompound(ROOT).getBoolean(spellId);
    }

    /** Teaches the spell for good. Returns false when it was already known or the player is not a server player. */
    public static boolean learn(Player player, String spellId) {
        if (!(player instanceof ServerPlayer server) || spellId == null) return false;
        if (learned(server, spellId)) return false;
        if (Defense.HEX_SPELL_ID.equals(spellId)) spellId = Defense.SPELL_ID;
        if (StaffFlightSpell.SPELL_ID.equals(spellId)) StaffFlightSpell.learn(server);
        CompoundTag persisted = persisted(server);
        CompoundTag root = persisted.getCompound(ROOT).copy();
        root.putBoolean(spellId, true);
        persisted.put(ROOT, root);
        server.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        syncLearned(server);
        return true;
    }

    /** Teaches every own spell (the admin command and the smoke tests). Returns how many were new. */
    public static int learnAll(Player player) {
        int added = 0;
        for (String id : OWN_SPELLS) {
            if (learn(player, id)) added++;
        }
        if (player instanceof ServerPlayer server) syncLearned(server);
        return added;
    }

    /** Sends the player's learned set to their own client (tooltips). */
    public static void syncLearned(ServerPlayer player) {
        if (player.isFakePlayer()) return;
        List<String> ids = new ArrayList<>();
        for (String id : OWN_SPELLS) {
            if (learned(player, id)) ids.add(id);
        }
        PacketDistributor.sendToPlayer(player, new LearnedSpellsPayload(ids));
    }

    /** Client side: replaces the mirror with the server's list. */
    public static void setClientLearned(List<String> ids) {
        CLIENT_LEARNED.clear();
        CLIENT_LEARNED.addAll(ids);
    }

    /** Client side: whether the local player has studied the spell (for scroll tooltips). */
    public static boolean learnedOnClient(String spellId) {
        return spellId != null && CLIENT_LEARNED.contains(spellId);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer server) syncLearned(server);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer server) syncLearned(server);
    }

    /**
     * Sneak + right-click on a spell scroll: studies the scroll, learning the spell
     * for good and using up one scroll in survival. Returns true when the click was
     * a study action, so the caller must not cast the spell as well.
     */
    public static boolean handleScrollUse(ServerPlayer player, InteractionHand hand, String spellId) {
        if (!player.isShiftKeyDown()) return false;
        ItemStack stack = player.getItemInHand(hand);
        if (learned(player, spellId)) {
            player.displayClientMessage(Component.translatable("frieren.spell.already_learned",
                    Component.translatable(nameKey(spellId))), true);
            return true;
        }
        learn(player, spellId);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.displayClientMessage(Component.translatable("frieren.spell.learned",
                Component.translatable(nameKey(spellId))), false);
        return true;
    }

    private static CompoundTag persisted(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }
}
