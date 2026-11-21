package org.jd.infestusfrontier.foundation;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The shape of a block model drawn facing north, turned to each facing as its blockstate turns the model: east, south
 * and west by {@code y} 90, 180 and 270, up by {@code x} 270 and down by {@code x} 90.
 */
public final class FacingShapes {
    private FacingShapes() {}

    /** {@code boxes}, each {x1, y1, z1, x2, y2, z2} in model pixels facing north, as one shape per horizontal facing. */
    public static Map<Direction, VoxelShape> of(double[][] boxes) {
        return of(boxes, Direction.Plane.HORIZONTAL.stream().toList());
    }

    /** {@code boxes} drawn facing north, as one shape for each of the six facings. */
    public static Map<Direction, VoxelShape> everyFacing(double[][] boxes) {
        return of(boxes, List.of(Direction.values()));
    }

    private static Map<Direction, VoxelShape> of(double[][] boxes, List<Direction> facings) {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction facing : facings) {
            VoxelShape shape = Shapes.empty();
            for (double[] box : boxes) shape = Shapes.or(shape, turned(box, facing));
            shapes.put(facing, shape.optimize());
        }
        return shapes;
    }

    /** {@code box} turned as the blockstate turns a model drawn facing north to {@code facing}. */
    private static VoxelShape turned(double[] box, Direction facing) {
        double x1 = box[0], y1 = box[1], z1 = box[2], x2 = box[3], y2 = box[4], z2 = box[5];
        if (facing == Direction.DOWN) return Block.box(x1, z1, 16 - y2, x2, z2, 16 - y1);
        if (facing == Direction.UP) return Block.box(x1, 16 - z2, y1, x2, 16 - z1, y2);
        int turns = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        for (int turn = 0; turn < turns; turn++) {
            double nx1 = 16 - z2, nz1 = x1, nx2 = 16 - z1, nz2 = x2;
            x1 = nx1;
            z1 = nz1;
            x2 = nx2;
            z2 = nz2;
        }
        return Block.box(x1, y1, z1, x2, y2, z2);
    }
}
