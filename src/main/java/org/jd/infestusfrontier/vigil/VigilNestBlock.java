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
import org.jd.infestusfrontier.foundation.BodySections;
import org.jd.infestusfrontier.foundation.FacingShapes;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.jetbrains.annotations.Nullable;

/**
 * A supplied nest and its fixed territory. Breaking releases tickets; unloading does not. The block state shows the
 * nest: {@link #EGG} while a seeded egg waits to wake, and the body section it grows on each side a Feeder joins
 * (FeedingDucts).
 */
public final class VigilNestBlock extends BaseEntityBlock {
    private static final MapCodec<VigilNestBlock> CODEC = simpleCodec(VigilNestBlock::new);
    public static final BooleanProperty EGG = BooleanProperty.create("egg");

    /**
     * The model's boxes as {x1, y1, z1, x2, y2, z2}: root foot, the mound, its crater rim and lip and the four claws
     * (art/gen_power_vigil.py, vigil_nest).
     */
    static final double[][] BOXES = {
        {1, 0, 1, 15, 2, 15},
        {2.5, 2, 2.5, 13.5, 8, 13.5},
        {3.5, 8, 3.5, 12.5, 12.5, 5.5},
        {3.5, 8, 10.5, 12.5, 12.5, 12.5},
        {3.5, 8, 5.5, 5.5, 12.5, 10.5},
        {10.5, 8, 5.5, 12.5, 12.5, 10.5},
        {4.5, 12.5, 4.5, 11.5, 13.5, 5.5},
        {4.5, 12.5, 10.5, 11.5, 13.5, 11.5},
        {4.5, 12.5, 5.5, 5.5, 13.5, 10.5},
        {10.5, 12.5, 5.5, 11.5, 13.5, 10.5},
        {4.5, 13.5, 4.5, 6, 16, 6},
        {10, 13.5, 4.5, 11.5, 16, 6},
        {4.5, 13.5, 10, 6, 16, 11.5},
        {10, 13.5, 10, 11.5, 16, 11.5}
    };

    /** The waiting egg, standing in the crater. */
    static final double[][] EGG_BOXES = {{5.5, 8, 5.5, 10.5, 13.5, 10.5}};

    private static final VoxelShape[] EMPTY_SHAPES =
            BodySections.horizontalShapes(FacingShapes.of(BOXES).get(Direction.NORTH), BodySections.graftsBySide());
    private static final VoxelShape[] EGG_SHAPES = BodySections.horizontalShapes(
            Shapes.or(
                    FacingShapes.of(BOXES).get(Direction.NORTH),
                    FacingShapes.of(EGG_BOXES).get(Direction.NORTH)),
            BodySections.graftsBySide());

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
        return (state.getValue(EGG) ? EGG_SHAPES : EMPTY_SHAPES)[BodySections.mask(state)];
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
