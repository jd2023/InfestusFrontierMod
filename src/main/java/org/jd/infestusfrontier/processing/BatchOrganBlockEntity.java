package org.jd.infestusfrontier.processing;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.foundation.Refusal;
import org.jd.infestusfrontier.core.organ.OrganHistory;
import org.jd.infestusfrontier.core.processing.Batch;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.foundation.Persistence;
import org.jd.infestusfrontier.foundation.SavedState;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.processing.api.BatchOrganContents;
import org.jd.infestusfrontier.processing.api.OrganBatch;
import org.jd.infestusfrontier.storage.api.BiomassHandler;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * One batch organ: ingredient slots, a water tank, a biomass tank and one running batch, shaped by its
 * {@link BatchOrganKind}. The Bowl, the Rack, the Loom, the Cradle, the Bio-Furnace and the Cyst are this class with
 * different kinds. It runs on its own: whenever its slots, water and biomass can pay for a batch of its {@link BatchBook} and
 * the output has room, the next batch starts, credited to the last player who loaded it by hand. Completed batches
 * carry it through its {@link org.jd.infestusfrontier.core.organ.Growth} stages, shown in the block state.
 */
final class BatchOrganBlockEntity extends BlockEntity implements BiomassHandler, MenuProvider, GeoBlockEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WORKING = RawAnimation.begin().thenLoop("working");
    private static final int BLEND_TICKS = 10;
    private static final List<RawAnimation> GROWN = List.of(
            RawAnimation.begin().thenLoop("grown_0"),
            RawAnimation.begin().thenLoop("grown_1"),
            RawAnimation.begin().thenLoop("grown_2"));

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    static final Refusal NO_SLOT = new Refusal("processing.no_slot");
    /** The {@link #blocked()} bit for a batch that waits because the dirty tank cannot take its dirty water. */
    static final int DIRTY_FULL = 1 << BatchOrganContents.MAX_OUTPUTS;
    /**
     * A running batch marks the organ for saving when it starts, when it finishes, when it is delivered and, while it
     * only advances, once in this many ticks; a save of the chunk loses less progress than this.
     */
    static final int SAVE_TICKS = 20;

    private static final MapCodec<BatchOrganContents> SAVED = BatchOrganContents.CODEC.fieldOf("contents");

    private final BatchOrganKind kind;
    private final SavedState<BatchOrganContents> saved;
    private final ItemStackHandler ingredients;
    private final ItemStackHandler output;
    private final FluidTank water;
    /** What this organ has read from the recipe manager, so an offered item is judged without reading it again. */
    private final BatchBook.Index index = new BatchBook.Index();

    private BiomassTank biomass;
    /** Dirty water: a count in this organ alone. It is in no fluid handler, so no pipe, bucket or vein can reach it. */
    private int dirty;

    private OrganHistory history = OrganHistory.NONE;
    private Optional<OrganBatch> batch = Optional.empty();
    private Optional<UUID> feeder = Optional.empty();
    private float experience;
    /**
     * True while something changed since the last look, so a tick looks again at most once per change: an idle organ
     * for a batch it can start, a finished batch for room in the output. While a batch is held only the output, a
     * load and the recipes set it, as the ingredients and tanks cannot help a batch that is already paid for; its
     * delivery changes the output, so the organ then looks for the next batch with what came in meanwhile.
     */
    private boolean retry = true;
    /**
     * The recipe manager the last look was made with. A completed data reload installs a new manager and a failed one
     * keeps the old, so a different manager means the recipes changed: the next tick looks once more, for every book.
     */
    private RecipeManager recipes;
    /**
     * Bit {@code n} is set while a batch ready to start or to finish has no room for its result in output slot
     * {@code n}; {@link #DIRTY_FULL} while a washing batch has no room for its dirty water.
     */
    private int blocked;

    BatchOrganBlockEntity(BatchOrganKind kind, BlockPos pos, BlockState state) {
        super(kind.entity().get(), pos, state);
        this.kind = kind;
        this.saved = new SavedState<>(
                SAVED, this::check, OrganModule.UNREADABLE_SAVE.get(), ProcessingModule.LOGGER, kind.id());
        this.biomass = BiomassTank.empty(kind.biomassCapacity());
        this.output = new ItemStackHandler(kind.outputs()) {
            @Override
            protected void onContentsChanged(int slot) {
                outputChanged();
            }
        };
        this.ingredients = new ItemStackHandler(kind.slots()) {
            /**
             * One slot per kind of item, and only kinds that one batch can use together with what the other slots
             * hold: a hopper that offers one ingredient fills one slot and is then refused, so it offers the next.
             */
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                if (saved.unreadable() || level == null || stack.isEmpty()) return false;
                List<ItemStack> others = new ArrayList<>();
                for (int other = 0; other < getSlots(); other++)
                    if (other != slot && !getStackInSlot(other).isEmpty()) others.add(getStackInSlot(other));
                return kind.book().takes(level, index, others, stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                inputChanged();
            }
        };
        this.water =
                new FluidTank(
                        kind.waterMb(), stack -> kind.waterMb() > 0 && stack.is(Fluids.WATER) && !saved.unreadable()) {
                    @Override
                    protected void onContentsChanged() {
                        inputChanged();
                    }
                };
    }

    /**
     * The output changed: a batch waiting for room to start or to be delivered may fit now. Its handler calls this, and
     * so does a screen whose click changed an output stack in place.
     */
    void outputChanged() {
        retry = true;
        setChanged();
    }

    /** The ingredients, the water or the biomass changed: an idle organ may start a batch now. */
    private void inputChanged() {
        if (batch.isEmpty()) retry = true;
        setChanged();
    }

    BatchOrganKind kind() {
        return kind;
    }

    FluidTank water() {
        return water;
    }

    /** The dirty water held, in mB. */
    int dirty() {
        return dirty;
    }

    ItemStackHandler ingredients() {
        return ingredients;
    }

    ItemStackHandler output() {
        return output;
    }

    /** The organ for hoppers and pipes: ingredients go in, only the output comes out. */
    IItemHandler ports() {
        return new BatchOrganPorts(ingredients, output);
    }

    /** Whether some slot takes {@code stack} now, running batch or not. */
    boolean accepts(ItemStack stack) {
        for (int slot = 0; slot < kind.slots(); slot++) if (ingredients.isItemValid(slot, stack)) return true;
        return false;
    }

    /** The growth stage, from 0. */
    int stage() {
        return kind.growth().stage(history);
    }

    /** Batches to the next stage, 0 at the last. */
    int toNextStage() {
        return kind.growth().toNext(history);
    }

    /** 0 idle, 1 working, 2 paused for want of a foundation. Matches the menu's state int. */
    int state() {
        if (batch.isEmpty()) return 0;
        return level != null && Organs.hasFoundation(level, worldPosition) ? 1 : 2;
    }

    /** The output slots whose lack of room holds a batch back, one bit each; 0 when nothing waits for room. */
    int blocked() {
        return blocked;
    }

    int percent() {
        return batch.map(b -> b.batch().percent()).orElse(0);
    }

    private boolean outputEmpty() {
        for (int slot = 0; slot < output.getSlots(); slot++)
            if (!output.getStackInSlot(slot).isEmpty()) return false;
        return true;
    }

    boolean isEmpty() {
        if (saved.unreadable()) return false; // the kept bytes are contents too
        if (batch.isPresent()
                || water.getFluidAmount() > 0
                || dirty > 0
                || !biomass.stored().isZero()
                || !outputEmpty()) return false;
        for (int slot = 0; slot < kind.slots(); slot++)
            if (!ingredients.getStackInSlot(slot).isEmpty()) return false;
        return true;
    }

    /**
     * The client plays {@code working} while the block state says so, and {@code grown_<stage>} for the stage it
     * says; nothing else is sent for them.
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(
                this,
                "state",
                BLEND_TICKS,
                state -> state.setAndContinue(
                        state.getAnimatable().getBlockState().getValue(BatchOrganBlock.WORKING) ? WORKING : IDLE)));
        if (kind.grows())
            controllers.add(new AnimationController<>(
                    this,
                    "growth",
                    0,
                    state -> state.setAndContinue(GROWN.get(state.getAnimatable()
                            .getBlockState()
                            .getOptionalValue(BatchOrganBlock.STAGE)
                            .orElse(0)))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animatableCache;
    }

    /** Mirrors whether a batch exists and the growth stage into the block state, so every client can see them. */
    private void show() {
        if (level == null) return;
        BlockState shown = getBlockState().setValue(BatchOrganBlock.WORKING, batch.isPresent());
        if (shown.hasProperty(BatchOrganBlock.STAGE))
            shown = shown.setValue(
                    BatchOrganBlock.STAGE, Math.min(kind.growth().stage(history), BatchOrganBlock.LAST_STAGE));
        if (shown != getBlockState()) level.setBlock(worldPosition, shown, Block.UPDATE_CLIENTS);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, BatchOrganBlockEntity organ) {
        organ.show();
        organ.noticeReload(level);
        if (organ.saved.unreadable() || !Organs.hasFoundation(level, pos)) return;
        if (organ.batch.isEmpty() && organ.retry) organ.start();
        if (organ.batch.isEmpty()) return;
        boolean refused = organ.batch.get().isDone();
        if (refused && !organ.retry) return; // the output had no room for it and has not changed since
        organ.batch = OrganWork.tick(organ.batch, organ::deliver);
        if (organ.batch.isEmpty() || !refused && marks(organ.batch.get().batch())) organ.setChanged();
    }

    /** Whether a batch that just advanced to {@code progress} marks the organ for saving. */
    private static boolean marks(Batch progress) {
        return progress.isDone() || progress.ticksDone() % SAVE_TICKS == 0;
    }

    /**
     * Puts every result of {@code finished} into the output and counts the batch, or, when some slot has no room for
     * its result, puts none: the full slots go into {@link #blocked} and the batch waits until the output or the
     * recipes change. Returns whether the output took the results.
     */
    private boolean deliver(OrganBatch finished) {
        retry = false;
        List<ItemStack> results = finished.results();
        blocked = full(finished.slot(), results);
        if (blocked != 0) return false;
        for (int n = 0; n < results.size(); n++) output.insertItem(finished.slot() + n, results.get(n), false);
        history = history.completed();
        experience = Math.min(BatchOrganContents.MAX_EXPERIENCE, experience + finished.experience());
        OrganWork.completed(level, kind.blockId(), finished);
        return true;
    }

    private void noticeReload(Level level) {
        RecipeManager current = level.getRecipeManager();
        if (current == recipes) return;
        recipes = current;
        retry = true;
    }

    /**
     * The output slots that cannot take their result of {@code results}, which start at output slot {@code first},
     * one bit each; all of them when there are too many.
     */
    private int full(int first, List<ItemStack> results) {
        if (first + results.size() > output.getSlots()) return (1 << output.getSlots()) - 1;
        int full = 0;
        for (int n = 0; n < results.size(); n++)
            if (!output.insertItem(first + n, results.get(n), true).isEmpty()) full |= 1 << (first + n);
        return full;
    }

    /**
     * Starts the first batch of the book the slots, the water and the biomass can pay for and whose result fits the
     * output: takes what the plan says, leaves the rest for the next batch, and spends the water and the biomass now.
     * A washing batch also needs room in the dirty tank for the dirty water it makes, or that much dirty water to
     * take; both change the tank at the start. Looks again only after the next change.
     */
    private void start() {
        retry = false;
        if (level == null) return;
        List<ItemStack> held = new ArrayList<>();
        for (int slot = 0; slot < kind.slots(); slot++) held.add(ingredients.getStackInSlot(slot));
        int waiting = 0;
        for (BatchBook.Plan plan : kind.book().plans(level, index, held, history)) {
            if (water.getFluidAmount() < plan.waterMb()
                    || !biomass.stored().atLeast(plan.biomass())
                    || dirty < plan.dirtyIn()) continue;
            int full = full(plan.slot(), plan.results());
            if (dirty - plan.dirtyIn() + plan.dirtyOut() > kind.dirtyMb()) full |= DIRTY_FULL;
            if (full != 0) { // no room for these results or this dirty water: the batch waits, whole
                waiting |= full;
                continue;
            }
            blocked = 0;
            for (int slot = 0; slot < kind.slots(); slot++) ingredients.extractItem(slot, plan.take()[slot], false);
            water.drain(plan.waterMb(), IFluidHandler.FluidAction.EXECUTE);
            dirty += plan.dirtyOut() - plan.dirtyIn();
            biomass = ((Outcome.Done<BiomassTank>) biomass.drain(plan.biomass())).value();
            batch = Optional.of(new OrganBatch(
                    Batch.start(plan.id(), plan.ticks()),
                    plan.results().get(0),
                    plan.results().subList(1, plan.results().size()),
                    plan.slot(),
                    feeder,
                    plan.experience()));
            setChanged();
            return;
        }
        blocked = waiting;
    }

    /** Gives {@code player} the smelting experience the organ kept, as orbs where the player stands, like a furnace. */
    void awardExperience(Player player) {
        if (experience <= 0 || !(level instanceof ServerLevel server)) return;
        int whole = Mth.floor(experience);
        if (server.random.nextFloat() < Mth.frac(experience)) whole++;
        ExperienceOrb.award(server, player.position(), whole);
        experience = 0;
        setChanged();
    }

    /** Remembers who loaded the organ by hand; the batches that follow are credited to them. */
    void fedBy(Player player) {
        feeder = Optional.of(player.getUUID());
        // Shift-click can grow a stack in place without notifying its item handler.
        inputChanged();
    }

    /** Moves one item from {@code stack} into the first slot that holds the same item and has room, else the first empty slot. */
    Optional<Refusal> insert(ItemStack stack) {
        if (saved.unreadable()) return Optional.of(Persistence.CORRUPT);
        ItemStack one = stack.copyWithCount(1);
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < kind.slots(); slot++) {
                ItemStack held = ingredients.getStackInSlot(slot);
                if ((pass == 0) == held.isEmpty()) continue;
                if (ingredients.insertItem(slot, one, false).isEmpty()) {
                    stack.shrink(1);
                    return Optional.empty();
                }
            }
        }
        return Optional.of(NO_SLOT);
    }

    /**
     * Gives the player the output stack, with the experience that waits with it, else the first non-empty ingredient
     * stack. Returns whether anything moved.
     */
    boolean collect(Player player) {
        ItemStack taken = ItemStack.EMPTY;
        for (int slot = 0; slot < output.getSlots() && taken.isEmpty(); slot++) {
            taken = output.getStackInSlot(slot);
            if (!taken.isEmpty()) output.setStackInSlot(slot, ItemStack.EMPTY);
        }
        if (!taken.isEmpty()) {
            awardExperience(player);
        } else {
            taken = ItemStack.EMPTY;
            for (int slot = 0; slot < kind.slots() && taken.isEmpty(); slot++) {
                taken = ingredients.getStackInSlot(slot);
                if (!taken.isEmpty()) ingredients.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
        if (taken.isEmpty()) return false;
        player.getInventory().placeItemBackInInventory(taken);
        return true;
    }

    @Override
    public BiomassTank tank() {
        return biomass;
    }

    @Override
    public Outcome<BiomassTank> insert(Biomass amount, boolean simulate) {
        return apply(biomass.fill(amount), simulate);
    }

    @Override
    public Outcome<BiomassTank> extract(Biomass amount, boolean simulate) {
        return apply(biomass.drain(amount), simulate);
    }

    private Outcome<BiomassTank> apply(Outcome<BiomassTank> change, boolean simulate) {
        if (saved.unreadable()) return Outcome.refused(Persistence.CORRUPT);
        if (!simulate && change instanceof Outcome.Done<BiomassTank> done) {
            biomass = done.value();
            inputChanged();
        }
        return change;
    }

    private BatchOrganContents contents() {
        List<ItemStack> held = new ArrayList<>();
        for (int slot = 0; slot < kind.slots(); slot++)
            held.add(ingredients.getStackInSlot(slot).copy());
        List<ItemStack> made = new ArrayList<>();
        for (int slot = 0; slot < output.getSlots(); slot++)
            made.add(output.getStackInSlot(slot).copy());
        return new BatchOrganContents(
                held, made, water.getFluidAmount(), biomass, history, batch, feeder, experience, dirty);
    }

    /** Why {@code saved} cannot be installed as a whole, or empty when it fits together. */
    private Optional<String> check(BatchOrganContents saved) {
        if (!saved.biomass().capacity().equals(kind.biomassCapacity()))
            return Optional.of("biomass capacity " + saved.biomass().capacity().units());
        if (saved.ingredients().size() > kind.slots())
            return Optional.of(saved.ingredients().size() + " ingredient slots");
        if (saved.outputs().size() > kind.outputs())
            return Optional.of(saved.outputs().size() + " output slots");
        if (saved.batch().isPresent()
                && saved.batch().get().slot() + saved.batch().get().results().size() > kind.outputs())
            return Optional.of(
                    "a running batch of " + saved.batch().get().results().size() + " results from slot "
                            + saved.batch().get().slot());
        if (saved.waterMb() > kind.waterMb()) return Optional.of(saved.waterMb() + " mB of water");
        if (saved.dirtyMb() > kind.dirtyMb()) return Optional.of(saved.dirtyMb() + " mB of dirty water");
        if (saved.batch().isPresent() && saved.history().completedBatches() == Integer.MAX_VALUE)
            return Optional.of("a running batch that history cannot count");
        return Optional.empty();
    }

    private void restore(BatchOrganContents saved) {
        List<ItemStack> held = saved.ingredients();
        for (int slot = 0; slot < kind.slots(); slot++)
            ingredients.setStackInSlot(slot, slot < held.size() ? held.get(slot) : ItemStack.EMPTY);
        List<ItemStack> made = saved.outputs();
        for (int slot = 0; slot < kind.outputs(); slot++)
            output.setStackInSlot(slot, slot < made.size() ? made.get(slot) : ItemStack.EMPTY);
        water.setFluid(saved.waterMb() > 0 ? new FluidStack(Fluids.WATER, saved.waterMb()) : FluidStack.EMPTY);
        biomass = saved.biomass();
        dirty = saved.dirtyMb();
        history = saved.history();
        batch = saved.batch();
        feeder = saved.feeder();
        experience = saved.experience();
        retry = true;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        saved.load(tag, registries).ifPresent(this::restore);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saved.save(tag, registries, this::contents);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        saved.collectComponents(components, () -> components.set(ProcessingModule.BATCH_CONTENTS.get(), contents()));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        saved.applyComponents(
                        input::get, () -> Optional.ofNullable(input.get(ProcessingModule.BATCH_CONTENTS.get())), level)
                .ifPresent(this::restore);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("contents");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(kind.nameKey());
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new BatchOrganMenu(kind.menu().get(), id, inventory, this);
    }
}
