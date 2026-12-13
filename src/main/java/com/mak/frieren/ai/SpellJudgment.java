package com.mak.frieren.ai;

import com.mak.frieren.config.FrierenConfig;
import com.mak.frieren.entity.FrierenEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.common.Tags;

/** Re-evaluate at cast time, never mid-beam or while an existing ward is absorbing hits. */
public final class SpellJudgment {
    private SpellJudgment() {}

    public static boolean formidable(LivingEntity enemy) {
        return enemy.getType().is(Tags.EntityTypes.BOSSES)
                || enemy.getMaxHealth() >= FrierenConfig.strongEnemyHealth();
    }

    public static int choose(FrierenEntity mage, LivingEntity enemy, boolean ward, float hit,
                             int min, int max, float firstPower) {
        if (min == max) return min;
        var owner = mage.owner();
        boolean threatenedOwner = owner != null && owner.isAlive() && owner.level() == mage.level()
                && (enemy instanceof Mob mob && mob.getTarget() == owner || owner.distanceToSqr(enemy) <= 16);
        if (formidable(enemy) || hit >= FrierenConfig.strongHitDamage()
                || mage.getHealth() <= .30F * mage.getMaxHealth()
                || threatenedOwner && owner.getHealth() <= .5F * owner.getMaxHealth()) return max;

        // Only count other hostiles actually pressing the party, not bystanders.
        int others = mage.level().getEntitiesOfClass(Mob.class, mage.getBoundingBox().inflate(8),
                mob -> mob != enemy && mob instanceof Enemy && mob.isAlive() && !mage.isAlliedTo(mob)
                        && (mob.getTarget() == mage || owner != null && mob.getTarget() == owner)).size();
        if (others >= 2) return max;

        double pressure;
        if (ward) {
            // Before impact use the attack attribute; a surprise hit supplies its actual strength.
            var attack = enemy.getAttribute(Attributes.ATTACK_DAMAGE);
            double expected = hit > 0 ? hit : attack == null ? 0 : attack.getValue();
            pressure = Math.max(expected / FrierenConfig.strongHitDamage(),
                    enemy.getMaxHealth() / FrierenConfig.strongEnemyHealth());
        } else {
            // Save the stronger cast for a healthy or armoured opponent. A small
            // remaining health pool can be finished with the real level-I power.
            float remaining = enemy.getHealth() + enemy.getAbsorptionAmount();
            float basic = Math.max(1, firstPower);
            pressure = Math.max(0, (remaining - basic) / (basic * 1.5)) + enemy.getArmorValue() / 40.0;
            if (threatenedOwner) pressure = Math.max(.85, pressure);
        }
        if (others == 1) pressure = Math.max(.5, pressure + .35);
        return min + (int)Math.round(Math.clamp(pressure, 0, 1) * (max - min));
    }
}
