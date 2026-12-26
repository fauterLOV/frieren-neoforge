package com.mak.frieren.mana;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.network.ManaSyncPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The mod's own mana pool — Frieren's mana as shown in the anime: a personal
 * reserve that every own spell and flight draw from, and that recovers slowly
 * on its own. After spending the reserve stops recovering for a moment
 * ({@link #RECOVERY_PAUSE_TICKS}); resting (crouching without using an item)
 * restores it much faster. Creative players have a full, never-spent pool.
 *
 * The pool lives on the player's persisted NBT, so it survives death and
 * relogin; it is completely independent of Iron's Spells' mana (Iron's spells
 * keep using their own pool when the mod is installed). The server is
 * authoritative and syncs the values to the owner's client for the HUD.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class FrierenMana {
    /** Capacity of a fresh pool. */
    public static final double BASE_MAX = 150.0D;
    /** Normal recovery, mana per second. */
    public static final double REGEN_PER_SECOND = 1.5D;
    /** Recovery while resting (crouching, not using an item), mana per second. */
    public static final double REST_REGEN_PER_SECOND = 4.0D;
    /** Flight drains this much mana per second airborne. */
    public static final float FLIGHT_PER_SECOND = 8.0F;
    /** No recovery for this many ticks after spending mana. */
    public static final int RECOVERY_PAUSE_TICKS = 20;

    private static final double MAX_CAP = 100000.0D;
    private static final String KEY_MANA = "frieren:mana";
    private static final String KEY_MAX = "frieren:max_mana";
    private static final String KEY_SPENT_AT = "frieren:mana_spent_at";

    private static final Map<UUID, float[]> LAST_SENT = com.mak.frieren.spell.SpellState.track(new HashMap<>());
    private static final Map<UUID, Long> LAST_SYNC_TICK = com.mak.frieren.spell.SpellState.track(new HashMap<>());

    private FrierenMana() {}

    /** Capacity of this player's pool (grows with {@link #setMax}). */
    public static double max(Player player) {
        if (player == null) return BASE_MAX;
        double stored = persisted(player).getDouble(KEY_MAX);
        if (!(stored > 0.0D)) return BASE_MAX;
        return Math.min(stored, MAX_CAP);
    }

    /** Current mana; a creative player always has a full pool. */
    public static double current(Player player) {
        if (player == null) return 0.0D;
        double cap = max(player);
        if (player.isCreative()) return cap;
        CompoundTag persisted = persisted(player);
        if (!persisted.contains(KEY_MANA)) return cap;
        return clamp(persisted.getDouble(KEY_MANA), 0.0D, cap);
    }

    /** True when the player can pay {@code cost} right now (creative always can). */
    public static boolean has(Player player, double cost) {
        if (player == null) return false;
        if (player.isCreative() || cost <= 0.0D) return true;
        return current(player) + 1.0E-4D >= cost;
    }

    /**
     * Spends {@code cost} from the pool. Returns false (and changes nothing)
     * when the pool is too low. Spending pauses natural recovery for
     * {@link #RECOVERY_PAUSE_TICKS} ticks.
     */
    public static boolean spend(Player player, double cost) {
        if (player == null) return false;
        if (player.isCreative() || cost <= 0.0D) return true;
        double cur = current(player);
        if (cur + 1.0E-4D < cost) return false;
        write(player, Math.max(0.0D, cur - cost));
        CompoundTag persisted = persisted(player);
        persisted.putLong(KEY_SPENT_AT, gameTime(player));
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        sync(player);
        return true;
    }

    /** Sets current mana (clamped to the pool); used by commands and tests. */
    public static void set(Player player, double value) {
        if (player == null) return;
        write(player, clamp(value, 0.0D, max(player)));
        sync(player);
    }

    /** Adds (or subtracts) mana, clamped to the pool. */
    public static void add(Player player, double delta) {
        if (player == null) return;
        set(player, current(player) + delta);
    }

    /** Fills the pool to its capacity. */
    public static void fill(Player player) {
        if (player == null) return;
        write(player, max(player));
        sync(player);
    }

    /** Changes the pool capacity; current mana is clamped to the new capacity. */
    public static void setMax(Player player, double value) {
        if (player == null) return;
        CompoundTag persisted = persisted(player);
        double cap = clamp(value, 1.0D, MAX_CAP);
        persisted.putDouble(KEY_MAX, cap);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        write(player, clamp(current(player), 0.0D, cap));
        sync(player);
    }

    /** Recovery rate for this player right now, mana per second. */
    public static double regenRate(Player player) {
        if (player == null) return 0.0D;
        return player.isShiftKeyDown() && !player.isUsingItem() ? REST_REGEN_PER_SECOND : REGEN_PER_SECOND;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    /** Server tick: natural recovery and HUD sync for every online player. */
    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tick(player, now);
        }
    }

    /** One player's recovery and sync step; public so tests can drive it directly. */
    public static void tick(ServerPlayer player, long now) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (player.isCreative()) {
            if (current(player) < max(player)) write(player, max(player));
        } else {
            double cur = current(player), cap = max(player);
            CompoundTag data = persisted(player);
            // Game time can legitimately be 0 on a fresh world, so "never spent" is "no key", not 0.
            boolean recovering = !data.contains(KEY_SPENT_AT)
                    || now - data.getLong(KEY_SPENT_AT) >= RECOVERY_PAUSE_TICKS;
            if (recovering && cur < cap) {
                write(player, Math.min(cap, cur + regenRate(player) / 20.0D));
            }
        }
        UUID id = player.getUUID();
        float curF = (float) current(player), maxF = (float) max(player);
        float[] last = LAST_SENT.get(id);
        Long lastTick = LAST_SYNC_TICK.get(id);
        boolean first = last == null || lastTick == null;
        boolean changed = !first && (Math.abs(last[0] - curF) > 0.05F || Math.abs(last[1] - maxF) > 0.01F);
        boolean bigChange = !first && Math.abs(last[0] - curF) >= 1.0F;
        if (first || (changed && (bigChange || now - lastTick >= 10L))) {
            LAST_SYNC_TICK.put(id, now);
            LAST_SENT.put(id, new float[]{curF, maxF});
            send(player, curF, maxF);
        }
    }

    /** A lightweight view with Iron's-like getMana()/setMana() so call sites stay simple. */
    public static Handle handle(Player player) {
        return new Handle(player);
    }

    public static final class Handle {
        private final Player player;

        Handle(Player player) {
            this.player = player;
        }

        public float getMana() {
            return (float) current(player);
        }

        public void setMana(float mana) {
            set(player, mana);
        }
    }

    private static void write(Player player, double value) {
        CompoundTag persisted = persisted(player);
        persisted.putDouble(KEY_MANA, value);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void sync(Player player) {
        if (!(player instanceof ServerPlayer server)) return;
        float curF = (float) current(server), maxF = (float) max(server);
        UUID id = server.getUUID();
        LAST_SENT.put(id, new float[]{curF, maxF});
        LAST_SYNC_TICK.put(id, gameTime(server));
        send(server, curF, maxF);
    }

    private static void send(ServerPlayer player, float cur, float max) {
        if (player.isFakePlayer()) return;
        PacketDistributor.sendToPlayer(player, new ManaSyncPayload(cur, max));
    }

    private static long gameTime(Player player) {
        return player.level() == null ? 0L : player.level().getGameTime();
    }

    private static CompoundTag persisted(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
