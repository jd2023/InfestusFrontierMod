package org.jd.infestusfrontier.defense;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jd.infestusfrontier.core.defense.Sentry;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.foundation.Persistence;
import org.jd.infestusfrontier.foundation.SavedState;
import org.jd.infestusfrontier.organ.OrganModule;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.storage.StorageModule;
import org.jd.infestusfrontier.storage.api.BiomassCodecs;
import org.jd.infestusfrontier.storage.api.BiomassHandler;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Shared fuel, loot storage, persistence and bounded targeting for both rooted defenders. */
final class DefenseOrganBlockEntity extends BlockEntity implements BiomassHandler, MenuProvider, GeoBlockEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WORKING = RawAnimation.begin().thenLoop("working");
    private static final int BLEND_TICKS = 3;
    private static final String ITEMS_TAG = "items";
    private final DefenseKind kind;

    /** The saved tank, and the slot count the saved store names when there is one; the store's items load apart. */
    private record Saved(BiomassTank tank, Optional<Integer> storeSlots) {}

    private static final MapCodec<Saved> SAVED = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    BiomassCodecs.TANK.fieldOf("tank").forGetter(Saved::tank),
                    Codec.INT.fieldOf("Size").codec().optionalFieldOf(ITEMS_TAG).forGetter(Saved::storeSlots))
            .apply(instance, Saved::new));

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    private final SavedState<Saved> saved;
    private final ItemStackHandler store = new ItemStackHandler(Sentry.STORE_SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private BiomassTank tank = BiomassTank.empty(Biomass.of(Sentry.CAPACITY));
    private int nextTry;

    DefenseOrganBlockEntity(DefenseKind kind, BlockPos pos, BlockState state) {
        super(kind.entityType(), pos, state);
        this.kind = kind;
        this.saved = new SavedState<>(
                SAVED,
                DefenseOrganBlockEntity::check,
                OrganModule.UNREADABLE_SAVE.get(),
                DefenseModule.LOGGER,
                kind.id());
    }

    DefenseKind kind() {
        return kind;
    }

    /** The store as the world sees it: taken from, never filled. */
    IItemHandler output() {
        return new IItemHandler() {
            @Override
            public int getSlots() {
                return store.getSlots();
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return store.getStackInSlot(slot);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return saved.unreadable() ? ItemStack.EMPTY : store.extractItem(slot, amount, simulate);
            }

            @Override
            public int getSlotLimit(int slot) {
                return store.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return false;
            }
        };
    }

    ItemStackHandler store() {
        return store;
    }

    int availableSlots() {
        int available = 0;
        for (int slot = 0; slot < store.getSlots(); slot++) {
            ItemStack stack = store.getStackInSlot(slot);
            if (stack.isEmpty() || stack.getCount() < Math.min(stack.getMaxStackSize(), store.getSlotLimit(slot)))
                available++;
        }
        return available;
    }

    /**
     * Keeps what a kill of this sentry dropped: each stack goes into the store as far as it fits; what does not fit
     * is handed back to fall as it would have.
     */
    ItemStack keep(ItemStack dropped) {
        if (saved.unreadable()) return dropped;
        ItemStack left = ItemHandlerHelper.insertItemStacked(store, dropped, false);
        if (left.getCount() != dropped.getCount()) setChanged();
        return left;
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, DefenseOrganBlockEntity sentry) {
        if (sentry.nextTry > 0 && --sentry.nextTry > 0) return;
        boolean struck = false;
        int retry = Sentry.RETRY_TICKS;
        if (!sentry.saved.unreadable()
                && Organs.hasFoundation(level, pos)
                && level instanceof ServerLevel server
                && Sentry.works(sentry.tank.stored().units(), sentry.availableSlots(), sentry.kind.cost())) {
            if (server.getServer()
                    .overworld()
                    .getData(DefenseModule.SCANS)
                    .take(server.getServer().getTickCount())) struck = sentry.strike(server);
            else retry = 5 + Math.floorMod(pos.hashCode(), 20);
        }
        sentry.nextTry = struck ? sentry.kind.pulse() : retry;
        BlockState shown = state.setValue(DefenseOrganBlock.WORKING, struck);
        if (shown != state) level.setBlock(pos, shown, Block.UPDATE_CLIENTS);
    }

    /** One strike at the nearest hostile in sight; true when one was struck and paid for. */
    private boolean strike(ServerLevel level) {
        Vec3 eye = eye();
        List<LivingEntity> candidates = new ArrayList<>();
        int[] inspected = {0};
        level.getEntities().get(EntityTypeTest.forClass(LivingEntity.class), reach(), entity -> {
            inspected[0]++;
            if (entity instanceof Enemy && entity.isAlive() && (kind != DefenseKind.AIR || SporePellet.target(entity)))
                candidates.add(entity);
            return inspected[0] >= Sentry.SCAN_LIMIT
                    ? AbortableIterationConsumer.Continuation.ABORT
                    : AbortableIterationConsumer.Continuation.CONTINUE;
        });
        Optional<LivingEntity> prey = candidates.stream()
                .sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(eye)))
                .limit(Sentry.SIGHT_LIMIT)
                .filter(entity -> targets(level, entity, eye))
                .findFirst();
        if (prey.isEmpty()) return false;
        LivingEntity target = prey.get();
        if (kind == DefenseKind.AIR) {
            SporePellet pellet = new SporePellet(DefenseModule.SPORE_PELLET.get(), level);
            pellet.launch(worldPosition, eye, target.getEyePosition());
            if (!level.addFreshEntity(pellet)) return false;
        } else {
            DamageSource spine = new DamageSource(
                    level.damageSources().source(DefenseModule.SPINE).typeHolder(), Vec3.atCenterOf(worldPosition));
            if (!target.hurt(spine, Sentry.DAMAGE)) return false;
            level.sendParticles(
                    ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
        }
        tank = ((Outcome.Done<BiomassTank>) tank.drain(Biomass.of(kind.cost()))).value();
        setChanged();
        level.playSound(
                null,
                worldPosition,
                kind == DefenseKind.AIR ? SoundEvents.SLIME_ATTACK : SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.BLOCKS,
                1.0F,
                0.7F);
        return true;
    }

    /** The firing point clears the organ's collision shape. */
    private Vec3 eye() {
        return Vec3.atBottomCenterOf(worldPosition).add(0, kind == DefenseKind.AIR ? 1.8 : 15.5 / 16.0, 0);
    }

    private AABB reach() {
        return kind == DefenseKind.AIR
                ? new AABB(eye(), eye()).inflate(24)
                : new AABB(worldPosition).inflate(Sentry.REACH, Sentry.RISE, Sentry.REACH);
    }

    /** A hostile, alive and not invulnerable, in reach, whose eyes the socket can see through loaded blocks. */
    private boolean targets(ServerLevel level, LivingEntity entity, Vec3 eye) {
        if (!(entity instanceof Enemy)
                || entity instanceof Player
                || !entity.isAlive()
                || entity.isInvulnerable()
                || !EntitySelector.NO_SPECTATORS.test(entity)) return false;
        Vec3 at = entity.position();
        Vec3 centre = Vec3.atCenterOf(worldPosition);
        if (kind == DefenseKind.AIR) {
            if (!SporePellet.target(entity) || entity.getEyePosition().distanceToSqr(eye) > 24 * 24) return false;
        } else if (!Sentry.inReach(at.x - centre.x, at.y - centre.y, at.z - centre.z)) return false;
        if (!level.hasChunkAt(entity.blockPosition())) return false;
        Vec3 end = entity.getEyePosition();
        if (!DefenseSight.loaded(level, eye, end)) return false;
        HitResult sight = level.clip(new ClipContext(
                eye,
                entity.getEyePosition(),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                CollisionContext.empty()));
        return sight.getType() == HitResult.Type.MISS;
    }

    void dropItems(Level level, BlockPos pos) {
        if (saved.unreadable()) return;
        NonNullList<ItemStack> held = NonNullList.withSize(store.getSlots(), ItemStack.EMPTY);
        for (int slot = 0; slot < store.getSlots(); slot++) held.set(slot, store.getStackInSlot(slot));
        Containers.dropContents(level, pos, new SimpleContainer(held.toArray(new ItemStack[0])));
        for (int slot = 0; slot < store.getSlots(); slot++) store.setStackInSlot(slot, ItemStack.EMPTY);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(
                this,
                "state",
                BLEND_TICKS,
                state -> state.setAndContinue(
                        state.getAnimatable().getBlockState().getValue(DefenseOrganBlock.WORKING) ? WORKING : IDLE)));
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

    /** Biomass arriving wakes a resting sentry within one pulse and never shortens a pulse counting down. */
    private Outcome<BiomassTank> apply(Outcome<BiomassTank> change, boolean simulate) {
        if (saved.unreadable()) return Outcome.refused(Persistence.CORRUPT);
        if (!simulate && change instanceof Outcome.Done<BiomassTank> done) {
            tank = done.value();
            nextTry = Math.min(nextTry, kind.pulse());
            setChanged();
        }
        return change;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.infestusfrontier." + kind.id());
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return saved.unreadable() ? null : new DefenseMenu(id, inventory, this);
    }

    private static Optional<String> check(Saved state) {
        if (state.tank().capacity().units() != Sentry.CAPACITY)
            return Optional.of("tank capacity " + state.tank().capacity().units());
        return state.storeSlots()
                .filter(slots -> slots != Sentry.STORE_SLOTS)
                .map(slots -> "store of " + slots + " slots");
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        Optional<Saved> read = saved.load(tag, registries);
        if (read.isEmpty()) return;
        tank = read.get().tank();
        if (tag.contains(ITEMS_TAG)) store.deserializeNBT(registries, tag.getCompound(ITEMS_TAG));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saved.save(tag, registries, () -> new Saved(tank, Optional.empty()));
        if (!saved.unreadable()) tag.put(ITEMS_TAG, store.serializeNBT(registries));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        saved.collectComponents(components, () -> components.set(StorageModule.TANK.get(), tank));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        saved.applyComponents(
                        input::get,
                        () -> Optional.of(
                                new Saved(input.getOrDefault(StorageModule.TANK.get(), tank), Optional.empty())),
                        level)
                .ifPresent(carried -> tank = carried.tank());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("tank");
    }
}
