package com.mak.frieren.ai;

import com.mak.frieren.compat.Compat;
import com.mak.frieren.config.FrierenConfig;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.event.FrierenEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import javax.annotation.Nullable;

/**
 * Her judgement. Pure functions of the world around her, returning a {@link Intent}.
 * No side effects except the ones she deliberately narrates.
 */
public final class Mind {

    private Mind() {}

    public static Intent decide(FrierenEntity self) {
        if (self.isKneeling()) {
            return Intent.REST;
        }
        // A downed companion outranks every fight: the player is the one dying.
        Player downed = self.owner();
        if (downed != null && downed.isAlive()
                && (FrierenEvents.isDowned(downed.getUUID())
                    || downed.getPose() == net.minecraft.world.entity.Pose.SWIMMING)) {
            return Intent.PROTECT;
        }

        if (self.combatTarget() != null) {
            return Intent.COMBAT;
        }
        if (self.riteTargetPos() != null) {
            return Intent.RITE;
        }
        if (!self.isStaying() && FrierenConfig.mimics() && self.mimicReady() && findMimic(self) != null) {
            return Intent.MIMIC;
        }
        if (self.isStaying()) {
            return Intent.IDLE;
        }

        // Canon: she naps when she feels like it, and the world can wait.
        Player near = self.owner();
        if (self.level().isNight()
                && self.personality().sleepiness() > 55
                && near != null
                && self.distanceToSqr(near) < 144.0D
                && isPeacefulArea(self)) {
            return Intent.REST;
        }

        Player owner = self.owner();
        if (owner != null && owner.isAlive()) {
            double d = self.distanceToSqr(owner);
            if (d > 100.0D) {
                return Intent.PROTECT;
            }
            if (d > 20.0D) {
                return Intent.FOLLOW;
            }
        }
        return Intent.IDLE;
    }

    /**
     * Looks for something worth mourning: a mob that just died nearby,
     * or a place where a player fell.
     */
    public static BlockPos findSoulToGuide(FrierenEntity self) {
        if (self.level().isClientSide()) return null;
        double r = FrierenConfig.soulRadius();
        List<LivingEntity> bodies = self.level().getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(r, 8.0D, r),
                e -> !(e instanceof Player)
                        && !e.isAlive()
                        && e.deathTime > 0
                        // Hostile things get no rite. Demons least of all.
                        && !(e instanceof Enemy)
                        && !Compat.isDemon(e));

        for (LivingEntity body : bodies) {
            if (!self.rememberedSoul(body.getUUID())) {
                self.rememberSoul(body.getUUID());
                return body.blockPosition();
            }
        }
        return null;
    }

    /** True when something demonic just died close enough for her to notice. */
    public static boolean demonDiedNearby(FrierenEntity self) {
        return !self.level().getEntitiesOfClass(LivingEntity.class, self.getBoundingBox().inflate(16.0D),
                e -> !e.isAlive() && e.deathTime > 0 && Compat.isDemon(e)).isEmpty();
    }

    /**
     * Finds a mimic nearby. She is not suspicious of chests — she is drawn to
     * them, which is exactly the problem.
     */
    @Nullable
    public static Mob findMimic(FrierenEntity self) {
        if (self.level().isClientSide()) return null;
        List<Mob> candidates = self.level().getEntitiesOfClass(Mob.class,
                self.getBoundingBox().inflate(16.0D),
                m -> m.isAlive() && Compat.isMimic(m) && self.hasLineOfSight(m)
                        && (!(m instanceof com.mak.frieren.entity.CofferMimic c) || c.disguised()));

        Mob best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Mob m : candidates) {
            double d = self.distanceToSqr(m);
            if (d < bestDistance) {
                bestDistance = d;
                best = m;
            }
        }
        return best;
    }

    /** Decides whether she should be angry at something near her owner. */    public static LivingEntity pickTarget(FrierenEntity self) {
        Player owner = self.owner();
        if (owner == null) return null;

        List<Mob> candidates = self.level().getEntitiesOfClass(Mob.class,
                self.getBoundingBox().inflate(16.0D),
                m -> m.isAlive()
                        && (m instanceof Enemy || m instanceof Villager)
                        && !(m instanceof FrierenEntity));

        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Mob m : candidates) {
            boolean hostileToOwner = m.getTarget() == owner || m instanceof Enemy;
            if (!hostileToOwner) continue;
            double score = self.distanceToSqr(m) + (m.getTarget() == owner ? -64.0D : 0.0D);
            if (score < bestScore) {
                bestScore = score;
                best = m;
            }
        }
        return best;
    }

    /**
     * She keeps count of the dead. This is the ritual itself: particles,
     * a bell, and — if there is grass — a flower.
     */
    public static void performRite(FrierenEntity self, BlockPos pos) {
        performRite(self, pos, FrierenConfig.announce());
    }

    public static void performRite(FrierenEntity self, BlockPos pos, boolean announce) {
        if (!(self.level() instanceof ServerLevel level)) return;

        // No particles when a soul departs: the bell and the flower say enough.
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 0.8F, 1.4F);
        level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.NEUTRAL, 0.5F, 1.0F);

        self.personality().addSoul();

        if (FrierenConfig.markers()) {
            BlockPos ground = pos.below();
            BlockState below = level.getBlockState(ground);
            if (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT) || below.is(Blocks.PODZOL)) {
                BlockPos above = ground.above();
                if (level.getBlockState(above).isAir()) {
                    level.setBlockAndUpdate(above, Blocks.POPPY.defaultBlockState());
                }
            }
        }

        if (announce && self.owner() != null) {
            self.owner().displayClientMessage(
                    com.mak.frieren.util.FrierenLang.line("frieren.rite.done", self.personality().soulsGuided()), false);
        }
    }

    /** A small gift from a travelling mage, occasionally. */
    public static ItemStack travelGift(FrierenEntity self) {
        int roll = self.getRandom().nextInt(100);
        if (roll < 40) return new ItemStack(Items.BREAD, 2);
        if (roll < 70) return new ItemStack(Items.TORCH, 4);
        if (roll < 90) return new ItemStack(Items.GOLD_NUGGET, 1);
        return new ItemStack(Items.AMETHYST_SHARD, 1);
    }

    public static boolean isPeacefulArea(FrierenEntity self) {
        return self.level().getEntitiesOfClass(Monster.class, self.getBoundingBox().inflate(20.0D)).isEmpty();
    }

    public static boolean ownerIsHurt(Player owner) {
        return owner != null && owner.getHealth() < owner.getMaxHealth() * 0.35F;
    }

    public static boolean hasAnimalNearby(FrierenEntity self) {
        return !self.level().getEntitiesOfClass(Animal.class, self.getBoundingBox().inflate(6.0D)).isEmpty();
    }
}
