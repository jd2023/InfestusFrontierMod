package org.jd.infestusfrontier.core.freight;

import java.util.List;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Refusal;

/** Limits, costs and stop reasons of water freight. Every number is a starting value (docs/design/WATER_FREIGHT.md). */
public final class Freight {
    /** Water one endpoint body holds, whatever its Cisterns. */
    public static final int WATER_CAPACITY = 12000;
    /** Biomass a Rift Gullet holds to pay for its batches. */
    public static final int BIOMASS_CAPACITY = 4000;
    /** Cisterns one core takes; each adds this much to a batch. */
    public static final int MAX_CISTERNS = 3;

    public static final int BATCH_PER_CISTERN = 1000;
    /** What sending each Cistern's share of a batch costs. */
    public static final Biomass BIOMASS_PER_CISTERN = Biomass.of(100);
    /** Loaded ticks a batch travels before its Gullet asks the destination to take it. */
    public static final int TRAVEL_TICKS = 200;

    /** Pause: the core is not on a loaded foundation. */
    public static final Refusal UNROOTED = new Refusal("freight.unrooted");
    /** Pause: no loaded Rift Sac faces the core. */
    public static final Refusal NO_SAC = new Refusal("freight.no_sac");
    /** Pause: no loaded Rift Cistern faces the core. */
    public static final Refusal NO_CISTERN = new Refusal("freight.no_cistern");
    /** The Gullet has no destination; tune a Rift Tether on a Wellspring and use it on the Gullet. */
    public static final Refusal NO_DESTINATION = new Refusal("freight.no_destination");
    /** This route runs only from a Gullet in the Overworld to a Wellspring in the Nether. */
    public static final Refusal WRONG_DIMENSION = new Refusal("freight.wrong_dimension");
    /** Less water than one batch. */
    public static final Refusal NO_WATER = new Refusal("freight.no_water");
    /** Less biomass than one batch costs. */
    public static final Refusal NO_BIOMASS = new Refusal("freight.no_biomass");
    /** Not a stop: the batch is on its way. */
    public static final Refusal TRAVELLING = new Refusal("freight.travelling");
    /** Not a stop: the shared work budget had no pulse left this tick; it tries again next tick. */
    public static final Refusal WAITING_TURN = new Refusal("freight.waiting_turn");
    /** The server has no Nether. */
    public static final Refusal NO_NETHER = new Refusal("freight.no_nether");
    /** The destination's chunk is not loaded; the batch waits in the Gullet. */
    public static final Refusal DESTINATION_UNLOADED = new Refusal("freight.destination_unloaded");
    /** No Wellspring core stands at the destination. */
    public static final Refusal NO_WELLSPRING = new Refusal("freight.no_wellspring");
    /** The Wellspring there could not read its saved state and refuses every batch. */
    public static final Refusal DESTINATION_UNREADABLE = new Refusal("freight.destination_unreadable");
    /** The Wellspring there is off its foundation, lacks its Sac or Cistern, or a part of it is unloaded. */
    public static final Refusal DESTINATION_INCOMPLETE = new Refusal("freight.destination_incomplete");
    /** The Wellspring cannot take the whole batch. */
    public static final Refusal DESTINATION_FULL = new Refusal("freight.destination_full");
    /** The Gullet's saved state could not be read; it refuses everything and keeps it. */
    public static final Refusal UNREADABLE = new Refusal("freight.unreadable");
    /** A Rift Tether that has not been used on a Wellspring yet. */
    public static final Refusal UNTUNED = new Refusal("freight.untuned");
    /** A Rift Tether used on something that is not a Rift core. */
    public static final Refusal NOT_A_RIFT = new Refusal("freight.not_a_rift");

    /** Every state a Gullet screen names, in a fixed order: index 0 means sending normally. */
    public static final List<Refusal> STOPS = List.of(
            TRAVELLING,
            WRONG_DIMENSION,
            UNROOTED,
            NO_SAC,
            NO_CISTERN,
            NO_DESTINATION,
            NO_WATER,
            NO_BIOMASS,
            WAITING_TURN,
            NO_NETHER,
            DESTINATION_UNLOADED,
            NO_WELLSPRING,
            DESTINATION_UNREADABLE,
            DESTINATION_INCOMPLETE,
            DESTINATION_FULL,
            UNREADABLE);

    /** Every state a Wellspring screen names: index 0 means ready to receive. */
    public static final List<Refusal> RECEIVER_STOPS =
            List.of(TRAVELLING, UNROOTED, NO_SAC, NO_CISTERN, DESTINATION_FULL, UNREADABLE);

    private Freight() {}

    /** The water a body with {@code cisterns} Cisterns sends in one batch: 0 with none, at most three Cisterns' worth. */
    public static int batchSize(int cisterns) {
        if (cisterns < 0) throw new IllegalArgumentException("Negative cisterns");
        return Math.multiplyExact(Math.min(cisterns, MAX_CISTERNS), BATCH_PER_CISTERN);
    }

    /** What sending a batch of {@code amount} mB costs: each Cistern's share pays its own. */
    public static Biomass cost(int amount) {
        if (amount < 0) throw new IllegalArgumentException("Negative batch");
        return Biomass.of(Math.multiplyExact(Math.ceilDiv(amount, BATCH_PER_CISTERN), BIOMASS_PER_CISTERN.units()));
    }
}
