package org.jd.infestusfrontier.freight;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.core.freight.Sender;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.storage.api.BiomassCodecs;

/** What a Rift Gullet saves and carries on its item: its stores, its batch in flight, its destination and its pulse. */
record GulletContents(Sender sender, Optional<GlobalPos> destination, int pulse) {
    static final GulletContents EMPTY = new GulletContents(Sender.EMPTY, Optional.empty(), 0);

    private static final Codec<Sender.Batch> BATCH = RecordCodecBuilder.create(i -> i.group(
                    Codec.intRange(1, Freight.batchSize(Freight.MAX_CISTERNS))
                            .fieldOf("amount")
                            .forGetter(Sender.Batch::amount),
                    Codec.intRange(0, Freight.TRAVEL_TICKS).fieldOf("ticks").forGetter(Sender.Batch::ticks))
            .apply(i, Sender.Batch::new));

    private record Raw(
            int water, BiomassTank tank, Optional<Sender.Batch> batch, Optional<GlobalPos> destination, int pulse) {
        DataResult<GulletContents> checked() {
            if (tank.capacity().units() != Freight.BIOMASS_CAPACITY
                    || !tank.reserved().isZero()) return DataResult.error(() -> "Gullet biomass tank is not its own");
            return DataResult.success(new GulletContents(new Sender(water, tank, batch), destination, pulse));
        }

        static Raw of(GulletContents contents) {
            Sender sender = contents.sender();
            return new Raw(sender.water(), sender.tank(), sender.batch(), contents.destination(), contents.pulse());
        }
    }

    static final MapCodec<GulletContents> CODEC = RecordCodecBuilder.<Raw>mapCodec(i -> i.group(
                            Codec.intRange(0, Freight.WATER_CAPACITY)
                                    .fieldOf("water")
                                    .forGetter(Raw::water),
                            BiomassCodecs.TANK.fieldOf("tank").forGetter(Raw::tank),
                            BATCH.optionalFieldOf("batch").forGetter(Raw::batch),
                            GlobalPos.CODEC.optionalFieldOf("destination").forGetter(Raw::destination),
                            Codec.intRange(0, GulletBlockEntity.PULSE_TICKS)
                                    .optionalFieldOf("pulse", 0)
                                    .forGetter(Raw::pulse))
                    .apply(i, Raw::new))
            .flatXmap(Raw::checked, contents -> DataResult.success(Raw.of(contents)));

    GulletContents withSender(Sender next) {
        return new GulletContents(next, destination, pulse);
    }
}
