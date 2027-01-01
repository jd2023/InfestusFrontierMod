package org.jd.infestusfrontier.equipment;

import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jd.infestusfrontier.core.equipment.Lineage;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.foundation.screen.StatusBars;

final class EquipmentHudScreen {
    private EquipmentHudScreen() {}

    static void register(RegisterGuiLayersEvent e) {
        StatusBars.register(e, EquipmentModule.HUD_ID, player -> {
            var bars = new java.util.ArrayList<StatusBars.Bar>();
            for (var slot : Metabolism.SLOTS) {
                var piece = player.getItemBySlot(slot);
                if (!Traits.living(piece) || slot.isArmor() != (piece.getItem() instanceof AwakenedPieceItem)) continue;
                var fuel = Reserves.of(piece).orElseThrow();
                int units = fuel.stored().units();
                var line = Traits.state(piece);
                boolean down = Traits.down(piece);
                boolean low = Traits.hungry(piece);
                var label = down
                        ? Traits.text("down", Lineage.LAST_CHANCE - line.failures())
                        : line.enabled() && line.current().isPresent()
                                ? Traits.text("action", Traits.text(line.node()), units)
                                : Traits.text("repair", units, piece.getDamageValue());
                bars.add(new StatusBars.Bar(
                        piece, label, down || low, units, fuel.capacity().units()));
            }
            return bars;
        });
    }
}
