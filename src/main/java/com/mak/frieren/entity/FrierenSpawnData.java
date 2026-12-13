package com.mak.frieren.entity;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/**
 * Remembers that her companion has already been summoned.
 *
 * Entity scans only see loaded chunks. A Frieren standing in an unloaded chunk
 * used to look absent, so logging in or using the grimoire produced another one.
 * This flag survives unloads and restarts; the entity itself remains the source
 * of truth for which copy is the real one.
 */
public final class FrierenSpawnData extends SavedData {

    private UUID companion;
    private UUID owner;

    private FrierenSpawnData() {}

    public static FrierenSpawnData get(ServerLevel anywhere) {
        ServerLevel overworld = anywhere.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<FrierenSpawnData>(FrierenSpawnData::new, FrierenSpawnData::read, null),
                "frieren_companion");
    }

    private static FrierenSpawnData read(CompoundTag tag, HolderLookup.Provider registries) {
        FrierenSpawnData data = new FrierenSpawnData();
        if (tag.hasUUID("Companion")) data.companion = tag.getUUID("Companion");
        if (tag.hasUUID("Owner")) data.owner = tag.getUUID("Owner");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (companion != null) tag.putUUID("Companion", companion);
        if (owner != null) tag.putUUID("Owner", owner);
        return tag;
    }

    public boolean hasCompanion() {
        return companion != null;
    }

    public UUID companion() {
        return companion;
    }

    public UUID owner() {
        return owner;
    }

    public void remember(UUID companionId, UUID ownerId) {
        this.companion = companionId;
        this.owner = ownerId;
        setDirty();
    }

    public void clear() {
        this.companion = null;
        this.owner = null;
        setDirty();
    }
}
