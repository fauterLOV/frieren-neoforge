package com.mak.frieren.entity;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.util.FrierenLang;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Exactly one Frieren per world.
 *
 * There is no saved flag: her existence is the flag. If she is anywhere in any
 * dimension of this world, nobody spawns another one — not the login hook, not
 * the grimoire.
 */
public final class FrierenSpawner {

    private FrierenSpawner() {}

    /** True if a companion already exists in any dimension of this server. */
    public static boolean exists(ServerLevel anywhere) {
        if (count(anywhere) > 0) return true;
        return FrierenSpawnData.get(anywhere).hasCompanion();
    }

    /**
     * Counts her across every dimension.
     *
     * Deliberately walks the entity list instead of an AABB query: a world border
     * that has been shrunk, or an entity standing outside the loaded area, used to
     * slip through the old check and produce a second Frieren.
     */
    public static int count(ServerLevel anywhere) {
        int found = 0;
        for (ServerLevel level : anywhere.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof FrierenEntity) found++;
            }
        }
        return found;
    }

    /** Keeps the oldest one and discards the rest. Returns how many were removed. */
    public static int dedupe(ServerLevel anywhere) {
        List<FrierenEntity> all = new ArrayList<>();
        for (ServerLevel level : anywhere.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof FrierenEntity frieren) all.add(frieren);
            }
        }
        if (all.isEmpty()) return 0;

        FrierenSpawnData data = FrierenSpawnData.get(anywhere);
        all.sort(Comparator.comparingInt(Entity::getId));

        FrierenEntity keep = all.get(0);
        for (FrierenEntity candidate : all) {
            if (candidate.getUUID().equals(data.companion())) {
                keep = candidate;
                break;
            }
        }

        data.remember(keep.getUUID(),
                keep.ownerUuid() != null ? keep.ownerUuid() : data.owner());

        int removed = 0;
        for (FrierenEntity entity : all) {
            if (entity == keep) continue;
            entity.discard();
            removed++;
        }
        if (removed > 0) FrierenMod.LOG.info("Removed {} duplicate Frieren", removed);
        return removed;
    }

    /** Puts her next to the player who just arrived. Returns null if she already exists. */
    public static FrierenEntity spawnBeside(ServerPlayer player) {
        Vec3 spot = findSpot(player);
        return spawnAt(player.serverLevel(), player, spot, player.getYRot());
    }

    /** Spawns at an exact spot and records her permanently, so no hook can double-spawn her. */
    public static FrierenEntity spawnAt(ServerLevel level, net.minecraft.world.entity.player.Player player, Vec3 spot, float yaw) {
        if (exists(level)) return null;

        FrierenEntity frieren = FrierenEntities.FRIEREN.get().create(level);
        if (frieren == null) return null;

        frieren.moveTo(spot.x, spot.y, spot.z, yaw, 0.0F);
        frieren.setOwnerUuid(player == null ? null : player.getUUID());
        frieren.setCompanionName(player == null ? "traveler" : player.getGameProfile().getName());
        frieren.finalizeSpawn(level, level.getCurrentDifficultyAt(frieren.blockPosition()),
                MobSpawnType.MOB_SUMMONED, null);
        if (!level.addFreshEntity(frieren)) return null;

        FrierenSpawnData.get(level).remember(frieren.getUUID(), frieren.ownerUuid());
        FrierenMod.LOG.info("Frieren joined at {} (owner {})", frieren.blockPosition(), frieren.ownerUuid());
        return frieren;
    }

    /** A couple of blocks behind the player, on solid ground if possible. */
    private static Vec3 findSpot(ServerPlayer player) {
        Vec3 behind = player.position().subtract(player.getLookAngle().multiply(2.0D, 0.0D, 2.0D));
        Vec3 straight = player.position();
        return player.level().noCollision(player, player.getBoundingBox().move(behind.subtract(straight)))
                ? behind
                : straight;
    }

    /** The line she says when she simply turns up. */
    public static void announceArrival(FrierenEntity frieren) {
        if (frieren.owner() != null) {
            frieren.owner().displayClientMessage(FrierenLang.line("frieren.spawn.auto"), false);
        }
    }
}
