package org.jd.infestusfrontier.equipment;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;

/**
 * A Living Fang: a vanilla sword of the living tier that carries a biomass reserve, mends from it
 * while carried, and grips what it hits once grafted Grasping.
 */
final class LivingFangItem extends SwordItem {
    LivingFangItem(Properties properties) {
        super(LivingTiers.LIVING, properties);
    }

    // Two-tool grid repair creates a fresh stack and would erase its history.
    @Override
    public int getMaxDamage(ItemStack stack) {
        return Traits.capacity(stack, super.getMaxDamage(stack));
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        LivingTools.describe(stack, tooltip);
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(
            ItemStack stack, int amount, T entity, java.util.function.Consumer<net.minecraft.world.item.Item> broken) {
        return Math.min(amount, Math.max(0, stack.getMaxDamage() - 1 - stack.getDamageValue()));
    }

    /** The vanilla wear, then the grip. */
    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.postHurtEnemy(stack, target, attacker);
        LivingTools.practice(stack, attacker);
        if (!Traits.down(stack) && Traits.state(stack).enabled()) {
            Battle.strike(stack, target, attacker);
            LivingTools.grip(stack, target);
        }
    }
}
