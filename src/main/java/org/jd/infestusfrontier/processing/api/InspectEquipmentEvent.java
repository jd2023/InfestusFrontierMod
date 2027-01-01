package org.jd.infestusfrontier.processing.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** A player at an open Chamber asks to inspect the selected equipment. */
public final class InspectEquipmentEvent extends Event {
    public final ServerPlayer player;
    public final BlockPos chamber;

    public InspectEquipmentEvent(ServerPlayer player, BlockPos chamber) {
        this.player = player;
        this.chamber = chamber.immutable();
    }
}
