package org.jd.infestusfrontier.vigil;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jd.infestusfrontier.foundation.BodySections;

/**
 * Where a Vigil Nest and a Feeder join: a horizontal side property (BodySections.HORIZONTAL) is true while the partner
 * stands there. The nest then grows the shared graft and the Feeder the shared neck, so the two meet at full width at
 * the boundary (art/gen_power_vigil.py: power_graft on the nest, feeder_neck on the Feeder).
 */
final class FeedingDucts {
    static final Map<Direction, BooleanProperty> JOINED = BodySections.HORIZONTAL;

    private FeedingDucts() {}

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
