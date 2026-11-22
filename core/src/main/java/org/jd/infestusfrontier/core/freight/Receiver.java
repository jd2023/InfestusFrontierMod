package org.jd.infestusfrontier.core.freight;

import org.jd.infestusfrontier.core.foundation.Outcome;

/** A Rift Wellspring's water: only delivered batches add to it, only its ports take from it. */
public record Receiver(int water) {
    public static final Receiver EMPTY = new Receiver(0);

    public Receiver {
        if (water < 0 || water > Freight.WATER_CAPACITY) throw new IllegalArgumentException("receiver water");
    }

    /** Takes a whole batch or refuses it and changes nothing; it never takes part of one. */
    public Outcome<Receiver> receive(int amount) {
        if (amount <= 0) throw new IllegalArgumentException("empty batch");
        if (Freight.WATER_CAPACITY - water < amount) return Outcome.refused(Freight.DESTINATION_FULL);
        return Outcome.done(new Receiver(Math.addExact(water, amount)));
    }

    /** Gives out up to {@code wanted} mB through a port; the result is what is left. */
    public Receiver drain(int amount) {
        if (amount < 0 || amount > water) throw new IllegalArgumentException("drain beyond stock");
        return new Receiver(Math.subtractExact(water, amount));
    }
}
