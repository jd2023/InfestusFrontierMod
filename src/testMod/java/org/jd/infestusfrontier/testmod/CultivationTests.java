package org.jd.infestusfrontier.testmod;

import static org.jd.infestusfrontier.testmod.BatchOrgans.contents;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.cultivation.CultivationModule;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.logistics.MouthBlock;
import org.jd.infestusfrontier.logistics.MouthMode;
import org.jd.infestusfrontier.logistics.Port;
import org.jd.infestusfrontier.logistics.VascularJunctionBlock;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.StorageModule;
import org.jd.infestusfrontier.storage.api.BiomassFluids;

/** The farm: beds that grow crops, a pouch that keeps its reserve, a planter and a harvester that run on biomass. */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class CultivationTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final BlockPos ORGAN = CENTER.above();

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void rootingGelMakesABedThatTakesWheatAndWaterButNoBiomass(GameTestHelper h) {
        h.setBlock(CENTER, TestSubstrate.mature());
        Player grafter = TestPlayers.holding(h, GameType.SURVIVAL, CultivationModule.ROOTING_GEL.get(), 1);
        TestPlayers.use(h, grafter, CENTER, Direction.UP);
        h.assertBlockPresent(CultivationModule.CULTIVATION_TISSUE.get(), CENTER);
        Player sower = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT_SEEDS, 1);
        TestPlayers.use(h, sower, CENTER, Direction.UP);
        h.assertBlockPresent(Blocks.WHEAT, ORGAN);
        h.assertFalse(h.getBlockState(CENTER).isFertile(h.getLevel(), h.absolutePos(CENTER)), "dry at first");
        Player water = TestPlayers.holding(h, GameType.SURVIVAL, Items.WATER_BUCKET, 1);
        TestPlayers.use(h, water, CENTER, Direction.NORTH);
        h.assertTrue(water.getMainHandItem().is(Items.BUCKET), "the bucket emptied into the bed");
        h.assertTrue(h.getBlockState(CENTER).isFertile(h.getLevel(), h.absolutePos(CENTER)), "wet now");
        IFluidHandler tank =
                h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(CENTER), Direction.UP);
        h.assertValueEqual(
                tank.fill(BiomassFluids.of(Biomass.of(100)), IFluidHandler.FluidAction.SIMULATE),
                0,
                "no biomass in a bed");
        h.assertValueEqual(tank.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.SIMULATE), 0, "full");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aPouchGivesOnlyAboveItsReserveAndTheStickMovesIt(GameTestHelper h) {
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(ORGAN, CultivationModule.SEED_POUCH.get());
        Player sower = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT_SEEDS, 5);
        for (int i = 0; i < 5; i++) TestPlayers.use(h, sower, ORGAN, Direction.UP);
        h.assertTrue(sower.getMainHandItem().isEmpty(), "five seeds went in by hand");
        Player stone = TestPlayers.holding(h, GameType.SURVIVAL, Items.STONE, 1);
        TestPlayers.use(h, stone, ORGAN, Direction.UP);
        h.assertValueEqual(stone.getMainHandItem().getCount(), 1, "stone is not planting stock: the screen opens");
        IItemHandler surplus =
                h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(ORGAN), Direction.UP);
        h.assertValueEqual(surplus.extractItem(0, 64, true).getCount(), 4, "the reserve starts at one");
        Player stick = TestPlayers.holding(h, GameType.SURVIVAL, Items.STICK, 1);
        TestPlayers.use(h, stick, ORGAN, Direction.UP);
        TestPlayers.use(h, stick, ORGAN, Direction.UP);
        h.assertValueEqual(surplus.extractItem(0, 64, true).getCount(), 2, "two sticks: reserve three");
        for (int click = 3; click < 65; click++) TestPlayers.use(h, stick, ORGAN, Direction.UP);
        h.assertValueEqual(surplus.extractItem(0, 64, true).getCount(), 5, "at 65 clicks the reserve is 0 again");
        TestPlayers.use(h, stick, ORGAN, Direction.UP);
        h.assertValueEqual(surplus.extractItem(0, 64, false).getCount(), 4, "then 1: four taken");
        h.assertValueEqual(surplus.getStackInSlot(0).getCount(), 1, "the reserve stays");
        h.assertTrue(
                surplus.insertItem(1, new ItemStack(Items.WHEAT_SEEDS, 4), true).getCount() == 4, "one kind a slot");
        h.assertTrue(
                surplus.insertItem(1, new ItemStack(Items.CARROT, 4), true).isEmpty(),
                "a second kind takes the next slot");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 400)
    public static void theProboscisPlantsItsPlotFromAPouchAndPaysFiveEach(GameTestHelper h) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                h.setBlock(CENTER.offset(dx, 0, dz), CultivationModule.CULTIVATION_TISSUE.get());
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(ORGAN, CultivationModule.PLANTING_PROBOSCIS.get());
        BlockPos pouchGround = CENTER.west();
        h.setBlock(pouchGround, TestSubstrate.mature());
        h.setBlock(pouchGround.above(), CultivationModule.SEED_POUCH.get());
        IItemHandler pouch = h.getLevel()
                .getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(pouchGround.above()), Direction.UP);
        pouch.insertItem(0, new ItemStack(Items.WHEAT_SEEDS, 6), false);
        Player fuel = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, fuel, ORGAN, Direction.UP);
        h.runAfterDelay(300, () -> {
            int wheat = 0;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (h.getBlockState(ORGAN.offset(dx, 0, dz)).is(Blocks.WHEAT)) wheat++;
            h.assertValueEqual(wheat, 5, "five seeds planted: six in the pouch less its reserve of one");
            h.assertValueEqual(pouch.getStackInSlot(0).getCount(), 1, "the reserve stays in the pouch");
            h.assertValueEqual(
                    TestCapabilities.biomassHandler(h, ORGAN).tank().stored().units(), 975, "25 BU paid");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 200)
    public static void aJunctionFeedingThePlanterDoesNotHurryIt(GameTestHelper h) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                h.setBlock(CENTER.offset(dx, 0, dz), CultivationModule.CULTIVATION_TISSUE.get());
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(ORGAN, CultivationModule.PLANTING_PROBOSCIS.get());
        h.getLevel()
                .getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(ORGAN), Direction.UP)
                .insertItem(0, new ItemStack(Items.WHEAT_SEEDS, 8), false);
        Player fuel = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, fuel, ORGAN, Direction.UP);
        // the junction stands beside the planter on the plot's east cell, the Bladder beyond it
        BlockPos junction = ORGAN.east();
        BlockPos tank = junction.east();
        h.setBlock(junction.below(), TestSubstrate.mature());
        h.setBlock(tank.below(), TestSubstrate.mature());
        h.setBlock(tank, StorageModule.BIOMASS_BLADDER.get());
        h.getLevel()
                .getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(tank), Direction.UP)
                .fill(BiomassFluids.of(Biomass.of(4000)), IFluidHandler.FluidAction.EXECUTE);
        h.setBlock(
                junction,
                LogisticsModule.VASCULAR_JUNCTION
                        .get()
                        .defaultBlockState()
                        .setValue(VascularJunctionBlock.PORT.get(Direction.EAST), Port.INTAKE)
                        .setValue(VascularJunctionBlock.PORT.get(Direction.WEST), Port.OUTLET));
        h.runAfterDelay(70, () -> {
            int wheat = 0;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (h.getBlockState(ORGAN.offset(dx, 0, dz)).is(Blocks.WHEAT)) wheat++;
            h.assertTrue(wheat <= 4, "at most one planting a pulse while the junction tops the tank up: " + wheat);
            h.assertTrue(wheat >= 2, "and it keeps planting: " + wheat);
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 500)
    public static void theCompostGlandMakesBoneMealFromFourSeedsAndWater(GameTestHelper h) {
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(ORGAN, ProcessingModule.COMPOST_GLAND.get());
        Player water = TestPlayers.holding(h, GameType.SURVIVAL, Items.WATER_BUCKET, 1);
        TestPlayers.use(h, water, ORGAN, Direction.UP);
        IItemHandler ports =
                h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(ORGAN), Direction.UP);
        h.assertTrue(
                ports.insertItem(0, new ItemStack(Items.WHEAT_SEEDS, 3), false).isEmpty(), "a hopper loads seeds");
        h.runAfterDelay(2, () -> {
            h.assertTrue(contents(h, ORGAN).batch().isEmpty(), "three seeds do not start a batch");
            ports.insertItem(0, new ItemStack(Items.WHEAT_SEEDS, 1), false);
            h.runAfterDelay(2, () -> {
                h.assertTrue(contents(h, ORGAN).batch().isPresent(), "four seeds start on their own");
                h.assertValueEqual(
                        contents(h, ORGAN).batch().orElseThrow().batch().ticksRequired(), 400, "20 seconds");
                h.assertValueEqual(contents(h, ORGAN).waterMb(), 900, "100 mB of water spent");
                h.assertTrue(contents(h, ORGAN).ingredients().get(0).isEmpty(), "all four seeds taken");
            });
        });
        h.runAtTickTime(410, () -> {
            h.assertTrue(contents(h, ORGAN).output().is(Items.BONE_MEAL), "one bone meal");
            h.assertValueEqual(contents(h, ORGAN).output().getCount(), 1, "one");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 200)
    public static void theCorollaCutsRipeCropsIntoItsSlotsAndLeavesTheRest(GameTestHelper h) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                h.setBlock(CENTER.offset(dx, 0, dz), CultivationModule.CULTIVATION_TISSUE.get());
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(ORGAN, CultivationModule.HARVEST_COROLLA.get());
        h.setBlock(ORGAN.north(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        h.setBlock(ORGAN.south(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3));
        h.setBlock(ORGAN.east(), Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7));
        Player fuel = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, fuel, ORGAN, Direction.UP);
        h.runAfterDelay(100, () -> {
            h.assertBlockPresent(Blocks.AIR, ORGAN.north());
            h.assertBlockPresent(Blocks.AIR, ORGAN.east());
            h.assertBlockPresent(Blocks.WHEAT, ORGAN.south());
            IItemHandler out =
                    h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(ORGAN), Direction.UP);
            int wheat = 0, carrots = 0;
            for (int slot = 0; slot < out.getSlots(); slot++) {
                if (out.getStackInSlot(slot).is(Items.WHEAT))
                    wheat += out.getStackInSlot(slot).getCount();
                if (out.getStackInSlot(slot).is(Items.CARROT))
                    carrots += out.getStackInSlot(slot).getCount();
            }
            h.assertValueEqual(wheat, 1, "one wheat from the ripe wheat");
            h.assertTrue(carrots >= 2, "carrots from the ripe carrots: " + carrots);
            h.assertValueEqual(
                    out.insertItem(0, new ItemStack(Items.STONE), true).getCount(), 1, "nothing goes in");
            h.assertValueEqual(
                    out.extractItem(0, 64, true).getCount(),
                    out.getStackInSlot(0).getCount(),
                    "everything comes out");
            h.assertValueEqual(
                    TestCapabilities.biomassHandler(h, ORGAN).tank().stored().units(), 990, "10 BU paid for two crops");
            h.assertItemEntityNotPresent(Items.WHEAT, ORGAN, 3.0);
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 100)
    public static void aFullCorollaLeavesTheCropStanding(GameTestHelper h) {
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(CENTER.north(), CultivationModule.CULTIVATION_TISSUE.get());
        h.setBlock(ORGAN, CultivationModule.HARVEST_COROLLA.get());
        h.setBlock(ORGAN.north(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        IItemHandler out =
                h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(ORGAN), Direction.UP);
        var inner = h.getBlockEntity(ORGAN);
        for (int slot = 0; slot < out.getSlots(); slot++)
            ((org.jd.infestusfrontier.cultivation.PlotOrganMenu) ((net.minecraft.world.MenuProvider) inner)
                            .createMenu(
                                    1,
                                    TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0)
                                            .getInventory(),
                                    null))
                    .getSlot(slot)
                    .set(new ItemStack(Items.STONE, 64));
        Player fuel = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, fuel, ORGAN, Direction.UP);
        h.runAfterDelay(60, () -> {
            h.assertBlockPresent(Blocks.WHEAT, ORGAN.north());
            h.assertValueEqual(
                    TestCapabilities.biomassHandler(h, ORGAN).tank().stored().units(), 1000, "nothing paid");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 100)
    public static void anOutputMouthEmptiesTheCorollaIntoAChest(GameTestHelper h) {
        // the corolla stands on an output Mouth; an Item Vein leads to an intake Mouth under the chest
        h.setBlock(CENTER, mouth(MouthMode.OUTPUT));
        h.setBlock(CENTER.north(), CultivationModule.CULTIVATION_TISSUE.get());
        h.setBlock(ORGAN, CultivationModule.HARVEST_COROLLA.get());
        h.setBlock(ORGAN.north(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        h.setBlock(CENTER.east(), LogisticsModule.ITEM_VEIN.get());
        h.setBlock(CENTER.east().east(), mouth(MouthMode.INTAKE));
        h.setBlock(ORGAN.east().east(), Blocks.CHEST);
        Player fuel = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, fuel, ORGAN, Direction.UP);
        h.runAfterDelay(80, () -> {
            ChestBlockEntity chest =
                    (ChestBlockEntity) h.getBlockEntity(ORGAN.east().east());
            h.assertValueEqual(chest.countItem(Items.WHEAT), 1, "the wheat reached the chest");
            h.succeed();
        });
    }

    /**
     * A bed placed from an item whose carried fluid is not water keeps that fluid as unreadable bytes instead of
     * dropping it: it takes no water, saves the lava, and the components it gives when broken carry the bytes alone. A
     * bed placed from an item made of those components is the same unreadable bed. A broken bed itself drops Dead
     * Tissue, so the components are the way the engine hands its state back, as for a Creative pick.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aBedPlacedWithCarriedLavaKeepsItAsUnreadableBytes(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        SimpleFluidContent lava = SimpleFluidContent.copyOf(new FluidStack(Fluids.LAVA, 500));
        Tag lavaBytes = SimpleFluidContent.CODEC
                .encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), lava)
                .getOrThrow();
        ItemStack carrying = new ItemStack(CultivationModule.CULTIVATION_TISSUE_ITEM.get());
        carrying.set(LogisticsModule.FLUID_CONTENT.get(), lava);
        placeBed(h, carrying);
        assertUnreadableBed(h, lavaBytes);
        DataComponentMap given = h.getBlockEntity(CENTER).collectComponents();
        h.getLevel().destroyBlock(h.absolutePos(CENTER), false);
        h.assertTrue(given.get(LogisticsModule.FLUID_CONTENT.get()) == null, "no lava given back as water content");
        CompoundTag kept = given.get(OrganModule.UNREADABLE_SAVE.get());
        h.assertTrue(kept != null && lavaBytes.equals(kept.get("water")), "the bytes are given back: " + kept);
        ItemStack carried = new ItemStack(CultivationModule.CULTIVATION_TISSUE_ITEM.get());
        carried.applyComponents(given);
        placeBed(h, carried);
        assertUnreadableBed(h, lavaBytes);
        h.succeed();
    }

    /**
     * A Corolla loaded from unreadable bytes keeps its slots and its steward in them: it saves the bytes it loaded,
     * through a real save and load, a hand that opens it claims nothing in them, and breaking it spills nothing beside
     * the item that carries them.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void anUnreadableCorollaKeepsItsSlotsInItsBytes(GameTestHelper h) {
        h.setBlock(CENTER, TestSubstrate.mature());
        h.setBlock(ORGAN, CultivationModule.HARVEST_COROLLA.get());
        var registries = h.getLevel().registryAccess();
        CompoundTag bytes = h.getBlockEntity(ORGAN).saveWithFullMetadata(registries);
        bytes.getCompound("tank").putInt("capacity", 5000);
        ItemStackHandler slots = new ItemStackHandler(bytes.getCompound("items").getInt("Size"));
        slots.setStackInSlot(0, new ItemStack(Items.WHEAT, 5));
        bytes.put("items", slots.serializeNBT(registries));
        h.getBlockEntity(ORGAN).loadWithComponents(bytes, registries);
        TestBlockEntities.reload(h, ORGAN);
        TestPlayers.use(h, TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0), ORGAN, Direction.UP);
        h.assertValueEqual(
                h.getBlockEntity(ORGAN).saveWithFullMetadata(registries), bytes, "it saves the bytes it loaded");
        h.getLevel().destroyBlock(h.absolutePos(ORGAN), true);
        List<ItemEntity> drops = h.getEntities(EntityType.ITEM, ORGAN, 2.0);
        h.assertValueEqual(drops.size(), 1, "the Corolla alone, no wheat beside it");
        h.assertValueEqual(
                drops.get(0).getItem().get(OrganModule.UNREADABLE_SAVE.get()), bytes, "its item carries the bytes");
        h.succeed();
    }

    /** A survival player places {@code stack} as the bed at {@link #CENTER}. */
    private static void placeBed(GameTestHelper h, ItemStack stack) {
        Player placer = TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0);
        placer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        h.placeAt(placer, stack, CENTER.below(), Direction.UP);
        h.assertBlockPresent(CultivationModule.CULTIVATION_TISSUE.get(), CENTER);
    }

    /** The bed at {@link #CENTER} takes no water and saves {@code water} as it was carried. */
    private static void assertUnreadableBed(GameTestHelper h, Tag water) {
        h.assertValueEqual(
                TestCapabilities.fluidHandler(h, CENTER)
                        .fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.EXECUTE),
                0,
                "an unreadable bed takes no water");
        h.assertValueEqual(
                h.getBlockEntity(CENTER)
                        .saveWithoutMetadata(h.getLevel().registryAccess())
                        .get("water"),
                water,
                "it saves the carried fluid");
    }

    private static BlockState mouth(MouthMode mode) {
        return LogisticsModule.MOUTH.get().defaultBlockState().setValue(MouthBlock.MODE, mode);
    }
}
