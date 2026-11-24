package org.jd.infestusfrontier.testmod;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Common entry point of the test mod: registers the fixtures every GameTest class may use. */
@Mod("infestusfrontier_tests")
public final class TestMod {
    public TestMod(IEventBus modBus) {
        modBus.addListener(TestChunks::registerTickets);
        TestItems.register(modBus);
        TestTrees.register(modBus);
    }
}
