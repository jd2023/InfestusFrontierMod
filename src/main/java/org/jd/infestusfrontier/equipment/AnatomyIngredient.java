package org.jd.infestusfrontier.equipment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.crafting.*;

/** The Cradle and restoration must check actual remaining space and actual durability, including grafts. */
record AnatomyIngredient(Item host, boolean restore) implements ICustomIngredient {
    static final MapCodec<AnatomyIngredient> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    BuiltInRegistries.ITEM.byNameCodec().fieldOf("host").forGetter(AnatomyIngredient::host),
                    Codec.BOOL.fieldOf("restore").forGetter(AnatomyIngredient::restore))
            .apply(i, AnatomyIngredient::new));

    @Override
    public boolean test(ItemStack s) {
        if (!s.is(host) || !Traits.living(s)) return false;
        if (restore) return Traits.down(s);
        return !Traits.down(s)
                && !s.has(EquipmentModule.TOOL_MUTATION.get())
                && !AwakenedPieceItem.healing(s)
                && Traits.free(s) > 0;
    }

    @Override
    public Stream<ItemStack> getItems() {
        var sample = new ItemStack(host);
        if (restore) sample.setDamageValue(sample.getMaxDamage() - 1);
        return Stream.of(sample);
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return EquipmentModule.ANATOMY.get();
    }
}
