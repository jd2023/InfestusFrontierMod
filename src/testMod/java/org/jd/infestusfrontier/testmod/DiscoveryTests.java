package org.jd.infestusfrontier.testmod;

import com.klikli_dev.modonomicon.book.conditions.BookOrCondition;
import com.klikli_dev.modonomicon.data.BookDataManager;
import com.klikli_dev.modonomicon.registry.DataComponentRegistry;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.discovery.PendingCredits;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.integration.modonomicon.OrganBatchPage;
import org.jd.infestusfrontier.integration.modonomicon.OrganGrowthPage;
import org.jd.infestusfrontier.processing.api.OrganBatchCompletedEvent;
import org.jd.infestusfrontier.storage.StorageModule;
import org.jd.infestusfrontier.storage.api.BiomassBucketEvent;

/** The Waking Genome guide: its advancements, its recipe and its book data. */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class DiscoveryTests {
    private static final ResourceLocation BOOK = id("the_waking_genome");

    private static final BlockPos SAC = new BlockPos(1, 2, 1);

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("infestusfrontier", path);
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void advancementsLoad(GameTestHelper h) {
        for (String path : List.of("contact/root", "contact/a_culture_in_your_hand", "contact/living_substrate")) {
            AdvancementHolder holder =
                    h.getLevel().getServer().getAdvancements().get(id(path));
            h.assertTrue(holder != null, "advancement " + path + " loaded");
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void cultureAdvancementHasInventoryCriterion(GameTestHelper h) {
        AdvancementHolder holder = h.getLevel().getServer().getAdvancements().get(id("contact/a_culture_in_your_hand"));
        h.assertTrue(holder != null, "advancement loaded");
        h.assertTrue(holder.value().criteria().containsKey("has_culture"), "criterion has_culture present");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bookRecipeResolves(GameTestHelper h) {
        List<ItemStack> inputs = List.of(new ItemStack(Items.BOOK), new ItemStack(EcologyModule.SPORE_CULTURE.get()));
        var recipe = h.getLevel()
                .getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 1, inputs), h.getLevel());
        h.assertTrue(recipe.isPresent(), "recipe present");
        ItemStack result = recipe.get()
                .value()
                .assemble(CraftingInput.of(2, 1, inputs), h.getLevel().registryAccess());
        h.assertTrue(
                BuiltInRegistries.ITEM.getKey(result.getItem()).toString().equals("modonomicon:modonomicon"),
                "result is modonomicon:modonomicon");
        h.assertTrue(BOOK.equals(result.get(DataComponentRegistry.BOOK_ID.get())), "book_id is the_waking_genome");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bookLoads(GameTestHelper h) {
        h.assertTrue(BookDataManager.get().getBooks().containsKey(BOOK), "book known to BookDataManager");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void workshopEntriesLoad(GameTestHelper h) {
        var book = BookDataManager.get().getBook(BOOK);
        h.assertTrue(book != null, "book known to BookDataManager");
        var category = book.getCategory(id("contact"));
        h.assertTrue(category != null, "category contact loaded");
        for (String entry : List.of(
                "organ_bud",
                "digestive_sac",
                "biomass_bladder",
                "biomass_bucket",
                "culture_bowl",
                "membrane_rack",
                "bone_loom",
                "awakening_cradle",
                "bio_furnace",
                "leaching_pod",
                "tunnel_root",
                "dna_bank",
                "genetic_constructs",
                "dormant_pieces",
                "living_tools",
                "tool_fusion",
                "living_fang",
                "living_arms",
                "speak_to_an_organ",
                "surgical_blade",
                "living_wall",
                "openings")) {
            h.assertTrue(category.getEntries().containsKey(id("contact/" + entry)), "entry " + entry + " loaded");
        }
        var circulation = book.getCategory(id("circulation"));
        h.assertTrue(circulation != null, "category circulation loaded");
        for (String entry : List.of(
                "activation_cyst",
                "biomass_vein",
                "item_vein",
                "fluid_vein",
                "vascular_junction",
                "mouth",
                "cultivation_tissue",
                "seed_pouch",
                "planting_proboscis",
                "harvest_corolla",
                "compost_gland",
                "feeding_lobe",
                "yield_lobe",
                "sensor_polyp",
                "fuel_papilla",
                "filter_valve",
                "reservoir_cell",
                "item_capsule",
                "septum_crossing",
                "vascular_stitch",
                "spine_sentry",
                "aerocyte_bloom",
                "mineral_gizzard",
                "washing_kidney",
                "mixed_craw",
                "larder",
                "shaping_palm",
                "iron_bars_factory",
                "fracture_jaw",
                "surveyed_mine",
                "descending_rootstock",
                "mining_galleries"))
            h.assertTrue(
                    circulation.getEntries().containsKey(id("circulation/" + entry)), "entry " + entry + " loaded");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bowlEntryShowsItsBatchRecipes(GameTestHelper h) {
        var entry = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("contact"))
                .getEntries()
                .get(id("contact/culture_bowl"));
        h.assertTrue(entry != null, "entry loaded");
        List<ResourceLocation> recipes = entry.getPages().stream()
                .filter(page -> page instanceof OrganBatchPage)
                .map(page -> ((OrganBatchPage) page).getRecipeId1())
                .toList();
        h.assertValueEqual(
                recipes,
                List.of(id("culturing/spore_culture"), id("culturing/organ_bud")),
                "one page per batch recipe");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void organEntriesTeachGrowingFromABud(GameTestHelper h) {
        var entries =
                BookDataManager.get().getBook(BOOK).getCategory(id("contact")).getEntries();
        for (String organ : List.of(
                "digestive_sac",
                "biomass_bladder",
                "culture_bowl",
                "membrane_rack",
                "bone_loom",
                "bio_furnace",
                "awakening_cradle",
                "leaching_pod")) {
            var entry = entries.get(id("contact/" + organ));
            h.assertTrue(entry != null, organ + " entry loaded");
            List<ResourceLocation> shown = entry.getPages().stream()
                    .filter(page -> page instanceof OrganGrowthPage)
                    .map(page -> ((OrganGrowthPage) page).getRecipeId1())
                    .toList();
            h.assertValueEqual(shown, List.of(id("growth/" + organ)), organ + " shows how it grows");
            h.assertTrue(
                    entry.getPages().stream()
                            .noneMatch(page ->
                                    page instanceof com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage),
                    organ + " is not crafted");
            h.assertTrue(
                    h.getLevel().getRecipeManager().byKey(id("growth/" + organ)).isPresent(),
                    "the growth shown exists: " + organ);
        }
        for (var batch : java.util.Map.of(
                        "membrane_rack", "preparing/membrane_sheet",
                        "bone_loom", "preparing/bone_plate",
                        "awakening_cradle", "awakening/thorax")
                .entrySet()) {
            List<ResourceLocation> batches = entries.get(id("contact/" + batch.getKey())).getPages().stream()
                    .filter(page -> page instanceof OrganBatchPage)
                    .map(page -> ((OrganBatchPage) page).getRecipeId1())
                    .toList();
            h.assertTrue(
                    batches.contains(id(batch.getValue())), batch.getKey() + " still shows its first production batch");
        }
        List<ResourceLocation> budShows = entries.get(id("contact/organ_bud")).getPages().stream()
                .filter(page -> page instanceof OrganGrowthPage)
                .map(page -> ((OrganGrowthPage) page).getRecipeId1())
                .toList();
        h.assertValueEqual(
                budShows,
                List.of(
                        id("growth/digestive_sac"),
                        id("growth/biomass_bladder"),
                        id("growth/culture_bowl"),
                        id("growth/membrane_rack"),
                        id("growth/bone_loom"),
                        id("growth/awakening_cradle"),
                        id("growth/bio_furnace"),
                        id("growth/leaching_pod"),
                        id("growth/tunnel_root")),
                "the Bud entry shows every growth");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void kidneyEntryShowsEveryWashTheSettleAndTheCrafts(GameTestHelper h) {
        var entry = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("circulation"))
                .getEntries()
                .get(id("circulation/washing_kidney"));
        h.assertTrue(entry != null, "entry loaded");
        List<ResourceLocation> shown = new java.util.ArrayList<>();
        for (var page : entry.getPages())
            if (page instanceof OrganBatchPage batch) {
                shown.add(batch.getRecipeId1());
                if (batch.getRecipeId2() != null) shown.add(batch.getRecipeId2());
            }
        h.assertValueEqual(
                shown,
                List.of(id("washing/iron"), id("washing/gold"), id("washing/copper"), id("settling")),
                "one recipe shown for every wash and the settle");
        for (ResourceLocation recipe : shown)
            h.assertTrue(
                    h.getLevel().getRecipeManager().byKey(recipe).isPresent(), "the shown recipe exists: " + recipe);
        h.assertTrue(
                entry.getPages().stream()
                        .anyMatch(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage),
                "and the craft that makes the Kidney");
        h.assertTrue(entry.getCondition() instanceof BookOrCondition, "the Kidney unlocks by the Gizzard or by item");
        h.succeed();
    }

    /** The stem's recipe is shown, as data, by the Infected Timber entry and by the Item Capsule entry. */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bothStemEntriesShowTheDataDrivenStemRecipe(GameTestHelper h) {
        h.assertTrue(h.getLevel().getRecipeManager().byKey(id("capsule_stem")).isPresent(), "the recipe exists");
        for (var location : List.of(id("contact/infected_timber"), id("circulation/item_capsule"))) {
            var category = BookDataManager.get()
                    .getBook(BOOK)
                    .getCategory(id(location.getPath().split("/")[0]));
            var entry = category.getEntries().get(location);
            h.assertTrue(entry != null, location + " loaded");
            var recipes = entry.getPages().stream()
                    .filter(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage)
                    .map(page -> ((com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage) page).getRecipeId1())
                    .toList();
            h.assertValueEqual(recipes, List.of(id("capsule_stem")), location + " shows the Capsule Stem recipe");
        }
        h.succeed();
    }

    /** The Infected Timber entry opens on its plate, a living oak beside the same tree infected, before its text. */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void theInfectedTimberEntryOpensOnItsGrovePlate(GameTestHelper h) {
        var entry = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("contact"))
                .getEntries()
                .get(id("contact/infected_timber"));
        h.assertTrue(entry != null, "entry loaded");
        h.assertTrue(
                entry.getPages().get(0) instanceof com.klikli_dev.modonomicon.book.page.BookImagePage,
                "the first page is the plate");
        h.assertTrue(
                Files.isRegularFile(net.neoforged.fml.ModList.get()
                        .getModFileById("infestusfrontier")
                        .getFile()
                        .findResource("assets", "infestusfrontier", "textures", "book", "infected_timber_grove.png")),
                "the plate ships");
        h.assertValueEqual(entry.getPages().size(), 10, "the plate and nine pages of text and recipe");
        h.succeed();
    }

    /** Holding an Infected Log, the missing part, reveals the stem recipe in the recipe book. */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void theStemRecipeUnlocksWithTheInfectedLog(GameTestHelper h) {
        AdvancementHolder holder = h.getLevel().getServer().getAdvancements().get(id("recipes/capsule_stem"));
        h.assertTrue(holder != null, "the recipe advancement loads");
        var trigger = (net.minecraft.advancements.critereon.InventoryChangeTrigger.TriggerInstance)
                holder.value().criteria().get("has_input").triggerInstance();
        h.assertValueEqual(trigger.items().size(), 1, "one item test");
        h.assertTrue(
                trigger.items().get(0).items().orElseThrow().stream()
                        .allMatch(item -> item.value() == EcologyModule.INFECTED_LOG_ITEM.get()),
                "it tests for the Infected Log");
        h.assertTrue(holder.value().rewards().recipes().contains(id("capsule_stem")), "and rewards the recipe");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void palmEntryShowsItsRecipeAndOpensWithTheBonePlate(GameTestHelper h) {
        var entry = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("circulation"))
                .getEntries()
                .get(id("circulation/shaping_palm"));
        h.assertTrue(entry != null, "entry loaded");
        var recipes = entry.getPages().stream()
                .filter(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage)
                .map(page -> ((com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage) page).getRecipeId1())
                .toList();
        h.assertValueEqual(recipes, List.of(id("shaping_palm")), "one crafting page, for the Palm");
        h.assertValueEqual(
                entry.getPages().stream()
                        .filter(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookTextPage)
                        .count(),
                10L,
                "text pages for use, keeps, kept, Reach, the supply buttons, the demo exhibits, Rote, the cycle, the"
                        + " Lobes and the milestone");
        h.assertTrue(h.getLevel().getRecipeManager().byKey(id("shaping_palm")).isPresent(), "the shown recipe exists");
        h.assertTrue(entry.getCondition() instanceof BookOrCondition, "the Palm unlocks by the Bone Plate or by item");
        h.assertTrue(
                entry.getParents().stream()
                        .anyMatch(parent -> parent.getEntryId().equals(id("circulation/larder"))),
                "after the stores on the guide's way");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void ironBarsFactoryEntryFollowsThePalmAndShowsTheVanillaRecipe(GameTestHelper h) {
        var entry = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("circulation"))
                .getEntries()
                .get(id("circulation/iron_bars_factory"));
        h.assertTrue(entry != null, "entry loaded");
        var recipes = entry.getPages().stream()
                .filter(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage)
                .map(page -> ((com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage) page).getRecipeId1())
                .toList();
        h.assertValueEqual(
                recipes,
                List.of(net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_bars")),
                "one crafting page, for vanilla's iron bars");
        h.assertTrue(
                h.getLevel()
                        .getRecipeManager()
                        .byKey(net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_bars"))
                        .isPresent(),
                "the shown recipe exists");
        h.assertValueEqual(
                entry.getPages().stream()
                        .filter(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookTextPage)
                        .count(),
                6L,
                "text pages for the line, the route, the costs, the supplies, the waits and the parts");
        h.assertTrue(
                entry.getParents().stream()
                        .anyMatch(parent -> parent.getEntryId().equals(id("circulation/shaping_palm"))),
                "after the Palm it ends in");
        h.assertTrue(
                h.getLevel().getServer().getAdvancements().get(id("acquired/shaping_palm")) != null,
                "and the Palm's advancement opens it");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void gizzardEntryShowsEveryGrindAndEverySmelt(GameTestHelper h) {
        var entry = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("circulation"))
                .getEntries()
                .get(id("circulation/mineral_gizzard"));
        h.assertTrue(entry != null, "entry loaded");
        List<ResourceLocation> shown = new java.util.ArrayList<>();
        for (var page : entry.getPages())
            if (page instanceof OrganBatchPage batch) {
                shown.add(batch.getRecipeId1());
                if (batch.getRecipeId2() != null) shown.add(batch.getRecipeId2());
            }
        h.assertValueEqual(
                shown,
                List.of(
                        id("grinding/iron"),
                        id("grinding/gold"),
                        id("grinding/copper"),
                        id("dust_smelting/iron"),
                        id("dust_smelting/gold"),
                        id("dust_smelting/copper")),
                "one recipe shown for every grind and every dust smelt");
        for (ResourceLocation recipe : shown)
            h.assertTrue(
                    h.getLevel().getRecipeManager().byKey(recipe).isPresent(), "the shown recipe exists: " + recipe);
        h.assertTrue(
                entry.getPages().stream()
                        .anyMatch(page -> page instanceof com.klikli_dev.modonomicon.book.page.BookCraftingRecipePage),
                "and the crafts that make the Gizzard and clear its waste");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void entriesUnlockByStepOrByItem(GameTestHelper h) {
        var contact =
                BookDataManager.get().getBook(BOOK).getCategory(id("contact")).getEntries();
        var gizzard = BookDataManager.get()
                .getBook(BOOK)
                .getCategory(id("circulation"))
                .getEntries()
                .get(id("circulation/mineral_gizzard"));
        h.assertTrue(gizzard.getCondition() instanceof BookOrCondition, "the Gizzard unlocks by step or by item");
        for (String name : List.of(
                "living_substrate",
                "organ_bud",
                "digestive_sac",
                "biomass_bladder",
                "biomass_bucket",
                "culture_bowl",
                "membrane_rack",
                "bone_loom",
                "awakening_cradle",
                "bio_furnace",
                "leaching_pod",
                "tunnel_root",
                "dna_bank",
                "genetic_constructs",
                "dormant_pieces",
                "living_tools",
                "tool_fusion",
                "living_fang",
                "living_arms",
                "speak_to_an_organ",
                "surgical_blade",
                "living_wall",
                "openings")) {
            var condition = contact.get(id("contact/" + name)).getCondition();
            h.assertTrue(condition instanceof BookOrCondition, name + " unlocks by step or by item");
        }
        var advancements = h.getLevel().getServer().getAdvancements();
        for (String item : List.of(
                "spore_culture",
                "living_substrate",
                "organ_bud",
                "digestive_sac",
                "biomass_bladder",
                "biomass_bucket",
                "culture_bowl",
                "synaptic_probe",
                "surgical_blade",
                "dead_tissue",
                "skeletal_graft",
                "calcifying_graft",
                "membrane_window",
                "sphincter_door",
                "tread_receptor",
                "membrane_rack",
                "membrane_sheet",
                "bone_loom",
                "bone_plate",
                "awakening_cradle",
                "bio_furnace",
                "leaching_pod",
                "tunnel_root",
                "dormant_thorax",
                "awakened_thorax",
                "dormant_pick",
                "living_pick",
                "dormant_fang",
                "dormant_bow",
                "living_bow",
                "dormant_crossbow",
                "living_crossbow",
                "dormant_shield",
                "living_shield",
                "living_fang",
                "spine_sentry",
                "aerocyte_bloom",
                "mineral_gizzard",
                "washing_kidney",
                "shaping_palm",
                "fracture_jaw",
                "work_bed",
                "collection_cilia",
                "surveyed_tissue",
                "structure_grower",
                "sampling_needle",
                "pig_dna_sample",
                "dna_bank",
                "stairs_construct",
                "wider_section_construct"))
            h.assertTrue(advancements.get(id("acquired/" + item)) != null, "acquired/" + item + " exists");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void substrateAdvancementGrantedOnConversion(GameTestHelper h) {
        BlockPos ground = new BlockPos(1, 1, 1);
        h.setBlock(ground, Blocks.GRASS_BLOCK);
        ServerPlayer player = new ServerPlayer(
                h.getLevel().getServer(),
                h.getLevel(),
                new GameProfile(UUID.randomUUID(), "advancement-tester"),
                ClientInformation.createDefault());
        ItemStack stack = new ItemStack(EcologyModule.SPORE_CULTURE.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(
                Vec3.atCenterOf(h.absolutePos(ground)).add(0, 0.5, 0), Direction.UP, h.absolutePos(ground), false);
        player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, hit);
        AdvancementHolder holder = h.getLevel().getServer().getAdvancements().get(id("contact/living_substrate"));
        h.assertTrue(holder != null, "advancement loaded");
        h.assertTrue(h.getBlockState(ground).is(EcologyModule.LIVING_SUBSTRATE.get()), "cell converted");
        h.assertTrue(
                player.getAdvancements().getOrStartProgress(holder).isDone(), "living_substrate advancement is done");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void advancementsLoadWithTriggers(GameTestHelper h) {
        Map<String, String> expected = Map.of(
                "contact/organ_bud", "minecraft:inventory_changed",
                "contact/digestive_sac", "infestusfrontier:organ_batch_completed",
                "contact/biomass_bladder", "infestusfrontier:biomass_bucket");
        expected.forEach((path, trigger) -> {
            AdvancementHolder holder =
                    h.getLevel().getServer().getAdvancements().get(id(path));
            h.assertTrue(holder != null, "advancement " + path + " loaded");
            h.assertTrue(
                    holder.value().criteria().values().stream()
                            .map(c -> BuiltInRegistries.TRIGGER_TYPES
                                    .getKey(c.trigger())
                                    .toString())
                            .toList()
                            .equals(List.of(trigger)),
                    path + " uses " + trigger);
        });
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty", timeoutTicks = 100)
    public static void sacPostsCompletionForItsFeeder(GameTestHelper h) {
        StarterOrgans.placeSac(h);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, Items.WHEAT, 1);
        List<OrganBatchCompletedEvent> seen = new ArrayList<>();
        // The bus is shared with every test running in the same ticks; only this player's events count.
        Consumer<OrganBatchCompletedEvent> listener = event -> {
            if (event.feeder().equals(player.getUUID())) seen.add(event);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, OrganBatchCompletedEvent.class, listener);
        TestPlayers.use(h, player, SAC, Direction.UP);
        h.runAfterDelay(42, () -> {
            NeoForge.EVENT_BUS.unregister(listener);
            h.assertValueEqual(seen.size(), 1, "one completion event");
            h.assertValueEqual(seen.get(0).organ(), id("digestive_sac"), "organ");
            h.assertValueEqual(seen.get(0).feeder(), player.getUUID(), "feeder");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void bucketPostsTransfer(GameTestHelper h) {
        StarterOrgans.placeBladder(h);
        List<BiomassBucketEvent> seen = new ArrayList<>();
        Consumer<BiomassBucketEvent> listener = seen::add;
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, BiomassBucketEvent.class, listener);
        Player player = TestPlayers.holding(h, GameType.SURVIVAL, StorageModule.BIOMASS_BUCKET.get(), 1);
        TestPlayers.use(h, player, SAC, Direction.UP);
        NeoForge.EVENT_BUS.unregister(listener);
        h.assertValueEqual(seen.size(), 1, "one bucket event");
        h.assertValueEqual(seen.get(0).block(), id("biomass_bladder"), "block");
        h.assertTrue(seen.get(0).inserted(), "inserted");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void creditsNeverEvictAnotherPlayer(GameTestHelper h) {
        PendingCredits credits = PendingCredits.get(h.getLevel());
        List<UUID> players = new ArrayList<>();
        for (int n = 0; n < 65; n++) {
            UUID player = UUID.randomUUID();
            players.add(player);
            credits.remember(player, id("digestive_sac"));
        }
        for (UUID player : players) h.assertTrue(credits.holds(player, id("digestive_sac")), "credit kept: " + player);
        for (UUID player : players)
            credits.award(new ServerPlayer(
                    h.getLevel().getServer(),
                    h.getLevel(),
                    new GameProfile(player, "credited"),
                    ClientInformation.createDefault()));
        for (UUID player : players) h.assertFalse(credits.holds(player, id("digestive_sac")), "credit spent");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void aFullCreditListSavesAndLoadsIntact(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        PendingCredits fresh = PendingCredits.load(new CompoundTag(), registries);
        UUID last = null;
        for (int n = 0; n < PendingCredits.LIMIT; n++) {
            last = UUID.randomUUID();
            fresh.remember(last, id("digestive_sac"));
        }
        UUID refused = UUID.randomUUID();
        fresh.remember(refused, id("digestive_sac"));
        h.assertValueEqual(fresh.size(), PendingCredits.LIMIT, "the writer stops at the limit");
        h.assertFalse(fresh.holds(refused, id("digestive_sac")), "the credit past the limit is refused, not evicting");
        PendingCredits reloaded = PendingCredits.load(fresh.save(new CompoundTag(), registries), registries);
        h.assertValueEqual(reloaded.size(), PendingCredits.LIMIT, "a full list reads back whole");
        h.assertTrue(reloaded.holds(last, id("digestive_sac")), "the last credit survives");
        h.succeed();
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void unreadableCreditsAreKeptNotDropped(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        CompoundTag bad = new CompoundTag();
        bad.putString("player", "not a uuid");
        bad.putString("organ", "infestusfrontier:digestive_sac");
        ListTag list = new ListTag();
        list.add(bad);
        CompoundTag tag = new CompoundTag();
        tag.put("credits", list);
        PendingCredits loaded = PendingCredits.load(tag, registries);
        h.assertValueEqual(loaded.size(), 0, "nothing readable");
        UUID player = UUID.randomUUID();
        loaded.remember(player, id("biomass_bladder"));
        CompoundTag saved = loaded.save(new CompoundTag(), registries);
        h.assertTrue(saved.getList("unreadable_credits", Tag.TAG_COMPOUND).equals(list), "the bad list is kept");
        h.assertValueEqual(saved.getList("credits", Tag.TAG_COMPOUND).size(), 1, "new credits still save");
        h.assertTrue(PendingCredits.load(saved, registries).holds(player, id("biomass_bladder")), "and reload");
        h.succeed();
    }

    /**
     * A record whose kept list and credit list are both unreadable is kept whole through a real save and load, other
     * keys too: it remembers nothing of any kind, awards nothing, and writes back exactly what it read.
     */
    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void creditsWithTwoUnreadableListsAreKeptWhole(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        CompoundTag keptCredit = new CompoundTag();
        keptCredit.putString("player", "an older bad uuid");
        ListTag kept = new ListTag();
        kept.add(keptCredit);
        CompoundTag liveCredit = new CompoundTag();
        liveCredit.putString("player", "not a uuid");
        liveCredit.putString("organ", "infestusfrontier:digestive_sac");
        ListTag live = new ListTag();
        live.add(liveCredit);
        CompoundTag tag = new CompoundTag();
        tag.put("unreadable_credits", kept);
        tag.put("credits", live);
        tag.putInt("other", 7);
        PendingCredits loaded = saveAndReloadCredits(h, tag);
        h.assertTrue(loaded.save(new CompoundTag(), registries).equals(tag), "the whole record reads back as it was");
        UUID uuid = UUID.randomUUID();
        loaded.remember(uuid, id("digestive_sac"));
        loaded.remember(uuid, id("digestive_sac"), Optional.of(id("grinding")));
        loaded.rememberAutomatic(uuid, id("digestive_sac"));
        loaded.rememberGenome(uuid, id("oak"));
        h.assertValueEqual(loaded.size(), 0, "nothing is remembered");
        h.assertFalse(loaded.holds(uuid, id("digestive_sac")), "no batch credit");
        h.assertFalse(loaded.holdsAutomatic(uuid, id("digestive_sac")), "no automatic credit");
        h.assertFalse(loaded.holdsGenome(uuid, id("oak")), "no genome credit");
        ServerPlayer player = new ServerPlayer(
                h.getLevel().getServer(),
                h.getLevel(),
                new GameProfile(uuid, "frozen-credit"),
                ClientInformation.createDefault());
        loaded.award(player);
        AdvancementHolder holder = h.getLevel().getServer().getAdvancements().get(id("contact/digestive_sac"));
        h.assertTrue(holder != null, "advancement loaded");
        h.assertFalse(player.getAdvancements().getOrStartProgress(holder).isDone(), "nothing is awarded");
        CompoundTag saved = loaded.save(new CompoundTag(), registries);
        h.assertTrue(saved.equals(tag), "written back unchanged: " + saved);
        h.assertTrue(
                saveAndReloadCredits(h, saved)
                        .save(new CompoundTag(), registries)
                        .equals(tag),
                "and unchanged through a second save");
        h.succeed();
    }

    /** Writes {@code saved} to disk through a data storage of its own and reads it back with another. */
    private static PendingCredits saveAndReloadCredits(GameTestHelper h, CompoundTag saved) {
        try {
            var directory = Files.createTempDirectory("infestus-pending-credits-");
            try {
                var registries = h.getLevel().registryAccess();
                var fixer = h.getLevel().getServer().getFixerUpper();
                var factory = new SavedData.Factory<>(
                        () -> PendingCredits.load(new CompoundTag(), registries), PendingCredits::load);
                var storage = new DimensionDataStorage(directory.toFile(), fixer, registries);
                PendingCredits data = PendingCredits.load(saved, registries);
                data.setDirty();
                storage.set("credits", data);
                storage.save();
                IOUtilities.waitUntilIOWorkerComplete();
                PendingCredits loaded =
                        new DimensionDataStorage(directory.toFile(), fixer, registries).get(factory, "credits");
                h.assertTrue(loaded != null, "the file exists and loads");
                return loaded;
            } finally {
                IOUtilities.waitUntilIOWorkerComplete();
                Files.deleteIfExists(directory.resolve("credits.dat"));
                Files.delete(directory);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @GameTest(templateNamespace = "infestusfrontier_tests", template = "empty")
    public static void offlineCreditIsAwardedOnLogin(GameTestHelper h) {
        UUID uuid = UUID.randomUUID();
        PendingCredits credits = PendingCredits.get(h.getLevel());
        credits.remember(uuid, id("digestive_sac"));
        h.assertTrue(credits.holds(uuid, id("digestive_sac")), "credit remembered");
        ServerPlayer player = new ServerPlayer(
                h.getLevel().getServer(),
                h.getLevel(),
                new GameProfile(uuid, "credit-tester"),
                ClientInformation.createDefault());
        credits.award(player);
        AdvancementHolder holder = h.getLevel().getServer().getAdvancements().get(id("contact/digestive_sac"));
        h.assertTrue(holder != null, "advancement loaded");
        h.assertTrue(player.getAdvancements().getOrStartProgress(holder).isDone(), "digestive_sac advancement is done");
        h.assertTrue(!credits.holds(uuid, id("digestive_sac")), "credit forgotten");
        h.succeed();
    }
}
