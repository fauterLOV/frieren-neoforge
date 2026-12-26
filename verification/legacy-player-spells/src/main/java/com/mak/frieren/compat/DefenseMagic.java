package com.mak.frieren.compat;

import com.mak.frieren.item.Defense;
import com.mak.frieren.network.DefenseFxPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The companion's server-owned instance of Frieren's defensive spell. */
public final class DefenseMagic {
    private static final class Ward {
        final int level;
        final long born;
        final int duration;
        final float maxCapacity;
        float capacity;

        Ward(int level, long born) {
            this.level = Defense.clampLevel(level);
            this.born = born;
            this.duration = Defense.durationTicks(this.level);
            this.maxCapacity = Defense.capacity(this.level);
            this.capacity = maxCapacity;
        }
    }

    private static final Map<UUID, Ward> ACTIVE = com.mak.frieren.spell.SpellState.track(new HashMap<>());

    private DefenseMagic() {}

    /** Raises the same own hex barrier and sends the same client FX payload as the player spell. */
    public static boolean raise(LivingEntity caster, int level) {
        if (!(caster.level() instanceof ServerLevel world) || !caster.isAlive()) return false;
        Ward previous = ACTIVE.get(caster.getUUID());
        if (previous != null) return active(caster);

        Ward ward = new Ward(level, world.getGameTime());
        ACTIVE.put(caster.getUUID(), ward);
        Vec3 center = Defense.center(caster);
        world.playSound(null, center.x, center.y, center.z, SoundEvents.EVOKER_CAST_SPELL,
                SoundSource.PLAYERS, 0.45F, 1.6F);
        world.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.6F, 1.25F);
        send(world, caster, ward, DefenseFxPayload.FLAG_START, null);
        return true;
    }

    public static boolean active(Entity caster) {
        if (caster == null || caster.isRemoved() || !(caster instanceof LivingEntity living)) return false;
        Ward ward = ACTIVE.get(caster.getUUID());
        if (ward == null) return false;
        if (!living.isAlive() || living.level().isClientSide()
                || living.level().getGameTime() - ward.born >= ward.duration) {
            finish(living, ward, DefenseFxPayload.FLAG_EXPIRED);
            return false;
        }
        return true;
    }

    public static void dismiss(LivingEntity caster) {
        Ward ward = ACTIVE.get(caster.getUUID());
        if (ward != null) finish(caster, ward, DefenseFxPayload.FLAG_EXPIRED);
    }

    /**
     * Fully absorbs ordinary hits while capacity remains. An overpowering hit
     * shatters the ward and lands in full, matching the own barrier's overflow
     * policy without creating an invisible proxy entity.
     */
    public static boolean intercept(LivingEntity caster, float amount) {
        if (!active(caster) || !(amount > 0.0F) || !Float.isFinite(amount)) return false;
        Ward ward = ACTIVE.get(caster.getUUID());
        if (amount > ward.capacity) {
            ward.capacity = 0.0F;
            finish(caster, ward, DefenseFxPayload.FLAG_SHATTERED);
            return false;
        }
        ward.capacity -= amount;
        if (ward.capacity <= 0.001F) {
            finish(caster, ward, DefenseFxPayload.FLAG_SHATTERED);
        } else if (caster.level() instanceof ServerLevel world) {
            Vec3 hit = caster.getBoundingBox().getCenter();
            send(world, caster, ward, DefenseFxPayload.FLAG_HIT, hit);
            world.playSound(null, hit.x, hit.y, hit.z, SoundEvents.AMETHYST_BLOCK_HIT,
                    SoundSource.PLAYERS, 0.7F, 1.35F);
        }
        return true;
    }

    private static void finish(LivingEntity caster, Ward ward, int flag) {
        if (!ACTIVE.remove(caster.getUUID(), ward)) return;
        if (!(caster.level() instanceof ServerLevel world)) return;
        Vec3 center = Defense.center(caster);
        send(world, caster, ward, flag, center);
        if (flag == DefenseFxPayload.FLAG_SHATTERED) {
            world.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_CLUSTER_BREAK,
                    SoundSource.PLAYERS, 0.9F, 1.1F);
            world.playSound(null, center.x, center.y, center.z, SoundEvents.GLASS_BREAK,
                    SoundSource.PLAYERS, 0.55F, 1.5F);
        } else {
            world.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.35F, 0.8F);
        }
    }

    private static void send(ServerLevel world, LivingEntity caster, Ward ward, int flag, Vec3 hit) {
        Vec3 center = Defense.center(caster);
        float ratio = ward.maxCapacity <= 0.0F ? 0.0F : Math.max(0.0F, ward.capacity / ward.maxCapacity);
        PacketDistributor.sendToPlayersNear(world, null, center.x, center.y, center.z, Defense.FX_RADIUS,
                new DefenseFxPayload(caster.getId(), flag, center.x, center.y, center.z,
                        (float) Defense.radius(ward.level), ratio, ward.duration, ward.level,
                        hit == null ? Double.NaN : hit.x, hit == null ? Double.NaN : hit.y,
                        hit == null ? Double.NaN : hit.z, Defense.Form.SPHERE.ordinal(),
                        (1 << Defense.PLATES) - 1, -1, 1.0F));
    }
}
