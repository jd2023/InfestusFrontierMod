package org.jd.infestusfrontier.testmod;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Ticking, saving and reading block entities the way the server does, for tests that drive them by hand. */
final class TestBlockEntities {
    private TestBlockEntities() {}

    /** Runs the server's ticker of the block entity of {@code type} at {@code pos} once. */
    static <T extends BlockEntity> void tick(ServerLevel level, BlockPos pos, BlockEntityType<T> type) {
        T entity = type.getBlockEntity(level, pos);
        BlockEntityTicker<T> ticker = level.getBlockState(pos).getTicker(level, type);
        if (entity != null && ticker != null) ticker.tick(level, pos, level.getBlockState(pos), entity);
    }

    /** The biomass in the tank of a saved organ. */
    static int stored(CompoundTag tag) {
        return tag.getCompound("tank").getInt("stored");
    }

    /**
     * Saves the block entity at {@code at}, relative to the test, to compressed bytes as a chunk writes it, and loads
     * them into a fresh block entity of the same block, put in its place.
     */
    static void reload(GameTestHelper h, BlockPos at) {
        var registries = h.getLevel().registryAccess();
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(h.getBlockEntity(at).saveWithFullMetadata(registries), bytes);
            CompoundTag read =
                    NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()), NbtAccounter.unlimitedHeap());
            BlockPos absolute = h.absolutePos(at);
            BlockEntity fresh =
                    ((EntityBlock) h.getBlockState(at).getBlock()).newBlockEntity(absolute, h.getBlockState(at));
            fresh.loadWithComponents(read, registries);
            h.getLevel().removeBlockEntity(absolute);
            h.getLevel().setBlockEntity(fresh);
        } catch (IOException e) {
            h.fail("could not save and read the block entity at " + at.toShortString() + ": " + e.getMessage());
        }
    }

    /** Writes {@code tag} to {@code file} compressed, as the game writes a save file. */
    static void write(CompoundTag tag, Path file) throws IOException {
        NbtIo.writeCompressed(tag, file);
    }
}
