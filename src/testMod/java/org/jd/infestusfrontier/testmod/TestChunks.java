package org.jd.infestusfrontier.testmod;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/**
 * Forcing chunks for tests that unload part of a build. The GameTest server runs ticks without waiting, so a far chunk
 * a test forces may still be generating on other threads when the test's tick budget runs out. {@link #force} loads it
 * and its ring on the server thread, so it ticks within a few ticks however slow the machine is.
 *
 * <p>A chunk is either forced or not, however many tests asked, and a forced chunk keeps the chunks within two of it
 * loaded. The tests of a batch run side by side, 21 blocks apart in x, eight to a row; a batch that reaches the end of
 * a row goes on in the next, 22 blocks south. So each test that forces chunks takes its own z offset, 64 blocks from
 * the others': a test's x-offset chunks reach those of its neighbours in the row, and one that unforces a chunk
 * another is waiting on unloads it under that test. An unload batch holds up to ten tests and may go on into the next
 * rows, so its tests take slots 128 blocks apart or more, which stay more than two chunks apart a row or two south.
 *
 * <p>Every far place a test builds in is a slot of a {@link Region}, from {@link #at}.
 */
final class TestChunks {
    /** The ring a forced chunk needs loaded around it before it ticks. */
    private static final int RING = 2;
    /** Forces the M3 route's chunks to tick, which random ticks need when no player is near. */
    static final TicketController M3_ROUTE = new TicketController(
            ResourceLocation.fromNamespaceAndPath("infestusfrontier_tests", "m3_route"),
            (level, tickets) -> List.copyOf(tickets.getBlockTickets().keySet()).forEach(tickets::removeAllTickets));

    /**
     * The far regions tests build in. A region's slots lie {@link #spacing} blocks apart along z from its base, and a
     * test stays within {@link #REACH} blocks of its slot's position, so no two regions share a chunk. Most regions are
     * measured from the test's {@link TestChunks#corner}; {@link #TREE_YARD}, {@link #IRON_BARS_LINE},
     * {@link #PALM_EXHIBIT} and {@link #DEMO_EXHIBIT} are measured from the world's origin. A region several classes
     * use keeps them apart by slot or, where noted, only by batch.
     */
    enum Region {
        /** Mouth chests at a chunk edge. */
        MOUTH_BOUNDARY(160000, 160000, 64, 1),
        /** A Feeding Lobe at a chunk edge. */
        LOBE_BOUNDARY(176000, 176000, 64, 1),
        /** A Mouth route cut by an unloaded chunk. */
        MOUTH_UNLOAD(192000, 192000, 64, 1),
        /**
         * Capsule trees across an unloaded chunk: Capsule Stem slots 0 to 3, Mixed Craw slot 4. The organ menu's
         * unloaded chunk at slot 5.
         */
        CAPSULE_UNLOAD(192000, 224000, 128, 6),
        /** A Larder tree across an unloaded chunk. */
        LARDER_UNLOAD(192000, 226192, 64, 1),
        /** Leaching Pod yards. */
        LEACHING_POD(192000, 230400, 64, 10),
        /** A Reservoir body across an unloaded chunk. */
        RESERVOIR_UNLOAD(192000, 256000, 64, 1),
        /** Living Substrate at a chunk edge. */
        SUBSTRATE_BOUNDARY(208000, 208000, 64, 1),
        /** Tunnel Root yards. */
        TUNNEL_ROOT(208000, 262400, 64, 33),
        /** A Filter Valve at a chunk edge. */
        VALVE_BOUNDARY(224000, 224000, 64, 1),
        /** Fracture Jaw yards. */
        FRACTURE_JAW(224000, 270400, 64, 10),
        /** Tree infection plots, from the world's origin. */
        TREE_YARD(230000, 230000, 64, 7),
        /** Crossings and stitches at a chunk edge. */
        CROSSING_BOUNDARY(232000, 232000, 64, 1),
        /**
         * Copies of the demo's iron bars factory, from the world's origin. The Washing Kidney's unloaded chunk and the
         * Tunnel Root's unloaded ground stand at slot 0 from their test's corner, apart only by batch.
         */
        IRON_BARS_LINE(240000, 240000, 64, 5),
        /** Copies of the demo's Shaping Palm exhibits, from the world's origin. */
        PALM_EXHIBIT(244000, 244000, 64, 5),
        /** Demo exhibits replayed by {@link DemoExhibit}, from the world's origin. */
        DEMO_EXHIBIT(246000, 246000, 64, 73),
        /**
         * Palm reach stores across an unloaded chunk at slots 0 and 1, the Shaping Palm's unloaded chunk at slot 2.
         * The Fracture Jaw's unloaded ground shares slot 0, apart only by batch.
         */
        PALM_UNLOAD(248000, 248000, 128, 3),
        /** A Structure Grower route into unloaded ground. */
        GROWER_EDGE(256000, 256000, 64, 1),
        /** Structure Grower yards. */
        STRUCTURE_GROWER(264000, 294400, 64, 13),
        /** Rootstock minehead yards. */
        ROOTSTOCK(280000, 310400, 64, 6),
        /** A Rootstock minehead stepping into unloaded ground. */
        ROOTSTOCK_EDGE(296000, 296000, 64, 1),
        /** DNA Bank yards. */
        DNA_BANK(300000, 300000, 64, 6),
        /** Genetic construct yards. */
        GENETIC_CONSTRUCT(320000, 320000, 64, 7),
        /** Gallery rigs from {@link GalleryRig#of}. */
        GALLERY(330000, 350400, 64, 41),
        /** A Bio-Furnace whose chunk is saved, unloaded and read back mid-batch. */
        BATCH_ORGAN_UNLOAD(350000, 350000, 64, 1),
        /** A Thermal Heart in a chunk held loaded that nothing ticks, ticked by hand. */
        IDLE_HEART(360000, 360000, 64, 1);

        /** How far from its slot's position a test may build or force chunks, along x and z. */
        static final int REACH = 512;

        final int x;
        final int z;
        final int spacing;
        final int slots;

        Region(int x, int z, int spacing, int slots) {
            this.x = x;
            this.z = z;
            this.spacing = spacing;
            this.slots = slots;
        }
    }

    private TestChunks() {}

    /** Slot {@code slot} of {@code region}, at y 0, from the point the region is measured from. */
    static BlockPos at(Region region, int slot) {
        if (slot < 0 || slot >= region.slots)
            throw new IllegalArgumentException(region + " has no slot " + slot + "; it has " + region.slots);
        return new BlockPos(region.x, 0, region.z + slot * region.spacing);
    }

    /** The corner of the test's chunk at y 0, which most regions are measured from. */
    static BlockPos corner(GameTestHelper h) {
        BlockPos origin = h.absolutePos(BlockPos.ZERO);
        return new BlockPos(origin.getX() & ~15, 0, origin.getZ() & ~15);
    }

    /** Called from the test mod's constructor. */
    static void registerTickets(RegisterTicketControllersEvent event) {
        event.register(M3_ROUTE);
    }

    /** Forces {@code chunk} and loads it and its ring now. */
    static void force(ServerLevel level, ChunkPos chunk) {
        level.setChunkForced(chunk.x, chunk.z, true);
        for (int dx = -RING; dx <= RING; dx++)
            for (int dz = -RING; dz <= RING; dz++) level.getChunk(chunk.x + dx, chunk.z + dz);
    }
}
