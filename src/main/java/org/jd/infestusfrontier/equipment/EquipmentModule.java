package org.jd.infestusfrontier.equipment;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.core.equipment.ArmorFrame;
import org.jd.infestusfrontier.core.equipment.ArmorLearning;
import org.jd.infestusfrontier.core.equipment.CombatGear;
import org.jd.infestusfrontier.core.equipment.Evolution;
import org.jd.infestusfrontier.core.equipment.Lineage;
import org.jd.infestusfrontier.core.equipment.LivingTool;
import org.jd.infestusfrontier.core.equipment.ToolGrowth;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.TickQuota;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.foundation.render.LivingArmor;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;
import org.jd.infestusfrontier.storage.api.BiomassCodecs;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.slf4j.Logger;

/**
 * Armor and tool identity and fuel. Four dormant pieces are crafted from rotten flesh (G0 in ARMOR_EVOLUTION.md); the
 * Cradle awakens each into its awakened form (G1), which carries a {@link #RESERVE} of biomass. The Fuel Papilla
 * fills that reserve from the ground. Four dormant tools are crafted from Bone Plates; the Cradle
 * wakes each into its living form, which carries the same reserve, mends from it and takes one
 * {@link #TOOL_MUTATION} by a graft in the Cradle; the Dormant and Living Fang (I017, I018) are the same for a blade.
 */
public final class EquipmentModule {
    static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InfestusFrontier.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InfestusFrontier.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, InfestusFrontier.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<FuelPapillaMenu>> FUEL_PAPILLA_MENU =
            MENUS.register("fuel_papilla", () -> IMenuTypeExtension.create(FuelPapillaMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<EvolutionMenu>> EVOLUTION_MENU =
            MENUS.register("evolution", () -> IMenuTypeExtension.create(EvolutionMenu::new));
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, InfestusFrontier.MOD_ID);
    /** True on a player while their Contractile tool breaks the blocks round a mined one, so those do not spread. */
    static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> SPREADING = ATTACHMENTS.register(
            "spreading", () -> AttachmentType.builder(() -> false).build());

    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, InfestusFrontier.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MEAL =
            COMPONENTS.registerComponentType(
                    "tendril_meal",
                    b -> b.persistent(Codec.intRange(0, 1000)).networkSynchronized(ByteBufCodecs.VAR_INT));
    private static final Codec<Lineage> LINEAGE = RecordCodecBuilder.create(i -> i.group(
                    Codec.STRING.fieldOf("node").forGetter(Lineage::node),
                    Codec.intRange(0, Lineage.MAX_WORK).fieldOf("work").forGetter(Lineage::work),
                    Codec.intRange(0, 63).fieldOf("grafts").forGetter(Lineage::grafts),
                    Codec.BOOL.fieldOf("enabled").forGetter(Lineage::enabled),
                    Codec.intRange(0, Lineage.LAST_CHANCE - 1)
                            .fieldOf("failures")
                            .forGetter(Lineage::failures),
                    Codec.intRange(0, Lineage.CHARGE_LIMIT).fieldOf("charge").forGetter(Lineage::charge))
            .apply(i, Lineage::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Lineage>> EVOLUTION =
            COMPONENTS.registerComponentType(
                    "evolution", b -> b.persistent(LINEAGE).networkSynchronized(ByteBufCodecs.fromCodec(LINEAGE)));
    public static final Map<String, DeferredItem<Item>> CONSTRUCTS = Arrays.stream(Evolution.values())
            .map(e -> e.construct)
            .distinct()
            .collect(Collectors.toUnmodifiableMap(id -> id, id -> ITEMS.registerSimpleItem(id)));
    static final DeferredHolder<AttachmentType<?>, AttachmentType<Metabolism>> FEEDING = ATTACHMENTS.register(
            "feeding", () -> AttachmentType.builder(Metabolism::new).build());
    /** Durability multipliers from ARMOR_EVOLUTION.md "Frame statistics": 33/48/45/39 and 88/128/120/104. */
    static final int DORMANT_DURABILITY = 3;

    static final DeferredHolder<AttachmentType<?>, AttachmentType<TickQuota>> LOCAL = ATTACHMENTS.register(
            "local_specialties",
            () -> AttachmentType.builder(() -> new TickQuota(128)).build());
    static final DeferredHolder<AttachmentType<?>, AttachmentType<TickQuota>> GLOBAL = ATTACHMENTS.register(
            "global_specialties",
            () -> AttachmentType.builder(() -> new TickQuota(256)).build());
    private static final DeferredRegister<IngredientType<?>> INGREDIENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, InfestusFrontier.MOD_ID);
    static final DeferredHolder<IngredientType<?>, IngredientType<AnatomyIngredient>> ANATOMY =
            INGREDIENTS.register("anatomy", () -> new IngredientType<>(AnatomyIngredient.CODEC));
    private static final Codec<ArmorFrame> FRAME_CODEC =
            Codec.stringResolver(frame -> frame.name().toLowerCase(java.util.Locale.ROOT), name -> switch (name) {
                case "living" -> ArmorFrame.LIVING;
                case "iron" -> ArmorFrame.IRON;
                case "auric" -> ArmorFrame.AURIC;
                default -> null;
            });

    private record RawLearning(int first, int second) {
        DataResult<ArmorLearning> decode() {
            if ((long) first + second > ArmorLearning.MAX)
                return DataResult.error(() -> "Armor practice over capacity");
            return DataResult.success(new ArmorLearning(first, second));
        }
    }

    private static final Codec<ArmorLearning> LEARNING_CODEC = RecordCodecBuilder.<RawLearning>create(instance ->
                    instance.group(
                                    Codec.intRange(0, ArmorLearning.MAX)
                                            .fieldOf("first")
                                            .forGetter(RawLearning::first),
                                    Codec.intRange(0, ArmorLearning.MAX)
                                            .fieldOf("second")
                                            .forGetter(RawLearning::second))
                            .apply(instance, RawLearning::new))
            .comapFlatMap(RawLearning::decode, value -> new RawLearning(value.first(), value.second()));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ArmorFrame>> FRAME =
            COMPONENTS.registerComponentType(
                    "armor_frame",
                    b -> b.persistent(FRAME_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(FRAME_CODEC)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ArmorLearning>> LEARNING =
            COMPONENTS.registerComponentType(
                    "armor_learning",
                    b -> b.persistent(LEARNING_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(LEARNING_CODEC)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HEALING =
            COMPONENTS.registerComponentType(
                    "healing_membrane", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    static final DeferredHolder<AttachmentType<?>, AttachmentType<ArmorPractice>> PRACTICE = ATTACHMENTS.register(
            "armor_practice", () -> AttachmentType.builder(ArmorPractice::new).build());
    public static final DeferredItem<Item> FERROCYTE_PASTE = ITEMS.registerSimpleItem("ferrocyte_paste");
    public static final DeferredItem<Item> AURIC_MYELIN = ITEMS.registerSimpleItem("auric_myelin");
    public static final DeferredItem<Item> HEALING_GRAFT = ITEMS.registerSimpleItem("healing_graft");

    /** Every awakened piece starts with this reserve, empty. */
    public static final Biomass RESERVE_CAPACITY = Biomass.of(40);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BiomassTank>> RESERVE =
            COMPONENTS.registerComponentType(
                    "biomass_reserve",
                    builder -> builder.persistent(BiomassCodecs.TANK).networkSynchronized(BiomassCodecs.TANK_STREAM));
    // Unfused tools store the work count. Either mineral name denotes a fully trained tool.
    private static final Codec<ToolGrowth> GROWTH_CODEC = Codec.either(
                    Codec.intRange(0, ToolGrowth.REQUIRED),
                    Codec.<ToolGrowth.Path>stringResolver(
                            path -> path.name().toLowerCase(java.util.Locale.ROOT), name -> switch (name) {
                                case "iron" -> ToolGrowth.Path.IRON;
                                case "auric" -> ToolGrowth.Path.AURIC;
                                default -> null;
                            }))
            .xmap(
                    value -> value.map(
                            work -> new ToolGrowth(work, ToolGrowth.Path.LIVING),
                            path -> new ToolGrowth(ToolGrowth.REQUIRED, path)),
                    growth -> growth.path() == ToolGrowth.Path.LIVING
                            ? com.mojang.datafixers.util.Either.left(growth.work())
                            : com.mojang.datafixers.util.Either.right(growth.path()));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToolGrowth>> TOOL_GROWTH =
            COMPONENTS.registerComponentType(
                    "tool_growth",
                    b -> b.persistent(GROWTH_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(GROWTH_CODEC)));

    /** A graft is independent of a tool's mineral path. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToolMutation>> TOOL_MUTATION =
            COMPONENTS.registerComponentType(
                    "tool_mutation",
                    builder -> builder.persistent(ToolMutation.CODEC).networkSynchronized(ToolMutation.STREAM_CODEC));

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> DORMANT =
            MATERIALS.register("dormant", () -> material("dormant", 0, 1, 1, 0));
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> AWAKENED =
            MATERIALS.register("awakened", () -> material("awakened", 1, 2, 2, 1));

    /** The refuelling cell: a substrate cell that fills the worn pieces of whoever stands on it. */
    public static final DeferredBlock<FuelPapillaBlock> FUEL_PAPILLA = BLOCKS.registerBlock(
            "fuel_papilla",
            FuelPapillaBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_PINK)
                    .strength(0.6F)
                    .sound(SoundType.GRAVEL));

    /** The papilla as a graft: used on exposed mature substrate it grows the cell. */
    public static final DeferredItem<Item> FUEL_PAPILLA_ITEM = ITEMS.registerItem("fuel_papilla", FuelPapillaItem::new);

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelPapillaBlockEntity>> FUEL_PAPILLA_ENTITY =
            BLOCK_ENTITIES.register(
                    "fuel_papilla",
                    () -> BlockEntityType.Builder.of(FuelPapillaBlockEntity::new, FUEL_PAPILLA.get())
                            .build(null));

    public static final DeferredItem<ArmorItem> DORMANT_HOOD = dormant("dormant_hood", ArmorItem.Type.HELMET);
    public static final DeferredItem<ArmorItem> DORMANT_THORAX = dormant("dormant_thorax", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<ArmorItem> DORMANT_LEGWRAPS = dormant("dormant_legwraps", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<ArmorItem> DORMANT_TREADS = dormant("dormant_treads", ArmorItem.Type.BOOTS);
    public static final DeferredItem<ArmorItem> AWAKENED_HOOD = awakened("awakened_hood", ArmorItem.Type.HELMET);
    public static final DeferredItem<ArmorItem> AWAKENED_THORAX =
            awakened("awakened_thorax", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<ArmorItem> AWAKENED_LEGWRAPS =
            awakened("awakened_legwraps", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<ArmorItem> AWAKENED_TREADS = awakened("awakened_treads", ArmorItem.Type.BOOTS);

    // Dormant tools hit softer than wood and swing no faster; living tools keep their attack and speed figures.
    public static final DeferredItem<PickaxeItem> DORMANT_PICK = ITEMS.register(
            "dormant_pick",
            () -> new PickaxeItem(
                    LivingTiers.DORMANT,
                    new Item.Properties().attributes(PickaxeItem.createAttributes(LivingTiers.DORMANT, 0.0F, -2.8F))));
    public static final DeferredItem<AxeItem> DORMANT_HATCHET = ITEMS.register(
            "dormant_hatchet",
            () -> new AxeItem(
                    LivingTiers.DORMANT,
                    new Item.Properties().attributes(AxeItem.createAttributes(LivingTiers.DORMANT, 3.0F, -3.2F))));
    public static final DeferredItem<ShovelItem> DORMANT_SPADE = ITEMS.register(
            "dormant_spade",
            () -> new ShovelItem(
                    LivingTiers.DORMANT,
                    new Item.Properties().attributes(ShovelItem.createAttributes(LivingTiers.DORMANT, 0.5F, -3.0F))));
    public static final DeferredItem<HoeItem> DORMANT_HOE = ITEMS.register(
            "dormant_hoe",
            () -> new HoeItem(
                    LivingTiers.DORMANT,
                    new Item.Properties().attributes(HoeItem.createAttributes(LivingTiers.DORMANT, -1.0F, -3.0F))));
    public static final DeferredItem<PickaxeItem> LIVING_PICK = ITEMS.register(
            "living_pick",
            () -> new LivingPickItem(living(PickaxeItem.createAttributes(LivingTiers.LIVING, 1.0F, -2.8F))));
    public static final DeferredItem<AxeItem> LIVING_HATCHET = ITEMS.register(
            "living_hatchet",
            () -> new LivingHatchetItem(living(AxeItem.createAttributes(LivingTiers.LIVING, 7.0F, -3.2F))));
    public static final DeferredItem<ShovelItem> LIVING_SPADE = ITEMS.register(
            "living_spade",
            () -> new LivingSpadeItem(living(ShovelItem.createAttributes(LivingTiers.LIVING, 1.5F, -3.0F))));
    public static final DeferredItem<HoeItem> LIVING_HOE = ITEMS.register(
            "living_hoe", () -> new LivingHoeItem(living(HoeItem.createAttributes(LivingTiers.LIVING, -1.0F, -2.0F))));

    // the fangs: a dormant blade bites less than a wooden sword
    public static final DeferredItem<SwordItem> DORMANT_FANG = ITEMS.register(
            "dormant_fang",
            () -> new SwordItem(
                    LivingTiers.DORMANT,
                    new Item.Properties().attributes(SwordItem.createAttributes(LivingTiers.DORMANT, 2, -2.4F))));
    public static final DeferredItem<SwordItem> LIVING_FANG = ITEMS.register(
            "living_fang", () -> new LivingFangItem(living(SwordItem.createAttributes(LivingTiers.LIVING, 2, -2.4F))));

    public static final DeferredItem<BowItem> DORMANT_BOW =
            ITEMS.register("dormant_bow", () -> new BowItem(new Item.Properties().durability(LivingTool.DORMANT_USES)));
    public static final DeferredItem<BowItem> LIVING_BOW =
            ITEMS.register("living_bow", () -> new LivingBowItem(living().durability(LivingTool.LIVING_USES)));
    public static final DeferredItem<CrossbowItem> DORMANT_CROSSBOW = ITEMS.register(
            "dormant_crossbow",
            () -> new CrossbowItem(new Item.Properties()
                    .durability(LivingTool.DORMANT_USES)
                    .component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY)));
    public static final DeferredItem<CrossbowItem> LIVING_CROSSBOW = ITEMS.register(
            "living_crossbow",
            () -> new LivingCrossbowItem(living().durability(LivingTool.LIVING_USES)
                    .component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY)));
    public static final DeferredItem<ShieldItem> DORMANT_SHIELD = ITEMS.register(
            "dormant_shield", () -> new ShieldItem(new Item.Properties().durability(LivingTool.DORMANT_USES)));
    public static final DeferredItem<ShieldItem> LIVING_SHIELD =
            ITEMS.register("living_shield", () -> new LivingShieldItem(living().durability(CombatGear.SHIELD_USES)));

    /** The dormant tools and the fang in their fixed order. */
    public static final List<DeferredItem<? extends Item>> DORMANT_TOOLS =
            List.of(DORMANT_PICK, DORMANT_HATCHET, DORMANT_SPADE, DORMANT_HOE, DORMANT_FANG);
    /** The living tools and the fang in the same order. */
    public static final List<DeferredItem<? extends Item>> LIVING_TOOLS =
            List.of(LIVING_PICK, LIVING_HATCHET, LIVING_SPADE, LIVING_HOE, LIVING_FANG);

    static final ResourceLocation HUD_ID = ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "equipment");

    private EquipmentModule() {}

    private static ArmorMaterial material(String layer, int hood, int thorax, int legwraps, int treads) {
        return new ArmorMaterial(
                Map.of(
                        ArmorItem.Type.HELMET, hood,
                        ArmorItem.Type.CHESTPLATE, thorax,
                        ArmorItem.Type.LEGGINGS, legwraps,
                        ArmorItem.Type.BOOTS, treads),
                5,
                SoundEvents.ARMOR_EQUIP_LEATHER,
                () -> Ingredient.of(Items.ROTTEN_FLESH),
                // one dyeable layer: dye tints it as it tints leather, and trims draw on its vanilla shape
                List.of(new ArmorMaterial.Layer(
                        ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, layer), "", true)),
                0.0F,
                0.0F);
    }

    private static DeferredItem<ArmorItem> dormant(String name, ArmorItem.Type type) {
        return ITEMS.register(
                name,
                () -> new ArmorItem(
                        DORMANT, type, new Item.Properties().durability(type.getDurability(DORMANT_DURABILITY))));
    }

    /** A living tool's properties: its attributes and an empty reserve. */
    private static Item.Properties living(ItemAttributeModifiers attributes) {
        return living().attributes(attributes);
    }

    private static Item.Properties living() {
        return new Item.Properties()
                .component(TOOL_GROWTH.get(), ToolGrowth.NEW)
                .component(RESERVE.get(), BiomassTank.empty(RESERVE_CAPACITY));
    }

    static boolean survival(Player player) {
        return player instanceof ServerPlayer server
                && !(player instanceof FakePlayer)
                && server.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                && player.isAlive();
    }

    private static DeferredItem<ArmorItem> awakened(String name, ArmorItem.Type type) {
        return ITEMS.register(
                name,
                () -> new AwakenedPieceItem(
                        AWAKENED,
                        type,
                        new Item.Properties()
                                .durability(type.getDurability(ArmorFrame.LIVING.durability))
                                .component(FRAME.get(), ArmorFrame.LIVING)
                                .component(HEALING.get(), false)
                                .component(RESERVE.get(), BiomassTank.empty(RESERVE_CAPACITY))));
    }

    private static void useProperties(Item vanilla, Item target, String... keys) {
        for (String name : keys) {
            var key = ResourceLocation.withDefaultNamespace(name);
            var property =
                    net.minecraft.client.renderer.item.ItemProperties.getProperty(vanilla.getDefaultInstance(), key);
            if (property != null) net.minecraft.client.renderer.item.ItemProperties.register(target, key, property);
        }
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(EvolutionMenu::open);
        EquipmentEvents.register();
        Battle.register();
        ArmorEffects.register();
        NeoForge.EVENT_BUS.addListener((org.jd.infestusfrontier.processing.api.InspectEquipmentEvent event) ->
                EvolutionMenu.inspect(event.player, event.chamber));
        ArmorPractice.register();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingShieldItem::blocked);
        MATERIALS.register(modBus);
        COMPONENTS.register(modBus);
        INGREDIENTS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        ATTACHMENTS.register(modBus);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) ->
                    event.enqueueWork(() -> {
                        for (Item item : List.of(
                                LIVING_PICK.get(),
                                LIVING_HATCHET.get(),
                                LIVING_SPADE.get(),
                                LIVING_HOE.get(),
                                LIVING_FANG.get(),
                                LIVING_BOW.get(),
                                LIVING_CROSSBOW.get(),
                                LIVING_SHIELD.get(),
                                AWAKENED_HOOD.get(),
                                AWAKENED_THORAX.get(),
                                AWAKENED_LEGWRAPS.get(),
                                AWAKENED_TREADS.get())) {
                            net.minecraft.client.renderer.item.ItemProperties.register(
                                    item,
                                    ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "specialization"),
                                    (stack, level, entity, seed) -> Traits.state(stack)
                                            .current()
                                            .map(n -> (float) (n.host.tree().indexOf(n) + 1))
                                            .orElse(0f));
                        }
                        for (Item item : List.of(DORMANT_BOW.get(), LIVING_BOW.get()))
                            useProperties(Items.BOW, item, "pull", "pulling");
                        for (Item item : List.of(DORMANT_CROSSBOW.get(), LIVING_CROSSBOW.get()))
                            useProperties(Items.CROSSBOW, item, "pull", "pulling", "charged", "firework");
                        for (Item item : List.of(DORMANT_SHIELD.get(), LIVING_SHIELD.get()))
                            useProperties(Items.SHIELD, item, "blocking");
                        for (Item item : List.of(
                                LIVING_PICK.get(), LIVING_HATCHET.get(), LIVING_SPADE.get(), LIVING_FANG.get())) {
                            net.minecraft.client.renderer.item.ItemProperties.register(
                                    item,
                                    ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "tool_mutation"),
                                    (stack, level, entity, seed) -> stack.has(TOOL_MUTATION.get()) ? 1.0F : 0.0F);
                        }
                    }));
            modBus.addListener((RegisterMenuScreensEvent event) ->
                    event.register(FUEL_PAPILLA_MENU.get(), FuelPapillaScreen::new));
            modBus.addListener(
                    (RegisterMenuScreensEvent event) -> event.register(EVOLUTION_MENU.get(), EvolutionScreen::new));
            modBus.addListener(EquipmentHudScreen::register);
            LivingArmor armor = new LivingArmor(modBus);
            armor.register(
                    ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "dormant"),
                    List.of(DORMANT_HOOD, DORMANT_THORAX, DORMANT_LEGWRAPS, DORMANT_TREADS));
            armor.register(
                    ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, "awakened"),
                    List.of(AWAKENED_HOOD, AWAKENED_THORAX, AWAKENED_LEGWRAPS, AWAKENED_TREADS));
        }
        // a water cauldron washes the dye off, as it washes leather: vanilla's own interaction, listed for these items
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            for (var piece : List.of(
                    DORMANT_HOOD,
                    DORMANT_THORAX,
                    DORMANT_LEGWRAPS,
                    DORMANT_TREADS,
                    AWAKENED_HOOD,
                    AWAKENED_THORAX,
                    AWAKENED_LEGWRAPS,
                    AWAKENED_TREADS)) CauldronInteraction.WATER.map().put(piece.get(), CauldronInteraction.DYED_ITEM);
        }));
        modBus.addListener((RegisterCapabilitiesEvent event) -> {
            event.registerItem(
                    Capabilities.FluidHandler.ITEM,
                    (stack, context) -> new ReserveHandler(stack),
                    AWAKENED_HOOD,
                    AWAKENED_THORAX,
                    AWAKENED_LEGWRAPS,
                    AWAKENED_TREADS,
                    LIVING_PICK,
                    LIVING_HATCHET,
                    LIVING_SPADE,
                    LIVING_HOE,
                    LIVING_FANG,
                    LIVING_BOW,
                    LIVING_CROSSBOW,
                    LIVING_SHIELD);
            event.registerBlockEntity(BiomassCapabilities.BLOCK, FUEL_PAPILLA_ENTITY.get(), (papilla, side) -> papilla);
            event.registerBlockEntity(
                    Capabilities.FluidHandler.BLOCK,
                    FUEL_PAPILLA_ENTITY.get(),
                    (papilla, side) -> BiomassFluids.handler(papilla));
        });
    }
}
