package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.core.equipment.ArmorLearning.*;
import static org.jd.infestusfrontier.equipment.AwakenedPieceItem.*;

import java.util.EnumMap;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.StatAwardEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.core.equipment.ArmorLearning;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.equipment.api.Reserves;

/** Unsettled practice belongs to one uninterrupted wear interval and is never saved. */
final class ArmorPractice {
    private static final List<EquipmentSlot> PIECES =
            List.of(EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final int MEND_TICKS = 200;
    private static final Biomass MEND_COST = Biomass.of(2);
    private static final int TRAVEL_TICKS_PER_BU = 200;
    private static final int MAX_TRAVEL_CM = 100;
    private static final int SPRINT_CM = 15000;
    private static final int CROUCH_CM = 3000;
    private static final float FREE_FALL = 3;
    private static final float FALL_METRES = 12;
    private static final float DAMAGE_PER_POINT = 4;
    private static final ResourceLocation STRIDE =
            ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "stride");
    private final EnumMap<EquipmentSlot, Worn> slots = new EnumMap<>(EquipmentSlot.class);

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ArmorPractice::tick);
        bus.addListener(ArmorPractice::protect);
        bus.addListener(ArmorPractice::damage);
        bus.addListener(ArmorPractice::breathe);
        bus.addListener(ArmorPractice::travel);
        bus.addListener(ArmorPractice::land);
    }

    private static boolean survival(Player player) {
        return player instanceof ServerPlayer server
                && !(player instanceof FakePlayer)
                && server.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                && player.isAlive();
    }

    private static boolean functional(ItemStack stack, EquipmentSlot slot) {
        return stack.getItem() instanceof AwakenedPieceItem armor
                && armor.getEquipmentSlot() == slot
                && !collapsed(stack);
    }

    private static ArmorPractice of(Player player) {
        return player.getData(EquipmentModule.PRACTICE);
    }

    private Worn wear(EquipmentSlot slot, ItemStack stack) {
        Worn worn = slots.get(slot);
        if (worn == null || worn.stack != stack) {
            worn = new Worn(stack);
            slots.put(slot, worn);
        }
        return worn;
    }

    private static void tick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer) || player instanceof FakePlayer) return;
        boolean eligible = survival(player);
        double speed = 0;
        for (EquipmentSlot slot : PIECES) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!eligible || !functional(stack, slot)) {
                if (player.hasData(EquipmentModule.PRACTICE)) of(player).slots.remove(slot);
                continue;
            }
            Worn worn = of(player).wear(slot, stack);
            worn.tick(player);
            if (slot == EquipmentSlot.LEGS) speed = worn.stride(player);
        }
        var movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement == null) return;
        var current = movement.getModifier(STRIDE);
        if ((current == null ? 0 : current.amount()) == speed) return;
        if (speed == 0) movement.removeModifier(STRIDE);
        else
            movement.addOrUpdateTransientModifier(
                    new AttributeModifier(STRIDE, speed, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** Prefer the host. Only a complete suit may cover a shortfall, from real reserves in slot order. */
    private static boolean payForHealing(Player player, ItemStack host) {
        if (Reserves.spend(host, MEND_COST)) return true;
        Biomass available = Biomass.ZERO;
        for (EquipmentSlot slot : PIECES) {
            ItemStack piece = player.getItemBySlot(slot);
            if (!functional(piece, slot)) return false;
            var reserve = Reserves.of(piece);
            if (reserve.isEmpty()) return false;
            available = available.plus(reserve.get().stored().min(MEND_COST));
        }
        if (!available.atLeast(MEND_COST)) return false;
        Biomass remaining = MEND_COST;
        for (EquipmentSlot slot : PIECES) {
            ItemStack piece = player.getItemBySlot(slot);
            Biomass debit = Reserves.of(piece).orElseThrow().stored().min(remaining);
            if (debit.isZero()) continue;
            Reserves.spend(piece, debit);
            remaining = remaining.minus(debit);
            if (remaining.isZero()) break;
        }
        return true;
    }

    private enum Injury {
        SUFFOCATION(EquipmentSlot.HEAD, true, 2),
        GUARD(EquipmentSlot.CHEST, true, 2),
        THERMAL(EquipmentSlot.CHEST, false, 3),
        CONTACT(EquipmentSlot.FEET, true, 3);

        final EquipmentSlot slot;
        final boolean first;
        final int percent;

        Injury(EquipmentSlot slot, boolean first, int percent) {
            this.slot = slot;
            this.first = first;
            this.percent = percent;
        }
    }

    private static java.util.Optional<Injury> injury(DamageSource source) {
        if (source.is(DamageTypes.DROWN) || source.is(DamageTypes.IN_WALL))
            return java.util.Optional.of(Injury.SUFFOCATION);
        if (source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.CAMPFIRE))
            return java.util.Optional.of(Injury.CONTACT);
        if (source.is(DamageTypeTags.IS_FIRE)) return java.util.Optional.of(Injury.THERMAL);
        if (source.getEntity() instanceof Enemy
                && (source.is(DamageTypes.MOB_ATTACK)
                        || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                        || source.is(DamageTypeTags.IS_PROJECTILE))) return java.util.Optional.of(Injury.GUARD);
        return java.util.Optional.empty();
    }

    private static void protect(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || !survival(player)) return;
        injury(event.getSource()).ifPresent(hit -> {
            ItemStack stack = player.getItemBySlot(hit.slot);
            if (!functional(stack, hit.slot)) return;
            ArmorLearning points = learning(stack);
            int rank = rank(hit.first ? points.first() : points.second());
            event.setNewDamage(event.getNewDamage() * (100 - hit.percent * rank) / 100f);
        });
    }

    private static void damage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Player player) || !survival(player) || !(event.getNewDamage() > 0)) return;
        injury(event.getSource()).ifPresent(hit -> {
            ItemStack stack = player.getItemBySlot(hit.slot);
            if (functional(stack, hit.slot))
                of(player)
                        .wear(hit.slot, stack)
                        .credit(hit.first, (double) event.getNewDamage() * POINT / DAMAGE_PER_POINT);
        });
    }

    private static void breathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof Player player) || !survival(player)) return;
        ItemStack hood = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!functional(hood, EquipmentSlot.HEAD)) return;
        Worn worn = of(player).wear(EquipmentSlot.HEAD, hood);
        if (event.canBreathe()) {
            if (!player.isEyeInFluid(FluidTags.WATER) && player.getAirSupply() >= player.getMaxAirSupply()) {
                worn.air = switch (rank(learning(hood).second())) {
                    case 1 -> 20;
                    case 2 -> 40;
                    case 3 -> 80;
                    default -> 0;
                };
            }
        } else if (player.isEyeInFluid(FluidTags.WATER) && event.getConsumeAirAmount() > 0) {
            if (worn.air > 0) {
                worn.air--;
                event.setConsumeAirAmount(event.getConsumeAirAmount() - 1);
            } else worn.credit(false, 1);
        }
    }

    private static void travel(StatAwardEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !survival(player)
                || player.isPassenger()
                || !player.onGround()
                || player.hurtTime > 0) return;
        boolean sprint = event.getStat() == Stats.CUSTOM.get(Stats.SPRINT_ONE_CM);
        if (!sprint && event.getStat() != Stats.CUSTOM.get(Stats.CROUCH_ONE_CM)) return;
        ItemStack legs = player.getItemBySlot(EquipmentSlot.LEGS);
        if (!functional(legs, EquipmentSlot.LEGS)) return;
        // StatAwardEvent announces the new total before vanilla writes it.
        long distance = (long) event.getValue() - player.getStats().getValue(event.getStat());
        if (distance <= 0 || distance > MAX_TRAVEL_CM) return;
        Worn worn = of(player).wear(EquipmentSlot.LEGS, legs);
        worn.credit(!sprint, (double) distance * POINT / (sprint ? SPRINT_CM : CROUCH_CM));
        worn.moved = true;
    }

    private static void land(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || !survival(player) || player.isPassenger()) return;
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        float excess = event.getDistance() - FREE_FALL;
        if (!functional(boots, EquipmentSlot.FEET) || !(excess > 0)) return;
        Worn worn = of(player).wear(EquipmentSlot.FEET, boots);
        worn.credit(false, (double) excess * POINT / FALL_METRES);
        float allowance = rank(learning(boots).second()) * 0.5f;
        if (allowance == 0) return;
        float absorbed = Math.min(allowance, excess);
        int cost = (int) Math.ceil(absorbed - worn.paidFall);
        if (cost > 0 && !Reserves.spend(boots, Biomass.of(cost))) return;
        worn.paidFall += cost - absorbed;
        event.setDistance(event.getDistance() - absorbed);
    }

    private static final class Worn {
        private final ItemStack stack;
        private int ticks;
        private double first;
        private double second;
        private int air;
        private boolean moved;
        private int paidTicks;
        private float paidFall;

        Worn(ItemStack stack) {
            this.stack = stack;
        }

        void credit(boolean primary, double units) {
            if (primary) first = Math.min(POINT, first + units);
            else second = Math.min(POINT, second + units);
        }

        void tick(Player player) {
            ticks++;
            if (ticks % MEND_TICKS == 0 && healing(stack) && stack.isDamaged() && payForHealing(player, stack)) {
                stack.setDamageValue(stack.getDamageValue() - 1);
            }
            if (ticks < WINDOW) return;
            ArmorLearning before = learning(stack);
            ArmorLearning after = before.settle(frame(stack), (int) first, (int) second);
            if (!after.equals(before)) stack.set(EquipmentModule.LEARNING.get(), after);
            ticks = 0;
            first -= Math.floor(first);
            second -= Math.floor(second);
        }

        double stride(Player player) {
            boolean walking = moved;
            moved = false;
            if (!walking || !player.onGround() || player.isPassenger()) return 0;
            ArmorLearning points = learning(stack);
            double bonus = player.isCrouching()
                    ? rank(points.first()) * 0.04
                    : player.isSprinting()
                            ? switch (rank(points.second())) {
                                case 1 -> 0.03;
                                case 2 -> 0.06;
                                case 3 -> 0.10;
                                default -> 0;
                            }
                            : 0;
            if (bonus == 0) return 0;
            if (paidTicks == 0) {
                if (!Reserves.spend(stack, Biomass.of(1))) return 0;
                paidTicks = TRAVEL_TICKS_PER_BU;
            }
            paidTicks--;
            return bonus;
        }
    }
}
