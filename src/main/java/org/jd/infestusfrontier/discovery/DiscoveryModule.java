package org.jd.infestusfrontier.discovery;

import java.util.List;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.control.ControlModule;
import org.jd.infestusfrontier.cultivation.CultivationModule;
import org.jd.infestusfrontier.defense.DefenseModule;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.equipment.EquipmentModule;
import org.jd.infestusfrontier.genetics.GeneticsModule;
import org.jd.infestusfrontier.genetics.api.GenomeCompletedEvent;
import org.jd.infestusfrontier.interaction.InteractionModule;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.mineral.MineralModule;
import org.jd.infestusfrontier.mining.MiningModule;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.organ.api.AutomaticWorkEvent;
import org.jd.infestusfrontier.organ.api.WorkshopActionEvent;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.processing.api.OrganBatchCompletedEvent;
import org.jd.infestusfrontier.storage.StorageModule;
import org.jd.infestusfrontier.storage.api.BiomassBucketEvent;

/** Owner of recipe reveal, advancements and guide prerequisites. Ships the creative tab. */
public final class DiscoveryModule {
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, InfestusFrontier.MOD_ID);

    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, InfestusFrontier.MOD_ID);

    static final DeferredHolder<CriterionTrigger<?>, OrganTriggers.OrganBatchCompleted> ORGAN_BATCH_COMPLETED =
            TRIGGERS.register("organ_batch_completed", OrganTriggers.OrganBatchCompleted::new);
    static final DeferredHolder<CriterionTrigger<?>, OrganTriggers.AutomaticWork> AUTOMATIC_WORK =
            TRIGGERS.register("automatic_work", OrganTriggers.AutomaticWork::new);
    static final DeferredHolder<CriterionTrigger<?>, OrganTriggers.WorkshopAction> WORKSHOP_ACTION =
            TRIGGERS.register("workshop_action", OrganTriggers.WorkshopAction::new);
    static final DeferredHolder<CriterionTrigger<?>, OrganTriggers.BiomassBucket> BIOMASS_BUCKET =
            TRIGGERS.register("biomass_bucket", OrganTriggers.BiomassBucket::new);
    static final DeferredHolder<CriterionTrigger<?>, OrganTriggers.GenomeCompleted> GENOME_COMPLETED =
            TRIGGERS.register("genome_completed", OrganTriggers.GenomeCompleted::new);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.infestusfrontier.main"))
                    .icon(() -> new ItemStack(EcologyModule.SPORE_CULTURE.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(EcologyModule.SPORE_CULTURE.get());
                        output.accept(EcologyModule.DEAD_TISSUE.get());
                        output.accept(EcologyModule.INFECTED_LOG_ITEM.get());
                        output.accept(EcologyModule.BLIGHTED_LEAVES_ITEM.get());
                        output.accept(EcologyModule.LIVING_WALL_ITEM.get());
                        output.accept(EcologyModule.RIBBED_WALL_ITEM.get());
                        output.accept(EcologyModule.CALCIFIED_WALL_ITEM.get());
                        output.accept(EcologyModule.SKELETAL_GRAFT.get());
                        output.accept(EcologyModule.CALCIFYING_GRAFT.get());
                        output.accept(EcologyModule.MEMBRANE_WINDOW_ITEM.get());
                        output.accept(EcologyModule.SPHINCTER_DOOR_ITEM.get());
                        output.accept(EcologyModule.LIVING_SUBSTRATE_ITEM.get());
                        output.accept(OrganModule.ORGAN_BUD_ITEM.get());
                        output.accept(MiningModule.LEACHING_POD_ITEM.get());
                        output.accept(MiningModule.LEACHED_ROCK_ITEM.get());
                        output.accept(MiningModule.TUNNEL_ROOT_ITEM.get());
                        output.accept(MiningModule.ROOT_SEGMENT.get());
                        output.accept(MiningModule.ROOT_CELL_ITEM.get());
                        output.accept(MiningModule.ROOT_TREAD_ITEM.get());
                        output.accept(MiningModule.FRACTURE_JAW_ITEM.get());
                        output.accept(org.jd.infestusfrontier.vigil.VigilModule.NEST_ITEM.get());
                        output.accept(org.jd.infestusfrontier.vigil.VigilModule.FEEDER_ITEM.get());
                        output.accept(org.jd.infestusfrontier.vigil.VigilModule.EGG.get());
                        output.accept(org.jd.infestusfrontier.power.PowerModule.HEART);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.RECEIVER);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.DRIVER);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.COLLECTOR);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.BOILER);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.GENERATOR);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.OUTLET);
                        output.accept(org.jd.infestusfrontier.power.PowerModule.HEAT_CAPSULE.get());
                        output.accept(org.jd.infestusfrontier.power.PowerModule.HOT_CAPSULE.get());
                        output.accept(org.jd.infestusfrontier.power.PowerModule.CELL.get());
                        output.accept(org.jd.infestusfrontier.power.PowerModule.CHARGED_CELL.get());
                        output.accept(org.jd.infestusfrontier.freight.FreightModule.GULLET);
                        output.accept(org.jd.infestusfrontier.freight.FreightModule.WELLSPRING);
                        output.accept(org.jd.infestusfrontier.freight.FreightModule.SAC);
                        output.accept(org.jd.infestusfrontier.freight.FreightModule.CISTERN);
                        output.accept(org.jd.infestusfrontier.freight.FreightModule.CONSTRUCT.get());
                        output.accept(org.jd.infestusfrontier.freight.FreightModule.TETHER.get());

                        output.accept(MiningModule.WORK_BED_ITEM.get());
                        output.accept(MiningModule.COLLECTION_CILIA_ITEM.get());
                        output.accept(MiningModule.SURVEYED_TISSUE_ITEM.get());
                        output.accept(MiningModule.STRUCTURE_GROWER_ITEM.get());
                        output.accept(GeneticsModule.SAMPLING_NEEDLE.get());
                        output.accept(GeneticsModule.PIG_DNA_SAMPLE.get());
                        GeneticsModule.SAMPLES.forEach(sample -> output.accept(sample.get()));
                        EquipmentModule.CONSTRUCTS.entrySet().stream()
                                .sorted(java.util.Map.Entry.comparingByKey())
                                .forEach(c -> output.accept(c.getValue().get()));
                        output.accept(GeneticsModule.ENDERMAN_DNA_SAMPLE.get());
                        output.accept(GeneticsModule.DNA_BANK_ITEM.get());
                        output.accept(MiningModule.STAIRS_CONSTRUCT.get());
                        output.accept(MiningModule.WIDER_SECTION_CONSTRUCT.get());
                        output.accept(ProcessingModule.DIGESTIVE_SAC_ITEM.get());
                        output.accept(StorageModule.BIOMASS_BLADDER_ITEM.get());
                        output.accept(StorageModule.BIOMASS_BUCKET.get());
                        output.accept(StorageModule.RESERVOIR_CELL_ITEM.get());
                        output.accept(StorageModule.CAPSULE_STEM_ITEM.get());
                        output.accept(StorageModule.ITEM_CAPSULE_ITEM.get());
                        output.accept(StorageModule.MIXED_CRAW_ITEM.get());
                        output.accept(StorageModule.LARDER_ITEM.get());
                        output.accept(ProcessingModule.CULTURE_BOWL_ITEM.get());
                        output.accept(ProcessingModule.MEMBRANE_RACK_ITEM.get());
                        output.accept(ProcessingModule.MEMBRANE_SHEET.get());
                        output.accept(ProcessingModule.BONE_LOOM_ITEM.get());
                        output.accept(ProcessingModule.BONE_PLATE.get());
                        output.accept(ProcessingModule.AWAKENING_CRADLE_ITEM.get());
                        output.accept(ProcessingModule.BIO_FURNACE_ITEM.get());
                        output.accept(ProcessingModule.MINERAL_GIZZARD_ITEM.get());
                        output.accept(ProcessingModule.WASHING_KIDNEY_ITEM.get());
                        output.accept(ProcessingModule.SHAPING_PALM_ITEM.get());
                        output.accept(MineralModule.IRON_DUST.get());
                        output.accept(MineralModule.GOLD_DUST.get());
                        output.accept(MineralModule.COPPER_DUST.get());
                        for (ItemStack tailings : MineralModule.freshTailings()) output.accept(tailings);
                        output.accept(MineralModule.ROCK_RESIDUE.get());
                        output.accept(ProcessingModule.ACTIVATION_CYST_ITEM.get());
                        output.accept(ProcessingModule.MUTATION_CHAMBER_ITEM.get());
                        for (var treatment : List.of(
                                ProcessingModule.FUSION_BINDER,
                                EquipmentModule.FERROCYTE_PASTE,
                                EquipmentModule.AURIC_MYELIN,
                                EquipmentModule.HEALING_GRAFT,
                                ProcessingModule.ELASTIC_GEL,
                                CultivationModule.ROOTING_GEL,
                                LogisticsModule.CAPILLARY_GEL,
                                LogisticsModule.CONTRACTILE_FIBER,
                                LogisticsModule.FILTER_MEMBRANE,
                                LogisticsModule.SEALING_RESIN,
                                ProcessingModule.SYNAPTIC_GEL)) output.accept(treatment.get());
                        output.accept(LogisticsModule.BIOMASS_VEIN_ITEM.get());
                        output.accept(LogisticsModule.FLUID_VEIN_ITEM.get());
                        output.accept(LogisticsModule.ITEM_VEIN_ITEM.get());
                        output.accept(LogisticsModule.SEPTUM_CROSSING_ITEM.get());
                        output.accept(LogisticsModule.VASCULAR_STITCH_ITEM.get());
                        output.accept(LogisticsModule.VASCULAR_JUNCTION_ITEM.get());
                        output.accept(LogisticsModule.MOUTH_ITEM.get());
                        output.accept(LogisticsModule.FEEDING_LOBE_ITEM.get());
                        output.accept(LogisticsModule.YIELD_LOBE_ITEM.get());
                        output.accept(LogisticsModule.FILTER_VALVE_ITEM.get());
                        output.accept(CultivationModule.CULTIVATION_TISSUE_ITEM.get());
                        output.accept(CultivationModule.SEED_POUCH_ITEM.get());
                        output.accept(CultivationModule.PLANTING_PROBOSCIS_ITEM.get());
                        output.accept(CultivationModule.HARVEST_COROLLA_ITEM.get());
                        output.accept(ProcessingModule.COMPOST_GLAND_ITEM.get());
                        output.accept(ControlModule.SENSOR_POLYP_ITEM.get());
                        output.accept(ControlModule.TREAD_RECEPTOR_ITEM.get());
                        output.accept(EquipmentModule.FUEL_PAPILLA_ITEM.get());
                        for (var piece : List.of(
                                EquipmentModule.DORMANT_HOOD,
                                EquipmentModule.DORMANT_THORAX,
                                EquipmentModule.DORMANT_LEGWRAPS,
                                EquipmentModule.DORMANT_TREADS,
                                EquipmentModule.AWAKENED_HOOD,
                                EquipmentModule.AWAKENED_THORAX,
                                EquipmentModule.AWAKENED_LEGWRAPS,
                                EquipmentModule.AWAKENED_TREADS)) output.accept(piece.get());
                        for (var tool : EquipmentModule.DORMANT_TOOLS) output.accept(tool.get());
                        for (var tool : EquipmentModule.LIVING_TOOLS) output.accept(tool.get());
                        output.accept(EquipmentModule.DORMANT_BOW.get());
                        output.accept(EquipmentModule.DORMANT_CROSSBOW.get());
                        output.accept(EquipmentModule.DORMANT_SHIELD.get());
                        output.accept(EquipmentModule.LIVING_BOW.get());
                        output.accept(EquipmentModule.LIVING_CROSSBOW.get());
                        output.accept(EquipmentModule.LIVING_SHIELD.get());
                        output.accept(DefenseModule.SPINE_SENTRY_ITEM.get());
                        output.accept(DefenseModule.AEROCYTE_BLOOM_ITEM.get());
                        output.accept(InteractionModule.SYNAPTIC_PROBE.get());
                        output.accept(InteractionModule.SURGICAL_BLADE.get());
                    })
                    .build());

    private DiscoveryModule() {}

    public static void register(IEventBus modBus) {
        TABS.register(modBus);
        TRIGGERS.register(modBus);
        NeoForge.EVENT_BUS.addListener(DiscoveryModule::onBatchCompleted);
        NeoForge.EVENT_BUS.addListener(DiscoveryModule::onAutomaticWork);
        NeoForge.EVENT_BUS.addListener(DiscoveryModule::onWorkshopAction);
        NeoForge.EVENT_BUS.addListener(DiscoveryModule::onBucket);
        NeoForge.EVENT_BUS.addListener(DiscoveryModule::onGenomeCompleted);
        NeoForge.EVENT_BUS.addListener(DiscoveryModule::onLogin);
    }

    /** Fires for an online feeder; an offline feeder's credit waits in {@link PendingCredits}. */
    private static void onBatchCompleted(OrganBatchCompletedEvent event) {
        ServerPlayer feeder = event.level().getServer().getPlayerList().getPlayer(event.feeder());
        if (feeder != null) ORGAN_BATCH_COMPLETED.get().trigger(feeder, event.organ(), event.recipe());
        else PendingCredits.get(event.level()).remember(event.feeder(), event.organ(), event.recipe());
    }

    /** Fires for an online steward; an offline steward's credit waits in {@link PendingCredits}. */
    private static void onAutomaticWork(AutomaticWorkEvent event) {
        ServerPlayer steward = event.level().getServer().getPlayerList().getPlayer(event.steward());
        if (steward != null) AUTOMATIC_WORK.get().trigger(steward, event.organ());
        else PendingCredits.get(event.level()).rememberAutomatic(event.steward(), event.organ());
    }

    /** The player is at the screen, so the milestone is theirs at once; nothing waits for a login. */
    private static void onWorkshopAction(WorkshopActionEvent event) {
        WORKSHOP_ACTION.get().trigger(event.player(), event.action());
    }

    private static void onBucket(BiomassBucketEvent event) {
        if (event.player() instanceof ServerPlayer player)
            BIOMASS_BUCKET.get().trigger(player, event.block(), event.inserted());
    }

    /** Fires for an online steward; an offline steward's credit waits in {@link PendingCredits}. */
    private static void onGenomeCompleted(GenomeCompletedEvent event) {
        ServerPlayer steward = event.level().getServer().getPlayerList().getPlayer(event.steward());
        if (steward != null) GENOME_COMPLETED.get().trigger(steward, event.species());
        else PendingCredits.get(event.level()).rememberGenome(event.steward(), event.species());
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            PendingCredits.get(player.serverLevel()).award(player);
    }
}
