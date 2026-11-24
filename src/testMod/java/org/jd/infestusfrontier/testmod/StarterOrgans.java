package org.jd.infestusfrontier.testmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.StorageModule;

/** A Digestive Sac or a Biomass Bladder standing alone on Living Substrate, and the biomass in its tank. */
final class StarterOrgans {
    static final BlockPos GROUND = new BlockPos(1, 1, 1);
    /** Where {@link #placeSac} and {@link #placeBladder} put the organ. */
    static final BlockPos ORGAN = GROUND.above();

    private StarterOrgans() {}

    static void placeSac(GameTestHelper h) {
        h.setBlock(GROUND, EcologyModule.LIVING_SUBSTRATE.get());
        h.setBlock(ORGAN, ProcessingModule.DIGESTIVE_SAC.get());
    }

    static void placeBladder(GameTestHelper h) {
        h.setBlock(GROUND, EcologyModule.LIVING_SUBSTRATE.get());
        h.setBlock(ORGAN, StorageModule.BIOMASS_BLADDER.get());
    }

    /** The tank of the organ at {@link #ORGAN}. */
    static BiomassTank tank(GameTestHelper h) {
        return TestCapabilities.biomassHandler(h, ORGAN).tank();
    }

    /** Feeds the held item {@code times} times, waiting {@code gap} ticks after each, then runs {@code then}. */
    static void feedRepeatedly(GameTestHelper h, Player player, int times, int gap, Runnable then) {
        for (int i = 0; i < times; i++) {
            final int round = i;
            h.runAfterDelay((long) round * gap, () -> TestPlayers.use(h, player, ORGAN, Direction.UP));
        }
        h.runAfterDelay((long) times * gap, then);
    }
}
