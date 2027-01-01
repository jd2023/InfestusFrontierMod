package org.jd.infestusfrontier.equipment;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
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
                Battle.volley(weapon, shooter, ammo),
                Battle.velocity(weapon, shooter, CombatGear.velocity(path, velocity), critical),
                Battle.spread(weapon, CombatGear.spread(path, inaccuracy)),
                critical,
                target);
    }

    @Override
    protected net.minecraft.world.entity.projectile.Projectile createProjectile(
            Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean crit) {
        return super.createProjectile(
                level, shooter, Battle.projectileWeapon(level, shooter, weapon, ammo), ammo, crit);
    }

    @Override
    protected void shootProjectile(
            LivingEntity shooter,
            net.minecraft.world.entity.projectile.Projectile projectile,
            int index,
            float velocity,
            float inaccuracy,
            float angle,
            LivingEntity target) {
        super.shootProjectile(
                shooter, projectile, index, velocity, inaccuracy, Battle.angle(projectile, index, angle), target);
    }

    @Override
    public AbstractArrow customArrow(AbstractArrow arrow, ItemStack projectile, ItemStack weapon) {
        return LivingTools.arrow(super.customArrow(arrow, projectile, weapon), weapon);
    }
}
