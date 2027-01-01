package org.jd.infestusfrontier.equipment;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A Living Hatchet: a vanilla axe of the living tier that carries a biomass reserve, mends from it while carried, and breaks the blocks round the one it mines once grafted Contractile. */
final class LivingHatchetItem extends AxeItem {
    LivingHatchetItem(Properties properties) {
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
    public float getDestroySpeed(ItemStack stack, BlockState b) {
        return b.is(net.minecraft.tags.BlockTags.LEAVES)
                        && Traits.has(stack, org.jd.infestusfrontier.core.equipment.Evolution.FORESTER)
                ? 4
                : super.getDestroySpeed(stack, b);
    }
    /** The vanilla wear, then the Contractile spread. */
    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        boolean mined = super.mineBlock(stack, level, state, pos, miner);
        if (mined) LivingTools.mined(stack, level, pos, state, miner);
        return mined;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return LivingTools.transform(context, super::useOn);
    }
}
