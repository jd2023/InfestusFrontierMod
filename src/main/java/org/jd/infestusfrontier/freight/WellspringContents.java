package org.jd.infestusfrontier.freight;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.core.freight.Receiver;

/** What a Rift Wellspring saves and carries on its item: the water delivered to it. */
record WellspringContents(Receiver receiver) {
    static final WellspringContents EMPTY = new WellspringContents(Receiver.EMPTY);
    static final MapCodec<WellspringContents> CODEC =
            RecordCodecBuilder.mapCodec(i -> i.group(Codec.intRange(0, Freight.WATER_CAPACITY)
                            .xmap(Receiver::new, Receiver::water)
                            .fieldOf("water")
                            .forGetter(WellspringContents::receiver))
                    .apply(i, WellspringContents::new));
}
