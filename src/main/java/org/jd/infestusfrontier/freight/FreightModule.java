package org.jd.infestusfrontier.freight;

import com.mojang.logging.LogUtils;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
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
import org.jd.infestusfrontier.core.foundation.TickQuota;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;
import org.jd.infestusfrontier.storage.api.BiomassFluids;
import org.slf4j.Logger;

/**
 * Owner of water freight, the first LINK-2 route (docs/design/WATER_FREIGHT.md): the Rift Gullet in the Overworld
 * sends whole batches of water to a Rift Wellspring in the Nether. Both are multiblocks of a core, one Rift Sac and one
 * to three Rift Cisterns. The Rift Construct, produced in a DNA Bank from the Enderman genome, is crafted into each Sac.
 * Freight never loads a chunk and keeps no index: each end owns its own water.
 */
public final class FreightModule {
    static final Logger LOGGER = LogUtils.getLogger();
    /** Gullet pulses admitted per dimension per tick, under {@link #SERVER_PULSES} for the whole server. */
    static final int DIMENSION_PULSES = 8;

    static final int SERVER_PULSES = 16;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InfestusFrontier.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InfestusFrontier.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, InfestusFrontier.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, InfestusFrontier.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, InfestusFrontier.MOD_ID);

    public static final DeferredBlock<RiftCoreBlock> GULLET = core("rift_gullet", true);
    public static final DeferredBlock<RiftCoreBlock> WELLSPRING = core("rift_wellspring", false);
    public static final DeferredBlock<RiftPartBlock> SAC = part("rift_sac", RiftPartBlock.SAC_BOXES);
    public static final DeferredBlock<RiftPartBlock> CISTERN = part("rift_cistern", RiftPartBlock.CISTERN_BOXES);

    /** The Enderman-derived genetic construct a DNA Bank makes; crafted into every Rift Sac. */
    public static final DeferredItem<Item> CONSTRUCT = ITEMS.registerSimpleItem("rift_construct");
    /** A reusable tool: tuned on a Wellspring, it sets a Gullet's destination. */
    public static final DeferredItem<RiftTetherItem> TETHER =
            ITEMS.registerItem("rift_tether", RiftTetherItem::new, new Item.Properties().stacksTo(1));

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GulletBlockEntity>> GULLET_ENTITY =
            BLOCK_ENTITIES.register(
                    "rift_gullet",
                    () -> BlockEntityType.Builder.of(GulletBlockEntity::new, GULLET.get())
                            .build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WellspringBlockEntity>> WELLSPRING_ENTITY =
            BLOCK_ENTITIES.register(
                    "rift_wellspring",
                    () -> BlockEntityType.Builder.of(WellspringBlockEntity::new, WELLSPRING.get())
                            .build(null));
    static final DeferredHolder<MenuType<?>, MenuType<FreightMenu>> MENU =
            MENUS.register("rift_core", () -> IMenuTypeExtension.create(FreightMenu::new));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<GulletContents>> GULLET_CONTENTS =
            COMPONENTS.registerComponentType("rift_gullet", b -> b.persistent(GulletContents.CODEC.codec()));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<WellspringContents>> WELLSPRING_CONTENTS =
            COMPONENTS.registerComponentType("rift_wellspring", b -> b.persistent(WellspringContents.CODEC.codec()));
    /** The Wellspring a Rift Tether was tuned on. */
    static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> TUNED =
            COMPONENTS.registerComponentType(
                    "rift_tuned", b -> b.persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC));

    static final DeferredHolder<AttachmentType<?>, AttachmentType<TickQuota>> DIMENSION_WORK = ATTACHMENTS.register(
            "freight_work",
            () -> AttachmentType.builder(() -> new TickQuota(DIMENSION_PULSES)).build());
    static final DeferredHolder<AttachmentType<?>, AttachmentType<TickQuota>> SERVER_WORK = ATTACHMENTS.register(
            "server_freight_work",
            () -> AttachmentType.builder(() -> new TickQuota(SERVER_PULSES)).build());

    private FreightModule() {}

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of()
                .strength(Organs.HARDNESS, Organs.BLAST_RESISTANCE)
                .sound(SoundType.SLIME_BLOCK)
                .noOcclusion();
    }

    private static DeferredBlock<RiftCoreBlock> core(String name, boolean sender) {
        var block = BLOCKS.register(name, () -> new RiftCoreBlock(properties(), sender));
        ITEMS.registerSimpleBlockItem(block, new Item.Properties().stacksTo(1));
        return block;
    }

    private static DeferredBlock<RiftPartBlock> part(String name, double[][] boxes) {
        var block = BLOCKS.register(name, () -> new RiftPartBlock(properties(), boxes));
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    /** The core a Rift part points at, when both are loaded. */
    static Optional<BlockPos> coreOf(Level level, BlockPos part) {
        if (!level.hasChunkAt(part)) return Optional.empty();
        BlockState state = level.getBlockState(part);
        if (!(state.getBlock() instanceof RiftPartBlock)) return Optional.empty();
        BlockPos core = part.relative(state.getValue(RiftPartBlock.FACING));
        return level.hasChunkAt(core) && level.getBlockState(core).getBlock() instanceof RiftCoreBlock
                ? Optional.of(core)
                : Optional.empty();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        MENUS.register(bus);
        ATTACHMENTS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(
                    BiomassCapabilities.BLOCK, GULLET_ENTITY.get(), (gullet, side) -> gullet.biomassPort(side));
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, GULLET_ENTITY.get(), (gullet, side) -> {
                var port = gullet.biomassPort(side);
                return port == null ? null : BiomassFluids.handler(port);
            });
            e.registerBlock(
                    Capabilities.FluidHandler.BLOCK,
                    (level, pos, state, entity, side) -> {
                        if (side == state.getValue(RiftPartBlock.FACING)) return null;
                        BlockPos core = pos.relative(state.getValue(RiftPartBlock.FACING));
                        if (!level.hasChunkAt(core)) return null;
                        java.util.function.BooleanSupplier attached = () -> RiftBody.attached(level, pos, core);
                        if (level.getBlockEntity(core) instanceof GulletBlockEntity gullet)
                            return gullet.water(attached);
                        if (level.getBlockEntity(core) instanceof WellspringBlockEntity wellspring)
                            return wellspring.water(attached);
                        return null;
                    },
                    CISTERN.get());
        });
        if (FMLEnvironment.dist == Dist.CLIENT)
            bus.addListener((RegisterMenuScreensEvent e) -> e.register(MENU.get(), FreightScreen::new));
    }
}
