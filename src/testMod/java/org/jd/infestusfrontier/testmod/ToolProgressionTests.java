package org.jd.infestusfrontier.testmod;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.core.equipment.ToolGrowth;
import org.jd.infestusfrontier.core.equipment.ToolGrowth.Path;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.equipment.EquipmentModule;
import org.jd.infestusfrontier.equipment.api.Reserves;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.OrganBatchRecipe;

@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class ToolProgressionTests {
    private ToolProgressionTests() {}

    private static OrganBatchRecipe recipe(GameTestHelper h, String id) {
        return (OrganBatchRecipe) h.getLevel()
                .getRecipeManager()
                .byKey(TestAdvancements.id(id))
                .orElseThrow()
                .value();
    }

    private static ToolGrowth growth(ItemStack tool) {
        return tool.get(EquipmentModule.TOOL_GROWTH.get());
    }

    private static final BlockPos AT = new BlockPos(2, 1, 2);

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void onlySuitableSurvivalWorkTrainsTheToolInHand(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        var pick = new ItemStack(EquipmentModule.LIVING_PICK.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        player.setGameMode(GameType.CREATIVE);
        h.setBlock(AT, Blocks.STONE);
        player.gameMode.destroyBlock(h.absolutePos(AT));
        player.setGameMode(GameType.SURVIVAL);
        for (var block : List.of(Blocks.DIRT, Blocks.DIAMOND_ORE)) {
            h.setBlock(AT, block);
            player.gameMode.destroyBlock(h.absolutePos(AT));
        }
        h.assertValueEqual(growth(pick), ToolGrowth.NEW, "creative, wrong tool and insufficient grade give nothing");
        for (var entry : Map.of(
                        EquipmentModule.LIVING_PICK, Blocks.STONE,
                        EquipmentModule.LIVING_HATCHET, Blocks.OAK_LOG,
                        EquipmentModule.LIVING_SPADE, Blocks.DIRT,
                        EquipmentModule.LIVING_HOE, Blocks.HAY_BLOCK)
                .entrySet()) {
            var tool = new ItemStack(entry.getKey().get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            h.setBlock(AT, entry.getValue());
            h.assertTrue(player.gameMode.destroyBlock(h.absolutePos(AT)), "mine");
            h.assertValueEqual(growth(tool).work(), 1, "suitable " + tool);
        }
        h.assertValueEqual(growth(pick), ToolGrowth.NEW, "the first pick is still untrained");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void transformationsAndLandedHitsTeachTheirTools(GameTestHelper h) {
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        for (var entry : Map.of(
                        EquipmentModule.LIVING_HOE,
                        Blocks.DIRT,
                        EquipmentModule.LIVING_HATCHET,
                        Blocks.OAK_LOG,
                        EquipmentModule.LIVING_SPADE,
                        Blocks.GRASS_BLOCK)
                .entrySet()) {
            var tool = new ItemStack(entry.getKey().get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            h.setBlock(AT, entry.getValue());
            TestPlayers.useCulture(h.getLevel(), player, h.absolutePos(AT));
            h.assertValueEqual(growth(tool).work(), 1, "first transformation " + tool);
            h.setBlock(AT, Blocks.STONE);
            TestPlayers.useCulture(h.getLevel(), player, h.absolutePos(AT));
            h.assertValueEqual(growth(tool).work(), 1, "no action");
        }
        var fang = new ItemStack(EquipmentModule.LIVING_FANG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, fang);
        var prey = h.spawn(EntityType.COW, AT.above());
        player.attack(prey);
        h.assertValueEqual(growth(fang).work(), 1, "landed hit");
        prey.setInvulnerable(true);
        player.attack(prey);
        h.assertValueEqual(growth(fang).work(), 1, "rejected hit");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void allTenFusionsRequirePracticeAndRemainExclusiveThroughGrafting(GameTestHelper h) {
        var advancement = TestAdvancements.holder(h, "contact/tool_fusion").value();
        for (var item : EquipmentModule.LIVING_TOOLS) {
            String name = item.getId().getPath().substring("living_".length());
            var tool = new ItemStack(item.get());
            tool.setDamageValue(128);
            tool.set(DataComponents.CUSTOM_NAME, Component.literal("Flint"));
            Reserves.fill(tool, Biomass.of(15));
            var work = new ToolGrowth(ToolGrowth.REQUIRED - 1, Path.LIVING);
            for (boolean iron : List.of(true, false)) {
                String id = (iron ? "iron_" : "auric_") + name;
                h.assertTrue(advancement.criteria().containsKey(id), "discovers " + id);
                var fusion = recipe(h, "fusion/" + id);
                var supplies = List.of(
                        new ItemStack(
                                iron ? EquipmentModule.FERROCYTE_PASTE.get() : EquipmentModule.AURIC_MYELIN.get(), 4),
                        tool,
                        new ItemStack(ProcessingModule.FUSION_BINDER.get(), 2));
                tool.set(EquipmentModule.TOOL_GROWTH.get(), work);
                h.assertFalse(fusion.uses(tool), "one short");
                tool.set(EquipmentModule.TOOL_GROWTH.get(), work.practice());
                h.assertTrue(fusion.plan(supplies).isPresent(), "ready for " + id);
                var result = fusion.resultFor(supplies);
                h.assertValueEqual(growth(result).path(), iron ? Path.IRON : Path.AURIC, "path");
                h.assertValueEqual(result.getMaxDamage(), iron ? 512 : 256, "durability");
                h.assertValueEqual(result.getDamageValue(), result.getMaxDamage() / 2, "wear");
                h.assertValueEqual(result.getHoverName(), tool.getHoverName(), "name");
                h.assertValueEqual(Reserves.of(result), Reserves.of(tool), "reserve");
                h.assertFalse(result.isRepairable(), "no grid reset");
                for (String branch : List.of("iron_", "auric_"))
                    h.assertFalse(recipe(h, "fusion/" + branch + name).uses(result), "no second fusion");
                if (name.equals("fang")) {
                    for (var entry : result.getAttributeModifiers().modifiers()) {
                        if (entry.attribute().equals(Attributes.ATTACK_DAMAGE))
                            h.assertValueEqual(entry.modifier().amount(), iron ? 5.5 : 3.5, "fang damage");
                        if (entry.attribute().equals(Attributes.ATTACK_SPEED))
                            h.assertValueEqual(entry.modifier().amount(), iron ? -2.4 : -1.6, "fang speed");
                    }
                } else {
                    var block = switch (name) {
                        case "pick" -> Blocks.STONE;
                        case "hatchet" -> Blocks.OAK_LOG;
                        case "spade" -> Blocks.DIRT;
                        default -> Blocks.HAY_BLOCK;
                    };
                    h.assertValueEqual(result.getDestroySpeed(block.defaultBlockState()), iron ? 6f : 10f, "speed");
                    h.assertValueEqual(
                            result.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()),
                            iron && name.equals("pick"),
                            "harvest grade");
                    h.assertFalse(
                            result.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()), "no diamond grade");
                }
                if (name.equals("hoe")) continue;
                var graft = recipe(h, "awakening/" + (name.equals("fang") ? "grasping_" : "contractile_") + name);
                var before = graft.resultFor(List.of(tool));
                h.assertTrue(fusion.uses(before), "grafting kept practice");
                var after = graft.resultFor(List.of(result));
                h.assertTrue(ItemStack.matches(fusion.resultFor(List.of(before)), after), "same in both orders");
                h.assertFalse(graft.uses(after), "no repeat graft");
            }
        }
        h.succeed();
    }

    @GameTest(
            templateNamespace = "infestusfrontier_tests",
            template = "empty",
            batch = "tool_reload",
            timeoutTicks = 3500)
    public static void trainedPickKeepsItsGradeThroughReload(GameTestHelper h) {
        Site site = Site.of(
                h, TestChunks.Region.BATCH_ORGAN_UNLOAD, 0, 100, new BlockPos(-1, -1, -1), new BlockPos(1, 1, 1));
        site.set(0, -1, 0, TestSubstrate.mature());
        site.set(0, 0, 0, ProcessingModule.MUTATION_CHAMBER.get());
        var at = site.start();
        var level = site.level();
        var ports = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP);
        var host = new ItemStack(EquipmentModule.LIVING_PICK.get());
        var player = TestAdvancements.player(h);
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, host);
        for (int i = 0; i < ToolGrowth.REQUIRED; i++) {
            h.setBlock(AT, Blocks.STONE);
            player.gameMode.destroyBlock(h.absolutePos(AT));
        }
        h.assertValueEqual(growth(host).work(), ToolGrowth.REQUIRED, "trained by mining");
        var supplies = List.of(
                host,
                new ItemStack(EquipmentModule.FERROCYTE_PASTE.get(), 4),
                new ItemStack(ProcessingModule.FUSION_BINDER.get(), 2));
        for (int i = 0; i < supplies.size(); i++)
            h.assertTrue(ports.insertItem(i, supplies.get(i).copy(), false).isEmpty(), "accept supply " + i);
        var output = recipe(h, "fusion/iron_pick").resultFor(supplies);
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
                    h.assertTrue(
                            done.output().isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()),
                            "saved harvest grade");
                    site.release();
                })
                .thenSucceed();
    }
}
