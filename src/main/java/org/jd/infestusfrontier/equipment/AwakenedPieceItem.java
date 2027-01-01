package org.jd.infestusfrontier.equipment;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jd.infestusfrontier.core.equipment.ArmorFrame;
import org.jd.infestusfrontier.core.equipment.ArmorLearning;
import org.jd.infestusfrontier.equipment.api.Reserves;

final class AwakenedPieceItem extends ArmorItem {
    private static final String KEY = "item.infestusfrontier.armor.";
    private final ArmorFrame.Piece piece;

    AwakenedPieceItem(Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties);
        piece = switch (type) {
            case HELMET -> ArmorFrame.Piece.HOOD;
            case CHESTPLATE -> ArmorFrame.Piece.THORAX;
            case LEGGINGS -> ArmorFrame.Piece.LEGWRAPS;
            case BOOTS -> ArmorFrame.Piece.TREADS;
            default -> throw new IllegalArgumentException("Unsupported armor type");
        };
    }

    static ArmorFrame frame(ItemStack stack) {
        return stack.getOrDefault(EquipmentModule.FRAME.get(), ArmorFrame.LIVING);
    }

    static ArmorLearning learning(ItemStack stack) {
        return stack.getOrDefault(EquipmentModule.LEARNING.get(), ArmorLearning.EMPTY);
    }

    static boolean healing(ItemStack stack) {
        return stack.getOrDefault(EquipmentModule.HEALING.get(), false);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return Traits.capacity(stack, type.getDurability(frame(stack).durability));
    }

    @Override
    public boolean canWalkOnPowderedSnow(ItemStack stack, LivingEntity wearer) {
        return Traits.has(stack, org.jd.infestusfrontier.core.equipment.Evolution.SNOW_PADS);
    }
    // The final durability unit holds the collapsed lineage until repaired.
    static boolean collapsed(ItemStack stack) {
        return stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<Item> broken) {
        return Math.min(amount, Math.max(0, stack.getMaxDamage() - 1 - stack.getDamageValue()));
    }

    // Two-piece grid repair creates a fresh item and would erase the branch.
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        if (collapsed(stack)) return ItemAttributeModifiers.EMPTY;
        ArmorFrame frame = frame(stack);
        var slot = EquipmentSlotGroup.bySlot(type.getSlot());
        var id = ResourceLocation.withDefaultNamespace("armor." + type.getName());
        return ItemAttributeModifiers.builder()
                .add(
                        Attributes.ARMOR,
                        new AttributeModifier(
                                id,
                                Math.max(0, frame.protection(piece) - ArmorEffects.penalty(stack)),
                                AttributeModifier.Operation.ADD_VALUE),
                        slot)
                .add(
                        Attributes.ARMOR_TOUGHNESS,
                        new AttributeModifier(id, frame.toughness, AttributeModifier.Operation.ADD_VALUE),
                        slot)
                .build();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Traits.describe(stack, tooltip);
        ArmorFrame frame = frame(stack);
        ArmorLearning learned = learning(stack);
        tooltip.add(Component.translatable(KEY + frame.name().toLowerCase(Locale.ROOT)));
        if (collapsed(stack)) tooltip.add(Component.translatable(KEY + "collapsed"));
        tooltip.add(Component.translatable(
                KEY + "capacity",
                points(learned.total()),
                frame.capacity,
                (healing(stack) ? 1 : 0)
                        + Integer.bitCount(Traits.state(stack).grafts())
                        + Traits.state(stack)
                                .current()
                                .map(n -> n.stage() == 3 ? 4 : n.stage())
                                .orElse(0),
                frame.slots));
        String path = KEY + piece.name().toLowerCase(Locale.ROOT);
        describe(tooltip, path + ".first", learned.first());
        describe(tooltip, path + ".second", learned.second());
        if (healing(stack)) tooltip.add(Component.translatable(KEY + "healing"));
        Reserves.of(stack)
                .ifPresent(reserve -> tooltip.add(Component.translatable(
                        "item.infestusfrontier.awakened.reserve",
                        reserve.stored().units(),
                        reserve.capacity().units())));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    private static String points(int units) {
        return String.format(Locale.ROOT, "%.2f", Math.floor(units * 100.0 / ArmorLearning.POINT) / 100);
    }

    private static void describe(List<Component> tooltip, String key, int units) {
        int rank = ArmorLearning.rank(units);
        tooltip.add(Component.translatable(key, points(units), Component.translatable(KEY + "rank." + rank)));
    }
}
