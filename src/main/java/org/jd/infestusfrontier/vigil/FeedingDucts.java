package org.jd.infestusfrontier.vigil;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jd.infestusfrontier.foundation.FacingShapes;

/**
 * The feeding duct a Vigil Nest and a Feeder grow towards each other on each horizontal side where they meet. A side
 * property is true while the partner stands there; the two ducts have the same section and meet at the boundary
 * (art/gen_power_vigil.py, feed_graft).
 */
final class FeedingDucts {
    /** The duct's neck and root, drawn on the south side, as {x1, y1, z1, x2, y2, z2} in model pixels. */
    static final double[][] BOXES = {{4, 1.5, 13, 12, 6, 16}, {3, 0, 14, 13, 1.5, 16}};

    static final Map<Direction, BooleanProperty> JOINED = Map.of(
            Direction.NORTH, PipeBlock.NORTH,
            Direction.EAST, PipeBlock.EAST,
            Direction.SOUTH, PipeBlock.SOUTH,
            Direction.WEST, PipeBlock.WEST);

    private static final Map<Direction, VoxelShape> DUCTS = FacingShapes.of(BOXES);

    private FeedingDucts() {}

    /** {@code body} with the ducts of every combination of joined sides, by a bit per horizontal side. */
    static VoxelShape[] shapes(VoxelShape body) {
        VoxelShape[] shapes = new VoxelShape[1 << JOINED.size()];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = body;
            for (Direction side : Direction.Plane.HORIZONTAL)
                if ((mask & 1 << side.get2DDataValue()) != 0) shape = Shapes.or(shape, DUCTS.get(side.getOpposite()));
            shapes[mask] = shape.optimize();
        }
        return shapes;
    }

    /** The index into {@link #shapes} for the sides {@code state} has joined. */
    static int mask(BlockState state) {
        int mask = 0;
        for (Direction side : Direction.Plane.HORIZONTAL)
            if (state.getValue(JOINED.get(side))) mask |= 1 << side.get2DDataValue();
        return mask;
    }

    static BlockState unjoined(BlockState state) {
        for (BooleanProperty side : JOINED.values()) state = state.setValue(side, false);
        return state;
    }

    /** {@code state} joined to every loaded {@code partner} beside it. */
    static BlockState joined(BlockState state, LevelReader level, BlockPos pos, Block partner) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            state = state.setValue(
                    JOINED.get(side),
                    level.hasChunkAt(next) && level.getBlockState(next).is(partner));
        }
        return state;
    }

    /** {@code state} after its neighbour on {@code side} became {@code neighbour}. */
    static BlockState updated(BlockState state, Direction side, BlockState neighbour, Block partner) {
        BooleanProperty joined = JOINED.get(side);
        return joined == null ? state : state.setValue(joined, neighbour.is(partner));
    }
}
