package org.jd.infestusfrontier.foundation;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The selection boxes of the living body that power, freight and Vigil organs share (art/gen_power_vigil.py): a core
 * grows the graft section towards each part that joins it, and every part grows the same section back as its neck, so
 * the mass runs through the cell boundary at full width. Boxes are {x1, y1, z1, x2, y2, z2} in model pixels; every
 * accessor returns a fresh copy.
 */
public final class BodySections {
    /** The section a core grows on a joined side, root foot and three flesh tiers, drawn on its south side. */
    private static final double[][] GRAFT = {
        {2, 0, 12, 14, 2, 16}, {2.5, 2, 12, 13.5, 7, 16}, {3.5, 7, 12, 12.5, 10, 16}, {5, 10, 12, 11, 11.5, 16}
    };

    /** The same section grown by a part towards its core, drawn facing north. */
    private static final double[][] NECK = {
        {2, 0, 0, 14, 2, 4.5}, {2.5, 2, 0, 13.5, 7, 4.5}, {3.5, 7, 0, 12.5, 10, 4.5}, {5, 10, 0, 11, 11.5, 4.5}
    };

    /** A part's stepped lobe on its root foot, drawn facing north. */
    private static final double[][] LOBE = {
        {2, 0, 0, 14, 2, 14},
        {2, 2, 3, 14, 8, 15},
        {3, 8, 4, 13, 11, 14},
        {4, 11, 5, 12, 12.5, 13},
        {5.5, 12.5, 6.5, 10.5, 13.5, 11.5}
    };

    /** The rooted foot and three tiers of mass every core shares; each core adds its own crown. */
    private static final double[][] CORE = {
        {1, 0, 1, 15, 2, 15},
        {2.5, 2, 2.5, 13.5, 8, 13.5},
        {3.5, 8, 3.5, 12.5, 11, 12.5},
        {4.5, 11, 4.5, 11.5, 13, 11.5}
    };

    /** The block state property of each horizontal side a body joins on. */
    public static final Map<Direction, BooleanProperty> HORIZONTAL = Map.of(
            Direction.NORTH, PipeBlock.NORTH,
            Direction.EAST, PipeBlock.EAST,
            Direction.SOUTH, PipeBlock.SOUTH,
            Direction.WEST, PipeBlock.WEST);

    private BodySections() {}

    public static double[][] graft() {
        return with(GRAFT);
    }

    public static double[][] neck() {
        return with(NECK);
    }

    public static double[][] lobe() {
        return with(LOBE);
    }

    public static double[][] core() {
        return with(CORE);
    }

    /** All of {@code parts}' boxes in order, each box copied. */
    public static double[][] with(double[][]... parts) {
        return Arrays.stream(parts).flatMap(Arrays::stream).map(double[]::clone).toArray(double[][]::new);
    }

    /** The core's graft on each horizontal side it may grow it. */
    public static Map<Direction, VoxelShape> graftsBySide() {
        Map<Direction, VoxelShape> turned = FacingShapes.of(GRAFT);
        Map<Direction, VoxelShape> bySide = new EnumMap<>(Direction.class);
        for (Direction side : Direction.Plane.HORIZONTAL) bySide.put(side, turned.get(side.getOpposite()));
        return bySide;
    }

    /** A part's neck on each horizontal side its core may stand. */
    public static Map<Direction, VoxelShape> necksBySide() {
        return FacingShapes.of(NECK);
    }

    /** {@code body} with {@code joints} grown on every combination of joined sides, indexed by {@link #mask}. */
    public static VoxelShape[] horizontalShapes(VoxelShape body, Map<Direction, VoxelShape> joints) {
        VoxelShape[] shapes = new VoxelShape[1 << HORIZONTAL.size()];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = body;
            for (Direction side : Direction.Plane.HORIZONTAL)
                if ((mask & 1 << side.get2DDataValue()) != 0) shape = Shapes.or(shape, joints.get(side));
            shapes[mask] = shape.optimize();
        }
        return shapes;
    }

    /** The index into {@link #horizontalShapes} for the horizontal sides {@code state} has joined. */
    public static int mask(BlockState state) {
        int mask = 0;
        for (Direction side : Direction.Plane.HORIZONTAL)
            if (state.getValue(HORIZONTAL.get(side))) mask |= 1 << side.get2DDataValue();
        return mask;
    }
}
