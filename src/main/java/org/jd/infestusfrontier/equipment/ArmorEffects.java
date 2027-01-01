package org.jd.infestusfrontier.equipment;

import static net.minecraft.world.entity.EquipmentSlot.*;
import static org.jd.infestusfrontier.core.equipment.Evolution.*;
import static org.jd.infestusfrontier.equipment.Battle.effect;
import static org.jd.infestusfrontier.equipment.EquipmentEvents.*;
import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import org.jd.infestusfrontier.core.equipment.Lineage.Graft;
import org.jd.infestusfrontier.core.foundation.*;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.genetics.api.DnaSampleRecipe;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;

final class ArmorEffects {
    private ArmorEffects() {}

    static int penalty(ItemStack s) {
        return has(s, METABOLIC_CORE) || has(s, SUPPORT_ORGAN)
                ? 2
                : has(s, SCOUT) || has(s, ENVIRONMENTAL_ADAPTER) || has(s, COLONY_OBSERVER) || has(s, RUNNER) ? 1 : 0;
    }

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ArmorEffects::jump);
        bus.addListener(ArmorEffects::land);
        bus.addListener((LivingEvent.LivingVisibilityEvent e) -> {
            var actor = e.getEntity();
            var legs = actor.getItemBySlot(LEGS);
            if (actor.isShiftKeyDown() && has(legs, STALKER))
                e.modifyVisibility(has(legs, PADDED_TENDONS) ? .25 : has(legs, SILENT_MOVEMENT) ? .5 : .75);
        });
        bus.addListener((LivingKnockBackEvent e) -> {
            var p = e.getEntity();
            var s = p.getUseItem();
            if (p.isBlocking() && has(s, BULWARK))
                e.setStrength(e.getStrength()
                        * (has(s, ROOTED_GUARD) ? .05f : has(s, ANCHORED_SHIELD) && p.isShiftKeyDown() ? .2f : .65f));
        });
    }

    static void guard(ServerPlayer p, LivingDamageEvent.Pre e) {
        var src = e.getSource();
        var body = p.getItemBySlot(CHEST);
        var hood = p.getItemBySlot(HEAD);
        var shield = p.getUseItem();
        float reduction = 0;
        if (has(body, CARAPACE) && !src.is(DamageTypeTags.BYPASSES_ARMOR)) {
            reduction = .05f;
            if (has(body, RIGID_PLATES)) {
                boolean shot = src.is(DamageTypeTags.IS_PROJECTILE);
                reduction = shot && has(body, DEFLECTION_PLATES) || !shot && has(body, FORTRESS_PLATES) ? .2f : .1f;
            }
            if (has(body, REACTIVE_PLATES) && src.is(DamageTypeTags.IS_EXPLOSION))
                reduction = has(body, BLAST_CARAPACE) ? .2f : .12f;
        }
        if (has(hood, RESPIRATORY_FILTER) && src.is(DamageTypes.IN_WALL) && pay(hood, 2)) reduction = .2f;
        if (p.isBlocking()
                && has(shield, TOWER_SHIELD)
                && src.getSourcePosition() != null
                && src.getSourcePosition().subtract(p.position()).dot(p.getLookAngle()) > 0)
            reduction = Math.max(reduction, .1f);
        if (p.isBlocking() && has(shield, BLAST_GUARD) && src.is(DamageTypeTags.IS_EXPLOSION)) reduction = .2f;
        if (reduction > 0) e.setNewDamage(e.getNewDamage() * (1 - reduction));
    }

    private static void jump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !EquipmentModule.survival(p)) return;
        var s = p.getItemBySlot(FEET);
        var legs = p.getItemBySlot(LEGS);
        if (has(legs, POUNCE_TENDONS) && p.isShiftKeyDown() && pay(legs, 3))
            Battle.push(p, p.getLookAngle().scale(.65));
        if (has(s, SPRING_TREADS) && pay(s, 2)) {
            var lift = has(s, HIGH_JUMP) ? .34 : has(s, JUMP_TENDONS) ? .2 : .10;
            var forward = has(s, LONG_JUMP) ? p.getLookAngle().multiply(.75, 0, .75) : Vec3.ZERO;
            Battle.push(p, forward.add(0, lift, 0));
        }
    }

    private static void land(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !EquipmentModule.survival(p) || event.getDistance() <= 3)
            return;
        var s = p.getItemBySlot(FEET);
        var body = p.getItemBySlot(CHEST);
        if (has(body, REACTIVE_PLATES))
            event.setDistance(event.getDistance() * (has(body, ELASTIC_CARAPACE) ? .8f : .9f));
        if (has(s, LANDING_TENDONS) && pay(s, 3)) {
            event.setDistance(Math.max(0, event.getDistance() - (has(s, CUSHION_PADS) ? 8 : 4)));
            if (has(s, REBOUND_PADS) && !p.isShiftKeyDown()) Battle.push(p, new Vec3(0, .55, 0));
        }
    }

    static void pulse(ServerPlayer p, boolean hungry) {
        var tool = p.getMainHandItem();
        if (active(tool).isPresent()) Fieldwork.gather(p, tool);
        var hood = p.getItemBySlot(HEAD);
        var body = p.getItemBySlot(CHEST);
        if (active(hood).isPresent()) sense(p, hood);
        if (active(body).isPresent()) assist(p, body, hungry);
        if (hungry) return;
        for (var slot : Metabolism.SLOTS) {
            var s = p.getItemBySlot(slot);
            if (state(s).has(Graft.PAPILLA)
                    && state(s).enabled()
                    && Reserves.of(s).filter(t -> t.stored().units() < 10).isPresent()) {
                p.displayClientMessage(
                        text(
                                "warn",
                                s.getHoverName(),
                                Reserves.of(s).orElseThrow().stored().units()),
                        true);
                break;
            }
        }
    }

    static void move(ServerPlayer p, Metabolism movement) {
        var legs = p.getItemBySlot(LEGS);
        var feet = p.getItemBySlot(FEET);
        boolean moving = p.getDeltaMovement().horizontalDistanceSqr() > .001 || p.isSprinting();
        movement.sprint = p.isSprinting() ? (movement.sprint == 200 ? 161 : movement.sprint + 1) : 0;
        if (has(feet, CLIMBING_HOOKS)
                && p.horizontalCollision
                && !p.isShiftKeyDown()
                && p.getDeltaMovement().y < .12
                && p.tickCount % 5 == 0
                && pay(feet, 1)) {
            double lift = has(feet, WALL_HOOKS) ? .43 : has(feet, LEDGE_HOOKS) ? .54 : .31;
            Battle.push(p, new Vec3(0, lift - p.getDeltaMovement().y, 0));
        }
        if (has(feet, ADHESIVE_GRIP) && p.onGround() && p.isShiftKeyDown() && moving) {
            p.setDeltaMovement(p.getDeltaMovement().multiply(.35, 1, .35));
            p.hurtMarked = true;
        }
        if (p.tickCount % 10 != 0) return;
        if (has(p.getUseItem(), BULWARK)) effect(p, MobEffects.MOVEMENT_SLOWDOWN, 12, 0);
        if (has(legs, RUNNER) && movement.sprint > 0) {
            int strength = has(legs, SPRINT_BURST) && movement.sprint < 60
                            || has(legs, ACCELERATION_TENDONS) && movement.sprint < 30
                    ? 2
                    : has(legs, MARATHON_STRIDE) && movement.sprint >= 80
                                    || has(legs, COURIER_STRIDE)
                                            && p.getBlockStateOn().is(Blocks.DIRT_PATH)
                            ? 1
                            : 0;
            int period = has(legs, ENDURANCE_TENDONS) ? 40 : 20;
            if ((movement.sprint - 1) % period < 10 && pay(legs, 1))
                effect(p, MobEffects.MOVEMENT_SPEED, period + 1, strength);
        }
        if (has(legs, EVASIVE_TENDONS) && p.hurtTime > 0 && pay(legs, 1)) effect(p, MobEffects.MOVEMENT_SPEED, 35, 2);
        if (has(legs, LOAD_BEARER) && p.getInventory().getFreeSlot() < 0 && pay(legs, 1))
            effect(p, MobEffects.MOVEMENT_SPEED, 15, has(legs, HAULING_TENDONS) ? 1 : 0);
        if (has(legs, STALKER) && p.isShiftKeyDown()) {
            if (has(legs, CONCEALMENT_TENDONS) && !moving && pay(legs, 1)) effect(p, MobEffects.INVISIBILITY, 25, 0);
            if (has(legs, AMBUSH_MOVEMENT) && moving && pay(legs, 1)) effect(p, MobEffects.MOVEMENT_SPEED, 15, 1);
        }
        if (has(legs, WITHDRAWAL_TENDONS)
                && p.getLastHurtMob() != null
                && p.tickCount - p.getLastHurtMobTimestamp() < 20
                && pay(legs, 1)) effect(p, MobEffects.MOVEMENT_SPEED, 30, 2);
        if (has(feet, SURFACE_ADAPTER) && p.isSwimming() && pay(feet, 1)) {
            var v = p.getLookAngle().scale(has(feet, AQUATIC_FINS) ? .21 : .12);
            if (has(feet, RIVER_FINS)) v = v.multiply(1.6, 1, 1.6);
            if (has(feet, DIVING_FINS)) v = v.multiply(1, 2, 1);
            Battle.push(p, v);
        }
        if (has(feet, GROUND_PADS)
                && (p.getBlockStateOn().is(Blocks.MUD)
                        || p.getBlockStateOn().is(Blocks.SNOW_BLOCK)
                        || p.getBlockStateOn().is(Blocks.SOUL_SAND))) effect(p, MobEffects.MOVEMENT_SPEED, 15, 0);
    }

    private static void assist(ServerPlayer p, ItemStack s, boolean hungry) {
        if (has(s, SYMBIOTIC_HEART) && !hungry && p.getHealth() < p.getMaxHealth() && pay(s, 5)) p.heal(1);
        if (!has(s, SUPPORT_ORGAN)) return;
        if (has(s, FEEDING_ORGAN)
                && p.isShiftKeyDown()
                && p.pick(5, 0, false) instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && safe(p, hit.getBlockPos())) {
            var store = p.level().getCapability(BiomassCapabilities.BLOCK, hit.getBlockPos(), null);
            var amount = Biomass.of(5);
            if (store != null
                    && store.insert(amount, true) instanceof Outcome.Done<?>
                    && Reserves.spend(s, amount)
                    && !(store.insert(amount, false) instanceof Outcome.Done<?>)) Reserves.fill(s, amount);
        }
        for (var q : Battle.allies(p)) {
            var other = q.getItemBySlot(CHEST);
            if (has(s, SUPPLY_ORGAN)
                    && Reserves.of(other).filter(t -> t.room().units() >= 4).isPresent()
                    && Reserves.spend(s, Biomass.of(4))) Reserves.fill(other, Biomass.of(4));
            if (has(s, PURIFICATION_GLAND) && q.hasEffect(MobEffects.POISON) && pay(s, 3))
                q.removeEffect(MobEffects.POISON);
            if (q.getHealth() < q.getMaxHealth() && pay(s, 4)) {
                if (has(s, RECOVERY_GLAND)) q.heal(2);
                else if (has(s, FIELD_MEDIC)) q.heal(1);
                else effect(q, MobEffects.DAMAGE_RESISTANCE, 30, 0);
                break;
            }
        }
    }

    private static void sense(ServerPlayer p, ItemStack s) {
        if (has(s, ENVIRONMENTAL_ADAPTER)) {
            if (p.isUnderWater() && p.getAirSupply() < p.getMaxAirSupply() && pay(s, has(s, GILL_HOOD) ? 1 : 2)) {
                p.setAirSupply(Math.min(p.getMaxAirSupply(), p.getAirSupply() + (has(s, AQUATIC_HOOD) ? 25 : 10)));
                if (has(s, ABYSSAL_LENS)) effect(p, MobEffects.NIGHT_VISION, 260, 0);
            }
            if (has(s, FILTER_HOOD) && p.hasEffect(MobEffects.POISON) && pay(s, 2)) {
                if (has(s, TOXIN_FILTER)) p.removeEffect(MobEffects.POISON);
                else effect(p, MobEffects.REGENERATION, 21, 2);
            }
            return;
        }
        if (!p.isShiftKeyDown() || !admit(p) || !pay(s, 2)) return;
        if (has(s, COLONY_OBSERVER)) {
            inspect(p, s);
            return;
        }
        if (has(s, SURVEYOR) && !has(s, BIOLOGICAL_SURVEYOR)) {
            int depth = has(s, TERRAIN_READER) ? 12 : 5;
            for (int i = 2; i <= depth; i++) {
                var pos = p.blockPosition().below(i);
                if (p.level().hasChunkAt(pos)
                        && !p.level().isOutsideBuildHeight(pos)
                        && p.level().isEmptyBlock(pos)
                        && p.level().isEmptyBlock(pos.above())) {
                    p.displayClientMessage(text("cave", i), true);
                    return;
                }
            }
            p.displayClientMessage(text("none"), true);
            return;
        }
        var sample = has(s, SCENT_TRACKER)
                ? DnaSampleRecipe.forSample(p.level(), p.getOffhandItem())
                : Optional.<DnaSampleRecipe>empty();
        var list = nearby(
                p,
                LivingEntity.class,
                p.getBoundingBox().inflate(has(s, SENSORY_HUNTER) ? 16 : 8),
                m -> sample.isPresent()
                        ? m.getType() == sample.get().creature()
                        : has(s, BIOLOGICAL_SURVEYOR)
                                || (has(s, SENSORY_HUNTER)
                                        ? m instanceof Enemy
                                        : m.getDeltaMovement().lengthSqr() > .001));
        var closest = list.stream().min(Comparator.comparingDouble(p::distanceToSqr));
        if (closest.isEmpty()) {
            p.displayClientMessage(text("none"), true);
            return;
        }
        var target = closest.get();
        var d = target.position().subtract(p.position());
        p.displayClientMessage(
                has(s, ECHOLOCATION)
                        ? text(
                                "ore",
                                target.getName(),
                                Math.round(d.length()),
                                Direction.getNearest(d.x, d.y, d.z).getName())
                        : text("scan", target.getName(), Math.round(d.length())),
                true);
    }

    private static void inspect(ServerPlayer p, ItemStack s) {
        if (!(p.pick(6, 0, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        var at = hit.getBlockPos();
        var level = p.level();
        if (!safe(p, at)) return;
        var block = level.getBlockState(at);
        if (has(s, COORDINATOR)) {
            if (has(s, THREAT_LENS) && block.is(Organs.ORGANS)) {
                var foes = nearby(p, Mob.class, new AABB(at).inflate(10), m -> m instanceof Enemy);
                p.displayClientMessage(text("count", text("threat_lens"), foes.size()), true);
                return;
            }
            int count = 0;
            int r = has(s, HARVEST_LENS) ? 5 : 2;
            for (var pos : BlockPos.betweenClosed(at.offset(-r, -1, -r), at.offset(r, 1, r))) {
                if (!level.hasChunkAt(pos)) continue;
                var b = level.getBlockState(pos);
                if (b.getBlock() instanceof CropBlock c && c.isMaxAge(b)) count++;
            }
            p.displayClientMessage(text("crops", count), true);
            return;
        }
        if (!block.is(Organs.ORGANS)) return;
        var tank = level.getCapability(BiomassCapabilities.BLOCK, at, null);
        if (has(s, FLOW_INSPECTOR)) {
            int empty = 0, full = 0;
            for (var side : Direction.values()) {
                var other = level.getCapability(BiomassCapabilities.BLOCK, at.relative(side), side.getOpposite());
                if (other != null) {
                    if (other.tank().isFull()) full++;
                    if (other.tank().stored().isZero()) empty++;
                }
            }
            p.displayClientMessage(text("flow", full, empty), true);
            return;
        }
        var name = block.getBlock().getName();
        if (has(s, ORGAN_INSPECTOR)) p.displayClientMessage(text("organ", name, Organs.stage(block)), true);
        else if (has(s, DIAGNOSTIC_LENS) && tank != null)
            p.displayClientMessage(
                    text(
                            "tank",
                            name,
                            tank.tank().stored().units(),
                            tank.tank().capacity().units()),
                    true);
        else p.displayClientMessage(name, true);
    }
}
