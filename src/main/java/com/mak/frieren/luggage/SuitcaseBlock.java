package com.mak.frieren.luggage;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class SuitcaseBlock extends BaseEntityBlock {
    private static final MapCodec<SuitcaseBlock> CODEC = simpleCodec(SuitcaseBlock::new);
    private static final VoxelShape NS = Shapes.or(box(1,0,6,15,10,10), box(5,10,7.5,11,12,8.5));
    private static final VoxelShape EW = Shapes.or(box(6,0,1,10,10,15), box(7.5,10,5,8.5,12,11));

    public SuitcaseBlock() {
        this(Properties.of().strength(.7F, 3F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
    }
    private SuitcaseBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.OPEN,false));
    }
    @Override protected MapCodec<SuitcaseBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.OPEN);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,ctx.getHorizontalDirection().getOpposite());
    }
    @Override public SuitcaseEntity newBlockEntity(BlockPos pos, BlockState state) { return new SuitcaseEntity(pos,state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        boolean northSouth = state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis()==Direction.Axis.Z;
        if (state.getValue(BlockStateProperties.OPEN)) {
            return switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
                case NORTH -> Shapes.or(box(1,0,3,15,3,13),box(1,3,11,15,13,13));
                case SOUTH -> Shapes.or(box(1,0,3,15,3,13),box(1,3,3,15,13,5));
                case EAST -> Shapes.or(box(3,0,1,13,3,15),box(3,3,1,5,13,15));
                default -> Shapes.or(box(3,0,1,13,3,15),box(11,3,1,13,13,15));
            };
        }
        return northSouth ? NS : EW;
    }
    @Override protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (level.getBlockEntity(pos) instanceof SuitcaseEntity bag) bag.recheck();
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator()) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof SuitcaseEntity bag)) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            // Shift+ПКМ забирает поставленный кейс обратно вместе с содержимым — ломать блок не нужно.
            if (!level.isClientSide) {
                bag.ejectViewers();
                ItemStack stack = new ItemStack(this);
                stack.applyComponents(bag.collectComponents());
                level.removeBlock(pos, false);
                level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, .8F, .8F + level.random.nextFloat() * .4F);
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) player.openMenu(bag);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // Creative skips the loot table. Preserve a filled case just like a shulker box.
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof SuitcaseEntity bag && !bag.isEmpty()) {
            ItemStack drop = new ItemStack(this);
            drop.applyComponents(bag.collectComponents());
            popResource(level,pos,drop);
        }
        return super.playerWillDestroy(level,pos,state,player);
    }
}
