package org.jd.infestusfrontier.cultivation;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jd.infestusfrontier.foundation.SavedState;
import org.jd.infestusfrontier.logistics.LogisticsModule;
import org.jd.infestusfrontier.organ.OrganModule;

/** The bed's water: {@value #CAPACITY_MB} mB, water only, drunk one sip at a time. */
final class CultivationTissueBlockEntity extends BlockEntity {
    static final int CAPACITY_MB = 1000;
    static final int SIP_MB = 5;
    private static final MapCodec<SimpleFluidContent> SAVED = SimpleFluidContent.CODEC.fieldOf("water");

    private final SavedState<SimpleFluidContent> saved = new SavedState<>(
            SAVED,
            CultivationTissueBlockEntity::check,
            OrganModule.UNREADABLE_SAVE.get(),
            CultivationModule.LOGGER,
            "Cultivation Tissue");
    private final FluidTank water = new FluidTank(CAPACITY_MB, stack -> !saved.unreadable() && stack.is(Fluids.WATER)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    CultivationTissueBlockEntity(BlockPos pos, BlockState state) {
        super(CultivationModule.CULTIVATION_TISSUE_ENTITY.get(), pos, state);
    }

    FluidTank water() {
        return water;
    }

    boolean isWet() {
        return water.getFluidAmount() > 0;
    }

    void sip() {
        water.drain(SIP_MB, IFluidHandler.FluidAction.EXECUTE);
    }

    private static Optional<String> check(SimpleFluidContent saved) {
        if (saved.getAmount() > CAPACITY_MB) return Optional.of(saved.getAmount() + " mB in a 1000 mB bed");
        if (!saved.isEmpty() && !saved.is(Fluids.WATER)) return Optional.of("a fluid that is not water");
        return Optional.empty();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        saved.load(tag, registries).ifPresent(state -> water.setFluid(state.copy()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saved.save(tag, registries, () -> SimpleFluidContent.copyOf(water.getFluid()));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        saved.collectComponents(components, () -> {
            if (!water.isEmpty())
                components.set(LogisticsModule.FLUID_CONTENT.get(), SimpleFluidContent.copyOf(water.getFluid()));
        });
    }

    /** Carried water that fails its check is kept as unreadable bytes, never dropped. */
    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        saved.applyComponents(
                        input::get, () -> Optional.ofNullable(input.get(LogisticsModule.FLUID_CONTENT.get())), level)
                .ifPresent(carried -> water.setFluid(carried.copy()));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("water");
    }
}
