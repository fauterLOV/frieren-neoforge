package com.mak.frieren.event;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.config.FrierenConfig;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.entity.FrierenSpawner;
import com.mak.frieren.item.StaffFlightSpell;
import com.mak.frieren.item.StaffTeleportSpell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Locale;

/**
 * The one death she takes personally — and the reason she is already waiting
 * when you first open your eyes in a new world.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class FrierenEvents {

    /** Players who are down: uuid -> {ticksLeft, contactTicks}. */
    private static final java.util.Map<java.util.UUID, int[]> DOWNED = new java.util.HashMap<>();
    /** Set for one tick when a downed player is finally allowed to die. */
    private static final java.util.Set<java.util.UUID> ALLOW_DEATH = new java.util.HashSet<>();

    private static final int DOWNED_TICKS = 600;
    private static final int REVIVE_CONTACT = 60;

    /** True while this player is in the downed state. */
    public static boolean isDowned(java.util.UUID id) {
        return id != null && DOWNED.containsKey(id);
    }

    private FrierenEvents() {}

    @SubscribeEvent
    public static void onServerStarting(net.neoforged.neoforge.event.server.ServerStartingEvent event) {
        com.mak.frieren.config.StaffSpellConfig.load();
    }

    /** One companion per world, placed beside whoever arrives first. */
    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        // A rejoin used to be able to slip a second copy past the old AABB check.
        FrierenSpawner.dedupe(player.serverLevel());
        StaffTeleportSpell.remind(player);

        if (!FrierenConfig.spawnOnWorldStart()) return;

        FrierenEntity spawned = FrierenSpawner.spawnBeside(player);
        if (spawned != null) {
            FrierenSpawner.announceArrival(spawned);
        }
    }

    /**
     * A safety net: one copy of her, checked every ten seconds. A world that
     * already has duplicates gets cleaned up without needing a relog.
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            StaffFlightSpell.tick(player);
            StaffTeleportSpell.tick(player);
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            com.mak.frieren.compat.Compat.tickProxies(level);
        }
        // Every hostile nearby should notice her even if it has no target yet.
        if (event.getServer().getTickCount() % 10 == 0) {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                for (FrierenEntity frieren : level.getEntitiesOfClass(FrierenEntity.class,
                        net.minecraft.world.phys.AABB.INFINITE, e -> e.isAlive())) {
                    for (Mob mob : level.getEntitiesOfClass(Mob.class,
                            frieren.getBoundingBox().inflate(16.0D),
                            e -> e.isAlive() && e instanceof Enemy && e != frieren)) {

                        LivingEntity target = mob.getTarget();
                        if (target == null || target instanceof Player) {
                            mob.setTarget(frieren);
                        }
                    }
                }
            }
        }

        if (event.getServer().getTickCount() % 200 != 0) return;

        ServerLevel overworld = event.getServer().overworld();
        if (overworld != null) {
            FrierenSpawner.dedupe(overworld);
        }

    }

    /**
     * Talking to her in chat, the way Player2NPC does it: address her by name and
     * she answers. "Фрирен, привет" — bubble, window and chat all at once.
     */
    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        String raw = event.getRawText().strip();
        if (raw.isEmpty()) return;

        String lower = raw.toLowerCase(Locale.ROOT);
        boolean addressed = lower.startsWith("фрирен") || lower.startsWith("friren")
                || lower.startsWith("frieren") || lower.startsWith("@фрирен")
                || lower.startsWith("фр,");

        FrierenEntity frieren = nearby(player);
        if (frieren == null) return;

        if (addressed) {
            frieren.hearCommand(player, raw, true);
            return;
        }

        // Not meant for her, but she is standing right there and has opinions.
        // Very short lines ("ок", "++") are not worth a model call.
        if (raw.length() > 6 && player.getRandom().nextInt(5) == 0) {
            frieren.hearOverheard(player, raw);
        }
    }

    private static FrierenEntity nearby(ServerPlayer player) {
        return player.serverLevel()
                .getEntitiesOfClass(FrierenEntity.class, player.getBoundingBox().inflate(48.0D))
                .stream()
                .filter(f -> player.getUUID().equals(f.ownerUuid()))
                .findFirst()
                .orElse(null);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StaffFlightSpell.stop(player);
            StaffTeleportSpell.cancel(player);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer player) {
            StaffFlightSpell.stop(player);
            StaffTeleportSpell.cancel(player);
        }
    }

    /** After a respawn she is either beside you or in the wrong world entirely. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        StaffFlightSpell.stop(player);
        StaffTeleportSpell.remind(player);

        FrierenEntity frieren = nearby(player);
        if (frieren == null) {
            // Different dimension or out of range: find her anywhere and move her over.
            frieren = findAnywhere(player);
        }
        if (frieren == null) return;

        if (frieren.level() != player.level() || frieren.distanceToSqr(player) > 4096.0D) {
            frieren.interruptSleep();
            frieren.landIfFlying();
            frieren.teleportTo(player.serverLevel(),
                    player.getX() + 1.5D, player.getY(), player.getZ() + 1.5D,
                    java.util.Set.of(), player.getYRot(), 0.0F);
        }
    }

    private static FrierenEntity findAnywhere(ServerPlayer player) {
        for (ServerLevel level : player.getServer().getAllLevels()) {
            for (net.minecraft.world.entity.Entity entity : level.getAllEntities()) {
                if (entity instanceof FrierenEntity frieren
                        && player.getUUID().equals(frieren.ownerUuid())) {
                    return frieren;
                }
            }
        }
        return null;
    }

    /**
     * Instead of the death screen, the player goes down: prone, helpless, and with
     * half a minute for her to reach them. She has to actually get there — the
     * timer keeps running if she is stuck on the other side of a wall.
     */
    @SubscribeEvent
    public static void onDowned(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (ALLOW_DEATH.remove(player.getUUID())) return;
        if (DOWNED.containsKey(player.getUUID())) return;

        FrierenEntity frieren = nearby(player);
        if (frieren == null) frieren = findAnywhere(player);
        if (frieren == null) return;

        event.setCanceled(true);

        // Wrong world means she could never arrive in time: bring her over.
        frieren.interruptSleep();
        if (frieren.level() != player.level()) {
            frieren.landIfFlying();
            frieren.teleportTo(player.serverLevel(),
                    player.getX() + 1.0D, player.getY(), player.getZ() + 1.0D,
                    java.util.Set.of(), player.getYRot(), 0.0F);
        }

        // If the death handler ran first, it already started a funeral. Undo it.
        frieren.cancelRite();

        player.setHealth(1.0F);
        player.setPose(net.minecraft.world.entity.Pose.SWIMMING);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, DOWNED_TICKS + 40, 6, false, false));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.WEAKNESS, DOWNED_TICKS + 40, 4, false, false));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN, DOWNED_TICKS + 40, 4, false, false));

        DOWNED.put(player.getUUID(), new int[]{DOWNED_TICKS, 0});

        player.displayClientMessage(Component.literal("Ты падаешь. Она рядом — продержись.")
                .withStyle(net.minecraft.ChatFormatting.RED), false);
        frieren.sayKeyToChat(player, "frieren.line.downed");
    }

    /** Vanilla hands mob aggro to the player; nearby hostiles pick her instead. */
    @SubscribeEvent
    public static void onTargetChange(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Enemy)) return;

        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (!(next instanceof Player)) return;

        LivingEntity mob = event.getEntity();
        FrierenEntity best = null;
        double bestDistance = 256.0D;

        for (FrierenEntity frieren : mob.level().getEntitiesOfClass(FrierenEntity.class,
                mob.getBoundingBox().inflate(16.0D),
                e -> e.isAlive() && e != mob)) {
            double d = mob.distanceToSqr(frieren);
            if (d < bestDistance) {
                bestDistance = d;
                best = frieren;
            }
        }

        if (best != null) event.setNewAboutToBeSetTarget(best);
    }

    @SubscribeEvent
    public static void onDownedDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && DOWNED.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDownedTick(ServerTickEvent.Post event) {
        if (DOWNED.isEmpty()) return;

        java.util.Iterator<java.util.Map.Entry<java.util.UUID, int[]>> it = DOWNED.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<java.util.UUID, int[]> entry = it.next();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());

            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }

            int[] state = entry.getValue();
            state[0]--;

            // Vanilla recomputes the pose every tick; keep forcing it back down.
            if (player.getPose() != net.minecraft.world.entity.Pose.SWIMMING) {
                player.setPose(net.minecraft.world.entity.Pose.SWIMMING);
            }

            FrierenEntity frieren = nearby(player);
            boolean contact = frieren != null && frieren.distanceToSqr(player) < 20.0D;

            if (contact) {
                state[1]++;
            } else {
                state[1] = Math.max(0, state[1] - 2);
            }

            if (state[1] >= REVIVE_CONTACT) {
                player.setPose(net.minecraft.world.entity.Pose.STANDING);
                player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * 0.5F));
                player.removeEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
                player.removeEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
                player.removeEffect(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN);

                player.displayClientMessage(Component.literal("Фрирен поднимает тебя.")
                        .withStyle(net.minecraft.ChatFormatting.GOLD), false);
                if (frieren != null) frieren.sayKeyToChat(player, "frieren.line.revive");

                it.remove();
                continue;
            }

            if (state[0] <= 0) {
                player.setPose(net.minecraft.world.entity.Pose.STANDING);

                // Must leave the downed set first: while it holds the uuid, every
                // hit is cancelled and the player could never actually die.
                it.remove();
                ALLOW_DEATH.add(player.getUUID());
                player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        DOWNED.clear();
        ALLOW_DEATH.clear();
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        // Cancelled by the downed state, or already lying there: no rite, no grief.
        if (event.isCanceled() || DOWNED.containsKey(player.getUUID())) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        for (FrierenEntity frieren : level.getEntitiesOfClass(FrierenEntity.class,
                player.getBoundingBox().inflate(64.0D))) {
            if (player.getUUID().equals(frieren.ownerUuid())) {
                frieren.onOwnerDied(player);
            }
        }
    }
}
