package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.core.equipment.Evolution.*;
import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.core.equipment.Lineage.Graft;

final class EquipmentEvents {
    private EquipmentEvents() {}

    static final int LIMIT = 16;

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EquipmentEvents::attributes);
        bus.addListener((AttackEntityEvent e) -> {
            if (down(e.getEntity().getMainHandItem())) e.setCanceled(true);
        });
        bus.addListener((BlockEvent.BreakEvent e) -> {
            if (down(e.getPlayer().getMainHandItem())) e.setCanceled(true);
        });
        bus.addListener((LivingEntityUseItemEvent.Start e) -> {
            if (down(e.getItem())) e.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (down(e.getItemStack())) e.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (down(e.getItemStack()) && !e.getEntity().isShiftKeyDown())
                e.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
        });
        bus.addListener(Fieldwork::speed);
        bus.addListener(Fieldwork::drops);
    }

    static boolean admit(ServerPlayer p) {
        var level = p.serverLevel();
        long tick = level.getServer().getTickCount();
        return level.getData(EquipmentModule.LOCAL).take(tick)
                && level.getServer().overworld().getData(EquipmentModule.GLOBAL).take(tick);
    }

    static boolean safe(ServerPlayer p, BlockPos pos) {
        var l = p.serverLevel();
        return !l.isOutsideBuildHeight(pos)
                && l.hasChunkAt(pos.offset(-1, 0, -1))
                && l.hasChunkAt(pos.offset(1, 0, -1))
                && l.hasChunkAt(pos.offset(-1, 0, 1))
                && l.hasChunkAt(pos.offset(1, 0, 1))
                && l.getWorldBorder().isWithinBounds(pos)
                && l.mayInteract(p, pos);
    }

    static <T extends Entity> List<T> nearby(ServerPlayer p, Class<T> type, AABB box, Predicate<T> accept) {
        if (!admit(p)) return List.of();
        List<T> list = new ArrayList<>();
        p.serverLevel()
                .getEntities(
                        EntityTypeTest.forClass(type), box, e -> e != p && e.isAlive() && accept.test(e), list, LIMIT);
        return list;
    }

    static void attributes(ItemAttributeModifierEvent e) {
        var s = e.getItemStack();
        if (!living(s)) return;
        if (down(s)) {
            e.clearModifiers();
            return;
        }
        var slot = s.getItem() instanceof ArmorItem a
                ? EquipmentSlotGroup.bySlot(a.getEquipmentSlot())
                : s.is(EquipmentModule.LIVING_SHIELD.get()) ? EquipmentSlotGroup.HAND : EquipmentSlotGroup.MAINHAND;
        var id = ResourceLocation.fromNamespaceAndPath(
                InfestusFrontier.MOD_ID, "specialty_" + host(s).name().toLowerCase(Locale.ROOT));
        double weight = state(s).has(Graft.REINFORCEMENT) ? -.05 : 0;
        if (has(s, CARAPACE) || has(s, CLIMBER) || has(s, SURFACE_ADAPTER)) weight -= .10;
        if (has(s, WORKER) || has(s, STALKER)) weight -= .12;
        if (weight != 0)
            e.addModifier(
                    Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(id, weight, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                    slot);
        if (has(s, REMOTE_EXTRACTOR))
            e.addModifier(
                    Attributes.BLOCK_INTERACTION_RANGE,
                    new AttributeModifier(id, has(s, TENDRIL_PICK) ? 4 : 2, AttributeModifier.Operation.ADD_VALUE),
                    slot);
        if (has(s, CLEAVER))
            e.addModifier(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(id, -.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                    slot);
        if (has(s, CLIMBER))
            e.addModifier(
                    Attributes.STEP_HEIGHT,
                    new AttributeModifier(
                            id,
                            has(s, MOUNTAIN_GRIP) ? 1.4 : has(s, TERRAIN_GRIP) ? .9 : .5,
                            AttributeModifier.Operation.ADD_VALUE),
                    slot);
        if (has(s, WORKER) || has(s, ADHESIVE_GRIP))
            e.addModifier(
                    Attributes.KNOCKBACK_RESISTANCE,
                    new AttributeModifier(
                            id, has(s, ANCHORED_TENDONS) ? .75 : .3, AttributeModifier.Operation.ADD_VALUE),
                    slot);
        if (has(s, MARSH_PADS))
            e.addModifier(
                    Attributes.MOVEMENT_EFFICIENCY,
                    new AttributeModifier(id, 1, AttributeModifier.Operation.ADD_VALUE),
                    slot);
    }
}
