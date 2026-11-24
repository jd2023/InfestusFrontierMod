package org.jd.infestusfrontier.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.jd.infestusfrontier.storage.api.BiomassHandler;
import org.jd.infestusfrontier.storage.api.ItemStore;

/** The capabilities a block offers at a test-relative position, looked up as a pipe or a hopper looks them up. */
final class TestCapabilities {
    private TestCapabilities() {}

    static BiomassHandler biomassHandler(GameTestHelper h, BlockPos pos) {
        BiomassHandler handler = h.getLevel().getCapability(BiomassCapabilities.BLOCK, h.absolutePos(pos), null);
        if (handler == null) h.fail("no biomass capability", pos);
        return handler;
    }

    static IFluidHandler fluidHandler(GameTestHelper h, BlockPos pos) {
        IFluidHandler handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), null);
        if (handler == null) h.fail("no fluid capability", pos);
        return handler;
    }

    static int biomassIn(GameTestHelper h, BlockPos pos) {
        IFluidHandler handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), null);
        if (handler == null) return 0;
        int total = 0;
        for (int tank = 0; tank < handler.getTanks(); tank++)
            if (BiomassFluids.isBiomass(handler.getFluidInTank(tank)))
                total += handler.getFluidInTank(tank).getAmount();
        return total;
    }

    /** The item handler of the block at {@code pos} as seen from above. */
    static IItemHandler items(GameTestHelper h, BlockPos pos) {
        return items(h, pos, Direction.UP);
    }

    static IItemHandler items(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(pos), side);
    }

    static ItemStore store(GameTestHelper h, BlockPos pos) {
        return (ItemStore) items(h, pos);
    }
}
