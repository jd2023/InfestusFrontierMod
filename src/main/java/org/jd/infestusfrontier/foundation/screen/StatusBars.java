package org.jd.infestusfrontier.foundation.screen;

import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** Left-hand HUD bars for worn and held items. */
public final class StatusBars {
    private StatusBars() {}

    public record Bar(ItemStack icon, Component label, boolean danger, int current, int capacity) {}

    public static void register(RegisterGuiLayersEvent e, ResourceLocation id, Function<Player, List<Bar>> rows) {
        e.registerAboveAll(id, (g, time) -> draw(g, rows));
    }

    private static void draw(GuiGraphics g, Function<Player, List<Bar>> rows) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null
                || client.options.hideGui
                || player.isCreative()
                || player.isSpectator()
                || client.screen != null) return;
        int y = 6;
        for (var bar : rows.apply(player)) {
            var label = bar.label();
            int width = Math.max(48, client.font.width(label));
            g.fill(4, y, 27 + width, y + 18, 0x98201424);
            g.renderItem(bar.icon(), 5, y + 1);
            g.drawString(client.font, label, 24, y + 3, bar.danger() ? 0xffff7862 : 0xffffebce, true);
            g.fill(24, y + 14, 24 + width, y + 16, 0xff573446);
            g.fill(
                    24,
                    y + 14,
                    24 + Math.round(width * bar.current() / (float) Math.max(1, bar.capacity())),
                    y + 16,
                    0xff72d1ab);
            y += 19;
        }
    }
}
