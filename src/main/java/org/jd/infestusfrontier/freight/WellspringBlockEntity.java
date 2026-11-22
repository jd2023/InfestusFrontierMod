package org.jd.infestusfrontier.freight;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.foundation.Refusal;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.core.freight.Receiver;
import org.jd.infestusfrontier.foundation.Persistence;
import org.jd.infestusfrontier.organ.OrganModule;

/**
 * The receiving core of a water route and the only owner of the water delivered to it. It never ticks: a Gullet hands
 * it a whole batch, and its Cisterns give the water out. It holds no other water and makes none.
 */
final class WellspringBlockEntity extends BlockEntity implements MenuProvider {
    private WellspringContents contents = WellspringContents.EMPTY;
    private Optional<CompoundTag> unreadable = Optional.empty();

    WellspringBlockEntity(BlockPos pos, BlockState state) {
        super(FreightModule.WELLSPRING_ENTITY.get(), pos, state);
    }

    int water() {
        return contents.receiver().water();
    }

    private boolean live() {
        return !isRemoved()
                && level != null
                && level.hasChunkAt(worldPosition)
                && level.getBlockEntity(worldPosition) == this;
    }

    /** Why this Wellspring cannot take a batch now, or empty when its body is ready. */
    Optional<Refusal> stop() {
        if (unreadable.isPresent()) return Optional.of(Freight.UNREADABLE);
        if (!live()) return Optional.of(Freight.UNROOTED);
        return RiftBody.of(level, worldPosition) instanceof Outcome.Refused<RiftBody>(Refusal why)
                ? Optional.of(why)
                : Optional.empty();
    }

    /**
     * Takes a whole batch or refuses it and changes nothing. Called by a Gullet in another dimension after it found
     * this core's chunk loaded; every part position is checked loaded here before it is read.
     */
    Optional<Refusal> receive(int amount) {
        if (unreadable.isPresent()) return Optional.of(Freight.DESTINATION_UNREADABLE);
        if (!live()) return Optional.of(Freight.NO_WELLSPRING);
        if (stop().isPresent()) return Optional.of(Freight.DESTINATION_INCOMPLETE);
        Outcome<Receiver> next = contents.receiver().receive(amount);
        if (next instanceof Outcome.Refused<Receiver>(Refusal why)) return Optional.of(why);
        contents = new WellspringContents(((Outcome.Done<Receiver>) next).value());
        setChanged();
        show();
        return Optional.empty();
    }

    /** The water port of one Cistern: it only gives water out, and only while the body is complete. */
    IFluidHandler water(BooleanSupplier attached) {
        return new IFluidHandler() {
            @Override
            public int getTanks() {
                return 1;
            }

            @Override
            public FluidStack getFluidInTank(int tank) {
                return water() == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, water());
            }

            @Override
            public int getTankCapacity(int tank) {
                return Freight.WATER_CAPACITY;
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return stack.is(Fluids.WATER);
            }

            @Override
            public int fill(FluidStack fluid, FluidAction action) {
                return 0;
            }

            @Override
            public FluidStack drain(FluidStack fluid, FluidAction action) {
                return fluid.is(Fluids.WATER) ? drain(fluid.getAmount(), action) : FluidStack.EMPTY;
            }

            @Override
            public FluidStack drain(int maxDrain, FluidAction action) {
                if (maxDrain <= 0 || !attached.getAsBoolean() || stop().isPresent()) return FluidStack.EMPTY;
                int amount = Math.min(maxDrain, water());
                if (amount == 0) return FluidStack.EMPTY;
                if (action.execute()) {
                    contents = new WellspringContents(contents.receiver().drain(amount));
                    setChanged();
                    show();
                }
                return new FluidStack(Fluids.WATER, amount);
            }
        };
    }

    /** Mirrors held water into the block state, so every client sees it (RiftCoreBlock.WORKING). */
    void show() {
        if (level == null || !live()) return;
        BlockState shown = getBlockState().setValue(RiftCoreBlock.WORKING, water() > 0);
        if (shown != getBlockState()) level.setBlock(worldPosition, shown, Block.UPDATE_CLIENTS);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        Optional<WellspringContents> read = Persistence.read(
                WellspringContents.CODEC, tag, registries, FreightModule.LOGGER, "Rift Wellspring " + worldPosition);
        unreadable = read.isEmpty() ? Optional.of(tag.copy()) : Optional.empty();
        contents = read.orElse(WellspringContents.EMPTY);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (unreadable.isPresent()) tag.merge(unreadable.get());
        else Persistence.write(WellspringContents.CODEC, contents, registries, tag);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (unreadable.isPresent())
            components.set(OrganModule.UNREADABLE_SAVE.get(), unreadable.get().copy());
        else components.set(FreightModule.WELLSPRING_CONTENTS.get(), contents);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        CompoundTag raw = input.get(OrganModule.UNREADABLE_SAVE.get());
        if (raw != null) {
            unreadable = Optional.of(raw.copy());
            return;
        }
        WellspringContents carried = input.get(FreightModule.WELLSPRING_CONTENTS.get());
        if (carried != null) contents = carried;
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        for (String key : List.of("water")) tag.remove(key);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FreightMenu(id, inventory, this);
    }
}
