package org.jd.infestusfrontier.testmod;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.jd.infestusfrontier.testmod.TestChunks.Region;
import org.junit.jupiter.api.Test;

class TestChunksTest {
    @Test
    void noTwoRegionsReachTheSameBlocksOverTheirSlots() {
        Region[] regions = Region.values();
        for (int i = 0; i < regions.length; i++)
            for (int j = i + 1; j < regions.length; j++)
                assertFalse(overlap(regions[i], regions[j]), regions[i] + " overlaps " + regions[j]);
    }

    /** Whether the blocks within {@link Region#REACH} of any slot of {@code a} meet those of {@code b}. */
    private static boolean overlap(Region a, Region b) {
        return a.x - Region.REACH <= b.x + Region.REACH
                && b.x - Region.REACH <= a.x + Region.REACH
                && a.z - Region.REACH <= lastZ(b) + Region.REACH
                && b.z - Region.REACH <= lastZ(a) + Region.REACH;
    }

    private static int lastZ(Region region) {
        return region.z + (region.slots - 1) * region.spacing;
    }
}
