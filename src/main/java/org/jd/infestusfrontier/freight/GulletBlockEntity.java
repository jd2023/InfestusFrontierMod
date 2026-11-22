package org.jd.infestusfrontier.freight;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.foundation.Refusal;
import org.jd.infestusfrontier.core.foundation.RetryGate;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.core.freight.Sender;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.foundation.Persistence;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.organ.api.Steward;
import org.jd.infestusfrontier.organ.api.Stewarded;
import org.jd.infestusfrontier.storage.api.BiomassHandler;
import org.jetbrains.annotations.Nullable;

/**
 * The sending core of a water route and the only owner of the water it took in and of its batch in flight (see
 * docs/design/WATER_FREIGHT.md). A batch's water and payment leave the stores when it is loaded; it travels on the
 * Gullet's own loaded ticks and is handed whole to the Wellspring in one server-thread step, or waits here.
 */
final class GulletBlockEntity extends BlockEntity implements MenuProvider, BiomassHandler, Stewarded {
    static final int PULSE_TICKS = 20;
    private static final FluidStack WATER = new FluidStack(Fluids.WATER, 1);

    private GulletContents contents = GulletContents.EMPTY;
    private Optional<CompoundTag> unreadable = Optional.empty();
    private final Steward steward = new Steward();
    private final RetryGate<Idle> gate = new RetryGate<>();
    private Refusal stop = Freight.NO_DESTINATION;

    /** What an idle Gullet's last refusal depended on; it pulses again only when one of these changed. */
    private record Idle(int water, Biomass biomass, Optional<GlobalPos> destination) {}

    GulletBlockEntity(BlockPos pos, BlockState state) {
        super(FreightModule.GULLET_ENTITY.get(), pos, state);
    }

    @Override
    public Steward steward() {
        return steward;
    }

    Sender sender() {
        return contents.sender();
    }

    Optional<GlobalPos> destination() {
        return contents.destination();
    }

    Refusal stop() {
        return unreadable.isPresent() ? Freight.UNREADABLE : stop;
    }

    /** A part beside the core changed; the body is judged again on the next pulse. */
    void wake() {
        gate.clear();
    }

    private Idle idle() {
        return new Idle(sender().water(), sender().tank().stored(), destination());
    }

    private boolean live() {
        return !isRemoved()
                && level != null
                && level.hasChunkAt(worldPosition)
                && level.getBlockEntity(worldPosition) == this;
    }

    private boolean usable() {
        return unreadable.isEmpty() && live();
    }

    /** Sets the destination a tuned Rift Tether names; a batch in flight goes there. */
    Optional<Refusal> retarget(GlobalPos to) {
        if (unreadable.isPresent()) return Optional.of(Freight.UNREADABLE);
        contents = new GulletContents(sender(), Optional.of(to), contents.pulse());
        gate.clear();
        setChanged();
        return Optional.empty();
    }

    // ---- the biomass port ----

    @Override
    public BiomassTank tank() {
        return sender().tank();
    }

    @Override
    public Outcome<BiomassTank> insert(Biomass amount, boolean simulate) {
        return apply(tank().fill(amount), simulate);
    }

    @Override
    public Outcome<BiomassTank> extract(Biomass amount, boolean simulate) {
        return apply(tank().drain(amount), simulate);
    }

    private Outcome<BiomassTank> apply(Outcome<BiomassTank> result, boolean simulate) {
        if (unreadable.isPresent()) return Outcome.refused(Persistence.CORRUPT);
        if (!live()) return Outcome.refused(Freight.UNROOTED);
        if (!simulate && result instanceof Outcome.Done<BiomassTank>(BiomassTank next)) {
            contents = contents.withSender(sender().withTank(next));
            setChanged();
        }
        return result;
    }

    /** The core's biomass port: every face that has no part, and the unsided view. */
    @Nullable BiomassHandler biomassPort(@Nullable Direction side) {
        if (side != null && side.getAxis().isHorizontal() && getBlockState().getValue(RiftCoreBlock.GRAFTED.get(side)))
            return null;
        return this;
    }

    // ---- the water port ----

    /** The water port of one Cistern: it only accepts plain water, and only while the body is complete. */
    IFluidHandler water(BooleanSupplier attached) {
        return new IFluidHandler() {
            @Override
            public int getTanks() {
                return 1;
            }

            @Override
            public FluidStack getFluidInTank(int tank) {
                return sender().water() == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, sender().water());
            }

            @Override
            public int getTankCapacity(int tank) {
                return Freight.WATER_CAPACITY;
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return FluidStack.isSameFluidSameComponents(stack, WATER);
            }

            @Override
            public int fill(FluidStack fluid, FluidAction action) {
                if (!isFluidValid(0, fluid)
                        || !attached.getAsBoolean()
                        || !usable()
                        || !RiftBody.of(level, worldPosition).isDone()) return 0;
                int amount = Math.min(fluid.getAmount(), sender().room());
                if (amount > 0 && action.execute()) {
                    contents = contents.withSender(sender().fill(amount));
                    setChanged();
                }
                return amount;
            }

            @Override
            public FluidStack drain(FluidStack fluid, FluidAction action) {
                return FluidStack.EMPTY;
            }

            @Override
            public FluidStack drain(int maxDrain, FluidAction action) {
                return FluidStack.EMPTY;
            }
        };
    }

    // ---- work ----

    static void tick(Level level, BlockPos pos, BlockState state, GulletBlockEntity gullet) {
        if (!(level instanceof ServerLevel server) || gullet.unreadable.isPresent()) return;
        Sender sender = gullet.sender();
        if (sender.batch().filter(batch -> !batch.arrived()).isPresent()) {
            gullet.contents = gullet.contents.withSender(sender.travel(1));
            gullet.setChanged();
        }
        if (gullet.contents.pulse() > 0) {
            gullet.contents = new GulletContents(gullet.sender(), gullet.destination(), gullet.contents.pulse() - 1);
            gullet.setChanged();
            return;
        }
        if (gullet.sender().batch().isEmpty() && !gullet.gate.due(gullet.idle())) return;
        if (!server.getData(FreightModule.DIMENSION_WORK).take(server.getGameTime())
                || !server.getServer()
                        .overworld()
                        .getData(FreightModule.SERVER_WORK)
                        .take(server.getServer().overworld().getGameTime())) {
            gullet.stop = Freight.WAITING_TURN;
            return;
        }
        gullet.contents = new GulletContents(gullet.sender(), gullet.destination(), PULSE_TICKS - 1);
        gullet.setChanged();
        gullet.pulse(server);
    }

    private void pulse(ServerLevel server) {
        stop = work(server);
        if (sender().batch().isEmpty() && stop != Freight.TRAVELLING) gate.refused(idle());
        else gate.clear();
        show(sender().batch().isPresent());
    }

    private Refusal work(ServerLevel server) {
        if (!server.dimension().equals(Level.OVERWORLD)) return Freight.WRONG_DIMENSION;
        Outcome<RiftBody> body = RiftBody.of(server, worldPosition);
        if (body instanceof Outcome.Refused<RiftBody>(Refusal why)) return why;
        int cisterns = ((Outcome.Done<RiftBody>) body).value().cisterns();
        if (destination().isEmpty()) return Freight.NO_DESTINATION;
        GlobalPos to = destination().get();
        if (!to.dimension().equals(Level.NETHER)) return Freight.WRONG_DIMENSION;
        Optional<Sender.Batch> batch = sender().batch();
        if (batch.isEmpty()) {
            Outcome<Sender> loaded = sender().load(Freight.batchSize(cisterns));
            if (loaded instanceof Outcome.Refused<Sender>(Refusal why)) return why;
            contents = contents.withSender(((Outcome.Done<Sender>) loaded).value());
            setChanged();
            return Freight.TRAVELLING;
        }
        if (!batch.get().arrived()) return Freight.TRAVELLING;
        ServerLevel far = server.getServer().getLevel(to.dimension());
        if (far == null) return Freight.NO_NETHER;
        // Read nothing of the far end until its chunk is known loaded: freight never loads a chunk.
        if (!far.hasChunkAt(to.pos())) return Freight.DESTINATION_UNLOADED;
        if (!(far.getBlockEntity(to.pos()) instanceof WellspringBlockEntity wellspring)) return Freight.NO_WELLSPRING;
        Optional<Refusal> refused = wellspring.receive(batch.get().amount());
        if (refused.isPresent()) return refused.get();
        contents = contents.withSender(sender().delivered());
        setChanged();
        steward.worked(server, FreightModule.GULLET.getId());
        return Freight.TRAVELLING;
    }

    /** Shows the batch a placed Gullet carried. */
    void showBatch() {
        show(sender().batch().isPresent());
    }

    /** Mirrors a batch on its way into the block state, so every client sees it (RiftCoreBlock.WORKING). */
    private void show(boolean working) {
        if (level == null || !live()) return;
        BlockState shown = getBlockState().setValue(RiftCoreBlock.WORKING, working);
        if (shown != getBlockState()) level.setBlock(worldPosition, shown, Block.UPDATE_CLIENTS);
    }

    // ---- saved state ----

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        Optional<GulletContents> read = Persistence.read(
                GulletContents.CODEC, tag, registries, FreightModule.LOGGER, "Rift Gullet " + worldPosition);
        unreadable = read.isEmpty() ? Optional.of(tag.copy()) : Optional.empty();
        contents = read.orElse(GulletContents.EMPTY);
        steward.load(tag);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (unreadable.isPresent()) tag.merge(unreadable.get());
        else {
            Persistence.write(GulletContents.CODEC, contents, registries, tag);
            steward.save(tag);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (unreadable.isPresent())
            components.set(OrganModule.UNREADABLE_SAVE.get(), unreadable.get().copy());
        else components.set(FreightModule.GULLET_CONTENTS.get(), contents);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        CompoundTag raw = input.get(OrganModule.UNREADABLE_SAVE.get());
        if (raw != null) {
            unreadable = Optional.of(raw.copy());
            return;
        }
        GulletContents carried = input.get(FreightModule.GULLET_CONTENTS.get());
        if (carried != null) contents = new GulletContents(carried.sender(), carried.destination(), 0);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        for (String key : List.of("water", "tank", "batch", "destination", "pulse")) tag.remove(key);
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
