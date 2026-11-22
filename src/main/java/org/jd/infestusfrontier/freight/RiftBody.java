package org.jd.infestusfrontier.freight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.organ.api.Organs;

/**
 * A Rift core's body as it stands now: its foundation and the parts pointing at it, read only at loaded positions. An
 * unloaded part is missing, so the body pauses; nothing is ever dismantled.
 */
record RiftBody(int cisterns) {
    static Outcome<RiftBody> of(Level level, BlockPos core) {
        if (!level.hasChunkAt(core) || !Organs.hasFoundation(level, core)) return Outcome.refused(Freight.UNROOTED);
        boolean sac = false;
        int cisterns = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = core.relative(side);
            if (!level.hasChunkAt(at)) continue;
            BlockState part = level.getBlockState(at);
            if (!RiftCoreBlock.grafts(part, side)) continue;
            if (part.is(FreightModule.SAC.get())) sac = true;
            else if (part.is(FreightModule.CISTERN.get())) cisterns++;
        }
        if (!sac) return Outcome.refused(Freight.NO_SAC);
        if (cisterns == 0) return Outcome.refused(Freight.NO_CISTERN);
        return Outcome.done(new RiftBody(cisterns));
    }

    /** Whether the Cistern at {@code part} still points at the live core at {@code core}. */
    static boolean attached(Level level, BlockPos part, BlockPos core) {
        if (!level.hasChunkAt(part)) return false;
        BlockState state = level.getBlockState(part);
        return state.is(FreightModule.CISTERN.get())
                && part.relative(state.getValue(RiftPartBlock.FACING)).equals(core);
    }
}
