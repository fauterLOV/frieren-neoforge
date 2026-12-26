package dev.xelking.frieren;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Familiar extends PathfinderMob {
   private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, "frieren_magic");
   public static final DeferredHolder<EntityType<?>, EntityType<Familiar>> TYPE = TYPES.register(
      "echo",
      () -> Builder.of(Familiar::new, MobCategory.MISC).sized(0.62F, 1.83F).clientTrackingRange(10).updateInterval(2).noSave().noSummon().build("frieren_magic:echo")
   );
   private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(Familiar.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Integer> SOURCE = SynchedEntityData.defineId(Familiar.class, EntityDataSerializers.INT);

   public Familiar(EntityType<? extends Familiar> type, Level world) {
      super(type, world);
      this.setSilent(true);
   }

   static void register(IEventBus bus) {
      TYPES.register(bus);
      bus.addListener(
         (net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e) -> e.put(
               TYPE.get(),
               Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 14.0).add(Attributes.ATTACK_DAMAGE, 4.0).add(Attributes.MOVEMENT_SPEED, 0.27).build()
            )
      );
   }

   protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
      super.defineSynchedData(builder);
      builder.define(KIND, "double");
      builder.define(SOURCE, -1);
   }

   public String kind() {
      return (String)this.entityData.get(KIND);
   }

   public int source() {
      return (Integer)this.entityData.get(SOURCE);
   }

   void appearance(String kind, int entity) {
      this.entityData.set(KIND, kind);
      this.entityData.set(SOURCE, entity);
   }

   public void tick() {
      super.tick();
      if (!this.level().isClientSide && this.isAlive()) {
         Familiars.tick(this);
      }
   }

   public boolean removeWhenFarAway(double distance) {
      return false;
   }

   protected boolean shouldDropLoot() {
      return false;
   }
}
