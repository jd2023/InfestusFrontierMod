package org.jd.infestusfrontier.testmod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;

/**
 * A yard far from the test structures, for a test whose build needs room or whose chunk is unloaded and read back. The
 * test's chunks are forced while it runs (see {@link TestChunks} for why each test takes its own slot) and the yard is
 * cleared to air when it is made and released.
 *
 * <p>{@code start} lies at {@code offset} from the test's chunk corner, plus 64 blocks in z for each slot. {@code low}
 * and {@code high} are the yard's opposite corners relative to {@code start}; offsets given to the other methods are
 * relative to {@code start} too.
 */
record Site(ServerLevel level, BlockPos start, List<ChunkPos> chunks, BlockPos low, BlockPos high) {
    /** A yard in the chunk of its start. */
    static Site of(GameTestHelper h, BlockPos offset, int slot, BlockPos low, BlockPos high) {
        BlockPos start = start(h, offset, slot);
        return made(h, start, List.of(new ChunkPos(start)), low, high);
    }

    /** A yard longer than a chunk north to south, in every chunk it crosses along its start's column. */
    static Site spanning(GameTestHelper h, BlockPos offset, int slot, BlockPos low, BlockPos high) {
        BlockPos start = start(h, offset, slot);
        List<ChunkPos> chunks = new ArrayList<>();
        int x = SectionPos.blockToSectionCoord(start.getX());
        for (int z = SectionPos.blockToSectionCoord(start.getZ() + low.getZ());
                z <= SectionPos.blockToSectionCoord(start.getZ() + high.getZ());
                z++) chunks.add(new ChunkPos(x, z));
        return made(h, start, List.copyOf(chunks), low, high);
    }

    private static BlockPos start(GameTestHelper h, BlockPos offset, int slot) {
        BlockPos origin = h.absolutePos(BlockPos.ZERO);
        return new BlockPos(
                (origin.getX() & ~15) + offset.getX(),
                offset.getY(),
                (origin.getZ() & ~15) + offset.getZ() + slot * 64);
    }

    private static Site made(GameTestHelper h, BlockPos start, List<ChunkPos> chunks, BlockPos low, BlockPos high) {
        Site site = new Site(h.getLevel(), start, chunks, low, high);
        for (ChunkPos chunk : chunks) TestChunks.force(site.level, chunk);
        site.clear();
        return site;
    }

    /** The chunk of the start. */
    ChunkPos chunk() {
        return new ChunkPos(start);
    }

    BlockPos at(int dx, int dy, int dz) {
        return start.offset(dx, dy, dz);
    }

    BlockPos at(BlockPos offset) {
        return start.offset(offset);
    }

    BlockState state(int dx, int dy, int dz) {
        return level.getBlockState(at(dx, dy, dz));
    }

    void set(int dx, int dy, int dz, BlockState state) {
        level.setBlockAndUpdate(at(dx, dy, dz), state);
    }

    void set(int dx, int dy, int dz, Block block) {
        set(dx, dy, dz, block.defaultBlockState());
    }

    BlockEntity entity(BlockPos offset) {
        return level.getBlockEntity(at(offset));
    }

    CompoundTag saved(BlockPos offset) {
        return entity(offset).saveWithFullMetadata(level.registryAccess());
    }

    /** Loads the block entity's own saved state changed by {@code change}, as a load from disk does. */
    void load(BlockPos offset, Consumer<CompoundTag> change) {
        CompoundTag tag = saved(offset);
        change.accept(tag);
        entity(offset).loadWithComponents(tag, level.registryAccess());
    }

    void feed(BlockPos offset, int units) {
        var handler = level.getCapability(BiomassCapabilities.BLOCK, at(offset), null);
        if (handler == null || !(handler.insert(Biomass.of(units), false) instanceof Outcome.Done<?>))
            throw new IllegalStateException("could not feed " + offset);
    }

    /** Everything in the yard to air, block entities included, and every entity in it but players gone. */
    void clear() {
        for (BlockPos cell : BlockPos.betweenClosed(at(low), at(high))) {
            level.removeBlockEntity(cell);
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (Entity entity : level.getEntities((Entity) null, yard(), e -> !(e instanceof Player))) entity.discard();
    }

    void release() {
        clear();
        for (ChunkPos chunk : chunks) level.setChunkForced(chunk.x, chunk.z, false);
    }

    AABB yard() {
        return AABB.encapsulatingFullBlocks(at(low), at(high));
    }

    /** Items lying loose in the yard. */
    int loose() {
        return level.getEntitiesOfClass(ItemEntity.class, yard()).size();
    }
}
