package org.jd.infestusfrontier.core.freight;

import java.util.Optional;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.storage.BiomassTank;

/**
 * A Rift Gullet's stores: the water it took in, the biomass that pays for batches and at most one batch in flight.
 * The batch's water and payment are already out of {@code water} and {@code tank}: the sender owns the batch until
 * the destination takes it whole. Every change returns a new value and conserves water.
 */
public record Sender(int water, BiomassTank tank, Optional<Batch> batch) {
    public static final Sender EMPTY =
            new Sender(0, BiomassTank.empty(Biomass.of(Freight.BIOMASS_CAPACITY)), Optional.empty());

    /** {@code amount} mB of water on its way, and the loaded ticks it has travelled. */
    public record Batch(int amount, int ticks) {
        public Batch {
            if (amount <= 0 || amount > Freight.batchSize(Freight.MAX_CISTERNS))
                throw new IllegalArgumentException("batch amount");
            if (ticks < 0 || ticks > Freight.TRAVEL_TICKS) throw new IllegalArgumentException("batch travel");
        }

        public boolean arrived() {
            return ticks >= Freight.TRAVEL_TICKS;
        }
    }

    public Sender {
        if (water < 0 || water > Freight.WATER_CAPACITY) throw new IllegalArgumentException("sender water");
        if (tank.capacity().units() != Freight.BIOMASS_CAPACITY
                || !tank.reserved().isZero()) throw new IllegalArgumentException("sender biomass tank");
    }

    /** Water the stores can still take in through a port. */
    public int room() {
        return Freight.WATER_CAPACITY - water;
    }

    /** Takes in up to {@code offered} mB and returns the new stores; the caller reports {@link #room()} first. */
    public Sender fill(int offered) {
        if (offered < 0 || offered > room()) throw new IllegalArgumentException("fill beyond room");
        return new Sender(Math.addExact(water, offered), tank, batch);
    }

    /** Pays for and loads one batch of {@code amount} mB, or names what is missing and changes nothing. */
    public Outcome<Sender> load(int amount) {
        if (batch.isPresent()) return Outcome.refused(Freight.TRAVELLING);
        if (amount <= 0 || water < amount) return Outcome.refused(Freight.NO_WATER);
        if (!(tank.drain(Freight.cost(amount)) instanceof Outcome.Done<BiomassTank>(BiomassTank paid)))
            return Outcome.refused(Freight.NO_BIOMASS);
        return Outcome.done(new Sender(Math.subtractExact(water, amount), paid, Optional.of(new Batch(amount, 0))));
    }

    /** The batch after {@code ticks} more loaded ticks, never past its arrival. */
    public Sender travel(int ticks) {
        if (ticks < 0) throw new IllegalArgumentException("negative travel");
        return batch.map(b -> new Sender(
                        water,
                        tank,
                        Optional.of(new Batch(b.amount(), Math.min(Freight.TRAVEL_TICKS, b.ticks() + ticks)))))
                .orElse(this);
    }

    /** The stores once the destination took the whole batch. */
    public Sender delivered() {
        if (batch.isEmpty() || !batch.get().arrived()) throw new IllegalStateException("no arrived batch");
        return new Sender(water, tank, Optional.empty());
    }

    /** The sender's own tank after a biomass change. */
    public Sender withTank(BiomassTank next) {
        return new Sender(water, next, batch);
    }

    /** Water this sender accounts for: what it holds plus its batch. */
    public long accounted() {
        return (long) water + batch.map(Batch::amount).orElse(0);
    }
}
