package org.jd.infestusfrontier.freight;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jd.infestusfrontier.foundation.BodySections;
import org.jd.infestusfrontier.foundation.FacingShapes;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.storage.api.BiomassFluids;

/**
 * A part of a Rift body: a Rift Sac or a Rift Cistern. Its neck points into exactly one adjacent core, which grows the
 * body's section towards it (RiftCoreBlock). A part stores only its facing; it owns no store and never ticks. A
 * Cistern's other faces are the body's water port.
 */
public final class RiftPartBlock extends HorizontalDirectionalBlock {
    /** The shared neck and lobe with the Sac's eye, drawn facing north in model pixels (art/gen_freight.py). */
    static final double[][] SAC_BOXES = BodySections.with(
            BodySections.neck(), BodySections.lobe(), new double[][] {{6, 13.5, 7.5, 10, 14.5, 11.5}});
    /** The shared neck and lobe with the Cistern's port on its outer end. */
    static final double[][] CISTERN_BOXES =
            BodySections.with(BodySections.neck(), BodySections.lobe(), new double[][] {{4.5, 2.5, 15, 11.5, 8.5, 16}});

    private final MapCodec<RiftPartBlock> codec;
    private final Map<Direction, VoxelShape> shapes;

    RiftPartBlock(Properties properties, double[][] boxes) {
        super(properties);
        this.codec = simpleCodec(next -> new RiftPartBlock(next, boxes));
        this.shapes = FacingShapes.of(boxes);
    }

    @Override
    protected MapCodec<RiftPartBlock> codec() {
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

    /** Placed against a core's side, the part points into the clicked block; otherwise away from the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        return defaultBlockState()
                .setValue(
                        FACING,
                        clicked.getAxis().isHorizontal() ? clicked.getOpposite() : context.getHorizontalDirection());
    }

    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, neighbour, from, moving);
        if (!level.isClientSide && pos.relative(state.getValue(FACING)).equals(from)) level.invalidateCapabilities(pos);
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
        ItemInteractionResult fluid = BiomassFluids.useOn(stack, level, pos, hit.getDirection(), player, hand);
        if (fluid != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) return fluid;
        return FreightModule.coreOf(level, pos)
                .map(core -> Organs.openScreen(stack, level, core, player))
                .orElse(ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return FreightModule.coreOf(level, pos)
                .map(core -> Organs.openScreen(level, core, player).result())
                .orElse(InteractionResult.PASS);
    }
}
