package org.jd.infestusfrontier.core.equipment;

import java.util.*;
import java.util.stream.Collectors;

/** The persisted identity is the node name. A leaf implies exactly one immutable ancestry. */
public enum Evolution {
    EXCAVATOR(Host.PICK, "turtle"),
    TUNNEL_BORER(EXCAVATOR, "spider"),
    GALLERY_CUTTER(TUNNEL_BORER, "iron_golem"),
    DESCENT_BORER(TUNNEL_BORER, "rabbit"),
    QUARRY_BREAKER(EXCAVATOR, "creeper"),
    BENCH_CUTTER(QUARRY_BREAKER, "skeleton"),
    IMPACT_BREAKER(QUARRY_BREAKER, "slime"),
    PROSPECTOR(Host.PICK, "bat"),
    VEIN_HUNTER(PROSPECTOR, "wolf"),
    BRANCH_FOLLOWER(VEIN_HUNTER, "spider"),
    DEEP_DRILLER(VEIN_HUNTER, "skeleton"),
    ORE_SENSOR(PROSPECTOR, "squid"),
    ECHO_LOCATOR(ORE_SENSOR, "rabbit"),
    ASSAY_PROBE(ORE_SENSOR, "bee"),
    PRECISION_MINER(Host.PICK, "cat"),
    SPECIMEN_EXTRACTOR(PRECISION_MINER, "skeleton"),
    CRYSTAL_HARVESTER(SPECIMEN_EXTRACTOR, "slime"),
    CORE_EXTRACTOR(SPECIMEN_EXTRACTOR, "turtle"),
    REMOTE_EXTRACTOR(PRECISION_MINER, "spider"),
    TENDRIL_PICK(REMOTE_EXTRACTOR, "squid"),
    RETRIEVAL_PICK(REMOTE_EXTRACTOR, "wolf"),
    LUMBERJACK(Host.HATCHET, "iron_golem"),
    TREE_FELLER(LUMBERJACK, "spider"),
    CANOPY_FELLER(TREE_FELLER, "bee"),
    TRUNK_SPLITTER(TREE_FELLER, "turtle"),
    LOGGING_SAW(LUMBERJACK, "skeleton"),
    VERTICAL_SAW(LOGGING_SAW, "rabbit"),
    CROSSCUT_SAW(LOGGING_SAW, "horse"),
    FORESTER(Host.HATCHET, "bee"),
    ORCHARD_KEEPER(FORESTER, "pig"),
    FRUIT_GATHERER(ORCHARD_KEEPER, "cow"),
    SEED_COLLECTOR(ORCHARD_KEEPER, "chicken"),
    REGROWTH(FORESTER, "zombie"),
    ROOT_PLANTER(REGROWTH, "spider"),
    COPPICE_KEEPER(REGROWTH, "cat"),
    WOODWORKER(Host.HATCHET, "skeleton"),
    TIMBER_SHAPER(WOODWORKER, "cat"),
    BARK_STRIPPER(TIMBER_SHAPER, "spider"),
    BEAM_SHAPER(TIMBER_SHAPER, "iron_golem"),
    DISMANTLER(WOODWORKER, "turtle"),
    FRAME_CUTTER(DISMANTLER, "horse"),
    JOINERY_EXTRACTOR(DISMANTLER, "rabbit"),
    EARTHMOVER(Host.SPADE, "turtle"),
    GRADER(EARTHMOVER, "horse"),
    TERRACE_CUTTER(GRADER, "iron_golem"),
    SLOPE_CUTTER(GRADER, "rabbit"),
    TRENCHER(EARTHMOVER, "spider"),
    DRAINAGE_CUTTER(TRENCHER, "skeleton"),
    FOUNDATION_DIGGER(TRENCHER, "creeper"),
    MATERIAL_GATHERER(Host.SPADE, "pig"),
    SEDIMENT_COLLECTOR(MATERIAL_GATHERER, "squid"),
    CLAY_DREDGER(SEDIMENT_COLLECTOR, "cod"),
    SAND_HARVESTER(SEDIMENT_COLLECTOR, "turtle"),
    SIFTER(MATERIAL_GATHERER, "chicken"),
    GRAVEL_SEPARATOR(SIFTER, "skeleton"),
    ORGANIC_SIFTER(SIFTER, "zombie"),
    LANDSCAPER(Host.SPADE, "horse"),
    PATH_MAKER(LANDSCAPER, "rabbit"),
    ROAD_ROLLER(PATH_MAKER, "iron_golem"),
    TRAIL_CUTTER(PATH_MAKER, "wolf"),
    EARTH_SHAPER(LANDSCAPER, "pig"),
    GAP_FILLER(EARTH_SHAPER, "slime"),
    EMBANKMENT_BUILDER(EARTH_SHAPER, "turtle"),
    HARVESTER(Host.HOE, "bee"),
    REAPER(HARVESTER, "skeleton"),
    ROW_REAPER(REAPER, "horse"),
    FIELD_REAPER(REAPER, "spider"),
    SELECTIVE_HARVESTER(HARVESTER, "cat"),
    SEED_SAVER(SELECTIVE_HARVESTER, "chicken"),
    PRODUCE_GATHERER(SELECTIVE_HARVESTER, "pig"),
    CULTIVATOR(Host.HOE, "pig"),
    SOIL_ENGINEER(CULTIVATOR, "turtle"),
    FURROW_MAKER(SOIL_ENGINEER, "horse"),
    BED_MAKER(SOIL_ENGINEER, "cow"),
    NUTRIENT_SUPPLIER(CULTIVATOR, "bee"),
    FERTILIZER_INJECTOR(NUTRIENT_SUPPLIER, "zombie"),
    COMPOST_SPREADER(NUTRIENT_SUPPLIER, "chicken"),
    PLANTER(Host.HOE, "chicken"),
    SEED_DISTRIBUTOR(PLANTER, "bee"),
    ROW_SEEDER(SEED_DISTRIBUTOR, "horse"),
    ORCHARD_SEEDER(SEED_DISTRIBUTOR, "cow"),
    CROP_MAINTAINER(PLANTER, "spider"),
    REPLANTING_TENDRIL(CROP_MAINTAINER, "zombie"),
    IRRIGATION_TENDRIL(CROP_MAINTAINER, "cod"),
    DUELIST(Host.FANG, "cat"),
    RIPOSTE_FANG(DUELIST, "rabbit"),
    COUNTER_FANG(RIPOSTE_FANG, "wolf"),
    DISARMING_FANG(RIPOSTE_FANG, "spider"),
    PIERCING_FANG(DUELIST, "skeleton"),
    ARMOR_SPLITTER(PIERCING_FANG, "iron_golem"),
    NEEDLE_FANG(PIERCING_FANG, "bee"),
    CLEAVER(Host.FANG, "iron_golem"),
    SWEEPING_BLADE(CLEAVER, "horse"),
    CRESCENT_CLEAVER(SWEEPING_BLADE, "skeleton"),
    WHIRLING_CLEAVER(SWEEPING_BLADE, "slime"),
    EXECUTIONER(CLEAVER, "wolf"),
    CRUSHING_FANG(EXECUTIONER, "turtle"),
    SEVERING_FANG(EXECUTIONER, "zombie"),
    PREDATOR(Host.FANG, "wolf"),
    STALKING_FANG(PREDATOR, "cat"),
    AMBUSH_FANG(STALKING_FANG, "bat"),
    PURSUIT_FANG(STALKING_FANG, "rabbit"),
    VENOM_CARRIER(PREDATOR, "cave_spider"),
    NEUROTOXIC_FANG(VENOM_CARRIER, "spider"),
    HEMORRHAGIC_FANG(VENOM_CARRIER, "zombie"),
    MARKSMAN(Host.BOW, "skeleton"),
    LONGSHOT(MARKSMAN, "chicken"),
    FARSTRIKE_BOW(LONGSHOT, "horse"),
    STABILIZED_BOW(LONGSHOT, "cat"),
    WEAK_POINT_HUNTER(MARKSMAN, "wolf"),
    ARMOR_SEEKER(WEAK_POINT_HUNTER, "iron_golem"),
    ANATOMICAL_BOW(WEAK_POINT_HUNTER, "bee"),
    SKIRMISHER(Host.BOW, "rabbit"),
    RAPID_DRAW(SKIRMISHER, "chicken"),
    REFLEX_BOW(RAPID_DRAW, "cat"),
    BURST_BOW(RAPID_DRAW, "bee"),
    MOBILE_ARCHER(SKIRMISHER, "horse"),
    RUNNER_BOW(MOBILE_ARCHER, "wolf"),
    EVASION_BOW(MOBILE_ARCHER, "slime"),
    BIOLOGICAL_ARCHER(Host.BOW, "bee"),
    VENOM_LAUNCHER(BIOLOGICAL_ARCHER, "cave_spider"),
    PARALYTIC_ARROW(VENOM_LAUNCHER, "spider"),
    CORROSIVE_ARROW(VENOM_LAUNCHER, "zombie"),
    SPORE_LAUNCHER(BIOLOGICAL_ARCHER, "squid"),
    CONCEALMENT_CLOUD(SPORE_LAUNCHER, "bat"),
    TRACKING_SPORES(SPORE_LAUNCHER, "wolf"),
    SIEGE_CROSSBOW(Host.CROSSBOW, "iron_golem"),
    BALLISTA(SIEGE_CROSSBOW, "skeleton"),
    IMPALER(BALLISTA, "spider"),
    ARMOR_BREAKER(BALLISTA, "turtle"),
    IMPACT_LAUNCHER(SIEGE_CROSSBOW, "creeper"),
    CONCUSSION_BOLT(IMPACT_LAUNCHER, "slime"),
    FRACTURE_BOLT(IMPACT_LAUNCHER, "zombie"),
    REPEATER(Host.CROSSBOW, "rabbit"),
    MAGAZINE_FEEDER(REPEATER, "chicken"),
    SUSTAINED_REPEATER(MAGAZINE_FEEDER, "horse"),
    BURST_REPEATER(MAGAZINE_FEEDER, "bee"),
    SCATTER_LAUNCHER(REPEATER, "skeleton"),
    FAN_VOLLEY(SCATTER_LAUNCHER, "spider"),
    CLUSTER_VOLLEY(SCATTER_LAUNCHER, "creeper"),
    UTILITY_LAUNCHER(Host.CROSSBOW, "spider"),
    TETHER_LAUNCHER(UTILITY_LAUNCHER, "slime"),
    GRAPPLING_BOLT(TETHER_LAUNCHER, "rabbit"),
    RESTRAINING_BOLT(TETHER_LAUNCHER, "squid"),
    DELIVERY_LAUNCHER(UTILITY_LAUNCHER, "chicken"),
    BEACON_BOLT(DELIVERY_LAUNCHER, "bat"),
    SUPPLY_BOLT(DELIVERY_LAUNCHER, "cow"),
    BULWARK(Host.SHIELD, "turtle"),
    TOWER_SHIELD(BULWARK, "iron_golem"),
    BASTION(TOWER_SHIELD, "skeleton"),
    PHALANX(TOWER_SHIELD, "wolf"),
    ANCHORED_SHIELD(BULWARK, "spider"),
    ROOTED_GUARD(ANCHORED_SHIELD, "horse"),
    BLAST_GUARD(ANCHORED_SHIELD, "creeper"),
    COUNTER_SHIELD(Host.SHIELD, "cat"),
    PARRYING_SHIELD(COUNTER_SHIELD, "rabbit"),
    RIPOSTE_GUARD(PARRYING_SHIELD, "wolf"),
    DEFLECTING_GUARD(PARRYING_SHIELD, "skeleton"),
    BASHING_SHIELD(COUNTER_SHIELD, "iron_golem"),
    RAM_SHIELD(BASHING_SHIELD, "horse"),
    STUNNING_SHIELD(BASHING_SHIELD, "slime"),
    SYMBIOTIC_SHIELD(Host.SHIELD, "slime"),
    ABSORPTION_SHIELD(SYMBIOTIC_SHIELD, "turtle"),
    KINETIC_RESERVOIR(ABSORPTION_SHIELD, "iron_golem"),
    THERMAL_RESERVOIR(ABSORPTION_SHIELD, "creeper"),
    SUPPORT_SHIELD(SYMBIOTIC_SHIELD, "bee"),
    GUARDIAN_MEMBRANE(SUPPORT_SHIELD, "wolf"),
    RECOVERY_MEMBRANE(SUPPORT_SHIELD, "zombie"),
    SCOUT(Host.HOOD, "bat"),
    SENSORY_HUNTER(SCOUT, "wolf"),
    ECHOLOCATION(SENSORY_HUNTER, "squid"),
    SCENT_TRACKER(SENSORY_HUNTER, "cat"),
    SURVEYOR(SCOUT, "spider"),
    TERRAIN_READER(SURVEYOR, "rabbit"),
    BIOLOGICAL_SURVEYOR(SURVEYOR, "bee"),
    ENVIRONMENTAL_ADAPTER(Host.HOOD, "cod"),
    AQUATIC_HOOD(ENVIRONMENTAL_ADAPTER, "squid"),
    GILL_HOOD(AQUATIC_HOOD, "turtle"),
    ABYSSAL_LENS(AQUATIC_HOOD, "bat"),
    FILTER_HOOD(ENVIRONMENTAL_ADAPTER, "sheep"),
    TOXIN_FILTER(FILTER_HOOD, "bee"),
    RESPIRATORY_FILTER(FILTER_HOOD, "slime"),
    COLONY_OBSERVER(Host.HOOD, "bee"),
    DIAGNOSTIC_LENS(COLONY_OBSERVER, "cat"),
    ORGAN_INSPECTOR(DIAGNOSTIC_LENS, "iron_golem"),
    FLOW_INSPECTOR(DIAGNOSTIC_LENS, "cow"),
    COORDINATOR(COLONY_OBSERVER, "wolf"),
    HARVEST_LENS(COORDINATOR, "pig"),
    THREAT_LENS(COORDINATOR, "bat"),
    CARAPACE(Host.THORAX, "turtle"),
    RIGID_PLATES(CARAPACE, "iron_golem"),
    FORTRESS_PLATES(RIGID_PLATES, "zombie"),
    DEFLECTION_PLATES(RIGID_PLATES, "skeleton"),
    REACTIVE_PLATES(CARAPACE, "slime"),
    BLAST_CARAPACE(REACTIVE_PLATES, "creeper"),
    ELASTIC_CARAPACE(REACTIVE_PLATES, "rabbit"),
    METABOLIC_CORE(Host.THORAX, "cow"),
    RESERVOIR(METABOLIC_CORE, "pig"),
    DEEP_RESERVOIR(RESERVOIR, "iron_golem"),
    DISTRIBUTION_CORE(RESERVOIR, "bee"),
    REGENERATOR(METABOLIC_CORE, "zombie"),
    TISSUE_PUMP(REGENERATOR, "spider"),
    SYMBIOTIC_HEART(REGENERATOR, "slime"),
    SUPPORT_ORGAN(Host.THORAX, "bee"),
    FIELD_MEDIC(SUPPORT_ORGAN, "cow"),
    RECOVERY_GLAND(FIELD_MEDIC, "zombie"),
    PURIFICATION_GLAND(FIELD_MEDIC, "cave_spider"),
    COLONY_CARRIER(SUPPORT_ORGAN, "horse"),
    SUPPLY_ORGAN(COLONY_CARRIER, "pig"),
    FEEDING_ORGAN(COLONY_CARRIER, "spider"),
    RUNNER(Host.LEGWRAPS, "horse"),
    ENDURANCE_TENDONS(RUNNER, "cow"),
    MARATHON_STRIDE(ENDURANCE_TENDONS, "wolf"),
    COURIER_STRIDE(ENDURANCE_TENDONS, "pig"),
    ACCELERATION_TENDONS(RUNNER, "rabbit"),
    SPRINT_BURST(ACCELERATION_TENDONS, "creeper"),
    EVASIVE_TENDONS(ACCELERATION_TENDONS, "cat"),
    WORKER(Host.LEGWRAPS, "iron_golem"),
    LOAD_BEARER(WORKER, "cow"),
    HAULING_TENDONS(LOAD_BEARER, "horse"),
    ANCHORED_TENDONS(LOAD_BEARER, "turtle"),
    WORK_BRACE(WORKER, "spider"),
    MINING_BRACE(WORK_BRACE, "skeleton"),
    CULTIVATION_BRACE(WORK_BRACE, "bee"),
    STALKER(Host.LEGWRAPS, "cat"),
    SILENT_MOVEMENT(STALKER, "bat"),
    PADDED_TENDONS(SILENT_MOVEMENT, "sheep"),
    CONCEALMENT_TENDONS(SILENT_MOVEMENT, "squid"),
    AMBUSH_MOVEMENT(STALKER, "wolf"),
    POUNCE_TENDONS(AMBUSH_MOVEMENT, "rabbit"),
    WITHDRAWAL_TENDONS(AMBUSH_MOVEMENT, "slime"),
    CLIMBER(Host.TREADS, "spider"),
    CLIMBING_HOOKS(CLIMBER, "cat"),
    WALL_HOOKS(CLIMBING_HOOKS, "slime"),
    LEDGE_HOOKS(CLIMBING_HOOKS, "rabbit"),
    TERRAIN_GRIP(CLIMBER, "turtle"),
    MOUNTAIN_GRIP(TERRAIN_GRIP, "horse"),
    ADHESIVE_GRIP(TERRAIN_GRIP, "iron_golem"),
    SPRING_TREADS(Host.TREADS, "slime"),
    JUMP_TENDONS(SPRING_TREADS, "rabbit"),
    HIGH_JUMP(JUMP_TENDONS, "chicken"),
    LONG_JUMP(JUMP_TENDONS, "horse"),
    LANDING_TENDONS(SPRING_TREADS, "sheep"),
    CUSHION_PADS(LANDING_TENDONS, "turtle"),
    REBOUND_PADS(LANDING_TENDONS, "creeper"),
    SURFACE_ADAPTER(Host.TREADS, "squid"),
    AQUATIC_FINS(SURFACE_ADAPTER, "cod"),
    RIVER_FINS(AQUATIC_FINS, "horse"),
    DIVING_FINS(AQUATIC_FINS, "skeleton"),
    GROUND_PADS(SURFACE_ADAPTER, "pig"),
    MARSH_PADS(GROUND_PADS, "slime"),
    SNOW_PADS(GROUND_PADS, "rabbit");

    public enum Host {
        PICK,
        HATCHET,
        SPADE,
        HOE,
        FANG,
        BOW,
        CROSSBOW,
        SHIELD,
        HOOD,
        THORAX,
        LEGWRAPS,
        TREADS;

        public boolean armor() {
            return this == HOOD || this == THORAX || this == LEGWRAPS || this == TREADS;
        }

        public List<Evolution> tree() {
            return TREES.get(this);
        }
    }

    public final Host host;
    public final Optional<Evolution> parent;
    public final String id;
    public final List<String> genes;
    public final String construct;
    private static final Map<Host, List<Evolution>> TREES =
            Arrays.stream(values()).collect(Collectors.groupingBy(e -> e.host, Collectors.toUnmodifiableList()));
    private static final Map<String, Evolution> IDS =
            Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(e -> e.id, e -> e));

    Evolution(Host host, String gene) {
        this(host, Optional.empty(), gene);
    }

    Evolution(Evolution parent, String gene) {
        this(parent.host, Optional.of(parent), gene);
    }

    Evolution(Host host, Optional<Evolution> parent, String gene) {
        this.host = host;
        this.parent = parent;
        this.id = name().toLowerCase(Locale.ROOT);
        var list = new ArrayList<>(parent.map(e -> e.genes).orElse(List.of()));
        list.add(gene);
        genes = List.copyOf(list);
        construct = String.join("_", genes) + "_construct";
    }

    public static Optional<Evolution> named(String id) {
        return Optional.ofNullable(IDS.get(id));
    }

    public boolean includes(Evolution e) {
        return this == e || parent.filter(p -> p.includes(e)).isPresent();
    }

    public Evolution root() {
        return parent.map(Evolution::root).orElse(this);
    }

    public int stage() {
        return genes.size();
    }

    public int cost() {
        return switch (stage()) {
            case 1 -> 500;
            case 2 -> 1500;
            default -> 3000;
        };
    }

    public int required() {
        if (host.armor()) return Math.multiplyExact(ArmorLearning.POINT, 3 << (stage() - 1));
        return stage() == 2 ? 16 : 32;
    }

    public boolean eligible(Host item, Optional<Evolution> current, int work) {
        return host == item && parent.equals(current) && work >= required();
    }
}
