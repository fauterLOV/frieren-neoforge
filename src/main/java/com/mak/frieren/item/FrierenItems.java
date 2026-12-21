package com.mak.frieren.item;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntities;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.entity.FrierenSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FrierenItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(FrierenMod.MOD_ID);

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, FrierenMod.MOD_ID);

    /** Summons her. One companion per player. */
    public static final DeferredItem<Item> STARTER_GRIMOIRE = ITEMS.register("grimoire",
            () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override
                public InteractionResult useOn(UseOnContext ctx) {
                    Level level = ctx.getLevel();
                    BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
                    if (!(level instanceof ServerLevel server)) {
                        return InteractionResult.SUCCESS;
                    }
                    if (FrierenSpawner.exists(server)) {
                        if (ctx.getPlayer() != null) {
                            ctx.getPlayer().displayClientMessage(
                                    com.mak.frieren.util.FrierenLang.line("frieren.spawn.already"), false);
                        }
                        return InteractionResult.CONSUME;
                    }
                    FrierenEntity f = FrierenSpawner.spawnAt(server, ctx.getPlayer(),
                            new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5),
                            ctx.getPlayer() == null ? 0 : ctx.getPlayer().getYRot());
                    if (f == null) return InteractionResult.CONSUME;

                    server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0F, 0.8F);
                    if (ctx.getPlayer() != null) {
                        ctx.getPlayer().displayClientMessage(
                                com.mak.frieren.util.FrierenLang.line("frieren.spawn.greeting"), false);
                    }
                    return InteractionResult.CONSUME;
                }
            });

    /** Fallback reagent for her magic when Iron's Spells is not installed. */
    /** Her staff: a real weapon item, so the hand holds it the vanilla way. */
    public static final DeferredItem<Item> STAFF = ITEMS.register("staff", StaffItem::new);
    public static final DeferredItem<com.mak.frieren.luggage.SuitcaseItem> SUITCASE =
            ITEMS.register("suitcase", com.mak.frieren.luggage.SuitcaseItem::new);

    /** Teaches the player the staff's personal flight spell. */
    public static final DeferredItem<Item> FLIGHT_SCROLL = ITEMS.register("flight_scroll", FlightScrollItem::new);

    /** Flower Field as a spell item; levels I–III are stored in a data component. */
    public static final DeferredItem<FlowerFieldItem> FLOWER_FIELD = ITEMS.register("flower_field", FlowerFieldItem::new);

    /** Mikheit as a spell item: analyzes a chest and tells a chest from a mimic. */
    public static final DeferredItem<MikheitItem> MIKHEIT = ITEMS.register("mikheit", MikheitItem::new);

    /** Sorganeil as a spell item: binds a creature whose whole body is in view. */
    public static final DeferredItem<SorganeilItem> SORGANEIL = ITEMS.register("sorganeil", SorganeilItem::new);

    /** Reelseiden as a spell item: one razor cut along the line of sight. */
    public static final DeferredItem<ReelseidenItem> REELSEIDEN = ITEMS.register("reelseiden", ReelseidenItem::new);

    /** Judradjim as a spell item: a fan of violet lightning in front of the caster. */
    public static final DeferredItem<JudradjimItem> JUDRAJIM = ITEMS.register("judradjim", JudradjimItem::new);

    /** Vollzanbel as a spell item: a torrent of hellfire in the cone ahead. */
    public static final DeferredItem<VollzanbelItem> VOLLZANBEL = ITEMS.register("vollzanbel", VollzanbelItem::new);

    /** Detoxification as a spell item: lifts poison, wither, nausea and hunger from the caster. */
    public static final DeferredItem<DetoxItem> DETOX = ITEMS.register("detox", DetoxItem::new);

    /** Diagnosis as a spell item: reads the illness and effects of a creature in sight. */
    public static final DeferredItem<DiagnosisItem> DIAGNOSIS = ITEMS.register("diagnosis", DiagnosisItem::new);

    /** Sharp Wire as a spell item: hangs a creature in sight on a razor wire. */
    public static final DeferredItem<SharpWireItem> SHARP_WIRE = ITEMS.register("sharp_wire", SharpWireItem::new);

    /** Identify Poison as a spell item: names the toxins in a creature in sight. */
    public static final DeferredItem<IdentifyPoisonItem> IDENTIFY_POISON = ITEMS.register("identify_poison", IdentifyPoisonItem::new);

    /** Three Spears of the Goddess as a spell item: three golden light spears at a creature in sight. */
    public static final DeferredItem<ThreeSpearsItem> THREE_SPEARS = ITEMS.register("three_spears", ThreeSpearsItem::new);

    /** Nephtyr as a spell item: a swarm of ice blades that gathers around the caster and strikes a creature in sight. */
    public static final DeferredItem<NephtyrItem> NEPHTYR = ITEMS.register("nephtyr", NephtyrItem::new);

    /** Catastravia as a spell item: a ring of stars that drops light arrows on a creature in sight. */
    public static final DeferredItem<CatastraviaItem> CATASTRAVIA = ITEMS.register("catastravia", CatastraviaItem::new);

    /** Own defensive magic (beta.34): the hexagonal barrier. */
    public static final DeferredItem<DefenseItem> DEFENSE = ITEMS.register("defense", DefenseItem::new);

    /** Own Zoltraak (beta.35): the white mages' beam and Qual's black version. */
    public static final DeferredItem<ZoltraakItem> ZOLTRAAK = ITEMS.register("zoltraak",
            () -> new ZoltraakItem(Zoltraak.SPELL_ID, net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<ZoltraakItem> BLACK_ZOLTRAAK = ITEMS.register("black_zoltraak",
            () -> new ZoltraakItem(Zoltraak.BLACK_SPELL_ID, net.minecraft.world.item.Rarity.EPIC));

    public static final DeferredItem<Item> ZOLTRAAK_CHARGE = ITEMS.register("zoltraak_charge",
            () -> new Item(new Item.Properties().stacksTo(16)));

    /** Creative-only shortcut, so she can be placed without the recipe. */
    public static final DeferredItem<Item> FRIEREN_SPAWN_EGG = ITEMS.register("frieren_spawn_egg",
            () -> new DeferredSpawnEggItem(FrierenEntities.FRIEREN, 0xE9E6DF, 0x7FA98A,
                    new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> MIMIC_EGG = ITEMS.register("coffer_mimic_spawn_egg",
            () -> new DeferredSpawnEggItem(FrierenEntities.MIMIC, 0x956229, 0x49281B, new Item.Properties()));

    public static final net.neoforged.neoforge.registries.DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.frieren"))
                    .icon(() -> new ItemStack(STARTER_GRIMOIRE.get()))
                    .displayItems((params, output) -> {
                        output.accept(STARTER_GRIMOIRE.get());
                        output.accept(FRIEREN_SPAWN_EGG.get());
                        output.accept(MIMIC_EGG.get());
                        output.accept(SUITCASE.get());
                        output.accept(ZOLTRAAK_CHARGE.get());
                        output.accept(STAFF.get());
                        output.accept(FLIGHT_SCROLL.get());
                        output.accept(FlowerFieldItem.of(1));
                        output.accept(FlowerFieldItem.of(2));
                        output.accept(FlowerFieldItem.of(3));
                        output.accept(MIKHEIT.get());
                        output.accept(SORGANEIL.get());
                        output.accept(REELSEIDEN.get());
                        output.accept(JUDRAJIM.get());
                        output.accept(VOLLZANBEL.get());
                        output.accept(DETOX.get());
                        output.accept(DIAGNOSIS.get());
                        output.accept(SHARP_WIRE.get());
                        output.accept(IDENTIFY_POISON.get());
                        output.accept(THREE_SPEARS.get());
                        output.accept(NEPHTYR.get());
                        output.accept(CATASTRAVIA.get());
                        output.accept(DEFENSE.get());
                        output.accept(ZOLTRAAK.get());
                        output.accept(BLACK_ZOLTRAAK.get());
                        // The addon's spells as ready scrolls, so her magic lives
                        // in her own tab instead of Iron's.
                        com.mak.frieren.compat.Compat.addSpellScrolls(output);
                    })
                    .build());

    private FrierenItems() {}
}
