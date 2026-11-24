package org.jd.infestusfrontier.testmod;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Crafting grids answered by the server's recipe manager, as a crafting table answers them. */
final class TestCrafting {
    private TestCrafting() {}

    /** The result of the crafting recipe that {@code inputs} match, assembled as a crafting table would. */
    static ItemStack craft(GameTestHelper h, List<ItemStack> inputs, Item result) {
        CraftingInput input = CraftingInput.of(inputs.size(), 1, inputs);
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel());
        h.assertTrue(recipe.isPresent(), "recipe present for " + result);
        ItemStack out = recipe.get().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(out.is(result), "result is " + result);
        return out;
    }

    /** The crafting grid's answer to {@code inputs} laid out in a row: {@code expected}, or no recipe when empty. */
    static void craft(GameTestHelper h, List<ItemStack> inputs, Optional<ItemStack> expected) {
        List<ItemStack> grid = new ArrayList<>(inputs);
        while (grid.size() < 9) grid.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(3, 3, grid);
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel());
        if (expected.isEmpty()) {
            h.assertTrue(recipe.isEmpty(), "no craft for " + inputs);
            return;
        }
        h.assertTrue(recipe.isPresent(), "a craft for " + inputs);
        ItemStack made = recipe.get().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(
                made.is(expected.get().getItem())
                        && made.getCount() == expected.get().getCount(),
                inputs + " make " + made + ", not " + expected.get());
    }

    /** The crafting result of {@code width} by {@code height} cells, empty when no recipe matches. */
    static ItemStack craft(GameTestHelper h, int width, int height, List<ItemStack> cells) {
        CraftingInput input = CraftingInput.of(width, height, cells);
        return h.getLevel()
                .getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, h.getLevel())
                .map(holder -> holder.value().assemble(input, h.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
    }
}
