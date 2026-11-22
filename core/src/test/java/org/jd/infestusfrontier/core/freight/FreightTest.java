package org.jd.infestusfrontier.core.freight;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.junit.jupiter.api.Test;

class FreightTest {
    private static Sender sender(int water, int biomass) {
        return new Sender(
                water,
                new BiomassTank(Biomass.of(biomass), Biomass.ZERO, Biomass.of(Freight.BIOMASS_CAPACITY)),
                Optional.empty());
    }

    private static <T> T done(Outcome<T> outcome) {
        return ((Outcome.Done<T>) outcome).value();
    }

    private static Object refusal(Outcome<?> outcome) {
        return ((Outcome.Refused<?>) outcome).refusal();
    }

    @Test
    void aBatchIsOneThousandPerCisternUpToThree() {
        assertEquals(0, Freight.batchSize(0));
        assertEquals(1000, Freight.batchSize(1));
        assertEquals(3000, Freight.batchSize(3));
        assertEquals(3000, Freight.batchSize(4), "a fourth Cistern adds nothing");
        assertThrows(IllegalArgumentException.class, () -> Freight.batchSize(-1));
    }

    @Test
    void costScalesWithTheCisternsShare() {
        assertEquals(Biomass.ZERO, Freight.cost(0));
        assertEquals(Biomass.of(100), Freight.cost(1000));
        assertEquals(Biomass.of(300), Freight.cost(3000));
        assertEquals(Biomass.of(100), Freight.cost(1), "a part share pays a whole share");
    }

    @Test
    void loadingPaysOnceAndMovesTheWaterIntoTheBatch() {
        Sender loaded = done(sender(2500, 250).load(2000));
        assertEquals(500, loaded.water());
        assertEquals(50, loaded.tank().stored().units(), "100 BU for each 1000 mB");
        assertEquals(Optional.of(new Sender.Batch(2000, 0)), loaded.batch());
        assertEquals(2500, loaded.accounted(), "water is conserved inside the sender");
        assertEquals(Freight.TRAVELLING, refusal(loaded.load(500)), "one batch at a time");
    }

    @Test
    void aMissingSupplyTakesNothing() {
        assertEquals(Freight.NO_WATER, refusal(sender(999, 4000).load(1000)));
        assertEquals(Freight.NO_WATER, refusal(sender(5000, 4000).load(0)));
        assertEquals(Freight.NO_BIOMASS, refusal(sender(5000, 99).load(1000)));
        assertEquals(Freight.NO_BIOMASS, refusal(sender(5000, 299).load(3000)), "a larger batch costs more");
    }

    @Test
    void travelCountsLoadedTicksAndStopsAtArrival() {
        Sender loaded = done(sender(1000, 100).load(1000));
        Sender halfway = loaded.travel(100);
        assertFalse(halfway.batch().orElseThrow().arrived());
        assertThrows(IllegalStateException.class, halfway::delivered, "not delivered before it arrives");
        Sender arrived = halfway.travel(500);
        assertEquals(Freight.TRAVEL_TICKS, arrived.batch().orElseThrow().ticks(), "no overshoot to save");
        Sender empty = arrived.delivered();
        assertEquals(Optional.empty(), empty.batch());
        assertEquals(0, empty.accounted());
        assertSame(empty, empty.travel(20), "nothing travels without a batch");
    }

    @Test
    void aReceiverTakesWholeBatchesOrNothing() {
        Receiver almost = new Receiver(Freight.WATER_CAPACITY - 999);
        assertEquals(Freight.DESTINATION_FULL, refusal(almost.receive(1000)));
        assertEquals(Freight.WATER_CAPACITY, done(almost.receive(999)).water());
        assertEquals(3000, done(Receiver.EMPTY.receive(3000)).water());
        assertEquals(1000, new Receiver(3000).drain(2000).water());
        assertThrows(IllegalArgumentException.class, () -> new Receiver(10).drain(11));
    }

    @Test
    void aRouteConservesWaterOverManyBatchesAndFullStops() {
        Sender sender = sender(Freight.WATER_CAPACITY, Freight.BIOMASS_CAPACITY);
        Receiver receiver = new Receiver(2000);
        int drawn = 0;
        for (int pulse = 0; pulse < 400; pulse++) {
            if (sender.batch().isEmpty()) {
                Outcome<Sender> next = sender.load(Freight.batchSize(3));
                if (next instanceof Outcome.Done<Sender>(Sender value)) sender = value;
            } else if (!sender.batch().get().arrived()) sender = sender.travel(20);
            else if (receiver.receive(sender.batch().get().amount()) instanceof Outcome.Done<Receiver>(Receiver r)) {
                receiver = r;
                sender = sender.delivered();
            } else if (pulse % 7 == 0) {
                receiver = receiver.drain(1000);
                drawn += 1000;
            }
            assertEquals(
                    Freight.WATER_CAPACITY + 2000, sender.accounted() + receiver.water() + drawn, "pulse " + pulse);
        }
        assertTrue(drawn > 0, "a full receiver held the last batch back until water was drawn");
        assertEquals(Freight.BIOMASS_CAPACITY - 4 * 300, sender.tank().stored().units(), "four batches paid");
    }

    @Test
    void impossibleStoresAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> sender(Freight.WATER_CAPACITY + 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Sender.Batch(3001, 0));
        assertThrows(IllegalArgumentException.class, () -> new Sender.Batch(1000, Freight.TRAVEL_TICKS + 1));
        assertThrows(IllegalArgumentException.class, () -> new Receiver(-1));
        assertThrows(
                IllegalArgumentException.class,
                () -> sender(Freight.WATER_CAPACITY, 0).fill(1));
        assertThrows(
                IllegalArgumentException.class,
                () -> new Sender(0, BiomassTank.empty(Biomass.of(10)), Optional.empty()));
    }
}
