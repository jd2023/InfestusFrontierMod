package org.jd.infestusfrontier.testmod;

import static org.jd.infestusfrontier.testmod.TestCrafting.craft;
import static org.jd.infestusfrontier.testmod.TestStacks.stack;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.jd.infestusfrontier.core.storage.PodKind;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.CapsuleStemBlock;
import org.jd.infestusfrontier.storage.ItemCapsuleBlock;
import org.jd.infestusfrontier.storage.ItemCapsulePodMenu;
import org.jd.infestusfrontier.storage.StorageModule;
import org.jd.infestusfrontier.storage.api.CapsuleStock;

/**
 * A Capsule Stem tree rooted at {@link #ROOT}, its pods, and a pod's screen worked as a player works it: the treatment
 * well, a Larder's labels and reserves. Also the stem's crafting parts and a demo station that crafts it.
 */
final class CapsuleTrees {
    static final BlockPos ROOT = new BlockPos(8, 2, 8);
    /** Seed 7 forks east at tier 3, as in the stem tests. */
    static final long FORKING = 7;

    static final int RESERVE_UP = ItemCapsulePodMenu.RESERVE_UP * ItemCapsulePodMenu.BUTTON_STEP;
    /** The first label well of a Larder's screen: treatment well, three compartments, then three labels. */
    static final int LABELS = ItemCapsulePodMenu.COMPARTMENT + PodKind.LARDER_COMPARTMENTS;

    private CapsuleTrees() {}

    static void plant(GameTestHelper h, long seed) {
        h.setBlock(ROOT.below(), EcologyModule.LIVING_SUBSTRATE.get());
        CapsuleStemBlock.plant(h.getLevel(), h.absolutePos(ROOT), seed);
    }

    static boolean grow(GameTestHelper h) {
        return BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), h.getLevel(), h.absolutePos(ROOT));
    }

    static void growAll(GameTestHelper h) {
        for (int fed = 0; fed < 1024 && grow(h); fed++) {}
    }

    private static boolean isPod(GameTestHelper h, BlockPos pos) {
        return h.getBlockState(pos).is(StorageModule.ITEM_CAPSULE.get())
                || h.getBlockState(pos).is(StorageModule.MIXED_CRAW.get())
                || h.getBlockState(pos).is(StorageModule.LARDER.get());
    }

    /** Every pod of the tree, in the order the template is walked. */
    static List<BlockPos> pods(GameTestHelper h) {
        List<BlockPos> pods = new ArrayList<>();
        for (int x = 0; x < 16; x++)
            for (int y = 1; y < 12; y++)
                for (int z = 0; z < 16; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (isPod(h, pos)) pods.add(pos);
                }
        return pods;
    }

    static ItemStack gel(int count) {
        return new ItemStack(ProcessingModule.ELASTIC_GEL.get(), count);
    }

    static ItemStack resin(int count) {
        return new ItemStack(LogisticsModule.SEALING_RESIN.get(), count);
    }

    static MenuPlayer open(GameTestHelper h, BlockPos pod) {
        MenuPlayer player = new MenuPlayer(h.getLevel(), "larder_tests");
        BlockPos at = h.absolutePos(pod);
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() - 1.5);
        player.openMenu((MenuProvider) h.getBlockEntity(pod), at);
        return player;
    }

    static MenuPlayer treat(GameTestHelper h, BlockPos pod, ItemStack treatment) {
        MenuPlayer player = open(h, pod);
        player.containerMenu.setCarried(treatment);
        player.containerMenu.clicked(ItemCapsulePodMenu.TREATMENT, 0, ClickType.PICKUP, player);
        return player;
    }

    /** A pod of {@code block} standing at {@code pod}, facing north, with no support: nothing here needs any. */
    static BlockPos pod(GameTestHelper h, BlockPos pod, Block block, int grade) {
        h.setBlock(
                pod,
                block.defaultBlockState()
                        .setValue(ItemCapsuleBlock.GRADE, grade)
                        .setValue(ItemCapsuleBlock.FACING, Direction.NORTH));
        return pod;
    }

    static BlockPos larder(GameTestHelper h, BlockPos pod, int grade) {
        return pod(h, pod, StorageModule.LARDER.get(), grade);
    }

    static BlockPos aloneLarder(GameTestHelper h, int grade) {
        h.setBlock(ROOT.below(), Blocks.STONE);
        return larder(h, ROOT, grade);
    }

    static CapsuleStock stockOf(GameTestHelper h, BlockPos pod) {
        CapsuleStock stock = h.getBlockEntity(pod).collectComponents().get(StorageModule.CAPSULE_STOCK.get());
        return stock == null ? CapsuleStock.EMPTY : stock;
    }

    /** Steps compartment {@code compartment}'s reserve at the pod's screen to {@code wanted}, up through the settings. */
    static void reserve(GameTestHelper h, BlockPos pod, int compartment, int wanted) {
        MenuPlayer player = open(h, pod);
        for (int i = 0; i < 16 && stockOf(h, pod).mark(compartment).reserve() != wanted; i++)
            player.containerMenu.clickMenuButton(player, RESERVE_UP + compartment);
        player.closeContainer();
        h.assertValueEqual(
                stockOf(h, pod).mark(compartment).reserve(), wanted, "reserve of compartment " + compartment);
    }

    /** Labels compartment {@code compartment} with {@code item} by clicking it on the label well. */
    static void label(GameTestHelper h, BlockPos pod, int compartment, Item item) {
        MenuPlayer player = open(h, pod);
        player.containerMenu.setCarried(stack(item, 1));
        player.containerMenu.clicked(LABELS + compartment, 0, ClickType.PICKUP, player);
        player.closeContainer();
        h.assertTrue(stockOf(h, pod).mark(compartment).label().is(item), "labelled " + item);
    }

    /** The five stem parts with {@code log} as the timber, in a 3x3 grid in the given order, then empty cells. */
    static List<ItemStack> stemParts(ItemStack log) {
        return List.of(
                log,
                new ItemStack(Items.CHEST),
                new ItemStack(ProcessingModule.MEMBRANE_SHEET.get()),
                new ItemStack(ProcessingModule.MEMBRANE_SHEET.get()),
                new ItemStack(EcologyModule.SPORE_CULTURE.get()));
    }

    /** The result of {@code parts} laid in the first cells of a 3x3 grid; empty when no recipe matches. */
    static ItemStack craftStem(GameTestHelper h, List<ItemStack> parts) {
        List<ItemStack> cells = new ArrayList<>(parts);
        while (cells.size() < 9) cells.add(ItemStack.EMPTY);
        return craft(h, 3, 3, cells);
    }

    /**
     * A demo Capsule Stem station: a crafting table beside a chest holding the parts, an oak log to be refused and, when
     * {@code withLog}, an Infected Log, so a player crafts a stem there; without it the player cuts the log from an
     * infected tree first. The chest's oak log, put in the log's place, makes nothing.
     */
    static void assertStemStation(GameTestHelper h, DemoExhibit yard, BlockPos table, BlockPos chest, boolean withLog) {
        ServerLevel level = h.getLevel();
        h.assertTrue(level.getBlockState(yard.at(table)).is(Blocks.CRAFTING_TABLE), "a crafting table at " + table);
        ChestBlockEntity parts = (ChestBlockEntity) level.getBlockEntity(yard.at(chest));
        h.assertTrue(parts != null, "a chest of stem parts at " + chest);
        h.assertTrue(
                (parts.countItem(EcologyModule.INFECTED_LOG_ITEM.get()) >= 1) == withLog
                        && parts.countItem(Items.CHEST) >= 1
                        && parts.countItem(ProcessingModule.MEMBRANE_SHEET.get()) >= 2
                        && parts.countItem(EcologyModule.SPORE_CULTURE.get()) >= 1
                        && parts.countItem(Items.OAK_LOG) >= 1,
                "a chest, two sheets and a culture to craft with, an oak log to be refused, a log only if offered");
        h.assertTrue(
                craftStem(h, stemParts(new ItemStack(EcologyModule.INFECTED_LOG_ITEM.get())))
                        .is(StorageModule.CAPSULE_STEM_ITEM.get()),
                "the chest's parts craft a stem");
        h.assertTrue(craftStem(h, stemParts(new ItemStack(Items.OAK_LOG))).isEmpty(), "its oak log does not");
    }
}
