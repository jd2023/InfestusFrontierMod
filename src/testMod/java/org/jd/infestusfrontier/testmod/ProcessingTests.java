package org.jd.infestusfrontier.testmod;

import static org.jd.infestusfrontier.testmod.StarterOrgans.GROUND;
import static org.jd.infestusfrontier.testmod.StarterOrgans.feedRepeatedly;
import static org.jd.infestusfrontier.testmod.StarterOrgans.placeSac;
import static org.jd.infestusfrontier.testmod.StarterOrgans.tank;
import static org.jd.infestusfrontier.testmod.TestCapabilities.biomassHandler;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.processing.DigestiveSacBlock;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.StorageModule;

/** The Digestive Sac: feeding, reservation, pause, buckets, output to a neighbor and the state carried on its item. */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class ProcessingTests {
    private static final BlockPos SAC = StarterOrgans.ORGAN;
    private static final int FLESH_TICKS = 160;
    private static final int WHEAT_TICKS = 40;

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void sacPlacesOnlyOnLivingSubstrate(GameTestHelper h) {
        h.setBlock(GROUND, Blocks.STONE);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, ProcessingModule.DIGESTIVE_SAC_ITEM.get(), 1);
        h.placeAt(player, player.getMainHandItem(), GROUND, Direction.UP);
        h.assertBlockPresent(Blocks.AIR, SAC);
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "sac still in hand");
        h.setBlock(GROUND, EcologyModule.LIVING_SUBSTRATE.get());
        h.placeAt(player, player.getMainHandItem(), GROUND, Direction.UP);
        h.assertBlockPresent(ProcessingModule.DIGESTIVE_SAC.get(), SAC);
        h.assertValueEqual(player.getMainHandItem().getCount(), 0, "sac placed");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 300)
    public static void fleshBecomesFiftyBiomassAfterEightSeconds(GameTestHelper h) {
        placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.ROTTEN_FLESH, 2);
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "one flesh taken");
        h.assertValueEqual(tank(h).reserved(), Biomass.of(50), "yield reserved up front");
        h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "nothing stored yet");
        h.runAfterDelay(FLESH_TICKS - 2, () -> h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "not done early"));
        h.runAfterDelay(FLESH_TICKS + 2, () -> {
            h.assertValueEqual(tank(h).stored(), Biomass.of(50), "fifty BU stored");
            h.assertValueEqual(tank(h).reserved(), Biomass.ZERO, "reservation committed");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void sacRefusesASecondItemWhileWorking(GameTestHelper h) {
        placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 2);
        TestPlayers.use(h, player, SAC, Direction.UP);
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "second wheat kept");
        h.assertValueEqual(tank(h).reserved(), Biomass.of(100), "one yield reserved");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void sacOpensItsScreenForAnyHeldItem(GameTestHelper h) {
        placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.STONE, 2);
        h.assertValueEqual(
                TestPlayers.useHeld(h, player, SAC, Direction.UP),
                ItemInteractionResult.CONSUME,
                "the sac answers a held stone itself");
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.assertBlockPresent(Blocks.AIR, SAC.above());
        h.assertValueEqual(
                player.getMainHandItem().getCount(), 2, "the stone stays in hand: the use opened the screen");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 600)
    public static void fullSacRefusesFeedAndAnEmptyBucketTakesAThousand(GameTestHelper h) {
        placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 12);
        feedRepeatedly(h, player, 10, WHEAT_TICKS + 2, () -> {
            h.assertValueEqual(tank(h).stored(), Biomass.of(1000), "ten wheat fill the sac");
            TestPlayers.use(h, player, SAC, Direction.UP);
            h.assertValueEqual(player.getMainHandItem().getCount(), 2, "eleventh wheat refused");
            Player carrier = TestPlayers.holding(h, GameType.SURVIVAL, Items.BUCKET, 1);
            TestPlayers.use(h, carrier, SAC, Direction.UP);
            h.assertTrue(carrier.getMainHandItem().is(StorageModule.BIOMASS_BUCKET.get()), "bucket filled");
            h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "sac emptied");
            TestPlayers.use(h, player, SAC, Direction.UP);
            h.assertValueEqual(player.getMainHandItem().getCount(), 1, "wheat accepted again");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bucketRefusesWhenLessThanAThousandStored(GameTestHelper h) {
        placeSac(h);
        Player carrier = TestPlayers.holding(h, GameType.SURVIVAL, Items.BUCKET, 1);
        TestPlayers.use(h, carrier, SAC, Direction.UP);
        h.assertTrue(carrier.getMainHandItem().is(Items.BUCKET), "bucket unchanged");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void biomassBucketIsRefusedBySac(GameTestHelper h) {
        placeSac(h);
        Player carrier = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, carrier, SAC, Direction.UP);
        h.assertTrue(carrier.getMainHandItem().is(StorageModule.BIOMASS_BUCKET.get()), "biomass kept");
        h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "sac takes nothing in");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 200)
    public static void sacShowsWorkingOnlyWhileABatchExists(GameTestHelper h) {
        placeSac(h);
        assertWorking(h, false);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 1);
        TestPlayers.use(h, player, SAC, Direction.UP);
        assertWorking(h, true);
        h.runAfterDelay(WHEAT_TICKS + 2, () -> {
            assertWorking(h, false);
            h.assertValueEqual(tank(h).stored(), Biomass.of(100), "the batch still finished");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 200)
    public static void feedSlotStartsOneBatchAtATime(GameTestHelper h) {
        placeSac(h);
        IItemHandler feed = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(SAC), null);
        h.assertTrue(feed != null, "the sac exposes its feed slot");
        h.assertTrue(feed.insertItem(0, new ItemStack(Items.STONE), true).getCount() == 1, "stone is refused");
        ItemStack left = feed.insertItem(0, new ItemStack(Items.WHEAT, 2), false);
        h.assertTrue(left.isEmpty(), "two wheat go in");
        h.runAfterDelay(2, () -> {
            assertWorking(h, true);
            h.assertValueEqual(feed.getStackInSlot(0).getCount(), 1, "one wheat taken, one waits");
        });
        h.runAfterDelay(WHEAT_TICKS + 4, () -> {
            assertWorking(h, true);
            h.assertValueEqual(feed.getStackInSlot(0).getCount(), 0, "the second wheat started after the first");
            h.assertValueEqual(tank(h).stored(), Biomass.of(100), "first batch stored");
        });
        h.runAfterDelay(2 * WHEAT_TICKS + 6, () -> {
            assertWorking(h, false);
            h.assertValueEqual(tank(h).stored(), Biomass.of(200), "both batches stored");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void brokenSacDropsItsFeedSlot(GameTestHelper h) {
        placeSac(h);
        IItemHandler feed = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(SAC), null);
        feed.insertItem(0, new ItemStack(Items.ROTTEN_FLESH, 3), false);
        h.setBlock(GROUND, Blocks.STONE); // no foundation: the slot keeps all three
        h.destroyBlock(SAC);
        h.runAfterDelay(2, () -> {
            h.assertItemEntityCountIs(Items.ROTTEN_FLESH, SAC, 1.5, 3);
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 200)
    public static void finishedBatchFlowsIntoTheBladderBesideIt(GameTestHelper h) {
        placeSac(h);
        BlockPos bladder = SAC.east();
        h.setBlock(GROUND.east(), EcologyModule.LIVING_SUBSTRATE.get());
        h.setBlock(bladder, StorageModule.BIOMASS_BLADDER.get());
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 1);
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.runAfterDelay(WHEAT_TICKS + 2, () -> {
            h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "the sac handed its yield on");
            h.assertValueEqual(biomassHandler(h, bladder).tank().stored(), Biomass.of(100), "the bladder holds it");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 300)
    public static void sacPausesWithoutSubstrateAndResumes(GameTestHelper h) {
        placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 1);
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.runAfterDelay(10, () -> h.setBlock(GROUND, Blocks.STONE));
        h.runAfterDelay(WHEAT_TICKS + 20, () -> {
            h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "paused batch did not finish");
            h.setBlock(GROUND, EcologyModule.LIVING_SUBSTRATE.get());
        });
        h.runAfterDelay(WHEAT_TICKS + 20 + WHEAT_TICKS, () -> {
            h.assertValueEqual(tank(h).stored(), Biomass.of(100), "resumed batch finished");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 300)
    public static void brokenSacCarriesItsBiomassAndBatchToTheNewPlace(GameTestHelper h) {
        placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 3);
        feedRepeatedly(h, player, 2, WHEAT_TICKS + 2, () -> {
            TestPlayers.use(h, player, SAC, Direction.UP);
            h.assertValueEqual(tank(h).stored(), Biomass.of(200), "two batches stored");
            h.getLevel().destroyBlock(h.absolutePos(SAC), true);
            h.runAfterDelay(2, () -> {
                List<ItemEntity> drops = h.getEntities(EntityType.ITEM, SAC, 2.0);
                h.assertValueEqual(drops.size(), 1, "one dropped sac");
                ItemStack dropped = drops.get(0).getItem();
                BiomassTank carried = dropped.get(StorageModule.TANK.get());
                h.assertTrue(carried != null && carried.stored().equals(Biomass.of(200)), "item carries 200 BU");
                h.assertTrue(
                        carried.reserved().equals(Biomass.of(100)), "item carries the running batch's reservation");
                drops.get(0).discard();
                BlockPos ground2 = GROUND.east(2);
                h.setBlock(ground2, EcologyModule.LIVING_SUBSTRATE.get());
                Player placer = TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0);
                placer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, dropped.copy());
                h.placeAt(placer, placer.getMainHandItem(), ground2, Direction.UP);
                BiomassTank placed = biomassHandler(h, ground2.above()).tank();
                h.assertValueEqual(placed.stored(), Biomass.of(200), "placed sac keeps 200 BU");
                h.runAfterDelay(WHEAT_TICKS + 2, () -> {
                    h.assertValueEqual(
                            biomassHandler(h, ground2.above()).tank().stored(),
                            Biomass.of(300),
                            "carried batch finished");
                    h.succeed();
                });
            });
        });
    }

    static void assertWorking(GameTestHelper h, boolean working) {
        h.assertBlockState(
                SAC,
                (BlockState s) -> s.getValue(DigestiveSacBlock.WORKING) == working,
                () -> "expected working " + working);
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void batchWithoutReservationIsUnreadable(GameTestHelper h) {
        var registries = unreadableSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 2);
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.assertValueEqual(player.getMainHandItem().getCount(), 2, "an unreadable sac takes no feed");
        h.runAfterDelay(WHEAT_TICKS + 2, () -> {
            CompoundTag kept = h.getBlockEntity(SAC).saveWithoutMetadata(registries);
            h.assertValueEqual(kept.getCompound("batch").getInt("yield"), 100, "the batch bytes stay");
            h.assertValueEqual(kept.getCompound("tank").getInt("reserved"), 0, "the tank bytes stay");
            h.assertValueEqual(tank(h).stored(), Biomass.ZERO, "nothing was committed");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void brokenUnreadableSacKeepsItsBytes(GameTestHelper h) {
        var registries = unreadableSac(h);
        h.getLevel().destroyBlock(h.absolutePos(SAC), true);
        List<ItemEntity> drops = h.getEntities(EntityType.ITEM, SAC, 2.0);
        h.assertValueEqual(drops.size(), 1, "one drop");
        ItemStack dropped = drops.get(0).getItem();
        CompoundTag carried = dropped.get(OrganModule.UNREADABLE_SAVE.get());
        h.assertTrue(
                carried != null && carried.getCompound("batch").getInt("yield") == 100, "the drop carries the bytes");
        h.assertTrue(dropped.get(StorageModule.TANK.get()) == null, "no rebuilt tank beside them");
        drops.get(0).discard();
        Player placer = TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0);
        placer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, dropped.copy());
        h.placeAt(placer, placer.getMainHandItem(), GROUND, Direction.UP);
        h.assertBlockPresent(ProcessingModule.DIGESTIVE_SAC.get(), SAC);
        CompoundTag again = h.getBlockEntity(SAC).saveWithoutMetadata(registries);
        h.assertValueEqual(again.getCompound("batch").getInt("yield"), 100, "placed back with its bytes intact");
        Player feeder = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 1);
        TestPlayers.use(h, feeder, SAC, Direction.UP);
        h.assertValueEqual(feeder.getMainHandItem().getCount(), 1, "still unreadable, still refusing");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void unreadableSacRefusesFeedThroughItsSlot(GameTestHelper h) {
        unreadableSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0);
        MenuProvider provider = (MenuProvider) h.getBlockEntity(SAC);
        var menu = provider.createMenu(1, player.getInventory(), player);
        h.assertFalse(menu.slots.get(0).mayPlace(new ItemStack(Items.WHEAT)), "the feed slot refuses");
        IItemHandler hopperSide = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(SAC), null);
        h.assertTrue(hopperSide != null, "the capability still answers");
        h.assertValueEqual(
                hopperSide.insertItem(0, new ItemStack(Items.WHEAT, 4), false).getCount(), 4, "hoppers too");
        h.succeed();
    }

    /**
     * A Sac loaded from unreadable bytes saves exactly the bytes it loaded, through a real save and load. Its feed, the
     * part of it a Mouth delivered and its steward stay in those bytes: a hand that opens the Sac claims nothing in
     * them, and breaking it spills no feed beside the item that carries them.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void anUnreadableSacSavesTheBytesItLoaded(GameTestHelper h) {
        placeSac(h);
        var registries = h.getLevel().registryAccess();
        CompoundTag bytes = h.getBlockEntity(SAC).saveWithFullMetadata(registries);
        bytes.put("batch", batchWithoutReservation());
        ItemStackHandler feed = new ItemStackHandler(1);
        feed.setStackInSlot(0, new ItemStack(Items.WHEAT, 3));
        bytes.put("feed", feed.serializeNBT(registries));
        bytes.put("delivered", new ItemStack(Items.WHEAT, 2).save(registries));
        h.getBlockEntity(SAC).loadWithComponents(bytes, registries);
        TestBlockEntities.reload(h, SAC);
        TestPlayers.use(h, TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0), SAC, Direction.UP);
        h.assertValueEqual(
                h.getBlockEntity(SAC).saveWithFullMetadata(registries), bytes, "it saves the bytes it loaded");
        h.getLevel().destroyBlock(h.absolutePos(SAC), true);
        List<ItemEntity> drops = h.getEntities(EntityType.ITEM, SAC, 2.0);
        h.assertValueEqual(drops.size(), 1, "the Sac alone, no feed beside it");
        h.assertValueEqual(
                drops.get(0).getItem().get(OrganModule.UNREADABLE_SAVE.get()), bytes, "its item carries the bytes");
        h.succeed();
    }

    /** A Sac whose saved batch promises 100 BU while its tank reserves nothing: decodable, but not as a whole. */
    private static net.minecraft.core.HolderLookup.Provider unreadableSac(GameTestHelper h) {
        placeSac(h);
        var registries = h.getLevel().registryAccess();
        BlockEntity sac = h.getBlockEntity(SAC);
        CompoundTag tag = sac.saveWithoutMetadata(registries);
        tag.put("batch", batchWithoutReservation());
        sac.loadWithComponents(tag, registries);
        return registries;
    }

    /** A wheat batch that promises 100 BU, saved as the Sac saves it. */
    private static CompoundTag batchWithoutReservation() {
        CompoundTag progress = new CompoundTag();
        progress.putString("recipe", "infestusfrontier:digestion/wheat");
        progress.putInt("ticks_required", WHEAT_TICKS);
        progress.putInt("ticks_done", 5);
        CompoundTag batch = new CompoundTag();
        batch.put("batch", progress);
        batch.putInt("yield", 100);
        return batch;
    }

    static ItemStack stackOf(Item item, int count) {
        return new ItemStack(item, count);
    }
}
