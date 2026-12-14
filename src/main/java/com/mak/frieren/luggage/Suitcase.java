package com.mak.frieren.luggage;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

public final class Suitcase {
    private Suitcase() {}
    public static final int SIZE = 40;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FrierenMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, FrierenMod.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, FrierenMod.MOD_ID);
    public static final Supplier<SuitcaseBlock> BLOCK = BLOCKS.register("suitcase", SuitcaseBlock::new);
    public static final Supplier<BlockEntityType<SuitcaseEntity>> ENTITY = ENTITIES.register("suitcase",
            () -> BlockEntityType.Builder.of(SuitcaseEntity::new, BLOCK.get()).build(null));
    public static final Supplier<MenuType<SuitcaseMenu>> MENU = MENUS.register("suitcase",
            () -> IMenuTypeExtension.create(SuitcaseMenu::client));

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }
}
