package org.jd.infestusfrontier.equipment;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A Living Pick: a vanilla pickaxe of the living tier that carries a biomass reserve, mends from it while carried, and breaks the blocks round the one it mines once grafted Contractile. */
final class LivingPickItem extends PickaxeItem {
    LivingPickItem(Properties properties) {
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

    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        return Fieldwork.use(context);
    }
    /** The vanilla wear, then the Contractile spread. */
    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        boolean mined = super.mineBlock(stack, level, state, pos, miner);
        if (mined) LivingTools.mined(stack, level, pos, state, miner);
        return mined;
    }
}
