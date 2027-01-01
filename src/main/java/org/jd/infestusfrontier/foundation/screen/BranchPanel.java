package org.jd.infestusfrontier.foundation.screen;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** Tabbed tree view with a separate inspection and commitment action. */
public abstract class BranchPanel<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    protected record Row(Component label, int depth, boolean held, boolean locked, List<Component> tooltip) {
        public Row {
            tooltip = List.copyOf(tooltip);
        }
    }

    protected record Details(
            Component name,
            Component effect,
            Component practice,
            Component output,
            List<ItemStack> materials,
            Component production,
            Component cost,
            Component status,
            boolean available) {
        public Details {
            materials = materials.stream().map(ItemStack::copy).toList();
        }
    }

    protected BranchPanel(M menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 310;
        imageHeight = 222;
    }

    protected abstract ItemStack hostItem();

    protected abstract Component balance();

    protected abstract Component tabName(int tab);

    protected abstract Component toggleLabel();

    protected abstract Component confirmLabel();

    protected abstract Component instructions();

    protected abstract Component warning();

    protected abstract List<Row> rows(int tab);

    protected abstract Details inspect(int tab, int row);

    protected abstract void select(int tab, int row);

    protected abstract void confirm(int tab, int row);

    protected abstract void toggle();

    private static final int INK = 0xff170f1b,
            PANEL = 0xff30202d,
            GOLD = 0xffffd291,
            TEXT = 0xffffebd6,
            MUTED = 0xffc59b9f,
            GREEN = 0xff93e8b7;
    protected int page;
    private int index = -1;
    private ItemStack hovered = ItemStack.EMPTY;
    private List<Component> detail = List.of();

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        hovered = ItemStack.EMPTY;
        detail = List.of();
        super.render(g, mx, my, partial);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mx, my);
        else if (!detail.isEmpty()) g.renderComponentTooltip(font, detail, mx, my);
    }

    private void label(GuiGraphics g, Component c, int x, int y, int color, int width) {
        int pixels = font.width(c);
        if (pixels <= width) {
            g.drawString(font, c, x, y, color, false);
            return;
        }
        float scale = Math.max(.75f, width / (float) pixels);
        g.pose().pushPose();
        g.pose().translate(x, y + 1, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(
                font,
                net.minecraft.locale.Language.getInstance()
                        .getVisualOrder(font.substrByWidth(c, (int) Math.ceil(width / scale))),
                0,
                0,
                color,
                false);
        g.pose().popPose();
    }

    private int wrap(GuiGraphics g, Component c, int y, int color, int maxLines) {
        for (FormattedCharSequence l : font.split(c, 141)) {
            if (maxLines-- <= 0) break;
            g.drawString(font, l, 161, y, color, false);
            y += 10;
        }
        return y;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, INK);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {

        var s = hostItem();
        if (s.isEmpty()) return;
        g.renderItem(s, 6, 4);
        label(g, s.getHoverName(), 26, 8, TEXT, 160);
        label(g, balance(), 186, 8, GOLD, 119);
        for (int tab = 0; tab < 4; tab++) {
            int x = 6 + tab * 75;
            g.fill(x, 24, x + 73, 41, tab == page ? 0xff77424a : PANEL);
            if (tab == page) g.fill(x, 40, x + 73, 41, GOLD);
            label(g, tabName(tab), x + 3, 29, tab == page ? GOLD : TEXT, 69);
            if (mx - leftPos >= x && mx - leftPos < x + 73 && my - topPos >= 24 && my - topPos < 41)
                detail = List.of(tabName(tab));
        }
        var entries = rows(page);
        for (int row = 0; row < entries.size(); row++) {
            var item = entries.get(row);
            int y = 46 + row * 20, indent = item.depth() * 9;
            if (mx - leftPos >= 6 && mx - leftPos < 152 && my - topPos >= y && my - topPos < y + 18)
                detail = item.tooltip();
            if (indent > 0) {
                int parent = row - 1;
                while (parent > 0 && entries.get(parent).depth() >= item.depth()) parent--;
                int parentBottom = 46 + parent * 20 + 18;
                g.fill(indent + 1, parentBottom, indent + 2, y + 9, MUTED);
                g.fill(indent + 1, y + 9, indent + 6, y + 10, MUTED);
            }
            g.fill(6 + indent, y, 152, y + 18, index == row ? 0xff75414f : PANEL);
            if (index == row) g.fill(6 + indent, y, 8 + indent, y + 18, GOLD);
            var mark = item.held() ? "✓ " : item.locked() ? "× " : "";
            label(
                    g,
                    Component.literal(mark).append(item.label()),
                    10 + indent,
                    y + 5,
                    item.held() ? GREEN : item.locked() ? MUTED : TEXT,
                    138 - indent);
        }
        g.fill(156, 46, 304, 184, PANEL);
        boolean available = false;
        if (index < 0) {
            int y = wrap(g, instructions(), 53, TEXT, 7);
            wrap(g, warning(), y + 9, GOLD, 4);
        } else {
            var selected = inspect(page, index);
            available = selected.available();
            int y = wrap(g, selected.name(), 51, GOLD, 1);
            y = wrap(g, selected.effect(), y + 3, TEXT, 3);
            y = wrap(g, selected.practice(), y + 2, GREEN, 1);
            y = wrap(g, selected.output(), y + 2, MUTED, 2);
            int x = 161;
            for (var stack : selected.materials()) {
                if (mx - leftPos >= x && mx - leftPos < x + 16 && my - topPos >= y && my - topPos < y + 16)
                    hovered = stack;
                g.renderItem(stack, x, y);
                g.renderItemDecorations(font, stack, x, y);
                x += 24;
            }
            label(g, selected.production(), 234, y + 4, GOLD, 67);
            wrap(g, selected.cost(), y + 20, TEXT, 1);
            wrap(g, selected.status(), 161, GOLD, 2);
        }
        g.fill(6, 191, 152, 214, PANEL);
        label(g, toggleLabel(), 13, 199, GREEN, 130);
        g.fill(156, 191, 304, 214, available ? 0xff92434a : PANEL);
        label(g, confirmLabel(), 164, 199, TEXT, 134);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = (int) mx - leftPos, y = (int) my - topPos;
        if (hostItem().isEmpty() || button != 0 || x < 6 || x > 304) return false;
        if (y >= 24 && y < 41) {
            page = (x - 6) / 75;
            index = -1;
            return true;
        }
        if (x < 152 && y >= 46 && y < 46 + rows(page).size() * 20) {
            index = (y - 46) / 20;
            select(page, index);
            return true;
        }
        if (y >= 191 && y < 214) {
            if (x < 152) toggle();
            else if (x >= 156 && index >= 0 && inspect(page, index).available()) confirm(page, index);
            else return false;
            onClose();
            return true;
        }
        return false;
    }
}
