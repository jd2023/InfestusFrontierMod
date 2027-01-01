package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jd.infestusfrontier.core.equipment.Evolution;
import org.jd.infestusfrontier.core.equipment.Lineage.Graft;
import org.jd.infestusfrontier.foundation.screen.BranchPanel;
import org.jd.infestusfrontier.genetics.api.GeneticConstructRecipe;

/** Three complete subtrees and a separate graft page. Selecting never consumes resources. */
final class EvolutionScreen extends BranchPanel<EvolutionMenu> {
    private List<Component> preview(int i) {
        var lines = new ArrayList<Component>();
        lines.add(name(i));
        if (i < EvolutionMenu.NODES) {
            var node = tree.get(i);
            for (var n : tree) if (node.includes(n)) lines.add(text(n.id + ".effect"));
            var blocked = tree.stream()
                    .filter(n -> n != node && n.parent.equals(node.parent))
                    .map(n -> text(n.id).getString())
                    .toList();
            lines.add(text("excludes", String.join(", ", blocked)));
        } else lines.add(text(graft(i) + ".effect"));
        return lines;
    }

    private final List<Evolution> tree;
    private final List<GeneticConstructRecipe> recipes;

    EvolutionScreen(EvolutionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        tree = living(menu.piece()) ? host(menu.piece()).tree() : List.of();
        page = state(menu.piece()).current().map(n -> tree.indexOf(n) / 7).orElse(0);
        recipes = GeneticConstructRecipe.all(inventory.player.level()).stream()
                .map(h -> h.value())
                .toList();
    }

    private static String graft(int i) {
        return Graft.values()[i - EvolutionMenu.NODES].name().toLowerCase(Locale.ROOT);
    }

    private Component name(int i) {
        return text(i < 21 ? tree.get(i).id : graft(i));
    }

    @Override
    protected ItemStack hostItem() {
        var s = menu.piece();
        return living(s) && !tree.isEmpty() && host(s) == tree.getFirst().host ? s : ItemStack.EMPTY;
    }

    @Override
    protected Component balance() {
        return text("fuel", menu.stored(), free(menu.piece()));
    }

    @Override
    protected Component tabName(int tab) {
        if (tab == 3) return text("grafts");
        var role = tree.get(tab * 7);
        return Component.translatableWithFallback(
                KEY + role.id + ".tab", text(role.id).getString());
    }

    @Override
    protected Component toggleLabel() {
        return text(state(menu.piece()).enabled() ? "disable" : "enable");
    }

    @Override
    protected Component confirmLabel() {
        return text("confirm");
    }

    @Override
    protected Component instructions() {
        return text("choose");
    }

    @Override
    protected Component warning() {
        return text("permanent");
    }

    @Override
    protected List<Row> rows(int tab) {
        var line = state(menu.piece());
        var entries = new ArrayList<Row>();
        for (int row = 0; row < (tab == 3 ? 6 : 7); row++) {
            int i = tab * 7 + row;
            boolean held = i < 21
                    ? line.current().filter(n -> n.includes(tree.get(i))).isPresent()
                    : line.has(Graft.values()[row]);
            boolean locked = i < 21
                    ? line.current()
                            .filter(n -> !tree.get(i).includes(n) && !held)
                            .isPresent()
                    : !held && EvolutionMenu.reason(menu.piece(), i).isPresent();
            entries.add(new Row(name(i), i >= 21 ? 0 : tree.get(i).stage() - 1, held, locked, preview(i)));
        }
        return entries;
    }

    @Override
    protected Details inspect(int tab, int row) {
        var s = menu.piece();
        int index = tab * 7 + row;
        boolean node = index < 21;
        Component practice = Component.empty();
        if (node) {
            var n = tree.get(index);
            int unit = n.host.armor() ? org.jd.infestusfrontier.core.equipment.ArmorLearning.POINT : 1;
            practice = text("work", n.parent.equals(state(s).current()) ? work(s) / unit : 0, n.required() / unit);
        }
        var construct = EquipmentModule.CONSTRUCTS
                .get(EvolutionMenu.construct(tree, index))
                .get();
        var materials = new ArrayList<ItemStack>();
        Component bank = Component.empty();
        for (var r : recipes)
            if (r.result().is(construct)) {
                for (var m : r.materials())
                    if (m.ingredient().getItems().length > 0)
                        materials.add(m.ingredient().getItems()[0].copyWithCount(m.count()));
                bank = text("bank", r.biomass().units());
                break;
            }
        var reason = EvolutionMenu.reason(s, index);
        return new Details(
                name(index),
                text((node ? tree.get(index).id : graft(index)) + ".effect"),
                practice,
                construct.getDescription(),
                materials,
                bank,
                text("costs", EvolutionMenu.binders(tree, index), EvolutionMenu.price(tree, index)),
                text(reason.orElse(node ? "permanent" : "fixed")),
                reason.isEmpty());
    }

    @Override
    protected void select(int tab, int row) {
        send(tab * 7 + row);
    }

    @Override
    protected void confirm(int tab, int row) {
        send(EvolutionMenu.CONFIRM + tab * 7 + row);
    }

    @Override
    protected void toggle() {
        send(EvolutionMenu.TOGGLE);
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }
}
