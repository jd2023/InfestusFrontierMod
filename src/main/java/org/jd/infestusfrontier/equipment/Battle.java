package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.core.equipment.Evolution.*;
import static org.jd.infestusfrontier.equipment.EquipmentEvents.*;
import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import org.jd.infestusfrontier.core.equipment.*;
import org.jd.infestusfrontier.processing.ProcessingModule;

final class Battle {
    private Battle() {}

    private static final int TIMING = 10;

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(Battle::damage);
        bus.addListener(Battle::impact);
        bus.addListener((LivingDamageEvent.Post e) -> {
            if (e.getNewDamage() > 0
                    && e.getSource().getEntity() instanceof ServerPlayer p
                    && e.getSource().getDirectEntity() instanceof AbstractArrow a
                    && a.getWeaponItem() != null
                    && has(a.getWeaponItem(), ANATOMICAL_BOW))
                p.getData(EquipmentModule.FEEDING).arrowHit(p, e.getEntity());
        });
        bus.addListener((ArrowLooseEvent e) -> {
            var bow = e.getBow();
            if (down(bow)) {
                e.setCanceled(true);
                return;
            }
            if (has(bow, MARKSMAN)) e.setCharge(e.getCharge() * 2 / 3);
            if (has(bow, SKIRMISHER))
                e.setCharge(e.getCharge() * (has(bow, REFLEX_BOW) ? 2 : 3) / (has(bow, REFLEX_BOW) ? 1 : 2));
        });
    }

    static void effect(LivingEntity e, Holder<MobEffect> type, int ticks, int strength) {
        e.addEffect(new MobEffectInstance(type, ticks, strength, false, false, true));
    }

    private static boolean behind(Player p, LivingEntity target) {
        return target.getLookAngle()
                        .dot(p.position().subtract(target.position()).normalize())
                < -.25;
    }

    private static boolean repeated(Player p, LivingEntity target) {
        return p.getLastHurtMob() == target && p.tickCount - p.getLastHurtMobTimestamp() < 60;
    }

    private static boolean counter(Player p, LivingEntity target) {
        return p.getLastHurtByMob() == target && p.tickCount - p.getLastHurtByMobTimestamp() < 40;
    }

    private static void damage(LivingDamageEvent.Pre e) {
        var src = e.getSource();
        var target = e.getEntity();
        if (src.is(Metabolism.FEED)) return;
        if (target instanceof ServerPlayer p && EquipmentModule.survival(p)) ArmorEffects.guard(p, e);
        if (!(src.getEntity() instanceof ServerPlayer p) || !EquipmentModule.survival(p) || e.getNewDamage() <= 0)
            return;
        if (src.getDirectEntity() instanceof AbstractArrow a) {
            var shot = a.getWeaponItem();
            if (shot == null || active(shot).isEmpty()) return;
            float bonus = has(shot, WEAK_POINT_HUNTER) ? 2 : 0;
            if ((has(shot, ARMOR_SEEKER) || has(shot, ARMOR_BREAKER)) && target.getArmorValue() > 0) bonus += 4;
            if (has(shot, ANATOMICAL_BOW) && p.getData(EquipmentModule.FEEDING).consecutive(p, target)) bonus += 3;
            if (bonus > 0) e.setNewDamage(e.getNewDamage() + bonus);
            return;
        }
        if (!src.is(DamageTypes.PLAYER_ATTACK) || p.getData(EquipmentModule.SPREADING)) return;
        var s = p.getMainHandItem();
        if (!s.is(EquipmentModule.LIVING_FANG.get()) || active(s).isEmpty()) return;
        float power = e.getNewDamage();
        if (has(s, DUELIST)) {
            boolean isolated = nearby(
                            p,
                            LivingEntity.class,
                            target.getBoundingBox().inflate(3),
                            t -> t != target && t instanceof Enemy && !p.isAlliedTo(t))
                    .isEmpty();
            power *= isolated ? 1.2f : .8f;
            if (has(s, RIPOSTE_FANG) && counter(p, target)) power += has(s, COUNTER_FANG) ? 6 : 3;
            if (has(s, PIERCING_FANG) && target.getArmorValue() > 0)
                power += has(s, ARMOR_SPLITTER) && target.getArmorValue() >= 8 ? 4 : 2;
            if (has(s, NEEDLE_FANG) && repeated(p, target)) power += 2;
        } else if (has(s, CLEAVER)) {
            power *= 1.3f;
            if (has(s, EXECUTIONER) && target.getHealth() < target.getMaxHealth() / 2)
                power += has(s, SEVERING_FANG) && target.getHealth() < target.getMaxHealth() / 4 ? 6 : 3;
        } else if (has(s, PREDATOR)) {
            power = behind(p, target) ? power + 3 : power * .75f;
            if (has(s, STALKING_FANG) && p.isShiftKeyDown())
                power += has(s, AMBUSH_FANG) && !target.hasLineOfSight(p) ? 4 : 2;
        }
        e.setNewDamage(power);
    }

    static void strike(ItemStack s, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer p)
                || !EquipmentModule.survival(p)
                || active(s).isEmpty()
                || p.isAlliedTo(target)) return;
        if (has(s, DISARMING_FANG) && counter(p, target) && target.isUsingItem() && pay(s, 2)) target.stopUsingItem();
        if (has(s, CRUSHING_FANG) && target.getHealth() < target.getMaxHealth() / 2 && pay(s, 2))
            effect(target, MobEffects.MOVEMENT_SLOWDOWN, 30, 3);
        if (has(s, PURSUIT_FANG) && behind(p, target) && pay(s, 2)) effect(p, MobEffects.MOVEMENT_SPEED, 50, 1);
        if (has(s, VENOM_CARRIER) && pay(s, 3)) {
            effect(target, MobEffects.POISON, 60, 0);
            if (has(s, NEUROTOXIC_FANG)) effect(target, MobEffects.MOVEMENT_SLOWDOWN, 50, 3);
            if (has(s, HEMORRHAGIC_FANG)) effect(target, MobEffects.WITHER, 80, 0);
        }
        if (!has(s, SWEEPING_BLADE)) return;
        int left = has(s, CRESCENT_CLEAVER) ? 4 : has(s, WHIRLING_CLEAVER) ? 6 : 2;
        for (var enemy : nearby(
                p,
                LivingEntity.class,
                p.getBoundingBox().inflate(3),
                t -> t != target && t instanceof Enemy && !p.isAlliedTo(t) && p.hasLineOfSight(t))) {
            if (!has(s, WHIRLING_CLEAVER)
                    && p.getLookAngle()
                                    .dot(enemy.position().subtract(p.position()).normalize())
                            < (has(s, CRESCENT_CLEAVER) ? 0 : .4)) continue;
            if (left-- <= 0 || !pay(s, 2)) break;
            enemy.hurt(p.damageSources().mobAttack(p), has(s, WHIRLING_CLEAVER) ? 2 : 4);
        }
    }

    static List<ServerPlayer> allies(ServerPlayer p) {
        return nearby(
                p,
                ServerPlayer.class,
                p.getBoundingBox().inflate(6),
                q -> !q.isSpectator() && p.isAlliedTo(q) && p.hasLineOfSight(q));
    }

    static void block(ServerPlayer p, ItemStack s, LivingShieldBlockEvent e) {
        if (active(s).isEmpty()) return;
        if (has(s, COUNTER_SHIELD)) {
            if (p.getTicksUsingItem() > TIMING) {
                e.setBlockedDamage(e.getBlockedDamage() * .6f);
                return;
            }
            if (e.getDamageSource().getEntity() instanceof LivingEntity foe
                    && !p.isAlliedTo(foe)
                    && !p.getData(EquipmentModule.SPREADING)
                    && pay(s, 2)) {
                if (has(s, BASHING_SHIELD)) {
                    foe.knockback(has(s, RAM_SHIELD) ? 2 : 1, p.getX() - foe.getX(), p.getZ() - foe.getZ());
                    if (has(s, STUNNING_SHIELD)) effect(foe, MobEffects.MOVEMENT_SLOWDOWN, 50, 3);
                } else if (e.getDamageSource().is(DamageTypeTags.IS_PROJECTILE)
                        ? has(s, DEFLECTING_GUARD)
                        : p.distanceToSqr(foe) <= 16) {
                    p.setData(EquipmentModule.SPREADING, true);
                    try {
                        foe.hurt(
                                p.damageSources().thorns(p),
                                has(s, RIPOSTE_GUARD) ? 6 : has(s, PARRYING_SHIELD) ? 4 : 2);
                    } finally {
                        p.removeData(EquipmentModule.SPREADING);
                    }
                }
            }
        }
        if (has(s, BULWARK)) {
            effect(p, MobEffects.DAMAGE_RESISTANCE, 30, has(s, BASTION) ? 1 : 0);
            if (has(s, PHALANX) && pay(s, 3))
                for (var q : allies(p))
                    if (p.getLookAngle().dot(q.position().subtract(p.position())) < 0)
                        effect(q, MobEffects.DAMAGE_RESISTANCE, 60, 0);
        }
        if (has(s, SYMBIOTIC_SHIELD)) {
            e.setBlockedDamage(e.getBlockedDamage() * .7f);
            if (!pay(s, 3)) return;
            if (state(s).charge() == 0) {
                save(s, state(s).charged(Lineage.CHARGE_LIMIT));
                return;
            }
            save(s, state(s).charged(0));
            if (has(s, SUPPORT_SHIELD)) {
                for (var q : allies(p)) {
                    effect(q, MobEffects.DAMAGE_RESISTANCE, has(s, GUARDIAN_MEMBRANE) ? 100 : 40, 0);
                    if (has(s, RECOVERY_MEMBRANE)) q.heal(2);
                }
            } else {
                effect(p, MobEffects.ABSORPTION, 60, 0);
                if (has(s, ABSORPTION_SHIELD)) p.heal(1);
                if (has(s, KINETIC_RESERVOIR)) effect(p, MobEffects.DAMAGE_BOOST, 60, 0);
                if (has(s, THERMAL_RESERVOIR)) effect(p, MobEffects.FIRE_RESISTANCE, 120, 0);
            }
        }
    }

    static float velocity(ItemStack s, LivingEntity p, float v, boolean full) {
        if (has(s, MARKSMAN)) return v * (has(s, FARSTRIKE_BOW) && full ? 1.6f : has(s, LONGSHOT) ? 1.4f : 1.25f);
        if (has(s, SKIRMISHER))
            return has(s, RAPID_DRAW) && !full
                            || has(s, MOBILE_ARCHER) && p.getDeltaMovement().horizontalDistanceSqr() > .01
                    ? v * 1.2f
                    : v * .9f;
        return v;
    }

    static float spread(ItemStack s, float base) {
        return has(s, STABILIZED_BOW) || has(s, REFLEX_BOW) ? 0 : base;
    }

    static void tune(ItemStack s, AbstractArrow arrow) {
        if (active(s).isEmpty()) return;
        double scale = switch (active(s).orElseThrow().root()) {
            case SKIRMISHER -> .75;
            case BIOLOGICAL_ARCHER -> .7;
            case SIEGE_CROSSBOW -> 1.45;
            case REPEATER -> .65;
            case UTILITY_LAUNCHER -> .4;
            default -> 1;
        };
        arrow.setBaseDamage(arrow.getBaseDamage() * scale);
    }

    private static int arrowSlot(ServerPlayer p) {
        var plain = new ItemStack(Items.ARROW);
        if (ItemStack.isSameItemSameComponents(plain, p.getOffhandItem()))
            return net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND;
        return p.getInventory().findSlotMatchingItem(plain);
    }

    static List<ItemStack> volley(ItemStack s, LivingEntity shooter, List<ItemStack> ammo) {
        if (!(shooter instanceof ServerPlayer p)
                || !EquipmentModule.survival(p)
                || active(s).isEmpty()) return ammo;
        if (has(s, SIEGE_CROSSBOW)) p.getCooldowns().addCooldown(s.getItem(), 45);
        if (has(s, RUNNER_BOW) && pay(s, 2)) effect(p, MobEffects.MOVEMENT_SPEED, 40, 0);
        if (has(s, EVASION_BOW) && pay(s, 2))
            push(p, p.getLookAngle().scale(-.55).add(0, .2, 0));
        if (ammo.size() != 1 || !ammo.getFirst().is(Items.ARROW) || !has(s, REPEATER) && !has(s, BURST_BOW))
            return ammo;
        int count = has(s, FAN_VOLLEY) ? 5 : has(s, CLUSTER_VOLLEY) ? 4 : has(s, BURST_REPEATER) ? 3 : 2;
        var result = new ArrayList<>(ammo);
        for (int i = 1; i < count && !down(s) && s.getMaxDamage() - s.getDamageValue() > i + 1; i++) {
            int slot = arrowSlot(p);
            if (slot < 0 || !pay(s, 2)) break;
            result.add(p.getInventory().removeItem(slot, 1));
        }
        if (has(s, SUSTAINED_REPEATER) && !down(s)) {
            int slot = arrowSlot(p);
            if (slot >= 0 && pay(s, 3)) {
                s.set(
                        DataComponents.CHARGED_PROJECTILES,
                        ChargedProjectiles.of(p.getInventory().removeItem(slot, 1)));
                p.getCooldowns().addCooldown(s.getItem(), 12);
            }
        }
        return result;
    }

    static float angle(Projectile projectile, int index, float vanilla) {
        if (index == 0 || !(projectile instanceof AbstractArrow arrow) || arrow.getWeaponItem() == null) return vanilla;
        var s = arrow.getWeaponItem();
        if (!has(s, REPEATER) && !has(s, BURST_BOW)) return vanilla;
        float width = has(s, FAN_VOLLEY)
                ? 12
                : has(s, CLUSTER_VOLLEY) ? 5 : has(s, SCATTER_LAUNCHER) ? 18 : has(s, MAGAZINE_FEEDER) ? 2 : 4;
        return width * ((index + 1) / 2) * (index % 2 == 0 ? -1 : 1);
    }

    static ItemStack projectileWeapon(Level level, LivingEntity shooter, ItemStack s, ItemStack ammo) {
        if (ammo.is(Items.FIREWORK_ROCKET) || active(s).isEmpty()) return s;
        if (has(s, BALLISTA)) {
            var copy = s.copy();
            var piercing = level.registryAccess()
                    .registryOrThrow(Registries.ENCHANTMENT)
                    .getHolderOrThrow(Enchantments.PIERCING);
            copy.enchant(piercing, Math.max(copy.getEnchantmentLevel(piercing), has(s, IMPALER) ? 3 : 1));
            return copy;
        }
        if (has(s, BIOLOGICAL_ARCHER) && shooter instanceof ServerPlayer p) {
            var inventory = p.getInventory();
            int slot = inventory.findSlotMatchingItem(new ItemStack(ProcessingModule.MEMBRANE_SHEET.get()));
            if (slot < 0 || !pay(s, 2)) {
                var copy = s.copy();
                save(copy, state(s).toggle());
                return copy;
            }
            inventory.removeItem(slot, 1);
        }
        return s;
    }

    static void push(ServerPlayer p, Vec3 delta) {
        p.push(delta.x, delta.y, delta.z);
        p.hurtMarked = true;
    }

    private static void impact(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof AbstractArrow a)
                || !(a.getOwner() instanceof ServerPlayer p)
                || !EquipmentModule.survival(p)
                || p.level() != a.level()) return;
        var s = a.getWeaponItem();
        if (s == null || active(s).isEmpty()) return;
        var pos = e.getRayTraceResult().getLocation();
        if (has(s, SUPPLY_BOLT) && e.getRayTraceResult() instanceof BlockHitResult) {
            var receivers = nearby(
                    p,
                    ServerPlayer.class,
                    new AABB(BlockPos.containing(pos)).inflate(2),
                    q -> p.isAlliedTo(q) && !q.isSpectator() && q.getInventory().getFreeSlot() >= 0);
            if (!receivers.isEmpty() && !p.getOffhandItem().isEmpty()) {
                receivers
                        .getFirst()
                        .getInventory()
                        .placeItemBackInInventory(p.getOffhandItem().split(1));
                a.discard();
                e.setCanceled(true);
                return;
            }
        }
        if (e.getRayTraceResult() instanceof BlockHitResult
                && has(s, GRAPPLING_BOLT)
                && p.distanceToSqr(pos) <= 24 * 24
                && p.distanceToSqr(pos) > 4
                && a.getTags().size() < 32
                && a.addTag("infestus_tether")) {
            push(p, pos.subtract(p.position()).normalize().scale(1.2));
            return;
        }
        if (has(s, BEACON_BOLT)) effect(p, MobEffects.NIGHT_VISION, 300, 0);
        if (has(s, DELIVERY_LAUNCHER) || has(s, TRACKING_SPORES) || has(s, CONCEALMENT_CLOUD))
            for (var mob : nearby(
                    p,
                    Mob.class,
                    new AABB(BlockPos.containing(pos)).inflate(4),
                    m -> m instanceof Enemy && !p.isAlliedTo(m))) {
                if (has(s, CONCEALMENT_CLOUD)) {
                    mob.setTarget(null);
                    effect(mob, MobEffects.BLINDNESS, 60, 0);
                } else effect(mob, MobEffects.GLOWING, 120, 0);
            }
        if (!(e.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity victim)) return;
        if (victim instanceof ServerPlayer ally && ally != p && p.isAlliedTo(ally) && has(s, SUPPLY_BOLT)) {
            if (!p.getOffhandItem().isEmpty() && ally.getInventory().getFreeSlot() >= 0) {
                ally.getInventory().placeItemBackInInventory(p.getOffhandItem().split(1));
            }
            a.discard();
            e.setCanceled(true);
            return;
        }
        if (p.isAlliedTo(victim) || victim == p || victim instanceof Player q && !p.canHarmPlayer(q)) return;
        if (has(s, VENOM_LAUNCHER)) effect(victim, MobEffects.POISON, 80, 0);
        if (has(s, PARALYTIC_ARROW) || has(s, TETHER_LAUNCHER))
            effect(
                    victim,
                    MobEffects.MOVEMENT_SLOWDOWN,
                    has(s, RESTRAINING_BOLT) ? 80 : 40,
                    has(s, TETHER_LAUNCHER) && !has(s, RESTRAINING_BOLT) ? 1 : 5);
        if (has(s, CORROSIVE_ARROW)) effect(victim, MobEffects.WEAKNESS, 100, 1);
        if (has(s, SPORE_LAUNCHER)) effect(victim, MobEffects.BLINDNESS, 60, 0);
        if (has(s, UTILITY_LAUNCHER)) effect(victim, MobEffects.GLOWING, 60, 0);
        if (has(s, IMPACT_LAUNCHER))
            victim.knockback(has(s, CONCUSSION_BOLT) ? 2 : 1, -a.getDeltaMovement().x, -a.getDeltaMovement().z);
        if (has(s, FRACTURE_BOLT)) effect(victim, MobEffects.MOVEMENT_SLOWDOWN, 60, 3);
    }
}
