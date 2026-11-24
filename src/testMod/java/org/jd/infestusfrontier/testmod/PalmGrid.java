package org.jd.infestusfrontier.testmod;

import static org.jd.infestusfrontier.testmod.TestStacks.stack;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.ShapingPalmMenu;
import org.jd.infestusfrontier.processing.api.PalmContents;

/**
 * A Shaping Palm's crafting grid, worked through the screen a player uses, and what the organ, the player and the
 * ground hold afterwards. {@link #palm} stands the Palm at {@link #AT} on mature substrate.
 */
final class PalmGrid {
    static final int RESULT = ShapingPalmMenu.RESULT;
    static final int CELL = ShapingPalmMenu.FIRST_CELL;
    static final BlockPos AT = new BlockPos(2, 2, 2);

    private PalmGrid() {}

    static BlockPos palm(GameTestHelper h) {
        h.setBlock(AT.below(), TestSubstrate.mature());
        h.setBlock(AT, ProcessingModule.SHAPING_PALM.get());
        return AT;
    }

    static MenuPlayer open(GameTestHelper h, BlockPos at, String name) {
        MenuPlayer player = new MenuPlayer(h.getLevel(), name);
        BlockPos absolute = h.absolutePos(at);
        player.moveTo(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() - 1.5);
        player.openMenu((MenuProvider) h.getBlockEntity(at), absolute);
        player.containerMenu.broadcastChanges(); // the first tick of an open screen looks the result up
        return player;
    }

    static MenuPlayer open(GameTestHelper h, BlockPos at) {
        return open(h, at, "palm_tests");
    }

    /** Puts {@code stack} in grid cell {@code cell} (0 to 8) with the cursor, as a click on the well does. */
    static void put(MenuPlayer player, int cell, ItemStack stack) {
        player.containerMenu.setCarried(stack);
        player.containerMenu.clicked(CELL + cell, 0, ClickType.PICKUP, player);
    }

    static ItemStack result(MenuPlayer player) {
        return player.containerMenu.getSlot(RESULT).getItem();
    }

    /** What the organ itself holds, read from its block entity, not from any menu. */
    static PalmContents grid(GameTestHelper h, BlockPos at) {
        return h.getBlockEntity(at)
                .collectComponents()
                .getOrDefault(ProcessingModule.PALM_CONTENTS.get(), PalmContents.EMPTY);
    }

    static ItemStack cell(GameTestHelper h, BlockPos at, int cell) {
        return grid(h, at).cell(cell);
    }

    static int held(Player player, Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) if (stack.is(item)) count += stack.getCount();
        return count;
    }

    static int total(Player player, Item item) {
        return held(player, item)
                + (player.containerMenu.getCarried().is(item)
                        ? player.containerMenu.getCarried().getCount()
                        : 0);
    }

    static void fillInventory(Player player) {
        for (int i = 0; i < player.getInventory().items.size(); i++)
            player.getInventory().items.set(i, stack(Items.DIRT, 64));
    }

    static List<ItemEntity> loose(GameTestHelper h, BlockPos at) {
        return h.getEntities(EntityType.ITEM, at, 4.0);
    }
}
