package org.jd.infestusfrontier.testmod;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.core.power.PowerStore;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.freight.FreightModule;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.logistics.Port;
import org.jd.infestusfrontier.logistics.VascularJunctionBlock;
import org.jd.infestusfrontier.power.PowerModule;

/**
 * A real restart of a water route whose two ends are kept loaded only by paid Vigil Nests: the Overworld Gullet's
 * travelled batch waits for a full Nether Wellspring across the restart, then arrives once and keeps a Nether boiler
 * boiling. The water the route accounts for is the same before the stop and at every check after it.
 */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class FreightRestartTests {
    private static final String PHASE = "infestusfrontier.restart.phase";
    private static final String EVIDENCE = "freight-restart.properties";
    private static final BlockPos HOME = new BlockPos(938008, 100, 938008);
    private static final BlockPos OUTPOST = new BlockPos(2632, 100, 2632);
    /** The route's bodies stand in a row in each nest's own chunk, six blocks north of the nest. */
    private static final BlockPos GULLET = new BlockPos(938003, 100, 938002);

    private static final BlockPos WELLSPRING = new BlockPos(2627, 100, 2626);
    private static final BlockPos JUNCTION = WELLSPRING.east(2);
    private static final BlockPos HEART = WELLSPRING.east(4);
    private static final int START_WATER = Freight.WATER_CAPACITY - 500;

    /** A sealed room for a body row west to east from {@code west}, with stone under every cell. */
    private static void room(ServerLevel level, BlockPos west) {
        for (BlockPos cell : BlockPos.betweenClosed(west.offset(-2, -2, -2), west.offset(7, 3, 2)))
            level.setBlock(cell, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (BlockPos cell : BlockPos.betweenClosed(west.offset(-1, 0, -1), west.offset(6, 2, 1)))
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static int total(ServerLevel overworld, ServerLevel nether) {
        PowerStore boiler = new PowerRig(nether.getBlockEntity(HEART)).store();
        int junction = nether.hasChunkAt(JUNCTION) && nether.getBlockEntity(JUNCTION) != null
                ? FreightRig.saved(nether, JUNCTION).getCompound("fluid").getInt("amount")
                : 0;
        return FreightRig.accounted(overworld, GULLET)
                + FreightRig.water(nether, WELLSPRING)
                + junction
                + boiler.water()
                + PowerStore.BOILER_WATER * boiler.cycles();
    }

    private static Path evidence(GameTestHelper h) {
        return h.getLevel().getServer().getServerDirectory().resolve(EVIDENCE);
    }

    @GameTest(templateNamespace = "infestusfrontier_restart", template = "empty", timeoutTicks = 600)
    public static void beforeRestartABatchWaitsForAFullNetherWellspring(GameTestHelper h) {
        if (!"before".equals(System.getProperty(PHASE))) {
            h.succeed();
            return;
        }
        ServerLevel overworld = h.getLevel();
        ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
        NestRig home = VigilRestartTests.build(overworld, HOME);
        NestRig outpost = VigilRestartTests.build(nether, OUTPOST);
        h.assertTrue(home.enabled() && outpost.enabled(), "both ends are paid for");
        room(overworld, GULLET);
        room(nether, WELLSPRING);
        FreightRig.body(overworld, GULLET, FreightModule.GULLET.get(), 1);
        FreightRig.body(nether, WELLSPRING, FreightModule.WELLSPRING.get(), 1);
        FreightRig.load(nether, WELLSPRING, tag -> tag.putInt("water", START_WATER));
        nether.setBlockAndUpdate(
                JUNCTION.below(), EcologyModule.LIVING_SUBSTRATE.get().defaultBlockState());
        nether.setBlockAndUpdate(
                HEART.below(), EcologyModule.LIVING_SUBSTRATE.get().defaultBlockState());
        nether.setBlockAndUpdate(HEART, PowerModule.HEART.get().defaultBlockState());
        nether.setBlockAndUpdate(
                HEART.west(),
                PowerModule.BOILER.get().defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST));
        nether.setBlockAndUpdate(
                HEART.east(),
                PowerModule.COLLECTOR.get().defaultBlockState().setValue(DirectionalBlock.FACING, Direction.WEST));
        nether.setBlockAndUpdate(HEART.east().below(), Blocks.LAVA.defaultBlockState());
        FreightRig.link(overworld, GULLET, nether, WELLSPRING);
        FreightRig.fill(overworld, GULLET.east(), 3000);
        FreightRig.feed(overworld, GULLET, 1000);
        h.startSequence()
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(overworld, GULLET),
                        Freight.DESTINATION_FULL.key(),
                        "the travelled batch waits for room"))
                .thenExecute(() -> {
                    h.assertValueEqual(
                            new PowerRig(nether.getBlockEntity(HEART)).store().water(), 0, "boiler dry");
                    Properties saved = new Properties();
                    saved.setProperty("total", Integer.toString(total(overworld, nether)));
                    saved.setProperty("water", Integer.toString(FreightRig.water(overworld, GULLET)));
                    saved.setProperty("biomass", Integer.toString(FreightRig.biomass(overworld, GULLET)));
                    saved.setProperty("batch", Integer.toString(FreightRig.batch(overworld, GULLET)[0]));
                    try (Writer out = Files.newBufferedWriter(evidence(h))) {
                        saved.store(out, "a batch waiting across the restart");
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = "infestusfrontier_restart", template = "empty", timeoutTicks = 900)
    public static void afterRestartTheBatchArrivesOnceAndTheBoilerRunsOnImportedWater(GameTestHelper h) {
        if (!"after".equals(System.getProperty(PHASE))) {
            h.succeed();
            return;
        }
        Properties saved = new Properties();
        try (Reader in = Files.newBufferedReader(evidence(h))) {
            saved.load(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        int total = Integer.parseInt(saved.getProperty("total"));
        ServerLevel overworld = h.getLevel();
        ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
        h.startSequence()
                .thenWaitUntil(() -> {
                    h.assertTrue(overworld.hasChunkAt(GULLET), "the Gullet is loaded by its nest's tickets");
                    h.assertTrue(nether.hasChunkAt(WELLSPRING), "the Wellspring is loaded by its nest's tickets");
                    h.assertTrue(
                            overworld.getBlockEntity(GULLET) != null && nether.getBlockEntity(WELLSPRING) != null,
                            "both cores are read back");
                })
                .thenExecute(() -> {
                    h.assertFalse(
                            overworld.getForcedChunks().contains(new ChunkPos(GULLET).toLong())
                                    || nether.getForcedChunks().contains(new ChunkPos(WELLSPRING).toLong()),
                            "no vanilla forced chunk holds either end");
                    h.assertValueEqual(
                            Integer.toString(FreightRig.batch(overworld, GULLET)[0]),
                            saved.getProperty("batch"),
                            "the waiting batch survived the restart");
                    h.assertValueEqual(
                            Integer.toString(FreightRig.water(overworld, GULLET)),
                            saved.getProperty("water"),
                            "the Gullet's water too");
                    h.assertValueEqual(
                            Integer.toString(FreightRig.biomass(overworld, GULLET)),
                            saved.getProperty("biomass"),
                            "no second payment");
                    h.assertValueEqual(FreightRig.water(nether, WELLSPRING), START_WATER, "nothing arrived twice");
                    h.assertValueEqual(total(overworld, nether), total, "the route holds the same water");
                    nether.setBlockAndUpdate(
                            JUNCTION,
                            LogisticsModule.VASCULAR_JUNCTION
                                    .get()
                                    .defaultBlockState()
                                    .setValue(VascularJunctionBlock.PORT.get(Direction.WEST), Port.INTAKE)
                                    .setValue(VascularJunctionBlock.PORT.get(Direction.EAST), Port.OUTLET));
                })
                .thenWaitUntil(() -> {
                    h.assertTrue(
                            FreightRig.batch(overworld, GULLET)[1] < Freight.TRAVEL_TICKS,
                            "the waiting batch was taken and a new one loaded");
                    h.assertTrue(
                            new PowerRig(nether.getBlockEntity(HEART)).store().cycles() > 0,
                            "the Nether boiler boils imported water");
                })
                .thenExecute(() -> h.assertValueEqual(total(overworld, nether), total, "every batch arrived once"))
                .thenIdle(40)
                .thenExecute(() -> {
                    h.assertValueEqual(total(overworld, nether), total, "and the route still conserves it");
                    new NestRig(overworld.getBlockEntity(HOME)).action(9);
                    new NestRig(nether.getBlockEntity(OUTPOST)).action(9);
                })
                .thenSucceed();
    }
}
