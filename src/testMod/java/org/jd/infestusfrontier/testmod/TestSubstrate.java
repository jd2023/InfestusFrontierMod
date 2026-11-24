package org.jd.infestusfrontier.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.ecology.LivingSubstrateBlock;
import org.jd.infestusfrontier.ecology.SubstrateStage;

/** Living Substrate in a test: the mature cell organs stand on, and checks of a cell's stage and vigor. */
final class TestSubstrate {
    private TestSubstrate() {}

    static BlockState mature() {
        return EcologyModule.LIVING_SUBSTRATE
                .get()
                .defaultBlockState()
                .setValue(LivingSubstrateBlock.STAGE, SubstrateStage.MATURE);
    }

    static void assertVigor(GameTestHelper h, BlockPos cell, int vigor) {
        h.assertBlockState(
                cell,
                (BlockState s) -> s.getValue(LivingSubstrateBlock.VIGOR) == vigor,
                () -> "expected vigor " + vigor);
    }

    static void assertStage(GameTestHelper h, BlockPos cell, SubstrateStage stage) {
        Block substrate = EcologyModule.LIVING_SUBSTRATE.get();
        h.assertBlockPresent(substrate, cell);
        h.assertBlockState(
                cell,
                (BlockState s) -> s.getValue(LivingSubstrateBlock.STAGE) == stage,
                () -> "expected stage " + stage.getSerializedName());
    }
}
