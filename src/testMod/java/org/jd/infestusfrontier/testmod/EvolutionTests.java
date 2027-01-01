package org.jd.infestusfrontier.testmod;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;
import org.jd.infestusfrontier.core.equipment.*;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.equipment.*;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.genetics.api.*;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;

@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class EvolutionTests {
    private EvolutionTests() {}

    private static final BlockPos AT = new BlockPos(2, 2, 2);

    private static ServerPlayer user(GameTestHelper h) {
        var p = TestAdvancements.player(h);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absolutePos(AT).getBottomCenter());
        return p;
    }

    private static void seconds(ServerPlayer player, int count) {
        for (int i = 0; i < 20 * count; i++) NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
    }

    private static ItemStack pick() {
        var s = new ItemStack(EquipmentModule.LIVING_PICK.get());
        s.set(EquipmentModule.TOOL_GROWTH.get(), new ToolGrowth(32, ToolGrowth.Path.IRON));
        return s;
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void theFangTradesFrontDamageForBackStrikes(GameTestHelper h) {
        var p = user(h);
        var fang = recipe(h, "fusion/iron_fang").result().copy();
        var line = Lineage.NEW.advance(Evolution.PREDATOR);
        fang.set(EquipmentModule.EVOLUTION.get(), line);
        p.setItemSlot(EquipmentSlot.MAINHAND, fang);
        var cow = h.spawn(net.minecraft.world.entity.EntityType.COW, AT.south(2));
        cow.setNoAi(true);
        for (int i = 0; i < 3; i++) {
            cow.setYRot(i == 0 ? 0 : 180);
            cow.setHealth(10);
            cow.invulnerableTime = 0;
            if (i == 2) fang.set(EquipmentModule.EVOLUTION.get(), line.toggle());
            cow.hurt(p.damageSources().playerAttack(p), 4);
            h.assertValueEqual(cow.getHealth(), i == 0 ? 3f : i == 1 ? 7f : 6f, "back, front, disabled");
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aMetabolicHeartNeedsFuelToHeal(GameTestHelper h) {
        var p = user(h);
        p.setHealth(10);
        var chest = recipe(h, "fusion/iron_thorax").result().copy();
        chest.set(EquipmentModule.EVOLUTION.get(), new Lineage("symbiotic_heart", 0, 0, true, 0, 0));
        p.setItemSlot(EquipmentSlot.CHEST, chest);
        Reserves.fill(chest, Biomass.of(5));
        seconds(p, 2);
        h.assertValueEqual(p.getHealth(), 11f, "one paid pulse");
        h.assertTrue(Reserves.of(chest).orElseThrow().stored().isZero(), "no second pulse");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void eachMutationUsesAnUnambiguousConstruct(GameTestHelper h) {
        var level = h.getLevel();
        var lang = TestAdvancements.lang();
        var all = GeneticConstructRecipe.all(level);
        h.assertValueEqual(all.size(), EquipmentModule.CONSTRUCTS.size() + 3, "all construct recipes");
        for (var n : Evolution.values()) {
            var item = EquipmentModule.CONSTRUCTS.get(n.construct).get();
            var recipe = all.stream()
                    .filter(r -> r.value().result().is(item))
                    .findFirst()
                    .orElseThrow()
                    .value();
            h.assertValueEqual(
                    recipe.species(),
                    n.genes.stream().map(g -> "minecraft:" + g).toList(),
                    n.id);
            var slots = recipe.materials().stream()
                    .map(m -> m.ingredient().getItems()[0].copyWithCount(m.count()))
                    .toList();
            h.assertTrue(
                    GeneticConstructRecipe.matching(level, slots)
                            .orElseThrow()
                            .recipe()
                            .result()
                            .is(item),
                    "selectable " + n.id);
            for (var type : recipe.creatures())
                h.assertTrue(DnaSampleRecipe.forCreature(level, type).isPresent(), "obtainable " + type);
            h.assertTrue(lang.has("evolution.infestusfrontier." + n.id + ".effect"), "effect " + n.id);
        }
        for (var g : Lineage.Graft.values())
            h.assertTrue(EquipmentModule.CONSTRUCTS.containsKey(g.construct), "graft " + g);
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void chamberChecksPracticeAncestryAndPaymentExactlyOnce(GameTestHelper h) {
        var p = user(h);
        var inv = p.getInventory();
        var at = h.absolutePos(AT);
        h.setBlock(AT.below(), TestSubstrate.mature());
        h.setBlock(AT, ProcessingModule.MUTATION_CHAMBER.get());
        var tank = h.getLevel().getCapability(BiomassCapabilities.BLOCK, at, null);
        var s = pick();
        s.setDamageValue(12);
        Reserves.fill(s, Biomass.of(15));
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        for (var n : List.of(Evolution.EXCAVATOR, Evolution.TUNNEL_BORER, Evolution.GALLERY_CUTTER)) {
            int i = n.host.tree().indexOf(n);
            var item = EquipmentModule.CONSTRUCTS.get(n.construct).get();
            inv.add(new ItemStack(item));
            inv.add(new ItemStack(ProcessingModule.FUSION_BINDER.get(), n.stage()));
            tank.insert(Biomass.of(n.cost() - 1), false);
            var menu = new EvolutionMenu(1, inv, at);
            h.assertFalse(menu.clickMenuButton(p, 32 + i), "cannot skip preview");
            h.assertTrue(menu.clickMenuButton(p, i), "inspect");
            h.assertFalse(menu.clickMenuButton(p, 32 + i), "shortfall");
            h.assertValueEqual(inv.countItem(item), 1, "construct not taken");
            tank.insert(Biomass.of(1), false);
            if (n.stage() > 1) {
                menu.clickMenuButton(p, i);
                h.assertFalse(menu.clickMenuButton(p, 32 + i), "practice required");
                var gear = p.getMainHandItem();
                gear.set(
                        EquipmentModule.EVOLUTION.get(),
                        gear.get(EquipmentModule.EVOLUTION.get()).train(n.required()));
            }
            menu.clickMenuButton(p, i);
            h.assertTrue(menu.clickMenuButton(p, 32 + i), "commit " + n);
            h.assertFalse(menu.clickMenuButton(p, 32 + i), "no replay");
            h.assertValueEqual(inv.countItem(item), 0, "construct used");
            h.assertValueEqual(inv.countItem(ProcessingModule.FUSION_BINDER.get()), 0, "binders used");
            h.assertTrue(tank.tank().stored().isZero(), "paid exactly");
            h.assertValueEqual(p.getMainHandItem().getDamageValue(), 12, "wear kept");
            h.assertValueEqual(
                    p.getMainHandItem().get(EquipmentModule.EVOLUTION.get()).node(), n.id, "lineage");
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void galleryCutsOnlyOnePlane(GameTestHelper h) {
        var p = user(h);
        var s = pick();
        s.set(EquipmentModule.EVOLUTION.get(), new Lineage("gallery_cutter", 0, 0, true, 0, 0));
        Reserves.fill(s, Biomass.of(40));
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        var at = AT.south(2);
        p.setYRot(0);
        p.setXRot(0);
        for (var pos : BlockPos.betweenClosed(at.offset(-1, -1, 0), at.offset(1, 1, 1))) h.setBlock(pos, Blocks.STONE);
        p.gameMode.destroyBlock(h.absolutePos(at));
        for (int i = -1; i <= 1; i++)
            for (int j = -1; j <= 1; j++) {
                h.assertBlockPresent(Blocks.AIR, at.offset(i, j, 0));
                h.assertBlockPresent(Blocks.STONE, at.offset(i, j, 1));
            }
        h.assertValueEqual(Reserves.of(s).orElseThrow().stored(), Biomass.of(24), "eight paid extras");
        h.assertValueEqual(s.getDamageValue(), 9, "nine real breaks");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void equippedStarvationCanKillAndRotates(GameTestHelper h) {
        var p = user(h);
        for (int i = 0; i < 65; i++) p.tick();
        var a = pick();
        var b = pick();
        a.setDamageValue(8);
        b.setDamageValue(8);
        p.setItemSlot(EquipmentSlot.MAINHAND, a);
        p.setItemSlot(EquipmentSlot.OFFHAND, b);
        p.setHealth(10);
        seconds(p, 1);
        h.assertValueEqual(p.getHealth(), 9f, "one shared bite");
        seconds(p, 1);
        h.assertValueEqual(a.getDamageValue(), 4, "first repaired");
        h.assertValueEqual(b.getDamageValue(), 4, "second repaired");
        h.assertTrue(Reserves.of(b).orElseThrow().stored().isZero(), "no blood stored");
        p.setHealth(1);
        seconds(p, 1);
        h.assertTrue(p.isDeadOrDying(), "lethal");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void collapsedGearPausesInStorageAndDiesAfterThreeFailures(GameTestHelper h) {
        var p = user(h);
        p.setInvulnerable(true);
        var s = pick();
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        s.hurtAndBreak(999, p, EquipmentSlot.MAINHAND);
        h.assertFalse(s.isEmpty(), "last chance");
        seconds(p, 1);
        h.assertValueEqual(s.get(EquipmentModule.EVOLUTION.get()).failures(), 1, "first failure");
        p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        p.getInventory().setItem(4, s);
        seconds(p, 5);
        h.assertValueEqual(s.get(EquipmentModule.EVOLUTION.get()).failures(), 1, "storage paused");
        p.getInventory().setItem(4, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        seconds(p, 1);
        h.assertValueEqual(s.get(EquipmentModule.EVOLUTION.get()).failures(), 2, "second failure");
        Reserves.fill(s, Biomass.of(4));
        seconds(p, 1);
        h.assertValueEqual(s.get(EquipmentModule.EVOLUTION.get()).failures(), 0, "refueled");
        s.hurtAndBreak(999, p, EquipmentSlot.MAINHAND);
        seconds(p, 3);
        h.assertFalse(p.getMainHandItem().is(EquipmentModule.LIVING_PICK.get()), "permanent loss");
        h.assertValueEqual(
                p.getInventory().countItem(org.jd.infestusfrontier.ecology.EcologyModule.DEAD_TISSUE.get()),
                1,
                "one carcass");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_restart", template = "empty")
    public static void storedSpecialtySurvivesTheRestart(GameTestHelper h) {
        var level = h.getLevel();
        var pos = new BlockPos(337200, 100, 473600);
        var expected = pick();
        expected.set(
                EquipmentModule.EVOLUTION.get(),
                Lineage.NEW
                        .advance(Evolution.EXCAVATOR)
                        .advance(Evolution.TUNNEL_BORER)
                        .train(13)
                        .graft(Lineage.Graft.TENDRIL)
                        .failed(2)
                        .toggle());
        expected.setDamageValue(expected.getMaxDamage() - 1);
        expected.set(EquipmentModule.MEAL.get(), 613);
        if ("before".equals(System.getProperty("infestusfrontier.restart.phase"))) {
            level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            ((net.minecraft.world.Container) level.getBlockEntity(pos)).setItem(0, expected);
        } else {
            var stored = ((net.minecraft.world.Container) level.getBlockEntity(pos)).getItem(0);
            h.assertTrue(
                    ItemStack.matches(stored, expected),
                    "ancestry, practice, graft, pause, digestion and collapse persist");
        }
        h.succeed();
    }

    private static org.jd.infestusfrontier.processing.api.OrganBatchRecipe recipe(GameTestHelper h, String path) {
        return (org.jd.infestusfrontier.processing.api.OrganBatchRecipe) h.getLevel()
                .getRecipeManager()
                .byKey(TestAdvancements.id(path))
                .orElseThrow()
                .value();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void graftBudgetAndReinforcedRestoration(GameTestHelper h) {
        var s = pick();
        var first = Lineage.NEW.graft(Lineage.Graft.EFFICIENCY);
        s.set(EquipmentModule.EVOLUTION.get(), first);
        var old = recipe(h, "awakening/contractile_pick");
        h.assertTrue(old.uses(s), "last slot available");
        s.set(EquipmentModule.EVOLUTION.get(), first.graft(Lineage.Graft.SAC));
        h.assertFalse(old.uses(s), "iron full before Cradle");
        var hood = new ItemStack(EquipmentModule.AWAKENED_HOOD.get());
        hood.set(EquipmentModule.FRAME.get(), ArmorFrame.IRON);
        int previous = hood.getMaxDamage();
        hood.set(EquipmentModule.EVOLUTION.get(), first.graft(Lineage.Graft.REINFORCEMENT));
        h.assertFalse(recipe(h, "awakening/healing_hood").uses(hood), "full armor refuses membrane");
        hood.setDamageValue(previous - 1);
        var restore = recipe(h, "fusion/restore_hood");
        h.assertFalse(restore.uses(hood), "old max no longer collapsed");
        hood.setDamageValue(hood.getMaxDamage() - 1);
        h.assertTrue(restore.uses(hood), "reinforced collapse");
        var restored = restore.resultFor(List.of(hood));
        h.assertValueEqual(
                restored.get(EquipmentModule.EVOLUTION.get()),
                hood.get(EquipmentModule.EVOLUTION.get()),
                "preserve anatomy");
        h.assertFalse(restored.isDamaged(), "restored");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void everyLivingHostCanReachEachNodeOnBothFrames(GameTestHelper h) {
        var p = user(h);
        var inv = p.getInventory();
        var at = h.absolutePos(AT);
        h.setBlock(AT.below(), TestSubstrate.mature());
        h.setBlock(AT, ProcessingModule.MUTATION_CHAMBER.get());
        var tank = h.getLevel().getCapability(BiomassCapabilities.BLOCK, at, null);
        var start = System.nanoTime();
        for (String material : List.of("iron", "auric"))
            for (var host : Evolution.Host.values()) {
                var frame = recipe(h, "fusion/" + material + "_" + host.name().toLowerCase(Locale.ROOT))
                        .result()
                        .copy();
                if (host.armor())
                    frame.set(EquipmentModule.LEARNING.get(), new ArmorLearning(3 * ArmorLearning.POINT, 0));
                for (var n : host.tree()) {
                    var s = frame.copy();
                    if (n.parent.isPresent())
                        s.set(
                                EquipmentModule.EVOLUTION.get(),
                                new Lineage(n.parent.orElseThrow().id, n.required(), 0, true, 0, 0));
                    p.setItemSlot(EquipmentSlot.MAINHAND, s);
                    inv.add(new ItemStack(
                            EquipmentModule.CONSTRUCTS.get(n.construct).get()));
                    inv.add(new ItemStack(ProcessingModule.FUSION_BINDER.get(), n.stage()));
                    tank.insert(Biomass.of(n.cost()), false);
                    int i = host.tree().indexOf(n);
                    var menu = new EvolutionMenu(1, inv, at);
                    h.assertTrue(menu.clickMenuButton(p, i) && menu.clickMenuButton(p, i + 32), material + " " + n.id);
                    var out = p.getMainHandItem();
                    h.assertValueEqual(out.get(EquipmentModule.EVOLUTION.get()).current(), Optional.of(n), "paid node");
                    h.assertTrue(tank.tank().stored().isZero(), "fuel conserved");
                    h.assertTrue(out.getMaxDamage() > 0, "functional");
                    out.getAttributeModifiers();
                }
            }
        com.mojang.logging.LogUtils.getLogger()
                .info("504 equipment mutations in {} ms", (System.nanoTime() - start) / 1_000_000);
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void carriedBucketFeedsTendrilWithoutMintingFuel(GameTestHelper h) {
        var p = user(h);
        var s = pick();
        s.set(EquipmentModule.EVOLUTION.get(), Lineage.NEW.graft(Lineage.Graft.TENDRIL));
        s.setDamageValue(10);
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        p.getInventory().add(new ItemStack(org.jd.infestusfrontier.storage.StorageModule.BIOMASS_BUCKET.get()));
        s.set(EquipmentModule.MEAL.get(), 1);
        float before = p.getHealth();
        seconds(p, 2);
        h.assertValueEqual(s.getDamageValue(), 2, "four per second");
        h.assertValueEqual(s.get(EquipmentModule.MEAL.get()), 993, "finish old meal before new bucket");
        h.assertValueEqual(p.getHealth(), before, "no bite between meals");
        h.assertValueEqual(p.getInventory().countItem(net.minecraft.world.item.Items.BUCKET), 1, "one empty bucket");
        h.assertTrue(Reserves.of(s).orElseThrow().stored().isZero(), "no excess");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void foresterPrunesAndCoppiceLeavesTheStump(GameTestHelper h) {
        var p = user(h);
        var s = recipe(h, "fusion/iron_hatchet").result().copy();
        s.set(EquipmentModule.EVOLUTION.get(), new Lineage("forester", 0, 0, true, 0, 0));
        Reserves.fill(s, Biomass.of(40));
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        h.setBlock(AT, Blocks.OAK_LEAVES);
        h.setBlock(AT.above(), Blocks.OAK_LEAVES);
        p.gameMode.destroyBlock(h.absolutePos(AT));
        h.assertBlockPresent(Blocks.AIR, AT.above());
        s.set(EquipmentModule.EVOLUTION.get(), new Lineage("coppice_keeper", 0, 0, true, 0, 0));
        h.setBlock(AT, Blocks.OAK_LOG);
        h.setBlock(AT.above(), Blocks.OAK_LOG);
        TestPlayers.use(h, p, AT, Direction.UP);
        h.assertBlockPresent(Blocks.OAK_LOG, AT);
        h.assertBlockPresent(Blocks.AIR, AT.above());
        h.succeed();
    }
}
