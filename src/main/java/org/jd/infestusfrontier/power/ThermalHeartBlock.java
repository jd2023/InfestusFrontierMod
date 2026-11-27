package org.jd.infestusfrontier.power;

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
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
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
 * The persistent core of a growing power body. Ports are attached chambers. The block state shows the body: a side is
 * {@link #GRAFTED} while a chamber there points at this core, and the core grows its neck towards it; {@link #WORKING}
 * mirrors whether the last pulse changed the stores, or for a Steam Driver whether it holds a cut's steam.
 */
public final class ThermalHeartBlock extends org.jd.infestusfrontier.organ.api.SupportedOrganBlock {
    private static final MapCodec<ThermalHeartBlock> CODEC = simpleCodec(ThermalHeartBlock::new);
    public static final BooleanProperty WORKING = BooleanProperty.create("working");
    public static final Map<Direction, BooleanProperty> GRAFTED = PipeBlock.PROPERTY_BY_DIRECTION;

    /** The model's boxes as {x1, y1, z1, x2, y2, z2}: the root foot, the three tiers of the mass and its crown (art/gen_power_vigil.py). */
    static final double[][] BOXES = BodySections.with(BodySections.core(), new double[][] {{5, 13, 5, 11, 15, 11}});

    private static final VoxelShape BODY = FacingShapes.everyFacing(BOXES).get(Direction.NORTH);
    /** The body section a grafted side grows (BodySections.graft), drawn for a chamber to the south. */
    private static final Map<Direction, VoxelShape> GRAFTS = FacingShapes.everyFacing(BodySections.graft());
    /** The shape for every combination of grafted sides, by a bit per {@link Direction#get3DDataValue()}. */
    private static final VoxelShape[] SHAPES = shapes();

    ThermalHeartBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(WORKING, false);
        for (BooleanProperty side : GRAFTED.values()) state = state.setValue(side, false);
        registerDefaultState(state);
    }

    private static VoxelShape[] shapes() {
        VoxelShape[] shapes = new VoxelShape[1 << GRAFTED.size()];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = BODY;
            for (Direction side : Direction.values())
                if ((mask & 1 << side.get3DDataValue()) != 0) shape = Shapes.or(shape, GRAFTS.get(side.getOpposite()));
            shapes[mask] = shape.optimize();
        }
        return shapes;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WORKING);
        GRAFTED.values().forEach(builder::add);
    }

    /** Whether {@code neighbour}, on {@code side} of a core, is a chamber pointing at it. */
    static boolean grafts(BlockState neighbour, Direction side) {
        return neighbour.getBlock() instanceof PowerPartBlock
                && neighbour.getValue(PowerPartBlock.FACING) == side.getOpposite();
    }

    private BlockState grafted(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction side : Direction.values()) {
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
            net.minecraft.world.level.LevelAccessor level,
            BlockPos pos,
            BlockPos neighbourPos) {
        return super.updateShape(state, side, neighbour, level, pos, neighbourPos)
                .setValue(GRAFTED.get(side), grafts(neighbour, side));
    }

    /** A changed neighbour, such as a chamber or the foundation, wakes a resting core. */
    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, neighbour, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ThermalHeartBlockEntity heart) heart.wake();
    }

    @Override
    protected MapCodec<ThermalHeartBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction side : Direction.values())
            if (state.getValue(GRAFTED.get(side))) mask |= 1 << side.get3DDataValue();
        return SHAPES[mask];
    }

    /** Placed by hand on a foundation, grafted to the chambers already pointing at it. */
    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return Organs.hasFoundation(context.getLevel(), context.getClickedPos())
                ? grafted(defaultBlockState(), context.getLevel(), context.getClickedPos())
                : null;
    }

    /**
     * While it works, each grafted chamber shows its stage from the client's block ticks, as vanilla's furnace shows
     * its fire: the Collector's gills smoke over the lava, the Boiler and Outlet puff steam and the Generator sparks.
     * A working Steam Driver vents from its exhaust (art/gen_power_vigil.py).
     */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(WORKING)) return;
        if (state.is(PowerModule.DRIVER.get())) {
            if (random.nextFloat() < 0.3F)
                level.addParticle(
                        ParticleTypes.WHITE_SMOKE,
                        pos.getX() + 0.8,
                        pos.getY() + 0.75,
                        pos.getZ() + 0.5,
                        0.03,
                        0.02,
                        0);
            return;
        }
        for (Direction side : Direction.values()) {
            if (!state.getValue(GRAFTED.get(side))) continue;
            BlockPos at = pos.relative(side);
            BlockState chamber = level.getBlockState(at);
            double x = at.getX() + 0.5 + side.getStepX() * 0.3 + (random.nextDouble() - 0.5) * 0.4;
            double y = at.getY() + 0.75;
            double z = at.getZ() + 0.5 + side.getStepZ() * 0.3 + (random.nextDouble() - 0.5) * 0.4;
            if (chamber.is(PowerModule.COLLECTOR.get()) && random.nextFloat() < 0.25F)
                level.addParticle(ParticleTypes.SMOKE, x, at.getY() + 0.15, z, 0, 0.01, 0);
            else if ((chamber.is(PowerModule.BOILER.get()) || chamber.is(PowerModule.OUTLET.get()))
                    && random.nextFloat() < 0.3F)
                level.addParticle(ParticleTypes.WHITE_SMOKE, x, y + 0.2, z, 0, 0.03, 0);
            else if (chamber.is(PowerModule.GENERATOR.get()) && random.nextFloat() < 0.35F)
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0, 0.02, 0);
        }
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
        return new ThermalHeartBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || state.is(PowerModule.DRIVER.get())) return null;
        return createTickerHelper(type, PowerModule.CORE_ENTITY.get(), ThermalHeartBlockEntity::tick);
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

    @Override
    protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        if (!state.is(PowerModule.DRIVER.get()) || !level.hasChunkAt(pos.below())) return true;
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        return ground.is(Organs.FOUNDATIONS) || ground.isFaceSturdy(level, below, net.minecraft.core.Direction.UP);
    }
}
