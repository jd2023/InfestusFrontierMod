package org.jd.infestusfrontier.testmod;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.core.equipment.ArmorFrame;
import org.jd.infestusfrontier.core.equipment.ArmorLearning;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.equipment.EquipmentModule;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.OrganBatchRecipe;
import org.jd.infestusfrontier.storage.StorageModule;

@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class ArmorProgressionTests {
    private ArmorProgressionTests() {}

    private static OrganBatchRecipe recipe(GameTestHelper h, String id) {
        return (OrganBatchRecipe) h.getLevel()
                .getRecipeManager()
                .byKey(TestAdvancements.id(id))
                .orElseThrow()
                .value();
    }

    private static ItemStack veteran(ArmorItem item) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() / 2);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Veteran"));
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(123456, true));
        stack.set(EquipmentModule.LEARNING.get(), new ArmorLearning(15000, 320));
        Reserves.fill(stack, Biomass.of(17));
        return stack;
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bothBranchesKeepEachPiecesOwnHistory(GameTestHelper h) {
        for (var item : List.of(
                EquipmentModule.AWAKENED_HOOD,
                EquipmentModule.AWAKENED_THORAX,
                EquipmentModule.AWAKENED_LEGWRAPS,
                EquipmentModule.AWAKENED_TREADS)) {
            var piece = item.getId().getPath().substring("awakened_".length());
            var base = veteran(item.get());
            var graft = recipe(h, "awakening/healing_" + piece);
            var inputs = List.of(base, new ItemStack(EquipmentModule.HEALING_GRAFT.get()));
            h.assertTrue(graft.plan(inputs).isPresent(), "membrane fits");
            var healed = graft.resultFor(inputs);
            h.assertFalse(graft.uses(healed), "cannot graft twice");
            for (var frame : List.of(ArmorFrame.IRON, ArmorFrame.AURIC)) {
                boolean iron = frame == ArmorFrame.IRON;
                var fusion = recipe(h, "fusion/" + (iron ? "iron_" : "auric_") + piece);
                var medium = new ItemStack(
                        iron ? EquipmentModule.FERROCYTE_PASTE.get() : EquipmentModule.AURIC_MYELIN.get(), 4);
                var binder = new ItemStack(ProcessingModule.FUSION_BINDER.get(), 2);
                binder.set(DataComponents.CUSTOM_NAME, Component.literal("Reagent"));
                var supply = List.of(binder, medium, healed);
                h.assertTrue(fusion.plan(supply).isPresent(), "matching parent and payment");
                h.assertFalse(
                        fusion.plan(List.of(medium.copyWithCount(3), healed, binder))
                                .isPresent(),
                        "four doses required");
                var result = fusion.resultFor(supply);
                h.assertValueEqual(result.get(EquipmentModule.FRAME.get()), frame, "new frame");
                h.assertValueEqual(
                        result.getMaxDamage(), item.get().getType().getDurability(iron ? 16 : 12), "durability");
                h.assertValueEqual(result.getDamageValue(), result.getMaxDamage() / 2, "fraction of wear");
                for (var type : List.of(
                        DataComponents.DYED_COLOR,
                        DataComponents.CUSTOM_NAME,
                        EquipmentModule.LEARNING.get(),
                        EquipmentModule.RESERVE.get(),
                        EquipmentModule.HEALING.get()))
                    h.assertValueEqual(result.get(type), healed.get(type), "keeps " + type);
                for (String other : List.of("iron_", "auric_"))
                    h.assertFalse(recipe(h, "fusion/" + other + piece).uses(result), "permanent branch");
                var laterGraft =
                        graft.resultFor(List.of(fusion.resultFor(List.of(base, medium, binder)), inputs.getLast()));
                h.assertTrue(ItemStack.matches(laterGraft, result), "graft order does not change equipment");
                double armor = result.getAttributeModifiers().modifiers().stream()
                        .filter(modifier -> modifier.attribute().equals(Attributes.ARMOR))
                        .findFirst()
                        .orElseThrow()
                        .modifier()
                        .amount();
                h.assertTrue(armor > 0, "frame protects");
                result.hurtAndBreak(9999, h.getLevel(), null, ignored -> h.fail("lineage broke"));
                h.assertTrue(result.getAttributeModifiers().modifiers().isEmpty(), "collapsed piece gives nothing");
                var restore = recipe(h, "fusion/restore_" + piece);
                h.assertTrue(restore.uses(result), "restore accepts collapsed equipment");
                var restored = restore.resultFor(List.of(result));
                h.assertFalse(restored.isDamaged(), "restored");
                h.assertValueEqual(restored.get(EquipmentModule.FRAME.get()), frame, "restored frame");
                h.assertFalse(restore.uses(restored), "no second restoration");
            }
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void damageTeachesOnlyThePieceThatProtectsAgainstIt(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        var hood = new ItemStack(EquipmentModule.AWAKENED_HOOD.get());
        var chest = new ItemStack(EquipmentModule.AWAKENED_THORAX.get());
        var boots = new ItemStack(EquipmentModule.AWAKENED_TREADS.get());
        player.setItemSlot(EquipmentSlot.HEAD, hood);
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        var damage = player.damageSources();
        for (var source :
                List.of(damage.drown(), damage.inWall(), damage.campfire(), damage.hotFloor(), damage.lava())) {
            NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(player, new DamageContainer(source, 2f)));
        }
        for (int i = 0; i < ArmorLearning.WINDOW; i++) NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertValueEqual(
                hood.get(EquipmentModule.LEARNING.get()), new ArmorLearning(600, 0), "drowning and suffocation");
        h.assertValueEqual(boots.get(EquipmentModule.LEARNING.get()), new ArmorLearning(600, 0), "contact");
        h.assertValueEqual(
                chest.get(EquipmentModule.LEARNING.get()), new ArmorLearning(0, 300), "only lava counts toward fire");
        chest.set(EquipmentModule.LEARNING.get(), new ArmorLearning(0, 25 * ArmorLearning.POINT));
        var event =
                NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(player, new DamageContainer(damage.onFire(), 10)));
        h.assertValueEqual(event.getNewDamage(), 9.7f, "three percent residual reduction");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void legwrapsCountEachGroundedSprintDelta(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        var legs = new ItemStack(EquipmentModule.AWAKENED_LEGWRAPS.get());
        player.setItemSlot(EquipmentSlot.LEGS, legs);
        player.setOnGround(true);
        player.setSprinting(true);
        for (int i = 0; i < ArmorLearning.WINDOW; i++) {
            player.checkMovementStatistics(0.25, 0, 0);
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        }
        h.assertValueEqual(learning(legs), ArmorLearning.POINT, "150 m of ordinary sprint events");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void suppliedBowlWaitsForTheWholeGraft(GameTestHelper h) {
        BlockPos bowl = new BlockPos(2, 2, 2);
        h.setBlock(bowl.below(), TestSubstrate.mature());
        h.setBlock(bowl, ProcessingModule.CULTURE_BOWL.get());
        BatchOrgans.load(h, bowl, StorageModule.BIOMASS_BUCKET.get(), 1);
        BatchOrgans.load(h, bowl, ProcessingModule.MEMBRANE_SHEET.get(), 1);
        BatchOrgans.load(h, bowl, ProcessingModule.FUSION_BINDER.get(), 1);
        h.runAfterDelay(2, () -> {
            h.assertTrue(BatchOrgans.contents(h, bowl).batch().isEmpty(), "no competing recipe starts");
            BatchOrgans.load(h, bowl, ProcessingModule.ELASTIC_GEL.get(), 1);
            h.succeedWhen(() -> h.assertTrue(
                    BatchOrgans.contents(h, bowl)
                            .batch()
                            .map(b -> b.results().getFirst().is(EquipmentModule.HEALING_GRAFT.get()))
                            .orElse(false),
                    "graft reserved"));
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void onlyACompleteSuitCanPoolHealingFuel(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        var chest = new ItemStack(EquipmentModule.AWAKENED_THORAX.get());
        chest.setDamageValue(3);
        chest.set(EquipmentModule.HEALING.get(), true);
        var hood = new ItemStack(EquipmentModule.AWAKENED_HOOD.get());
        Reserves.fill(hood, Biomass.of(1));
        Reserves.fill(chest, Biomass.of(1));
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.setItemSlot(EquipmentSlot.HEAD, hood);
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(EquipmentModule.AWAKENED_TREADS.get()));
        for (int i = 0; i < 200; i++) NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertValueEqual(chest.getDamageValue(), 3, "partial suit cannot borrow");
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(EquipmentModule.AWAKENED_LEGWRAPS.get()));
        for (int i = 0; i < 200; i++) NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertValueEqual(chest.getDamageValue(), 2, "full suit repairs");
        for (var piece : List.of(hood, chest))
            h.assertTrue(Reserves.of(piece).orElseThrow().stored().isZero(), "both reserves charged");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void finalShiftClickedDoseStartsTheWaitingChamber(GameTestHelper h) {
        BlockPos at = new BlockPos(2, 2, 2);
        h.setBlock(at.below(), TestSubstrate.mature());
        h.setBlock(at, ProcessingModule.MUTATION_CHAMBER.get());
        BatchOrgans.load(h, at, EquipmentModule.AWAKENED_HOOD.get(), 1);
        BatchOrgans.load(h, at, EquipmentModule.FERROCYTE_PASTE.get(), 3);
        BatchOrgans.load(h, at, ProcessingModule.FUSION_BINDER.get(), 2);
        for (int i = 0; i < 4; i++) BatchOrgans.load(h, at, StorageModule.BIOMASS_BUCKET.get(), 1);
        var player = TestPlayers.holding(h, GameType.SURVIVAL, EquipmentModule.FERROCYTE_PASTE.get(), 1);
        var menu = BatchOrgans.menu(h, at, player);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    h.assertTrue(BatchOrgans.contents(h, at).batch().isEmpty(), "still one dose short");
                    menu.clicked(menu.slots.size() - 9, 0, ClickType.QUICK_MOVE, player);
                    h.assertTrue(player.getMainHandItem().isEmpty(), "dose moved");
                })
                .thenWaitUntil(
                        () -> h.assertTrue(BatchOrgans.contents(h, at).batch().isPresent(), "fusion starts"))
                .thenSucceed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void wornTreadsLearnAndHealFromTheirOwnReserve(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        ItemStack boots = new ItemStack(EquipmentModule.AWAKENED_TREADS.get());
        boots.setDamageValue(6);
        boots.set(EquipmentModule.HEALING.get(), true);
        Reserves.fill(boots, Biomass.of(2));
        player.setItemSlot(EquipmentSlot.FEET, boots);
        NeoForge.EVENT_BUS.post(new LivingFallEvent(player, 15, 1));
        for (int i = 0; i < ArmorLearning.WINDOW; i++) NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertValueEqual(
                boots.get(EquipmentModule.LEARNING.get()),
                new ArmorLearning(0, 600),
                "12 excess metres earn one point");
        h.assertValueEqual(boots.getDamageValue(), 5, "one repair, then dry");
        h.assertTrue(Reserves.of(boots).orElseThrow().stored().isZero(), "repair paid");
        boots.set(EquipmentModule.LEARNING.get(), new ArmorLearning(0, 15000));
        h.assertValueEqual(
                NeoForge.EVENT_BUS.post(new LivingFallEvent(player, 6, 1)).getDistance(), 6f, "no free absorption");
        Reserves.fill(boots, Biomass.of(1));
        h.assertValueEqual(
                NeoForge.EVENT_BUS.post(new LivingFallEvent(player, 6, 1)).getDistance(), 5.5f, "learned absorption");
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        player.setItemSlot(EquipmentSlot.FEET, boots);
        for (int i = 0; i < ArmorLearning.WINDOW; i++) NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        h.assertValueEqual(learning(boots), 15000, "removal discarded unsettled falls");
        h.succeed();
    }

    private static int learning(ItemStack stack) {
        return stack.getOrDefault(EquipmentModule.LEARNING.get(), ArmorLearning.EMPTY)
                .second();
    }

    @GameTest(
            templateNamespace = "infestusfrontier_tests",
            template = "empty",
            batch = "armor_reload",
            timeoutTicks = 3500)
    public static void paidFusionSurvivesChunkUnloadOnce(GameTestHelper h) {
        Site site = Site.of(
                h, TestChunks.Region.BATCH_ORGAN_UNLOAD, 0, 100, new BlockPos(-1, -1, -1), new BlockPos(1, 1, 1));
        site.set(0, -1, 0, TestSubstrate.mature());
        site.set(0, 0, 0, ProcessingModule.MUTATION_CHAMBER.get());
        var at = site.start();
        var level = site.level();
        var ports = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP);
        var host = veteran(EquipmentModule.AWAKENED_THORAX.get());
        var supplies = List.of(
                host,
                new ItemStack(EquipmentModule.AURIC_MYELIN.get(), 4),
                new ItemStack(ProcessingModule.FUSION_BINDER.get(), 2));
        for (int i = 0; i < supplies.size(); i++)
            h.assertTrue(ports.insertItem(i, supplies.get(i).copy(), false).isEmpty(), "accept supply " + i);
        var output = recipe(h, "fusion/auric_thorax").resultFor(supplies);
        site.feed(BlockPos.ZERO, 3999);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    var before = BatchOrgans.contentsAt(h, at);
                    h.assertTrue(
                            before.batch().isEmpty() && ItemStack.listMatches(before.ingredients(), supplies),
                            "one BU short takes nothing");
                    site.feed(BlockPos.ZERO, 1);
                })
                .thenWaitUntil(
                        () -> h.assertTrue(BatchOrgans.contentsAt(h, at).batch().isPresent(), "batch reserved"))
                .thenExecute(() -> {
                    var paid = BatchOrgans.contentsAt(h, at);
                    h.assertTrue(
                            paid.biomass().stored().isZero()
                                    && paid.ingredients().stream().allMatch(ItemStack::isEmpty),
                            "all paid");
                    h.assertValueEqual(paid.batch().orElseThrow().batch().ticksRequired(), 2400, "two minutes");
                    level.save(null, true, false);
                    level.setChunkForced(site.chunk().x, site.chunk().z, false);
                })
                .thenWaitUntil(() -> h.assertFalse(level.hasChunkAt(at), "chunk unloaded"))
                .thenExecute(() -> TestChunks.force(level, site.chunk()))
                .thenWaitUntil(() -> h.assertTrue(
                        ItemStack.matches(BatchOrgans.contentsAt(h, at).output(), output),
                        "saved pending item completed"))
                .thenExecute(() -> {
                    var done = BatchOrgans.contentsAt(h, at);
                    h.assertValueEqual(done.history().completedBatches(), 1, "exactly one upgrade");
                    site.release();
                })
                .thenSucceed();
    }
}
