package org.jd.infestusfrontier.testmod;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * A loaded chunk beside one that is not, for tests of a block that must stop at unloaded ground. A radius-0 region
 * ticket keeps only the home chunk at full status, and nothing ticks it, so a test ticks its block itself.
 *
 * <p>Use {@link #TIMEOUT_TICKS} as the test's timeout. The tickets are released after the assertions whether or not
 * they fail, and expire on their own after twice that, so a test that times out waiting leaves nothing held either.
 */
final class UnloadedNeighbour {
    /** The timeout of a test that uses this fixture. */
    static final int TIMEOUT_TICKS = 200;

    private static final TicketType<ChunkPos> HOLD = TicketType.create(
            "infestusfrontier_unloaded_neighbour_test", Comparator.comparingLong(ChunkPos::toLong), 2 * TIMEOUT_TICKS);

    private final ServerLevel level;
    private final ChunkPos home;
    private final BlockPos next;

    private UnloadedNeighbour(ServerLevel level, BlockPos home, BlockPos next) {
        this.level = level;
        this.home = new ChunkPos(home);
        this.next = next;
    }

    /** Holds the chunk of {@code home} and loads it now; the chunk of {@code next} is left to unload. */
    static UnloadedNeighbour hold(ServerLevel level, BlockPos home, BlockPos next) {
        UnloadedNeighbour ground = new UnloadedNeighbour(level, home, next);
        level.getChunkSource().addRegionTicket(HOLD, ground.home, 0, ground.home);
        level.getChunkAt(home);
        return ground;
    }

    /** Holds the neighbour chunk too and loads it now. */
    void load() {
        ChunkPos chunk = new ChunkPos(next);
        level.getChunkSource().addRegionTicket(HOLD, chunk, 0, chunk);
        level.getChunkAt(next);
    }

    /** Stops holding the neighbour chunk, so it unloads. */
    void unload() {
        ChunkPos chunk = new ChunkPos(next);
        level.getChunkSource().removeRegionTicket(HOLD, chunk, 0, chunk);
    }

    /** Waits until the neighbour chunk is not loaded, then runs {@code assertions} and releases both chunks. */
    void test(GameTestHelper h, Runnable assertions) {
        test(h, () -> {}, assertions);
    }

    /**
     * Runs {@code prepare} on the first tick, waits until the neighbour chunk is not loaded, then runs
     * {@code assertions}. Both chunks are released after them, or after {@code prepare}, whichever throws.
     */
    void test(GameTestHelper h, Runnable prepare, Runnable assertions) {
        ChunkPos chunk = new ChunkPos(next);
        h.startSequence()
                .thenExecute(() -> releasingOnFailure(prepare))
                .thenWaitUntil(() -> h.assertFalse(level.hasChunk(chunk.x, chunk.z), "the next chunk is not loaded"))
                .thenExecute(() -> {
                    try {
                        assertions.run();
                    } finally {
                        release();
                    }
                })
                .thenSucceed();
    }

    private void releasingOnFailure(Runnable step) {
        try {
            step.run();
        } catch (RuntimeException | Error failure) {
            release();
            throw failure;
        }
    }

    private void release() {
        level.getChunkSource().removeRegionTicket(HOLD, home, 0, home);
        unload();
    }
}
