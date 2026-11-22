package org.jd.infestusfrontier.testmod;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.genetics.Genetics;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.freight.FreightModule;
import org.jd.infestusfrontier.genetics.DnaBankMenu;
import org.jd.infestusfrontier.genetics.GeneticsModule;
import org.jd.infestusfrontier.genetics.api.DnaSampleRecipe;
import org.jd.infestusfrontier.genetics.api.GeneticConstructRecipe;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;

/**
 * The route's cost chain in a survival world, from a sampled Enderman to the crafted bodies (criterion of
 * docs/design/WATER_FREIGHT.md "Cost"). Nothing in it comes from the End, and an ender pearl alone grows no endpoint.
 */
@GameTestHolder("infestusfrontier_tests")
@PrefixGameTestTemplate(false)
public final class FreightDiscoveryTests {
    private static final ResourceLocation ENDERMAN = ResourceLocation.withDefaultNamespace("enderman");
    /** Items only the End gives, or that need one of its items. */
    private static final Set<Item> END_ONLY = Set.of(
            Items.END_STONE,
            Items.CHORUS_FRUIT,
            Items.POPPED_CHORUS_FRUIT,
            Items.CHORUS_FLOWER,
            Items.SHULKER_SHELL,
            Items.PURPUR_BLOCK,
            Items.END_ROD,
            Items.DRAGON_BREATH,
            Items.DRAGON_EGG,
            Items.DRAGON_HEAD,
            Items.ELYTRA,
            Items.END_CRYSTAL,
            Items.ENDER_EYE);

    private static List<Item> items(Ingredient ingredient) {
        List<Item> out = new ArrayList<>();
        for (ItemStack stack : ingredient.getItems()) out.add(stack.getItem());
        return out;
    }

    private static Optional<ItemStack> craft(GameTestHelper h, List<ItemStack> grid) {
        List<ItemStack> nine = new ArrayList<>(grid);
        while (nine.size() < 9) nine.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(3, 3, nine);
        return h.getLevel()
                .getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, h.getLevel())
                .map(r -> r.value().assemble(input, h.getLevel().registryAccess()));
    }

    private static ItemStack of(Item item) {
        return new ItemStack(item);
    }

    private static List<ItemStack> sacGrid(Item construct) {
        return List.of(
                of(construct),
                of(OrganModule.ORGAN_BUD_ITEM.get()),
                of(ProcessingModule.MEMBRANE_SHEET.get()),
                of(ProcessingModule.MEMBRANE_SHEET.get()),
                of(ProcessingModule.BONE_PLATE.get()),
                of(ProcessingModule.BONE_PLATE.get()),
                of(Items.GOLD_INGOT),
                of(Items.GOLD_INGOT),
                of(Items.DIAMOND));
    }

    /** The Gullet's grid; the Wellspring's adds one Nether quartz. */
    private static List<ItemStack> coreGrid(boolean wellspring) {
        List<ItemStack> grid = new ArrayList<>(List.of(
                of(OrganModule.ORGAN_BUD_ITEM.get()),
                of(ProcessingModule.BONE_PLATE.get()),
                of(ProcessingModule.BONE_PLATE.get()),
                of(ProcessingModule.MEMBRANE_SHEET.get()),
                of(ProcessingModule.MEMBRANE_SHEET.get()),
                of(Items.OBSIDIAN),
                of(Items.OBSIDIAN),
                of(Items.ENDER_PEARL)));
        if (wellspring) grid.add(of(Items.QUARTZ));
        return grid;
    }

    /**
     * Endermen spawn in the Overworld and the Nether; a Sampling Needle takes Enderman DNA from one; ten samples complete
     * the genome; the complete genome makes a Rift Construct; the construct is crafted into a Rift Sac, and a pearl in its
     * place crafts nothing. The Gullet's and the Wellspring's grids each craft their own core. No freight recipe names an
     * End item.
     */
    @GameTest(template = "empty", batch = "freight_discovery", timeoutTicks = 400)
    public static void theRouteGrowsFromEndermanResearchWithoutTheEnd(GameTestHelper h) {
        var biomes = h.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : List.of(Biomes.PLAINS, Biomes.WARPED_FOREST, Biomes.SOUL_SAND_VALLEY, Biomes.NETHER_WASTES))
            h.assertTrue(
                    biomes.getOrThrow(biome).getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream()
                            .anyMatch(spawn -> spawn.type == EntityType.ENDERMAN),
                    "Endermen spawn in " + biome.location());

        EnderMan enderman = h.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(2, 2, 2));
        enderman.setInvulnerable(true);
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel());
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GeneticsModule.SAMPLING_NEEDLE.get()));
        player.getMainHandItem().interactLivingEntity(player, enderman, InteractionHand.MAIN_HAND);
        h.assertValueEqual(
                player.getInventory().countItem(GeneticsModule.ENDERMAN_DNA_SAMPLE.get()), 1, "a sample is taken");
        DnaSampleRecipe dna = DnaSampleRecipe.forCreature(h.getLevel(), EntityType.ENDERMAN)
                .orElseThrow(() -> new IllegalStateException("no Enderman DNA recipe"));
        h.assertValueEqual(dna.points() * 10, Genetics.COMPLETE, "ten samples complete the genome");
        h.assertValueEqual(dna.biomass(), Biomass.of(150), "150 BU an extraction");

        BlockPos bank = h.absolutePos(new BlockPos(4, 2, 4));
        h.getLevel()
                .setBlockAndUpdate(
                        bank.below(), EcologyModule.LIVING_SUBSTRATE.get().defaultBlockState());
        h.getLevel().setBlockAndUpdate(bank, GeneticsModule.DNA_BANK.get().defaultBlockState());
        BlockEntity entity = h.getLevel().getBlockEntity(bank);
        CompoundTag tag = entity.saveWithFullMetadata(h.getLevel().registryAccess());
        ListTag genomes = new ListTag();
        CompoundTag genome = new CompoundTag();
        genome.putString("species", ENDERMAN.toString());
        genome.putInt("points", Genetics.COMPLETE);
        genomes.add(genome);
        tag.put("genomes", genomes);
        ListTag materials = new ListTag();
        materials.add(new ItemStack(Items.ENDER_PEARL, 4).save(h.getLevel().registryAccess()));
        materials.add(new ItemStack(ProcessingModule.MEMBRANE_SHEET.get(), 4)
                .save(h.getLevel().registryAccess()));
        materials.add(new ItemStack(ProcessingModule.BONE_PLATE.get(), 4)
                .save(h.getLevel().registryAccess()));
        tag.put("materials", materials);
        entity.loadWithComponents(tag, h.getLevel().registryAccess());
        var biomass = h.getLevel().getCapability(BiomassCapabilities.BLOCK, bank, null);
        h.assertTrue(biomass.insert(Biomass.of(1500), false).isDone(), "the bank is fed");
        DnaBankMenu menu = (DnaBankMenu) ((MenuProvider) entity).createMenu(0, player.getInventory(), player);
        h.assertValueEqual(menu.constructItem(), Optional.of(FreightModule.CONSTRUCT.get()), "a Rift Construct");
        h.assertTrue(menu.clickMenuButton(player, DnaBankMenu.PRODUCE_BUTTON), "produced on request");
        CompoundTag after = entity.saveWithFullMetadata(h.getLevel().registryAccess());
        h.assertValueEqual(
                after.getCompound("construct").getString("id"), "infestusfrontier:rift_construct", "the construct");
        h.assertValueEqual(after.getCompound("tank").getInt("stored"), 0, "for its 1500 BU");

        h.assertValueEqual(
                craft(h, sacGrid(FreightModule.CONSTRUCT.get())).map(ItemStack::getItem),
                Optional.of(FreightModule.SAC.get().asItem()),
                "the construct is crafted into a Rift Sac");
        h.assertValueEqual(craft(h, sacGrid(Items.ENDER_PEARL)), Optional.empty(), "a pearl in its place makes none");
        h.assertValueEqual(
                craft(h, coreGrid(false)).map(ItemStack::getItem),
                Optional.of(FreightModule.GULLET.get().asItem()),
                "the Gullet's grid crafts a Gullet");
        h.assertValueEqual(
                craft(h, coreGrid(true)).map(ItemStack::getItem),
                Optional.of(FreightModule.WELLSPRING.get().asItem()),
                "the Wellspring's grid, with its quartz, crafts a Wellspring");

        for (RecipeHolder<?> holder : h.getLevel().getRecipeManager().getRecipes()) {
            ResourceLocation id = holder.id();
            boolean freight = id.getNamespace().equals("infestusfrontier")
                    && (id.getPath().startsWith("rift_") || id.getPath().equals("construct/rift"));
            if (!freight) continue;
            List<Ingredient> ingredients = new ArrayList<>(holder.value().getIngredients());
            if (holder.value() instanceof GeneticConstructRecipe construct)
                construct.materials().forEach(material -> ingredients.add(material.ingredient()));
            h.assertFalse(ingredients.isEmpty(), id + " has ingredients");
            for (Ingredient ingredient : ingredients)
                for (Item item : items(ingredient))
                    h.assertFalse(
                            END_ONLY.contains(item),
                            id + " needs " + BuiltInRegistries.ITEM.getKey(item) + " from the End");
        }
        h.succeed();
    }
}
