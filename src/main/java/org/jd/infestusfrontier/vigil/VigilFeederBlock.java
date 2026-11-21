package org.jd.infestusfrontier.vigil;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jd.infestusfrontier.foundation.FacingShapes;

/** A feeding gland that widens its nest's territory; it grows a feeding duct towards each nest beside it. */
public final class VigilFeederBlock extends Block {
    private static final MapCodec<VigilFeederBlock> CODEC = simpleCodec(VigilFeederBlock::new);

    /** The model's boxes as {x1, y1, z1, x2, y2, z2}: root foot, gland, its two ribs, crown and teat. */
    static final double[][] BOXES = {
        {2, 0, 2, 14, 1.5, 14},
        {3, 1.5, 3, 13, 10, 13},
        {2.5, 1.5, 7, 13.5, 10.5, 10},
        {4, 10, 4, 12, 12, 12},
        {7, 12, 7, 9, 14, 9}
    };

    private static final VoxelShape[] SHAPES =
            FeedingDucts.shapes(FacingShapes.of(BOXES).get(Direction.NORTH));

    VigilFeederBlock(Properties properties) {
        super(properties);
        registerDefaultState(FeedingDucts.unjoined(stateDefinition.any()));
    }

    @Override
    protected MapCodec<VigilFeederBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        FeedingDucts.JOINED.values().forEach(builder::add);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return FeedingDucts.joined(
                defaultBlockState(), context.getLevel(), context.getClickedPos(), VigilModule.NEST.get());
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbour,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighbourPos) {
        return FeedingDucts.updated(state, side, neighbour, VigilModule.NEST.get());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[FeedingDucts.mask(state)];
    }
}
