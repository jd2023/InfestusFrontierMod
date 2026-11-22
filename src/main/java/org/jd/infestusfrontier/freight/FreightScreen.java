package org.jd.infestusfrontier.freight;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.foundation.screen.OrganScreen;
import org.jd.infestusfrontier.foundation.screen.Tally;
import org.jd.infestusfrontier.ui.PartRow;
import org.jd.infestusfrontier.ui.Sheet;

/** A Rift core's state in lines of ink; every stop line explains itself in its tooltip. */
final class FreightScreen extends OrganScreen<FreightMenu> {
    private static final String KEY = "gui.infestusfrontier.freight.";

    FreightScreen(FreightMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FreightMenu.STRIPS);
    }

    @Override
    protected boolean showsBiomass() {
        return menu.sender();
    }

    private void line(
            int y, java.util.function.Supplier<Component> text, java.util.function.Supplier<Component> story) {
        int right = menu.sender() ? Sheet.PARTS_END : Sheet.RIGHT_EDGE;
        add(new Tally(Sheet.LEFT_X, y, right - Sheet.LEFT_X, text, story));
    }

    @Override
    protected void addParts(PartRow row) {
        line(
                Sheet.LABEL_Y,
                () -> Component.translatable(KEY + "water", menu.water(), Freight.WATER_CAPACITY),
                () -> Component.translatable(KEY + (menu.sender() ? "water.sender" : "water.receiver")));
        line(
                Sheet.LABEL_Y + 12,
                () -> menu.cisterns() == 0
                        ? Component.translatable(KEY + "body.incomplete")
                        : Component.translatable(KEY + "body", menu.cisterns(), Freight.batchSize(menu.cisterns())),
                () -> Component.translatable(KEY + "body.story", Freight.MAX_CISTERNS));
        if (menu.sender()) {
            line(
                    Sheet.ROW2_Y + 12,
                    () -> menu.batch()
                            .map(batch -> Component.translatable(
                                    KEY + "batch", batch.amount(), batch.ticks() / 20, Freight.TRAVEL_TICKS / 20))
                            .orElseGet(() -> Component.translatable(KEY + "batch.none")),
                    () -> Component.translatable(
                            KEY + "batch.story", Freight.BIOMASS_PER_CISTERN.units(), Freight.BATCH_PER_CISTERN));
            line(
                    Sheet.ROW2_Y + 24,
                    () -> menu.destination()
                            .map(pos -> Component.translatable(KEY + "destination", pos.getX(), pos.getY(), pos.getZ()))
                            .orElseGet(() -> Component.translatable(KEY + "destination.none")),
                    () -> Component.translatable(KEY + "destination.story"));
        }
        line(
                Sheet.ROW2_Y + (menu.sender() ? 42 : 0),
                () -> Component.translatable(KEY + "stop." + stop()),
                () -> Component.translatable(KEY + "stop." + stop() + ".story"));
    }

    /** The stop's key; a Wellspring's working state reads as ready rather than sending. */
    private String stop() {
        return menu.sender() || menu.stop() != Freight.TRAVELLING ? menu.stop().key() : "freight.ready";
    }
}
