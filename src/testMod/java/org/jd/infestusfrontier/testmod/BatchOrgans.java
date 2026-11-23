package org.jd.infestusfrontier.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.jd.infestusfrontier.processing.BatchOrganMenu;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.BatchOrganContents;

/** Fixtures for a batch organ at a test-relative position: hand loading, its menu and what it holds. */
final class BatchOrgans {
    private BatchOrgans() {}

    /** A survival player puts {@code count} of {@code item} into the organ, one right click each. */
    static void load(GameTestHelper h, BlockPos organ, Item item, int count) {
        Player player = EcologyTests.holding(h, GameType.SURVIVAL, item, count);
        for (int i = 0; i < count; i++) EcologyTests.use(h, player, organ, Direction.UP);
    }

    /** The organ's menu for {@code player}, built as the block entity builds it: no GameTest player gets a screen. */
    static BatchOrganMenu menu(GameTestHelper h, BlockPos organ, Player player) {
        MenuProvider provider = (MenuProvider) h.getBlockEntity(organ);
        return (BatchOrganMenu) provider.createMenu(1, player.getInventory(), player);
    }

    /** The organ's menu for an empty-handed survival player. */
    static BatchOrganMenu menu(GameTestHelper h, BlockPos organ) {
        return menu(h, organ, EcologyTests.holding(h, GameType.SURVIVAL, Items.AIR, 0));
    }

    /** What the organ holds now, read from its block entity's components. */
    static BatchOrganContents contents(GameTestHelper h, BlockPos organ) {
        return contentsAt(h, h.absolutePos(organ));
    }

    /** What the organ at the world position {@code absolute} holds, for a test that places organs by world position. */
    static BatchOrganContents contentsAt(GameTestHelper h, BlockPos absolute) {
        BatchOrganContents contents =
                h.getLevel().getBlockEntity(absolute).collectComponents().get(ProcessingModule.BATCH_CONTENTS.get());
        if (contents == null) h.fail("no organ contents at " + absolute.toShortString());
        return contents;
    }
}
