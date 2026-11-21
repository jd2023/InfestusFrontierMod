package org.jd.infestusfrontier.power;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jd.infestusfrontier.foundation.FacingShapes;

/**
 * A chamber of a power body. Its neck, ending in a dark graft pore, points into exactly one adjacent core, which grows
 * a matching neck towards it (ThermalHeartBlock.GRAFTED). Parts never own stores or tick.
 */
public final class PowerPartBlock extends DirectionalBlock {
    /**
     * The neck every chamber grows towards its core, the same section as the core's graft: root and three flesh tiers.
     * Boxes are drawn facing north, as {x1, y1, z1, x2, y2, z2} in model pixels (art/gen_power_vigil.py).
     */
    private static final double[][] NECK = {
        {2, 0, 0, 14, 2, 4.5}, {2.5, 2, 0, 13.5, 7, 4.5}, {3.5, 7, 0, 12.5, 10, 4.5}, {5, 10, 0, 11, 11.5, 4.5}
    };

    /** The stepped lobe of the Boiler and the Generator, on its root foot. */
    private static final double[][] LOBE = {
        {2, 0, 0, 14, 2, 14},
        {2, 2, 3, 14, 8, 15},
        {3, 8, 4, 13, 11, 14},
        {4, 11, 5, 12, 12.5, 13},
        {5.5, 12.5, 6.5, 10.5, 13.5, 11.5}
    };

    static final double[][] COLLECTOR_BOXES = with(NECK, new double[][] {
        {2, 3.5, 3, 14, 8, 15}, {3, 8, 4, 13, 10.5, 14}, {4.5, 10.5, 5.5, 11.5, 12.5, 12.5}, {3.5, 0, 4, 12.5, 3.5, 14}
    });

    static final double[][] BOILER_BOXES =
            with(with(NECK, LOBE), new double[][] {{5, 3, 15, 11, 8, 16}, {6.5, 13.5, 7.5, 9.5, 14.5, 10.5}});

    static final double[][] GENERATOR_BOXES = with(with(NECK, LOBE), new double[][] {{5.5, 3.5, 15, 10.5, 8.5, 16}});

    static final double[][] OUTLET_BOXES = with(NECK, new double[][] {
        {2, 0, 0, 14, 2, 13},
        {3, 2, 3, 13, 7, 13},
        {4, 7, 4, 12, 9.5, 12},
        {5.5, 9.5, 5.5, 10.5, 11, 10.5},
        {5, 3, 13, 11, 8, 16},
        {6.5, 11, 6.5, 9.5, 14, 9.5}
    });

    private final MapCodec<PowerPartBlock> codec;
    private final Map<Direction, VoxelShape> shapes;

    PowerPartBlock(Properties properties, double[][] boxes) {
        super(properties);
        this.codec = simpleCodec(next -> new PowerPartBlock(next, boxes));
        this.shapes = FacingShapes.everyFacing(boxes);
    }

    private static double[][] with(double[][] boxes, double[][] more) {
        double[][] all = java.util.Arrays.copyOf(boxes, boxes.length + more.length);
        System.arraycopy(more, 0, all, boxes.length, more.length);
        return all;
    }

    @Override
    protected MapCodec<PowerPartBlock> codec() {
        return codec;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,
            Block neighbour,
            net.minecraft.core.BlockPos from,
            boolean moving) {
        super.neighborChanged(state, level, pos, neighbour, from, moving);
        if (!level.isClientSide && pos.relative(state.getValue(FACING)).equals(from)) level.invalidateCapabilities(pos);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(
            net.minecraft.world.item.ItemStack stack,
            BlockState state,
            net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        var fluid = org.jd.infestusfrontier.storage.api.BiomassFluids.useOn(
                stack, level, pos, hit.getDirection(), player, hand);
        if (fluid != net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) return fluid;
        return PowerModule.coreAt(level, pos)
                .map(core ->
                        org.jd.infestusfrontier.organ.api.Organs.openScreen(stack, level, core.getBlockPos(), player))
                .orElse(net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(
            BlockState state,
            net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.phys.BlockHitResult hit) {
        return PowerModule.coreAt(level, pos)
                .map(core -> org.jd.infestusfrontier.organ.api.Organs.openScreen(level, core.getBlockPos(), player)
                        .result())
                .orElse(net.minecraft.world.InteractionResult.PASS);
    }
}
