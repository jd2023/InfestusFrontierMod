package org.jd.infestusfrontier.freight;

import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jd.infestusfrontier.core.foundation.Refusal;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.foundation.Refusals;

/**
 * A reusable tool that configures a route. Used on a Rift Wellspring core in the Nether it remembers that core; used
 * on a Rift Gullet core in the Overworld it makes that Wellspring the Gullet's destination. Every other use names why
 * nothing changed. It is never used up. It sits in the organ readers tag, so a core lets it act instead of opening.
 */
public final class RiftTetherItem extends Item {
    RiftTetherItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (level.isClientSide || player == null) return InteractionResult.SUCCESS;
        Optional<Refusal> refused = use(level, context.getClickedPos(), context.getItemInHand(), player);
        refused.ifPresent(why -> Refusals.show(player, why));
        return refused.isPresent() ? InteractionResult.FAIL : InteractionResult.CONSUME;
    }

    private static Optional<Refusal> use(Level level, BlockPos pos, ItemStack tether, Player player) {
        BlockPos core = FreightModule.coreOf(level, pos).orElse(pos);
        if (level.getBlockEntity(core) instanceof WellspringBlockEntity) {
            if (!level.dimension().equals(Level.NETHER)) return Optional.of(Freight.WRONG_DIMENSION);
            tether.set(FreightModule.TUNED.get(), GlobalPos.of(level.dimension(), core.immutable()));
            player.displayClientMessage(
                    Component.translatable("infestusfrontier.rift_tether.tuned", core.getX(), core.getY(), core.getZ()),
                    true);
            return Optional.empty();
        }
        if (level.getBlockEntity(core) instanceof GulletBlockEntity gullet) {
            GlobalPos tuned = tether.get(FreightModule.TUNED.get());
            if (tuned == null) return Optional.of(Freight.UNTUNED);
            if (!level.dimension().equals(Level.OVERWORLD) || !tuned.dimension().equals(Level.NETHER))
                return Optional.of(Freight.WRONG_DIMENSION);
            Optional<Refusal> refused = gullet.retarget(tuned);
            if (refused.isEmpty())
                player.displayClientMessage(
                        Component.translatable(
                                "infestusfrontier.rift_tether.linked",
                                tuned.pos().getX(),
                                tuned.pos().getY(),
                                tuned.pos().getZ()),
                        true);
            return refused;
        }
        return Optional.of(Freight.NOT_A_RIFT);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        GlobalPos tuned = stack.get(FreightModule.TUNED.get());
        tooltip.add((tuned == null
                        ? Component.translatable("item.infestusfrontier.rift_tether.untuned")
                        : Component.translatable(
                                "item.infestusfrontier.rift_tether.tuned_to",
                                tuned.pos().getX(),
                                tuned.pos().getY(),
                                tuned.pos().getZ()))
                .withStyle(ChatFormatting.GRAY));
    }
}
