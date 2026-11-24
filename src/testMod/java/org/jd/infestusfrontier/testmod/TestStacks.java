package org.jd.infestusfrontier.testmod;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Item stacks for fixtures. */
final class TestStacks {
    private TestStacks() {}

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    static ItemStack withCount(ItemStack stack, int count) {
        stack.setCount(count);
        return stack;
    }
}
