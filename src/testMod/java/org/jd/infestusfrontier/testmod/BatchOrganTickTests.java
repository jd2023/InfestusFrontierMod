package org.jd.infestusfrontier.testmod;

import static org.jd.infestusfrontier.testmod.BatchOrgans.contents;
import static org.jd.infestusfrontier.testmod.BatchOrgans.menu;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.organ.OrganHistory;
import org.jd.infestusfrontier.core.processing.Batch;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.processing.BatchOrganMenu;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.BatchOrganContents;
import org.jd.infestusfrontier.processing.api.OrganBatch;
import org.jd.infestusfrontier.testmod.TestChunks.Region;

/**
 * How a working batch organ ticks, on a Bio-Furnace smelting raw iron. A batch that only advances marks its chunk for
 * saving now and then, not every tick, so a real save and load costs it a little progress and never its result. A
 * finished batch whose output has no room asks the output once and then waits without asking again until the output
 * changes; then it goes in at once, whether a hand, a shift-click or a hopper made the room.
 */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class BatchOrganTickTests {
    private static final BlockPos GROUND = new BlockPos(1, 1, 1);
    private static final BlockPos FURNACE = GROUND.above();
    private static final String RAW_IRON_RECIPE = "minecraft:iron_ingot_from_smelting_raw_iron";
    private static final int SMELT_TICKS = 320;
    /** The most progress a save and load may cost a running batch. */
    private static final int MOST_LOST_TICKS = 20;
    /** The most ticks a finished batch may wait once its output has room. */
    private static final int MOST_DELIVERY_TICKS = 2;
    /** The furnace's output slot in its item handler, after its one ingredient slot. */
    private static final int OUTPUT_PORT = 1;
    /** The yard's floor height: open air, high over the flat test world. */
    private static final int TOP = 100;
    /** The progress at which the level is saved first: one tick past the batch's mark for saving at 20. */
    private static final int FIRST_SAVE = 21;
    /** The last tick before the batch's next mark for saving, at 40. */
    private static final int BEFORE_NEXT_MARK = 39;
    /** The progress at which the level is saved again, past that mark. */
    private static final int SECOND_SAVE = 41;
    /** The progress at which the chunk is unloaded: an arbitrary tick between two marks. */
    private static final int CUT = 55;
    /** How long the unloaded chunk stays unloaded, so it is read back from disk and not revived from memory. */
    private static final int UNLOADED_TICKS = 20;

    private BatchOrganTickTests() {}

    /**
     * A furnace smelts in a yard of its own. The level is saved at tick 21 of the batch, and the chunk stays clean while
     * the batch only advances to tick 39. The level is saved again at 41 and the chunk is unloaded at 55, written only
     * if something marked it since, and read back from disk into a new block entity: the batch lost at most 20 ticks,
     * and it smelts on to the one ingot it promised, once.
     */
    @GameTest(
            templateNamespace = "infestusfrontier_tests",
            template = "empty",
            batch = "batch_organ_unload",
            timeoutTicks = 1200)
    public static void aBatchCutOffBySaveAndLoadLosesAtMostTwentyTicksAndMakesItsIngotOnce(GameTestHelper h) {
        Site site = Site.of(h, Region.BATCH_ORGAN_UNLOAD, 0, TOP, new BlockPos(-1, -1, -1), new BlockPos(1, 1, 1));
        ServerLevel level = site.level();
        BlockPos at = site.start();
        level.setBlockAndUpdate(at.below(), TestSubstrate.mature());
        level.setBlockAndUpdate(at, ProcessingModule.BIO_FURNACE.get().defaultBlockState());
        IItemHandler ports = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP);
        h.assertTrue(
                ports != null
                        && ports.insertItem(0, new ItemStack(Items.RAW_IRON), false)
                                .isEmpty(),
                "the furnace takes one raw iron");
        site.feed(BlockPos.ZERO, Biomass.BUCKET.units());
        LevelChunk chunk = level.getChunkAt(at);
        BlockEntity[] cut = new BlockEntity[1];
        AtomicReference<List<ItemStack>> promised = new AtomicReference<>(List.of());
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(done(level.getBlockEntity(at)) >= FIRST_SAVE, "the batch runs"))
                .thenExecute(() -> {
                    level.save(null, true, false);
                    h.assertFalse(chunk.isUnsaved(), "the save wrote the chunk");
                })
                .thenWaitUntil(
                        () -> h.assertTrue(done(level.getBlockEntity(at)) >= BEFORE_NEXT_MARK, "the batch runs on"))
                .thenExecute(() -> h.assertFalse(
                        chunk.isUnsaved(), "eighteen ticks that only advance the batch mark nothing for saving"))
                .thenWaitUntil(() -> h.assertTrue(done(level.getBlockEntity(at)) >= SECOND_SAVE, "past its mark"))
                .thenExecute(() -> level.save(null, true, false))
                .thenWaitUntil(() -> h.assertTrue(done(level.getBlockEntity(at)) >= CUT, "between two marks"))
                .thenExecute(() -> {
                    cut[0] = level.getBlockEntity(at);
                    promised.set(batch(cut[0]).results());
                    level.setChunkForced(site.chunk().x, site.chunk().z, false);
                })
                .thenWaitUntil(() -> h.assertFalse(level.hasChunkAt(at), "the chunk is gone"))
                .thenExecute(() -> level.save(null, true, false))
                .thenIdle(UNLOADED_TICKS)
                .thenExecute(() -> TestChunks.force(level, site.chunk()))
                .thenWaitUntil(() -> h.assertTrue(
                        level.hasChunkAt(at) && level.getBlockEntity(at) != null, "the chunk and the furnace are back"))
                .thenExecute(() -> {
                    BlockEntity read = level.getBlockEntity(at);
                    h.assertTrue(read != cut[0], "a new block entity, read from the saved chunk");
                    int lost = done(cut[0]) - done(read);
                    h.assertTrue(
                            lost >= 0 && lost <= MOST_LOST_TICKS,
                            "the batch was cut off at tick " + done(cut[0]) + " and read back at " + done(read));
                    h.assertTrue(
                            ItemStack.listMatches(batch(read).results(), promised.get()),
                            "it still promises " + promised.get());
                })
                .thenWaitUntil(() -> h.assertTrue(
                        contentsOf(level.getBlockEntity(at)).batch().isEmpty(), "the batch finishes"))
                .thenExecute(() -> {
                    BatchOrganContents made = contentsOf(level.getBlockEntity(at));
                    h.assertTrue(
                            ItemStack.listMatches(made.outputs(), promised.get()),
                            "the output holds exactly the promised ingot: " + made.outputs());
                    h.assertValueEqual(made.history().completedBatches(), 1, "one batch is counted");
                    h.assertTrue(made.ingredients().get(0).isEmpty(), "and its raw iron was taken once");
                    site.release();
                })
                .thenSucceed();
    }

    /** A sneaking empty hand takes the stick that blocks the finished ingot, and the ingot goes in at once. */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aFinishedBatchFillsAnOutputEmptiedByHandWithinTwoTicks(GameTestHelper h) {
        placeFurnace(h);
        preset(h, SMELT_TICKS, new ItemStack(Items.STICK));
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0);
        player.setShiftKeyDown(true);
        long[] emptied = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> refused(h))
                .thenExecute(() -> {
                    TestPlayers.use(h, player, FURNACE, Direction.UP);
                    h.assertValueEqual(player.getInventory().countItem(Items.STICK), 1, "the hand took the stick");
                    h.assertTrue(contents(h, FURNACE).output().isEmpty(), "the output slot is empty");
                    emptied[0] = h.getTick();
                })
                .thenWaitUntil(() -> h.assertTrue(contents(h, FURNACE).output().is(Items.IRON_INGOT), "the ingot"))
                .thenExecute(() -> deliveredSoon(h, emptied[0]))
                .thenSucceed();
    }

    /**
     * A hopper under a Yield Lobe pulls the stick that blocks the finished ingot out of the furnace, and the ingot goes
     * in at once.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aFinishedBatchFillsAnOutputEmptiedByAHopperWithinTwoTicks(GameTestHelper h) {
        placeFurnace(h);
        preset(h, SMELT_TICKS, new ItemStack(Items.STICK));
        BlockPos lobe = FURNACE.east();
        BlockPos hopper = lobe.below();
        long[] emptied = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> refused(h))
                .thenExecute(() -> {
                    h.setBlock(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
                    h.setBlock(
                            lobe,
                            LogisticsModule.YIELD_LOBE
                                    .get()
                                    .defaultBlockState()
                                    .setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
                })
                .thenWaitUntil(() -> h.assertValueEqual(
                        ((HopperBlockEntity) h.getBlockEntity(hopper)).countItem(Items.STICK),
                        1,
                        "the hopper pulls the stick through the lobe"))
                .thenExecute(() -> emptied[0] = h.getTick())
                .thenWaitUntil(() -> h.assertValueEqual(
                        contents(h, FURNACE).history().completedBatches(), 1, "the ingot is delivered"))
                .thenExecute(() -> deliveredSoon(h, emptied[0]))
                .thenSucceed();
    }

    /**
     * A shift-click into a nearly full inventory takes four of a full stack of ingots. The output's stack shrinks where
     * it lies, and the menu still tells the furnace, whose finished ingot then goes in at once.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aShiftClickThatTakesPartOfTheOutputMakesRoomForTheWaitingBatch(GameTestHelper h) {
        placeFurnace(h);
        preset(h, SMELT_TICKS, new ItemStack(Items.IRON_INGOT, 64));
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0);
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 60));
        long[] emptied = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> refused(h))
                .thenExecute(() -> {
                    BatchOrganMenu menu = menu(h, FURNACE, player);
                    menu.clicked(menu.outputSlot(), 0, ClickType.QUICK_MOVE, player);
                    h.assertValueEqual(player.getInventory().countItem(Items.IRON_INGOT), 64, "four ingots fit");
                    h.assertValueEqual(contents(h, FURNACE).output().getCount(), 60, "sixty stay in the furnace");
                    emptied[0] = h.getTick();
                })
                .thenWaitUntil(() ->
                        h.assertValueEqual(contents(h, FURNACE).output().getCount(), 61, "the finished ingot goes in"))
                .thenExecute(() -> deliveredSoon(h, emptied[0]))
                .thenSucceed();
    }

    /**
     * A batch that finishes with no room for its ingot asks the output once, then not at all through 100 ticks of an
     * unchanged output. A pipe taking the stick makes it ask again, and the ingot goes in.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 200)
    public static void aRefusedBatchAsksTheOutputAgainOnlyWhenItChanges(GameTestHelper h) {
        placeFurnace(h);
        preset(h, SMELT_TICKS - 1, new ItemStack(Items.STICK));
        CountingOutput output = CountingOutput.install(h.getBlockEntity(FURNACE));
        int[] refusal = new int[1];
        h.startSequence()
                .thenWaitUntil(() -> refused(h))
                .thenExecute(() -> {
                    refusal[0] = output.simulated;
                    h.assertValueEqual(refusal[0], 1, "the finished batch asked once for its one ingot");
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    h.assertValueEqual(output.simulated, refusal[0], "no insert simulated in 100 ticks");
                    IItemHandler ports = h.getLevel()
                            .getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(FURNACE), Direction.DOWN);
                    h.assertTrue(
                            ports != null
                                    && ports.extractItem(OUTPUT_PORT, 1, false).is(Items.STICK),
                            "a pipe takes the stick");
                })
                .thenWaitUntil(() -> h.assertTrue(contents(h, FURNACE).output().is(Items.IRON_INGOT), "the ingot"))
                .thenExecute(() -> h.assertTrue(output.simulated > refusal[0], "the change made it ask again"))
                .thenSucceed();
    }

    private static void placeFurnace(GameTestHelper h) {
        h.setBlock(GROUND, EcologyModule.LIVING_SUBSTRATE.get());
        h.setBlock(FURNACE, ProcessingModule.BIO_FURNACE.get());
    }

    /** The furnace holds a raw iron batch {@code ticksDone} ticks in, promising one ingot, and {@code output}. */
    private static void preset(GameTestHelper h, int ticksDone, ItemStack output) {
        OrganBatch smelting = new OrganBatch(
                new Batch(RAW_IRON_RECIPE, SMELT_TICKS, ticksDone),
                new ItemStack(Items.IRON_INGOT),
                Optional.empty(),
                0f);
        h.getBlockEntity(FURNACE)
                .applyComponents(
                        DataComponentMap.builder()
                                .set(
                                        ProcessingModule.BATCH_CONTENTS.get(),
                                        new BatchOrganContents(
                                                List.of(ItemStack.EMPTY),
                                                output,
                                                0,
                                                BiomassTank.empty(Biomass.of(2000)),
                                                OrganHistory.NONE,
                                                Optional.of(smelting)))
                                .build(),
                        DataComponentPatch.EMPTY);
    }

    /** Passes once the furnace's batch has finished and waits for room in the output slot. */
    private static void refused(GameTestHelper h) {
        h.assertTrue(contents(h, FURNACE).batch().map(OrganBatch::isDone).orElse(false), "the batch has finished");
        h.assertValueEqual(menu(h, FURNACE).blocked(), 1, "and waits for room in the output");
    }

    private static void deliveredSoon(GameTestHelper h, long roomAt) {
        long waited = h.getTick() - roomAt;
        h.assertTrue(waited <= MOST_DELIVERY_TICKS, "delivered " + waited + " ticks after the output had room");
    }

    private static BatchOrganContents contentsOf(BlockEntity organ) {
        BatchOrganContents contents = organ.collectComponents().get(ProcessingModule.BATCH_CONTENTS.get());
        if (contents == null) throw new IllegalStateException("no organ contents in " + organ);
        return contents;
    }

    private static OrganBatch batch(BlockEntity organ) {
        return contentsOf(organ).batch().orElseThrow(() -> new IllegalStateException("no batch in " + organ));
    }

    /** Ticks done of the organ's batch, or -1 while it runs none. */
    private static int done(BlockEntity organ) {
        return contentsOf(organ)
                .batch()
                .map(running -> running.batch().ticksDone())
                .orElse(-1);
    }

    /**
     * Stands in for the organ's own output handler, holding what it held: it counts the inserts it is asked to
     * simulate and tells the organ of every change, as the organ's handler does.
     */
    private static final class CountingOutput extends ItemStackHandler {
        private final Runnable changed;
        private int simulated;

        private CountingOutput(int slots, Runnable changed) {
            super(slots);
            this.changed = changed;
        }

        static CountingOutput install(BlockEntity organ) {
            try {
                Field field = organ.getClass().getDeclaredField("output");
                field.setAccessible(true);
                Method outputChanged = organ.getClass().getDeclaredMethod("outputChanged");
                outputChanged.setAccessible(true);
                ItemStackHandler own = (ItemStackHandler) field.get(organ);
                CountingOutput counting = new CountingOutput(own.getSlots(), () -> {
                    try {
                        outputChanged.invoke(organ);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException("cannot tell the organ its output changed", e);
                    }
                });
                for (int slot = 0; slot < own.getSlots(); slot++) counting.stacks.set(slot, own.getStackInSlot(slot));
                field.set(organ, counting);
                return counting;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot count the organ's output", e);
            }
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (simulate) simulated++;
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed.run();
        }
    }
}
