package org.jd.infestusfrontier.equipment;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jd.infestusfrontier.core.equipment.CombatGear;

final class LivingCrossbowItem extends CrossbowItem {
    LivingCrossbowItem(Properties properties) {
        super(properties);
    }

    // Two-tool grid repair creates a fresh stack and would erase its history.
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
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        LivingTools.mend(stack, level, entity);
    }

    @Override
    protected void shoot(
            ServerLevel level,
            LivingEntity shooter,
            InteractionHand hand,
            ItemStack weapon,
            List<ItemStack> ammo,
            float velocity,
            float inaccuracy,
            boolean critical,
            LivingEntity target) {
        var path = LivingTools.volley(weapon, shooter, ammo, true);
        super.shoot(
                level,
                shooter,
                hand,
                weapon,
                ammo,
                CombatGear.velocity(path, velocity),
                CombatGear.spread(path, inaccuracy),
                critical,
                target);
    }

    @Override
    public AbstractArrow customArrow(AbstractArrow arrow, ItemStack projectile, ItemStack weapon) {
        return LivingTools.arrow(super.customArrow(arrow, projectile, weapon), weapon);
    }
}
