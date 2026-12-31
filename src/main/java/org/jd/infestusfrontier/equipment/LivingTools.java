package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.equipment.api.Reserves.spend;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jd.infestusfrontier.core.equipment.CombatGear;
import org.jd.infestusfrontier.core.equipment.LivingTool;
import org.jd.infestusfrontier.core.equipment.ToolGrowth;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.equipment.api.Reserves;

/**
 * What every living tool does besides its vanilla work: it shows its reserve and its branch, mends itself from the
 * reserve once a second while a player carries it, and, grafted Contractile, breaks the blocks around the one it
 * mines through the player's own block breaking, each paid from the reserve; a fang grafted Grasping grips what it
 * hits.
 */
final class LivingTools {
    /** A carried tool mends on the ticks that are a multiple of this. */
    static final int MEND_TICKS = 20;

    private LivingTools() {}

    static ToolGrowth growth(ItemStack stack) {
        return stack.getOrDefault(EquipmentModule.TOOL_GROWTH.get(), ToolGrowth.NEW);
    }

    static void practice(ItemStack stack, LivingEntity user) {
        if (stack.isEmpty()
                || !(user instanceof Player player)
                || !EquipmentModule.survival(player)
                || player.getData(EquipmentModule.SPREADING)) return;
        ToolGrowth current = growth(stack);
        if (current.work() < ToolGrowth.REQUIRED) stack.set(EquipmentModule.TOOL_GROWTH.get(), current.practice());
    }

    /** One practice point per full draw or discharged volley, regardless of Multishot. Rockets retain vanilla flight. */
    static ToolGrowth.Path volley(ItemStack weapon, LivingEntity shooter, List<ItemStack> ammo, boolean fullDraw) {
        if (fullDraw && ammo.stream().anyMatch(stack -> !stack.isEmpty())) practice(weapon, shooter);
        if (ammo.stream().anyMatch(stack -> stack.is(Items.FIREWORK_ROCKET))) return ToolGrowth.Path.LIVING;
        return growth(weapon).path();
    }

    static AbstractArrow arrow(AbstractArrow arrow, ItemStack weapon) {
        arrow.setBaseDamage(CombatGear.damage(growth(weapon).path(), arrow.getBaseDamage()));
        return arrow;
    }

    static InteractionResult transform(UseOnContext context, Function<UseOnContext, InteractionResult> action) {
        if (context.getLevel().isClientSide) return action.apply(context);
        BlockState before = context.getLevel().getBlockState(context.getClickedPos());
        InteractionResult result = action.apply(context);
        if (result.consumesAction() && context.getLevel().getBlockState(context.getClickedPos()) != before)
            practice(context.getItemInHand(), context.getPlayer());
        return result;
    }

    static void describe(ItemStack stack, List<Component> tooltip) {
        ToolGrowth progress = growth(stack);
        String key = "item.infestusfrontier.living_tool.";
        if (progress.path() == ToolGrowth.Path.LIVING) {
            tooltip.add(Component.translatable(key + "work", progress.work(), ToolGrowth.REQUIRED));
            if (progress.work() == ToolGrowth.REQUIRED) tooltip.add(Component.translatable(key + "ready"));
        } else {
            String path = progress.path() == ToolGrowth.Path.IRON ? "iron" : "auric";
            if (stack.is(EquipmentModule.LIVING_FANG.get())) path += "_fang";
            else if (stack.is(EquipmentModule.LIVING_SHIELD.get())) path += "_shield";
            else if (stack.is(EquipmentModule.LIVING_BOW.get()) || stack.is(EquipmentModule.LIVING_CROSSBOW.get()))
                path += "_ranged";
            tooltip.add(Component.translatable(key + path));
        }
        Reserves.of(stack)
                .ifPresent(reserve -> tooltip.add(Component.translatable(
                        "item.infestusfrontier.awakened.reserve",
                        reserve.stored().units(),
                        reserve.capacity().units())));
        ToolMutation mutation = stack.get(EquipmentModule.TOOL_MUTATION.get());
        if (mutation != null) tooltip.add(Component.translatable(mutation.translationKey()));
    }

    /** Once a second, a worn tool in a player's inventory mends up to {@link LivingTool#MEND_PER_SECOND} points. */
    static void mend(ItemStack stack, Level level, Entity carrier) {
        if (level.isClientSide
                || !(carrier instanceof Player)
                || level.getGameTime() % MEND_TICKS != 0
                || !stack.isDamaged()) return;
        Optional<BiomassTank> reserve = Reserves.of(stack);
        if (reserve.isEmpty()) return;
        int points =
                LivingTool.mend(stack.getDamageValue(), reserve.get().stored().units());
        if (points == 0 || !spend(stack, Biomass.of(points))) return;
        stack.setDamageValue(stack.getDamageValue() - points);
    }

    /**
     * A Contractile tool, having mined {@code pos}, breaks the blocks of the 3x3 face round it that it is the tool
     * for, as its player would break them one by one (drops, wear, events and protections included), while its
     * reserve pays {@link LivingTool#SPREAD_COST} BU for each. Nothing spreads from those breaks.
     */
    static void mined(ItemStack stack, Level level, BlockPos pos, BlockState mined, LivingEntity miner) {
        if (level.isClientSide
                || stack.isEmpty()
                || !stack.isCorrectToolForDrops(mined)
                || stack.getDestroySpeed(mined) <= 1.0F
                || !(miner instanceof ServerPlayer player)
                || player.getData(EquipmentModule.SPREADING)) return;
        if (mined.getDestroySpeed(level, pos) > 0) practice(stack, player);
        if (stack.get(EquipmentModule.TOOL_MUTATION.get()) != ToolMutation.CONTRACTILE) return;
        Optional<BiomassTank> reserve = Reserves.of(stack);
        if (reserve.isEmpty()) return;
        int left = LivingTool.spreads(reserve.get().stored().units());
        if (left == 0) return;
        player.setData(EquipmentModule.SPREADING, true);
        try {
            for (BlockPos next : around(pos, facing(player, pos))) {
                if (left == 0 || stack.isEmpty() || player.getMainHandItem() != stack) return;
                if (!level.isLoaded(next)) continue;
                BlockState state = level.getBlockState(next);
                if (state.isAir()
                        || state.getDestroySpeed(level, next) < 0
                        || !stack.isCorrectToolForDrops(state)
                        || stack.getDestroySpeed(state) <= 1.0F) continue;
                if (!player.gameMode.destroyBlock(next)) continue;
                if (!spend(stack, Biomass.of(LivingTool.SPREAD_COST))) return;
                left--;
            }
        } finally {
            player.removeData(EquipmentModule.SPREADING);
        }
    }

    /**
     * A Grasping fang that has hurt {@code target} grips it: Slowness {@link LivingTool#GRIP_LEVEL} for
     * {@link LivingTool#GRIP_TICKS} ticks, {@link LivingTool#GRIP_COST} BU from the reserve; a dry fang only cuts. A
     * target the hit killed, or one whose Slowness is already at least as strong and as long, costs nothing.
     */
    static void grip(ItemStack stack, LivingEntity target) {
        if (target.level().isClientSide || stack.get(EquipmentModule.TOOL_MUTATION.get()) != ToolMutation.GRASPING)
            return;
        if (target.isDeadOrDying()) return;
        MobEffectInstance held = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (held != null
                && !LivingTool.improvesOn(
                        held.getAmplifier(), held.isInfiniteDuration() ? Integer.MAX_VALUE : held.getDuration()))
            return;
        Optional<BiomassTank> reserve = Reserves.of(stack);
        if (reserve.isEmpty() || !LivingTool.grips(reserve.get().stored().units())) return;
        if (!spend(stack, Biomass.of(LivingTool.GRIP_COST))) return;
        target.addEffect(
                new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LivingTool.GRIP_TICKS, LivingTool.GRIP_LEVEL));
    }

    /** The face of {@code pos} the player struck: what they look at, or the side facing them when the look misses. */
    private static Direction facing(ServerPlayer player, BlockPos pos) {
        HitResult hit = player.pick(player.blockInteractionRange() + 1, 0, false);
        if (hit instanceof BlockHitResult block && block.getBlockPos().equals(pos)) return block.getDirection();
        return Direction.getNearest(player.getViewVector(1)).getOpposite();
    }

    /** The eight positions round {@code pos} in the plane of {@code face}. */
    private static List<BlockPos> around(BlockPos pos, Direction face) {
        List<BlockPos> out = new ArrayList<>(LivingTool.SPREAD);
        for (int a = -1; a <= 1; a++)
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) continue;
                out.add(
                        switch (face.getAxis()) {
                            case Y -> pos.offset(a, 0, b);
                            case X -> pos.offset(0, a, b);
                            case Z -> pos.offset(a, b, 0);
                        });
            }
        return out;
    }
}
