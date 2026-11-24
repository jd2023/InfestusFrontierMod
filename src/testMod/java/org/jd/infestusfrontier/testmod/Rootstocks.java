package org.jd.infestusfrontier.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.jd.infestusfrontier.mining.TunnelRootMenu;

/** A Rootstock's screen, and the open cells of the passages it grows. */
final class Rootstocks {
    private Rootstocks() {}

    /** The screen of the Rootstock at {@code head}; a missing Rootstock fails the test. */
    static TunnelRootMenu menu(GameTestHelper h, ServerLevel level, BlockPos head, Player player) {
        h.assertTrue(level.getBlockEntity(head) instanceof MenuProvider, "a Rootstock at " + head);
        return (TunnelRootMenu)
                ((MenuProvider) level.getBlockEntity(head)).createMenu(0, player.getInventory(), player);
    }

    /**
     * True for a passage block a player moves through: air, or what a grower grows in a passage with no collision, its
     * ribs, scars and lights. Fluid does not count as open here.
     */
    static boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().isEmpty()
                && state.getCollisionShape(level, pos).isEmpty();
    }
}
