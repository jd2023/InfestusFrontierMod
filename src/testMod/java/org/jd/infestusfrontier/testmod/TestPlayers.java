package org.jd.infestusfrontier.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A mock player holding an item, and its right-click on a block face. */
final class TestPlayers {
    private TestPlayers() {}

    static Player holding(GameTestHelper h, GameType mode, Item item, int count) {
        Player player = h.makeMockPlayer(mode);
        // The mock player answers isCreative() but keeps survival abilities; items check the abilities like vanilla.
        player.getAbilities().instabuild = mode.isCreative();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
        return player;
    }

    /** The block's own answer to the held item, before vanilla falls back to item use. */
    static ItemInteractionResult useHeld(GameTestHelper h, Player player, BlockPos cell, Direction face) {
        BlockPos absolute = h.absolutePos(cell);
        Vec3 hit = Vec3.atCenterOf(absolute)
                .add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        return h.getBlockState(cell)
                .useItemOn(
                        player.getMainHandItem(),
                        h.getLevel(),
                        player,
                        InteractionHand.MAIN_HAND,
                        new BlockHitResult(hit, face, absolute, false));
    }

    static void use(GameTestHelper h, Player player, BlockPos cell, Direction face) {
        BlockPos absolute = h.absolutePos(cell);
        Vec3 hit = Vec3.atCenterOf(absolute)
                .add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        h.useBlock(cell, player, new BlockHitResult(hit, face, absolute, false));
    }

    /** Uses the held Spore Culture on the top face of {@code ground} (absolute), as an item, and returns its result. */
    static InteractionResult useCulture(ServerLevel level, Player player, BlockPos ground) {
        ItemStack culture = player.getMainHandItem();
        return culture.useOn(new UseOnContext(
                level,
                player,
                InteractionHand.MAIN_HAND,
                culture,
                new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
    }
}
