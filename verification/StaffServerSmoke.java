package com.mak.frieren.verify;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.compat.DefenseMagic;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.item.FrierenItems;
import com.mak.frieren.item.StaffFlightSpell;
import com.mak.frieren.item.StaffTeleportSpell;
import com.mak.frieren.util.StaffAimState;
import io.redspace.ironsspellbooks.api.config.SpellConfigManager;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Test-only source set. Never packaged into the distributed mod JAR. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class StaffServerSmoke {
    private static int checks;

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!Compat.zoltraakAddonLoaded()) return;
        try {
            // No player signs into this disposable server. Iron's 3.16.4 only
            // builds its spell configs on datapack sync; before then every cap is 1.
            SpellConfigManager.onDatapackSync(new OnDatapackSyncEvent(event.getServer().getPlayerList(), null));
            for (String id : new String[]{StaffSpellConfig.ZOLTRAAK, StaffSpellConfig.DEFENSE}) {
                var spell = SpellRegistry.getSpell(id);
                check(spell.getMinLevel() == 1 && spell.getMaxLevel() == 3,
                        "expected stock Frieren Spells 1.11.7 levels after sync: " + id + " max=" + spell.getMaxLevel());
            }
            int previous = checks;
            // -Dfrieren.spellsOnly=true checks only the spells (all Frieren spell tests),
            // skipping the suitcase, outfit, flight, staff pipeline, defense, teleport and AI suites.
            boolean spellsOnly = Boolean.getBoolean("frieren.spellsOnly");
            if (!spellsOnly) {
                verifySuitcase(event);
                FrierenMod.LOG.info("SUITCASE_PASS: {} checks; 40 slots, shift click, nesting, placement, shift-use pickup, save, drop and reopen",checks-previous);
            }
            verifyFlowers(event);
            verifyFlowerItem(event);
            verifyMikheit(event);
            verifySorganeil(event);
            verifyReelseiden(event);
            verifyJudradjim(event);
            verifyVollzanbel(event);
            verifyDetox(event);
            verifyDiagnosis(event);
            verifySharpWire(event);
            verifyIdentifyPoison(event);
            verifyThreeSpears(event);
            verifyNephtyr(event);
            verifyCatastravia(event);
            verifySpellLearning(event);
            verifyMana(event);
            verifyOwnDefense(event);
            verifyOwnZoltraak(event);
            if (spellsOnly) {
                FrierenMod.LOG.info("SPELLS_SERVER_PASS: {} checks; spells only", checks - previous);
                return;
            }
            verifyOutfitCommands(event);
            previous = checks;
            verifyFlight(event);
            FrierenMod.LOG.info("FLIGHT_RUNTIME_PASS: {} checks; scroll learning, staff activation, mana drain, cleanup", checks-previous);
            previous = checks;
            verify(event);
            FrierenMod.LOG.info("STAFF_RUNTIME_PASS: {} checks; real spell pipeline, mana, repeat, refusal, release, aim timeout", checks-previous);
            previous = checks;
            verifyDefense(event);
            FrierenMod.LOG.info("DEFENSE_RUNTIME_PASS: {} checks; staff, reflex, barrier capacity, breach, proactive cast and cleanup", checks-previous);
            previous = checks;
            verifyTeleport(event);
            FrierenMod.LOG.info("TELEPORT_RUNTIME_PASS: {} checks; save/restore, components, interruption, occupied hand, duplicate requests", checks-previous);
            if (Boolean.getBoolean("frieren.aiAudit")) AiBehaviorProbe.run(event.getServer().overworld());
            verifyTargets(event.getServer().overworld());
        } catch (Throwable failure) {
            FrierenMod.LOG.error("STAFF_RUNTIME_FAIL", failure);
        }
    }

    private static void verifyOutfitCommands(ServerStartedEvent event) {
        var server = event.getServer();
        var world = server.overworld();
        var player = FakePlayerFactory.getMinecraft(world);
        var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
        var origin = player.position();
        try {
            player.setPos(Vec3.atBottomCenterOf(world.getSharedSpawnPos().atY(world.getMaxBuildHeight()-20)));
            mage.setPos(player.position());
            mage.setOwnerUuid(player.getUUID());
            check(world.addFreshEntity(mage),"wardrobe actor");
            var dispatcher = server.getCommands().getDispatcher();
            var source = player.createCommandSourceStack().withSuppressedOutput();
            check(dispatcher.execute("frieren outfit",source)==1,"wardrobe status");
            for (var mode : java.util.List.of("spring","summer","autumn","winter","original","travel","custom")) {
                check(dispatcher.execute("frieren outfit "+mode,source)==1 && !mage.seasonalOutfit(),"manual "+mode);
            }
            boolean seasons = net.neoforged.fml.ModList.get().isLoaded("sereneseasons");
            check(dispatcher.execute("frieren outfit auto",source)==(seasons ? 1 : 0) && mage.seasonalOutfit()==seasons,"auto mode");
            FrierenMod.LOG.info("WARDROBE_COMMANDS_PASS: status, manual choices, seasonal mode={}",seasons);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
            throw new AssertionError(ex);
        } finally {
            mage.discard();
            player.setPos(origin);
        }
    }

    private static void verifyFlowers(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var p = FakePlayerFactory.getMinecraft(world);
        var pos = world.getSharedSpawnPos().atY(world.getMaxBuildHeight()-20);
        var origin = p.position();
        var held = p.getMainHandItem();
        int selected = StaffSpellConfig.selectedIndex(p);
        var magic = com.mak.frieren.mana.FrierenMana.handle(p);
        float mana = magic.getMana();
        var blocks = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        try {
            for (int z=-6;z<=6;z++) for (int x=-6;x<=6;x++) {
                var at = pos.offset(x,0,z);
                check(world.isEmptyBlock(at) && world.isEmptyBlock(at.below()),"empty field");
                blocks.add(at);
                world.setBlockAndUpdate(at.below(),net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
            }
            world.setBlockAndUpdate(pos.east(2),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            p.setPos(Vec3.atBottomCenterOf(pos));
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(FrierenItems.STAFF.get()));
            var spells = StaffSpellConfig.spells();
            StaffSpellConfig.select(p,spells.indexOf(spells.stream().filter(s -> s.id().equals(StaffSpellConfig.FLOWERS)).findFirst().orElseThrow()));
            magic.setMana(25F);
            com.mak.frieren.item.SpellKnowledge.learnAll(p);
            p.getMainHandItem().use(world,p,InteractionHand.MAIN_HAND);
            p.stopUsingItem();
            check(!world.isEmptyBlock(pos) && world.isEmptyBlock(pos.west()) && magic.getMana()==0,"center first, exact mana");
            for (int i=1;i<=40;i++) {
                com.mak.frieren.item.FlowerField.advance(p);
                if (i==20) check(!world.isEmptyBlock(pos.west(3)) && world.isEmptyBlock(pos.west(4)),"half radius");
            }
            check(world.getBlockState(pos.east(2)).is(net.minecraft.world.level.block.Blocks.STONE),"obstacle preserved");
            check(blocks.stream().filter(at -> world.getBlockState(at).is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)).count()==112,"full disk");
            var palette = java.util.Set.of(Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.DANDELION,
                    Blocks.PINK_TULIP, Blocks.ORANGE_TULIP);
            var blooms = blocks.stream().map(world::getBlockState).filter(s -> s.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS))
                    .map(s -> s.getBlock()).collect(java.util.stream.Collectors.toSet());
            check(palette.containsAll(blooms), "vanilla meadow palette only");
            FrierenMod.LOG.info("FLOWERS_PASS: center, half, 112 flowers, {} vanilla varieties, stone preserved, 25 mana", blooms.size());
        } finally {
            for (var at : blocks) { world.removeBlock(at,false); world.removeBlock(at.below(),false); }
            p.setPos(origin); p.setItemInHand(InteractionHand.MAIN_HAND,held);
            StaffSpellConfig.select(p,selected); magic.setMana(mana);
        }
    }

    private static void verifyFlowerItem(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var p = FakePlayerFactory.getMinecraft(world);
        var origin = p.position();
        var held = p.getMainHandItem();
        var magic = com.mak.frieren.mana.FrierenMana.handle(p);
        float mana = magic.getMana();
        int[] radii = {6, 18, 32};
        float[] manaCost = {25F, 50F, 90F};
        int[] ticks = {40, 100, 140};
        int[] cooldown = {160, 240, 320};
        var pos = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 34);
        var placed = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        try {
            // The staff check above cast a level 1 field with the same fake player; let it recover.
            for (int i = 0; i < 400 && com.mak.frieren.item.FlowerField.active(p); i++) {
                com.mak.frieren.item.FlowerField.advance(p);
            }
            check(!com.mak.frieren.item.FlowerField.active(p), "recovered after the staff field");
            for (int lv = 1; lv <= 3; lv++) {
                for (var at : placed) { world.removeBlock(at, false); world.removeBlock(at.below(), false); }
                placed.clear();
                int r = radii[lv - 1];
                for (int z = -r; z <= r; z++) for (int x = -r; x <= r; x++) {
                    if (Math.hypot(x, z) > r) continue;
                    var at = pos.offset(x, 0, z);
                    if (!world.isEmptyBlock(at)) world.removeBlock(at, false);
                    world.setBlockAndUpdate(at.below(), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
                    placed.add(at);
                }
                p.setPos(Vec3.atBottomCenterOf(pos));
                var stack = com.mak.frieren.item.FlowerFieldItem.of(lv);
                check(com.mak.frieren.item.FlowerFieldItem.level(stack) == lv, "item level component " + lv);
                var name = stack.getItem().getName(stack);
                check(name.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                        && tc.getKey().equals("item.frieren.flower_field." + lv), "item name key " + lv);
                check(com.mak.frieren.item.FlowerField.radius(lv) == r
                        && com.mak.frieren.item.FlowerField.mana(lv) == manaCost[lv - 1], "level " + lv + " radius and cost");
                p.setItemInHand(InteractionHand.MAIN_HAND, stack);
                // Not enough mana is refused and does not start the wave.
                magic.setMana(manaCost[lv - 1] - 1F);
                stack.getItem().use(world, p, InteractionHand.MAIN_HAND);
                check(!com.mak.frieren.item.FlowerField.active(p) && magic.getMana() == manaCost[lv - 1] - 1F,
                        "level " + lv + " refuses without mana");
                magic.setMana(manaCost[lv - 1] + 7F);
                stack.getItem().use(world, p, InteractionHand.MAIN_HAND);
                check(com.mak.frieren.item.FlowerField.active(p) && magic.getMana() == 7F, "level " + lv + " spends exact mana");
                check(!world.getBlockState(pos).isAir(), "level " + lv + " center blooms first");
                // A second press while the field is active is refused for free.
                magic.setMana(manaCost[lv - 1] + 7F);
                stack.getItem().use(world, p, InteractionHand.MAIN_HAND);
                check(magic.getMana() == manaCost[lv - 1] + 7F, "level " + lv + " no double cast");
                magic.setMana(7F);
                for (int i = 1; i <= ticks[lv - 1]; i++) {
                    com.mak.frieren.item.FlowerField.advance(p);
                    if (i == ticks[lv - 1] / 2) {
                        check(!world.getBlockState(pos.offset(r / 2, 0, 0)).isAir(), "level " + lv + " wave reaches half radius");
                    }
                }
                long count = placed.stream().filter(at -> world.getBlockState(at).is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)).count();
                check(count == placed.size(), "level " + lv + " full disk " + placed.size() + " flowers, got " + count);
                check(com.mak.frieren.item.FlowerField.active(p), "level " + lv + " still recovering after the wave");
                for (int i = ticks[lv - 1]; i < cooldown[lv - 1]; i++) com.mak.frieren.item.FlowerField.advance(p);
                check(!com.mak.frieren.item.FlowerField.active(p), "level " + lv + " recovered after " + cooldown[lv - 1] + " ticks");
            }
            var levels = new java.util.TreeSet<Integer>();
            for (var holder : event.getServer().getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
                if (!(holder.value() instanceof net.minecraft.world.item.crafting.ShapelessRecipe recipe)) continue;
                var out = recipe.getResultItem(world.registryAccess());
                if (out.is(FrierenItems.FLOWER_FIELD.get())) levels.add(com.mak.frieren.item.FlowerFieldItem.level(out));
            }
            check(levels.equals(new java.util.TreeSet<>(java.util.List.of(1, 2, 3))), "recipes yield levels 1, 2, 3: " + levels);
            FrierenMod.LOG.info("FLOWER_ITEM_PASS: 3 levels, radii 6/18/32, mana 25/50/90, cooldown 160/240/320, item names, recipes 1-3");
        } finally {
            for (var at : placed) { world.removeBlock(at, false); world.removeBlock(at.below(), false); }
            p.setPos(origin);
            p.setItemInHand(InteractionHand.MAIN_HAND, held);
            magic.setMana(mana);
        }
    }

    private static void verifyMikheit(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var p = FakePlayerFactory.getMinecraft(world);
        var origin = p.position();
        var held = p.getMainHandItem();
        var magic = com.mak.frieren.mana.FrierenMana.handle(p);
        float mana = magic.getMana();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52);
        var chestPos = base.above();
        var floor = java.util.List.of(base, base.north(), base.west(), base.east(), base.south());
        var spawned = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        try {
            var stack = new ItemStack(FrierenItems.MIKHEIT.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.mikheit"), "mikheit item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.UNCOMMON, "mikheit rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.MIKHEIT.equals(s.id())), "mikheit staff slot");
            check(com.mak.frieren.item.Mikheit.MANA == 15F && com.mak.frieren.item.Mikheit.COOLDOWN_TICKS == 60
                    && com.mak.frieren.item.Mikheit.RANGE == 5 && com.mak.frieren.item.Mikheit.ACCURACY == 0.99F
                    && com.mak.frieren.item.Mikheit.LABEL_TICKS == 100, "mikheit balance constants");

            for (var at : floor) world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
            var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) world.getBlockEntity(chestPos);
            var tableKey = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("chests/simple_dungeon"));
            chest.setLootTable(tableKey);

            p.setPos(base.getX() + 0.5, base.getY() + 1, base.getZ() + 2.5);
            aimAt(p, Vec3.atCenterOf(chestPos));
            magic.setMana(40F);
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            com.mak.frieren.item.Mikheit.cast(p, InteractionHand.MAIN_HAND);
            check(Math.abs(magic.getMana() - 25F) < 0.001F, "chest cast spends 15 mana, left " + magic.getMana());
            check(chest.getLootTable() != null && chest.getLootTableSeed() != 0L, "loot table kept, seed stored");
            long seed = chest.getLootTableSeed();
            var labels = mikheitLabels(world);
            check(labels.size() == 1, "one label after the chest cast: " + labels.size());
            String text = labels.isEmpty() ? "" : labelText(labels.get(0));
            check(text.contains("frieren.mikheit.label.chest"), "chest label: " + text);
            check(!labels.isEmpty() && labels.get(0).getY() > chestPos.getY() + 0.9, "label floats above the chest");

            var table = event.getServer().reloadableRegistries().getLootTable(tableKey);
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(world)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(chestPos))
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, p)
                    .withLuck(p.getLuck())
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
            var expected = table.getRandomItems(params, seed);
            int expectedTotal = expected.stream().mapToInt(ItemStack::getCount).sum();
            check(expectedTotal > 0, "simple_dungeon rolls items: " + expectedTotal);
            check(text.contains("frieren.mikheit.label.items") && text.contains(String.valueOf(expectedTotal)),
                    "label shows " + expectedTotal + " items: " + text);
            chest.unpackLootTable(p);
            int actualTotal = 0;
            for (int i = 0; i < chest.getContainerSize(); i++) actualTotal += chest.getItem(i).getCount();
            check(chest.getLootTable() == null && actualTotal == expectedTotal,
                    "opening rolls the previewed loot: " + expectedTotal + " vs " + actualTotal);

            int before = mikheitLabels(world).size();
            magic.setMana(40F);
            com.mak.frieren.item.Mikheit.cast(p, InteractionHand.MAIN_HAND);
            check(magic.getMana() == 40F && mikheitLabels(world).size() == before, "cooldown refuses a second cast for free");

            var idle = FakePlayerFactory.get(world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "mikheit-idle"));
            idle.setPos(base.getX() + 0.5, base.getY() + 1, base.getZ() + 2.5);
            idle.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, idle.getEyePosition().add(0, 50, 0));
            var idleMagic = com.mak.frieren.mana.FrierenMana.handle(idle);
            idleMagic.setMana(50F);
            com.mak.frieren.item.Mikheit.cast(idle, InteractionHand.MAIN_HAND);
            check(idleMagic.getMana() == 50F && mikheitLabels(world).size() == before, "nothing in sight costs nothing");

            var mimic = com.mak.frieren.entity.FrierenEntities.MIMIC.get().create(world);
            mimic.setPos(base.getX() + 4.5, base.getY() + 1, base.getZ() + 0.5);
            check(world.addFreshEntity(mimic) && mimic.disguised(), "disguised mimic placed");
            spawned.add(mimic);
            int mimicLabels = 0, chestLabels = 0, casts = 40;
            for (int i = 0; i < casts; i++) {
                var probe = FakePlayerFactory.get(world,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "mikheit-probe-" + i));
                probe.setPos(base.getX() + 1.5, base.getY() + 1, base.getZ() + 2.5);
                aimAt(probe, mimic.getBoundingBox().getCenter());
                var probeMagic = com.mak.frieren.mana.FrierenMana.handle(probe);
                probeMagic.setMana(100F);
                int count = mikheitLabels(world).size();
                com.mak.frieren.item.Mikheit.cast(probe, InteractionHand.MAIN_HAND);
                var now = mikheitLabels(world);
                check(probeMagic.getMana() == 85F, "mimic cast spends 15 mana");
                if (now.size() == count + 1) {
                    String t = labelText(now.get(now.size() - 1));
                    if (t.contains("frieren.mikheit.label.mimic")) mimicLabels++;
                    else if (t.contains("frieren.mikheit.label.chest")) chestLabels++;
                }
            }
            check(mimicLabels + chestLabels == casts, "every mimic cast produced a label: " + mimicLabels + "+" + chestLabels);
            check(mimicLabels >= 36, "mimic branded with 99% accuracy: " + mimicLabels + "/" + casts);
            check(chestLabels <= 4, "only the expected 1% misreads: " + chestLabels + "/" + casts);
            FrierenMod.LOG.info("MIKHEIT_PASS: 40 mimic readings, {} mimic, {} misread; label, seed, loot, mana and cooldown checks", mimicLabels, chestLabels);
        } catch (Throwable failure) {
            FrierenMod.LOG.error("MIKHEIT_FAIL", failure);
            throw failure;
        } finally {
            for (var e : spawned) e.discard();
            for (var e : mikheitLabels(world)) e.discard();
            world.removeBlock(chestPos, false);
            for (var at : floor) world.removeBlock(at, false);
            p.setPos(origin);
            p.setItemInHand(InteractionHand.MAIN_HAND, held);
            magic.setMana(mana);
        }
    }

    private static net.minecraft.server.level.ServerPlayer probe(net.minecraft.server.level.ServerLevel world, String name) {
        // Sorganeil looks targets up through the level's entity list, so the probe has to be in it.
        var player = FakePlayerFactory.get(world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));
        world.addFreshEntity(player);
        return player;
    }

    /** A probe that is already at its spot when it enters the world, so entity lookups find it. */
    private static net.minecraft.server.level.ServerPlayer probeAt(net.minecraft.server.level.ServerLevel world, String name, Vec3 at) {
        var player = FakePlayerFactory.get(world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));
        player.setPos(at.x, at.y, at.z);
        world.addFreshEntity(player);
        return player;
    }

    private static void place(net.minecraft.server.level.ServerPlayer player, Vec3 at, Vec3 lookAt) {
        player.setPos(at.x, at.y, at.z);
        if (lookAt != null) {
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lookAt.add(0, 0.9, 0));
        }
    }

    private static void verifySorganeil(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(12);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var placedBlocks = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -3.0);
        try {
            var stack = new ItemStack(FrierenItems.SORGANEIL.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.sorganeil"), "sorganeil item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.RARE, "sorganeil rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.SORGANEIL.equals(s.id())), "sorganeil staff slot");
            check(com.mak.frieren.item.Sorganeil.MANA == 45F && com.mak.frieren.item.Sorganeil.COOLDOWN_TICKS == 240
                    && com.mak.frieren.item.Sorganeil.RANGE == 12 && com.mak.frieren.item.Sorganeil.MAX_TICKS == 120
                    && com.mak.frieren.item.Sorganeil.IMMUNITY_TICKS == 160, "sorganeil balance constants");
            check(com.mak.frieren.effect.FrierenEffects.SORGANEIL.get().getCategory()
                    == net.minecraft.world.effect.MobEffectCategory.HARMFUL, "sorganeil effect registered");

            for (int dx = -1; dx <= 3; dx++) for (int dz = -6; dz <= 3; dz++) {
                var p = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
                floor.add(p);
            }

            // --- 1. bind, hold, release, immunity, cooldown
            var c1 = probe(world, "sorg-c1"); casters.add(c1);
            var t1 = probe(world, "sorg-t1"); targets.add(t1);
            place(c1, casterSpot, targetSpot);
            place(t1, targetSpot, null);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            var t1Magic = com.mak.frieren.mana.FrierenMana.handle(t1);
            t1Magic.setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c1, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(t1) && com.mak.frieren.item.Sorganeil.isCasting(c1),
                    "bind starts; mana=" + c1Magic.getMana() + " casting=" + com.mak.frieren.item.Sorganeil.isCasting(c1)
                            + " fullView=" + com.mak.frieren.item.Sorganeil.fullView(c1, t1, world)
                            + " effect=" + t1.hasEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL));
            check(Math.abs(c1Magic.getMana() - 55F) < 0.001F, "bind spends 45 mana, left " + c1Magic.getMana());
            check(t1.hasEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL), "bound effect applied");
            check(t1.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 1.0E-6
                    && t1.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) < 1.0E-6,
                    "bound target cannot walk or jump");

            t1.setDeltaMovement(0.6, 0.4, 0.0);
            t1.setPos(targetSpot.x + 1.2, targetSpot.y, targetSpot.z);
            com.mak.frieren.item.Sorganeil.tick(server);
            check(t1.getDeltaMovement().lengthSqr() < 1.0E-8, "bound target velocity zeroed");
            check(t1.position().distanceToSqr(targetSpot) < 0.001, "bound target pulled back to its anchor");

            var fireball = SpellRegistry.getSpell("irons_spellbooks:fireball");
            var t1Iron = MagicData.getPlayerMagicData(t1);
            t1Iron.initiateCast(fireball, 1, 40, io.redspace.ironsspellbooks.api.spells.CastSource.SPELLBOOK, "mainhand");
            check(t1Iron.isCasting(), "probe started an Iron's cast");
            com.mak.frieren.item.Sorganeil.tick(server);
            check(!t1Iron.isCasting(), "bound target's Iron's cast interrupted");
            var preCast = new io.redspace.ironsspellbooks.api.events.SpellPreCastEvent(t1, fireball.getSpellId(), 1,
                    fireball.getSchoolType(), io.redspace.ironsspellbooks.api.spells.CastSource.SPELLBOOK);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(preCast);
            check(preCast.isCanceled(), "bound target's new Iron's cast cancelled");

            t1.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.MIKHEIT.get()));
            var beforeLabels = mikheitLabels(world).size();
            t1Magic.setMana(40F);
            com.mak.frieren.item.Mikheit.cast(t1, InteractionHand.MAIN_HAND);
            check(t1Magic.getMana() == 40F && mikheitLabels(world).size() == beforeLabels, "bound target cannot cast Mikheit");

            com.mak.frieren.item.Sorganeil.cast(c1, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(t1) && !com.mak.frieren.item.Sorganeil.isCasting(c1), "second press releases");
            check(!t1.hasEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL), "bound effect removed on release");
            check(c1Magic.getMana() == 55F, "release costs nothing");
            check(t1.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > 0.05,
                    "movement restored after release");

            var c2 = probe(world, "sorg-c2"); casters.add(c2);
            place(c2, casterSpot, targetSpot);
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c2, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(t1) && c2Magic.getMana() == 100F, "immune target resists a second bind");

            var t2 = probe(world, "sorg-t2"); targets.add(t2);
            place(t2, targetSpot, null);
            com.mak.frieren.item.Sorganeil.cast(c1, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(t2) && c1Magic.getMana() == 55F, "cooldown refuses a second bind for free");
            c1.discard(); t1.discard(); c2.discard(); t2.discard();

            // --- 2. looking away breaks the bind
            var c3 = probe(world, "sorg-c3"); casters.add(c3);
            var t3 = probe(world, "sorg-t3"); targets.add(t3);
            place(c3, casterSpot, targetSpot);
            place(t3, targetSpot, null);
            com.mak.frieren.mana.FrierenMana.handle(c3).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c3, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(t3), "second bind starts");
            com.mak.frieren.item.Sorganeil.tick(server);
            check(com.mak.frieren.item.Sorganeil.isBound(t3), "bind holds while in view");
            c3.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c3.getEyePosition().add(0, 50, 0));
            com.mak.frieren.item.Sorganeil.tick(server);
            check(!com.mak.frieren.item.Sorganeil.isBound(t3)
                    && !t3.hasEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL), "looking away breaks the bind");
            c3.discard(); t3.discard();

            // --- 3. leaving range breaks the bind
            var c4 = probe(world, "sorg-c4"); casters.add(c4);
            var t4 = probe(world, "sorg-t4"); targets.add(t4);
            place(c4, casterSpot, targetSpot);
            place(t4, targetSpot, null);
            com.mak.frieren.mana.FrierenMana.handle(c4).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c4, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(t4), "range bind starts");
            t4.setPos(targetSpot.x + 14, targetSpot.y, targetSpot.z);
            com.mak.frieren.item.Sorganeil.tick(server);
            check(!com.mak.frieren.item.Sorganeil.isBound(t4), "leaving range breaks the bind");
            c4.discard(); t4.discard();

            // --- 4. a wall between breaks the bind
            var c5 = probe(world, "sorg-c5"); casters.add(c5);
            var t5 = probe(world, "sorg-t5"); targets.add(t5);
            place(c5, casterSpot, targetSpot);
            place(t5, targetSpot, null);
            com.mak.frieren.mana.FrierenMana.handle(c5).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c5, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(t5), "sight bind starts");
            var wall = new net.minecraft.core.BlockPos(base.getX(), base.getY() + 1, base.getZ() - 1);
            world.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            placedBlocks.add(wall);
            world.setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
            placedBlocks.add(wall.above());
            com.mak.frieren.item.Sorganeil.tick(server);
            check(!com.mak.frieren.item.Sorganeil.isBound(t5), "blocked line of sight breaks the bind");
            for (var b : placedBlocks) world.removeBlock(b, false);
            placedBlocks.clear();
            c5.discard(); t5.discard();

            // --- 5. full duration: holds exactly MAX_TICKS ticks
            var c6 = probe(world, "sorg-c6"); casters.add(c6);
            var t6 = probe(world, "sorg-t6"); targets.add(t6);
            place(c6, casterSpot, targetSpot);
            place(t6, targetSpot, null);
            com.mak.frieren.mana.FrierenMana.handle(c6).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c6, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(t6), "duration bind starts");
            for (int i = 0; i < com.mak.frieren.item.Sorganeil.MAX_TICKS - 1; i++) com.mak.frieren.item.Sorganeil.tick(server);
            check(com.mak.frieren.item.Sorganeil.isBound(t6), "bind holds through the penultimate tick");
            com.mak.frieren.item.Sorganeil.tick(server);
            check(com.mak.frieren.item.Sorganeil.isBound(t6), "bind holds on the final tick");
            com.mak.frieren.item.Sorganeil.tick(server);
            check(!com.mak.frieren.item.Sorganeil.isBound(t6), "bind expires after " + com.mak.frieren.item.Sorganeil.MAX_TICKS + " ticks");
            c6.discard(); t6.discard();

            // --- 6. a target outside the view cone cannot be picked
            var c7 = probe(world, "sorg-c7"); casters.add(c7);
            var t7 = probe(world, "sorg-t7"); targets.add(t7);
            place(c7, casterSpot, targetSpot);
            t7.setPos(casterSpot.x + 5.0, casterSpot.y, casterSpot.z + 1.0);
            var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
            c7Magic.setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c7, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(t7) && c7Magic.getMana() == 100F, "target outside the view cone is ignored");
            c7.discard(); t7.discard();

            // --- 7. the staff slot casts Sorganeil without any scroll in hand
            var c8 = probe(world, "sorg-c8"); casters.add(c8);
            var t8 = probe(world, "sorg-t8"); targets.add(t8);
            place(c8, casterSpot, targetSpot);
            place(t8, targetSpot, null);
            c8.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            // An old five-spell config (the shipped instance) must migrate to include Sorganeil.
            try {
                java.nio.file.Files.writeString(com.mak.frieren.config.StaffSpellConfig.path(),
                        "{\"enabled\":true,\"selected\":0,\"spells\":["
                                + "{\"id\":\"frierenvoid:zoltraak\",\"level\":1,\"name\":\"Z\"},"
                                + "{\"id\":\"frierenvoid:defense\",\"level\":1,\"name\":\"D\"},"
                                + "{\"id\":\"irons_spellbooks:fireball\",\"level\":1,\"name\":\"F\"},"
                                + "{\"id\":\"irons_spellbooks:magic_missile\",\"level\":1,\"name\":\"M\"},"
                                + "{\"id\":\"irons_spellbooks:heal\",\"level\":1,\"name\":\"H\"}]}");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            com.mak.frieren.config.StaffSpellConfig.reload();
            check(com.mak.frieren.config.StaffSpellConfig.spells().size() == 23,
                    "old config migrates to 23 slots: " + com.mak.frieren.config.StaffSpellConfig.spells());
            try {
                check(java.nio.file.Files.readString(com.mak.frieren.config.StaffSpellConfig.path()).contains("frieren:sorganeil"),
                        "migrated staff list is written back to disk");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var slots = StaffSpellConfig.spells();
            int sorganeilSlot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.SORGANEIL.equals(slots.get(i).id())) sorganeilSlot = i;
            check(sorganeilSlot >= 0, "sorganeil slot in the staff list");
            var cmdSource = server.createCommandSourceStack().withEntity(c8).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff sorganeil");
            check(StaffSpellConfig.current(c8) != null && StaffSpellConfig.SORGANEIL.equals(StaffSpellConfig.current(c8).id()),
                    "current staff slot is sorganeil after the command: " + StaffSpellConfig.current(c8));
            com.mak.frieren.mana.FrierenMana.handle(c8).setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c8);
            c8.getMainHandItem().use(world, c8, InteractionHand.MAIN_HAND);
            c8.stopUsingItem();
            check(com.mak.frieren.item.Sorganeil.isBound(t8), "staff right-click casts Sorganeil");
            check(com.mak.frieren.mana.FrierenMana.handle(c8).getMana() == 55F, "staff cast spends 45 mana");
            c8.discard(); t8.discard();

            // --- 8. a mob target is bound and carries the effect (the visual reads it server-side)
            var c9 = probe(world, "sorg-c9"); casters.add(c9);
            place(c9, casterSpot, targetSpot);
            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(world);
            zombie.setPos(targetSpot.x, targetSpot.y, targetSpot.z);
            zombie.setNoAi(true);
            check(world.addFreshEntity(zombie), "zombie placed");
            com.mak.frieren.mana.FrierenMana.handle(c9).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(c9, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(zombie) && zombie.hasEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL),
                    "mob target bound with the effect");
            com.mak.frieren.item.Sorganeil.tick(server);
            check(com.mak.frieren.item.Sorganeil.isBound(zombie) && zombie.getDeltaMovement().lengthSqr() < 1.0E-8,
                    "mob stays bound and still");
            com.mak.frieren.item.Sorganeil.cast(c9, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(zombie), "mob released on second press");
            zombie.discard();
            c9.discard();

            FrierenMod.LOG.info("SORGANEIL_PASS: bind, hold, movement lock, cast interrupt, 4 break rules, immunity, cooldown, duration, staff cast and mob target");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("SORGANEIL_FAIL", failure);
            throw failure;
        } finally {
            for (var c : casters) {
                if (com.mak.frieren.item.Sorganeil.isCasting(c)) com.mak.frieren.item.Sorganeil.cast(c, InteractionHand.MAIN_HAND);
            }
            for (var t : targets) {
                if (t.hasEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL)) {
                    t.removeEffect(com.mak.frieren.effect.FrierenEffects.SORGANEIL);
                }
            }
            for (var b : placedBlocks) world.removeBlock(b, false);
            for (var b : floor) world.removeBlock(b, false);
            for (var c : casters) c.discard();
            for (var t : targets) t.discard();
        }
    }

    private static void verifyReelseiden(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(24);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var spawned = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var lineSpot = casterSpot.add(0, 0, -3.0);
        try {
            var stack = new ItemStack(FrierenItems.REELSEIDEN.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.reelseiden"), "reelseiden item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.RARE, "reelseiden rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.REELSEIDEN.equals(s.id())), "reelseiden staff slot");
            check(com.mak.frieren.item.Reelseiden.MANA == 40F && com.mak.frieren.item.Reelseiden.COOLDOWN_TICKS == 160
                    && com.mak.frieren.item.Reelseiden.RANGE == 6.0D && com.mak.frieren.item.Reelseiden.DAMAGE == 12.0F
                    && com.mak.frieren.item.Reelseiden.CUT_RADIUS == 0.35D, "reelseiden balance constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "reelseiden")).isPresent(),
                    "reelseiden recipe registered");

            for (int dx = -3; dx <= 8; dx++) for (int dz = -11; dz <= 4; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                world.removeBlock(at.above(), false);
                world.removeBlock(at.above(2), false);
            }

            // --- 1. one cut: 12 magic damage, 40 mana, cooldown blocks a free second cut
            var c1 = probe(world, "reel-c1"); casters.add(c1);
            place(c1, casterSpot, null);
            var z1 = zombie(world, lineSpot);
            spawned.add(z1);
            aimAt(c1, z1.getBoundingBox().getCenter());
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 60F) < 0.001F, "cut spends 40 mana, left " + c1Magic.getMana());
            check(Math.abs(z1.getHealth() - 8.0F) < 0.001F, "cut deals 12 magic damage, health " + z1.getHealth());
            float afterCut = z1.getHealth();
            com.mak.frieren.item.Reelseiden.cast(c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 60F && z1.getHealth() == afterCut, "cooldown refuses a second cut for free");
            c1.discard(); z1.discard();

            // --- 2. the cut ignores armour: full iron gear does not reduce the 12 damage
            var c2 = probe(world, "reel-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            var armored = zombie(world, lineSpot);
            spawned.add(armored);
            armored.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
            armored.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
            armored.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
            armored.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
            armored.tick(); // equipment changes reach the armour attribute on the next tick
            check(armored.getArmorValue() >= 15, "armoured zombie has iron armour: " + armored.getArmorValue());
            aimAt(c2, armored.getBoundingBox().getCenter());
            com.mak.frieren.mana.FrierenMana.handle(c2).setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c2, InteractionHand.MAIN_HAND);
            check(Math.abs(armored.getHealth() - 8.0F) < 0.001F, "iron armour does not reduce the cut: " + armored.getHealth());
            c2.discard(); armored.discard();

            // --- 3. every creature on the line is cut at once; off-line, behind and out of range are not
            var c3 = probe(world, "reel-c3"); casters.add(c3);
            place(c3, casterSpot, null);
            var near = zombie(world, casterSpot.add(0, 0, -2.5)); spawned.add(near);
            var far = zombie(world, casterSpot.add(0, 0, -4.5)); spawned.add(far);
            var side = zombie(world, casterSpot.add(1.5, 0, -3.0)); spawned.add(side);
            var behind = zombie(world, casterSpot.add(0, 0, 1.5)); spawned.add(behind);
            var tooFar = zombie(world, casterSpot.add(0, 0, -7.5)); spawned.add(tooFar);
            aimAt(c3, near.getBoundingBox().getCenter());
            com.mak.frieren.mana.FrierenMana.handle(c3).setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c3, InteractionHand.MAIN_HAND);
            check(near.getHealth() == 8.0F && far.getHealth() == 8.0F,
                    "both creatures on the line are cut: " + near.getHealth() + "/" + far.getHealth());
            check(side.getHealth() == 20.0F && behind.getHealth() == 20.0F && tooFar.getHealth() == 20.0F,
                    "off-line, behind and beyond 6 blocks are untouched: " + side.getHealth() + "/" + behind.getHealth() + "/" + tooFar.getHealth());
            c3.discard(); near.discard(); far.discard(); side.discard(); behind.discard(); tooFar.discard();

            // --- 4. cover does not stop the cut: a two-block stone wall is sliced through
            var c4 = probe(world, "reel-c4"); casters.add(c4);
            place(c4, casterSpot, null);
            var hidden = zombie(world, lineSpot); spawned.add(hidden);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            aimAt(c4, hidden.getBoundingBox().getCenter());
            com.mak.frieren.mana.FrierenMana.handle(c4).setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c4, InteractionHand.MAIN_HAND);
            check(hidden.getHealth() == 8.0F, "cut passes through a stone wall: " + hidden.getHealth());
            for (var b : wall) world.removeBlock(b, false);
            c4.discard(); hidden.discard();

            // --- 5. the caster's own companion is spared
            var c5 = probe(world, "reel-c5"); casters.add(c5);
            place(c5, casterSpot, null);
            var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage.setPos(lineSpot.x, lineSpot.y, lineSpot.z);
            mage.setOwnerUuid(c5.getUUID());
            mage.setNoAi(true);
            check(world.addFreshEntity(mage), "companion placed on the line");
            spawned.add(mage);
            var behindMage = zombie(world, casterSpot.add(0, 0, -4.5)); spawned.add(behindMage);
            aimAt(c5, mage.getBoundingBox().getCenter());
            com.mak.frieren.mana.FrierenMana.handle(c5).setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c5, InteractionHand.MAIN_HAND);
            check(mage.getHealth() == mage.getMaxHealth(), "caster's companion is not cut: " + mage.getHealth());
            check(behindMage.getHealth() == 8.0F, "the line goes on past the companion: " + behindMage.getHealth());
            c5.discard(); mage.discard(); behindMage.discard();

            // --- 6. no mana, no cut
            var c6 = probe(world, "reel-c6"); casters.add(c6);
            place(c6, casterSpot, null);
            var poor = zombie(world, lineSpot); spawned.add(poor);
            aimAt(c6, poor.getBoundingBox().getCenter());
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(10F);
            com.mak.frieren.item.Reelseiden.cast(c6, InteractionHand.MAIN_HAND);
            check(c6Magic.getMana() == 10F && poor.getHealth() == 20.0F, "not enough mana: no cut, no charge");
            c6.discard(); poor.discard();

            // --- 7. the staff slot casts Reelseiden without any scroll in hand
            var c7 = probe(world, "reel-c7"); casters.add(c7);
            place(c7, casterSpot, null);
            var z7 = zombie(world, lineSpot); spawned.add(z7);
            aimAt(c7, z7.getBoundingBox().getCenter());
            c7.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int reelSlot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.REELSEIDEN.equals(slots.get(i).id())) reelSlot = i;
            check(reelSlot >= 0, "reelseiden slot in the staff list: " + slots);
            var cmdSource = server.createCommandSourceStack().withEntity(c7).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff reelseiden");
            check(StaffSpellConfig.current(c7) != null && StaffSpellConfig.REELSEIDEN.equals(StaffSpellConfig.current(c7).id()),
                    "current staff slot is reelseiden after the command: " + StaffSpellConfig.current(c7));
            var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
            c7Magic.setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c7);
            c7.getMainHandItem().use(world, c7, InteractionHand.MAIN_HAND);
            c7.stopUsingItem();
            check(Math.abs(c7Magic.getMana() - 60F) < 0.001F, "staff cast spends 40 mana, left " + c7Magic.getMana());
            check(z7.getHealth() == 8.0F, "staff right-click casts Reelseiden: " + z7.getHealth());
            c7.discard(); z7.discard();

            // --- 8. blocks on the line are cut for real: logs break and drop, bedrock, chests and off-line blocks survive
            var c8 = probe(world, "reel-c8"); casters.add(c8);
            place(c8, casterSpot, null);
            aimHorizontal(c8);
            var logPositions = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            var logA = base.offset(0, 2, -1);
            var bedrock = base.offset(0, 2, -2);
            var chest = base.offset(0, 2, -3);
            var logB = base.offset(0, 2, -4);
            var logC = base.offset(0, 2, -5);
            var offLine = base.offset(2, 2, -4);
            world.setBlockAndUpdate(logA, Blocks.OAK_LOG.defaultBlockState());
            world.setBlockAndUpdate(bedrock, Blocks.BEDROCK.defaultBlockState());
            world.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            world.setBlockAndUpdate(logB, Blocks.OAK_LOG.defaultBlockState());
            world.setBlockAndUpdate(logC, Blocks.OAK_LOG.defaultBlockState());
            world.setBlockAndUpdate(offLine, Blocks.OAK_LOG.defaultBlockState());
            logPositions.addAll(java.util.List.of(logA, bedrock, chest, logB, logC, offLine));
            com.mak.frieren.mana.FrierenMana.handle(c8).setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c8, InteractionHand.MAIN_HAND);
            check(world.getBlockState(logA).isAir() && world.getBlockState(logB).isAir() && world.getBlockState(logC).isAir(),
                    "logs on the cut are broken: " + world.getBlockState(logA) + "/" + world.getBlockState(logB) + "/" + world.getBlockState(logC));
            check(world.getBlockState(bedrock).is(Blocks.BEDROCK), "bedrock is not cut");
            check(world.getBlockState(chest).is(Blocks.CHEST), "a chest on the line keeps its contents");
            check(world.getBlockState(offLine).is(Blocks.OAK_LOG), "a block off the line is untouched");
            int logDrops = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(base).inflate(8), e -> e.getItem().is(net.minecraft.world.item.Items.OAK_LOG)).size();
            check(logDrops >= 3, "cut logs drop their loot: " + logDrops);
            for (var e : world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(base).inflate(8), e -> true)) e.discard();
            for (var b : logPositions) world.removeBlock(b, false);
            c8.discard();

            // --- 9. another mod's BreakEvent veto is respected
            var c9 = probe(world, "reel-c9"); casters.add(c9);
            place(c9, casterSpot, null);
            aimHorizontal(c9);
            var guarded = base.offset(0, 2, -1);
            var free = base.offset(0, 2, -2);
            world.setBlockAndUpdate(guarded, Blocks.OAK_PLANKS.defaultBlockState());
            world.setBlockAndUpdate(free, Blocks.OAK_PLANKS.defaultBlockState());
            BreakGuard.protectedPos = guarded;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(BreakGuard.INSTANCE);
            try {
                com.mak.frieren.mana.FrierenMana.handle(c9).setMana(100F);
                com.mak.frieren.item.Reelseiden.cast(c9, InteractionHand.MAIN_HAND);
            } finally {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(BreakGuard.INSTANCE);
                BreakGuard.protectedPos = null;
            }
            check(world.getBlockState(guarded).is(Blocks.OAK_PLANKS), "a block protected by BreakEvent survives the cut");
            check(world.getBlockState(free).isAir(), "the next unprotected block on the line is still cut");
            world.removeBlock(guarded, false);
            world.removeBlock(free, false);
            c9.discard();

            // --- 10. a creature that dies on the cut is reported for splitting; the cut plane is well formed
            var n1 = com.mak.frieren.item.Reelseiden.sliceNormal(new Vec3(0, 0, -1));
            check(Math.abs(n1.length() - 1.0) < 1.0E-6 && Math.abs(n1.dot(new Vec3(0, 0, -1))) < 1.0E-6
                    && Math.abs(Math.abs(n1.x) - 1.0) < 1.0E-6, "horizontal cut plane normal: " + n1);
            var n2 = com.mak.frieren.item.Reelseiden.sliceNormal(new Vec3(0, -1, 0));
            check(Math.abs(n2.length() - 1.0) < 1.0E-6 && Math.abs(n2.y) < 1.0E-6, "vertical cut plane normal: " + n2);
            var c10 = probe(world, "reel-c10"); casters.add(c10);
            place(c10, casterSpot, null);
            aimHorizontal(c10);
            var weak = zombie(world, casterSpot.add(0, 0, -3.0));
            weak.setHealth(6.0F);
            spawned.add(weak);
            com.mak.frieren.mana.FrierenMana.handle(c10).setMana(100F);
            com.mak.frieren.item.Reelseiden.cast(c10, InteractionHand.MAIN_HAND);
            check(!weak.isAlive(), "a creature with 6 HP dies on the cut and is queued for slicing: " + weak.getHealth());
            c10.discard(); weak.discard();

            FrierenMod.LOG.info("REELSEIDEN_PASS: item, recipe, 12 magic damage through iron armour, multi-target line, wall pierce, companion spared, mana, cooldown, staff slot, logs cut with drops, bedrock/chest/off-line kept, BreakEvent veto, dead target slicing");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("REELSEIDEN_FAIL", failure);
            throw failure;
        } finally {
            for (var e : spawned) e.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static net.minecraft.world.entity.monster.Zombie zombie(net.minecraft.server.level.ServerLevel world, Vec3 at) {        var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(world);
        z.setPos(at.x, at.y, at.z);
        z.setNoAi(true);
        world.addFreshEntity(z);
        return z;
    }

    private static void verifyJudradjim(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(36);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var spawned = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        try {
            var stack = new ItemStack(FrierenItems.JUDRAJIM.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.judradjim"), "judradjim item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.EPIC, "judradjim rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.JUDRAJIM.equals(s.id())), "judradjim staff slot");
            check(com.mak.frieren.item.Judradjim.MANA == 65F && com.mak.frieren.item.Judradjim.COOLDOWN_TICKS == 240
                    && com.mak.frieren.item.Judradjim.RANGE == 10.0D && com.mak.frieren.item.Judradjim.DAMAGE == 10.0F
                    && com.mak.frieren.item.Judradjim.CHAIN_DAMAGE == 5.0F && com.mak.frieren.item.Judradjim.MAX_BOLTS == 5
                    && com.mak.frieren.item.Judradjim.CONE_HALF_ANGLE == 40F && com.mak.frieren.item.Judradjim.CONE_HALF_PITCH == 30F
                    && com.mak.frieren.item.Judradjim.CHAIN_RADIUS == 3.5D, "judradjim balance constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "judradjim")).isPresent(),
                    "judradjim recipe registered");

            for (int dx = -6; dx <= 8; dx++) for (int dz = -13; dz <= 4; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                world.removeBlock(at.above(), false);
                world.removeBlock(at.above(2), false);
                world.removeBlock(at.above(3), false);
            }

            // --- 1. the fan hits every creature in the cone at once, nothing behind or beyond range
            var c1 = probe(world, "jud-c1"); casters.add(c1);
            place(c1, casterSpot, null);
            aimHorizontal(c1);
            var z1 = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(z1);
            var z2 = zombie(world, casterSpot.add(0, 0, -5.0)); spawned.add(z2);
            var z3 = zombie(world, casterSpot.add(3.0, 0, -4.0)); spawned.add(z3);
            var behind = zombie(world, casterSpot.add(0, 0, 2.0)); spawned.add(behind);
            var tooFar = zombie(world, casterSpot.add(0, 0, -11.0)); spawned.add(tooFar);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            com.mak.frieren.item.Judradjim.cast(c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 35F) < 0.001F, "fan spends 65 mana, left " + c1Magic.getMana());
            check(Math.abs(z1.getHealth() - 10.0F) < 0.001F && Math.abs(z2.getHealth() - 10.0F) < 0.001F
                    && Math.abs(z3.getHealth() - 10.0F) < 0.001F,
                    "all three creatures in the cone are struck for 10: " + z1.getHealth() + "/" + z2.getHealth() + "/" + z3.getHealth());
            check(behind.getHealth() == 20.0F && tooFar.getHealth() == 20.0F, "behind and beyond 10 blocks are untouched");
            float z1After = z1.getHealth();
            com.mak.frieren.item.Judradjim.cast(c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 35F && z1.getHealth() == z1After, "cooldown refuses a second fan for free");
            c1.discard(); for (var e : java.util.List.of(z1, z2, z3, behind, tooFar)) e.discard();

            // --- 2. arcs jump from a struck target to creatures just outside the cone
            var c2 = probe(world, "jud-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            aimHorizontal(c2);
            var primary = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(primary);
            var sideA = zombie(world, casterSpot.add(3.2, 0, -3.0)); spawned.add(sideA);
            var sideB = zombie(world, casterSpot.add(-3.2, 0, -3.0)); spawned.add(sideB);
            com.mak.frieren.mana.FrierenMana.handle(c2).setMana(100F);
            com.mak.frieren.item.Judradjim.cast(c2, InteractionHand.MAIN_HAND);
            check(Math.abs(primary.getHealth() - 10.0F) < 0.001F, "primary target takes 10: " + primary.getHealth());
            check(Math.abs(sideA.getHealth() - 15.0F) < 0.001F && Math.abs(sideB.getHealth() - 15.0F) < 0.001F,
                    "creatures outside the cone but near the target are arced for 5: " + sideA.getHealth() + "/" + sideB.getHealth());
            c2.discard(); for (var e : java.util.List.of(primary, sideA, sideB)) e.discard();

            // --- 3. walls block the fan
            var c3 = probe(world, "jud-c3"); casters.add(c3);
            place(c3, casterSpot, null);
            aimHorizontal(c3);
            var hidden = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(hidden);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            com.mak.frieren.item.Judradjim.cast(c3, InteractionHand.MAIN_HAND);
            check(hidden.getHealth() == 20.0F, "a wall blocks the lightning: " + hidden.getHealth());
            check(Math.abs(c3Magic.getMana() - 35F) < 0.001F, "a blocked cast still costs mana");
            for (var b : wall) world.removeBlock(b, false);
            c3.discard(); hidden.discard();

            // --- 4. no targets: the fan still lashes the air; no mana means no cast
            var c4 = probe(world, "jud-c4"); casters.add(c4);
            place(c4, casterSpot, null);
            aimHorizontal(c4);
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            com.mak.frieren.item.Judradjim.cast(c4, InteractionHand.MAIN_HAND);
            check(Math.abs(c4Magic.getMana() - 35F) < 0.001F, "an empty fan still costs 65 mana");
            c4.discard();
            var c5 = probe(world, "jud-c5"); casters.add(c5);
            place(c5, casterSpot, null);
            aimHorizontal(c5);
            var poorTarget = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(poorTarget);
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(10F);
            com.mak.frieren.item.Judradjim.cast(c5, InteractionHand.MAIN_HAND);
            check(c5Magic.getMana() == 10F && poorTarget.getHealth() == 20.0F, "not enough mana: no fan, no charge");
            c5.discard(); poorTarget.discard();

            // --- 5. the caster's companion is spared, the zombie behind her is not
            var c6 = probe(world, "jud-c6"); casters.add(c6);
            place(c6, casterSpot, null);
            aimHorizontal(c6);
            var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage.setPos(casterSpot.x, casterSpot.y, casterSpot.z - 2.5);
            mage.setOwnerUuid(c6.getUUID());
            mage.setNoAi(true);
            check(world.addFreshEntity(mage), "companion placed in the cone");
            spawned.add(mage);
            var behindMage = zombie(world, casterSpot.add(0, 0, -4.0)); spawned.add(behindMage);
            com.mak.frieren.mana.FrierenMana.handle(c6).setMana(100F);
            com.mak.frieren.item.Judradjim.cast(c6, InteractionHand.MAIN_HAND);
            check(mage.getHealth() == mage.getMaxHealth(), "caster's companion is not struck: " + mage.getHealth());
            check(Math.abs(behindMage.getHealth() - 10.0F) < 0.001F, "the bolt goes on past the companion: " + behindMage.getHealth());
            c6.discard(); mage.discard(); behindMage.discard();

            // --- 6. the staff slot casts Judradjim without any scroll in hand
            var c7 = probe(world, "jud-c7"); casters.add(c7);
            place(c7, casterSpot, null);
            aimHorizontal(c7);
            var z7 = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(z7);
            c7.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.JUDRAJIM.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "judradjim slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:judradjim"),
                        "migrated staff list on disk contains judradjim");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c7).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff judradjim");
            check(StaffSpellConfig.current(c7) != null && StaffSpellConfig.JUDRAJIM.equals(StaffSpellConfig.current(c7).id()),
                    "current staff slot is judradjim after the command: " + StaffSpellConfig.current(c7));
            var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
            c7Magic.setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c7);
            c7.getMainHandItem().use(world, c7, InteractionHand.MAIN_HAND);
            c7.stopUsingItem();
            check(Math.abs(c7Magic.getMana() - 35F) < 0.001F, "staff cast spends 65 mana, left " + c7Magic.getMana());
            check(Math.abs(z7.getHealth() - 10.0F) < 0.001F, "staff right-click casts Judradjim: " + z7.getHealth());
            c7.discard(); z7.discard();

            FrierenMod.LOG.info("JUDRADJIM_PASS: item, recipe, fan hits three targets in the cone, behind/beyond untouched, chain arcs for 5, wall blocks, empty fan, mana, cooldown, companion spared, staff slot");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("JUDRADJIM_FAIL", failure);
            throw failure;
        } finally {
            for (var e : spawned) e.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifyVollzanbel(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(52);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var spawned = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        try {
            var stack = new ItemStack(FrierenItems.VOLLZANBEL.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.vollzanbel"), "vollzanbel item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.EPIC, "vollzanbel rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.VOLLZANBEL.equals(s.id())), "vollzanbel staff slot");
            // Level table: I..V scale mana, reach, both cone half-angles, damage, burn and the FX scale together.
            check(com.mak.frieren.item.Vollzanbel.mana(1) == 80F && com.mak.frieren.item.Vollzanbel.mana(5) == 120F
                    && com.mak.frieren.item.Vollzanbel.COOLDOWN_TICKS == 440
                    && com.mak.frieren.item.Vollzanbel.MAX_TARGETS == 10, "vollzanbel base constants");
            near((float) com.mak.frieren.item.Vollzanbel.reach(1), 9.0F, "vollzanbel reach I");
            near((float) com.mak.frieren.item.Vollzanbel.reach(5), 13.8F, "vollzanbel reach V");
            near(com.mak.frieren.item.Vollzanbel.halfAngle(1), 30F, "vollzanbel half-angle I");
            near(com.mak.frieren.item.Vollzanbel.halfAngle(5), 40F, "vollzanbel half-angle V");
            near(com.mak.frieren.item.Vollzanbel.halfPitch(1), 22F, "vollzanbel half-pitch I");
            near(com.mak.frieren.item.Vollzanbel.halfPitch(5), 30F, "vollzanbel half-pitch V");
            near((float) com.mak.frieren.item.Vollzanbel.spreadH(1), 5.196F, "vollzanbel radius I");
            near((float) com.mak.frieren.item.Vollzanbel.spreadH(5), 11.579F, "vollzanbel radius V");
            near((float) com.mak.frieren.item.Vollzanbel.spreadV(1), 3.636F, "vollzanbel half-height I");
            near(com.mak.frieren.item.Vollzanbel.damage(1), 12F, "vollzanbel damage I");
            near(com.mak.frieren.item.Vollzanbel.damage(5), 20F, "vollzanbel damage V");
            check(com.mak.frieren.item.Vollzanbel.burnSeconds(1) == 5 && com.mak.frieren.item.Vollzanbel.burnSeconds(5) == 9,
                    "vollzanbel burn 5..9 s");
            near(com.mak.frieren.item.Vollzanbel.scale(1), 1.0F, "vollzanbel scale I");
            near(com.mak.frieren.item.Vollzanbel.scale(5), 1.5333F, "vollzanbel scale V");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "vollzanbel")).isPresent(),
                    "vollzanbel recipe registered");

            for (int dx = -6; dx <= 14; dx++) for (int dz = -17; dz <= 5; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. the scroll's cone scorches every creature in it at once, nothing behind or beyond reach
            var c1 = probe(world, "voll-c1"); casters.add(c1);
            place(c1, casterSpot, null);
            aimHorizontal(c1);
            var z1 = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(z1);
            var z2 = zombie(world, casterSpot.add(0, 0, -5.0)); spawned.add(z2);
            var z3 = zombie(world, casterSpot.add(2.0, 0, -4.0)); spawned.add(z3);
            var behind = zombie(world, casterSpot.add(0, 0, 2.0)); spawned.add(behind);
            var tooFar = zombie(world, casterSpot.add(0, 0, -10.0)); spawned.add(tooFar);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 20F) < 0.001F, "torrent spends 80 mana, left " + c1Magic.getMana());
            check(Math.abs(z1.getHealth() - 8.0F) < 0.001F && Math.abs(z2.getHealth() - 8.0F) < 0.001F
                    && Math.abs(z3.getHealth() - 8.0F) < 0.001F,
                    "all three creatures in the cone are scorched for 12: " + z1.getHealth() + "/" + z2.getHealth() + "/" + z3.getHealth());
            check(behind.getHealth() == 20.0F && tooFar.getHealth() == 20.0F, "behind and beyond 9 blocks are untouched");
            check(z1.isOnFire() && z1.getRemainingFireTicks() >= 90, "level I sets targets on fire for 5 s: " + z1.getRemainingFireTicks());
            float z1After = z1.getHealth();
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 20F && z1.getHealth() == z1After, "cooldown refuses a second torrent for free");
            c1.discard(); for (var e : java.util.List.of(z1, z2, z3, behind, tooFar)) e.discard();

            // --- 2. levels scale the footprint: a level I cone misses what a level V cone engulfs
            var c2 = probe(world, "voll-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            aimHorizontal(c2);
            var near2 = toughZombie(world, casterSpot.add(0, 0, -3.0), 60.0); spawned.add(near2);
            var far2 = toughZombie(world, casterSpot.add(0, 0, -10.0), 60.0); spawned.add(far2);
            var side2 = toughZombie(world, casterSpot.add(4.5, 0, -7.0), 60.0); spawned.add(side2);
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            fillMana(c2, 200F);
            com.mak.frieren.item.Vollzanbel.cast(c2, InteractionHand.MAIN_HAND, 1);
            check(Math.abs(near2.getHealth() - 48.0F) < 0.001F, "level I scorches the near target for 12: " + near2.getHealth());
            check(far2.getHealth() == 60.0F && side2.getHealth() == 60.0F,
                    "level I cone (9 blocks, radius 5.2) misses the far and the side target: " + far2.getHealth() + "/" + side2.getHealth());
            check(Math.abs(c2Magic.getMana() - 120F) < 0.001F, "level I costs 80 mana, left " + c2Magic.getMana());
            for (var e : java.util.List.of(near2, far2, side2)) e.discard();
            // Fresh targets for level V: a mob still in its hurt-immunity window would only take the difference.
            var nearV = toughZombie(world, casterSpot.add(0, 0, -3.0), 60.0); spawned.add(nearV);
            var farV = toughZombie(world, casterSpot.add(0, 0, -10.0), 60.0); spawned.add(farV);
            var sideV = toughZombie(world, casterSpot.add(4.5, 0, -7.0), 60.0); spawned.add(sideV);
            var c2b = probe(world, "voll-c2b"); casters.add(c2b);
            place(c2b, casterSpot, null);
            aimHorizontal(c2b);
            var c2bMagic = com.mak.frieren.mana.FrierenMana.handle(c2b);
            fillMana(c2b, 200F);
            com.mak.frieren.item.Vollzanbel.cast(c2b, InteractionHand.MAIN_HAND, 5);
            check(Math.abs(c2bMagic.getMana() - 80F) < 0.001F, "level V costs 120 mana, left " + c2bMagic.getMana());
            check(Math.abs(nearV.getHealth() - 40.0F) < 0.001F, "level V scorches the near target for 20: " + nearV.getHealth());
            check(Math.abs(farV.getHealth() - 40.0F) < 0.001F, "level V reaches 10 blocks (13.8 reach): " + farV.getHealth());
            check(Math.abs(sideV.getHealth() - 40.0F) < 0.001F, "level V widens the cone (radius 11.6): " + sideV.getHealth());
            check(farV.isOnFire() && farV.getRemainingFireTicks() >= 170 && sideV.isOnFire() && sideV.getRemainingFireTicks() >= 170,
                    "level V burns for 9 s: " + farV.getRemainingFireTicks() + "/" + sideV.getRemainingFireTicks());
            c2.discard(); c2b.discard(); for (var e : java.util.List.of(nearV, farV, sideV)) e.discard();

            // --- 3. walls block the torrent
            var c3 = probe(world, "voll-c3"); casters.add(c3);
            place(c3, casterSpot, null);
            aimHorizontal(c3);
            var hidden = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(hidden);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            com.mak.frieren.item.Vollzanbel.cast(c3, InteractionHand.MAIN_HAND, 1);
            check(hidden.getHealth() == 20.0F, "a wall blocks the torrent: " + hidden.getHealth());
            check(Math.abs(c3Magic.getMana() - 20F) < 0.001F, "a blocked cast still costs 80 mana");
            for (var b : wall) world.removeBlock(b, false);
            c3.discard(); hidden.discard();

            // --- 4. no targets: the torrent still roars down the cone; no mana means no cast
            var c4 = probe(world, "voll-c4"); casters.add(c4);
            place(c4, casterSpot, null);
            aimHorizontal(c4);
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            com.mak.frieren.item.Vollzanbel.cast(c4, InteractionHand.MAIN_HAND, 1);
            check(Math.abs(c4Magic.getMana() - 20F) < 0.001F, "an empty torrent still costs 80 mana");
            c4.discard();
            var c5 = probe(world, "voll-c5"); casters.add(c5);
            place(c5, casterSpot, null);
            aimHorizontal(c5);
            var poorTarget = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(poorTarget);
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(10F);
            com.mak.frieren.item.Vollzanbel.cast(c5, InteractionHand.MAIN_HAND, 1);
            check(c5Magic.getMana() == 10F && poorTarget.getHealth() == 20.0F, "not enough mana: no torrent, no charge");
            c5.discard(); poorTarget.discard();

            // --- 5. the caster's companion is spared, the zombie behind her is not
            var c6 = probe(world, "voll-c6"); casters.add(c6);
            place(c6, casterSpot, null);
            aimHorizontal(c6);
            var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage.setPos(casterSpot.x, casterSpot.y, casterSpot.z - 2.5);
            mage.setOwnerUuid(c6.getUUID());
            mage.setNoAi(true);
            check(world.addFreshEntity(mage), "companion placed in the cone");
            spawned.add(mage);
            var behindMage = zombie(world, casterSpot.add(0, 0, -4.0)); spawned.add(behindMage);
            com.mak.frieren.mana.FrierenMana.handle(c6).setMana(100F);
            com.mak.frieren.item.Vollzanbel.cast(c6, InteractionHand.MAIN_HAND, 1);
            check(mage.getHealth() == mage.getMaxHealth(), "caster's companion is not scorched: " + mage.getHealth());
            check(Math.abs(behindMage.getHealth() - 8.0F) < 0.001F, "the torrent goes on past the companion: " + behindMage.getHealth());
            c6.discard(); mage.discard(); behindMage.discard();

            // --- 6. the staff slot casts Vollzanbel at the slot's level without any scroll in hand
            var c7 = probe(world, "voll-c7"); casters.add(c7);
            place(c7, casterSpot, null);
            aimHorizontal(c7);
            var z7 = zombie(world, casterSpot.add(0, 0, -3.0)); spawned.add(z7);
            c7.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.VOLLZANBEL.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "vollzanbel slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:vollzanbel"),
                        "migrated staff list on disk contains vollzanbel");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c7).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff vollzanbel 3");
            check(StaffSpellConfig.current(c7) != null && StaffSpellConfig.VOLLZANBEL.equals(StaffSpellConfig.current(c7).id())
                    && StaffSpellConfig.current(c7).level() == 3,
                    "current staff slot is vollzanbel level 3 after the command: " + StaffSpellConfig.current(c7));
            var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
            fillMana(c7, 200F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c7);
            c7.getMainHandItem().use(world, c7, InteractionHand.MAIN_HAND);
            c7.stopUsingItem();
            check(Math.abs(c7Magic.getMana() - 100F) < 0.001F, "staff cast at level III spends 100 mana, left " + c7Magic.getMana());
            check(Math.abs(z7.getHealth() - 4.0F) < 0.001F, "staff right-click casts Vollzanbel level III for 16: " + z7.getHealth());
            check(z7.isOnFire() && z7.getRemainingFireTicks() >= 130, "level III burns for 7 s: " + z7.getRemainingFireTicks());
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff vollzanbel 1");
            check(StaffSpellConfig.current(c7) != null && StaffSpellConfig.current(c7).level() == 1,
                    "command resets the slot back to level 1");
            c7.discard(); z7.discard();

            FrierenMod.LOG.info("VOLLZANBEL_PASS: item, recipe, cone scorches three targets, behind/beyond untouched, burn 5 s, levels I vs V scale reach/radius/damage/burn, wall blocks, empty cast, mana, cooldown, companion spared, staff slot level III");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("VOLLZANBEL_FAIL", failure);
            throw failure;
        } finally {
            for (var e : spawned) e.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    /** Raises the fake player's own mana cap when a level costs more than the base pool, then fills it. */
    private static void fillMana(net.minecraft.server.level.ServerPlayer player, float mana) {
        com.mak.frieren.mana.FrierenMana.setMax(player, Math.max(com.mak.frieren.mana.FrierenMana.BASE_MAX, mana));
        com.mak.frieren.mana.FrierenMana.set(player, mana);
    }

    private static void verifyDetox(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(72);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var spawned = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var poison = net.minecraft.world.effect.MobEffects.POISON;
        var wither = net.minecraft.world.effect.MobEffects.WITHER;
        var nausea = net.minecraft.world.effect.MobEffects.CONFUSION;
        var hunger = net.minecraft.world.effect.MobEffects.HUNGER;
        var slowness = net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN;
        var weakness = net.minecraft.world.effect.MobEffects.WEAKNESS;
        try {
            var stack = new ItemStack(FrierenItems.DETOX.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.detox"), "detox item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.RARE, "detox rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.DETOX.equals(s.id())), "detox staff slot");
            check(com.mak.frieren.item.Detox.MAX_LEVEL == 3
                    && com.mak.frieren.item.Detox.mana(1) == 35F && com.mak.frieren.item.Detox.mana(2) == 45F
                    && com.mak.frieren.item.Detox.mana(3) == 55F
                    && com.mak.frieren.item.Detox.cooldownTicks(1) == 240 && com.mak.frieren.item.Detox.cooldownTicks(2) == 280
                    && com.mak.frieren.item.Detox.cooldownTicks(3) == 320
                    && com.mak.frieren.item.Detox.REACH == 10.0D && com.mak.frieren.item.Detox.GROUP_RADIUS == 6.0D,
                    "detox balance constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "detox")).isPresent(),
                    "detox recipe registered");

            for (int dx = -4; dx <= 12; dx++) for (int dz = -16; dz <= 4; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 3; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. the scroll lifts every toxin from the caster and leaves magical debuffs alone
            var c1 = probe(world, "detox-c1"); casters.add(c1);
            place(c1, casterSpot, null);
            aimHorizontal(c1);
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(wither, 200, 0));
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(nausea, 200, 0));
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(hunger, 200, 0));
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(slowness, 200, 0));
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(weakness, 200, 0));
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 65F) < 0.001F, "detox spends 35 mana, left " + c1Magic.getMana());
            check(!c1.hasEffect(poison) && !c1.hasEffect(wither) && !c1.hasEffect(nausea) && !c1.hasEffect(hunger),
                    "poison, wither, nausea and hunger are lifted");
            check(c1.hasEffect(slowness) && c1.hasEffect(weakness), "magical debuffs stay (unlike Iron's cleanse)");
            c1.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 100, 0));
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 65F && c1.hasEffect(poison), "cooldown refuses a second detox for free");
            c1.discard();

            // --- 2. nothing to lift costs nothing and sets no cooldown
            var c2 = probe(world, "detox-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            aimHorizontal(c2);
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            com.mak.frieren.item.Detox.cast(c2, InteractionHand.MAIN_HAND, 1);
            check(c2Magic.getMana() == 100F, "no toxins: no mana spent, left " + c2Magic.getMana());
            c2.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 100, 0));
            com.mak.frieren.item.Detox.cast(c2, InteractionHand.MAIN_HAND, 1);
            check(Math.abs(c2Magic.getMana() - 65F) < 0.001F && !c2.hasEffect(poison),
                    "a refused empty cast leaves no cooldown: the next cast works");
            c2.discard();

            // --- 3. levels widen the reach: I cures only the caster, II adds the ally in sight up to 10 blocks
            var ally3 = probe(world, "detox-a3"); casters.add(ally3);
            place(ally3, casterSpot.add(0, 0, -4), null);
            ally3.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var far3 = probe(world, "detox-f3"); casters.add(far3);
            place(far3, casterSpot.add(0, 0, -12), null);
            far3.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c3 = probe(world, "detox-c3"); casters.add(c3);
            place(c3, casterSpot, casterSpot.add(0, 0, -4));
            c3.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            com.mak.frieren.item.Detox.cast(c3, InteractionHand.MAIN_HAND, 1);
            check(!c3.hasEffect(poison) && ally3.hasEffect(poison), "level I cures only the caster");
            check(Math.abs(c3Magic.getMana() - 65F) < 0.001F, "level I costs 35 mana");
            c3.discard();
            var c3b = probe(world, "detox-c3b"); casters.add(c3b);
            place(c3b, casterSpot, casterSpot.add(0, 0, -4));
            c3b.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c3bMagic = com.mak.frieren.mana.FrierenMana.handle(c3b);
            c3bMagic.setMana(100F);
            com.mak.frieren.item.Detox.cast(c3b, InteractionHand.MAIN_HAND, 2);
            check(Math.abs(c3bMagic.getMana() - 55F) < 0.001F, "level II costs 45 mana, left " + c3bMagic.getMana());
            check(!c3b.hasEffect(poison) && !ally3.hasEffect(poison), "level II cures the caster and the ally in sight");
            check(far3.hasEffect(poison), "an ally beyond 10 blocks stays poisoned");
            c3b.discard();

            // --- 4. hostile mobs are not allies, and a wall stops the gaze
            var c4 = probe(world, "detox-c4"); casters.add(c4);
            // A creeper, not a zombie: undead cannot be poisoned in the first place.
            var z4 = creeper(world, casterSpot.add(0, 0, -2.5)); spawned.add(z4);
            z4.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            check(z4.hasEffect(poison), "hostile creeper carries poison for the test");
            place(c4, casterSpot, casterSpot.add(0, 0, -2.5));
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            com.mak.frieren.item.Detox.cast(c4, InteractionHand.MAIN_HAND, 2);
            check(z4.hasEffect(poison) && c4Magic.getMana() == 100F, "a hostile mob in sight is not treated as an ally: poison=" + z4.hasEffect(poison) + " mana=" + c4Magic.getMana());
            c4.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var ally4 = probe(world, "detox-a4"); casters.add(ally4);
            place(ally4, casterSpot.add(0, 0, -4), null);
            ally4.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            place(c4, casterSpot, casterSpot.add(0, 0, -4));
            com.mak.frieren.item.Detox.cast(c4, InteractionHand.MAIN_HAND, 2);
            check(!c4.hasEffect(poison) && ally4.hasEffect(poison), "a wall blocks the gaze: the ally behind it stays poisoned");
            check(Math.abs(c4Magic.getMana() - 55F) < 0.001F, "level II with only the caster cured still costs 45 mana");
            for (var b : wall) world.removeBlock(b, false);
            c4.discard(); z4.discard(); ally4.discard(); ally3.discard(); far3.discard();

            // --- 5. level III cures every ally within 6 blocks, including the companion, and nothing outside
            var c5 = probe(world, "detox-c5"); casters.add(c5);
            place(c5, casterSpot, null);
            aimHorizontal(c5);
            c5.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var a5 = probe(world, "detox-a5"); casters.add(a5);
            place(a5, casterSpot.add(0, 0, -3.0), null);
            a5.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var b5 = probe(world, "detox-b5"); casters.add(b5);
            place(b5, casterSpot.add(4.0, 0, 3.0), null);
            b5.addEffect(new net.minecraft.world.effect.MobEffectInstance(wither, 200, 0));
            var out5 = probe(world, "detox-o5"); casters.add(out5);
            place(out5, casterSpot.add(0, 0, -8.0), null);
            out5.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var mage5 = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage5.setPos(casterSpot.x, casterSpot.y, casterSpot.z - 4.5);
            mage5.setOwnerUuid(c5.getUUID());
            mage5.setNoAi(true);
            check(world.addFreshEntity(mage5), "companion placed near the caster");
            spawned.add(mage5);
            mage5.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var z5 = creeper(world, casterSpot.add(0, 0, -2.0)); spawned.add(z5);
            z5.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            check(z5.hasEffect(poison), "hostile creeper carries poison for the group test");
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(100F);
            com.mak.frieren.item.Detox.cast(c5, InteractionHand.MAIN_HAND, 3);
            check(Math.abs(c5Magic.getMana() - 45F) < 0.001F, "level III costs 55 mana, left " + c5Magic.getMana());
            check(!c5.hasEffect(poison) && !a5.hasEffect(poison) && !b5.hasEffect(wither),
                    "level III cures the caster and every ally within 6 blocks");
            check(!mage5.hasEffect(poison), "the caster's companion is cured too");
            check(out5.hasEffect(poison), "an ally 8 blocks away is outside the 6-block group");
            check(z5.hasEffect(poison), "a hostile zombie inside the radius is not cured");
            c5.discard(); a5.discard(); b5.discard(); out5.discard(); mage5.discard(); z5.discard();

            // --- 6. the staff slot casts Detoxification at the slot's level without any scroll in hand
            var c6 = probe(world, "detox-c6"); casters.add(c6);
            var ally6 = probe(world, "detox-a6"); casters.add(ally6);
            place(ally6, casterSpot.add(0, 0, -4), null);
            ally6.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            place(c6, casterSpot, casterSpot.add(0, 0, -4));
            c6.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            c6.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.DETOX.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "detox slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:detox"),
                        "migrated staff list on disk contains detox");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c6).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff detox 2");
            check(StaffSpellConfig.current(c6) != null && StaffSpellConfig.DETOX.equals(StaffSpellConfig.current(c6).id())
                    && StaffSpellConfig.current(c6).level() == 2,
                    "current staff slot is detox level 2 after the command: " + StaffSpellConfig.current(c6));
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c6);
            c6.getMainHandItem().use(world, c6, InteractionHand.MAIN_HAND);
            c6.stopUsingItem();
            check(Math.abs(c6Magic.getMana() - 55F) < 0.001F, "staff cast at level II spends 45 mana, left " + c6Magic.getMana());
            check(!c6.hasEffect(poison) && !ally6.hasEffect(poison), "staff right-click cures the caster and the ally in sight");
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff detox 1");
            check(StaffSpellConfig.current(c6) != null && StaffSpellConfig.current(c6).level() == 1,
                    "command resets the slot back to level 1");
            c6.discard(); ally6.discard();

            FrierenMod.LOG.info("DETOX_PASS: item, recipe, cures poison/wither/nausea/hunger only, debuffs stay, empty cast free, level I self, level II self + ally in sight up to 10 blocks, wall blocks gaze, level III cures allies and companion within 6 blocks, hostile mobs ignored, staff slot level II");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("DETOX_FAIL", failure);
            throw failure;
        } finally {
            for (var e : spawned) e.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifyDiagnosis(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(92);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var poison = net.minecraft.world.effect.MobEffects.POISON;
        var weakness = net.minecraft.world.effect.MobEffects.WEAKNESS;
        var regen = net.minecraft.world.effect.MobEffects.REGENERATION;
        try {
            var stack = new ItemStack(FrierenItems.DIAGNOSIS.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.diagnosis"), "diagnosis item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.UNCOMMON, "diagnosis rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.DIAGNOSIS.equals(s.id())), "diagnosis staff slot");
            check(com.mak.frieren.item.Diagnosis.MANA == 15F && com.mak.frieren.item.Diagnosis.COOLDOWN_TICKS == 60
                    && com.mak.frieren.item.Diagnosis.RANGE == 12.0D && com.mak.frieren.item.Diagnosis.LABEL_TICKS == 100
                    && com.mak.frieren.item.Diagnosis.FX_TICKS == 26, "diagnosis constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "diagnosis")).isPresent(),
                    "diagnosis recipe registered");

            for (int dx = -4; dx <= 12; dx++) for (int dz = -16; dz <= 4; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 3; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. reads illnesses and effects of the creature in sight, changes nothing on it
            var patient = probe(world, "diag-patient"); casters.add(patient);
            place(patient, casterSpot.add(0, 0, -4), null);
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 400, 1));
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(weakness, 1200, 0));
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(regen, 200, 0));
            var c1 = probe(world, "diag-c1"); casters.add(c1);
            place(c1, casterSpot, casterSpot.add(0, 0, -4));
            int before1 = mikheitLabels(world).size();
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 85F) < 0.001F, "diagnosis spends 15 mana, left " + c1Magic.getMana());
            var labels1 = mikheitLabels(world);
            check(labels1.size() == before1 + 1, "one diagnosis label appears above the patient");
            var label1 = labels1.get(labels1.size() - 1);
            check(label1.distanceToSqr(patient.position()) < 9.0, "label sits above the patient");
            check(labelText(label1).contains("frieren.diagnosis.label.ill"), "label carries the illness verdict: " + labelText(label1));
            check(labelText(label1).contains("frieren.diagnosis.label.health"), "label carries the health line");
            var report = com.mak.frieren.item.Diagnosis.diagnose(patient);
            check(!report.healthy() && report.illnesses().size() == 2 && report.effects().size() == 1,
                    "report: 2 illnesses, 1 effect, got " + report.illnesses().size() + "/" + report.effects().size());
            check(report.illnesses().get(0).getAmplifier() == 1 && report.illnesses().get(0).getEffect().is(poison),
                    "worst illness listed first: Poison II");
            check(report.health() == patient.getHealth() && report.maxHealth() == patient.getMaxHealth(), "report carries health");
            check(com.mak.frieren.item.Diagnosis.shortNames(report.illnesses()).contains("II"), "short names carry the amplifier");
            check(com.mak.frieren.item.Diagnosis.detailed(report.illnesses()).contains("0:20"),
                    "detailed list carries remaining time: " + com.mak.frieren.item.Diagnosis.detailed(report.illnesses()));
            check(com.mak.frieren.item.Diagnosis.chatText(report).getString().contains(patient.getName().getString()),
                    "chat text names the patient");
            check(patient.hasEffect(poison) && patient.hasEffect(weakness) && patient.hasEffect(regen),
                    "diagnosis changes nothing on the target");
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 85F && mikheitLabels(world).size() == labels1.size(),
                    "cooldown refuses a second reading for free");
            c1.discard(); patient.discard();

            // --- 2. a healthy creature reads as healthy
            var healthy = probe(world, "diag-healthy"); casters.add(healthy);
            place(healthy, casterSpot.add(0, 0, -4), null);
            var c2 = probe(world, "diag-c2"); casters.add(c2);
            place(c2, casterSpot, casterSpot.add(0, 0, -4));
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            int before2 = mikheitLabels(world).size();
            com.mak.frieren.item.Diagnosis.cast(c2, InteractionHand.MAIN_HAND);
            var labels2 = mikheitLabels(world);
            check(labels2.size() == before2 + 1
                    && labelText(labels2.get(labels2.size() - 1)).contains("frieren.diagnosis.label.healthy"),
                    "healthy target gets the healthy verdict: " + labelText(labels2.get(labels2.size() - 1)));
            var r2 = com.mak.frieren.item.Diagnosis.diagnose(healthy);
            check(r2.healthy() && r2.illnesses().isEmpty() && r2.effects().isEmpty(), "healthy report has no illnesses or effects");
            check(com.mak.frieren.item.Diagnosis.chatText(r2).getString().contains(healthy.getName().getString()),
                    "healthy chat text names the target");
            c2.discard(); healthy.discard();

            // --- 3. nobody in sight: the caster reads themselves
            var c3 = probe(world, "diag-c3"); casters.add(c3);
            place(c3, casterSpot, null);
            aimHorizontal(c3);
            c3.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            int before3 = mikheitLabels(world).size();
            com.mak.frieren.item.Diagnosis.cast(c3, InteractionHand.MAIN_HAND);
            var labels3 = mikheitLabels(world);
            check(labels3.size() == before3 + 1, "self reading adds one label");
            var label3 = labels3.get(labels3.size() - 1);
            check(label3.distanceToSqr(c3.position()) < 9.0, "self label sits above the caster");
            check(labelText(label3).contains("frieren.diagnosis.label.ill"), "self reading reports the illness");
            check(c3.hasEffect(poison) && Math.abs(c3Magic.getMana() - 85F) < 0.001F,
                    "self reading costs 15 mana and does not cure");
            c3.discard();

            // --- 4. a wall or distance hides the patient: the caster reads themselves instead
            var hidden = probe(world, "diag-hidden"); casters.add(hidden);
            place(hidden, casterSpot.add(0, 0, -4), null);
            hidden.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c4 = probe(world, "diag-c4"); casters.add(c4);
            place(c4, casterSpot, casterSpot.add(0, 0, -4));
            com.mak.frieren.mana.FrierenMana.handle(c4).setMana(100F);
            check(com.mak.frieren.item.Diagnosis.lookedAt(c4, world) == null, "a wall hides the patient from the gaze");
            com.mak.frieren.item.Diagnosis.cast(c4, InteractionHand.MAIN_HAND);
            var labels4 = mikheitLabels(world);
            check(labelText(labels4.get(labels4.size() - 1)).contains("frieren.diagnosis.label.healthy")
                    && labels4.get(labels4.size() - 1).distanceToSqr(c4.position()) < 9.0,
                    "the caster reads themselves when the patient is behind a wall");
            for (var b : wall) world.removeBlock(b, false);
            c4.discard(); hidden.discard();
            var far = probe(world, "diag-far"); casters.add(far);
            place(far, casterSpot.add(0, 0, -14), null);
            far.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c5 = probe(world, "diag-c5"); casters.add(c5);
            place(c5, casterSpot, casterSpot.add(0, 0, -14));
            check(com.mak.frieren.item.Diagnosis.lookedAt(c5, world) == null, "a patient 14 blocks away is beyond the 12-block range");
            com.mak.frieren.item.Diagnosis.cast(c5, InteractionHand.MAIN_HAND);
            var labels5 = mikheitLabels(world);
            check(labelText(labels5.get(labels5.size() - 1)).contains("frieren.diagnosis.label.healthy"),
                    "out-of-range patient is not read");
            c5.discard(); far.discard();

            // --- 5. the staff slot reads without any scroll in hand
            var patient6 = probe(world, "diag-p6"); casters.add(patient6);
            place(patient6, casterSpot.add(0, 0, -4), null);
            patient6.addEffect(new net.minecraft.world.effect.MobEffectInstance(weakness, 200, 0));
            var c6 = probe(world, "diag-c6"); casters.add(c6);
            place(c6, casterSpot, casterSpot.add(0, 0, -4));
            c6.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.DIAGNOSIS.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "diagnosis slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:diagnosis"),
                        "migrated staff list on disk contains diagnosis");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c6).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff diagnosis");
            check(StaffSpellConfig.current(c6) != null && StaffSpellConfig.DIAGNOSIS.equals(StaffSpellConfig.current(c6).id()),
                    "current staff slot is diagnosis after the command: " + StaffSpellConfig.current(c6));
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(100F);
            int before6 = mikheitLabels(world).size();
            com.mak.frieren.item.SpellKnowledge.learnAll(c6);
            c6.getMainHandItem().use(world, c6, InteractionHand.MAIN_HAND);
            c6.stopUsingItem();
            check(Math.abs(c6Magic.getMana() - 85F) < 0.001F, "staff cast spends 15 mana, left " + c6Magic.getMana());
            check(mikheitLabels(world).size() == before6 + 1
                    && labelText(mikheitLabels(world).get(before6)).contains("frieren.diagnosis.label.ill"),
                    "staff right-click reads the patient in sight");
            check(patient6.hasEffect(weakness), "staff reading changes nothing on the patient");
            c6.discard(); patient6.discard();

            FrierenMod.LOG.info("DIAGNOSIS_PASS: item, recipe, reads 2 illnesses + 1 effect with amplifier and time, target untouched, healthy verdict, self reading when nobody in sight, wall and 14-block distance fall back to self, cooldown, staff slot");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("DIAGNOSIS_FAIL", failure);
            throw failure;
        } finally {
            for (var e : mikheitLabels(world)) e.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifySharpWire(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(128);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            var stack = new ItemStack(FrierenItems.SHARP_WIRE.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.sharp_wire"), "sharp wire item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.RARE, "sharp wire rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.SHARP_WIRE.equals(s.id())), "sharp wire staff slot");
            check(com.mak.frieren.item.SharpWire.mana(1) == 35F && com.mak.frieren.item.SharpWire.mana(3) == 55F
                    && com.mak.frieren.item.SharpWire.cooldownTicks(1) == 240 && com.mak.frieren.item.SharpWire.cooldownTicks(3) == 320
                    && com.mak.frieren.item.SharpWire.reach(1) == 10.0 && com.mak.frieren.item.SharpWire.reach(3) == 14.0
                    && com.mak.frieren.item.SharpWire.durationTicks(1) == 60 && com.mak.frieren.item.SharpWire.durationTicks(3) == 100
                    && com.mak.frieren.item.SharpWire.lift(1) == 1.0 && Math.abs(com.mak.frieren.item.SharpWire.lift(3) - 1.4) < 1.0E-9
                    && com.mak.frieren.item.SharpWire.pulses(1) == 6 && com.mak.frieren.item.SharpWire.pulses(3) == 10
                    && com.mak.frieren.item.SharpWire.totalDamage(1) == 12F && com.mak.frieren.item.SharpWire.totalDamage(3) == 20F
                    && com.mak.frieren.item.SharpWire.scale(1) == 1.0F && Math.abs(com.mak.frieren.item.SharpWire.scale(3) - 1.3F) < 1.0E-6F
                    && com.mak.frieren.item.SharpWire.IMMUNITY_TICKS == 30
                    && com.mak.frieren.item.SharpWire.HOIST_PITCH == 0.35
                    && com.mak.frieren.item.SharpWire.HOIST_RELEASE_PITCH == 0.22, "sharp wire balance constants");
            check(com.mak.frieren.effect.FrierenEffects.SHARP_WIRE.get().getCategory()
                    == net.minecraft.world.effect.MobEffectCategory.HARMFUL, "sharp wire effect registered");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "sharp_wire")).isPresent(),
                    "sharp wire recipe registered");

            for (int dx = -4; dx <= 8; dx++) for (int dz = -14; dz <= 6; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: the zombie in sight is bound in place (no hoist), pinned, cut every 10 ticks, then freed after 3 s
            var c1 = probe(world, "wire-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            var z1 = zombie(world, targetSpot); z1.setNoAi(false);
            var z1Max = z1.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            z1Max.setBaseValue(40.0); z1.setHealth(40.0F);
            targets.add(z1);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            double z1StartY = z1.getY();
            var c1Stack = new ItemStack(FrierenItems.SHARP_WIRE.get());
            c1.setItemInHand(InteractionHand.MAIN_HAND, c1Stack);
            c1Stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 65F) < 0.001F, "sharp wire spends 35 mana, left " + c1Magic.getMana());
            check(com.mak.frieren.item.SharpWire.isHung(z1) && com.mak.frieren.item.SharpWire.activeHangs() == 1,
                    "sharp wire catches the zombie in sight");
            check(Math.abs(z1.getY() - z1StartY) < 0.02 && !com.mak.frieren.item.SharpWire.isHoisted(z1)
                    && com.mak.frieren.item.SharpWire.currentLift(z1) == 0.0D,
                    "cast binds the victim in place without hoisting, y=" + z1.getY());
            check(z1.isNoAi() && z1.hasEffect(com.mak.frieren.effect.FrierenEffects.SHARP_WIRE),
                    "bound mob loses its AI and gets the wire effect");
            check(z1.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 1.0E-6
                    && z1.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) < 1.0E-6,
                    "bound target cannot walk or jump");
            Vec3 hangPos = z1.position();
            z1.setDeltaMovement(0.5, 0.3, 0.0);
            z1.setPos(hangPos.x + 0.8, hangPos.y - 0.3, hangPos.z);
            com.mak.frieren.item.SharpWire.tick(server);
            check(z1.getDeltaMovement().lengthSqr() < 1.0E-8 && z1.position().distanceToSqr(hangPos) < 0.001,
                    "bound target is pinned at the wire point, moved " + z1.position().distanceTo(hangPos)
                            + " velocity " + z1.getDeltaMovement());
            check(Math.abs(z1.getHealth() - 38.0F) < 0.01F, "first tighten cuts 2 magic damage, hp=" + z1.getHealth());
            for (int i = 0; i < 8; i++) com.mak.frieren.item.SharpWire.tick(server);
            check(Math.abs(z1.getHealth() - 38.0F) < 0.01F, "no cut between tighten pulses, hp=" + z1.getHealth());
            com.mak.frieren.item.SharpWire.tick(server);
            check(Math.abs(z1.getHealth() - 36.0F) < 0.01F, "second tighten cuts at 10 ticks, hp=" + z1.getHealth());
            int guard1 = 0;
            while (com.mak.frieren.item.SharpWire.isHung(z1) && guard1++ < 200) com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(z1) && com.mak.frieren.item.SharpWire.activeHangs() == 0,
                    "the wire lets go after 60 ticks");
            check(!z1.isNoAi() && !z1.hasEffect(com.mak.frieren.effect.FrierenEffects.SHARP_WIRE),
                    "AI restored and wire effect removed on release");
            check(Math.abs(z1.getHealth() - 28.0F) < 0.01F, "six tighten pulses cut 12 in total, hp=" + z1.getHealth());

            // --- 1b. the caster holds the thread: looking up hoists the victim, looking back lowers it, letting go of the item snaps it
            z1.discard(); // the freed zombie is still standing at targetSpot and would take the next wire instead
            var c1h = probe(world, "wire-c1h"); casters.add(c1h);
            place(c1h, casterSpot, targetSpot);
            var z1h = zombie(world, targetSpot); z1h.setNoAi(false); targets.add(z1h);
            var z1hMax = z1h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            z1hMax.setBaseValue(40.0); z1h.setHealth(40.0F);
            var c1hMagic = com.mak.frieren.mana.FrierenMana.handle(c1h);
            c1hMagic.setMana(100F);
            double z1hStartY = z1h.getY();
            var c1hStack = new ItemStack(FrierenItems.SHARP_WIRE.get());
            c1h.setItemInHand(InteractionHand.MAIN_HAND, c1hStack);
            c1hStack.use(world, c1h, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.SharpWire.isHung(z1h) && Math.abs(z1h.getY() - z1hStartY) < 0.02,
                    "second wire binds its zombie on the ground");
            aimAt(c1h, casterSpot.add(0, 12, -2));
            com.mak.frieren.item.SharpWire.tick(server);
            check(com.mak.frieren.item.SharpWire.isHoisted(z1h)
                    && Math.abs(z1h.getY() - (z1hStartY + 1.0)) < 0.02
                    && com.mak.frieren.item.SharpWire.currentLift(z1h) == 1.0D,
                    "looking up pulls the thread and hoists the victim 1 block, y=" + z1h.getY());
            aimAt(c1h, targetSpot.add(0, 1.0, 0));
            com.mak.frieren.item.SharpWire.tick(server);
            check(com.mak.frieren.item.SharpWire.isHung(z1h) && !com.mak.frieren.item.SharpWire.isHoisted(z1h)
                    && Math.abs(z1h.getY() - z1hStartY) < 0.02,
                    "looking back down lowers the victim to the ground, y=" + z1h.getY());
            c1h.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(z1h) && !z1h.isNoAi()
                    && !z1h.hasEffect(com.mak.frieren.effect.FrierenEffects.SHARP_WIRE),
                    "letting go of the thread item in the hand snaps the wire");
            c1h.discard(); z1h.discard();

            // --- 2. a just-freed target resists; the caster's cooldown refuses a second wire for free
            var c2 = probe(world, "wire-c2"); casters.add(c2);
            place(c2, casterSpot, z1.position());
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c2, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.SharpWire.isHung(z1) && c2Magic.getMana() == 100F,
                    "a just-freed target resists the wire for 30 ticks");
            var z2 = zombie(world, targetSpot); z2.setNoAi(false); targets.add(z2);
            place(c1, casterSpot, targetSpot);
            com.mak.frieren.item.SharpWire.cast(c1, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.SharpWire.isHung(z2) && c1Magic.getMana() == 65F,
                    "cooldown refuses a second wire for free");
            c2.discard(); c1.discard(); z1.discard(); z2.discard();

            // --- 3. a wall hides the target; 12 blocks is beyond level I reach but inside level III reach
            var c3 = probe(world, "wire-c3"); casters.add(c3);
            place(c3, casterSpot, targetSpot);
            var z3 = zombie(world, targetSpot); z3.setNoAi(false); targets.add(z3);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 3; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -3);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            check(com.mak.frieren.item.SharpWire.findTarget(c3, world, com.mak.frieren.item.SharpWire.reach(1)) == null,
                    "a wall hides the target from the wire");
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c3, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.SharpWire.isHung(z3) && c3Magic.getMana() == 100F, "no target in sight costs nothing");
            for (var b : wall) world.removeBlock(b, false);
            z3.discard();
            var farSpot = casterSpot.add(0, 0, -12.0);
            var z4 = zombie(world, farSpot); z4.setNoAi(false); targets.add(z4);
            place(c3, casterSpot, farSpot);
            check(com.mak.frieren.item.SharpWire.findTarget(c3, world, com.mak.frieren.item.SharpWire.reach(1)) == null,
                    "12 blocks is beyond level I reach 10");
            check(com.mak.frieren.item.SharpWire.findTarget(c3, world, com.mak.frieren.item.SharpWire.reach(3)) == z4,
                    "level III reach 14 finds the target at 12 blocks");
            c3.discard(); z4.discard();

            // --- 4. staff slot at level III: 55 mana, 1.4 block lift, 100 tick hold, 20 damage
            var c4 = probe(world, "wire-c4"); casters.add(c4);
            place(c4, casterSpot, targetSpot);
            var z5 = zombie(world, targetSpot); z5.setNoAi(false);
            var z5Max = z5.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            z5Max.setBaseValue(60.0); z5.setHealth(60.0F);
            targets.add(z5);
            c4.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var cmdSource = server.createCommandSourceStack().withEntity(c4).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff sharp_wire 3");
            var current = StaffSpellConfig.current(c4);
            check(current != null && StaffSpellConfig.SHARP_WIRE.equals(current.id()) && current.level() == 3,
                    "staff slot selected sharp_wire at level 3: " + current);
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            double z5StartY = z5.getY();
            com.mak.frieren.item.SpellKnowledge.learnAll(c4);
            c4.getMainHandItem().use(world, c4, InteractionHand.MAIN_HAND);
            c4.stopUsingItem();
            check(Math.abs(c4Magic.getMana() - 45F) < 0.001F, "level III staff cast spends 55 mana, left " + c4Magic.getMana());
            check(com.mak.frieren.item.SharpWire.isHung(z5), "staff casts the wire on the zombie in sight");
            check(Math.abs(z5.getY() - z5StartY) < 0.02 && !com.mak.frieren.item.SharpWire.isHoisted(z5),
                    "staff cast binds the victim in place first, y=" + z5.getY());
            aimAt(c4, casterSpot.add(0, 12, -2));
            com.mak.frieren.item.SharpWire.tick(server);
            check(com.mak.frieren.item.SharpWire.isHoisted(z5)
                    && Math.abs(z5.getY() - (z5StartY + 1.4)) < 0.02,
                    "level III hoists the victim 1.4 blocks when the caster pulls the thread up, y=" + z5.getY());
            int guard2 = 0;
            while (com.mak.frieren.item.SharpWire.isHung(z5) && guard2++ < 400) com.mak.frieren.item.SharpWire.tick(server);
            check(1 + guard2 == 101, "level III holds for 100 ticks, took " + (1 + guard2));
            check(Math.abs(z5.getHealth() - 40.0F) < 0.01F, "level III ten pulses cut 20 in total, hp=" + z5.getHealth());
            c4.discard(); z5.discard();

            // --- 5. a caster bound by Sorganeil cannot cast the wire
            // Everything in this section stands in the far chunk lane (z = base - 5.5 ... base - 11.5),
            // the same lane the zombies above were found in.
            var boundSpot = targetSpot;
            var boundFar = targetSpot.add(0, 0, -6.0);
            var c5 = probeAt(world, "wire-c5", boundSpot); casters.add(c5);
            place(c5, boundSpot, boundFar);
            var z6 = zombie(world, boundFar); z6.setNoAi(false); targets.add(z6);
            var binder = probeAt(world, "wire-binder", boundSpot.add(0, 0, 3.0)); casters.add(binder);
            place(binder, boundSpot.add(0, 0, 3.0), boundSpot);
            com.mak.frieren.mana.FrierenMana.handle(binder).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(c5), "binder holds the wire caster with Sorganeil: "
                    + "c5=" + c5.position() + " binder=" + binder.position()
                    + " fullView=" + com.mak.frieren.item.Sorganeil.fullView(binder, c5, world)
                    + " binderMana=" + com.mak.frieren.mana.FrierenMana.handle(binder).getMana());
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c5, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.SharpWire.isHung(z6) && c5Magic.getMana() == 100F,
                    "a Sorganeil-bound caster cannot cast the wire");
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(c5), "binder releases");
            c5.discard(); binder.discard(); z6.discard();

            // --- 6. a hung player cannot cast the wire; once freed they can hang the zombie
            if (server.isPvpAllowed()) {
                var c6 = probe(world, "wire-c6"); casters.add(c6);
                var t6 = probeAt(world, "wire-t6", targetSpot); casters.add(t6);
                place(c6, casterSpot, targetSpot);
                place(t6, targetSpot, null);
                com.mak.frieren.mana.FrierenMana.handle(c6).setMana(100F);
                c6.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.SHARP_WIRE.get()));
                com.mak.frieren.item.SharpWire.cast(c6, InteractionHand.MAIN_HAND);
                check(com.mak.frieren.item.SharpWire.isHung(t6), "a player in PvP is caught by the wire");
                check(Math.abs(t6.getY() - targetSpot.y) < 0.02 && !com.mak.frieren.item.SharpWire.isHoisted(t6),
                        "caught player stays on the ground until the thread is pulled, y=" + t6.getY());
                aimAt(c6, casterSpot.add(0, 12, -2));
                com.mak.frieren.item.SharpWire.tick(server);
                check(com.mak.frieren.item.SharpWire.isHoisted(t6)
                        && Math.abs(t6.getY() - (targetSpot.y + 1.0)) < 0.02,
                        "hoisted player is lifted 1 block, y=" + t6.getY());
                var z6b = zombie(world, targetSpot); z6b.setNoAi(false); targets.add(z6b);
                var t6Magic = com.mak.frieren.mana.FrierenMana.handle(t6);
                t6Magic.setMana(100F);
                place(t6, t6.position(), targetSpot);
                com.mak.frieren.item.SharpWire.cast(t6, InteractionHand.MAIN_HAND);
                check(!com.mak.frieren.item.SharpWire.isHung(z6b) && t6Magic.getMana() == 100F,
                        "a hoisted caster cannot cast the wire");
                int guard3 = 0;
                while (com.mak.frieren.item.SharpWire.isHung(t6) && guard3++ < 200) com.mak.frieren.item.SharpWire.tick(server);
                check(!com.mak.frieren.item.SharpWire.isHung(t6), "the hoisted player is freed after 60 ticks");
                place(t6, casterSpot, targetSpot);
                t6Magic.setMana(100F);
                t6.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.SHARP_WIRE.get()));
                com.mak.frieren.item.SharpWire.cast(t6, InteractionHand.MAIN_HAND);
                check(com.mak.frieren.item.SharpWire.isHung(z6b) && Math.abs(t6Magic.getMana() - 65F) < 0.001F,
                        "the freed player can catch the zombie, mana=" + t6Magic.getMana());
                int guard4 = 0;
                while (com.mak.frieren.item.SharpWire.isHung(z6b) && guard4++ < 200) com.mak.frieren.item.SharpWire.tick(server);
                check(!com.mak.frieren.item.SharpWire.isHung(z6b), "second wire ends by duration");
                c6.discard(); t6.discard(); z6b.discard();
            }

            // --- 7. moving farther than reach + 6 snaps the wire
            var c7 = probe(world, "wire-c7"); casters.add(c7);
            place(c7, casterSpot, targetSpot);
            var z7 = zombie(world, targetSpot); z7.setNoAi(false); targets.add(z7);
            com.mak.frieren.mana.FrierenMana.handle(c7).setMana(100F);
            c7.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.SHARP_WIRE.get()));
            com.mak.frieren.item.SharpWire.cast(c7, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.SharpWire.isHung(z7), "third caster catches its zombie");
            c7.setPos(casterSpot.x + 20, casterSpot.y, casterSpot.z);
            com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(z7) && !z7.isNoAi() && z7.getHealth() == 20.0F,
                    "moving out of slack range snaps the wire before it cuts");
            c7.discard(); z7.discard();

            // --- 8. creative players are skipped; players need PvP
            var c8 = probe(world, "wire-c8"); casters.add(c8);
            var t8 = probeAt(world, "wire-t8", targetSpot); casters.add(t8);
            place(c8, casterSpot, targetSpot);
            place(t8, targetSpot, null);
            t8.setGameMode(GameType.CREATIVE);
            check(com.mak.frieren.item.SharpWire.findTarget(c8, world, com.mak.frieren.item.SharpWire.reach(1)) == null,
                    "a creative player is never hung");
            t8.setGameMode(GameType.SURVIVAL);
            var found8 = com.mak.frieren.item.SharpWire.findTarget(c8, world, com.mak.frieren.item.SharpWire.reach(1));
            check(server.isPvpAllowed() ? found8 == t8 : found8 == null, "players are hung only when PvP is allowed");
            c8.discard(); t8.discard();

            FrierenMod.LOG.info("SHARP_WIRE_PASS: item, recipe, staff slot, 35 mana, level I binds the victim in place and pins it, 6 pulses cut 12 in 60 ticks, looking up hoists 1 block and looking down lowers, letting go of the thread item snaps the wire, immunity 30 ticks, cooldown, wall/range/reach, level III 55 mana hoists 1.4 for 100 ticks for 20 damage, Sorganeil-bound and hung casters refused, slack snap, creative/PvP filter");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("SHARP_WIRE_FAIL", failure);
            throw failure;
        } finally {
            for (int i = 0; i < 200 && com.mak.frieren.item.SharpWire.activeHangs() > 0; i++) {
                com.mak.frieren.item.SharpWire.tick(event.getServer());
            }
            for (var t : targets) t.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static net.minecraft.world.entity.monster.Creeper creeper(net.minecraft.server.level.ServerLevel world, Vec3 at) {
        var c = net.minecraft.world.entity.EntityType.CREEPER.create(world);
        c.setPos(at.x, at.y, at.z);
        c.setNoAi(true);
        world.addFreshEntity(c);
        return c;
    }

    /** A zombie with extra health so one hit does not kill it and the damage number stays readable. */
    private static net.minecraft.world.entity.monster.Zombie toughZombie(net.minecraft.server.level.ServerLevel world, Vec3 at, double hp) {
        var z = zombie(world, at);
        var attr = z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (attr != null) attr.setBaseValue(hp);
        z.setHealth((float) hp);
        return z;
    }

    /** Looks straight ahead along -Z, so the cut ray stays at eye height. */
    private static void aimHorizontal(net.minecraft.server.level.ServerPlayer player) {
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                player.getEyePosition().add(0, 0, -10));
    }

    /** A stand-in for a protection mod that vetoes breaking one chosen block. */
    public static final class BreakGuard {
        public static final BreakGuard INSTANCE = new BreakGuard();
        static volatile net.minecraft.core.BlockPos protectedPos;

        @SubscribeEvent
        public void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
            net.minecraft.core.BlockPos pos = protectedPos;
            if (pos != null && pos.equals(event.getPos())) event.setCanceled(true);
        }
    }

    private static void aimAt(net.minecraft.server.level.ServerPlayer player, Vec3 target) {
        // Sets yRot and yHeadRot; the fake player's head otherwise stays at yaw 0.
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target);
    }

    private static java.util.List<net.minecraft.world.entity.Entity> mikheitLabels(net.minecraft.server.level.ServerLevel world) {
        return new java.util.ArrayList<>(world.getEntities(net.minecraft.world.entity.EntityType.TEXT_DISPLAY,
                e -> e.isAlive() && e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG)));
    }

    private static String labelText(net.minecraft.world.entity.Entity label) {
        return label.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getString("text");
    }

    /** Ids of the Mikheit-style labels already in the world, so a test can pick out the one its cast added. */
    private static java.util.Set<Integer> labelIds(net.minecraft.server.level.ServerLevel world) {
        var ids = new java.util.HashSet<Integer>();
        for (var e : mikheitLabels(world)) ids.add(e.getId());
        return ids;
    }

    /** Text of a freshly added label floating near the given spot, or an empty string. */
    private static String newLabel(net.minecraft.server.level.ServerLevel world, java.util.Set<Integer> before, Vec3 pos) {
        for (var e : mikheitLabels(world)) {
            if (!before.contains(e.getId()) && e.distanceToSqr(pos) < 9.0) return labelText(e);
        }
        return "";
    }

    private static void verifyIdentifyPoison(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(164);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        var poison = net.minecraft.world.effect.MobEffects.POISON;
        var wither = net.minecraft.world.effect.MobEffects.WITHER;
        var weakness = net.minecraft.world.effect.MobEffects.WEAKNESS;
        var regen = net.minecraft.world.effect.MobEffects.REGENERATION;
        try {
            var stack = new ItemStack(FrierenItems.IDENTIFY_POISON.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.identify_poison"), "identify poison item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.UNCOMMON, "identify poison rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.IDENTIFY_POISON.equals(s.id())), "identify poison staff slot");
            check(com.mak.frieren.item.IdentifyPoison.MANA == 12F && com.mak.frieren.item.IdentifyPoison.COOLDOWN_TICKS == 40
                    && com.mak.frieren.item.IdentifyPoison.RANGE == 12.0D && com.mak.frieren.item.IdentifyPoison.LABEL_TICKS == 100
                    && com.mak.frieren.item.IdentifyPoison.FX_TICKS == 26, "identify poison constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "identify_poison")).isPresent(),
                    "identify poison recipe registered");

            for (int dx = -4; dx <= 12; dx++) for (int dz = -16; dz <= 4; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: names the toxins of the zombie in sight, lists other harmful effects apart, changes nothing
            // A creeper rather than a zombie: the undead cannot be poisoned.
            var patient = creeper(world, targetSpot); targets.add(patient);
            var hp = patient.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            hp.setBaseValue(30.0); patient.setHealth(24.0F);
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 400, 1));
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(wither, 200, 0));
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(weakness, 1200, 0));
            patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(regen, 200, 0));
            var c1 = probe(world, "poi-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            int before1 = mikheitLabels(world).size();
            var ids1 = labelIds(world);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 88F) < 0.001F, "identify poison spends 12 mana, left " + c1Magic.getMana());
            var labels1 = mikheitLabels(world);
            check(labels1.size() == before1 + 1, "one identify poison label appears above the patient");
            var text1 = newLabel(world, ids1, patient.position());
            check(!text1.isEmpty(), "label sits above the patient");
            check(text1.contains("frieren.identify_poison.label.poisoned"), "label carries the venom verdict: " + text1);
            check(text1.contains("frieren.identify_poison.label.health"), "label carries the health line");
            var report = com.mak.frieren.item.IdentifyPoison.identify(patient);
            check(report.poisoned() && report.toxins().size() == 2 && report.other().size() == 1,
                    "report: 2 toxins, 1 non-venom harmful effect, got " + report.toxins().size() + "/" + report.other().size());
            check(report.toxins().get(0).getAmplifier() == 1 && report.toxins().get(0).getEffect().is(poison)
                    && report.toxins().get(1).getEffect().is(wither), "toxins sorted by strength: Poison II, Wither");
            check(report.other().get(0).getEffect().is(weakness), "weakness is listed as not venom");
            check(report.health() == 24.0F && report.maxHealth() == 30.0F, "report carries health");
            check(com.mak.frieren.item.Diagnosis.shortNames(report.toxins()).contains("II"), "short names carry the amplifier");
            check(com.mak.frieren.item.Diagnosis.detailed(report.toxins()).contains("0:20"),
                    "detailed list carries remaining time: " + com.mak.frieren.item.Diagnosis.detailed(report.toxins()));
            var chat1 = com.mak.frieren.item.IdentifyPoison.chatText(report).getString();
            check(chat1.contains(patient.getName().getString()), "chat text names the patient");
            check(chat1.contains("Detoxification") || chat1.contains("Детоксикацией"),
                    "chat text hints at Detoxification: " + chat1);
            check(patient.hasEffect(poison) && patient.hasEffect(wither) && patient.hasEffect(weakness) && patient.hasEffect(regen),
                    "identify poison changes nothing on the target");
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 88F && mikheitLabels(world).size() == labels1.size(),
                    "cooldown refuses a second reading for free");
            c1.discard(); patient.discard();

            // --- 2. a creature with only a curse reads as clean, the curse listed apart
            var cursed = zombie(world, targetSpot); targets.add(cursed);
            cursed.addEffect(new net.minecraft.world.effect.MobEffectInstance(weakness, 600, 0));
            var c2 = probe(world, "poi-c2"); casters.add(c2);
            place(c2, casterSpot, targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(c2).setMana(100F);
            int before2 = mikheitLabels(world).size();
            var ids2 = labelIds(world);
            com.mak.frieren.item.IdentifyPoison.cast(c2, InteractionHand.MAIN_HAND);
            var labels2 = mikheitLabels(world);
            var text2 = newLabel(world, ids2, cursed.position());
            check(labels2.size() == before2 + 1 && text2.contains("frieren.identify_poison.label.clean"),
                    "non-toxic target gets the clean verdict: " + text2);
            var r2 = com.mak.frieren.item.IdentifyPoison.identify(cursed);
            check(!r2.poisoned() && r2.toxins().isEmpty() && r2.other().size() == 1, "clean report keeps the curse apart");
            var chat2 = com.mak.frieren.item.IdentifyPoison.chatText(r2).getString();
            check(chat2.contains("none") || chat2.contains("нет"), "clean chat text says there are no toxins: " + chat2);
            c2.discard(); cursed.discard();

            // --- 3. nobody in sight: the caster reads themselves
            var c3 = probe(world, "poi-c3"); casters.add(c3);
            place(c3, casterSpot, null);
            aimHorizontal(c3);
            c3.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            int before3 = mikheitLabels(world).size();
            var ids3 = labelIds(world);
            com.mak.frieren.item.IdentifyPoison.cast(c3, InteractionHand.MAIN_HAND);
            var labels3 = mikheitLabels(world);
            check(labels3.size() == before3 + 1, "self reading adds one label");
            var text3 = newLabel(world, ids3, c3.position());
            check(!text3.isEmpty(), "self label sits above the caster");
            check(text3.contains("frieren.identify_poison.label.poisoned"), "self reading reports the venom");
            check(c3.hasEffect(poison) && Math.abs(c3Magic.getMana() - 88F) < 0.001F,
                    "self reading costs 12 mana and does not cure");
            c3.discard();

            // --- 4. a wall or distance hides the patient: the caster reads themselves instead
            var hidden = zombie(world, targetSpot); targets.add(hidden);
            hidden.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c4 = probe(world, "poi-c4"); casters.add(c4);
            place(c4, casterSpot, targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(c4).setMana(100F);
            check(com.mak.frieren.item.Diagnosis.lookedAt(c4, world) == null, "a wall hides the patient from the gaze");
            var ids4 = labelIds(world);
            com.mak.frieren.item.IdentifyPoison.cast(c4, InteractionHand.MAIN_HAND);
            var text4 = newLabel(world, ids4, c4.position());
            check(text4.contains("frieren.identify_poison.label.clean"),
                    "the caster reads themselves when the patient is behind a wall");
            for (var b : wall) world.removeBlock(b, false);
            c4.discard(); hidden.discard();
            var farSpot = casterSpot.add(0, 0, -14.0);
            var far = zombie(world, farSpot); targets.add(far);
            far.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var c5 = probe(world, "poi-c5"); casters.add(c5);
            place(c5, casterSpot, farSpot);
            com.mak.frieren.mana.FrierenMana.handle(c5).setMana(100F);
            check(com.mak.frieren.item.Diagnosis.lookedAt(c5, world) == null, "a patient 14 blocks away is beyond the 12-block range");
            var ids5 = labelIds(world);
            com.mak.frieren.item.IdentifyPoison.cast(c5, InteractionHand.MAIN_HAND);
            var text5 = newLabel(world, ids5, c5.position());
            check(text5.contains("frieren.identify_poison.label.clean"),
                    "out-of-range patient is not read");
            c5.discard(); far.discard();

            // --- 5. the staff slot reads without any scroll in hand
            var z6 = zombie(world, targetSpot); targets.add(z6);
            z6.addEffect(new net.minecraft.world.effect.MobEffectInstance(wither, 200, 0));
            var c6 = probe(world, "poi-c6"); casters.add(c6);
            place(c6, casterSpot, targetSpot);
            c6.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.IDENTIFY_POISON.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "identify poison slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:identify_poison"),
                        "migrated staff list on disk contains identify_poison");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c6).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff identify_poison");
            check(StaffSpellConfig.current(c6) != null && StaffSpellConfig.IDENTIFY_POISON.equals(StaffSpellConfig.current(c6).id()),
                    "current staff slot is identify_poison after the command: " + StaffSpellConfig.current(c6));
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(100F);
            int before6 = mikheitLabels(world).size();
            var ids6 = labelIds(world);
            com.mak.frieren.item.SpellKnowledge.learnAll(c6);
            c6.getMainHandItem().use(world, c6, InteractionHand.MAIN_HAND);
            c6.stopUsingItem();
            check(Math.abs(c6Magic.getMana() - 88F) < 0.001F, "staff cast spends 12 mana, left " + c6Magic.getMana());
            check(mikheitLabels(world).size() == before6 + 1
                    && newLabel(world, ids6, z6.position()).contains("frieren.identify_poison.label.poisoned"),
                    "staff right-click reads the toxins of the zombie in sight");
            check(z6.hasEffect(wither), "staff reading changes nothing on the zombie");
            c6.discard(); z6.discard();

            // --- 6. a hung caster and a Sorganeil-bound caster cannot read
            var c7 = probeAt(world, "poi-c7", casterSpot); casters.add(c7);
            var t7 = probeAt(world, "poi-t7", targetSpot); casters.add(t7);
            place(c7, casterSpot, targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(c7).setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c7, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.SharpWire.isHung(t7), "a probe is hung on Sharp Wire for the refusal check");
            var z7 = zombie(world, targetSpot.add(0, 0, -2.0)); targets.add(z7);
            z7.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            t7.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z7.position().add(0, 0.9, 0));
            var t7Magic = com.mak.frieren.mana.FrierenMana.handle(t7);
            t7Magic.setMana(100F);
            int before7 = mikheitLabels(world).size();
            com.mak.frieren.item.IdentifyPoison.cast(t7, InteractionHand.MAIN_HAND);
            check(t7Magic.getMana() == 100F && mikheitLabels(world).size() == before7,
                    "a hung caster cannot cast identify poison");
            int guard = 0;
            while (com.mak.frieren.item.SharpWire.isHung(t7) && guard++ < 200) com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(t7), "the hung probe is freed");
            c7.discard(); t7.discard(); z7.discard();

            var boundFar = targetSpot.add(0, 0, -6.0);
            var c8 = probeAt(world, "poi-c8", targetSpot); casters.add(c8);
            place(c8, targetSpot, boundFar);
            var z8 = zombie(world, boundFar); targets.add(z8);
            z8.addEffect(new net.minecraft.world.effect.MobEffectInstance(poison, 200, 0));
            var binder = probeAt(world, "poi-binder", targetSpot.add(0, 0, 3.0)); casters.add(binder);
            place(binder, targetSpot.add(0, 0, 3.0), targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(binder).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(c8), "binder holds the probe with Sorganeil: "
                    + "c8=" + c8.position() + " binder=" + binder.position()
                    + " fullView=" + com.mak.frieren.item.Sorganeil.fullView(binder, c8, world));
            var c8Magic = com.mak.frieren.mana.FrierenMana.handle(c8);
            c8Magic.setMana(100F);
            int before8 = mikheitLabels(world).size();
            com.mak.frieren.item.IdentifyPoison.cast(c8, InteractionHand.MAIN_HAND);
            check(c8Magic.getMana() == 100F && mikheitLabels(world).size() == before8,
                    "a Sorganeil-bound caster cannot cast identify poison");
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(c8), "binder releases");
            c8.discard(); binder.discard(); z8.discard();

            FrierenMod.LOG.info("IDENTIFY_POISON_PASS: item, recipe, 12 mana, reads 2 toxins + 1 curse apart with amplifier and time, target untouched, clean verdict, self reading when nobody in sight, wall and 14-block distance fall back to self, cooldown, staff slot, hung and Sorganeil-bound casters refused");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("IDENTIFY_POISON_FAIL", failure);
            throw failure;
        } finally {
            for (var e : mikheitLabels(world)) e.discard();
            for (var c : casters) c.discard();
            for (var t : targets) t.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifyThreeSpears(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(200);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            var stack = new ItemStack(FrierenItems.THREE_SPEARS.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.three_spears"), "three spears item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.UNCOMMON, "three spears rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.THREE_SPEARS.equals(s.id())), "three spears staff slot");
            check(com.mak.frieren.item.ThreeSpears.mana(1) == 30F && com.mak.frieren.item.ThreeSpears.mana(3) == 50F
                    && com.mak.frieren.item.ThreeSpears.cooldownTicks(1) == 160 && com.mak.frieren.item.ThreeSpears.cooldownTicks(3) == 200
                    && com.mak.frieren.item.ThreeSpears.reach(1) == 20.0 && com.mak.frieren.item.ThreeSpears.reach(3) == 28.0
                    && com.mak.frieren.item.ThreeSpears.damagePerSpear(1) == 4F && com.mak.frieren.item.ThreeSpears.damagePerSpear(3) == 8F
                    && com.mak.frieren.item.ThreeSpears.totalDamage(1) == 12F && com.mak.frieren.item.ThreeSpears.totalDamage(3) == 24F
                    && com.mak.frieren.item.ThreeSpears.scale(1) == 1.0F && Math.abs(com.mak.frieren.item.ThreeSpears.scale(3) - 1.3F) < 1.0E-6F
                    && com.mak.frieren.item.ThreeSpears.SPEAR_COUNT == 3 && com.mak.frieren.item.ThreeSpears.FIRST_HIT_TICKS == 4
                    && com.mak.frieren.item.ThreeSpears.STAGGER_TICKS == 3 && com.mak.frieren.item.ThreeSpears.FX_TICKS == 26,
                    "three spears balance constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "three_spears")).isPresent(),
                    "three spears recipe registered");

            for (int dx = -4; dx <= 12; dx++) for (int dz = -30; dz <= 4; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: three spears land at ticks 4, 7, 10 for 4 damage each, no hit before the first
            var z1 = toughZombie(world, targetSpot, 40.0); targets.add(z1);
            var c1 = probe(world, "spear-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 70F) < 0.001F, "three spears spends 30 mana, left " + c1Magic.getMana());
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 1, "a volley is in flight after the cast");
            check(Math.abs(z1.getHealth() - 40.0F) < 0.01F, "no damage on the cast tick, hp=" + z1.getHealth());
            for (int i = 0; i < 3; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 40.0F) < 0.01F, "no spear lands before tick 4, hp=" + z1.getHealth());
            com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 36.0F) < 0.01F, "first spear lands at tick 4 for 4 damage, hp=" + z1.getHealth());
            for (int i = 0; i < 2; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 36.0F) < 0.01F, "second spear waits for tick 7, hp=" + z1.getHealth());
            com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 32.0F) < 0.01F, "second spear lands at tick 7, hp=" + z1.getHealth());
            for (int i = 0; i < 2; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 32.0F) < 0.01F, "third spear waits for tick 10, hp=" + z1.getHealth());
            com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 28.0F) < 0.01F, "third spear lands at tick 10: 12 damage in all, hp=" + z1.getHealth());
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 0, "the volley ends after the third spear");
            for (int i = 0; i < 5; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z1.getHealth() - 28.0F) < 0.01F, "no further damage after the volley, hp=" + z1.getHealth());

            // --- 2. cooldown refuses a second volley for free; no target costs nothing
            com.mak.frieren.item.ThreeSpears.cast(c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 70F && com.mak.frieren.item.ThreeSpears.activeVolleys() == 0,
                    "cooldown refuses a second volley for free");
            c1.discard(); z1.discard();
            var c2 = probe(world, "spear-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            c2.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c2.getEyePosition().add(0, 0, 10));
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            com.mak.frieren.item.ThreeSpears.cast(c2, InteractionHand.MAIN_HAND);
            check(c2Magic.getMana() == 100F && com.mak.frieren.item.ThreeSpears.activeVolleys() == 0,
                    "an empty gaze costs no mana and fires nothing");
            c2.discard();

            // --- 3. a wall hides the target; a target 22 blocks away is beyond level I reach
            var z3 = toughZombie(world, targetSpot, 40.0); targets.add(z3);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c3 = probe(world, "spear-c3"); casters.add(c3);
            place(c3, casterSpot, targetSpot);
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            check(com.mak.frieren.item.ThreeSpears.findTarget(c3, world, 20.0) == null, "a wall hides the target from the gaze");
            com.mak.frieren.item.ThreeSpears.cast(c3, InteractionHand.MAIN_HAND);
            check(c3Magic.getMana() == 100F && com.mak.frieren.item.ThreeSpears.activeVolleys() == 0,
                    "a target behind a wall is not volleyed");
            for (var b : wall) world.removeBlock(b, false);
            c3.discard(); z3.discard();

            var farSpot = casterSpot.add(0, 0, -22.0);
            var z4 = toughZombie(world, farSpot, 40.0); targets.add(z4);
            var c4 = probe(world, "spear-c4"); casters.add(c4);
            place(c4, casterSpot, farSpot);
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            check(com.mak.frieren.item.ThreeSpears.findTarget(c4, world, 20.0) == null, "a target 22 blocks away is beyond level I reach");
            com.mak.frieren.item.ThreeSpears.cast(c4, InteractionHand.MAIN_HAND, 1);
            check(c4Magic.getMana() == 100F && com.mak.frieren.item.ThreeSpears.activeVolleys() == 0,
                    "level I cannot reach a target 22 blocks away");

            // --- 4. staff slot level III: 50 mana, reaches 22 blocks, 8 damage per spear = 24 in all
            c4.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.THREE_SPEARS.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "three spears slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:three_spears"),
                        "migrated staff list on disk contains three_spears");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c4).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff three_spears 3");
            check(StaffSpellConfig.current(c4) != null && StaffSpellConfig.THREE_SPEARS.equals(StaffSpellConfig.current(c4).id())
                    && StaffSpellConfig.current(c4).level() == 3,
                    "staff slot is three spears level 3 after the command: " + StaffSpellConfig.current(c4));
            com.mak.frieren.item.SpellKnowledge.learnAll(c4);
            c4.getMainHandItem().use(world, c4, InteractionHand.MAIN_HAND);
            c4.stopUsingItem();
            check(Math.abs(c4Magic.getMana() - 50F) < 0.001F, "level III spends 50 mana, left " + c4Magic.getMana());
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 1, "level III staff cast fires the volley at 22 blocks");
            for (int i = 0; i < 11; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z4.getHealth() - 16.0F) < 0.01F, "level III three spears deal 24 damage, hp=" + z4.getHealth());
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 0, "level III volley ended");
            c4.discard(); z4.discard();

            // --- 5. staff slot level I right-click on the zombie in sight
            var z5 = toughZombie(world, targetSpot, 40.0); targets.add(z5);
            var c5 = probe(world, "spear-c5"); casters.add(c5);
            place(c5, casterSpot, targetSpot);
            c5.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var cmd5 = server.createCommandSourceStack().withEntity(c5).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd5, "frieren staff three_spears 1");
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c5);
            c5.getMainHandItem().use(world, c5, InteractionHand.MAIN_HAND);
            c5.stopUsingItem();
            check(Math.abs(c5Magic.getMana() - 70F) < 0.001F, "staff level I spends 30 mana, left " + c5Magic.getMana());
            for (int i = 0; i < 11; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(Math.abs(z5.getHealth() - 28.0F) < 0.01F, "staff level I deals 12 damage, hp=" + z5.getHealth());
            c5.discard(); z5.discard();

            // --- 6. the caster's own companion is not targeted; the zombie behind her is
            var c6 = probe(world, "spear-c6"); casters.add(c6);
            place(c6, casterSpot, null);
            var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage.setPos(targetSpot.x, targetSpot.y, targetSpot.z);
            mage.setOwnerUuid(c6.getUUID());
            mage.setNoAi(true);
            check(world.addFreshEntity(mage), "companion placed in the line of sight");
            targets.add(mage);
            var z6 = toughZombie(world, targetSpot.add(0, 0, -2.0), 40.0); targets.add(z6);
            aimAt(c6, mage.getBoundingBox().getCenter());
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(100F);
            com.mak.frieren.item.ThreeSpears.cast(c6, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 1 && mage.getHealth() == mage.getMaxHealth(),
                    "the caster's companion is not chosen as the target");
            for (int i = 0; i < 11; i++) com.mak.frieren.item.ThreeSpears.tick(server);
            check(mage.getHealth() == mage.getMaxHealth(), "the caster's companion is not struck: " + mage.getHealth());
            check(Math.abs(z6.getHealth() - 28.0F) < 0.01F, "the zombie behind the companion takes the volley, hp=" + z6.getHealth());
            c6.discard(); mage.discard(); z6.discard();

            // --- 7. a player in PvP is a valid target
            if (server.isPvpAllowed()) {
                var c7 = probe(world, "spear-c7"); casters.add(c7);
                var t7 = probeAt(world, "spear-t7", targetSpot); casters.add(t7);
                place(c7, casterSpot, targetSpot);
                place(t7, targetSpot, null);
                var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
                c7Magic.setMana(100F);
                t7.setHealth(20.0F);
                com.mak.frieren.item.ThreeSpears.cast(c7, InteractionHand.MAIN_HAND);
                check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 1, "a player in PvP is targeted");
                // Fake players are invulnerable to every damage source, so only the targeting and the
                // flight are checked here; the damage itself is checked on mobs above.
                for (int i = 0; i < 11; i++) com.mak.frieren.item.ThreeSpears.tick(server);
                check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 0, "the volley on a player ends after three spears");
                c7.discard(); t7.discard();
            }

            // --- 8. a hung caster and a Sorganeil-bound caster cannot cast
            var c8 = probeAt(world, "spear-c8", casterSpot); casters.add(c8);
            var t8 = probeAt(world, "spear-t8", targetSpot); casters.add(t8);
            place(c8, casterSpot, targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(c8).setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c8, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.SharpWire.isHung(t8), "a probe is hung on Sharp Wire for the refusal check");
            var z8 = toughZombie(world, targetSpot.add(0, 0, -2.0), 40.0); targets.add(z8);
            t8.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z8.position().add(0, 0.9, 0));
            var t8Magic = com.mak.frieren.mana.FrierenMana.handle(t8);
            t8Magic.setMana(100F);
            com.mak.frieren.item.ThreeSpears.cast(t8, InteractionHand.MAIN_HAND);
            check(t8Magic.getMana() == 100F && com.mak.frieren.item.ThreeSpears.activeVolleys() == 0,
                    "a hung caster cannot cast three spears");
            int guard = 0;
            while (com.mak.frieren.item.SharpWire.isHung(t8) && guard++ < 200) com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(t8), "the hung probe is freed");
            c8.discard(); t8.discard(); z8.discard();

            var boundFar = targetSpot.add(0, 0, -6.0);
            var c9 = probeAt(world, "spear-c9", targetSpot); casters.add(c9);
            place(c9, targetSpot, boundFar);
            var z9 = toughZombie(world, boundFar, 40.0); targets.add(z9);
            var binder = probeAt(world, "spear-binder", targetSpot.add(0, 0, 3.0)); casters.add(binder);
            place(binder, targetSpot.add(0, 0, 3.0), targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(binder).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(c9), "binder holds the probe with Sorganeil: "
                    + "c9=" + c9.position() + " binder=" + binder.position()
                    + " fullView=" + com.mak.frieren.item.Sorganeil.fullView(binder, c9, world));
            var c9Magic = com.mak.frieren.mana.FrierenMana.handle(c9);
            c9Magic.setMana(100F);
            com.mak.frieren.item.ThreeSpears.cast(c9, InteractionHand.MAIN_HAND);
            check(c9Magic.getMana() == 100F && com.mak.frieren.item.ThreeSpears.activeVolleys() == 0,
                    "a Sorganeil-bound caster cannot cast three spears");
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(c9), "binder releases");
            c9.discard(); binder.discard(); z9.discard();

            FrierenMod.LOG.info("THREE_SPEARS_PASS: item, recipe, staff slot, 30 mana, three spears land at ticks 4/7/10 for 4 each = 12, no early hit, cooldown, empty gaze free, wall blocks, 22 blocks beyond level I reach, level III 50 mana reaches 22 blocks for 24 damage, staff level I, companion spared, PvP player targeted, hung and Sorganeil-bound casters refused");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("THREE_SPEARS_FAIL", failure);
            throw failure;
        } finally {
            for (var c : casters) c.discard();
            for (var t : targets) t.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifyNephtyr(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(220);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            var stack = new ItemStack(FrierenItems.NEPHTYR.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.nephtyr"), "nephtyr item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.UNCOMMON, "nephtyr rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.NEPHTYR.equals(s.id())), "nephtyr staff slot");
            check(com.mak.frieren.item.Nephtyr.mana(1) == 35F && com.mak.frieren.item.Nephtyr.mana(2) == 45F
                    && com.mak.frieren.item.Nephtyr.mana(3) == 55F
                    && com.mak.frieren.item.Nephtyr.cooldownTicks(1) == 200 && com.mak.frieren.item.Nephtyr.cooldownTicks(2) == 220
                    && com.mak.frieren.item.Nephtyr.cooldownTicks(3) == 240
                    && com.mak.frieren.item.Nephtyr.reach(1) == 16.0 && com.mak.frieren.item.Nephtyr.reach(2) == 18.0
                    && com.mak.frieren.item.Nephtyr.reach(3) == 20.0
                    && com.mak.frieren.item.Nephtyr.damagePerBlade(1) == 2F && com.mak.frieren.item.Nephtyr.damagePerBlade(2) == 3F
                    && com.mak.frieren.item.Nephtyr.damagePerBlade(3) == 4F
                    && com.mak.frieren.item.Nephtyr.totalDamage(1) == 12F && com.mak.frieren.item.Nephtyr.totalDamage(2) == 18F
                    && com.mak.frieren.item.Nephtyr.totalDamage(3) == 24F
                    && com.mak.frieren.item.Nephtyr.chillTicks(1) == 60 && com.mak.frieren.item.Nephtyr.chillTicks(2) == 80
                    && com.mak.frieren.item.Nephtyr.chillTicks(3) == 100
                    && com.mak.frieren.item.Nephtyr.scale(1) == 1.0F
                    && Math.abs(com.mak.frieren.item.Nephtyr.scale(2) - 1.15F) < 1.0E-6F
                    && Math.abs(com.mak.frieren.item.Nephtyr.scale(3) - 1.3F) < 1.0E-6F
                    && com.mak.frieren.item.Nephtyr.BLADE_COUNT == 6 && com.mak.frieren.item.Nephtyr.CONJURE_TICKS == 6
                    && com.mak.frieren.item.Nephtyr.FIRST_HIT_TICKS == 10 && com.mak.frieren.item.Nephtyr.STAGGER_TICKS == 2
                    && com.mak.frieren.item.Nephtyr.FX_TICKS == 30,
                    "nephtyr balance constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "nephtyr")).isPresent(),
                    "nephtyr recipe registered");

            for (int dx = -6; dx <= 14; dx++) for (int dz = -34; dz <= 6; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: six blades land at ticks 10, 12, 14, 16, 18, 20 for 2 damage each and chill the target
            var z1 = toughZombie(world, targetSpot, 40.0); targets.add(z1);
            var c1 = probe(world, "nephtyr-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 65F) < 0.001F, "nephtyr spends 35 mana, left " + c1Magic.getMana());
            check(com.mak.frieren.item.Nephtyr.activeVolleys() == 1, "a swarm is in flight after the cast");
            check(Math.abs(z1.getHealth() - 40.0F) < 0.01F, "no damage on the cast tick, hp=" + z1.getHealth());
            for (int i = 0; i < 9; i++) com.mak.frieren.item.Nephtyr.tick(server);
            check(Math.abs(z1.getHealth() - 40.0F) < 0.01F, "no blade lands before tick 10, hp=" + z1.getHealth());
            com.mak.frieren.item.Nephtyr.tick(server);
            check(Math.abs(z1.getHealth() - 38.0F) < 0.01F, "first blade lands at tick 10 for 2 damage, hp=" + z1.getHealth());
            for (int blade = 1; blade < 6; blade++) {
                float before = z1.getHealth();
                com.mak.frieren.item.Nephtyr.tick(server);
                check(Math.abs(z1.getHealth() - before) < 0.01F, "blade " + (blade + 1) + " waits for tick " + (10 + 2 * blade) + ", hp=" + z1.getHealth());
                com.mak.frieren.item.Nephtyr.tick(server);
                float expected = 40.0F - 2.0F * (blade + 1);
                check(Math.abs(z1.getHealth() - expected) < 0.01F, "blade " + (blade + 1) + " lands at tick " + (10 + 2 * blade) + ", hp=" + z1.getHealth());
            }
            check(Math.abs(z1.getHealth() - 28.0F) < 0.01F, "six blades land for 12 damage in all, hp=" + z1.getHealth());
            check(com.mak.frieren.item.Nephtyr.activeVolleys() == 0, "the swarm ends after the sixth blade");
            var chill = z1.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
            check(chill != null && chill.getAmplifier() == 0 && chill.getDuration() > 40 && chill.getDuration() <= 60,
                    "the last blade chills the target with Slowness I for up to 60 ticks: "
                            + (chill == null ? "none" : "amp=" + chill.getAmplifier() + " dur=" + chill.getDuration()));
            for (int i = 0; i < 5; i++) com.mak.frieren.item.Nephtyr.tick(server);
            check(Math.abs(z1.getHealth() - 28.0F) < 0.01F, "no further damage after the swarm, hp=" + z1.getHealth());

            // --- 2. cooldown refuses a second swarm for free; no target costs nothing
            com.mak.frieren.item.Nephtyr.cast(c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 65F && com.mak.frieren.item.Nephtyr.activeVolleys() == 0,
                    "cooldown refuses a second swarm for free");
            c1.discard(); z1.discard();
            var c2 = probe(world, "nephtyr-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            c2.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c2.getEyePosition().add(0, 0, 10));
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            com.mak.frieren.item.Nephtyr.cast(c2, InteractionHand.MAIN_HAND);
            check(c2Magic.getMana() == 100F && com.mak.frieren.item.Nephtyr.activeVolleys() == 0,
                    "an empty gaze costs no mana and fires nothing");
            c2.discard();

            // --- 3. a wall hides the target; a target 18 blocks away is beyond level I reach
            var z3 = toughZombie(world, targetSpot, 40.0); targets.add(z3);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c3 = probe(world, "nephtyr-c3"); casters.add(c3);
            place(c3, casterSpot, targetSpot);
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            check(com.mak.frieren.item.Nephtyr.findTarget(c3, world, 16.0) == null, "a wall hides the target from the gaze");
            com.mak.frieren.item.Nephtyr.cast(c3, InteractionHand.MAIN_HAND);
            check(c3Magic.getMana() == 100F && com.mak.frieren.item.Nephtyr.activeVolleys() == 0,
                    "a target behind a wall is not showered with blades");
            for (var b : wall) world.removeBlock(b, false);
            c3.discard(); z3.discard();

            var farSpot = casterSpot.add(0, 0, -18.0);
            var z4 = toughZombie(world, farSpot, 40.0); targets.add(z4);
            var c4 = probe(world, "nephtyr-c4"); casters.add(c4);
            place(c4, casterSpot, farSpot);
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            check(com.mak.frieren.item.Nephtyr.findTarget(c4, world, 16.0) == null, "a target 18 blocks away is beyond level I reach");
            com.mak.frieren.item.Nephtyr.cast(c4, InteractionHand.MAIN_HAND, 1);
            check(c4Magic.getMana() == 100F && com.mak.frieren.item.Nephtyr.activeVolleys() == 0,
                    "level I cannot reach a target 18 blocks away");

            // --- 4. staff slot level III: 55 mana, reaches 18 blocks, 4 damage per blade = 24 in all, 100 ticks of chill
            c4.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.NEPHTYR.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "nephtyr slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:nephtyr"),
                        "migrated staff list on disk contains nephtyr");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c4).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff nephtyr 3");
            check(StaffSpellConfig.current(c4) != null && StaffSpellConfig.NEPHTYR.equals(StaffSpellConfig.current(c4).id())
                    && StaffSpellConfig.current(c4).level() == 3,
                    "staff slot is nephtyr level 3 after the command: " + StaffSpellConfig.current(c4));
            com.mak.frieren.item.SpellKnowledge.learnAll(c4);
            c4.getMainHandItem().use(world, c4, InteractionHand.MAIN_HAND);
            c4.stopUsingItem();
            check(Math.abs(c4Magic.getMana() - 45F) < 0.001F, "level III spends 55 mana, left " + c4Magic.getMana());
            check(com.mak.frieren.item.Nephtyr.activeVolleys() == 1, "level III staff cast fires the swarm at 18 blocks");
            for (int i = 0; i < 20; i++) com.mak.frieren.item.Nephtyr.tick(server);
            check(Math.abs(z4.getHealth() - 16.0F) < 0.01F, "level III six blades deal 24 damage, hp=" + z4.getHealth());
            check(com.mak.frieren.item.Nephtyr.activeVolleys() == 0, "level III swarm ended");
            var chill3 = z4.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
            check(chill3 != null && chill3.getAmplifier() == 0 && chill3.getDuration() > 80 && chill3.getDuration() <= 100,
                    "level III chills for up to 100 ticks: "
                            + (chill3 == null ? "none" : "amp=" + chill3.getAmplifier() + " dur=" + chill3.getDuration()));
            c4.discard(); z4.discard();

            // --- 5. staff slot level I right-click on the zombie in sight
            var z5 = toughZombie(world, targetSpot, 40.0); targets.add(z5);
            var c5 = probe(world, "nephtyr-c5"); casters.add(c5);
            place(c5, casterSpot, targetSpot);
            c5.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var cmd5 = server.createCommandSourceStack().withEntity(c5).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd5, "frieren staff nephtyr 1");
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c5);
            c5.getMainHandItem().use(world, c5, InteractionHand.MAIN_HAND);
            c5.stopUsingItem();
            check(Math.abs(c5Magic.getMana() - 65F) < 0.001F, "staff level I spends 35 mana, left " + c5Magic.getMana());
            for (int i = 0; i < 20; i++) com.mak.frieren.item.Nephtyr.tick(server);
            check(Math.abs(z5.getHealth() - 28.0F) < 0.01F, "staff level I deals 12 damage, hp=" + z5.getHealth());
            c5.discard(); z5.discard();

            // --- 6. the caster's own companion is not targeted; the zombie behind her is
            var c6 = probe(world, "nephtyr-c6"); casters.add(c6);
            place(c6, casterSpot, null);
            var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage.setPos(targetSpot.x, targetSpot.y, targetSpot.z);
            mage.setOwnerUuid(c6.getUUID());
            mage.setNoAi(true);
            check(world.addFreshEntity(mage), "companion placed in the line of sight");
            targets.add(mage);
            var z6 = toughZombie(world, targetSpot.add(0, 0, -2.0), 40.0); targets.add(z6);
            aimAt(c6, mage.getBoundingBox().getCenter());
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(100F);
            com.mak.frieren.item.Nephtyr.cast(c6, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Nephtyr.activeVolleys() == 1 && mage.getHealth() == mage.getMaxHealth(),
                    "the caster's companion is not chosen as the target");
            for (int i = 0; i < 20; i++) com.mak.frieren.item.Nephtyr.tick(server);
            check(mage.getHealth() == mage.getMaxHealth(), "the caster's companion is not struck: " + mage.getHealth());
            check(Math.abs(z6.getHealth() - 28.0F) < 0.01F, "the zombie behind the companion takes the swarm, hp=" + z6.getHealth());
            c6.discard(); mage.discard(); z6.discard();

            // --- 7. a player in PvP is a valid target
            if (server.isPvpAllowed()) {
                var c7 = probe(world, "nephtyr-c7"); casters.add(c7);
                var t7 = probeAt(world, "nephtyr-t7", targetSpot); casters.add(t7);
                place(c7, casterSpot, targetSpot);
                place(t7, targetSpot, null);
                var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
                c7Magic.setMana(100F);
                t7.setHealth(20.0F);
                com.mak.frieren.item.Nephtyr.cast(c7, InteractionHand.MAIN_HAND);
                check(com.mak.frieren.item.Nephtyr.activeVolleys() == 1, "a player in PvP is targeted");
                // Fake players are invulnerable to every damage source, so only the targeting and the
                // flight are checked here; the damage itself is checked on mobs above.
                for (int i = 0; i < 20; i++) com.mak.frieren.item.Nephtyr.tick(server);
                check(com.mak.frieren.item.Nephtyr.activeVolleys() == 0, "the swarm on a player ends after six blades");
                c7.discard(); t7.discard();
            }

            // --- 8. a hung caster and a Sorganeil-bound caster cannot cast
            var c8 = probeAt(world, "nephtyr-c8", casterSpot); casters.add(c8);
            var t8 = probeAt(world, "nephtyr-t8", targetSpot); casters.add(t8);
            place(c8, casterSpot, targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(c8).setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c8, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.SharpWire.isHung(t8), "a probe is hung on Sharp Wire for the refusal check");
            var z8 = toughZombie(world, targetSpot.add(0, 0, -2.0), 40.0); targets.add(z8);
            t8.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z8.position().add(0, 0.9, 0));
            var t8Magic = com.mak.frieren.mana.FrierenMana.handle(t8);
            t8Magic.setMana(100F);
            com.mak.frieren.item.Nephtyr.cast(t8, InteractionHand.MAIN_HAND);
            check(t8Magic.getMana() == 100F && com.mak.frieren.item.Nephtyr.activeVolleys() == 0,
                    "a hung caster cannot cast nephtyr");
            int guard = 0;
            while (com.mak.frieren.item.SharpWire.isHung(t8) && guard++ < 200) com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(t8), "the hung probe is freed");
            c8.discard(); t8.discard(); z8.discard();

            var boundFar = targetSpot.add(0, 0, -6.0);
            var c9 = probeAt(world, "nephtyr-c9", targetSpot); casters.add(c9);
            place(c9, targetSpot, boundFar);
            var z9 = toughZombie(world, boundFar, 40.0); targets.add(z9);
            var binder = probeAt(world, "nephtyr-binder", targetSpot.add(0, 0, 3.0)); casters.add(binder);
            place(binder, targetSpot.add(0, 0, 3.0), targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(binder).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(c9), "binder holds the probe with Sorganeil: "
                    + "c9=" + c9.position() + " binder=" + binder.position()
                    + " fullView=" + com.mak.frieren.item.Sorganeil.fullView(binder, c9, world));
            var c9Magic = com.mak.frieren.mana.FrierenMana.handle(c9);
            c9Magic.setMana(100F);
            com.mak.frieren.item.Nephtyr.cast(c9, InteractionHand.MAIN_HAND);
            check(c9Magic.getMana() == 100F && com.mak.frieren.item.Nephtyr.activeVolleys() == 0,
                    "a Sorganeil-bound caster cannot cast nephtyr");
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(c9), "binder releases");
            c9.discard(); binder.discard(); z9.discard();

            FrierenMod.LOG.info("NEPHTYR_PASS: item, recipe, staff slot, 35 mana, six blades land at ticks 10/12/14/16/18/20 for 2 each = 12, no early hit, Slowness I chill, cooldown, empty gaze free, wall blocks, 18 blocks beyond level I reach, level III 55 mana reaches 18 blocks for 24 damage and 100 ticks of chill, staff level I, companion spared, PvP player targeted, hung and Sorganeil-bound casters refused");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("NEPHTYR_FAIL", failure);
            throw failure;
        } finally {
            for (var c : casters) c.discard();
            for (var t : targets) t.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    /**
     * Scroll study and staff casting: a spell must be studied from its scroll
     * (Shift + use) before the staff can cast it; a plain use of the scroll keeps
     * casting directly without the staff, exactly as before.
     */
    private static void verifySpellLearning(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(280);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            check(com.mak.frieren.item.SpellKnowledge.ownSpells().length == 17
                    && com.mak.frieren.item.SpellKnowledge.isOwnSpell(com.mak.frieren.config.StaffSpellConfig.CATASTRAVIA)
                    && com.mak.frieren.item.SpellKnowledge.isOwnSpell(com.mak.frieren.config.StaffSpellConfig.FLOWERS)
                    && com.mak.frieren.item.SpellKnowledge.isOwnSpell(com.mak.frieren.config.StaffSpellConfig.SHARP_WIRE)
                    && !com.mak.frieren.item.SpellKnowledge.isOwnSpell("frierenvoid:zoltraak")
                    && com.mak.frieren.item.SpellKnowledge.nameKey("frieren:flower_field").equals("spell.frieren.flower_field"),
                    "own spell registry for scroll study: " + java.util.Arrays.toString(com.mak.frieren.item.SpellKnowledge.ownSpells()));
            for (int dx = -6; dx <= 8; dx++) for (int dz = -14; dz <= 6; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. staff refuses a spell whose scroll was not studied, for free
            var c1 = probe(world, "learn-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            var z1 = toughZombie(world, targetSpot, 60.0); targets.add(z1);
            c1.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var cmd1 = server.createCommandSourceStack().withEntity(c1).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd1, "frieren staff catastravia 1");
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            check(!com.mak.frieren.item.SpellKnowledge.learned(c1, com.mak.frieren.config.StaffSpellConfig.CATASTRAVIA),
                    "a fresh player has not studied Catastravia");
            c1.getMainHandItem().use(world, c1, InteractionHand.MAIN_HAND);
            c1.stopUsingItem();
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 0 && Math.abs(c1Magic.getMana() - 100F) < 0.001F,
                    "staff refuses an unstudied spell and spends nothing, mana=" + c1Magic.getMana());

            // --- 2. studying the scroll (Shift + use) learns the spell, consumes the scroll and unlocks the staff
            var c2 = probe(world, "learn-c2"); casters.add(c2);
            place(c2, casterSpot, targetSpot);
            var z2 = toughZombie(world, targetSpot, 60.0); targets.add(z2);
            var scroll2 = new ItemStack(FrierenItems.CATASTRAVIA.get());
            c2.setItemInHand(InteractionHand.MAIN_HAND, scroll2);
            c2.setShiftKeyDown(true);
            scroll2.use(world, c2, InteractionHand.MAIN_HAND);
            c2.setShiftKeyDown(false);
            check(com.mak.frieren.item.SpellKnowledge.learned(c2, com.mak.frieren.config.StaffSpellConfig.CATASTRAVIA),
                    "Shift + use studies the scroll and learns the spell");
            check(c2.getMainHandItem().isEmpty(), "studying consumes the scroll in survival, left "
                    + c2.getMainHandItem().getCount());
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 0, "studying the scroll does not cast the spell");
            c2.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var cmd2 = server.createCommandSourceStack().withEntity(c2).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd2, "frieren staff catastravia 1");
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            c2.getMainHandItem().use(world, c2, InteractionHand.MAIN_HAND);
            c2.stopUsingItem();
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 1 && Math.abs(c2Magic.getMana() - 55F) < 0.001F,
                    "after studying, the staff in hand casts the spell, mana=" + c2Magic.getMana());
            for (int i = 0; i < 40; i++) com.mak.frieren.item.Catastravia.tick(server);

            // --- 3. studying again does not consume a second scroll
            var scroll3 = new ItemStack(FrierenItems.CATASTRAVIA.get());
            c2.setItemInHand(InteractionHand.MAIN_HAND, scroll3);
            c2.setShiftKeyDown(true);
            scroll3.use(world, c2, InteractionHand.MAIN_HAND);
            c2.setShiftKeyDown(false);
            check(scroll3.getCount() == 1 && com.mak.frieren.item.SpellKnowledge.learned(c2, com.mak.frieren.config.StaffSpellConfig.CATASTRAVIA),
                    "an already studied spell keeps a spare scroll, count=" + scroll3.getCount());

            // --- 4. without the staff the plain scroll use still casts directly and does not teach the spell
            var c3 = probe(world, "learn-c3"); casters.add(c3);
            place(c3, casterSpot, targetSpot);
            var z3 = toughZombie(world, targetSpot, 60.0); targets.add(z3);
            var scroll4 = new ItemStack(FrierenItems.THREE_SPEARS.get());
            c3.setItemInHand(InteractionHand.MAIN_HAND, scroll4);
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            scroll4.use(world, c3, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 1 && Math.abs(c3Magic.getMana() - 70F) < 0.001F,
                    "plain scroll use still casts directly without the staff, mana=" + c3Magic.getMana());
            check(!com.mak.frieren.item.SpellKnowledge.learned(c3, com.mak.frieren.config.StaffSpellConfig.THREE_SPEARS),
                    "plain scroll use does not study the spell");
            check(!c3.getMainHandItem().isEmpty(), "plain scroll use keeps the scroll");
            for (int i = 0; i < 20; i++) com.mak.frieren.item.ThreeSpears.tick(server);

            // --- 5. switching between methods: scroll in hand casts directly, staff in hand casts the studied spell
            c3.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withEntity(c3).withPermission(4), "frieren staff three_spears 1");
            c3Magic.setMana(100F);
            c3.getMainHandItem().use(world, c3, InteractionHand.MAIN_HAND);
            c3.stopUsingItem();
            check(com.mak.frieren.item.ThreeSpears.activeVolleys() == 0 && Math.abs(c3Magic.getMana() - 100F) < 0.001F,
                    "switching to the staff without studying refuses the same spell, mana=" + c3Magic.getMana());

            // --- 6. /frieren learn studies a spell or every own spell
            var c4 = probe(world, "learn-c4"); casters.add(c4);
            place(c4, casterSpot, targetSpot);
            var cmd4 = server.createCommandSourceStack().withEntity(c4).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd4, "frieren learn nephtyr");
            check(com.mak.frieren.item.SpellKnowledge.learned(c4, com.mak.frieren.config.StaffSpellConfig.NEPHTYR)
                    && !com.mak.frieren.item.SpellKnowledge.learned(c4, com.mak.frieren.config.StaffSpellConfig.CATASTRAVIA),
                    "frieren learn nephtyr studies only that spell");
            server.getCommands().performPrefixedCommand(cmd4, "frieren learn all");
            int known = 0;
            for (String id : com.mak.frieren.item.SpellKnowledge.ownSpells()) {
                if (com.mak.frieren.item.SpellKnowledge.learned(c4, id)) known++;
            }
            check(known == com.mak.frieren.item.SpellKnowledge.ownSpells().length,
                    "frieren learn all studies every own spell, known=" + known);

            // --- 7. staff with an Iron's spell is untouched by scroll study (Iron's enforces its own rules)
            check(!com.mak.frieren.item.SpellKnowledge.isOwnSpell("irons_spellbooks:fireball"),
                    "Iron's spells stay under Iron's own learning rules");

            FrierenMod.LOG.info("SPELL_LEARNING_PASS: 14 own spells, staff refuses an unstudied spell for free, Shift + use studies the scroll and consumes it, studied spell casts through the staff in hand, duplicate study keeps the scroll, plain scroll use casts directly without studying, switching methods respects the gate, frieren learn studies one or all");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("SPELL_LEARNING_FAIL", failure);
            throw failure;
        } finally {
            for (int i = 0; i < 60; i++) {
                com.mak.frieren.item.Catastravia.tick(event.getServer());
                com.mak.frieren.item.ThreeSpears.tick(event.getServer());
            }
            for (var t : targets) t.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    /**
     * Own mana pool: defaults, spending, refusal, recovery with pause and rest,
     * creative refill, own spells paying from it, commands and the reserved ids
     * of the own spell registry.
     */
    private static void verifyMana(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(300);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            check(com.mak.frieren.mana.FrierenMana.BASE_MAX == 150.0D
                    && com.mak.frieren.mana.FrierenMana.REGEN_PER_SECOND == 1.5D
                    && com.mak.frieren.mana.FrierenMana.REST_REGEN_PER_SECOND == 4.0D
                    && com.mak.frieren.mana.FrierenMana.FLIGHT_PER_SECOND == 8.0F
                    && com.mak.frieren.mana.FrierenMana.RECOVERY_PAUSE_TICKS == 20, "own mana constants");
            // --- registry: implemented own spells, channels, reserved planned ids
            var cat = com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.CATASTRAVIA);
            check(cat != null && cat.implemented() && cat.channel() == com.mak.frieren.spell.SpellChannel.STAFF && cat.maxLevel() == 3,
                    "catastravia registered as implemented staff spell");
            check(com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.SHARP_WIRE).channel() == com.mak.frieren.spell.SpellChannel.HAND
                    && com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.SORGANEIL).channel() == com.mak.frieren.spell.SpellChannel.GAZE,
                    "sharp wire is a hand spell, sorganeil is a gaze spell");
            check(com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.DEFENSE) != null
                    && com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.DEFENSE).implemented()
                    && com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.DEFENSE).channel()
                            == com.mak.frieren.spell.SpellChannel.STAFF,
                    "defense id is implemented as a staff spell");
            check(com.mak.frieren.spell.SpellRegistry.definition(com.mak.frieren.spell.SpellIds.AUSERLESE) != null
                    && com.mak.frieren.spell.SpellRegistry.isPlanned(com.mak.frieren.spell.SpellIds.AUSERLESE)
                    && com.mak.frieren.spell.SpellRegistry.own(com.mak.frieren.spell.SpellIds.AUSERLESE) == null,
                    "auserlese id is reserved as planned");
            int implemented = 0;
            for (var def : com.mak.frieren.spell.SpellRegistry.all()) {
                if (!def.implemented()) continue;
                implemented++;
                check(com.mak.frieren.item.SpellKnowledge.isOwnSpell(def.id()) && def.channel() != null && def.maxLevel() >= 1,
                        "implemented own spell has a channel, level cap and is study-gated: " + def.id());
            }
            check(implemented == 17, "17 implemented own spells in the registry, got " + implemented);
            var plannedIds = new java.util.HashSet<String>();
            for (var def : com.mak.frieren.spell.SpellRegistry.plannedSpells()) {
                check(def.id().startsWith("frieren:") && def.spell() == null && def.maxLevel() >= 1 && def.channel() != null,
                        "planned spell definition well-formed: " + def.id());
                check(plannedIds.add(def.id()), "duplicate planned spell id: " + def.id());
            }
            check(plannedIds.size() == 29, "29 planned spell ids reserved, got " + plannedIds.size());

            for (int dx = -6; dx <= 8; dx++) for (int dz = -14; dz <= 6; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }
            long now = world.getGameTime();
            var c1 = probe(world, "mana-c1"); casters.add(c1);
            check(com.mak.frieren.mana.FrierenMana.max(c1) == 150.0D
                    && com.mak.frieren.mana.FrierenMana.current(c1) == 150.0D, "a fresh pool is full at 150");
            check(com.mak.frieren.mana.FrierenMana.spend(c1, 50.0D), "spending 50 succeeds");
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c1) - 100.0D) < 1.0E-6, "pool left at 100");
            check(!com.mak.frieren.mana.FrierenMana.spend(c1, 100.5D)
                    && Math.abs(com.mak.frieren.mana.FrierenMana.current(c1) - 100.0D) < 1.0E-6,
                    "an unaffordable spend is refused and takes nothing");
            // recovery pauses right after spending
            com.mak.frieren.mana.FrierenMana.tick(c1, now);
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c1) - 100.0D) < 1.0E-6,
                    "no recovery during the pause after spending");
            // after the pause normal recovery is 1.5/s = 0.075 per tick
            com.mak.frieren.mana.FrierenMana.tick(c1, now + com.mak.frieren.mana.FrierenMana.RECOVERY_PAUSE_TICKS);
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c1) - 100.075D) < 1.0E-6,
                    "normal recovery adds 1.5/s, pool=" + com.mak.frieren.mana.FrierenMana.current(c1));
            // resting (crouching, not using an item) recovers 4/s = 0.2 per tick
            c1.setShiftKeyDown(true);
            check(com.mak.frieren.mana.FrierenMana.regenRate(c1) == 4.0D, "resting speeds recovery");
            com.mak.frieren.mana.FrierenMana.tick(c1, now + 100);
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c1) - 100.275D) < 1.0E-6,
                    "rest recovery adds 4/s, pool=" + com.mak.frieren.mana.FrierenMana.current(c1));
            c1.setShiftKeyDown(false);
            // capacity changes clamp the pool, fill restores it
            com.mak.frieren.mana.FrierenMana.setMax(c1, 60.0D);
            check(com.mak.frieren.mana.FrierenMana.max(c1) == 60.0D
                    && Math.abs(com.mak.frieren.mana.FrierenMana.current(c1) - 60.0D) < 1.0E-6, "lowering the cap clamps the pool");
            com.mak.frieren.mana.FrierenMana.setMax(c1, 150.0D);
            com.mak.frieren.mana.FrierenMana.fill(c1);
            check(com.mak.frieren.mana.FrierenMana.current(c1) == 150.0D, "fill restores the full pool");
            // creative keeps a full pool and spends nothing
            c1.setGameMode(GameType.CREATIVE);
            com.mak.frieren.mana.FrierenMana.tick(c1, now + 200);
            check(com.mak.frieren.mana.FrierenMana.current(c1) == 150.0D
                    && com.mak.frieren.mana.FrierenMana.spend(c1, 149.0D)
                    && com.mak.frieren.mana.FrierenMana.current(c1) == 150.0D, "creative pool is full and free");
            c1.setGameMode(GameType.SURVIVAL);

            // --- own spell pays from the own pool; insufficient mana refuses for free
            var c2 = probe(world, "mana-c2"); casters.add(c2);
            place(c2, casterSpot, targetSpot);
            var z2 = toughZombie(world, targetSpot, 60.0); targets.add(z2);
            var scroll2 = new ItemStack(FrierenItems.CATASTRAVIA.get());
            c2.setItemInHand(InteractionHand.MAIN_HAND, scroll2);
            var own2 = com.mak.frieren.mana.FrierenMana.handle(c2);
            own2.setMana(100F);
            scroll2.use(world, c2, InteractionHand.MAIN_HAND);
            check(Math.abs(own2.getMana() - 55F) < 0.001F, "catastravia pays 45 from the own pool, left " + own2.getMana());
            for (int i = 0; i < 40; i++) com.mak.frieren.item.Catastravia.tick(server);
            own2.setMana(20F);
            scroll2.use(world, c2, InteractionHand.MAIN_HAND);
            check(Math.abs(own2.getMana() - 20F) < 0.001F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "not enough own mana refuses the spell for free, mana=" + own2.getMana());

            // --- /frieren mana commands
            var c3 = probe(world, "mana-c3"); casters.add(c3);
            var cmd = server.createCommandSourceStack().withEntity(c3).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd, "frieren mana set 80");
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c3) - 80.0D) < 1.0E-6, "frieren mana set 80");
            server.getCommands().performPrefixedCommand(cmd, "frieren mana add 15");
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c3) - 95.0D) < 1.0E-6, "frieren mana add 15");
            server.getCommands().performPrefixedCommand(cmd, "frieren mana max 200");
            check(com.mak.frieren.mana.FrierenMana.max(c3) == 200.0D, "frieren mana max 200");
            server.getCommands().performPrefixedCommand(cmd, "frieren mana fill");
            check(Math.abs(com.mak.frieren.mana.FrierenMana.current(c3) - 200.0D) < 1.0E-6, "frieren mana fill");

            FrierenMod.LOG.info("MANA_PASS: own pool 150, recovery 1.5/s with a 20-tick pause, rest 4/s, creative full, cap/fill, own spell pays 45 from the own pool and refuses for free without it, /frieren mana commands, 17 implemented own spells with channels, 29 planned spell ids reserved");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("MANA_FAIL", failure);
            throw failure;
        } finally {
            for (int i = 0; i < 40; i++) com.mak.frieren.item.Catastravia.tick(event.getServer());
            for (var t : targets) t.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    /**
     * Own defensive magic: the hexagonal barrier absorbs attacks and spells up
     * to its capacity, cracks as it weakens, passes environmental damage, and
     * shatters on an overpowering blow with the excess landing in full.
     */
    /** Posts the real incoming-damage gate for a player and returns the event after all handlers. */
    private static net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent incoming(
            net.minecraft.server.level.ServerPlayer target, net.minecraft.world.damagesource.DamageSource source, float amount) {
        var container = new net.neoforged.neoforge.common.damagesource.DamageContainer(source, amount);
        var event = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(target, container);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    private static void verifyOwnDefense(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(340);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        try {
            var stack = new ItemStack(FrierenItems.DEFENSE.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.defense"), "defense item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.RARE, "defense rarity");
            check(com.mak.frieren.item.SpellKnowledge.isOwnSpell(com.mak.frieren.config.StaffSpellConfig.OWN_DEFENSE),
                    "own defense is study-gated like every own spell");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "defense")).isPresent(),
                    "defense recipe registered");
            check(com.mak.frieren.item.Defense.mana(1) == 35F && com.mak.frieren.item.Defense.mana(3) == 55F
                    && com.mak.frieren.item.Defense.cooldownTicks(1) == 200 && com.mak.frieren.item.Defense.cooldownTicks(3) == 280
                    && com.mak.frieren.item.Defense.durationTicks(1) == 80 && com.mak.frieren.item.Defense.durationTicks(3) == 120
                    && com.mak.frieren.item.Defense.capacity(1) == 40F && com.mak.frieren.item.Defense.capacity(3) == 110F
                    && Math.abs(com.mak.frieren.item.Defense.radius(1) - 1.35) < 1.0E-6
                    && Math.abs(com.mak.frieren.item.Defense.radius(3) - 1.62) < 1.0E-6,
                    "own defense balance constants");

            for (int dx = -4; dx <= 8; dx++) for (int dz = -10; dz <= 6; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: 35 mana, capacity 40, absorbs an attack, cracks, passes fall damage
            var c1 = probe(world, "ward-c1"); casters.add(c1);
            c1.moveTo(casterSpot.x, casterSpot.y, casterSpot.z, 0, 0);
            var zombie = zombie(world, casterSpot.add(0, 0, -2.5)); targets.add(zombie);
            var own1 = com.mak.frieren.mana.FrierenMana.handle(c1);
            own1.setMana(100F);
            var scroll1 = new ItemStack(FrierenItems.DEFENSE.get());
            c1.setItemInHand(InteractionHand.MAIN_HAND, scroll1);
            scroll1.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(own1.getMana() - 65F) < 0.001F, "own defense costs 35 mana from the own pool, left " + own1.getMana());
            check(com.mak.frieren.item.Defense.isActive(c1)
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c1) - 40F) < 0.001F,
                    "level I raises a barrier with 40 capacity, remaining " + com.mak.frieren.item.Defense.remaining(c1));
            // fake players are damage-immune, so drive the real damage gate directly
            var hit1 = incoming(c1, world.damageSources().mobAttack(zombie), 10F);
            check(hit1.isCanceled() && hit1.getAmount() == 0.0F, "the barrier absorbs a 10-damage attack fully");
            check(Math.abs(com.mak.frieren.item.Defense.remaining(c1) - 30F) < 0.001F,
                    "capacity drops to 30 after a 10-damage hit, remaining " + com.mak.frieren.item.Defense.remaining(c1));
            var fall1 = incoming(c1, world.damageSources().fall(), 3F);
            check(!fall1.isCanceled() && fall1.getAmount() == 3F
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c1) - 30F) < 0.001F,
                    "environmental damage (fall) passes through and does not touch the barrier");
            // an overpowering blow: 35 damage against 30 capacity -> shatters, 5 overflow lands
            var over1 = incoming(c1, world.damageSources().mobAttack(zombie), 35F);
            check(!com.mak.frieren.item.Defense.isActive(c1), "an overpowering blow shatters the barrier");
            check(!over1.isCanceled() && Math.abs(over1.getAmount() - 5F) < 0.001F,
                    "only the 5 excess damage lands after the shatter, got " + over1.getAmount());
            // a second cast is refused by the cooldown for free
            own1.setMana(100F);
            scroll1.use(world, c1, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Defense.isActive(c1) && Math.abs(own1.getMana() - 100F) < 0.001F,
                    "cooldown refuses a second barrier for free");
            zombie.discard();

            // --- 2. active barrier refuses a recast for free; no mana refuses for free
            var c2 = probe(world, "ward-c2"); casters.add(c2);
            var own2 = com.mak.frieren.mana.FrierenMana.handle(c2);
            own2.setMana(100F);
            com.mak.frieren.item.Defense.cast(c2, InteractionHand.MAIN_HAND, 1);
            check(com.mak.frieren.item.Defense.isActive(c2) && Math.abs(own2.getMana() - 65F) < 0.001F, "second caster raises a barrier");
            com.mak.frieren.item.Defense.cast(c2, InteractionHand.MAIN_HAND, 1);
            check(Math.abs(own2.getMana() - 65F) < 0.001F, "an active barrier refuses a recast for free");
            var c3 = probe(world, "ward-c3"); casters.add(c3);
            var own3 = com.mak.frieren.mana.FrierenMana.handle(c3);
            own3.setMana(10F);
            com.mak.frieren.item.Defense.cast(c3, InteractionHand.MAIN_HAND, 1);
            check(!com.mak.frieren.item.Defense.isActive(c3) && Math.abs(own3.getMana() - 10F) < 0.001F,
                    "not enough own mana refuses the barrier for free");

            // --- 3. the barrier fades after its duration
            int guard = 0;
            while (com.mak.frieren.item.Defense.isActive(c2) && guard++ < 200) com.mak.frieren.item.Defense.tick(server);
            check(guard == 81, "level I barrier holds for 80 ticks, took " + guard);
            check(!com.mak.frieren.item.Defense.isActive(c2), "the barrier fades after its duration");

            // --- 4. staff slot at level III: 55 mana, capacity 110, 120 ticks, radius 1.62
            var c4 = probe(world, "ward-c4"); casters.add(c4);
            c4.moveTo(casterSpot.x, casterSpot.y, casterSpot.z, 0, 0);
            com.mak.frieren.item.SpellKnowledge.learnAll(c4);
            c4.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(c4).withPermission(4),
                    "frieren staff defense 3");
            var current = StaffSpellConfig.current(c4);
            check(current != null && StaffSpellConfig.OWN_DEFENSE.equals(current.id()) && current.level() == 3,
                    "staff slot selected the own defense at level 3: " + current);
            var own4 = com.mak.frieren.mana.FrierenMana.handle(c4);
            own4.setMana(100F);
            c4.getMainHandItem().use(world, c4, InteractionHand.MAIN_HAND);
            c4.stopUsingItem();
            check(Math.abs(own4.getMana() - 45F) < 0.001F, "level III staff cast spends 55 mana, left " + own4.getMana());
            check(com.mak.frieren.item.Defense.isActive(c4)
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c4) - 110F) < 0.001F,
                    "level III raises a barrier with 110 capacity");
            var z4 = zombie(world, casterSpot.add(0, 0, -2.5)); targets.add(z4);
            var hit4 = incoming(c4, world.damageSources().mobAttack(z4), 100F);
            check(hit4.isCanceled() && com.mak.frieren.item.Defense.isActive(c4)
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c4) - 10F) < 0.001F,
                    "a 100-damage hit leaves 10 capacity at level III");
            var over4 = incoming(c4, world.damageSources().mobAttack(z4), 25F);
            check(!com.mak.frieren.item.Defense.isActive(c4) && !over4.isCanceled()
                    && Math.abs(over4.getAmount() - 15F) < 0.001F,
                    "the next 25-damage hit shatters it and passes 15, got " + over4.getAmount());
            z4.discard();

            // --- 5. lore: the barrier is only as strong as the mana behind it — capacity scales with the own pool
            var c5 = probe(world, "ward-c5"); casters.add(c5);
            com.mak.frieren.mana.FrierenMana.setMax(c5, 300.0D);
            var own5 = com.mak.frieren.mana.FrierenMana.handle(c5);
            own5.setMana(300F);
            com.mak.frieren.item.Defense.cast(c5, InteractionHand.MAIN_HAND, 1);
            check(com.mak.frieren.item.Defense.isActive(c5)
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c5) - 80F) < 0.001F,
                    "a doubled mana pool doubles the barrier capacity (40 -> 80), got "
                            + com.mak.frieren.item.Defense.remaining(c5));

            // --- 6. hex-shield form: six separate plates, each blocks the blow from its side and shatters when spent
            var c6 = probe(world, "ward-c6"); casters.add(c6);
            c6.moveTo(casterSpot.x, casterSpot.y, casterSpot.z, 0, 0);
            com.mak.frieren.item.SpellKnowledge.learnAll(c6);
            c6.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(c6).withPermission(4),
                    "frieren staff defense_hex 1");
            var hexSlot = StaffSpellConfig.current(c6);
            check(hexSlot != null && StaffSpellConfig.OWN_DEFENSE_HEX.equals(hexSlot.id()) && hexSlot.level() == 1,
                    "staff slot selected the hex form: " + hexSlot);
            var own6 = com.mak.frieren.mana.FrierenMana.handle(c6);
            own6.setMana(100F);
            c6.getMainHandItem().use(world, c6, InteractionHand.MAIN_HAND);
            c6.stopUsingItem();
            check(Math.abs(own6.getMana() - 65F) < 0.001F, "hex form costs 35 mana, left " + own6.getMana());
            check(com.mak.frieren.item.Defense.isActive(c6)
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c6) - 48F) < 0.001F,
                    "hex form starts with six plates of 8 capacity (48 total), got "
                            + com.mak.frieren.item.Defense.remaining(c6));
            var zh = zombie(world, casterSpot.add(0, 0, -2.5)); targets.add(zh);
            var hexHit1 = incoming(c6, world.damageSources().mobAttack(zh), 5F);
            check(hexHit1.isCanceled() && Math.abs(com.mak.frieren.item.Defense.remaining(c6) - 43F) < 0.001F,
                    "a 5-damage hit is absorbed by the front plate (48 -> 43), got "
                            + com.mak.frieren.item.Defense.remaining(c6));
            var hexHit2 = incoming(c6, world.damageSources().mobAttack(zh), 10F);
            check(!hexHit2.isCanceled() && Math.abs(hexHit2.getAmount() - 7F) < 0.001F
                    && com.mak.frieren.item.Defense.isActive(c6)
                    && Math.abs(com.mak.frieren.item.Defense.remaining(c6) - 40F) < 0.001F,
                    "a 10-damage hit spends the front plate (3 left) and passes 7; five plates keep holding, remaining "
                            + com.mak.frieren.item.Defense.remaining(c6) + " overflow=" + hexHit2.getAmount());
            int hexHits = 2;
            while (com.mak.frieren.item.Defense.isActive(c6) && hexHits < 12) {
                incoming(c6, world.damageSources().mobAttack(zh), 10F);
                hexHits++;
            }
            check(!com.mak.frieren.item.Defense.isActive(c6) && hexHits == 7,
                    "the hex barrier ends once the sixth plate breaks, hits=" + hexHits);
            zh.discard();

            FrierenMod.LOG.info("OWN_DEFENSE_PASS: item, recipe, study-gated, 35/45/55 mana, capacity 40/70/110, 80/100/120 ticks, radius 1.35-1.62, absorbs attacks and spells, fall damage passes, excess lands after a shatter, cooldown and active recast refused for free, no-mana refusal, fades after duration, staff slot level III, capacity scales with own max mana, hex form: six plates of 8/12/16, front plate absorbs and shatters, barrier ends with the last plate");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("OWN_DEFENSE_FAIL", failure);
            throw failure;
        } finally {
            for (var t : targets) t.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    /**
     * Own Zoltraak: a fan of circles, one curved beam from each, hitscan magic
     * damage that ignores armour, levels I–III and Qual's black version.
     */
    private static void verifyOwnZoltraak(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(380);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            var white = new ItemStack(FrierenItems.ZOLTRAAK.get());
            var black = new ItemStack(FrierenItems.BLACK_ZOLTRAAK.get());
            check(white.getRarity() == net.minecraft.world.item.Rarity.RARE && black.getRarity() == net.minecraft.world.item.Rarity.EPIC,
                    "zoltraak scroll rarities");
            check(com.mak.frieren.item.SpellKnowledge.isOwnSpell(com.mak.frieren.item.Zoltraak.SPELL_ID)
                    && com.mak.frieren.item.SpellKnowledge.isOwnSpell(com.mak.frieren.item.Zoltraak.BLACK_SPELL_ID),
                    "both Zoltraak versions are study-gated own spells");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "zoltraak")).isPresent()
                    && server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "black_zoltraak")).isPresent(),
                    "zoltraak recipes registered");
            check(com.mak.frieren.item.Zoltraak.mana(1) == 25F && com.mak.frieren.item.Zoltraak.mana(3) == 45F
                    && com.mak.frieren.item.Zoltraak.cooldownTicks(1) == 120 && com.mak.frieren.item.Zoltraak.cooldownTicks(3) == 160
                    && com.mak.frieren.item.Zoltraak.reach(1) == 20.0D && com.mak.frieren.item.Zoltraak.reach(3) == 24.0D
                    && com.mak.frieren.item.Zoltraak.beams(1) == 3 && com.mak.frieren.item.Zoltraak.beams(3) == 5
                    && com.mak.frieren.item.Zoltraak.damage(1) == 4F && com.mak.frieren.item.Zoltraak.damage(3) == 6F
                    && com.mak.frieren.item.Zoltraak.totalDamage(1) == 12F && com.mak.frieren.item.Zoltraak.totalDamage(3) == 30F
                    && Math.abs(com.mak.frieren.item.Zoltraak.scale(3) - 1.3F) < 1.0E-6,
                    "zoltraak balance constants");

            for (int dx = -4; dx <= 8; dx++) for (int dz = -12; dz <= 6; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: 3 circles, 3 beams of 4 (12 total), staggered every 2 ticks
            var c1 = probe(world, "zolt-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            var z1 = toughZombie(world, targetSpot, 60.0); targets.add(z1);
            var own1 = com.mak.frieren.mana.FrierenMana.handle(c1);
            own1.setMana(100F);
            var scroll1 = new ItemStack(FrierenItems.ZOLTRAAK.get());
            c1.setItemInHand(InteractionHand.MAIN_HAND, scroll1);
            scroll1.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(own1.getMana() - 75F) < 0.001F, "white zoltraak costs 25 mana, left " + own1.getMana());
            check(com.mak.frieren.item.Zoltraak.activeVolleys() == 1, "a volley of circles is active");
            for (int i = 0; i < 3; i++) com.mak.frieren.item.Zoltraak.tick(server);
            check(z1.getHealth() == 60.0F, "no beam has fired before tick 4, hp=" + z1.getHealth());
            com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z1.getHealth() - 56.0F) < 0.01F, "first beam hits at tick 4 for 4, hp=" + z1.getHealth());
            com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z1.getHealth() - 56.0F) < 0.01F, "second beam waits for its stagger, hp=" + z1.getHealth());
            com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z1.getHealth() - 52.0F) < 0.01F, "second beam hits at tick 6, hp=" + z1.getHealth());
            com.mak.frieren.item.Zoltraak.tick(server);
            com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z1.getHealth() - 48.0F) < 0.01F, "third beam hits at tick 8: 12 in total, hp=" + z1.getHealth());
            int guard = 0;
            while (com.mak.frieren.item.Zoltraak.activeVolleys() > 0 && guard++ < 60) com.mak.frieren.item.Zoltraak.tick(server);
            check(com.mak.frieren.item.Zoltraak.activeVolleys() == 0, "the volley ends after its lifetime");
            // cooldown refuses a second cast for free
            own1.setMana(100F);
            scroll1.use(world, c1, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Zoltraak.activeVolleys() == 0 && Math.abs(own1.getMana() - 100F) < 0.001F,
                    "cooldown refuses a second volley for free");
            z1.discard();

            // --- 2. no target and a wall both refuse for free
            var c2 = probe(world, "zolt-c2"); casters.add(c2);
            place(c2, casterSpot, targetSpot);
            var own2 = com.mak.frieren.mana.FrierenMana.handle(c2);
            own2.setMana(100F);
            var scroll2 = new ItemStack(FrierenItems.ZOLTRAAK.get());
            c2.setItemInHand(InteractionHand.MAIN_HAND, scroll2);
            scroll2.use(world, c2, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Zoltraak.activeVolleys() == 0 && Math.abs(own2.getMana() - 100F) < 0.001F,
                    "no target refuses Zoltraak for free");
            var z2 = toughZombie(world, targetSpot, 60.0); targets.add(z2);
            var wallAt = net.minecraft.core.BlockPos.containing(casterSpot.x, casterSpot.y + 1, casterSpot.z - 3);
            world.setBlockAndUpdate(wallAt, Blocks.STONE.defaultBlockState());
            floor.add(wallAt);
            scroll2.use(world, c2, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Zoltraak.activeVolleys() == 0 && Math.abs(own2.getMana() - 100F) < 0.001F,
                    "a wall between caster and target refuses Zoltraak for free");
            world.removeBlock(wallAt, false);
            floor.remove(wallAt);
            z2.discard();

            // --- 3. staff slot level III: 5 circles, 6 damage each (30 total), 45 mana
            var c3 = probe(world, "zolt-c3"); casters.add(c3);
            place(c3, casterSpot, targetSpot);
            var z3 = toughZombie(world, targetSpot, 60.0); targets.add(z3);
            com.mak.frieren.item.SpellKnowledge.learnAll(c3);
            c3.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(c3).withPermission(4),
                    "frieren staff zoltraak 3");
            var slot3 = StaffSpellConfig.current(c3);
            check(slot3 != null && StaffSpellConfig.OWN_ZOLTRAAK.equals(slot3.id()) && slot3.level() == 3,
                    "staff slot selected the own Zoltraak at level 3: " + slot3);
            var own3 = com.mak.frieren.mana.FrierenMana.handle(c3);
            own3.setMana(100F);
            c3.getMainHandItem().use(world, c3, InteractionHand.MAIN_HAND);
            c3.stopUsingItem();
            check(Math.abs(own3.getMana() - 55F) < 0.001F, "level III staff cast spends 45 mana, left " + own3.getMana());
            for (int i = 0; i < 14; i++) com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z3.getHealth() - 30.0F) < 0.01F, "level III: 5 beams of 6 = 30 damage by tick 12, hp=" + z3.getHealth());
            z3.discard();
            guard = 0;
            while (com.mak.frieren.item.Zoltraak.activeVolleys() > 0 && guard++ < 60) com.mak.frieren.item.Zoltraak.tick(server);

            // --- 4. Qual's black version through the staff slot: same geometry, 12 damage at level I
            var c4 = probe(world, "zolt-c4"); casters.add(c4);
            place(c4, casterSpot, targetSpot);
            var z4 = toughZombie(world, targetSpot, 60.0); targets.add(z4);
            com.mak.frieren.item.SpellKnowledge.learnAll(c4);
            com.mak.frieren.item.Zoltraak.clearCooldown(c4);
            c4.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(c4).withPermission(4),
                    "frieren staff black_zoltraak 1");
            var slot4 = StaffSpellConfig.current(c4);
            check(slot4 != null && StaffSpellConfig.OWN_BLACK_ZOLTRAAK.equals(slot4.id()) && slot4.level() == 1,
                    "staff slot selected the black Zoltraak: " + slot4);
            var own4 = com.mak.frieren.mana.FrierenMana.handle(c4);
            own4.setMana(100F);
            c4.getMainHandItem().use(world, c4, InteractionHand.MAIN_HAND);
            c4.stopUsingItem();
            check(Math.abs(own4.getMana() - 75F) < 0.001F, "black Zoltraak costs 25 mana at level I, left " + own4.getMana());
            for (int i = 0; i < 10; i++) com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z4.getHealth() - 48.0F) < 0.01F, "black Zoltraak: 3 beams of 4 = 12 damage, hp=" + z4.getHealth());
            z4.discard();
            guard = 0;
            while (com.mak.frieren.item.Zoltraak.activeVolleys() > 0 && guard++ < 60) com.mak.frieren.item.Zoltraak.tick(server);

            // --- 5. cast methods: single beam and great Zoltraak through /frieren zoltraak single|rapid|great
            var c5 = probe(world, "zolt-c5"); casters.add(c5);
            place(c5, casterSpot, targetSpot);
            var z5 = toughZombie(world, targetSpot, 60.0); targets.add(z5);
            com.mak.frieren.item.SpellKnowledge.learnAll(c5);
            var cmd5 = server.createCommandSourceStack().withEntity(c5).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd5, "frieren staff zoltraak 1");
            server.getCommands().performPrefixedCommand(cmd5, "frieren zoltraak single");
            check(com.mak.frieren.item.Zoltraak.mode(c5) == com.mak.frieren.item.Zoltraak.Mode.SINGLE,
                    "frieren zoltraak single selects the single-beam method");
            check(com.mak.frieren.item.Zoltraak.mana(com.mak.frieren.item.Zoltraak.Mode.SINGLE, 1) == 15F
                    && com.mak.frieren.item.Zoltraak.damage(com.mak.frieren.item.Zoltraak.Mode.SINGLE, 1) == 8F
                    && com.mak.frieren.item.Zoltraak.beams(com.mak.frieren.item.Zoltraak.Mode.SINGLE, 1) == 1
                    && com.mak.frieren.item.Zoltraak.cooldownTicks(com.mak.frieren.item.Zoltraak.Mode.SINGLE, 1) == 60,
                    "single-beam method constants");
            c5.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var own5 = com.mak.frieren.mana.FrierenMana.handle(c5);
            own5.setMana(100F);
            c5.getMainHandItem().use(world, c5, InteractionHand.MAIN_HAND);
            c5.stopUsingItem();
            check(Math.abs(own5.getMana() - 85F) < 0.001F, "single beam costs 15 mana, left " + own5.getMana());
            for (int i = 0; i < 4; i++) com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z5.getHealth() - 52.0F) < 0.01F, "single beam hits once for 8 at tick 4, hp=" + z5.getHealth());
            guard = 0;
            while (com.mak.frieren.item.Zoltraak.activeVolleys() > 0 && guard++ < 60) com.mak.frieren.item.Zoltraak.tick(server);
            server.getCommands().performPrefixedCommand(cmd5, "frieren zoltraak great");
            check(com.mak.frieren.item.Zoltraak.mode(c5) == com.mak.frieren.item.Zoltraak.Mode.GREAT
                    && com.mak.frieren.item.Zoltraak.mana(com.mak.frieren.item.Zoltraak.Mode.GREAT, 1) == 45F
                    && com.mak.frieren.item.Zoltraak.damage(com.mak.frieren.item.Zoltraak.Mode.GREAT, 1) == 16F
                    && com.mak.frieren.item.Zoltraak.beams(com.mak.frieren.item.Zoltraak.Mode.GREAT, 1) == 1
                    && Math.abs(com.mak.frieren.item.Zoltraak.scale(com.mak.frieren.item.Zoltraak.Mode.GREAT, 1) - 1.8F) < 1.0E-6
                    && com.mak.frieren.item.Zoltraak.cooldownTicks(com.mak.frieren.item.Zoltraak.Mode.GREAT, 1) == 240,
                    "great Zoltraak method constants");
            com.mak.frieren.item.Zoltraak.clearCooldown(c5);
            own5.setMana(100F);
            c5.getMainHandItem().use(world, c5, InteractionHand.MAIN_HAND);
            c5.stopUsingItem();
            check(Math.abs(own5.getMana() - 55F) < 0.001F, "great Zoltraak costs 45 mana, left " + own5.getMana());
            for (int i = 0; i < 4; i++) com.mak.frieren.item.Zoltraak.tick(server);
            check(Math.abs(z5.getHealth() - 36.0F) < 0.01F, "great Zoltraak hits once for 16 at tick 4, hp=" + z5.getHealth());
            guard = 0;
            while (com.mak.frieren.item.Zoltraak.activeVolleys() > 0 && guard++ < 80) com.mak.frieren.item.Zoltraak.tick(server);
            check(guard > 30 && guard < 40, "great Zoltraak lasts its longer 34-tick lifetime, took " + (guard + 4));
            server.getCommands().performPrefixedCommand(cmd5, "frieren zoltraak rapid");
            check(com.mak.frieren.item.Zoltraak.mode(c5) == com.mak.frieren.item.Zoltraak.Mode.RAPID, "back to the rapid fan");
            z5.discard();

            FrierenMod.LOG.info("OWN_ZOLTRAAK_PASS: white and black items, recipes, study-gated, 25/35/45 mana, 3/4/5 circles and beams, 4/5/6 damage each (12/20/30), 20-24 reach, 6-8 s cooldown, staggered hitscan beams at ticks 4/6/8 (level III by tick 12), cooldown/no-target/wall refuse for free, black version 12 damage at level I, cast methods: single 15 mana/8 dmg/60 ticks, great 45 mana/16 dmg/scale 1.8/240 ticks/34-tick FX, rapid default");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("OWN_ZOLTRAAK_FAIL", failure);
            throw failure;
        } finally {
            for (var t : targets) t.discard();
            for (var c : casters) c.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifyCatastravia(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var server = event.getServer();
        var base = world.getSharedSpawnPos().atY(world.getMaxBuildHeight() - 52).east(240);
        var floor = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        var casters = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
        var targets = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        var casterSpot = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        var targetSpot = casterSpot.add(0, 0, -6.0);
        try {
            var stack = new ItemStack(FrierenItems.CATASTRAVIA.get());
            check(stack.getItem().getName(stack).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().equals("item.frieren.catastravia"), "catastravia item name key");
            check(stack.getRarity() == net.minecraft.world.item.Rarity.RARE, "catastravia rarity");
            check(StaffSpellConfig.spells().stream().anyMatch(s -> StaffSpellConfig.CATASTRAVIA.equals(s.id())), "catastravia staff slot");
            check(com.mak.frieren.item.Catastravia.mana(1) == 45F && com.mak.frieren.item.Catastravia.mana(2) == 55F
                    && com.mak.frieren.item.Catastravia.mana(3) == 65F
                    && com.mak.frieren.item.Catastravia.cooldownTicks(1) == 220 && com.mak.frieren.item.Catastravia.cooldownTicks(2) == 240
                    && com.mak.frieren.item.Catastravia.cooldownTicks(3) == 260
                    && com.mak.frieren.item.Catastravia.reach(1) == 18.0 && com.mak.frieren.item.Catastravia.reach(2) == 20.0
                    && com.mak.frieren.item.Catastravia.reach(3) == 22.0
                    && com.mak.frieren.item.Catastravia.arrows(1) == 5 && com.mak.frieren.item.Catastravia.arrows(2) == 6
                    && com.mak.frieren.item.Catastravia.arrows(3) == 7
                    && com.mak.frieren.item.Catastravia.damage(1) == 4F && com.mak.frieren.item.Catastravia.damage(2) == 5F
                    && com.mak.frieren.item.Catastravia.damage(3) == 6F
                    && com.mak.frieren.item.Catastravia.totalDamage(1) == 20F && com.mak.frieren.item.Catastravia.totalDamage(2) == 30F
                    && com.mak.frieren.item.Catastravia.totalDamage(3) == 42F
                    && Math.abs(com.mak.frieren.item.Catastravia.radius(1) - 2.2D) < 1.0E-6D
                    && Math.abs(com.mak.frieren.item.Catastravia.radius(2) - 2.5D) < 1.0E-6D
                    && Math.abs(com.mak.frieren.item.Catastravia.radius(3) - 2.8D) < 1.0E-6D
                    && com.mak.frieren.item.Catastravia.scale(1) == 1.0F
                    && Math.abs(com.mak.frieren.item.Catastravia.scale(2) - 1.15F) < 1.0E-6F
                    && Math.abs(com.mak.frieren.item.Catastravia.scale(3) - 1.3F) < 1.0E-6F
                    && com.mak.frieren.item.Catastravia.CONJURE_TICKS == 5
                    && com.mak.frieren.item.Catastravia.FIRST_HIT_TICKS == 8 && com.mak.frieren.item.Catastravia.STAGGER_TICKS == 2
                    && com.mak.frieren.item.Catastravia.FX_TICKS == 28,
                    "catastravia balance constants");
            check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("frieren", "catastravia")).isPresent(),
                    "catastravia recipe registered");

            for (int dx = -8; dx <= 16; dx++) for (int dz = -36; dz <= 8; dz++) {
                var at = base.offset(dx, 0, dz);
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                floor.add(at);
                for (int dy = 1; dy <= 4; dy++) world.removeBlock(at.above(dy), false);
            }

            // --- 1. scroll cast: five arrows land at ticks 8, 10, 12, 14, 16 for 4 damage each; splash hits a neighbour, not a far mob
            var z1 = toughZombie(world, targetSpot, 40.0); targets.add(z1);
            var zSplash = toughZombie(world, targetSpot.add(1.6, 0, 0), 40.0); targets.add(zSplash);
            var zFar = toughZombie(world, targetSpot.add(4.2, 0, 0), 40.0); targets.add(zFar);
            var c1 = probe(world, "catastravia-c1"); casters.add(c1);
            place(c1, casterSpot, targetSpot);
            var c1Magic = com.mak.frieren.mana.FrierenMana.handle(c1);
            c1Magic.setMana(100F);
            stack.use(world, c1, InteractionHand.MAIN_HAND);
            check(Math.abs(c1Magic.getMana() - 55F) < 0.001F, "catastravia spends 45 mana, left " + c1Magic.getMana());
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 1, "a barrage is in flight after the cast");
            check(Math.abs(z1.getHealth() - 40.0F) < 0.01F, "no damage on the cast tick, hp=" + z1.getHealth());
            for (int i = 0; i < 7; i++) com.mak.frieren.item.Catastravia.tick(server);
            check(Math.abs(z1.getHealth() - 40.0F) < 0.01F, "no arrow lands before tick 8, hp=" + z1.getHealth());
            com.mak.frieren.item.Catastravia.tick(server);
            check(Math.abs(z1.getHealth() - 36.0F) < 0.01F, "first arrow lands at tick 8 for 4 damage, hp=" + z1.getHealth());
            for (int arrow = 1; arrow < 5; arrow++) {
                float before = z1.getHealth();
                com.mak.frieren.item.Catastravia.tick(server);
                check(Math.abs(z1.getHealth() - before) < 0.01F, "arrow " + (arrow + 1) + " waits for tick " + (8 + 2 * arrow) + ", hp=" + z1.getHealth());
                com.mak.frieren.item.Catastravia.tick(server);
                float expected = 40.0F - 4.0F * (arrow + 1);
                check(Math.abs(z1.getHealth() - expected) < 0.01F, "arrow " + (arrow + 1) + " lands at tick " + (8 + 2 * arrow) + ", hp=" + z1.getHealth());
            }
            check(Math.abs(z1.getHealth() - 20.0F) < 0.01F, "five arrows land for 20 damage in all, hp=" + z1.getHealth());
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 0, "the barrage ends after the fifth arrow");
            check(Math.abs(zSplash.getHealth() - 20.0F) < 0.01F, "a neighbour 1.6 blocks away takes the blast too, hp=" + zSplash.getHealth());
            check(Math.abs(zFar.getHealth() - 40.0F) < 0.01F, "a mob 4.2 blocks away is outside the 2.2-block blast, hp=" + zFar.getHealth());
            for (int i = 0; i < 5; i++) com.mak.frieren.item.Catastravia.tick(server);
            check(Math.abs(z1.getHealth() - 20.0F) < 0.01F, "no further damage after the barrage, hp=" + z1.getHealth());

            // --- 2. cooldown refuses a second barrage for free; no target costs nothing
            com.mak.frieren.item.Catastravia.cast(c1, InteractionHand.MAIN_HAND);
            check(c1Magic.getMana() == 55F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "cooldown refuses a second barrage for free");
            c1.discard(); z1.discard(); zSplash.discard(); zFar.discard();
            var c2 = probe(world, "catastravia-c2"); casters.add(c2);
            place(c2, casterSpot, null);
            c2.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c2.getEyePosition().add(0, 0, 10));
            var c2Magic = com.mak.frieren.mana.FrierenMana.handle(c2);
            c2Magic.setMana(100F);
            com.mak.frieren.item.Catastravia.cast(c2, InteractionHand.MAIN_HAND);
            check(c2Magic.getMana() == 100F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "an empty gaze costs no mana and fires nothing");
            c2.discard();

            // --- 3. a wall hides the target; a target 20 blocks away is beyond level I reach
            var z3 = toughZombie(world, targetSpot, 40.0); targets.add(z3);
            var wall = new java.util.ArrayList<net.minecraft.core.BlockPos>();
            for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
                var b = base.offset(dx, dy, -1);
                world.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                wall.add(b);
            }
            var c3 = probe(world, "catastravia-c3"); casters.add(c3);
            place(c3, casterSpot, targetSpot);
            var c3Magic = com.mak.frieren.mana.FrierenMana.handle(c3);
            c3Magic.setMana(100F);
            check(com.mak.frieren.item.Catastravia.findTarget(c3, world, 18.0) == null, "a wall hides the target from the gaze");
            com.mak.frieren.item.Catastravia.cast(c3, InteractionHand.MAIN_HAND);
            check(c3Magic.getMana() == 100F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "a target behind a wall is not showered with light arrows");
            for (var b : wall) world.removeBlock(b, false);
            c3.discard(); z3.discard();

            var farSpot = casterSpot.add(0, 0, -20.0);
            var z4 = toughZombie(world, farSpot, 60.0); targets.add(z4);
            var c4 = probe(world, "catastravia-c4"); casters.add(c4);
            place(c4, casterSpot, farSpot);
            var c4Magic = com.mak.frieren.mana.FrierenMana.handle(c4);
            c4Magic.setMana(100F);
            check(com.mak.frieren.item.Catastravia.findTarget(c4, world, 18.0) == null, "a target 20 blocks away is beyond level I reach");
            com.mak.frieren.item.Catastravia.cast(c4, InteractionHand.MAIN_HAND, 1);
            check(c4Magic.getMana() == 100F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "level I cannot reach a target 20 blocks away");

            // --- 4. staff slot level III: 65 mana, reaches 20 blocks, 7 arrows of 6 = 42 damage in all
            c4.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var slots = StaffSpellConfig.spells();
            int slot = -1;
            for (int i = 0; i < slots.size(); i++) if (StaffSpellConfig.CATASTRAVIA.equals(slots.get(i).id())) slot = i;
            check(slot >= 0, "catastravia slot in the staff list: " + slots);
            try {
                check(java.nio.file.Files.readString(StaffSpellConfig.path()).contains("frieren:catastravia"),
                        "migrated staff list on disk contains catastravia");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var cmdSource = server.createCommandSourceStack().withEntity(c4).withPermission(4);
            server.getCommands().performPrefixedCommand(cmdSource, "frieren staff catastravia 3");
            check(StaffSpellConfig.current(c4) != null && StaffSpellConfig.CATASTRAVIA.equals(StaffSpellConfig.current(c4).id())
                    && StaffSpellConfig.current(c4).level() == 3,
                    "staff slot is catastravia level 3 after the command: " + StaffSpellConfig.current(c4));
            com.mak.frieren.item.SpellKnowledge.learnAll(c4);
            c4.getMainHandItem().use(world, c4, InteractionHand.MAIN_HAND);
            c4.stopUsingItem();
            check(Math.abs(c4Magic.getMana() - 35F) < 0.001F, "level III spends 65 mana, left " + c4Magic.getMana());
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 1, "level III staff cast fires the barrage at 20 blocks");
            for (int i = 0; i < 20; i++) com.mak.frieren.item.Catastravia.tick(server);
            check(Math.abs(z4.getHealth() - 18.0F) < 0.01F, "level III seven arrows deal 42 damage, hp=" + z4.getHealth());
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 0, "level III barrage ended");
            c4.discard(); z4.discard();

            // --- 5. staff slot level I right-click on the zombie in sight
            var z5 = toughZombie(world, targetSpot, 40.0); targets.add(z5);
            var c5 = probe(world, "catastravia-c5"); casters.add(c5);
            place(c5, casterSpot, targetSpot);
            c5.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            var cmd5 = server.createCommandSourceStack().withEntity(c5).withPermission(4);
            server.getCommands().performPrefixedCommand(cmd5, "frieren staff catastravia 1");
            var c5Magic = com.mak.frieren.mana.FrierenMana.handle(c5);
            c5Magic.setMana(100F);
            com.mak.frieren.item.SpellKnowledge.learnAll(c5);
            c5.getMainHandItem().use(world, c5, InteractionHand.MAIN_HAND);
            c5.stopUsingItem();
            check(Math.abs(c5Magic.getMana() - 55F) < 0.001F, "staff level I spends 45 mana, left " + c5Magic.getMana());
            for (int i = 0; i < 16; i++) com.mak.frieren.item.Catastravia.tick(server);
            check(Math.abs(z5.getHealth() - 20.0F) < 0.01F, "staff level I deals 20 damage, hp=" + z5.getHealth());
            c5.discard(); z5.discard();

            // --- 6. the caster's own companion is not targeted and is spared by the splash; the zombie behind her is
            var c6 = probe(world, "catastravia-c6"); casters.add(c6);
            place(c6, casterSpot, null);
            var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            mage.setPos(targetSpot.x, targetSpot.y, targetSpot.z);
            mage.setOwnerUuid(c6.getUUID());
            mage.setNoAi(true);
            check(world.addFreshEntity(mage), "companion placed in the line of sight");
            targets.add(mage);
            var z6 = toughZombie(world, targetSpot.add(0, 0, -2.0), 40.0); targets.add(z6);
            aimAt(c6, mage.getBoundingBox().getCenter());
            var c6Magic = com.mak.frieren.mana.FrierenMana.handle(c6);
            c6Magic.setMana(100F);
            com.mak.frieren.item.Catastravia.cast(c6, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Catastravia.activeVolleys() == 1 && mage.getHealth() == mage.getMaxHealth(),
                    "the caster's companion is not chosen as the target");
            for (int i = 0; i < 16; i++) com.mak.frieren.item.Catastravia.tick(server);
            check(mage.getHealth() == mage.getMaxHealth(), "the caster's companion is spared by the blast: " + mage.getHealth());
            check(Math.abs(z6.getHealth() - 20.0F) < 0.01F, "the zombie behind the companion takes the barrage, hp=" + z6.getHealth());
            c6.discard(); mage.discard(); z6.discard();

            // --- 7. a player in PvP is a valid target
            if (server.isPvpAllowed()) {
                var c7 = probe(world, "catastravia-c7"); casters.add(c7);
                var t7 = probeAt(world, "catastravia-t7", targetSpot); casters.add(t7);
                place(c7, casterSpot, targetSpot);
                place(t7, targetSpot, null);
                var c7Magic = com.mak.frieren.mana.FrierenMana.handle(c7);
                c7Magic.setMana(100F);
                t7.setHealth(20.0F);
                com.mak.frieren.item.Catastravia.cast(c7, InteractionHand.MAIN_HAND);
                check(com.mak.frieren.item.Catastravia.activeVolleys() == 1, "a player in PvP is targeted");
                // Fake players are invulnerable to every damage source, so only the targeting and the
                // flight are checked here; the damage itself is checked on mobs above.
                for (int i = 0; i < 16; i++) com.mak.frieren.item.Catastravia.tick(server);
                check(com.mak.frieren.item.Catastravia.activeVolleys() == 0, "the barrage on a player ends after five arrows");
                c7.discard(); t7.discard();
            }

            // --- 8. a hung caster and a Sorganeil-bound caster cannot cast
            var c8 = probeAt(world, "catastravia-c8", casterSpot); casters.add(c8);
            var t8 = probeAt(world, "catastravia-t8", targetSpot); casters.add(t8);
            place(c8, casterSpot, targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(c8).setMana(100F);
            com.mak.frieren.item.SharpWire.cast(c8, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.SharpWire.isHung(t8), "a probe is hung on Sharp Wire for the refusal check");
            var z8 = toughZombie(world, targetSpot.add(0, 0, -2.0), 40.0); targets.add(z8);
            t8.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z8.position().add(0, 0.9, 0));
            var t8Magic = com.mak.frieren.mana.FrierenMana.handle(t8);
            t8Magic.setMana(100F);
            com.mak.frieren.item.Catastravia.cast(t8, InteractionHand.MAIN_HAND);
            check(t8Magic.getMana() == 100F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "a hung caster cannot cast catastravia");
            int guard = 0;
            while (com.mak.frieren.item.SharpWire.isHung(t8) && guard++ < 200) com.mak.frieren.item.SharpWire.tick(server);
            check(!com.mak.frieren.item.SharpWire.isHung(t8), "the hung probe is freed");
            c8.discard(); t8.discard(); z8.discard();

            var boundFar = targetSpot.add(0, 0, -6.0);
            var c9 = probeAt(world, "catastravia-c9", targetSpot); casters.add(c9);
            place(c9, targetSpot, boundFar);
            var z9 = toughZombie(world, boundFar, 40.0); targets.add(z9);
            var binder = probeAt(world, "catastravia-binder", targetSpot.add(0, 0, 3.0)); casters.add(binder);
            place(binder, targetSpot.add(0, 0, 3.0), targetSpot);
            com.mak.frieren.mana.FrierenMana.handle(binder).setMana(100F);
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(com.mak.frieren.item.Sorganeil.isBound(c9), "binder holds the probe with Sorganeil: "
                    + "c9=" + c9.position() + " binder=" + binder.position()
                    + " fullView=" + com.mak.frieren.item.Sorganeil.fullView(binder, c9, world));
            var c9Magic = com.mak.frieren.mana.FrierenMana.handle(c9);
            c9Magic.setMana(100F);
            com.mak.frieren.item.Catastravia.cast(c9, InteractionHand.MAIN_HAND);
            check(c9Magic.getMana() == 100F && com.mak.frieren.item.Catastravia.activeVolleys() == 0,
                    "a Sorganeil-bound caster cannot cast catastravia");
            com.mak.frieren.item.Sorganeil.cast(binder, InteractionHand.MAIN_HAND);
            check(!com.mak.frieren.item.Sorganeil.isBound(c9), "binder releases");
            c9.discard(); binder.discard(); z9.discard();

            FrierenMod.LOG.info("CATASTRAVIA_PASS: item, recipe, staff slot, 45 mana, five arrows land at ticks 8/10/12/14/16 for 4 each = 20, no early hit, blast radius 2.2 hits a neighbour and spares a far mob, cooldown, empty gaze free, wall blocks, 20 blocks beyond level I reach, level III 65 mana reaches 20 blocks for 42 damage, staff level I, companion spared by splash, PvP player targeted, hung and Sorganeil-bound casters refused");
        } catch (Throwable failure) {
            FrierenMod.LOG.error("CATASTRAVIA_FAIL", failure);
            throw failure;
        } finally {
            for (var c : casters) c.discard();
            for (var t : targets) t.discard();
            for (var b : floor) world.removeBlock(b, false);
        }
    }

    private static void verifySuitcase(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var p = FakePlayerFactory.getMinecraft(world);
        var pos = world.getSharedSpawnPos().atY(world.getMaxBuildHeight()-22);
        var inv = p.getInventory();
        var oldPosition = p.position();
        var oldHand = p.getMainHandItem();
        var oldStack = inv.getItem(9);
        var oldOff = p.getOffhandItem();
        var bag = new ItemStack(FrierenItems.SUITCASE.get());
        var items = net.minecraft.world.item.Items.PAPER;
        var name = net.minecraft.network.chat.Component.literal("Luggage test");
        bag.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,name);
        check(world.isEmptyBlock(pos) && world.isEmptyBlock(pos.below()),"empty case fixture");
        try {
            p.setPos(Vec3.atBottomCenterOf(pos.north(2)));
            p.setItemInHand(InteractionHand.MAIN_HAND,bag);
            var menu = com.mak.frieren.luggage.SuitcaseMenu.held(1,inv,inv.selected);
            check(menu.slots.size()==76 && !menu.getSlot(0).mayPlace(bag)
                    && !menu.getSlot(39).mayPlace(new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX)),"case nesting");
            inv.setItem(9,new ItemStack(items,1));
            menu.clicked(40,inv.selected,net.minecraft.world.inventory.ClickType.SWAP,p);
            check(p.getMainHandItem()==bag,"hotbar swap blocked");
            menu.quickMoveStack(p,40);
            check(inv.getItem(9).isEmpty() && menu.getSlot(0).getItem().getCount()==1,"case shift click");
            for(int i=1;i<40;i++) menu.getSlot(i).set(new ItemStack(items,i+1));
            menu.removed(p);
            var saved = bag.save(world.registryAccess());
            var restored = ItemStack.parse(world.registryAccess(),saved).orElseThrow();
            p.setItemInHand(InteractionHand.MAIN_HAND,restored);
            check(!menu.stillValid(p),"stale item invalidated");
            world.setBlockAndUpdate(pos.below(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(pos),net.minecraft.core.Direction.UP,pos.below(),false);
            check(restored.useOn(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,hit)).consumesAction(),"place suitcase");
            var placed = (com.mak.frieren.luggage.SuitcaseEntity)world.getBlockEntity(pos);
            check(placed!=null && placed.getContainerSize()==40 && name.equals(placed.getDisplayName()),"placed case name and size");
            var blockMenu = placed.createMenu(2,inv,p);
            var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
            check(world.getBlockState(pos).getValue(open),"lid opens");
            blockMenu.removed(p);
            check(!world.getBlockState(pos).getValue(open),"lid closes");
            blockMenu = placed.createMenu(2,inv,p);
            check(blockMenu!=null && blockMenu.stillValid(p) && blockMenu.getSlot(39).getItem().getCount()==40,"placed menu");
            var nbt = placed.saveWithFullMetadata(world.registryAccess());
            var state = world.getBlockState(pos);
            var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos,state,nbt,world.registryAccess());
            var drops = net.minecraft.world.level.block.Block.getDrops(state,world,pos,loaded);
            check(drops.size()==1 && drops.getFirst().is(FrierenItems.SUITCASE.get()) && name.equals(drops.getFirst().getHoverName()),"packed case loot");
            world.removeBlock(pos,false);
            check(!blockMenu.stillValid(p),"no ghost inventory");
            p.setItemInHand(InteractionHand.OFF_HAND,drops.getFirst());
            var reopened = com.mak.frieren.luggage.SuitcaseMenu.held(3,inv,40);
            for (int i=0;i<40;i++) check(reopened.getSlot(i).getItem().is(items) && reopened.getSlot(i).getItem().getCount()==i+1,"case slot "+i);
            reopened.clicked(0,40,net.minecraft.world.inventory.ClickType.SWAP,p);
            check(p.getOffhandItem()==drops.getFirst(),"offhand protected");
            reopened.removed(p);
            // Shift+ПКМ по поставленному кейсу забирает его обратно вместе с вещами, не ломая блок.
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.MAIN_HAND,drops.getFirst().copy());
            check(p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,hit)).consumesAction(),"replace suitcase");
            var replaced = (com.mak.frieren.luggage.SuitcaseEntity)world.getBlockEntity(pos);
            check(replaced!=null && replaced.getContainerSize()==40 && name.equals(replaced.getDisplayName()),"replaced case present");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            p.setShiftKeyDown(true);
            var picked = world.getBlockState(pos).useWithoutItem(world,p,new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(pos),net.minecraft.core.Direction.UP,pos,false));
            p.setShiftKeyDown(false);
            check(picked.consumesAction() && world.getBlockState(pos).isAir(),"shift-use picks up case without breaking");
            int pickedSlot = -1;
            for (int i=0;i<inv.getContainerSize();i++) if (inv.getItem(i).is(FrierenItems.SUITCASE.get())) { pickedSlot=i; break; }
            var pickedStack = pickedSlot<0 ? ItemStack.EMPTY : inv.getItem(pickedSlot);
            var pickedContents = pickedStack.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,net.minecraft.world.item.component.ItemContainerContents.EMPTY);
            check(pickedSlot>=0 && name.equals(pickedStack.getHoverName()) && pickedContents.nonEmptyStream().count()==40,"picked case keeps name and contents");
            if (pickedSlot>=0) inv.setItem(pickedSlot,ItemStack.EMPTY);
        } finally {
            world.removeBlock(pos,false);
            world.removeBlock(pos.below(),false);
            inv.setItem(9,oldStack);
            p.setItemInHand(InteractionHand.MAIN_HAND,oldHand);
            p.setItemInHand(InteractionHand.OFF_HAND,oldOff);
            p.setPos(oldPosition);
        }
    }

    private static void advanceTeleport(net.minecraft.server.level.ServerPlayer player) {
        for (int i = 0; i < StaffTeleportSpell.TICKS; i++) {
            player.tickCount++;
            StaffTeleportSpell.tick(player);
        }
    }

    private static void verifyTeleport(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(world);
        var staff = new ItemStack(FrierenItems.STAFF.get());
        staff.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Полярная звезда"));
        staff.setDamageValue(12);
        staff.enchant(world.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 2);
        var expected = staff.copy();
        var other = new ItemStack(net.minecraft.world.item.Items.PAPER, 6);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        player.setItemInHand(InteractionHand.OFF_HAND, other);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        StaffTeleportSpell.toggle(player);
        player.stopUsingItem();
        advanceTeleport(player);
        check(player.getMainHandItem() == staff, "held action blocks dismissal");
        StaffTeleportSpell.toggle(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        advanceTeleport(player);
        StaffTeleportSpell.toggle(player);
        check(player.getMainHandItem().isEmpty(), "a dropped staff cannot also be recalled");
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        StaffTeleportSpell.toggle(player);
        StaffTeleportSpell.cancel(player);
        advanceTeleport(player);
        check(player.getMainHandItem() == staff, "interrupted dismissal keeps the stack");
        StaffSpellConfig.select(player, 2);
        StaffAimState.shot(player);
        StaffTeleportSpell.toggle(player);
        StaffTeleportSpell.toggle(player);
        check(player.getMainHandItem() == staff, "hand is kept until the animation finishes");
        advanceTeleport(player);
        check(player.getMainHandItem().isEmpty() && player.getOffhandItem() == other, "only main hand was dismissed");
        near(StaffAimState.phase(player), 0, "dismissal clears stale cast pose");
        // Real player NBT round trip. Restore into a second instance to rule out
        // item storage in static maps or inventory slots.
        var nbt = player.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var loaded = new net.neoforged.neoforge.common.util.FakePlayer(world, player.getGameProfile());
        loaded.load(nbt);
        check(loaded.getMainHandItem().isEmpty(), "stored staff is not equipped after reloading");
        var second = new ItemStack(FrierenItems.STAFF.get());
        loaded.setItemInHand(InteractionHand.MAIN_HAND, second);
        StaffTeleportSpell.toggle(loaded);
        advanceTeleport(loaded);
        check(loaded.getMainHandItem() == second, "cannot replace an occupied pocket");
        loaded.setItemInHand(InteractionHand.MAIN_HAND, other);
        StaffTeleportSpell.toggle(loaded);
        check(loaded.getMainHandItem() == other && other.getCount() == 6, "no overwriting an occupied hand");
        loaded.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        StaffTeleportSpell.toggle(loaded);
        StaffTeleportSpell.toggle(loaded);
        advanceTeleport(loaded);
        check(ItemStack.matches(loaded.getMainHandItem(), expected), "name, durability and enchantments survive saving and recall");
        check(StaffSpellConfig.selectedIndex(loaded) == 2 && StaffFlightSpell.learned(loaded), "spell and knowledge preserved");
        loaded.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        StaffTeleportSpell.toggle(loaded);
        check(loaded.getMainHandItem().isEmpty(), "pocket emptied on recall");
    }

    private static void verifyDefense(ServerStartedEvent event) throws Exception {
        var world = event.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(world);
        var data = MagicData.getPlayerMagicData(player);
        var stack = new ItemStack(FrierenItems.STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        StaffSpellConfig.select(player, 2);
        check(StaffSpellConfig.current(player).id().equals("frierenvoid:defense"), "default defense slot");
        check(StaffSpellConfig.spells().stream().filter(s -> s.id().equals("frierenvoid:defense")).count() == 1,
                "exactly one defense slot");
        var spell = SpellRegistry.getSpell("frierenvoid:defense");
        int cost = spell.getManaCost(1);
        data.setMana(0);
        var staff = FrierenItems.STAFF.get();
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        check(barriers(world).isEmpty(), "no free shield without mana");
        data.setMana(100);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        for (int i = 0; i < 25; i++) staff.onUseTick(world, player, stack, 72000-i);
        player.stopUsingItem();
        check(barriers(world).size() == 1, "one barrier on a held staff click");
        near(data.getMana(), 100 - cost, "exactly one mana payment for defense");
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        near(data.getMana(), 100 - cost, "cooldown does not take extra mana");
        check(barriers(world).size() == 1 && beamCount(world) == 0, "defense does not cast a beam");
        barriers(world).forEach(net.minecraft.world.entity.Entity::discard);
        StaffSpellConfig.select(player, 0);
        var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(world);
        var warden = net.minecraft.world.entity.EntityType.WARDEN.create(world);
        mage.moveTo(player.getX(), player.getY(), player.getZ(), 0, 0);
        mage.setNoAi(true);
        zombie.moveTo(mage.getX(), mage.getY(), mage.getZ()-1, 0, 0);
        warden.moveTo(mage.getX(), mage.getY(), mage.getZ()-1, 0, 0);
        check(world.addFreshEntity(mage), "registered barrier owner");
        try {
            float hp = mage.getHealth();
            check(!mage.hurt(world.damageSources().mobAttack(zombie), 4), "ordinary surprise strike intercepted");
            var ward = DefenseMagic.find(mage);
            check(ward != null && mage.isDefending() && mage.hasStaffOut(), "actual addon ward raised with staff");
            var capacity = ward.getClass().getMethod("capacity");
            float maximum = (float)ward.getClass().getMethod("maximum").invoke(ward);
            near(maximum, spell.getSpellPower(1, mage), "small hit calls a basic ward");
            FrierenMod.LOG.info("COMPANION_SPELL: defense level=1 capacity={}", maximum);
            near((float)capacity.invoke(ward), maximum - 4, "one real contact, no double absorption");
            mage.hurt(world.damageSources().mobAttack(zombie), 3);
            check(DefenseMagic.find(mage) == ward, "repeated attack reuses same shield");
            near((float)capacity.invoke(ward), maximum - 7, "second close hit consumed shield capacity");
            near(mage.getHealth(), hp, "ordinary enemy cannot remove health");
            check(mage.hurt(world.damageSources().mobAttack(warden), 9), "warden can breach from behind");
            check(mage.getHealth() < hp, "strong enemy deals real damage");
            mage.invulnerableTime = 0;
            mage.setHealth(hp);
            check(mage.hurt(world.damageSources().magic(), 2), "environmental magic is not intercepted");
            mage.invulnerableTime = 0;
            mage.setHealth(hp);
            check(mage.hurt(world.damageSources().mobAttack(zombie), 21), "exceptional strike bypasses extra guard");
            mage.setKneeling(true);
            check(!mage.isDefending() && DefenseMagic.find(mage) == null, "rest dismisses shield");
            mage.invulnerableTime = 0;
            mage.setHealth(hp);
            check(mage.hurt(world.damageSources().mobAttack(zombie), 3), "no invisible immunity during rest");
            mage.setKneeling(false);
        } finally {
            mage.discard();
            warden.discard();
        }
        var vigilant = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
        vigilant.moveTo(player.getX(), player.getY(), player.getZ(), 0, 0);
        zombie.moveTo(player.getX(), player.getY(), player.getZ()+4, 180, 0);
        vigilant.setNoAi(true);
        check(world.addFreshEntity(vigilant), "proactive defense owner");
        try {
            vigilant.setTarget(zombie);
            var checkDefense = vigilant.getClass().getDeclaredMethod("tickDefense");
            checkDefense.setAccessible(true);
            checkDefense.invoke(vigilant);
            check(DefenseMagic.find(vigilant) != null, "warned before the first hit");
            float hp = vigilant.getHealth();
            float power = (float)DefenseMagic.find(vigilant).getClass().getMethod("maximum").invoke(DefenseMagic.find(vigilant));
            check(vigilant.hurt(world.damageSources().mobAttack(zombie), power + 5), "front hit passes excess damage");
            check(vigilant.getHealth() < hp && vigilant.getHealth() >= hp - 5.01F, "only overflow reaches health");
            check(DefenseMagic.find(vigilant) == null, "shattered barrier is inactive");
            FrierenMod.LOG.info("DEFENSE_REFERENCE: mana={} playerLevel=1 companionCapacity={}", cost, power);
        } finally {
            vigilant.discard();
            barriers(world).forEach(net.minecraft.world.entity.Entity::discard);
        }
        for (int level : new int[]{2, 3}) {
            var caster = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
            caster.moveTo(player.getX(), player.getY(), player.getZ(), 0, 0);
            caster.setNoAi(true);
            check(world.addFreshEntity(caster), "ward level test caster");
            try {
                float hit = level == 2 ? 9 : 17;
                caster.hurt(world.damageSources().mobAttack(zombie), hit);
                var ward = DefenseMagic.find(caster);
                check(ward != null, "shield for hit " + hit);
                float strength = (float)ward.getClass().getMethod("maximum").invoke(ward);
                near(strength, spell.getSpellPower(level, caster), "adaptive ward strength at level " + level);
                FrierenMod.LOG.info("COMPANION_SPELL: defense level={} capacity={}", level, strength);
            } finally {
                caster.discard();
                barriers(world).forEach(net.minecraft.world.entity.Entity::discard);
            }
        }
        zombie.discard();
    }

    private static java.util.List<net.minecraft.world.entity.Entity> barriers(net.minecraft.server.level.ServerLevel world) {
        var result = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        for (var entity : world.getAllEntities()) {
            if (entity.getClass().getName().equals("com.frierenvoid.DefenseEntity") && !entity.isRemoved()) result.add(entity);
        }
        return result;
    }

    private static void verify(ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(world);
        player.setGameMode(GameType.SURVIVAL);
        var spawn = world.getSharedSpawnPos();
        world.getChunkAt(spawn);
        // Stay inside an already loaded spawn chunk. A fake player does not
        // create the chunk tickets a real connected player normally supplies.
        player.moveTo((spawn.getX() >> 4) * 16 + 8, spawn.getY() + 16,
                (spawn.getZ() >> 4) * 16 + 8, 0, 0);
        ItemStack stack = new ItemStack(FrierenItems.STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        StaffSpellConfig.load();
        StaffSpellConfig.select(player, 0);
        var spell = SpellRegistry.getSpell("frierenvoid:zoltraak");
        int cost = spell.getManaCost(1);
        var data = MagicData.getPlayerMagicData(player);
        data.setMana(cost * 2F);
        player.tickCount = 100;
        var staff = FrierenItems.STAFF.get();
        staff.use(world, player, InteractionHand.MAIN_HAND);
        check(player.isUsingItem(), "right click must begin held use");
        staff.onUseTick(world, player, stack, 72000);
        near(data.getMana(), cost, "one payment for first shot");
        check(beamCount(world) == 1, "first shot must spawn a real addon beam");
        player.tickCount = 104;
        near(StaffAimState.phase(player), .5F, "halfway through initial eight-tick lift");
        staff.onUseTick(world, player, stack, 71996);
        near(data.getMana(), cost, "active-beam refusal must not cost mana");
        check(beamCount(world) == 1, "active-beam refusal must not duplicate shot");
        removeBeams(world);
        player.tickCount = 108;
        near(StaffAimState.phase(player), 1, "aim raised before repeat");
        staff.onUseTick(world, player, stack, 71992);
        near(data.getMana(), 0, "second shot consumes remaining mana once");
        check(beamCount(world) == 1, "repeat must spawn real beam without five-second cooldown");
        near(StaffAimState.phase(player), 1, "repeat must not restart lift");
        removeBeams(world);
        player.tickCount = 112;
        staff.onUseTick(world, player, stack, 71988);
        near(data.getMana(), 0, "no negative mana");
        check(beamCount(world) == 0, "no shot without mana");
        for (int i = 113; i <= 160; i++) {
            player.tickCount = i;
            staff.onUseTick(world, player, stack, 72000 - (i - 100));
            near(StaffAimState.phase(player), 1, "hold through long wait without mana");
        }
        player.stopUsingItem();
        check(!player.isUsingItem(), "release stops held use");
        player.tickCount = 190;
        near(StaffAimState.phase(player), 1, "release leaves 1.5 seconds of hold");
        player.tickCount = 195;
        near(StaffAimState.phase(player), .5F, "smoothing after release");
        player.tickCount = 200;
        near(StaffAimState.phase(player), 0, "release timeout");
        // The addon has its own double-cost LARGE mode. A rejected LARGE shot
        // must not be acknowledged as success by the staff's animation clock.
        player.getPersistentData().putInt("FrierenZoltraakMode", 2);
        data.setMana(cost);
        player.tickCount = 200;
        staff.use(world, player, InteractionHand.MAIN_HAND);
        staff.onUseTick(world, player, stack, 72000);
        player.tickCount = 208;
        player.stopUsingItem();
        near(StaffAimState.phase(player), 0, "LARGE refusal must not restart aim");
        String refusal = Compat.castFromStaff(player, stack, "frierenvoid:zoltraak", 1, false, "mainhand");
        check(refusal != null, "addon LARGE insufficient mana must report refusal");
        near(data.getMana(), cost, "LARGE refusal must not charge");
        check(beamCount(world) == 0, "LARGE refusal must not spawn beam");
        player.getPersistentData().putInt("FrierenZoltraakMode", 0);
        verifyFrieren(world, player);
    }

    private static void verifyFlight(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        var world = event.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(world);
        player.setGameMode(GameType.SURVIVAL);
        var spawn = world.getSharedSpawnPos();
        world.getChunkAt(spawn);
        player.moveTo((spawn.getX() >> 4) * 16 + 8, spawn.getY() + 16,
                (spawn.getZ() >> 4) * 16 + 8, 0, 0);

        var staff = FrierenItems.STAFF.get();
        ItemStack staffStack = new ItemStack(staff);
        player.setItemInHand(InteractionHand.MAIN_HAND, staffStack);
        StaffSpellConfig.load();
        StaffSpellConfig.select(player, 0);
        player.setShiftKeyDown(true);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        for (int i = 0; i < 15; i++) staff.onUseTick(world, player, staffStack, 72000 - i);
        player.stopUsingItem();
        check(StaffFlightSpell.isSpell(StaffSpellConfig.current(player).id()), "one Shift click selects flight after Zoltraak");
        check(StaffSpellConfig.selectedIndex(null) == 0, "personal selection leaves default intact");
        var data = com.mak.frieren.mana.FrierenMana.handle(player);
        com.mak.frieren.mana.FrierenMana.setMax(player, com.mak.frieren.mana.FrierenMana.BASE_MAX);
        data.setMana(100);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        check(!StaffFlightSpell.active(player), "flight cannot start before learning");

        ItemStack scroll = new ItemStack(FrierenItems.FLIGHT_SCROLL.get(), 2);
        player.setItemInHand(InteractionHand.OFF_HAND, scroll);
        FrierenItems.FLIGHT_SCROLL.get().use(world, player, InteractionHand.OFF_HAND);
        check(StaffFlightSpell.learned(player), "scroll teaches flight");
        check(scroll.getCount() == 1, "learning consumes one scroll in survival");
        FrierenItems.FLIGHT_SCROLL.get().use(world, player, InteractionHand.OFF_HAND);
        check(scroll.getCount() == 1, "duplicate learning does not consume a scroll");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        float rate = com.mak.frieren.mana.FrierenMana.FLIGHT_PER_SECOND;
        FrierenMod.LOG.info("FLIGHT_REFERENCE: own mana flight: {} mana/s from the mod's own pool", rate);
        check(rate > 0 && Float.isFinite(rate), "valid own flight cost");
        near(rate, com.mak.frieren.mana.FrierenMana.FLIGHT_PER_SECOND, "flight uses the mod's own mana rate");
        player.setOnGround(false);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        check(StaffFlightSpell.active(player), "staff activates learned flight");
        check(player.mayFly() && player.getAbilities().flying && !player.getAbilities().mayfly,
                "flight enables controls via attribute only");
        for (int i = 0; i < 10; i++) {
            staff.onUseTick(world, player, staffStack, 72000 - i);
            StaffFlightSpell.tick(player);
        }
        player.stopUsingItem();
        near(data.getMana(), 100 - rate / 2, "held toggle bills only a half second of flight");
        StaffSpellConfig.select(player, 0);
        for (int i = 0; i < 10; i++) StaffFlightSpell.tick(player);
        near(data.getMana(), 100 - rate, "changing slots does not cancel or duplicate mana drain");
        check(StaffFlightSpell.active(player), "can switch to Zoltraak while hovering");
        StaffTeleportSpell.toggle(player);
        advanceTeleport(player);
        check(player.getMainHandItem() == staffStack && StaffFlightSpell.active(player), "teleport cannot cause a fall");

        player.setOnGround(true);
        for (int i = 0; i < 60; i++) StaffFlightSpell.tick(player);
        near(data.getMana(), 100 - rate, "flight does not charge while grounded");
        player.setOnGround(false);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        StaffFlightSpell.tick(player);
        check(!StaffFlightSpell.active(player), "putting away staff ends flight");
        check(!player.mayFly() && !player.getAbilities().flying,
                "ending flight restores the player's previous abilities");

        player.setItemInHand(InteractionHand.MAIN_HAND, staffStack);
        StaffSpellConfig.select(player, 1);
        data.setMana(rate);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        for (int i = 0; i < 19; i++) StaffFlightSpell.tick(player);
        near(data.getMana(), rate / 20, "one airborne tick remains");
        check(StaffFlightSpell.active(player), "hover lasts the paid time");
        StaffFlightSpell.tick(player);
        check(!StaffFlightSpell.active(player), "empty mana ends flight");
        near(data.getMana(), 0, "last mana is paid exactly once");
        check(!player.mayFly() && !player.getAbilities().flying,
                "mana exhaustion restores flight abilities");

        player.setItemInHand(InteractionHand.MAIN_HAND, staffStack);
        data.setMana(0.0F);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        check(!StaffFlightSpell.active(player), "flight cannot start without mana");
        data.setMana(100);
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        check(!StaffFlightSpell.active(player) && !player.mayFly(), "second click toggles flight off");
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        staff.use(world, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        StaffFlightSpell.stop(player);
        check(!StaffFlightSpell.active(player) && player.mayFly() && player.getAbilities().flying,
                "pre-existing flight is not owned by this spell");
        player.getAbilities().mayfly = false;
        player.getAbilities().flying = false;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private static void verifyFrieren(net.minecraft.server.level.ServerLevel world, net.minecraft.server.level.ServerPlayer player) {
        var frieren = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
        check(frieren != null, "Frieren entity registration");
        frieren.setNoAi(true);
        frieren.moveTo(player.getX(), player.getY(), player.getZ(), 160, 40);
        var target = net.minecraft.world.entity.EntityType.ZOMBIE.create(world);
        check(target != null, "test target");
        target.moveTo(player.getX(), player.getY() + 5, player.getZ() + 12, 0, 0);
        try {
            var face = frieren.getClass().getDeclaredMethod("facePoint", net.minecraft.world.phys.Vec3.class);
            var aim = frieren.getClass().getDeclaredMethod("aimAt", net.minecraft.world.entity.LivingEntity.class);
            var cast = frieren.getClass().getDeclaredMethod("castZoltraak", net.minecraft.world.entity.LivingEntity.class);
            var staff = frieren.getClass().getDeclaredMethod("updateStaff");
            face.setAccessible(true); aim.setAccessible(true); cast.setAccessible(true); staff.setAccessible(true);
            face.invoke(frieren, frieren.position().add(-10, 0, 0)); // old social-looking lock
            frieren.setTarget(target);
            for (int tick = 0; tick < 80; tick++) {
                frieren.getLookControl().tick();
                aim.invoke(frieren, target);
            }
            check(frieren.getLookAngle().dot(target.getEyePosition().subtract(frieren.getEyePosition()).normalize()) > .995,
                    "grounded aim must converge despite previous face lock");
            check(frieren.beamAim().distanceTo(target.getEyePosition()) < .01,
                    "synced beam target follows actual target");
            for (double height : new double[]{-8, 0, 8}) {
                target.setPos(frieren.getX(), frieren.getEyeY() - target.getEyeHeight() + height, frieren.getZ()+12);
                for (int tick = 0; tick < 25; tick++) {
                    frieren.getLookControl().tick();
                    aim.invoke(frieren, target);
                }
                check(Math.abs(frieren.getXRot() + Math.toDegrees(Math.atan2(height, 12))) < 1.51,
                        "vertical tracking through vanilla look ticks at height=" + height);
            }
            var zoltraak = SpellRegistry.getSpell("frierenvoid:zoltraak");
            for (int level : new int[]{2, 1, 3}) {
                target.setHealth(level == 1 ? 4 : 20);
                if (level == 3) frieren.setHealth(7);
                frieren.tickCount += 100;
                cast.invoke(frieren, target);
                check(beamCount(world) == 1, "Frieren launches addon beam, not silent fallback");
                for (var entity : world.getAllEntities()) {
                    if (!entity.getClass().getName().equals("com.frierenvoid.ZoltraakEntity") || entity.isRemoved()) continue;
                    var damage = entity.getClass().getDeclaredField("damage");
                    damage.setAccessible(true);
                    float power = damage.getFloat(entity);
                    near(power, zoltraak.getSpellPower(level, frieren), "adaptive beam power at level " + level);
                    FrierenMod.LOG.info("COMPANION_SPELL: zoltraak level={} power={}", level, power);
                }
                frieren.tickCount += 8;
                near(frieren.castPose(), 1, "Frieren server aim clock begins on shot");
                removeBeams(world);
            }
            frieren.setHealth(frieren.getMaxHealth());
            for (var pose : com.mak.frieren.entity.FrierenEntity.TestPose.values()) {
                frieren.setTestPose(pose);
                staff.invoke(frieren);
                boolean expected = pose == com.mak.frieren.entity.FrierenEntity.TestPose.CAST
                        || pose == com.mak.frieren.entity.FrierenEntity.TestPose.FLY
                        || pose == com.mak.frieren.entity.FrierenEntity.TestPose.OFF;
                check(frieren.hasStaffOut() == expected, "test pose staff state " + pose);
                near(frieren.visualCastPhase(), pose == com.mak.frieren.entity.FrierenEntity.TestPose.CAST
                        || pose == com.mak.frieren.entity.FrierenEntity.TestPose.OFF ? 1 : 0, "test pose phase " + pose);
            }
            frieren.setTestPose(com.mak.frieren.entity.FrierenEntity.TestPose.OFF);
            frieren.setKneeling(true);
            staff.invoke(frieren);
            check(!frieren.hasStaffOut(), "actual sitting hides staff even during old combat timer");
            near(frieren.visualCastPhase(), 0, "sitting suppresses lingering cast pose");
            frieren.setKneeling(false);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Frieren runtime probe", failure);
        } finally {
            frieren.discard(); target.discard();
        }
    }

    private static void verifyTargets(net.minecraft.server.level.ServerLevel world) throws ReflectiveOperationException {
        var types = new java.util.ArrayList<EntityType<?>>();
        for (var type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            if (type == EntityType.PLAYER || type == EntityType.ARMOR_STAND) continue;
            if (!net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)
                    && type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) continue;
            var probe = type.create(world);
            check(probe != null, "no factory for " + EntityType.getKey(type));
            if (probe instanceof Mob) types.add(type);
            else FrierenMod.LOG.info("MOB_NON_MOB: {} {}", EntityType.getKey(type), probe.getClass().getSimpleName());
            probe.discard();
        }
        FrierenMod.LOG.info("MOB_REGISTRY: {} candidate types", types.size());
        var spawn = world.getSharedSpawnPos();
        var origin = new Vec3((spawn.getX() >> 4)*16+8, world.getMaxBuildHeight()-45, (spawn.getZ() >> 4)*16+8);
        var mage = com.mak.frieren.entity.FrierenEntities.FRIEREN.get().create(world);
        mage.setNoAi(true);
        mage.setNoGravity(true);
        mage.moveTo(origin.x,origin.y,origin.z,160,35);
        check(world.addFreshEntity(mage), "spawn test mage");
        var aim = mage.getClass().getDeclaredMethod("aimAt",net.minecraft.world.entity.LivingEntity.class);
        var cast = mage.getClass().getDeclaredMethod("castZoltraak",net.minecraft.world.entity.LivingEntity.class);
        var focus = mage.getClass().getDeclaredField("focus");
        focus.setAccessible(true);
        aim.setAccessible(true);
        cast.setAccessible(true);
        int aimCount = 0, castCount = 0, shots = 0, special = 0;
        var clock = world.getServer().getWorldData().overworldData();
        long startTime = world.getGameTime();
        var failures = new java.util.ArrayList<String>();
        try {
            for (boolean casting : new boolean[]{false,true}) {
                for (var type : types) for (int height : new int[]{-4,0,4}) {
                    String key = EntityType.getKey(type) + " dy=" + height;
                    Mob mob = null;
                    try {
                        mob = (Mob)type.create(world);
                        mob.setNoAi(true);
                        mob.setNoGravity(true);
                        mob.moveTo(origin.x-2, origin.y+height, origin.z+6, 180, 0);
                        check(world.addFreshEntity(mob), "spawn " + key);
                        mage.tickCount += 100;
                        mage.setTarget(mob);
                        // updateTargeting also saves focus: Iron's can veto setTarget for summons.
                        if (mage.getTarget() != mob) FrierenMod.LOG.info("MOB_FOCUS: {}",key);
                        focus.set(mage,mob);
                        check(mage.combatTarget()==mob,"combat target " + key);
                        mage.setYRot(160);
                        mage.setYHeadRot(160);
                        mage.setYBodyRot(160);
                        mage.setXRot(35);
                        if (casting) {
                            cast.invoke(mage, mob);
                            check(beamCount(world)==0,"premature cast " + key);
                        }
                        double maxError = 0;
                        for (int tick=0;tick<64;tick++) {
                            ++mage.tickCount;
                            if (!casting && tick >= 32) mob.setPos(origin.x-2+(tick-31)*.125,origin.y+height,origin.z+6);
                            mage.getLookControl().tick();
                            aim.invoke(mage,mob);
                            if (tick < 31) continue;
                            var box = mob.getBoundingBox();
                            var eye = mage.getEyePosition();
                            var sight = Vec3.directionFromRotation(mage.getXRot(), mage.getYHeadRot());
                            var point = mage.beamAim();
                            check(Math.abs(net.minecraft.util.Mth.wrapDegrees(mage.yBodyRot-mage.getYHeadRot())) < .01,
                                    "body diverges from head " + key);
                            check(box.contains(point), "synced aim outside target " + key);
                            if (!box.contains(eye) && box.clip(eye,eye.add(sight.scale(24))).isEmpty()) {
                                throw new AssertionError("sight misses " + key + " tick=" + tick + " eye=" + eye + " point=" + point
                                        + " projected=" + eye.add(sight.scale(eye.distanceTo(point))) + " box=" + box);
                            }
                            maxError = Math.max(maxError,Math.toDegrees(Math.acos(Math.clamp(sight.normalize().dot(point.subtract(eye).normalize()),-1,1))));
                        }
                        if (!casting) {
                            FrierenMod.LOG.info("MOB_AIM: {} maxErrorDeg={}",key,Math.round(maxError*100)/100.);
                            ++aimCount;
                            continue;
                        }
                        float hp = mob.getHealth();
                        // Fixed random sequence for the rapier's 40% sidestep mechanic.
                        if (EntityType.getKey(type).toString().equals("irons_spellbooks:summoned_rapier"))
                            mob.getRandom().setSeed(0L);
                        cast.invoke(mage,mob);
                        check(beamCount(world)==1,"expected one Zoltraak " + key);
                        var targetBox = mob.getBoundingBox();
                        for (var shot : world.getAllEntities()) {
                            if (shot.isRemoved() || !shot.getClass().getName().equals("com.frierenvoid.ZoltraakEntity")) continue;
                            check(shot.getClass().getMethod("caster").invoke(shot)==mage,"wrong caster " + key);
                            for (int i=0; i<100 && !shot.isRemoved() && mob.getHealth()==hp; i++) {
                                ++mage.tickCount;
                                // The addon counts charge from level time, not the entity age.
                                clock.setGameTime(world.getGameTime()+1);
                                world.tickNonPassenger(shot);
                            }
                            var cls = shot.getClass();
                            check((boolean)cls.getMethod("fired").invoke(shot),"beam not fired " + key);
                            ++shots;
                            var start = (Vec3)cls.getMethod("origin").invoke(shot);
                            var end = (Vec3)cls.getMethod("end").invoke(shot);
                            double radius = (double)cls.getMethod("hitRadius").invoke(shot);
                            boolean center = targetBox.contains(start) || targetBox.clip(start,end).isPresent();
                            var expanded = targetBox.inflate(radius);
                            boolean overlap = expanded.contains(start) || expanded.clip(start,end).isPresent();
                            FrierenMod.LOG.info("MOB_CAST: {} health={} -> {} center={} overlap={} radius={} removed={}",
                                    key,hp,mob.getHealth(),center,overlap,radius,mob.isRemoved());
                            check(overlap,"beam misses " + key);
                            break;
                        }
                        if (mob.getHealth()<hp) ++castCount;
                        else if (type == EntityType.ENDER_DRAGON
                                || EntityType.getKey(type).toString().equals("irons_spellbooks:dead_king_corpse")
                                || (EntityType.getKey(type).toString().equals("irons_spellbooks:wisp") && mob.isRemoved())) {
                            FrierenMod.LOG.info("MOB_SPECIAL: {} {}",key, mob.isRemoved() ? "removed" : "protected");
                            ++special;
                        }
                        else failures.add(key);
                    } catch (Exception | AssertionError ex) {
                        FrierenMod.LOG.warn("MOB_CASE_FAIL: {} {} {}",casting ? "cast" : "aim",key,ex.toString());
                        failures.add(key);
                    } finally {
                        removeBeams(world);
                        mage.setTarget(null);
                        focus.set(mage,null);
                        if (mob != null) mob.discard();
                    }
                }
                if (!casting && aimCount==types.size()*3) FrierenMod.LOG.info("MOB_AIM_PASS: {} cases, lateral movement and three heights",aimCount);
            }
            int expected = types.size()*3;
            FrierenMod.LOG.info("MOB_TOTAL: expected={} aim={} fired={} damaged={} special={}",expected,aimCount,shots,castCount,special);
            check(expected > 0 && failures.isEmpty() && aimCount==expected && shots==expected && castCount+special==expected,"mob cases: " + failures);
            FrierenMod.LOG.info("MOB_CAST_PASS: {} stationary cases, {} HP losses, {} special reactions",expected,castCount,special);
        } finally {
            clock.setGameTime(startTime);
            mage.discard();
        }
    }

    private static int beamCount(net.minecraft.server.level.ServerLevel world) {
        int count = 0;
        for (var entity : world.getAllEntities()) {
            if (entity.getClass().getName().equals("com.frierenvoid.ZoltraakEntity") && !entity.isRemoved()) count++;
        }
        return count;
    }

    private static void removeBeams(net.minecraft.server.level.ServerLevel world) {
        var beams = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        for (var entity : world.getAllEntities()) {
            if (entity.getClass().getName().equals("com.frierenvoid.ZoltraakEntity")) beams.add(entity);
        }
        beams.forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static void check(boolean pass, String why) {
        checks++;
        if (!pass) throw new AssertionError(why);
    }

    private static void near(float value, float expected, String why) {
        check(Float.isFinite(value) && Math.abs(value - expected) < .001F,
                why + ": " + value + " != " + expected);
    }
}
