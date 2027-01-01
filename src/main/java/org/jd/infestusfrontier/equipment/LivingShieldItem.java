package org.jd.infestusfrontier.equipment;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import org.jd.infestusfrontier.core.equipment.CombatGear;
import org.jd.infestusfrontier.core.equipment.ToolGrowth;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.equipment.api.Reserves;

final class LivingShieldItem extends ShieldItem {
    LivingShieldItem(Properties properties) {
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
    public boolean isValidRepairItem(ItemStack shield, ItemStack material) {
        return false;
    }

    static void blocked(LivingShieldBlockEvent event) {
        if (!event.getOriginalBlock()
                || !event.getBlocked()
                || event.getBlockedDamage() <= 0
                || !(event.getEntity() instanceof Player player)
                || !EquipmentModule.survival(player)) return;
        var shield = player.getUseItem();
        if (!shield.is(EquipmentModule.LIVING_SHIELD.get())) return;
        if (Traits.down(shield)) {
            event.setBlocked(false);
            return;
        }
        LivingTools.practice(shield, player);
        Battle.block((net.minecraft.server.level.ServerPlayer) player, shield, event);
        if (LivingTools.growth(shield).path() != ToolGrowth.Path.AURIC || player.hasEffect(MobEffects.MOVEMENT_SPEED))
            return;
        var cost = Biomass.of(CombatGear.STEP_COST);
        if (!Reserves.spend(shield, cost)) return;
        if (!player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, CombatGear.STEP_TICKS)))
            Reserves.fill(shield, cost);
    }
}
