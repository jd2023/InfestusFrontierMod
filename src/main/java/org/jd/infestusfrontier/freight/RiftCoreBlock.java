package org.jd.infestusfrontier.freight;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.LevelReader;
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
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jd.infestusfrontier.foundation.BodySections;
import org.jd.infestusfrontier.foundation.FacingShapes;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.organ.api.SupportedOrganBlock;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.jetbrains.annotations.Nullable;

/**
 * The persistent core of a Rift body: the Rift Gullet that sends water, or the Rift Wellspring that receives it. The
 * block state shows the body: a horizontal side is {@link #GRAFTED} while a Rift part there points at this core, and
 * the core grows its section towards it; {@link #WORKING} is a Gullet's batch on its way or a Wellspring's held water.
 */
public final class RiftCoreBlock extends SupportedOrganBlock {
    public static final BooleanProperty WORKING = BooleanProperty.create("working");
    static final Map<Direction, BooleanProperty> GRAFTED = BodySections.HORIZONTAL;

    /** The model's boxes as {x1, y1, z1, x2, y2, z2}: the shared core mass and its crown. */
    private static final double[][] BOXES =
            BodySections.with(BodySections.core(), new double[][] {{5, 13, 5, 11, 14.5, 11}});

    /** The shape for every combination of grafted sides, each growing the shared graft (power_graft models). */
    private static final VoxelShape[] SHAPES =
            BodySections.horizontalShapes(FacingShapes.of(BOXES).get(Direction.NORTH), BodySections.graftsBySide());

    private final boolean sender;
    private final MapCodec<RiftCoreBlock> codec;

    RiftCoreBlock(Properties properties, boolean sender) {
        super(properties);
        this.sender = sender;
        this.codec = simpleCodec(next -> new RiftCoreBlock(next, sender));
        BlockState state = stateDefinition.any().setValue(WORKING, false);
        for (BooleanProperty side : GRAFTED.values()) state = state.setValue(side, false);
        registerDefaultState(state);
    }

    boolean sender() {
        return sender;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WORKING);
        GRAFTED.values().forEach(builder::add);
    }

    /** Whether {@code neighbour}, on {@code side} of a core, is a Rift part pointing at it. */
    static boolean grafts(BlockState neighbour, Direction side) {
        return neighbour.getBlock() instanceof RiftPartBlock
                && neighbour.getValue(RiftPartBlock.FACING) == side.getOpposite();
    }

    private BlockState grafted(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            state = state.setValue(
                    GRAFTED.get(side), level.hasChunkAt(next) && grafts(level.getBlockState(next), side));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbour,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighbourPos) {
        BlockState next = super.updateShape(state, side, neighbour, level, pos, neighbourPos);
        BooleanProperty grafted = GRAFTED.get(side);
        return grafted == null ? next : next.setValue(grafted, grafts(neighbour, side));
    }

    /** A part placed, turned or removed beside a Gullet may change its body; its next pulse looks again. */
    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, neighbour, from, moving);
        if (level.isClientSide) return;
        level.invalidateCapabilities(pos);
        if (level.getBlockEntity(pos) instanceof GulletBlockEntity gullet) gullet.wake();
    }

    @Override
    protected MapCodec<RiftCoreBlock> codec() {
        return codec;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[BodySections.mask(state)];
    }

    /** Placed by hand on a foundation, grafted to the parts already pointing at it. */
    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return Organs.hasFoundation(context.getLevel(), context.getClickedPos())
                ? grafted(defaultBlockState(), context.getLevel(), context.getClickedPos())
                : null;
    }

    /** The placer becomes the steward; a carried batch or carried water shows at once. */
    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Organs.placedBy(level, pos, placer);
        if (level.isClientSide) return;
        if (level.getBlockEntity(pos) instanceof GulletBlockEntity gullet) gullet.showBatch();
        else if (level.getBlockEntity(pos) instanceof WellspringBlockEntity wellspring) wellspring.show();
    }

    /** While it works the rift shimmers from the client's block ticks, as vanilla's furnace shows its fire. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(WORKING) || random.nextFloat() > 0.3F) return;
        level.addParticle(
                sender ? ParticleTypes.PORTAL : ParticleTypes.DRIPPING_WATER,
                pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.4,
                pos.getY() + 0.95,
                pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4,
                0,
                sender ? 0.2 : 0,
                0);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return sender ? new GulletBlockEntity(pos, state) : new WellspringBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || !sender) return null;
        return createTickerHelper(type, FreightModule.GULLET_ENTITY.get(), GulletBlockEntity::tick);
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
        return Organs.openScreen(stack, level, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return Organs.openScreen(level, pos, player).result();
    }
}
