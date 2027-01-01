package org.jd.infestusfrontier.testmod;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.core.equipment.CombatGear;
import org.jd.infestusfrontier.core.equipment.Lineage;
import org.jd.infestusfrontier.core.equipment.ToolGrowth;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.equipment.EquipmentModule;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.OrganBatchRecipe;

@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class CombatGearTests {
    private static final BlockPos AT = new BlockPos(2, 1, 1);
    private static final int SPAWN_PROTECTION_TICKS = 60;
    private static final ToolGrowth READY = new ToolGrowth(ToolGrowth.REQUIRED, ToolGrowth.Path.LIVING);

    private CombatGearTests() {}

    private static ServerPlayer fighter(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(h.absolutePos(AT).getBottomCenter());
        return player;
    }

    private static OrganBatchRecipe recipe(GameTestHelper h, String id) {
        return (OrganBatchRecipe) h.getLevel()
                .getRecipeManager()
                .byKey(TestAdvancements.id(id))
                .orElseThrow()
                .value();
    }

    private static int work(ItemStack stack) {
        return stack.get(EquipmentModule.TOOL_GROWTH.get()).work();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void extraProjectilesSpendActualOffhandArrowsAndFuel(GameTestHelper h) {
        var p = fighter(h);
        for (boolean bow : List.of(true, false)) {
            var weapon = recipe(h, bow ? "fusion/iron_bow" : "fusion/iron_crossbow")
                    .result()
                    .copy();
            var line = new Lineage(bow ? "burst_bow" : "fan_volley", 0, 0, true, 0, 0);
            weapon.set(EquipmentModule.EVOLUTION.get(), line);
            p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
            Reserves.fill(weapon, Biomass.of(4));
            if (!bow) weapon.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
            weapon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            if (bow) {
                weapon.releaseUsing(h.getLevel(), p, weapon.getUseDuration(p) - BowItem.MAX_DRAW_DURATION);
                p.stopUsingItem();
            }
            var shots = h.getEntities(EntityType.ARROW, AT, 3).stream()
                    .filter(a -> a.getOwner() == p && a.isAlive())
                    .toList();
            h.assertValueEqual(shots.size(), bow ? 2 : 3, "limited by actual arrows");
            h.assertTrue(p.getOffhandItem().isEmpty(), "two arrows consumed");
            h.assertValueEqual(Reserves.of(weapon).orElseThrow().stored(), Biomass.of(bow ? 2 : 0), "paid extras");
            shots.forEach(arrow -> arrow.discard());
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void timelyRiposteSpendsFuelToHitTheAttacker(GameTestHelper h) {
        var p = fighter(h);
        for (int i = 0; i < SPAWN_PROTECTION_TICKS; i++) p.tick();
        var shield = recipe(h, "fusion/iron_shield").result().copy();
        shield.set(EquipmentModule.EVOLUTION.get(), new Lineage("riposte_guard", 0, 0, true, 0, 0));
        Reserves.fill(shield, Biomass.of(2));
        p.setItemInHand(InteractionHand.OFF_HAND, shield);
        var foe = h.spawn(EntityType.HUSK, AT.south(2));
        foe.setNoAi(true);
        shield.use(h.getLevel(), p, InteractionHand.OFF_HAND);
        for (int i = 0; i < ShieldItem.EFFECTIVE_BLOCK_DELAY; i++) p.doTick();
        p.setYHeadRot(0);
        p.hurt(p.damageSources().mobAttack(foe), 4);
        h.assertTrue(foe.getHealth() < foe.getMaxHealth(), "counter damage");
        h.assertTrue(Reserves.of(shield).orElseThrow().stored().isZero(), "paid counter");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void onlyFullShotsAndDischargedVolleysTeachTheShooter(GameTestHelper h) {
        var p = fighter(h);
        var bow = new ItemStack(EquipmentModule.LIVING_BOW.get());
        var hand = InteractionHand.MAIN_HAND;
        p.setItemInHand(hand, bow);
        var ammo = new ItemStack(Items.ARROW, 4);
        p.setItemInHand(InteractionHand.OFF_HAND, ammo);
        for (int draw : List.of(1, 10, 20)) {
            bow.use(h.getLevel(), p, hand);
            bow.releaseUsing(h.getLevel(), p, bow.getUseDuration(p) - draw);
            p.stopUsingItem();
        }
        h.assertValueEqual(work(bow), 1, "only the full draw");
        h.assertValueEqual(ammo.getCount(), 2, "two arrows fired");
        var crossbow = new ItemStack(EquipmentModule.LIVING_CROSSBOW.get());
        p.setItemInHand(hand, crossbow);
        crossbow.use(h.getLevel(), p, hand);
        crossbow.releaseUsing(
                h.getLevel(), p, crossbow.getUseDuration(p) - CrossbowItem.getChargeDuration(crossbow, p));
        p.stopUsingItem();
        h.assertTrue(CrossbowItem.isCharged(crossbow), "loaded");
        h.assertValueEqual(work(crossbow), 0, "loading gives nothing");
        crossbow.use(h.getLevel(), p, hand);
        h.assertFalse(CrossbowItem.isCharged(crossbow), "discharged");
        h.assertValueEqual(work(crossbow), 1, "one discharge");
        crossbow.set(
                DataComponents.CHARGED_PROJECTILES,
                ChargedProjectiles.of(
                        List.of(new ItemStack(Items.ARROW), new ItemStack(Items.ARROW), new ItemStack(Items.ARROW))));
        crossbow.use(h.getLevel(), p, hand);
        h.assertValueEqual(work(crossbow), 2, "Multishot counts once");
        p.setGameMode(GameType.CREATIVE);
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.FIREWORK_ROCKET)));
        crossbow.use(h.getLevel(), p, hand);
        h.assertValueEqual(work(crossbow), 2, "creative gives nothing");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bothBranchesAffectLaunchedArrows(GameTestHelper h) {
        var player = fighter(h);
        for (String kind : List.of("bow", "crossbow")) {
            for (boolean iron : List.of(true, false)) {
                var weapon = recipe(h, "fusion/" + (iron ? "iron_" : "auric_") + kind)
                        .result()
                        .copy();
                player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
                boolean bow = weapon.getItem() instanceof BowItem;
                if (!bow)
                    weapon.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
                weapon.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
                if (bow) {
                    weapon.releaseUsing(
                            h.getLevel(), player, weapon.getUseDuration(player) - BowItem.MAX_DRAW_DURATION);
                    player.stopUsingItem();
                }
                var arrow = h.getEntities(EntityType.ARROW, AT, 3).stream()
                        .filter(a -> a.getOwner() == player && a.isAlive())
                        .findFirst()
                        .orElseThrow();
                h.assertValueEqual(arrow.getBaseDamage(), iron ? 2.5 : 2.0, "arrow strength");
                h.assertValueEqual(arrow.getDeltaMovement().length() > 3.3, !iron, "flight speed");
                arrow.discard();
            }
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void onlyRealBlocksTrainAndAnAuricStepIsPaidOnce(GameTestHelper h) {
        var p = fighter(h);
        for (int i = 0; i < SPAWN_PROTECTION_TICKS; i++) p.tick();
        var shield = new ItemStack(EquipmentModule.LIVING_SHIELD.get());
        p.setItemInHand(InteractionHand.OFF_HAND, shield);
        var foe = h.spawn(EntityType.HUSK, AT.south(2));
        foe.setNoAi(true);
        var hit = p.damageSources().mobAttack(foe);
        shield.use(h.getLevel(), p, InteractionHand.OFF_HAND);
        for (int i = 0; i < ShieldItem.EFFECTIVE_BLOCK_DELAY; i++) p.doTick();
        h.assertTrue(p.isBlocking(), "guard raised");
        h.assertValueEqual(work(shield), 0, "raising alone");
        p.setYHeadRot(180);
        p.hurt(hit, 4);
        h.assertValueEqual(work(shield), 0, "hit from behind");
        h.assertTrue(p.getHealth() < p.getMaxHealth(), "attack reached unguarded side");
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        p.invulnerableTime = 0;
        p.setYHeadRot(0);
        p.hurt(hit, 4);
        h.assertValueEqual(work(shield), 1, "blocked hit");
        h.assertTrue(shield.isDamaged(), "vanilla shield wear");
        p.stopUsingItem();
        var auric = recipe(h, "fusion/auric_shield").result().copy();
        p.setItemInHand(InteractionHand.OFF_HAND, auric);
        auric.use(h.getLevel(), p, InteractionHand.OFF_HAND);
        for (int i = 0; i < ShieldItem.EFFECTIVE_BLOCK_DELAY; i++) p.doTick();
        p.setYHeadRot(0);
        p.hurt(hit, 4);
        h.assertFalse(p.hasEffect(MobEffects.MOVEMENT_SPEED), "dry shield");
        Reserves.fill(auric, Biomass.of(4));
        p.hurt(hit, 4);
        h.assertValueEqual(p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration(), CombatGear.STEP_TICKS, "paid speed");
        p.hurt(hit, 4);
        h.assertValueEqual(Reserves.of(auric).orElseThrow().stored().units(), 2, "no refresh while active");
        h.succeed();
    }

    private static ItemStack craft(GameTestHelper h, String pattern) {
        var ingredients = pattern.chars()
                .mapToObj(key -> switch (key) {
                    case '#' -> new ItemStack(ProcessingModule.BONE_PLATE.get());
                    case 'm' -> new ItemStack(ProcessingModule.MEMBRANE_SHEET.get());
                    case 's' -> new ItemStack(Items.STRING);
                    case 'i' -> new ItemStack(Items.IRON_INGOT);
                    case 't' -> new ItemStack(Items.TRIPWIRE_HOOK);
                    default -> ItemStack.EMPTY;
                })
                .toList();
        var input = CraftingInput.of(3, 3, ingredients);
        return h.getLevel()
                .getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, h.getLevel())
                .orElseThrow()
                .value()
                .assemble(input, h.getLevel().registryAccess());
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void eachCraftAwakensAndFusesExactlyOnce(GameTestHelper h) {
        var advancement = TestAdvancements.holder(h, "contact/combat_fusion").value();
        for (String kind : List.of("bow", "crossbow", "shield")) {
            var host = craft(
                    h,
                    switch (kind) {
                        case "bow" -> " #s# s #s";
                        case "crossbow" -> "#i#sts # ";
                        default -> "#m#### # ";
                    });
            TestAdvancements.holder(h, "recipes/dormant_" + kind);
            h.assertValueEqual(host.getMaxDamage(), 12, "dormant wear limit");
            host.setDamageValue(6);
            host.set(DataComponents.CUSTOM_NAME, Component.literal("Thorn"));
            if (kind.equals("crossbow"))
                host.set(
                        DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.SPECTRAL_ARROW)));
            var awakening = recipe(h, "awakening/" + kind);
            var inputs = List.of(host, new ItemStack(EcologyModule.SPORE_CULTURE.get()));
            h.assertTrue(awakening.plan(inputs).isPresent(), "awaken " + kind);
            var living = awakening.resultFor(inputs);
            h.assertValueEqual(work(living), 0, "no practice at birth");
            h.assertValueEqual(living.getMaxDamage(), kind.equals("shield") ? 336 : 256, "living durability");
            h.assertValueEqual(Reserves.fill(living, Biomass.of(99)), Biomass.of(40), "reserve capacity");
            for (boolean iron : List.of(true, false)) {
                String id = (iron ? "iron_" : "auric_") + kind;
                h.assertTrue(advancement.criteria().containsKey(id), "discovery");
                var fusion = recipe(h, "fusion/" + id);
                living.set(
                        EquipmentModule.TOOL_GROWTH.get(),
                        new ToolGrowth(ToolGrowth.REQUIRED - 1, ToolGrowth.Path.LIVING));
                h.assertFalse(fusion.uses(living), "not ready");
                living.set(EquipmentModule.TOOL_GROWTH.get(), READY);
                var supply = List.of(
                        living,
                        new ItemStack(
                                iron ? EquipmentModule.FERROCYTE_PASTE.get() : EquipmentModule.AURIC_MYELIN.get(), 4),
                        new ItemStack(ProcessingModule.FUSION_BINDER.get(), 2));
                h.assertTrue(fusion.plan(supply).isPresent(), "payment");
                var result = fusion.resultFor(supply);
                h.assertValueEqual(result.getMaxDamage(), living.getMaxDamage() * (iron ? 2 : 1), "branch durability");
                h.assertValueEqual(result.getDamageValue(), result.getMaxDamage() / 2, "fractional wear");
                h.assertValueEqual(result.getHoverName(), host.getHoverName(), "name");
                h.assertValueEqual(Reserves.of(result), Reserves.of(living), "biomass");
                if (kind.equals("crossbow"))
                    h.assertValueEqual(
                            result.get(DataComponents.CHARGED_PROJECTILES),
                            host.get(DataComponents.CHARGED_PROJECTILES),
                            "loaded ammo");
                h.assertFalse(result.isRepairable(), "no grid reset");
                for (String branch : List.of("iron_", "auric_"))
                    h.assertFalse(recipe(h, "fusion/" + branch + kind).uses(result), "cannot switch");
            }
        }
        h.succeed();
    }

    @GameTest(
            templateNamespace = "infestusfrontier_tests",
            template = "empty",
            batch = "combat_reload",
            timeoutTicks = 1300)
    public static void loadedCrossbowAndTrainedShieldSurviveChunkReload(GameTestHelper h) {
        var site = Site.of(
                h, TestChunks.Region.BATCH_ORGAN_UNLOAD, 0, 100, new BlockPos(-1, -1, -1), new BlockPos(1, 1, 1));
        site.set(0, 0, 0, Blocks.CHEST);
        var chest = (ChestBlockEntity) site.level().getBlockEntity(site.start());
        var crossbow = recipe(h, "fusion/iron_crossbow").result().copy();
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.SPECTRAL_ARROW)));
        var shield = new ItemStack(EquipmentModule.LIVING_SHIELD.get());
        shield.set(EquipmentModule.TOOL_GROWTH.get(), READY);
        Reserves.fill(shield, Biomass.of(19));
        crossbow.set(EquipmentModule.EVOLUTION.get(), new Lineage("impaler", 0, 2, false, 0, 0));
        chest.setItem(0, crossbow.copy());
        chest.setItem(1, shield.copy());
        site.level().save(null, true, false);
        site.level().setChunkForced(site.chunk().x, site.chunk().z, false);
        h.startSequence()
                .thenWaitUntil(() -> h.assertFalse(site.level().hasChunkAt(site.start()), "unload"))
                .thenExecute(() -> TestChunks.force(site.level(), site.chunk()))
                .thenExecute(() -> {
                    var saved = (ChestBlockEntity) site.level().getBlockEntity(site.start());
                    h.assertTrue(ItemStack.matches(saved.getItem(0), crossbow), "loaded iron crossbow");
                    h.assertTrue(ItemStack.matches(saved.getItem(1), shield), "trained shield");
                    site.release();
                })
                .thenSucceed();
    }
}
