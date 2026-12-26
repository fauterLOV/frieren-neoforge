package dev.xelking.frieren;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class Cast {
   final ServerPlayer p;
   final ServerLevel w;
   final Catalog.Entry s;
   final String id;
   final ItemStack off;
   final Vec3 eye;
   final Vec3 dir;
   final Vec3 end;
   final Vec3 at;
   final BlockHitResult block;
   final LivingEntity target;
   final double scale;
   private final double visualScale;

   Cast(ServerPlayer p, Catalog.Entry s) {
      this(p, s, 1);
   }

   Cast(ServerPlayer p, Catalog.Entry s, int tier) {
      this.p = p;
      this.s = s;
      this.w = p.serverLevel();
      this.id = s.id();
      this.off = p.getOffhandItem();
      this.eye = p.getEyePosition();
      this.dir = p.getLookAngle();
      Vec3 stop = this.eye.add(this.dir.scale((double)Math.max(1, s.reach())));
      this.block = this.w.clip(new ClipContext(this.eye, stop, Block.OUTLINE, this.id.equals("freeze") ? Fluid.SOURCE_ONLY : Fluid.NONE, p));
      this.end = this.block.getLocation();
      EntityHitResult hit = ProjectileUtil.getEntityHitResult(
         this.w,
         p,
         this.eye,
         this.end,
         new AABB(this.eye, this.end).inflate(1.2),
         e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand),
         0.21F
      );
      this.target = hit == null ? null : (LivingEntity)hit.getEntity();
      this.at = this.target == null ? this.end : center(this.target);
      this.scale = State.strength(p, s);
      this.visualScale = SpellScale.factor(s, tier, this.scale, State.cost(p, s));
   }

   static Vec3 center(Entity e) {
      return e.getBoundingBox().getCenter();
   }

   static AABB box(Vec3 a, double r) {
      return new AABB(a, a).inflate(r);
   }

   static boolean friend(ServerPlayer p, LivingEntity e) {
      return e == p
         || p.isAlliedTo(e)
         || e.isAlliedTo(p)
         || e instanceof TamableAnimal t && t.isOwnedBy(p)
         || e.getPersistentData().contains("frieren_magic") && State.data(e).hasUUID("owner") && State.data(e).getUUID("owner").equals(p.getUUID());
   }

   static boolean canHit(ServerPlayer p, LivingEntity e) {
      if (e == null || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand || friend(p, e)) {
         return false;
      } else if (e instanceof Player other) {
         return !other.isCreative() && p.getServer().isPvpAllowed() && p.canHarmPlayer(other);
      } else {
         if (e instanceof TamableAnimal t && t.isTame()) {
            return false;
         }

         return true;
      }
   }

   static boolean hostile(ServerPlayer p, LivingEntity e) {
      return canHit(p, e) && (e instanceof Enemy || e instanceof Mob mob && mob.getTarget() == p || e instanceof Player && p.getLastHurtByMob() == e);
   }

   static boolean minor(LivingEntity e) {
      return !(e instanceof Player) && e.getMaxHealth() < 160.0F && e.getType() != EntityType.ENDER_DRAGON && e.getType() != EntityType.WITHER;
   }

   static List<LivingEntity> near(ServerLevel w, Vec3 pos, double r, Predicate<LivingEntity> predicate) {
      return w.getEntitiesOfClass(LivingEntity.class, box(pos, r), e -> e.isAlive() && !e.isSpectator() && e.distanceToSqr(pos) <= r * r && predicate.test(e))
         .stream()
         .sorted(Comparator.comparingDouble(e -> e.distanceToSqr(pos)))
         .limit(48L)
         .toList();
   }

   List<LivingEntity> foes(Vec3 pos, double r) {
      return near(this.w, pos, r, e -> hostile(this.p, e) || e == this.target && canHit(this.p, e));
   }

   List<LivingEntity> party(double r) {
      ArrayList<LivingEntity> result = new ArrayList<>(
         near(this.w, this.p.position(), r, e -> friend(this.p, e) || e instanceof Player && e.getTeam() == null && this.p.getTeam() == null)
      );
      if (!result.contains(this.p)) {
         result.addFirst(this.p);
      }

      return result;
   }

   LivingEntity ally() {
      return (LivingEntity)(this.target == null || !(this.target instanceof Player) && this.target instanceof Enemy && !friend(this.p, this.target)
         ? this.p
         : this.target);
   }

   boolean enemy() {
      return canHit(this.p, this.target);
   }

   boolean miss() {
      return State.fail(this.p, "aim");
   }

   boolean solid() {
      return this.block.getType() == Type.BLOCK;
   }

   BlockPos pos() {
      return this.block.getBlockPos();
   }

   BlockState state() {
      return this.w.getBlockState(this.pos());
   }

   Vec3 ground() {
      return !this.solid() && this.target == null ? this.eye.add(this.dir.scale((double)Math.min(7, this.s.reach()))) : this.at;
   }

   static boolean visible(ServerLevel w, Entity e, Vec3 from, Vec3 to) {
      return w.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, e)).getType() == Type.MISS;
   }

   static boolean free(LivingEntity e, Vec3 pos) {
      Level world = e.level();
      BlockPos b = BlockPos.containing(pos);
      return world.hasChunkAt(b)
         && world.isInWorldBounds(b)
         && world.getWorldBorder().isWithinBounds(b)
         && world.noCollision(e, e.getBoundingBox().move(pos.subtract(e.position())))
         && !world.getBlockState(b).is(Blocks.LAVA);
   }

   static boolean move(LivingEntity e, Vec3 pos) {
      if (free(e, pos) && !e.isPassenger()) {
         e.teleportTo(pos.x, pos.y, pos.z);
         e.fallDistance = 0.0F;
         return true;
      } else {
         return false;
      }
   }

   static void push(LivingEntity e, Vec3 v) {
      e.setDeltaMovement(v);
      e.hasImpulse = true;
      e.hurtMarked = true;
   }

   static void buff(LivingEntity e, Holder<MobEffect> effect, int ticks, int amp) {
      e.addEffect(new MobEffectInstance(effect, ticks, amp, false, false, true));
   }

   static void bind(LivingEntity e, String key, int ticks) {
      if (!minor(e)) {
         ticks = Math.min(ticks, 60);
      }

      if (State.data(e).getLong(key) < State.now(e) + (long)ticks) {
         State.set(e, key, ticks);
      }

      if (e instanceof Mob m) {
         m.setTarget(null);
         m.getNavigation().stop();
      }

      Systems.updateRestraint(e);
   }

   static void unbind(LivingEntity e) {
      State.end(e, "root", "wire", "sorganeil", "seal", "stun", "bird");
      Systems.updateRestraint(e);
      e.setTicksFrozen(0);
   }

   static boolean hit(ServerPlayer p, LivingEntity e, float amount) {
      return canHit(p, e) && p.level() == e.level() ? e.hurt(p.damageSources().indirectMagic(p, p), amount) : false;
   }

   boolean damage(LivingEntity e, double amount) {
      return hit(this.p, e, (float)(amount * this.scale));
   }

   void beam(LivingEntity e, int color, double size) {
      this.fx("beam", this.eye.add(this.dir.scale(0.8)).add(0.0, -0.18, 0.0), center(e), color, size, 9);
   }

   double visualWidth(double width) {
      return width * visualScale;
   }

   void fx(String kind, Vec3 a, Vec3 b, int color, double r, int duration) {
      boolean fromStaff = switch (kind) {
         case "beam", "radiance", "ancient", "blood", "fire_jet" -> true;
         case "bolt", "thread", "stream", "petals" -> a.equals(eye);
         default -> false;
      };
      // Most packets use r for a real zone, entity dimension or count. Scale only decorative widths.
      double width = switch (kind) {
         case "beam", "radiance", "ancient", "blood", "bolt", "thread", "streak", "frost", "fire_jet" -> visualWidth(r);
         default -> r;
      };
      Network.fx(this.w, kind, a, b, color, width, duration, fromStaff ? p.getId() : -1);
   }

   void ring(Vec3 a, int color, double r) {
      this.fx("ring", a, a, color, r, 17);
   }

   void aura(Entity e, String kind, int color, double r, int duration) {
      Network.fx(this.w, kind, e.position(), center(e), color, r, duration, e.getId());
   }

   void motes(ParticleOptions particle, Vec3 at, int count, double radius) {
      this.w.sendParticles(particle, at.x, at.y, at.z, count, radius, radius * 0.6, radius, 0.035);
   }

   boolean edit(BlockPos pos) {
      return this.p.mayBuild()
         && this.w.hasChunkAt(pos)
         && this.w.isInWorldBounds(pos)
         && this.w.mayInteract(this.p, pos)
         && this.w.getWorldBorder().isWithinBounds(pos)
         && !this.w.getBlockState(pos).hasBlockEntity();
   }

   boolean useOne(ItemLike item) {
      if (!this.off.is(item.asItem())) {
         return State.fail(this.p, "offhand", item.asItem().getDescription());
      } else {
         if (!this.p.isCreative()) {
            this.off.shrink(1);
         }

         return true;
      }
   }

   boolean convert(ItemLike raw, ItemStack product) {
      if (!this.useOne(raw)) {
         return false;
      } else {
         if (this.off.isEmpty()) {
            this.p.setItemInHand(InteractionHand.OFF_HAND, product);
         } else {
            State.give(this.p, product);
         }

         this.motes(ParticleTypes.CHERRY_LEAVES, this.p.getEyePosition(), 8, 0.34);
         return true;
      }
   }

   void mark(Entity e, int ticks, int color) {
      Network.mark(this.p, center(e), e.getName().getString(), ticks, color, e.getId());
   }

   void path(Vec3 pos, String label, int ticks, int color) {
      Network.mark(this.p, pos, label, ticks, color, -1);
      Network.personal(this.p, "path", this.p.position().add(0.0, 1.0, 0.0), pos, color, 0.1, ticks);
      State.tell(this.p, "location", label, State.xyz(pos), Math.round(pos.distanceTo(this.p.position())));
   }
}
