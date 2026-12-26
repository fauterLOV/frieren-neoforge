package dev.xelking.frieren;

import com.mojang.authlib.GameProfile;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.core.Holder.Reference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.casting.SpellCast.Action;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.internals.target.SpellTarget.SearchResult;

@PrefixGameTestTemplate(false)
public final class Verification {
   static final String FLOOR = "test_floor";

   static void register(IEventBus bus) {
      bus.addListener((net.neoforged.neoforge.event.RegisterGameTestsEvent ev) -> ev.register(Verification.class));
   }

   private static ItemStack staff() {
      return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("frieren", "staff")));
   }

   static ServerPlayer player(GameTestHelper h) {
      FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "MageTest"));
      Vec3 pos = h.absoluteVec(new Vec3(5.5, 2.01, 3.5));
      p.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
      p.setItemInHand(InteractionHand.MAIN_HAND, staff());
      SpellContainerSource.update(p);
      return p;
   }

   static void release(ServerPlayer p, String id) {
      Reference<Spell> entry = (Reference<Spell>)SpellRegistry.from(p.level()).getHolder(Frieren.id(id)).orElseThrow();
      SpellContainerSource.setDirtyServerSide(p);
      SpellContainerSource.update(p);
      SpellExecution.performSpell(p.level(), p, entry, SearchResult.empty(), Action.RELEASE, 1.0F);
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void catalogue(GameTestHelper h) {
      Registry<Spell> registry = SpellRegistry.from(h.getLevel());
      h.assertTrue(Catalog.ALL.size() == 149, "Catalogue size");

      for (Catalog.Entry s : Catalog.ALL) {
         Spell spell = (Spell)registry.get(s.key());
         h.assertTrue(spell != null && spell.school != null && spell.active != null, "Missing or incomplete spell " + s.key());
         h.assertTrue(spell.active.cast.duration == s.cast() && spell.cost.cooldown.duration == s.cooldown(), "Wrong cost " + s.id());
      }

      List<Item> staves = BuiltInRegistries.ITEM.stream().filter(Frieren.Staff.class::isInstance).toList();
      h.assertTrue(staves.equals(List.of(staff().getItem())), "Expected only frieren:staff");
      SpellContainer container = SpellContainerHelper.containerFromItemStack(staff());
      h.assertTrue(container != null && container.spell_ids().equals(Catalog.START.stream().map(id -> Frieren.id(id).toString()).toList()), "Starter spells missing");
      ServerPlayer p = player(h);
      for (Catalog.Entry entry : Catalog.ALL) {
         State.known(p).putBoolean(entry.id(), true);
         h.assertTrue(State.select(p, entry.index(), 0) && Catalog.read(p.getMainHandItem()).getFirst().equals(entry.id()), "Unable to equip " + entry.id());
         var active = SpellContainerSource.activeSpellsOf(p);
         h.assertTrue(active.size() == 6 && active.stream().anyMatch(spell -> Casting.entry(spell) == entry), "Incomplete engine loadout for " + entry.id());
      }

      h.succeed();
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void study(GameTestHelper h) {
      ServerPlayer p = player(h);
      Catalog.Entry e = Catalog.BY_ID.get("diagoldze");
      h.assertTrue(!State.select(p, e.index(), 0), "Locked spell was equipped");
      p.addItem(Frieren.BOOK.toStack());
      p.giveExperienceLevels(11);
      h.assertTrue(State.select(p, e.index(), -1) && p.experienceLevel == 11 - e.price(), "Study did not consume correct levels");
      h.assertTrue(!State.select(p, e.index(), -1) && p.experienceLevel == 11 - e.price(), "Duplicate charged twice");
      h.assertTrue(State.select(p, e.index(), 3) && State.select(p, e.index(), 0), "Slot change failed");
      List<String> list = Catalog.read(p.getMainHandItem());
      h.assertTrue(new HashSet<>(list).size() == 6 && list.getFirst().equals(e.id()) && list.get(3).equals("zoltraak"), "Slots not swapped");
      h.succeed();
   }

   @GameTest(template = "test_floor", templateNamespace = "frieren_magic")
   public static void staffLoadout(GameTestHelper helper) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer mage = player(helper);
      mage.giveExperienceLevels(15);
      var source = mage.createCommandSourceStack().withSuppressedOutput();
      var commands = source.getServer().getCommands().getDispatcher();
      String prefix = "frieren staff loadout ";
      mage.getMainHandItem().set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Test staff"));
      ItemStack original = mage.getMainHandItem().copy();
      for (String invalid : List.of("B03 C01 B02 G01 H01 C09", "B03 B03 B02 G01 H01 B07", "C01 B03 B02 G01 H01",
         "B03 C01 B02 G01 H01 XX", "C01 B03 B02 G01 H01 B07 B07")) {
         helper.assertTrue(commands.execute(prefix + invalid, source) == 0, "Accepted invalid or locked loadout: " + invalid);
         helper.assertTrue(ItemStack.matches(original, mage.getMainHandItem()), "Rejected input changed staff");
      }
      helper.assertTrue(!State.knows(mage, Catalog.BY_ID.get("nephtear")), "Loadout bypassed study");
      State.importLearned(mage, List.of("nephtear"));
      var learned = State.known(mage).copy();
      String valid = prefix + "c09 B03 B02 G01 H01 C01";
      helper.assertTrue(commands.execute(valid, source) == 6, "Unable to apply a learned loadout");
      helper.assertTrue(Catalog.read(mage.getMainHandItem()).equals(List.of("nephtear", "barrier", "flight", "heal", "meadow", "zoltraak")), "Wrong slot order");
      helper.assertTrue(mage.experienceLevel == 15 && State.known(mage).equals(learned), "Loadout changed progression");
      helper.assertTrue(mage.getMainHandItem().getHoverName().getString().equals("Test staff"), "Staff metadata lost");
      var active = SpellContainerSource.activeSpellsOf(mage);
      helper.assertTrue(active.size() == 6 && active.stream().anyMatch(spell -> Casting.entry(spell) == Catalog.BY_ID.get("nephtear")), "Engine did not refresh");
      mage.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
      helper.assertTrue(commands.execute(valid, source) == 0 && mage.getMainHandItem().is(Items.STICK), "Non-staff modified");
      helper.succeed();
   }

   @GameTest(template = "test_floor", templateNamespace = "frieren_magic")
   public static void companionAlly(GameTestHelper helper) {
      ServerPlayer owner = player(helper);
      var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("frieren", "frieren"));
      var companion = (LivingEntity) type.create(helper.getLevel());
      var saved = companion.saveWithoutId(new net.minecraft.nbt.CompoundTag());
      saved.putUUID("Owner", owner.getUUID());
      companion.load(saved);
      companion.setPos(owner.position().add(2, 0, 0));
      helper.getLevel().addFreshEntity(companion);
      try {
         helper.assertTrue(Cast.friend(owner, companion) && !Cast.canHit(owner, companion), "Companion not protected from own mage");
         helper.assertTrue(new Cast(owner, Catalog.BY_ID.get("heal")).party(8).contains(companion), "Companion not included in party");
      } finally {
         companion.discard();
      }
      helper.succeed();
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void engineCosts(GameTestHelper h) {
      ServerPlayer p = player(h);
      h.assertTrue(SpellContainerSource.activeSpellsOf(p).size() == 6, "Engine does not see all six starter spells");
      int full = State.max(p);
      release(p, "heal");
      h.assertTrue(State.mana(p) == full, "Failed heal spent mana");
      p.setHealth(7.0F);
      release(p, "heal");
      h.assertTrue(p.getHealth() >= 15.0F && State.mana(p) == full - 17, "Real release failed " + State.mana(p) + " / " + p.getHealth());
      release(p, "heal");
      h.assertTrue(State.mana(p) == full - 17, "Cooldown ignored");
      State.mana(p, 3);
      release(p, "barrier");
      h.assertTrue(State.shield(p) == 0 && State.mana(p) == 3, "Overdraft");
      h.succeed();
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void tangibleMagic(GameTestHelper h) {
      ServerPlayer p = player(h);
      p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BOWL));
      h.assertTrue(Casting.deliver(new Cast(p, Catalog.BY_ID.get("tea"))) && p.getOffhandItem().is((Item)Frieren.TEA.get()), "No tea");
      h.assertTrue(!Casting.deliver(new Cast(p, Catalog.BY_ID.get("tea"))), "A single bowl was used twice");
      h.setBlock(new BlockPos(5, 1, 4), Blocks.GRASS_BLOCK);
      p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.CORNFLOWER));
      p.setXRot(70.0F);
      release(p, "meadow");
      h.assertBlockPresent(Blocks.CORNFLOWER, new BlockPos(5, 2, 4));
      h.succeed();
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void projectile(GameTestHelper h) {
      ServerPlayer p = player(h);
      Husk enemy = (Husk)h.spawnWithNoFreeWill(EntityType.HUSK, 5, 2, 9);
      p.setXRot(5.0F);
      release(p, "zoltraak");
      h.assertTrue(State.mana(p) == State.max(p) - 8, "Native launch did not cost 8 mana");
      h.runAfterDelay(8L, () -> {
         h.assertTrue(enemy.getHealth() < enemy.getMaxHealth(), "Zoltraak missed or did not deal damage");
         h.succeed();
      });
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void barrier(GameTestHelper h) {
      ServerPlayer p = player(h);
      Husk enemy = (Husk)h.spawnWithNoFreeWill(EntityType.HUSK, 5, 2, 6);
      release(p, "barrier");
      h.assertTrue(State.shield(p) == 3, "No cells on release");
      LivingIncomingDamageEvent front = impact(p, enemy);
      h.assertTrue(State.shield(p) == 2 && front.isCanceled(), "Front not blocked");
      p.setYRot(180.0F);
      LivingIncomingDamageEvent back = impact(p, enemy);
      h.assertTrue(State.shield(p) == 2 && !back.isCanceled(), "Back also blocked");
      h.succeed();
   }

   static LivingIncomingDamageEvent impact(ServerPlayer p, LivingEntity enemy) {
      DamageContainer hit = new DamageContainer(p.damageSources().mobAttack(enemy), 6.0F);
      return (LivingIncomingDamageEvent)NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(p, hit));
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void gaze(GameTestHelper h) {
      ServerPlayer p = player(h);
      Husk mob = (Husk)h.spawnWithNoFreeWill(EntityType.HUSK, 5, 2, 9);
      p.setXRot(6.0F);
      h.assertTrue(Control.sight(p, mob), "Full body is visible");
      h.setBlock(new BlockPos(5, 2, 8), Blocks.STONE);
      h.assertTrue(!Control.sight(p, mob), "Concealed feet should break the lock");
      p.setYRot(90.0F);
      h.assertTrue(!Control.sight(p, mob), "Turned away");
      h.succeed();
   }

   @GameTest(
      template = "test_floor",
      templateNamespace = "frieren_magic"
   )
   public static void reversal(GameTestHelper h) {
      ServerPlayer p = player(h);
      Husk mob = (Husk)h.spawnWithNoFreeWill(EntityType.HUSK, 5, 2, 7);
      p.setXRot(7.0F);
      h.assertTrue(Casting.deliver(new Cast(p, Catalog.BY_ID.get("diagoldze"))) && State.has(mob, "gold"), "Gold curse did not apply");
      Casting.deliver(new Cast(p, Catalog.BY_ID.get("dispel")));
      h.assertTrue(State.has(mob, "gold"), "Generic dispel defeated Diagoldze");
      Casting.deliver(new Cast(p, Catalog.BY_ID.get("gold_reversal")));
      h.assertTrue(!State.has(mob, "gold") && State.has(p, "ward"), "Reversal failed");
      h.succeed();
   }

   @GameTest(template = "test_floor", templateNamespace = "frieren_magic")
   public static void folios(GameTestHelper h) {
      ServerPlayer p = player(h);
      var params = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, p.position()).create(LootContextParamSets.CHEST);
      for (String group : List.of("archives", "ashes", "expeditions", "fortress", "homes", "sages", "temples", "training")) {
         var key = ResourceKey.create(Registries.LOOT_TABLE, Frieren.id("folios/" + group));
         var loot = h.getLevel().getServer().reloadableRegistries().getLootTable(key).getRandomItems(params);
         h.assertTrue(loot.size() == 1 && loot.getFirst().is(Frieren.FOLIO.get()) && Folio.entry(loot.getFirst()) != null, "Invalid page in " + group);
      }
      var spell = Catalog.BY_ID.get("diagoldze");
      var stack = Folio.of(spell);
      stack.setCount(2);
      p.setItemInHand(InteractionHand.OFF_HAND, stack);
      stack.use(h.getLevel(), p, InteractionHand.OFF_HAND);
      h.assertTrue(!State.knows(p, spell) && stack.getCount() == 2, "Study without a book");
      p.addItem(Frieren.BOOK.toStack());
      stack.use(h.getLevel(), p, InteractionHand.OFF_HAND);
      h.assertTrue(State.knows(p, spell) && stack.getCount() == 1 && p.experienceLevel == 0, "Free study failed");
      stack.use(h.getLevel(), p, InteractionHand.OFF_HAND);
      h.assertTrue(stack.getCount() == 1, "Duplicate page lost");
      h.succeed();
   }

   @GameTest(template = "test_floor", templateNamespace = "frieren_magic")
   public static void caveMimic(GameTestHelper h) {
      ServerPlayer p = player(h);
      Mimic mimic = h.spawnWithNoFreeWill(Mimic.TYPE.get(), 5, 2, 6);
      h.assertTrue(!mimic.open() && mimic.getMaxHealth() == 26, "Unexpected cave mimic state");
      mimic.mobInteract(p, InteractionHand.MAIN_HAND);
      h.assertTrue(!mimic.open(), "Staff use should still allow inspection");
      mimic.mobInteract(p, InteractionHand.OFF_HAND);
      h.assertTrue(mimic.open(), "Empty hand did not reveal the mimic");
      h.succeed();
   }
}
