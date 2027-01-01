package org.jd.infestusfrontier.processing;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.TickQuota;
import org.jd.infestusfrontier.core.organ.Growth;
import org.jd.infestusfrontier.integration.geckolib.OrganItem;
import org.jd.infestusfrontier.integration.geckolib.OrganRenderers;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.processing.api.BatchOrganContents;
import org.jd.infestusfrontier.processing.api.DigestionRecipe;
import org.jd.infestusfrontier.processing.api.OrganBatchRecipe;
import org.jd.infestusfrontier.processing.api.PalmContents;
import org.jd.infestusfrontier.processing.api.PalmRote;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.slf4j.Logger;

/** Owner of reserved batch execution. Ships the Digestive Sac, the batch organs, the Shaping Palm, the treatments and the two recipe types. */
public final class ProcessingModule {
    public static boolean idleChamber(net.minecraft.world.level.block.entity.BlockEntity entity) {
        return entity instanceof BatchOrganBlockEntity organ
                && organ.kind() == CHAMBER
                && organ.state() == BatchOrganMenu.IDLE;
    }

    static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InfestusFrontier.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InfestusFrontier.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, InfestusFrontier.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, InfestusFrontier.MOD_ID);

    public static final DeferredBlock<Block> DIGESTIVE_SAC = BLOCKS.registerBlock(
            "digestive_sac",
            DigestiveSacBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(Organs.HARDNESS, Organs.BLAST_RESISTANCE)
                    .sound(SoundType.SLIME_BLOCK)
                    .noOcclusion());
    public static final DeferredItem<OrganItem> DIGESTIVE_SAC_ITEM =
            ITEMS.register("digestive_sac", () -> new OrganItem(DIGESTIVE_SAC.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DigestiveSacBlockEntity>> DIGESTIVE_SAC_ENTITY =
            BLOCK_ENTITIES.register(
                    "digestive_sac",
                    () -> BlockEntityType.Builder.of(DigestiveSacBlockEntity::new, DIGESTIVE_SAC.get())
                            .build(null));
    /** The Culture Bowl: nine ingredient slots, water and biomass, on a two-strip panel. */
    static final BatchOrganKind BOWL = new BatchOrganKind(
            "culture_bowl",
            new BatchBook.Data("culture_bowl"),
            Growth.NONE,
            9,
            2000,
            Biomass.of(2000),
            2,
            Block.box(1, 0, 1, 15, 6, 15),
            OrganEffects.NONE,
            () -> ProcessingModule.CULTURE_BOWL.get(),
            () -> ProcessingModule.CULTURE_BOWL_ENTITY.get(),
            () -> ProcessingModule.CULTURE_BOWL_MENU.get());
    /** The Membrane Rack: two ingredient slots and water, no biomass, on the plain panel. */
    static final BatchOrganKind RACK = new BatchOrganKind(
            "membrane_rack",
            new BatchBook.Data("membrane_rack"),
            Growth.NONE,
            2,
            1000,
            Biomass.ZERO,
            0,
            Block.box(1, 0, 1, 15, 14, 15),
            OrganEffects.NONE,
            () -> ProcessingModule.MEMBRANE_RACK.get(),
            () -> ProcessingModule.MEMBRANE_RACK_ENTITY.get(),
            () -> ProcessingModule.MEMBRANE_RACK_MENU.get());

    /** The Bone Loom: one bone slot and biomass, no water, on the plain panel. */
    static final BatchOrganKind LOOM = new BatchOrganKind(
            "bone_loom",
            new BatchBook.Data("bone_loom"),
            Growth.NONE,
            1,
            0,
            Biomass.of(1000),
            0,
            Block.box(1, 0, 1, 15, 15, 15),
            OrganEffects.NONE,
            () -> ProcessingModule.BONE_LOOM.get(),
            () -> ProcessingModule.BONE_LOOM_ENTITY.get(),
            () -> ProcessingModule.BONE_LOOM_MENU.get());

    /** The Awakening Cradle: a piece and a culture, biomass, no water, on a one-strip panel. */
    static final BatchOrganKind CRADLE = new BatchOrganKind(
            "awakening_cradle",
            new BatchBook.Data("awakening_cradle"),
            Growth.NONE,
            2,
            0,
            Biomass.of(1000),
            1,
            Block.box(1, 0, 1, 15, 12, 15),
            CradleGlow.INSTANCE,
            () -> ProcessingModule.AWAKENING_CRADLE.get(),
            () -> ProcessingModule.AWAKENING_CRADLE_ENTITY.get(),
            () -> ProcessingModule.AWAKENING_CRADLE_MENU.get());

    /** How the Bio-Furnace grows: 64 smelts to the second stage, 512 to the third. */
    static final Growth FURNACE_GROWTH = Growth.at(64, 512);
    /** The Bio-Furnace: one smelting slot and biomass, no water, on the plain panel; vanilla smelting at 40 BU, faster at each stage. */
    static final BatchOrganKind FURNACE = new BatchOrganKind(
            "bio_furnace",
            new BatchBook.Furnace(
                    new BatchBook.Smelting(FURNACE_GROWTH, List.of(320, 240, 160), Biomass.of(40)),
                    new BatchBook.Data("bio_furnace")),
            FURNACE_GROWTH,
            1,
            0,
            Biomass.of(2000),
            0,
            Block.box(1, 0, 1, 15, 14, 15),
            FurnaceFire.INSTANCE,
            () -> ProcessingModule.BIO_FURNACE.get(),
            () -> ProcessingModule.BIO_FURNACE_ENTITY.get(),
            () -> ProcessingModule.BIO_FURNACE_MENU.get());

    /**
     * The Mineral Gizzard: one raw-item slot and biomass, no water, on a one-strip panel. Its tray has a slot each for
     * dust, Tailings and Rock Residue; a batch starts only when all three have room.
     */
    static final BatchOrganKind GIZZARD = new BatchOrganKind(
            "mineral_gizzard",
            new BatchBook.Data("mineral_gizzard"),
            Growth.NONE,
            1,
            BatchOrganContents.MAX_OUTPUTS,
            0,
            Biomass.of(1000),
            1,
            Block.box(1, 0, 1, 15, 13, 15),
            OrganEffects.NONE,
            () -> ProcessingModule.MINERAL_GIZZARD.get(),
            () -> ProcessingModule.MINERAL_GIZZARD_ENTITY.get(),
            () -> ProcessingModule.MINERAL_GIZZARD_MENU.get());

    /**
     * The Washing Kidney: one Tailings slot, biomass, 1000 mB of clean water and 1000 mB of dirty water, on a two-strip
     * panel. Its tray is the Gizzard's: dust, Tailings, Rock Residue. A wash starts only when its dust and Tailings
     * fit and the dirty tank can take 250 mB more; a settle needs room for its Rock Residue and turns a full dirty tank
     * into it.
     */
    static final BatchOrganKind KIDNEY = new BatchOrganKind(
            "washing_kidney",
            new BatchBook.Data("washing_kidney"),
            Growth.NONE,
            1,
            BatchOrganContents.MAX_OUTPUTS,
            1000,
            1000,
            Biomass.of(1000),
            2,
            Block.box(1, 0, 1, 15, 12, 15),
            OrganEffects.NONE,
            () -> ProcessingModule.WASHING_KIDNEY.get(),
            () -> ProcessingModule.WASHING_KIDNEY_ENTITY.get(),
            () -> ProcessingModule.WASHING_KIDNEY_MENU.get());

    /** The Activation Cyst: three ingredient slots, water and biomass, on a two-strip panel; the treatments come from it. */
    static final BatchOrganKind CYST = new BatchOrganKind(
            "activation_cyst",
            new BatchBook.Data("activation_cyst"),
            Growth.NONE,
            3,
            1000,
            Biomass.of(1000),
            2,
            Block.box(1, 0, 1, 15, 15, 15),
            CystBrew.INSTANCE,
            () -> ProcessingModule.ACTIVATION_CYST.get(),
            () -> ProcessingModule.ACTIVATION_CYST_ENTITY.get(),
            () -> ProcessingModule.ACTIVATION_CYST_MENU.get());

    static final BatchOrganKind CHAMBER = new BatchOrganKind(
            "mutation_chamber",
            new BatchBook.Data("mutation_chamber"),
            Growth.NONE,
            3,
            0,
            Biomass.of(4000),
            2,
            Block.box(1, 0, 1, 15, 15, 15),
            CystBrew.INSTANCE,
            () -> ProcessingModule.MUTATION_CHAMBER.get(),
            () -> ProcessingModule.MUTATION_CHAMBER_ENTITY.get(),
            () -> ProcessingModule.MUTATION_CHAMBER_MENU.get());

    /** The Compost Gland: one scrap slot and water, no biomass, on the plain panel; four scraps make bone meal. */
    static final BatchOrganKind COMPOST = new BatchOrganKind(
            "compost_gland",
            new BatchBook.Data("compost_gland"),
            Growth.NONE,
            1,
            1000,
            Biomass.ZERO,
            0,
            Block.box(1, 0, 1, 15, 13, 15),
            OrganEffects.NONE,
            () -> ProcessingModule.COMPOST_GLAND.get(),
            () -> ProcessingModule.COMPOST_GLAND_ENTITY.get(),
            () -> ProcessingModule.COMPOST_GLAND_MENU.get());

    public static final DeferredBlock<Block> CULTURE_BOWL = batchOrgan(BOWL, MapColor.TERRACOTTA_PINK);
    public static final DeferredItem<OrganItem> CULTURE_BOWL_ITEM =
            ITEMS.register("culture_bowl", () -> new OrganItem(CULTURE_BOWL.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> CULTURE_BOWL_ENTITY =
            batchEntity(BOWL, () -> ProcessingModule.CULTURE_BOWL.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> CULTURE_BOWL_MENU =
            batchMenu(BOWL, () -> ProcessingModule.CULTURE_BOWL_MENU.get());

    public static final DeferredBlock<Block> MEMBRANE_RACK = batchOrgan(RACK, MapColor.COLOR_PINK);
    public static final DeferredItem<OrganItem> MEMBRANE_RACK_ITEM =
            ITEMS.register("membrane_rack", () -> new OrganItem(MEMBRANE_RACK.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> MEMBRANE_RACK_ENTITY =
            batchEntity(RACK, () -> ProcessingModule.MEMBRANE_RACK.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> MEMBRANE_RACK_MENU =
            batchMenu(RACK, () -> ProcessingModule.MEMBRANE_RACK_MENU.get());
    /** What the Rack makes: the common flexible construction material. */
    public static final DeferredItem<Item> MEMBRANE_SHEET = ITEMS.registerSimpleItem("membrane_sheet");

    public static final DeferredBlock<Block> BONE_LOOM = batchOrgan(LOOM, MapColor.TERRACOTTA_WHITE);
    public static final DeferredItem<OrganItem> BONE_LOOM_ITEM =
            ITEMS.register("bone_loom", () -> new OrganItem(BONE_LOOM.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> BONE_LOOM_ENTITY =
            batchEntity(LOOM, () -> ProcessingModule.BONE_LOOM.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> BONE_LOOM_MENU =
            batchMenu(LOOM, () -> ProcessingModule.BONE_LOOM_MENU.get());
    /** What the Loom grows: the structural plate. */
    public static final DeferredItem<Item> BONE_PLATE = ITEMS.registerSimpleItem("bone_plate");

    public static final DeferredBlock<Block> AWAKENING_CRADLE = batchOrgan(CRADLE, MapColor.COLOR_MAGENTA);
    public static final DeferredItem<OrganItem> AWAKENING_CRADLE_ITEM = ITEMS.register(
            "awakening_cradle", () -> new OrganItem(AWAKENING_CRADLE.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> AWAKENING_CRADLE_ENTITY =
            batchEntity(CRADLE, () -> ProcessingModule.AWAKENING_CRADLE.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> AWAKENING_CRADLE_MENU =
            batchMenu(CRADLE, () -> ProcessingModule.AWAKENING_CRADLE_MENU.get());

    public static final DeferredBlock<Block> BIO_FURNACE = batchOrgan(FURNACE, MapColor.COLOR_RED);
    public static final DeferredItem<OrganItem> BIO_FURNACE_ITEM = ITEMS.register(
            "bio_furnace", () -> new OrganItem(BIO_FURNACE.get(), new Item.Properties(), "idle", "grown_0"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> BIO_FURNACE_ENTITY =
            batchEntity(FURNACE, () -> ProcessingModule.BIO_FURNACE.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> BIO_FURNACE_MENU =
            batchMenu(FURNACE, () -> ProcessingModule.BIO_FURNACE_MENU.get());

    public static final DeferredBlock<Block> MINERAL_GIZZARD = batchOrgan(GIZZARD, MapColor.TERRACOTTA_BROWN);
    public static final DeferredItem<OrganItem> MINERAL_GIZZARD_ITEM = ITEMS.register(
            "mineral_gizzard", () -> new OrganItem(MINERAL_GIZZARD.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> MINERAL_GIZZARD_ENTITY =
            batchEntity(GIZZARD, () -> ProcessingModule.MINERAL_GIZZARD.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> MINERAL_GIZZARD_MENU =
            batchMenu(GIZZARD, () -> ProcessingModule.MINERAL_GIZZARD_MENU.get());

    public static final DeferredBlock<Block> WASHING_KIDNEY = batchOrgan(KIDNEY, MapColor.COLOR_LIGHT_BLUE);
    public static final DeferredItem<OrganItem> WASHING_KIDNEY_ITEM =
            ITEMS.register("washing_kidney", () -> new OrganItem(WASHING_KIDNEY.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> WASHING_KIDNEY_ENTITY =
            batchEntity(KIDNEY, () -> ProcessingModule.WASHING_KIDNEY.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> WASHING_KIDNEY_MENU =
            batchMenu(KIDNEY, () -> ProcessingModule.WASHING_KIDNEY_MENU.get());

    public static final DeferredBlock<Block> ACTIVATION_CYST = batchOrgan(CYST, MapColor.COLOR_PURPLE);
    public static final DeferredItem<OrganItem> ACTIVATION_CYST_ITEM = ITEMS.register(
            "activation_cyst", () -> new OrganItem(ACTIVATION_CYST.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> ACTIVATION_CYST_ENTITY =
            batchEntity(CYST, () -> ProcessingModule.ACTIVATION_CYST.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> ACTIVATION_CYST_MENU =
            batchMenu(CYST, () -> ProcessingModule.ACTIVATION_CYST_MENU.get());

    public static final DeferredBlock<Block> MUTATION_CHAMBER = batchOrgan(CHAMBER, MapColor.COLOR_PURPLE);
    public static final DeferredItem<OrganItem> MUTATION_CHAMBER_ITEM = ITEMS.register(
            "mutation_chamber", () -> new OrganItem(MUTATION_CHAMBER.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> MUTATION_CHAMBER_ENTITY =
            batchEntity(CHAMBER, () -> ProcessingModule.MUTATION_CHAMBER.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> MUTATION_CHAMBER_MENU =
            batchMenu(CHAMBER, () -> ProcessingModule.MUTATION_CHAMBER_MENU.get());
    /**
     * The intermediate treatments the Bowl and the Cyst make, which only other treatments consume. A treatment that
     * acts on the world is an item of the module that owns the act; the Cyst makes it through data alone.
     */
    public static final DeferredItem<Item> FUSION_BINDER = ITEMS.registerSimpleItem("fusion_binder");

    public static final DeferredItem<Item> ELASTIC_GEL = ITEMS.registerSimpleItem("elastic_gel");
    public static final DeferredItem<Item> SYNAPTIC_GEL = ITEMS.registerSimpleItem("synaptic_gel");

    public static final DeferredBlock<Block> COMPOST_GLAND = batchOrgan(COMPOST, MapColor.COLOR_BROWN);
    public static final DeferredItem<OrganItem> COMPOST_GLAND_ITEM =
            ITEMS.register("compost_gland", () -> new OrganItem(COMPOST_GLAND.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> COMPOST_GLAND_ENTITY =
            batchEntity(COMPOST, () -> ProcessingModule.COMPOST_GLAND.get());
    public static final DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> COMPOST_GLAND_MENU =
            batchMenu(COMPOST, () -> ProcessingModule.COMPOST_GLAND_MENU.get());

    /** The Shaping Palm: a crafting grid that keeps its ingredients. Not a batch organ; with Rote it repeats one craft on its own. */
    public static final DeferredBlock<Block> SHAPING_PALM = BLOCKS.registerBlock(
            "shaping_palm",
            ShapingPalmBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_PINK)
                    .strength(Organs.HARDNESS, Organs.BLAST_RESISTANCE)
                    .sound(SoundType.SLIME_BLOCK)
                    .noOcclusion());

    public static final DeferredItem<OrganItem> SHAPING_PALM_ITEM =
            ITEMS.register("shaping_palm", () -> new OrganItem(SHAPING_PALM.get(), new Item.Properties(), "idle"));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShapingPalmBlockEntity>> SHAPING_PALM_ENTITY =
            BLOCK_ENTITIES.register(
                    "shaping_palm",
                    () -> BlockEntityType.Builder.of(ShapingPalmBlockEntity::new, SHAPING_PALM.get())
                            .build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<ShapingPalmMenu>> SHAPING_PALM_MENU =
            MENUS.register("shaping_palm", () -> IMenuTypeExtension.create(ShapingPalmMenu::new));
    /** The grid a Palm carries on its item when it is broken, and gives back when it is placed. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PalmContents>> PALM_CONTENTS =
            COMPONENTS.registerComponentType(
                    "palm_contents",
                    builder -> builder.persistent(PalmContents.CODEC).networkSynchronized(PalmContents.STREAM_CODEC));

    /** Set on a Palm item that has Reach, so breaking the organ does not spend the Contractile Fiber that gave it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> PALM_REACH =
            COMPONENTS.registerComponentType(
                    "palm_reach", builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    /** Grafts that give a Palm Reach, the use of the Mouth under it in its second stage. */
    public static final TagKey<Item> PALM_GRAFTS = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "palm_reach"));
    /** Gels that give a Palm that has Reach its Rote, the third stage. */
    public static final TagKey<Item> PALM_ROTE_GELS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "palm_rote"));
    /** What a Palm with Rote keeps beyond its grid: pattern, cycle, tray, biomass. Carried on its item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PalmRote>> PALM_ROTE =
            COMPONENTS.registerComponentType(
                    "palm_rote",
                    builder -> builder.persistent(PalmRote.CODEC).networkSynchronized(PalmRote.STREAM_CODEC));
    /** Cycle starts admitted this server tick, shared by every Palm in every dimension; held on the overworld. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<TickQuota>> PALM_STARTS = ATTACHMENTS.register(
            "palm_starts", () -> AttachmentType.builder(() -> new TickQuota(32)).build());

    public static final DeferredHolder<MenuType<?>, MenuType<DigestiveSacMenu>> DIGESTIVE_SAC_MENU =
            MENUS.register("digestive_sac", () -> IMenuTypeExtension.create(DigestiveSacMenu::new));
    public static final DeferredHolder<RecipeType<?>, RecipeType<DigestionRecipe>> DIGESTION = RECIPE_TYPES.register(
            "digestion",
            () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "digestion")));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DigestionRecipe>> DIGESTION_SERIALIZER =
            RECIPE_SERIALIZERS.register("digestion", DigestionRecipe.Serializer::new);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<DigestionBatch>> DIGESTION_BATCH =
            COMPONENTS.registerComponentType(
                    "digestion_batch",
                    builder ->
                            builder.persistent(DigestionBatch.CODEC).networkSynchronized(DigestionBatch.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BatchOrganContents>> BATCH_CONTENTS =
            COMPONENTS.registerComponentType(
                    "batch_organ_contents",
                    builder -> builder.persistent(BatchOrganContents.CODEC)
                            .networkSynchronized(BatchOrganContents.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<OrganBatchRecipe>> ORGAN_BATCH = RECIPE_TYPES.register(
            "organ_batch",
            () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "organ_batch")));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<OrganBatchRecipe>> ORGAN_BATCH_SERIALIZER =
            RECIPE_SERIALIZERS.register("organ_batch", OrganBatchRecipe.Serializer::new);

    private ProcessingModule() {}

    private static DeferredBlock<Block> batchOrgan(BatchOrganKind kind, MapColor colour) {
        return BLOCKS.registerBlock(
                kind.id(),
                properties -> BatchOrganBlock.make(kind, properties),
                BlockBehaviour.Properties.of()
                        .mapColor(colour)
                        .strength(Organs.HARDNESS, Organs.BLAST_RESISTANCE)
                        .sound(SoundType.SLIME_BLOCK)
                        .lightLevel(state -> kind.effects().light(state))
                        .noOcclusion());
    }

    private static DeferredHolder<BlockEntityType<?>, BlockEntityType<BatchOrganBlockEntity>> batchEntity(
            BatchOrganKind kind, Supplier<Block> block) {
        return BLOCK_ENTITIES.register(
                kind.id(),
                () -> BlockEntityType.Builder.of(
                                (pos, state) -> new BatchOrganBlockEntity(kind, pos, state), block.get())
                        .build(null));
    }

    private static DeferredHolder<MenuType<?>, MenuType<BatchOrganMenu>> batchMenu(
            BatchOrganKind kind, Supplier<MenuType<BatchOrganMenu>> self) {
        return MENUS.register(
                kind.id(),
                () -> IMenuTypeExtension.create(
                        (id, inventory, extra) -> new BatchOrganMenu(self.get(), kind, id, inventory, extra)));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        COMPONENTS.register(modBus);
        ATTACHMENTS.register(modBus);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            OrganRenderers.register(modBus, "digestive_sac", DIGESTIVE_SAC_ENTITY, DIGESTIVE_SAC_ITEM);
            OrganRenderers.register(modBus, "culture_bowl", CULTURE_BOWL_ENTITY, CULTURE_BOWL_ITEM);
            OrganRenderers.register(modBus, "membrane_rack", MEMBRANE_RACK_ENTITY, MEMBRANE_RACK_ITEM);
            OrganRenderers.register(modBus, "bone_loom", BONE_LOOM_ENTITY, BONE_LOOM_ITEM);
            OrganRenderers.register(modBus, "awakening_cradle", AWAKENING_CRADLE_ENTITY, AWAKENING_CRADLE_ITEM);
            OrganRenderers.register(modBus, "bio_furnace", BIO_FURNACE_ENTITY, BIO_FURNACE_ITEM);
            OrganRenderers.register(modBus, "mineral_gizzard", MINERAL_GIZZARD_ENTITY, MINERAL_GIZZARD_ITEM);
            OrganRenderers.register(modBus, "washing_kidney", WASHING_KIDNEY_ENTITY, WASHING_KIDNEY_ITEM);
            OrganRenderers.register(modBus, "activation_cyst", ACTIVATION_CYST_ENTITY, ACTIVATION_CYST_ITEM);
            OrganRenderers.register(modBus, "activation_cyst", MUTATION_CHAMBER_ENTITY, MUTATION_CHAMBER_ITEM);
            OrganRenderers.register(modBus, "compost_gland", COMPOST_GLAND_ENTITY, COMPOST_GLAND_ITEM);
            OrganRenderers.register(modBus, "shaping_palm", SHAPING_PALM_ENTITY, SHAPING_PALM_ITEM);
            modBus.addListener((RegisterMenuScreensEvent event) -> {
                event.register(DIGESTIVE_SAC_MENU.get(), DigestiveSacScreen::new);
                event.register(CULTURE_BOWL_MENU.get(), CultureBowlScreen::new);
                event.register(MEMBRANE_RACK_MENU.get(), MembraneRackScreen::new);
                event.register(BONE_LOOM_MENU.get(), BoneLoomScreen::new);
                event.register(AWAKENING_CRADLE_MENU.get(), AwakeningCradleScreen::new);
                event.register(BIO_FURNACE_MENU.get(), BioFurnaceScreen::new);
                event.register(MINERAL_GIZZARD_MENU.get(), MineralGizzardScreen::new);
                event.register(WASHING_KIDNEY_MENU.get(), WashingKidneyScreen::new);
                event.register(ACTIVATION_CYST_MENU.get(), ActivationCystScreen::new);
                event.register(MUTATION_CHAMBER_MENU.get(), ActivationCystScreen::new);
                event.register(COMPOST_GLAND_MENU.get(), CompostGlandScreen::new);
                event.register(SHAPING_PALM_MENU.get(), ShapingPalmScreen::new);
            });
        }
        modBus.addListener((RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(BiomassCapabilities.BLOCK, DIGESTIVE_SAC_ENTITY.get(), (sac, side) -> sac);
            event.registerBlockEntity(
                    Capabilities.ItemHandler.BLOCK, DIGESTIVE_SAC_ENTITY.get(), (sac, side) -> sac.port());
            event.registerBlockEntity(
                    Capabilities.FluidHandler.BLOCK,
                    DIGESTIVE_SAC_ENTITY.get(),
                    (sac, side) -> BiomassFluids.handler(sac));
            event.registerBlockEntity(
                    Capabilities.ItemHandler.BLOCK, SHAPING_PALM_ENTITY.get(), (palm, side) -> palm.ports());
            event.registerBlockEntity(
                    BiomassCapabilities.BLOCK, SHAPING_PALM_ENTITY.get(), (palm, side) -> palm.hasRote() ? palm : null);
            event.registerBlockEntity(
                    Capabilities.FluidHandler.BLOCK,
                    SHAPING_PALM_ENTITY.get(),
                    (palm, side) -> palm.hasRote() ? BiomassFluids.handler(palm) : null);
            for (var entity : List.of(
                    CULTURE_BOWL_ENTITY,
                    MEMBRANE_RACK_ENTITY,
                    BONE_LOOM_ENTITY,
                    AWAKENING_CRADLE_ENTITY,
                    BIO_FURNACE_ENTITY,
                    MINERAL_GIZZARD_ENTITY,
                    WASHING_KIDNEY_ENTITY,
                    ACTIVATION_CYST_ENTITY,
                    MUTATION_CHAMBER_ENTITY,
                    COMPOST_GLAND_ENTITY)) {
                event.registerBlockEntity(BiomassCapabilities.BLOCK, entity.get(), (organ, side) -> organ);
                event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, entity.get(), (organ, side) -> organ.ports());
                event.registerBlockEntity(
                        Capabilities.FluidHandler.BLOCK,
                        entity.get(),
                        (organ, side) -> BiomassFluids.join(organ.water(), BiomassFluids.handler(organ)));
            }
        });
    }
}
