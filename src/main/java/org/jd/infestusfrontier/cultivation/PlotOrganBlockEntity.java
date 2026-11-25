package org.jd.infestusfrontier.cultivation;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.foundation.Persistence;
import org.jd.infestusfrontier.foundation.SavedState;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.organ.api.Steward;
import org.jd.infestusfrontier.organ.api.Stewarded;
import org.jd.infestusfrontier.storage.StorageModule;
import org.jd.infestusfrontier.storage.api.BiomassCodecs;
import org.jd.infestusfrontier.storage.api.BiomassHandler;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * What the two plot organs share: a biomass tank of {@value #CAPACITY_BU} BU that pays {@value #COST_BU} BU per act,
 * item slots that stay with the block and drop when it breaks, and one try every {@value #PULSE_TICKS} ticks while
 * work is found, else every {@value #RETRY_TICKS}. A subclass does one act per try. It works only rooted on a
 * foundation.
 */
abstract class PlotOrganBlockEntity extends BlockEntity
        implements BiomassHandler, MenuProvider, GeoBlockEntity, Stewarded {
    static final int CAPACITY_BU = 1000;
    static final Biomass COST = Biomass.of(5);
    static final int PULSE_TICKS = 20;
    static final int RETRY_TICKS = 40;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WORKING = RawAnimation.begin().thenLoop("working");
    private static final int BLEND_TICKS = 5;
    private static final String ITEMS_TAG = "items";
    private static final MapCodec<BiomassTank> SAVED = RecordCodecBuilder.mapCodec(
            instance -> instance.group(BiomassCodecs.TANK.fieldOf("tank").forGetter(tank -> tank))
                    .apply(instance, tank -> tank));

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    private final ResourceLocation id;
    private final SavedState<BiomassTank> saved;
    protected final ItemStackHandler items;
    private final Steward steward = new Steward();
    private BiomassTank tank = BiomassTank.empty(Biomass.of(CAPACITY_BU));
    private int nextTry;

    protected PlotOrganBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, String name, ResourceLocation id, int slots) {
        super(type, pos, state);
        this.id = id;
        this.saved = new SavedState<>(
                SAVED, PlotOrganBlockEntity::check, OrganModule.UNREADABLE_SAVE.get(), CultivationModule.LOGGER, name);
        this.items = new ItemStackHandler(slots) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return !saved.unreadable() && slotTakes(slot, stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
    }

    /** Whether {@code slot} may hold {@code stack}. */
    protected abstract boolean slotTakes(int slot, ItemStack stack);

    /** One act on the plot; true when something happened. The cost is paid here when it did. */
    protected abstract boolean act(ServerLevel level);

    /** Whether a held item goes into the organ instead of opening the screen. */
    boolean takesByHand(ItemStack stack) {
        return false;
    }

    /** Puts one item of {@code stack} into the organ; false when it has no place. */
    boolean insertByHand(ItemStack stack) {
        return false;
    }

    ItemStackHandler items() {
        return items;
    }

    @Override
    public Steward steward() {
        return steward;
    }

    /** True when the tank can pay one act. */
    protected boolean canPay() {
        return tank.stored().atLeast(COST);
    }

    protected void pay() {
        tank = ((Outcome.Done<BiomassTank>) tank.drain(COST)).value();
        setChanged();
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, PlotOrganBlockEntity organ) {
        if (organ.nextTry > 0 && --organ.nextTry > 0) return;
        if (organ.saved.unreadable() || !Organs.hasFoundation(level, pos) || !(level instanceof ServerLevel server))
            return;
        boolean worked = organ.canPay() && organ.act(server);
        organ.nextTry = worked ? PULSE_TICKS : RETRY_TICKS;
        if (worked) organ.steward.worked(server, organ.id);
        BlockState shown = state.setValue(PlotOrganBlock.WORKING, worked);
        if (shown != state) level.setBlock(pos, shown, Block.UPDATE_CLIENTS);
    }

    void dropItems(Level level, BlockPos pos) {
        NonNullList<ItemStack> held = NonNullList.withSize(items.getSlots(), ItemStack.EMPTY);
        for (int slot = 0; slot < items.getSlots(); slot++) held.set(slot, items.getStackInSlot(slot));
        Containers.dropContents(level, pos, new SimpleContainer(held.toArray(new ItemStack[0])));
        for (int slot = 0; slot < items.getSlots(); slot++) items.setStackInSlot(slot, ItemStack.EMPTY);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(
                this,
                "state",
                BLEND_TICKS,
                state -> state.setAndContinue(
                        state.getAnimatable().getBlockState().getValue(PlotOrganBlock.WORKING) ? WORKING : IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animatableCache;
    }

    @Override
    public BiomassTank tank() {
        return tank;
    }

    @Override
    public Outcome<BiomassTank> insert(Biomass amount, boolean simulate) {
        return apply(tank.fill(amount), simulate);
    }

    @Override
    public Outcome<BiomassTank> extract(Biomass amount, boolean simulate) {
        return apply(tank.drain(amount), simulate);
    }

    /**
     * Applies a tank change. Biomass arriving wakes a resting organ within one pulse and never shortens a pulse
     * already counting down, so a Junction topping the tank up cannot hurry the organ.
     */
    private Outcome<BiomassTank> apply(Outcome<BiomassTank> change, boolean simulate) {
        if (saved.unreadable()) return Outcome.refused(Persistence.CORRUPT);
        if (!simulate && change instanceof Outcome.Done<BiomassTank> done) {
            tank = done.value();
            nextTry = Math.min(nextTry, PULSE_TICKS);
            setChanged();
        }
        return change;
    }

    private static Optional<String> check(BiomassTank saved) {
        return saved.capacity().units() == CAPACITY_BU
                ? Optional.empty()
                : Optional.of("tank capacity " + saved.capacity().units());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        Optional<BiomassTank> read = saved.load(tag, registries);
        read.ifPresent(state -> tank = state);
        // Unreadable, the slots and the steward stay in the kept bytes: the slots hold nothing, so breaking the organ
        // spills nothing that its item carries too.
        CompoundTag rest = read.isPresent() ? tag : new CompoundTag();
        items.deserializeNBT(registries, rest.getCompound(ITEMS_TAG));
        steward.load(rest);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saved.save(tag, registries, () -> tank);
        if (saved.unreadable()) return;
        tag.put(ITEMS_TAG, items.serializeNBT(registries));
        steward.save(tag);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        saved.collectComponents(components, () -> components.set(StorageModule.TANK.get(), tank));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        saved.applyComponents(input::get, () -> Optional.of(input.getOrDefault(StorageModule.TANK.get(), tank)), level)
                .ifPresent(carried -> tank = carried);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("tank");
        tag.remove("steward");
    }
}
