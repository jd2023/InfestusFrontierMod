package org.jd.infestusfrontier.testmod;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.processing.BatchOrganMenu;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.BatchOrganContents;
import org.jd.infestusfrontier.processing.api.OrganBatch;

/** Fixtures for a batch organ at a test-relative position: hand loading, its menu, what it holds and its lobe. */
final class BatchOrgans {
    private BatchOrgans() {}

    /** A survival player puts {@code count} of {@code item} into the organ, one right click each. */
    static void load(GameTestHelper h, BlockPos organ, Item item, int count) {
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, item, count);
        for (int i = 0; i < count; i++) TestPlayers.use(h, player, organ, Direction.UP);
    }

    /** The organ's menu for {@code player}, built as the block entity builds it: no GameTest player gets a screen. */
    static BatchOrganMenu menu(GameTestHelper h, BlockPos organ, Player player) {
        MenuProvider provider = (MenuProvider) h.getBlockEntity(organ);
        return (BatchOrganMenu) provider.createMenu(1, player.getInventory(), player);
    }

    /** The organ's menu for an empty-handed survival player. */
    static BatchOrganMenu menu(GameTestHelper h, BlockPos organ) {
        return menu(h, organ, TestPlayers.holding(h, GameType.SURVIVAL, Items.AIR, 0));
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

    /** Replaces what the organ at {@code at} holds. */
    static void preset(
            GameTestHelper h,
            BlockPos at,
            BatchOrganContents like,
            List<ItemStack> ingredients,
            List<ItemStack> outputs,
            Optional<OrganBatch> batch) {
        h.getBlockEntity(at)
                .applyComponents(
                        DataComponentMap.builder()
                                .set(
                                        ProcessingModule.BATCH_CONTENTS.get(),
                                        new BatchOrganContents(
                                                ingredients,
                                                outputs,
                                                like.waterMb(),
                                                like.biomass(),
                                                like.history(),
                                                batch,
                                                Optional.empty(),
                                                like.experience(),
                                                like.dirtyMb()))
                                .build(),
                        DataComponentPatch.EMPTY);
    }

    /** A Yield Lobe at {@code at} facing the organ, on mature substrate unless it stands on a foundation. */
    static void lobe(GameTestHelper h, BlockPos at, Direction toOrgan) {
        BlockState state = LogisticsModule.YIELD_LOBE
                .get()
                .defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, toOrgan);
        if (!h.getBlockState(at.below()).is(Organs.FOUNDATIONS)) h.setBlock(at.below(), TestSubstrate.mature());
        h.setBlock(at, state);
    }
}
