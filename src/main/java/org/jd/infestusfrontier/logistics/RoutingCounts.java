package org.jd.infestusfrontier.logistics;

import java.util.Arrays;
import net.minecraft.world.level.Level;

/**
 * Work the item routing does in one level, counted where it is done, so that a test can bound it exactly. Held on the
 * level as an unsaved attachment. Counts only; nothing reads them to decide anything. Server thread only.
 */
public final class RoutingCounts {
    public enum Step {
        /** Component nodes walked to find the Mouths of a network. */
        NODES,
        /** Block-entity lookups of a Mouth by position, including the chunk-loaded check. */
        LOOKUPS,
        /** Destinations put into an order: sorted and ranked. */
        RANKED,
        /** Whole-network endpoint indexes built. */
        BUILDS,
        /** Operations on a store: a simulated insert, an insert, an extraction. */
        INVENTORY
    }

    private final long[] counts = new long[Step.values().length];

    RoutingCounts() {}

    static void add(Level level, Step step, int amount) {
        long[] counts = level.getData(LogisticsModule.ROUTING_COUNTS).counts;
        counts[step.ordinal()] = Math.addExact(counts[step.ordinal()], amount);
    }

    /** The {@code step} work done in {@code level} since it loaded or was last {@link #reset}. */
    public static long get(Level level, Step step) {
        return level.getData(LogisticsModule.ROUTING_COUNTS).counts[step.ordinal()];
    }

    public static void reset(Level level) {
        Arrays.fill(level.getData(LogisticsModule.ROUTING_COUNTS).counts, 0);
    }
}
