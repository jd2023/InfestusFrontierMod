package org.jd.infestusfrontier.testmod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The network work admissions a tick shares among every Mouth and fluid call of a dimension. A test that needs them all
 * does not have them to itself: an earlier batch may finish in the same tick, and the GameTest server never clears
 * finished tests, so Mouths an earlier test left giving still pulse wherever a running test keeps their chunks ticking.
 */
final class TestNetworkWork {
    private TestNetworkWork() {}

    /** Forgets the admissions spent so far this tick in {@code level} and on the server, so the next calls have all. */
    static void unspent(ServerLevel level) {
        level.removeData(NeoForgeRegistries.ATTACHMENT_TYPES.get(
                ResourceLocation.fromNamespaceAndPath("infestusfrontier", "network_work")));
        level.getServer()
                .overworld()
                .removeData(NeoForgeRegistries.ATTACHMENT_TYPES.get(
                        ResourceLocation.fromNamespaceAndPath("infestusfrontier", "server_network_work")));
    }
}
