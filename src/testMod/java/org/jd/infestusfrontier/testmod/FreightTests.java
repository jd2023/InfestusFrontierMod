package org.jd.infestusfrontier.testmod;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.freight.FreightModule;

/**
 * Water freight between a Rift Gullet in the Overworld and a Rift Wellspring in the Nether (docs/design/WATER_FREIGHT.md).
 * Every test builds its Wellspring in its own far Nether chunk, which the test itself forces; freight forces nothing.
 * The water a route accounts for, Gullet water, batch and Wellspring water, changes only by what the ports move.
 */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class FreightTests {
    /** Loaded ticks a batch needs from loading to its delivery, with a pulse either side. */
    private static final int BATCH_TICKS = Freight.TRAVEL_TICKS + 3 * 20;
    /** The far Nether chunks these tests force for their Wellsprings; nothing else may be forced while they run. */
    private static final Set<Long> TEST_CHUNKS = Set.of(
            ChunkPos.asLong(3001, 3001),
            ChunkPos.asLong(3005, 3005),
            ChunkPos.asLong(3009, 3009),
            ChunkPos.asLong(3013, 3013),
            ChunkPos.asLong(3017, 3017));

    private static ServerLevel nether(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        if (nether == null) throw new IllegalStateException("no Nether");
        return nether;
    }

    /** A Wellspring with one Cistern in the forced Nether chunk {@code (chunk, chunk)}. */
    private static BlockPos wellspring(ServerLevel nether, int chunk) {
        ChunkPos at = new ChunkPos(chunk, chunk);
        TestChunks.force(nether, at);
        BlockPos core = at.getMiddleBlockPosition(100);
        clear(nether, core);
        FreightRig.body(nether, core, FreightModule.WELLSPRING.get(), 1);
        return core;
    }

    /** A sealed stone room round {@code core}, so no lava or terrain reaches the body. */
    private static void clear(ServerLevel level, BlockPos core) {
        for (BlockPos cell : BlockPos.betweenClosed(core.offset(-3, -3, -3), core.offset(3, 4, 3)))
            level.setBlock(cell, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (BlockPos cell : BlockPos.betweenClosed(core.offset(-2, -1, -2), core.offset(2, 3, 2)))
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static BlockPos gullet(GameTestHelper h, int cisterns) {
        BlockPos core = h.absolutePos(new BlockPos(3, 2, 3));
        FreightRig.body(h.getLevel(), core, FreightModule.GULLET.get(), cisterns);
        return core;
    }

    private static String key(org.jd.infestusfrontier.core.foundation.Refusal refusal) {
        return refusal.key();
    }

    /**
     * A one-Cistern route sends 1000 mB batches for 100 BU each, whole and once each. When the Gullet holds less than a
     * batch it stops and names the cause, and the Wellspring holds exactly what left the Gullet. The test's own forced
     * chunk is the only one freight's run leaves forced in the Nether.
     */
    @GameTest(template = "empty", batch = "freight", timeoutTicks = 3 * BATCH_TICKS + 200)
    public static void batchesCrossToTheNetherWholeAndOnce(GameTestHelper h) {
        ServerLevel nether = nether(h);
        BlockPos well = wellspring(nether, 3001);
        BlockPos core = gullet(h, 1);
        FreightRig.link(h.getLevel(), core, nether, well);
        h.assertValueEqual(FreightRig.fill(h.getLevel(), core.east(), 2500), 2500, "the Cistern takes water in");
        FreightRig.feed(h.getLevel(), core, 250);
        h.startSequence()
                .thenWaitUntil(() -> h.assertValueEqual(FreightRig.water(nether, well), 1000, "first batch arrives"))
                .thenExecute(() -> {
                    h.assertValueEqual(FreightRig.biomass(h.getLevel(), core), 150, "100 BU paid once");
                    h.assertValueEqual(
                            FreightRig.accounted(h.getLevel(), core) + FreightRig.water(nether, well),
                            2500,
                            "water conserved after one batch");
                })
                .thenWaitUntil(() -> h.assertValueEqual(FreightRig.water(nether, well), 2000, "second batch arrives"))
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core), key(Freight.NO_WATER), "500 mB is less than a batch"))
                .thenExecute(() -> {
                    h.assertValueEqual(FreightRig.water(h.getLevel(), core), 500, "the rest stays in the Gullet");
                    h.assertValueEqual(FreightRig.batch(h.getLevel(), core)[0], 0, "nothing in flight");
                    h.assertValueEqual(FreightRig.biomass(h.getLevel(), core), 50, "two batches paid");
                    h.assertValueEqual(FreightRig.water(nether, well), 2000, "nothing arrived twice");
                    for (long chunk : nether.getForcedChunks())
                        h.assertTrue(TEST_CHUNKS.contains(chunk), "freight forced " + new ChunkPos(chunk));
                    h.assertTrue(
                            h.getLevel()
                                            .getBlockState(core)
                                            .getValue(org.jd.infestusfrontier.freight.RiftCoreBlock.WORKING)
                                    == false,
                            "an idle Gullet shows no batch");
                    nether.setChunkForced(3001, 3001, false);
                })
                .thenSucceed();
    }

    /**
     * A full Wellspring and then one without its Sac keep the batch in the Gullet, named on its screen; water drawn
     * from the Wellspring makes room and the same batch arrives once.
     */
    @GameTest(template = "empty", batch = "freight", timeoutTicks = 2 * BATCH_TICKS + 300)
    public static void aFullOrIncompleteWellspringLeavesTheBatchInTheGullet(GameTestHelper h) {
        ServerLevel nether = nether(h);
        BlockPos well = wellspring(nether, 3005);
        FreightRig.load(nether, well, tag -> tag.putInt("water", Freight.WATER_CAPACITY - 500));
        BlockPos core = gullet(h, 1);
        FreightRig.link(h.getLevel(), core, nether, well);
        FreightRig.fill(h.getLevel(), core.east(), 1000);
        FreightRig.feed(h.getLevel(), core, 100);
        h.startSequence()
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core), key(Freight.DESTINATION_FULL), "waits on a full end"))
                .thenExecute(() -> {
                    h.assertValueEqual(
                            FreightRig.batch(h.getLevel(), core)[0], 1000, "the whole batch stays in the Gullet");
                    h.assertValueEqual(FreightRig.water(nether, well), Freight.WATER_CAPACITY - 500, "never split");
                    nether.removeBlock(well.north(), false);
                })
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core),
                        key(Freight.DESTINATION_INCOMPLETE),
                        "a Wellspring without its Sac takes nothing"))
                .thenExecute(() -> {
                    FreightRig.part(nether, well, Direction.NORTH, FreightModule.SAC.get());
                    FluidStack drawn =
                            FreightRig.port(nether, well.east()).drain(1000, IFluidHandler.FluidAction.EXECUTE);
                    h.assertValueEqual(drawn.getAmount(), 1000, "a bucket's worth is drawn out");
                    h.assertValueEqual(
                            FreightRig.port(nether, well.east())
                                    .fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE),
                            0,
                            "a Wellspring port never takes water in");
                })
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.water(nether, well), Freight.WATER_CAPACITY - 500, "the same batch arrives once"))
                .thenExecute(() -> {
                    h.assertValueEqual(FreightRig.accounted(h.getLevel(), core), 0, "the Gullet sent it all");
                    nether.setChunkForced(3005, 3005, false);
                })
                .thenSucceed();
    }

    /**
     * Every missing supply, part or setting stops the Gullet with its own reason and takes nothing; the tether refuses
     * every pairing but Overworld Gullet to Nether Wellspring.
     */
    @GameTest(template = "empty", batch = "freight", timeoutTicks = 400)
    public static void missingSuppliesPartsAndSettingsTakeNothing(GameTestHelper h) {
        ServerLevel nether = nether(h);
        BlockPos well = wellspring(nether, 3009);
        BlockPos core = gullet(h, 1);
        BlockPos stray = h.absolutePos(new BlockPos(1, 2, 1));
        FreightRig.body(h.getLevel(), stray, FreightModule.WELLSPRING.get(), 0);
        ItemStack tether = new ItemStack(FreightModule.TETHER.get());
        h.assertValueEqual(FreightRig.use(h.getLevel(), core, tether), InteractionResult.FAIL, "untuned tether");
        h.assertValueEqual(
                FreightRig.use(h.getLevel(), stray, tether),
                InteractionResult.FAIL,
                "an Overworld Wellspring cannot be a destination");
        h.assertValueEqual(
                FreightRig.use(h.getLevel(), core.below(), tether), InteractionResult.FAIL, "not a Rift core");
        FreightRig.fill(h.getLevel(), core.east(), 1000);
        FreightRig.feed(h.getLevel(), core, 50);
        h.startSequence()
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core), key(Freight.NO_DESTINATION), "no destination"))
                .thenExecute(() -> FreightRig.link(h.getLevel(), core, nether, well))
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core), key(Freight.NO_BIOMASS), "50 BU cannot pay a batch"))
                .thenExecute(() -> {
                    h.assertValueEqual(FreightRig.water(h.getLevel(), core), 1000, "no water taken without payment");
                    h.assertValueEqual(FreightRig.biomass(h.getLevel(), core), 50, "nor biomass");
                    h.getLevel().removeBlock(core.north(), false);
                })
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core), key(Freight.NO_SAC), "a Gullet without its Sac"))
                .thenExecute(() -> {
                    h.assertValueEqual(
                            FreightRig.fill(h.getLevel(), core.east(), 1000), 0, "an incomplete body takes no water");
                    FreightRig.part(h.getLevel(), core, Direction.NORTH, FreightModule.SAC.get());
                    h.getLevel().removeBlock(core.east(), false);
                })
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core), key(Freight.NO_CISTERN), "a Gullet without a Cistern"))
                .thenExecute(() -> {
                    FreightRig.part(h.getLevel(), core, Direction.EAST, FreightModule.CISTERN.get());
                    h.assertValueEqual(
                            FreightRig.port(h.getLevel(), core.east())
                                    .drain(1000, IFluidHandler.FluidAction.EXECUTE)
                                    .getAmount(),
                            0,
                            "a Gullet port never gives water back");
                    h.assertValueEqual(FreightRig.water(h.getLevel(), core), 1000, "the parts' loss lost nothing");
                    nether.setChunkForced(3009, 3009, false);
                })
                .thenSucceed();
    }

    /**
     * The Wellspring's chunk unloads: the Gullet's travelled batch waits, names the cause and does not load the chunk
     * however long it asks. When the chunk is loaded again the batch arrives once.
     */
    @GameTest(template = "empty", batch = "logistics_unload", timeoutTicks = 2 * BATCH_TICKS + 1200)
    public static void anUnloadedWellspringWaitsAndReceivesTheBatchOnce(GameTestHelper h) {
        ServerLevel nether = nether(h);
        BlockPos well = wellspring(nether, 3013);
        BlockPos core = gullet(h, 1);
        FreightRig.link(h.getLevel(), core, nether, well);
        nether.save(null, true, false);
        nether.setChunkForced(3013, 3013, false);
        h.startSequence()
                .thenWaitUntil(() -> h.assertFalse(nether.hasChunkAt(well), "the Wellspring's chunk is gone"))
                .thenExecute(() -> {
                    FreightRig.fill(h.getLevel(), core.east(), 1000);
                    FreightRig.feed(h.getLevel(), core, 100);
                })
                .thenWaitUntil(() -> h.assertValueEqual(
                        FreightRig.stop(h.getLevel(), core),
                        key(Freight.DESTINATION_UNLOADED),
                        "the travelled batch waits for the unloaded end"))
                .thenIdle(4 * 20)
                .thenExecute(() -> {
                    h.assertFalse(nether.hasChunkAt(well), "asking never loaded the Wellspring's chunk");
                    h.assertValueEqual(
                            List.of(FreightRig.batch(h.getLevel(), core)[0], FreightRig.batch(h.getLevel(), core)[1]),
                            List.of(1000, Freight.TRAVEL_TICKS),
                            "the batch is kept whole in the Gullet");
                    h.assertValueEqual(FreightRig.biomass(h.getLevel(), core), 0, "paid once");
                    TestChunks.force(nether, new ChunkPos(3013, 3013));
                })
                .thenWaitUntil(() -> h.assertValueEqual(FreightRig.water(nether, well), 1000, "arrives on load"))
                .thenIdle(3 * 20)
                .thenExecute(() -> {
                    h.assertValueEqual(FreightRig.water(nether, well), 1000, "once");
                    h.assertValueEqual(FreightRig.accounted(h.getLevel(), core), 0, "nothing left behind");
                    nether.setChunkForced(3013, 3013, false);
                })
                .thenSucceed();
    }

    /**
     * Mid-travel, the Gullet's own chunk is saved, unloaded and read back: the batch keeps its travel and makes no
     * progress while unloaded. Broken mid-travel, the core's item carries water, biomass, batch and destination;
     * placed again with its parts, the same batch arrives once.
     */
    @GameTest(template = "empty", batch = "logistics_unload", timeoutTicks = 2 * BATCH_TICKS + 1400)
    public static void aGulletUnloadedOrBrokenMidTravelKeepsItsBatch(GameTestHelper h) {
        ServerLevel nether = nether(h);
        BlockPos well = wellspring(nether, 3017);
        ServerLevel overworld = h.getLevel();
        ChunkPos home = new ChunkPos(3021, 3021);
        TestChunks.force(overworld, home);
        BlockPos core = home.getMiddleBlockPosition(150).north(3);
        for (BlockPos cell : BlockPos.betweenClosed(core.offset(-2, -1, -2), core.offset(2, 3, 6)))
            overworld.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        FreightRig.body(overworld, core, FreightModule.GULLET.get(), 2);
        FreightRig.link(overworld, core, nether, well);
        FreightRig.fill(overworld, core.east(), 3000);
        FreightRig.feed(overworld, core, 400);
        int[] travelled = new int[1];
        CompoundTag[] carried = new CompoundTag[1];
        h.startSequence()
                .thenWaitUntil(
                        () -> h.assertTrue(FreightRig.batch(overworld, core)[1] >= 20, "a 2000 mB batch is on its way"))
                .thenExecute(() -> {
                    travelled[0] = FreightRig.batch(overworld, core)[1];
                    overworld.save(null, true, false);
                    overworld.setChunkForced(home.x, home.z, false);
                })
                .thenWaitUntil(() -> h.assertFalse(overworld.hasChunkAt(core), "the Gullet's chunk is gone"))
                .thenIdle(Freight.TRAVEL_TICKS)
                .thenExecute(() -> TestChunks.force(overworld, home))
                .thenWaitUntil(
                        () -> h.assertTrue(overworld.getBlockEntity(core) != null, "the Gullet is read back from disk"))
                .thenExecute(() -> {
                    int[] batch = FreightRig.batch(overworld, core);
                    h.assertValueEqual(batch[0], 2000, "the same batch");
                    h.assertTrue(
                            batch[1] >= travelled[0] && batch[1] < Freight.TRAVEL_TICKS,
                            "no travel in the " + Freight.TRAVEL_TICKS + " unloaded ticks: " + batch[1] + " after "
                                    + travelled[0]);
                    h.assertValueEqual(FreightRig.water(nether, well), 0, "nothing arrived while unloaded");
                    carried[0] = FreightRig.saved(overworld, core);
                    List<ItemStack> drops = Block.getDrops(
                            overworld.getBlockState(core), overworld, core, overworld.getBlockEntity(core));
                    h.assertValueEqual(drops.size(), 1, "the core comes out as one item");
                    overworld.removeBlock(core, false);
                    h.assertValueEqual(
                            FreightRig.fill(overworld, core.east(), 1000), 0, "a Cistern without its core takes none");
                    BlockPos moved = core.south(4);
                    overworld.setBlockAndUpdate(
                            moved.below(),
                            org.jd.infestusfrontier.ecology.EcologyModule.LIVING_SUBSTRATE
                                    .get()
                                    .defaultBlockState());
                    var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(overworld);
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, drops.get(0));
                    drops.get(0)
                            .useOn(new net.minecraft.world.item.context.UseOnContext(
                                    overworld,
                                    player,
                                    net.minecraft.world.InteractionHand.MAIN_HAND,
                                    drops.get(0),
                                    new net.minecraft.world.phys.BlockHitResult(
                                            net.minecraft.world.phys.Vec3.atCenterOf(moved.below()),
                                            Direction.UP,
                                            moved.below(),
                                            false)));
                    h.assertTrue(
                            overworld.getBlockState(moved).is(FreightModule.GULLET.get()), "placed again elsewhere");
                    for (String saved : List.of("water", "tank", "batch", "destination"))
                        h.assertValueEqual(
                                FreightRig.saved(overworld, moved).get(saved),
                                carried[0].get(saved),
                                "the item carried " + saved);
                    FreightRig.part(overworld, moved, Direction.NORTH, FreightModule.SAC.get());
                    FreightRig.part(overworld, moved, Direction.EAST, FreightModule.CISTERN.get());
                })
                .thenWaitUntil(() -> h.assertValueEqual(FreightRig.water(nether, well), 2000, "the batch arrives"))
                .thenIdle(3 * 20)
                .thenExecute(() -> {
                    BlockPos moved = core.south(4);
                    h.assertValueEqual(
                            FreightRig.accounted(overworld, moved) + FreightRig.water(nether, well),
                            3000,
                            "once, and the rest is still in the Gullet");
                    overworld.setChunkForced(home.x, home.z, false);
                    nether.setChunkForced(3017, 3017, false);
                })
                .thenSucceed();
    }
}
