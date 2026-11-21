package org.jd.infestusfrontier.vigil;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jd.infestusfrontier.foundation.FacingShapes;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.jetbrains.annotations.Nullable;

/**
 * A supplied nest and its fixed territory. Breaking releases tickets; unloading does not. The block state shows the
 * nest: {@link #EGG} while a seeded egg waits to wake, and a feeding duct on each side a Feeder joins
 * (FeedingDucts).
 */
public final class VigilNestBlock extends BaseEntityBlock {
    private static final MapCodec<VigilNestBlock> CODEC = simpleCodec(VigilNestBlock::new);
    public static final BooleanProperty EGG = BooleanProperty.create("egg");

    /** The model's boxes as {x1, y1, z1, x2, y2, z2}: root foot, bowl and lip, four ribs and their tips. */
    static final double[][] BOXES = {
        {1, 0, 1, 15, 2, 15},
        {2, 2, 2, 14, 7, 14},
        {1.5, 2, 1.5, 3, 9, 3},
        {13, 2, 1.5, 14.5, 9, 3},
        {1.5, 2, 13, 3, 9, 14.5},
        {13, 2, 13, 14.5, 9, 14.5},
        {2.5, 9, 2.5, 4, 12, 4},
        {12, 9, 2.5, 13.5, 12, 4},
        {2.5, 9, 12, 4, 12, 13.5},
        {12, 9, 12, 13.5, 12, 13.5}
    };

    /** The waiting egg, standing in the bowl. */
    static final double[][] EGG_BOXES = {{5.5, 5, 5.5, 10.5, 11, 10.5}};

    private static final VoxelShape[] EMPTY_SHAPES =
            FeedingDucts.shapes(FacingShapes.of(BOXES).get(Direction.NORTH));
    private static final VoxelShape[] EGG_SHAPES = FeedingDucts.shapes(Shapes.or(
            FacingShapes.of(BOXES).get(Direction.NORTH),
            FacingShapes.of(EGG_BOXES).get(Direction.NORTH)));

    VigilNestBlock(Properties properties) {
        super(properties);
        registerDefaultState(FeedingDucts.unjoined(stateDefinition.any()).setValue(EGG, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(EGG);
        FeedingDucts.JOINED.values().forEach(builder::add);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbour,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighbourPos) {
        return FeedingDucts.updated(state, side, neighbour, VigilModule.FEEDER.get());
    }

    @Override
    protected MapCodec<VigilNestBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(EGG) ? EGG_SHAPES : EMPTY_SHAPES)[FeedingDucts.mask(state)];
    }

    /** Placed by hand on a foundation, joined to the Feeders already beside it. */
    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return Organs.hasFoundation(context.getLevel(), context.getClickedPos())
                ? FeedingDucts.joined(
                        defaultBlockState(), context.getLevel(), context.getClickedPos(), VigilModule.FEEDER.get())
                : null;
    }

    /** The placer becomes the steward. */
    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Organs.placedBy(level, pos, placer);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VigilNestBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, VigilModule.NEST_ENTITY.get(), VigilNestBlockEntity::tick);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof VigilNestBlockEntity bank
                && stack.is(VigilModule.EGG.get())
                && !player.isShiftKeyDown()) {
            if (!level.isClientSide && bank.seed()) stack.shrink(1);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        ItemInteractionResult fluid = BiomassFluids.useOn(stack, level, pos, hit.getDirection(), player, hand);
        if (fluid != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) return fluid;
        return Organs.openScreen(stack, level, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return Organs.openScreen(level, pos, player).result();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())
                && level instanceof net.minecraft.server.level.ServerLevel server
                && level.getBlockEntity(pos) instanceof VigilNestBlockEntity nest) nest.shutdown(server, false, 0);
        super.onRemove(state, level, pos, next, moving);
    }
}
