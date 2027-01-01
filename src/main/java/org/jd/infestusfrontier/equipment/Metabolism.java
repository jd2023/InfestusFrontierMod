package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.core.equipment.Evolution.*;
import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.core.equipment.Lineage;
import org.jd.infestusfrontier.core.equipment.Lineage.Graft;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.storage.api.BiomassFluids;

/** Only equipped, damaged individuals participate. Blood never enters a tank. */
final class Metabolism {
    static final ResourceKey<DamageType> FEED = ResourceKey.create(
            Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "feeding"));
    static final List<EquipmentSlot> SLOTS = List.of(
            EquipmentSlot.MAINHAND,
            EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET);
    static final int PERIOD = 20, BITE = 4;
    private int ticks, cursor;
    int sprint;
    private int lastArrowTarget = -1, lastArrowTick;

    void arrowHit(ServerPlayer player, net.minecraft.world.entity.LivingEntity target) {
        lastArrowTarget = target.getId();
        lastArrowTick = player.tickCount;
    }

    boolean consecutive(ServerPlayer player, net.minecraft.world.entity.LivingEntity target) {
        return lastArrowTarget == target.getId() && player.tickCount - lastArrowTick < 60;
    }

    private record Need(EquipmentSlot slot, ItemStack piece, int points, int price) {}

    void tick(ServerPlayer p) {
        ArmorEffects.move(p, this);
        if (++ticks < PERIOD) return;
        ticks = 0;
        var hungry = new ArrayList<Need>();
        boolean complete = true;
        var chest = p.getItemBySlot(EquipmentSlot.CHEST);
        for (var slot : SLOTS)
            if (slot.isArmor()) {
                var s = p.getItemBySlot(slot);
                if (!(s.getItem() instanceof AwakenedPieceItem) || down(s)) complete = false;
            }
        for (int i = 0; i < SLOTS.size(); i++) {
            var slot = SLOTS.get((cursor + i) % SLOTS.size());
            var s = p.getItemBySlot(slot);
            if (!living(s) || slot.isArmor() != (s.getItem() instanceof AwakenedPieceItem)) continue;
            if (state(s).charge() > 0) save(s, state(s).charged(Math.max(0, state(s).charge() - PERIOD)));
            if (!s.isDamaged()) {
                clear(s);
                continue;
            }
            boolean membrane = AwakenedPieceItem.healing(s) || state(s).has(Graft.MEMBRANE);
            int price = slot.isArmor() ? 2 : 1;
            int count = Math.min(
                    s.getDamageValue(), (slot.isArmor() ? 1 : 4) + (membrane ? 1 : 0) + (has(s, REGENERATOR) ? 1 : 0));
            if (state(s).enabled() && state(s).has(Graft.TENDRIL)) {
                int shortage =
                        price * count - Reserves.of(s).orElseThrow().stored().units();
                if (shortage > 0) intake(p, s, shortage);
            }
            int wanted = count;
            while (wanted > 0 && fund(p, s, price, slot.isArmor() && complete, chest)) wanted--;
            repair(s, count - wanted);
            if (wanted > 0) hungry.add(new Need(slot, s, wanted, price));
        }
        if (!hungry.isEmpty()) bite(p, hungry);
        if (p.isAlive()) ArmorEffects.pulse(p, !hungry.isEmpty());
    }

    private static void intake(ServerPlayer p, ItemStack s, int room) {
        if (room == 0) return;
        int remaining = s.getOrDefault(EquipmentModule.MEAL.get(), 0);
        if (remaining > 0) {
            digest(s, remaining, room);
            room -= Math.min(remaining, room);
            if (room == 0) return;
        }
        var inventory = p.getInventory().items;
        for (int i = 0; i < inventory.size(); i++) {
            var source = inventory.get(i);
            if (source.isEmpty() || source.getCount() != 1 || living(source)) continue;
            if (source.is(org.jd.infestusfrontier.storage.StorageModule.BIOMASS_BUCKET.get())) {
                inventory.set(i, new ItemStack(Items.BUCKET));
                digest(s, Biomass.BUCKET.units(), room);
                return;
            }
            var handler = source.copy().getCapability(Capabilities.FluidHandler.ITEM);
            if (handler == null) continue;
            var amount = handler.drain(BiomassFluids.of(Biomass.of(room)), FluidAction.EXECUTE);
            if (amount.isEmpty() || !BiomassFluids.isBiomass(amount) || amount.getAmount() > room) continue;
            inventory.set(i, handler.getContainer());
            Reserves.fill(s, Biomass.of(amount.getAmount()));
            room -= amount.getAmount();
            if (room == 0) return;
        }
    }

    private static void digest(ItemStack s, int remaining, int shortage) {
        int filled = Reserves.fill(s, Biomass.of(Math.min(shortage, remaining))).units();
        s.set(EquipmentModule.MEAL.get(), remaining - filled);
    }

    private static boolean fund(ServerPlayer p, ItemStack s, int price, boolean pool, ItemStack chest) {
        if (Reserves.spend(s, Biomass.of(price))) return true;
        int local = Reserves.of(s).orElseThrow().stored().units();
        if (s != chest
                && (has(chest, DISTRIBUTION_CORE) || has(chest, TISSUE_PUMP))
                && Reserves.spend(chest, Biomass.of(price - local))) {
            Reserves.spend(s, Biomass.of(local));
            return true;
        }
        if (!pool) return false;
        var donors = new ArrayList<ItemStack>();
        for (var slot : SLOTS)
            if (slot.isArmor()) {
                var other = p.getItemBySlot(slot);
                if (Reserves.of(other).orElseThrow().stored().units() >= price)
                    return Reserves.spend(other, Biomass.of(price));
                if (!Reserves.of(other).orElseThrow().stored().isZero()) donors.add(other);
            }
        if (donors.size() < price) return false;
        for (int i = 0; i < price; i++) Reserves.spend(donors.get(i), Biomass.of(1));
        return true;
    }

    private void bite(ServerPlayer p, List<Need> hungry) {
        var first = hungry.getFirst();
        cursor = (SLOTS.indexOf(first.slot()) + 1) % SLOTS.size();
        float before = p.getHealth();
        p.hurt(
                new DamageSource(p.registryAccess()
                        .registryOrThrow(Registries.DAMAGE_TYPE)
                        .getHolderOrThrow(FEED)),
                1f);
        if (before > p.getHealth())
            p.serverLevel()
                    .sendParticles(
                            net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR,
                            p.getX(),
                            p.getY() + 1.2,
                            p.getZ(),
                            3,
                            .2,
                            .15,
                            .2,
                            .05);
        if (!p.isAlive()) return;
        int budget = Math.clamp((int) ((before - p.getHealth()) * BITE), 0, BITE);
        if (budget < first.price()) {
            if (p.getItemBySlot(first.slot()) == first.piece() && down(first.piece())) {
                var line = state(first.piece());
                int failures = line.failures() + 1;
                if (failures == Lineage.LAST_CHANCE) {
                    p.setItemSlot(first.slot(), ItemStack.EMPTY);
                    p.getInventory().placeItemBackInInventory(new ItemStack(EcologyModule.DEAD_TISSUE.get()));
                    p.displayClientMessage(text("dead"), true);
                    return;
                }
                save(first.piece(), line.failed(failures));
                p.displayClientMessage(text("down", Lineage.LAST_CHANCE - failures), true);
                return;
            }
        }
        for (var need : hungry) {
            if (p.getItemBySlot(need.slot()) != need.piece()) continue;
            int count = Math.min(need.points(), budget / need.price());
            repair(need.piece(), count);
            budget -= count * need.price();
        }
        p.displayClientMessage(
                text("bite", first.piece().getHoverName()).withStyle(net.minecraft.ChatFormatting.RED), true);
    }

    private static void repair(ItemStack s, int points) {
        if (points > 0) {
            s.setDamageValue(s.getDamageValue() - points);
            clear(s);
        }
    }

    private static void clear(ItemStack s) {
        if (state(s).failures() != 0) save(s, state(s).failed(0));
    }
}
