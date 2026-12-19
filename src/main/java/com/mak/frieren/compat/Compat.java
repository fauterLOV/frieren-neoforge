package com.mak.frieren.compat;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.fml.ModList;

/**
 * The mod adds only Frieren. Everything she interacts with belongs to other
 * mods, and every one of those hooks has to survive that mod being absent.
 */
public final class Compat {

    /** Mods may put their mimics in this tag; the id check below is the fallback. */
    public static final TagKey<EntityType<?>> MIMICS =
            TagKey.create(Registries.ENTITY_TYPE,
                    ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "mimics"));

    private static Boolean ironSpells;

    private Compat() {}

    /** True when Iron's Spells 'n Spellbooks is installed. Safe to call anywhere. */
    public static boolean ironSpellsLoaded() {
        if (ironSpells == null) {
            ironSpells = ModList.get().isLoaded("irons_spellbooks");
        }
        return ironSpells;
    }

    /** True when the Frieren spell addon is installed. */
    public static boolean zoltraakAddonLoaded() {
        return ModList.get().isLoaded("frierenvoid");
    }

    /** True when the id resolves to a registered spell (Iron's or an addon's). */
    public static boolean hasSpell(String id) {
        if (!ironSpellsLoaded() || id == null || id.isBlank()) return false;
        try {
            return IronSpellsCompat.hasSpell(id);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Adds the Frieren addon's spells to our creative tab as scrolls. Does nothing
     * when Iron's Spells is absent — the tab then shows only our own items.
     */
    public static void addSpellScrolls(net.minecraft.world.item.CreativeModeTab.Output output) {
        if (!ironSpellsLoaded() || !zoltraakAddonLoaded()) return;
        try {
            IronSpellsCompat.addSpellScrolls(output, "frierenvoid");
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not add the addon's spell scrolls to the tab", t);
        }
    }

    /**
     * Casts a staff template. Everything about cost and cooldown stays in Iron's
     * hands; this mod only supplies the registry id and the staff stack.
     */
    public static String castFromStaff(net.minecraft.server.level.ServerPlayer player,
                                       net.minecraft.world.item.ItemStack stack,
                                       String id, int level, boolean triggerCooldown,
                                       String equipmentSlot) {
        if (!ironSpellsLoaded()) return "Iron's Spells не установлен";
        try {
            return IronSpellsCompat.castFromStaff(player, stack, id, level, triggerCooldown, equipmentSlot);
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not cast staff spell {}", id, t);
            return "ошибка каста: " + t.getClass().getSimpleName();
        }
    }

    public static float flightRate(net.minecraft.server.level.ServerPlayer player) {
        if (!ironSpellsLoaded()) return 0;
        try {
            return IronSpellsCompat.flightRate(player);
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not read the flight mana rate", t);
            return 0;
        }
    }

    public static boolean spendFlowerMana(net.minecraft.server.level.ServerPlayer player, float cost) {
        return flightMana(player,cost,false) && debitMana(player,cost,true,true);
    }

    private static boolean ironHooksRegistered;

    /** Registers Iron's-only listeners once, when Iron's Spells is installed. */
    public static void registerIronHooks() {
        if (ironHooksRegistered || !ironSpellsLoaded()) return;
        ironHooksRegistered = true;
        try {
            IronSpellHooks.register();
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not register Iron's spell hooks", t);
        }
    }

    /** Stops an Iron's cast in progress; a bound target cannot reach its mana. */
    public static void interruptCast(net.minecraft.world.entity.LivingEntity entity) {
        if (!ironSpellsLoaded()) return;
        try {
            IronSpellsCompat.interruptCast(entity);
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not interrupt a spell cast", t);
        }
    }

    public static boolean flightMana(net.minecraft.server.level.ServerPlayer player, float cost, boolean spend) {
        return debitMana(player,cost,spend,false);
    }

    private static boolean debitMana(net.minecraft.server.level.ServerPlayer player, float cost, boolean spend, boolean allowZero) {
        if (!ironSpellsLoaded()) return false;
        try {
            return IronSpellsCompat.debitMana(player, cost, spend, allowZero);
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not access flight mana", t);
            return false;
        }
    }

    /**
     * A mimic is anything a pack says is one, plus anything whose registry name
     * says so — that covers every mimic mod without hard-coding any of them.
     */
    public static boolean isMimic(Entity entity) {
        if (!(entity instanceof Mob)) return false;
        if (entity.getType().is(MIMICS)) return true;

        ResourceLocation id = EntityType.getKey(entity.getType());
        String path = id.getPath();
        return path.contains("mimic") || path.contains("mimicry") || path.contains("mimick");
    }

    /**
     * Demons. She has a very old, very personal reason to hate them, and every
     * mod names them differently — so this looks at the registry path.
     */
    public static boolean isDemon(Entity entity) {
        ResourceLocation id = EntityType.getKey(entity.getType());
        String path = id.getPath();
        return path.contains("demon") || path.contains("devil") || path.contains("fiend")
                || path.contains("imp_") || path.endsWith("_imp") || path.contains("hellspawn");
    }

    private static java.lang.reflect.Method zoltraakLaunch;

    /**
     * Fires the addon's own Zoltraak beam — its entity, its shader, its damage.
     *
     * The spell class routes through ZoltraakEntity.launch, and for a mob that call
     * is what actually produces the beam; going through onCast alone returns
     * happily while nothing is fired. Returns false when the addon is absent or
     * refuses to start, so the caller can fall back to its own beam.
     */
    public static boolean launchZoltraak(net.minecraft.server.level.ServerLevel level,
                                         net.minecraft.world.entity.LivingEntity caster,
                                         float damage) {
        if (!zoltraakAddonLoaded()) return false;

        try {
            if (zoltraakLaunch == null) {
                Class<?> entity = Class.forName("com.frierenvoid.ZoltraakEntity");
                zoltraakLaunch = entity.getMethod("launch",
                        net.minecraft.server.level.ServerLevel.class,
                        net.minecraft.world.entity.LivingEntity.class,
                        float.class, boolean.class);
            }
            // Last argument is the "black" variant: true paints the beam pitch black,
            // which is the demonic version. Hers is the white one.
            Object result = zoltraakLaunch.invoke(null, level, caster, damage, false);
            return result instanceof Boolean fired && fired;
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not fire the addon's Zoltraak: {}", t.toString());
            return false;
        }
    }

    /**
     * True when one of her beams is still alive. The addon refuses a second shot
     * in that case; without this check we would answer the refusal with our own
     * beam and hit the same target twice.
     */
    public static boolean hasActiveBeam(net.minecraft.world.entity.LivingEntity caster) {
        if (!zoltraakAddonLoaded()) return false;

        try {
            Class<?> type = Class.forName("com.frierenvoid.ZoltraakEntity");
            for (net.minecraft.world.entity.Entity candidate : caster.level().getEntitiesOfClass(
                    net.minecraft.world.entity.Entity.class, caster.getBoundingBox().inflate(48.0D))) {
                if (!type.isInstance(candidate) || candidate.isRemoved()) continue;

                java.lang.reflect.Field ownerField = type.getDeclaredField("owner");
                ownerField.setAccessible(true);
                Object owner = ownerField.get(candidate);
                if (owner instanceof java.util.UUID id && id.equals(caster.getUUID())) return true;
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    /** A rapid channel can start successfully before its first beam is spawned. */
    public static boolean hasActiveZoltraak(net.minecraft.world.entity.LivingEntity caster) {
        if (hasActiveBeam(caster)) return true;
        if (!zoltraakAddonLoaded() || !(caster instanceof net.minecraft.server.level.ServerPlayer player)) return false;
        try {
            return (Boolean) Class.forName("com.frierenvoid.RapidZoltraakChannel")
                    .getMethod("active", net.minecraft.server.level.ServerPlayer.class).invoke(null, player);
        } catch (ReflectiveOperationException absent) {
            return false;
        }
    }

    private static java.lang.reflect.Method muzzleMethod;

    /** Caster proxies that must outlive the shot's charge phase. */
    private static final java.util.Set<net.minecraft.world.entity.Entity> KEEP = new java.util.HashSet<>();
    private static final java.util.Map<net.minecraft.world.entity.Entity, Long> EXPIRE = new java.util.HashMap<>();

    /** Called from the server tick: drops proxies once their beam is done. */
    public static void tickProxies(net.minecraft.server.level.ServerLevel level) {
        if (KEEP.isEmpty()) return;

        long now = level.getGameTime();
        java.util.Iterator<net.minecraft.world.entity.Entity> it = KEEP.iterator();
        while (it.hasNext()) {
            net.minecraft.world.entity.Entity proxy = it.next();
            if (proxy.level() != level) continue;
            Long until = EXPIRE.get(proxy);
            if (proxy.isRemoved() || (until != null && now > until)) {
                proxy.discard();
                EXPIRE.remove(proxy);
                it.remove();
            }
        }
    }

    /**
     * Fires the addon beam so that it leaves the staff tip.
     *
     * The addon derives the beam's start from the caster while it charges
     * (ZoltraakEntity.visualOrigin -> castOrigin(caster)), so rewriting the shot's
     * NBT afterwards does nothing and, worse, breaks the render. Instead the shot
     * is cast by a throwaway armour stand placed where the staff ends: same spell,
     * same damage rules, and the origin is genuinely the tip.
     */
    public static boolean launchZoltraakFrom(net.minecraft.server.level.ServerLevel level,
                                             net.minecraft.world.entity.LivingEntity caster,
                                             float damage,
                                             net.minecraft.world.phys.Vec3 from) {
        if (!zoltraakAddonLoaded()) return false;

        net.minecraft.world.entity.decoration.ArmorStand proxy =
                net.minecraft.world.entity.EntityType.ARMOR_STAND.create(level);
        if (proxy == null) return launchZoltraak(level, caster, damage);

        proxy.moveTo(from.x, from.y, from.z, caster.getYRot(), caster.getXRot());

        // Slide the proxy until its own muzzle lands on the tip, using the addon's
        // own maths rather than guessing the eye offset.
        for (int i = 0; i < 3; i++) {
            net.minecraft.world.phys.Vec3 muzzle = muzzleOf(proxy);
            if (muzzle == null) break;
            proxy.moveTo(proxy.getX() + (from.x - muzzle.x),
                    proxy.getY() + (from.y - muzzle.y),
                    proxy.getZ() + (from.z - muzzle.z),
                    caster.getYRot(), caster.getXRot());
        }

        boolean fired = launchZoltraak(level, proxy, damage);

        // The renderer resolves the beam's start from its caster every frame while
        // the shot is charging. Discarding the proxy immediately leaves the client
        // with nothing to look up, and the beam never draws. Keep it briefly.
        if (fired) {
            KEEP.add(proxy);
            EXPIRE.put(proxy, level.getGameTime() + 60L);
        } else {
            proxy.discard();
        }
        return fired;
    }

    private static net.minecraft.world.phys.Vec3 muzzleOf(net.minecraft.world.entity.LivingEntity caster) {
        try {
            if (muzzleMethod == null) {
                Class<?> type = Class.forName("com.frierenvoid.ZoltraakEntity");
                muzzleMethod = type.getMethod("muzzle",
                        net.minecraft.world.entity.LivingEntity.class, float.class);
            }
            Object result = muzzleMethod.invoke(null, caster, 1.0F);
            return result instanceof net.minecraft.world.phys.Vec3 vec ? vec : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Finds her newest beam and re-anchors it to the staff tip. Idempotent. */
    public static void moveNewestBeam(net.minecraft.world.entity.LivingEntity caster,
                                      net.minecraft.world.phys.Vec3 from) {
        if (!zoltraakAddonLoaded()) return;

        try {
            Class<?> type = Class.forName("com.frierenvoid.ZoltraakEntity");

            net.minecraft.world.entity.Entity beam = null;
            for (net.minecraft.world.entity.Entity candidate : caster.level().getEntitiesOfClass(
                    net.minecraft.world.entity.Entity.class, caster.getBoundingBox().inflate(8.0D))) {
                if (!type.isInstance(candidate) || candidate.isRemoved()) continue;
                if (!ownedBy(type, candidate, caster)) continue;
                if (beam == null || candidate.getId() > beam.getId()) beam = candidate;
            }
            if (beam == null) return;

            java.lang.reflect.Field field = type.getDeclaredField("SHOT");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            net.minecraft.network.syncher.EntityDataAccessor<net.minecraft.nbt.CompoundTag> accessor =
                    (net.minecraft.network.syncher.EntityDataAccessor<net.minecraft.nbt.CompoundTag>) field.get(null);

            net.minecraft.nbt.CompoundTag tag = beam.getEntityData().get(accessor).copy();
            net.minecraft.nbt.CompoundTag origin = tag.getCompound("Origin");

            double dx = from.x - origin.getDouble("X");
            double dy = from.y - origin.getDouble("Y");
            double dz = from.z - origin.getDouble("Z");
            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) < 0.05D) return;

            net.minecraft.nbt.CompoundTag end = tag.getCompound("End");
            double ex = end.getDouble("X");
            double ey = end.getDouble("Y");
            double ez = end.getDouble("Z");

            tag.put("Origin", vec(from.x, from.y, from.z));
            tag.put("Start", vec(from.x, from.y, from.z));

            double vx = ex - from.x, vy = ey - from.y, vz = ez - from.z;
            double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (len > 0.001D) tag.put("Direction", vec(vx / len, vy / len, vz / len));

            beam.getEntityData().set(accessor, tag);
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not move the Zoltraak beam: {}", t.toString());
        }
    }

    private static boolean ownedBy(Class<?> type, net.minecraft.world.entity.Entity beam,
                                   net.minecraft.world.entity.LivingEntity caster) {
        try {
            java.lang.reflect.Field owner = type.getDeclaredField("owner");
            owner.setAccessible(true);
            return owner.get(beam) instanceof java.util.UUID id && id.equals(caster.getUUID());
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static net.minecraft.nbt.CompoundTag vec(double x, double y, double z) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putDouble("X", x);
        tag.putDouble("Y", y);
        tag.putDouble("Z", z);
        return tag;
    }

    /** Player slots are independent of the companion's choice of spell level. */
    public static boolean castCompanionSpell(com.mak.frieren.entity.FrierenEntity caster, String id,
                                              net.minecraft.world.entity.LivingEntity enemy, float incomingHit) {
        if (!ironSpellsLoaded() || !zoltraakAddonLoaded()) return false;
        try {
            return IronSpellsCompat.castCompanionSpell(caster, id, enemy, incomingHit);
        } catch (Throwable t) {
            FrierenMod.LOG.warn("Could not cast {} through Iron's Spells", id, t);
            return false;
        }
    }
}
