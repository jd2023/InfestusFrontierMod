package org.jd.infestusfrontier.foundation;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * One block entity's saved state under the rule of {@link Persistence}: it owns the bytes kept when the state cannot be
 * read, and keeps them through loading, saving and the item that carries the organ. While it keeps bytes the owner
 * refuses every command with {@link Persistence#CORRUPT}. The owner holds the state itself and hands it in.
 */
public final class SavedState<T> {
    private final MapCodec<T> codec;
    private final Function<T, Optional<String>> check;
    private final DataComponentType<CompoundTag> unreadableSave;
    private final Logger log;
    private final String owner;
    private Optional<CompoundTag> unreadable = Optional.empty();

    /** Saved state that only its codec judges; {@code unreadableSave} carries kept bytes on the item. */
    public SavedState(MapCodec<T> codec, DataComponentType<CompoundTag> unreadableSave, Logger log, String owner) {
        this(codec, value -> Optional.empty(), unreadableSave, log, owner);
    }

    /** As the other constructor; {@code check} also judges loaded and carried state, as {@link Persistence} does. */
    public SavedState(
            MapCodec<T> codec,
            Function<T, Optional<String>> check,
            DataComponentType<CompoundTag> unreadableSave,
            Logger log,
            String owner) {
        this.codec = codec;
        this.check = check;
        this.unreadableSave = unreadableSave;
        this.log = log;
        this.owner = owner;
    }

    /** True while unreadable bytes are kept. */
    public boolean unreadable() {
        return unreadable.isPresent();
    }

    /** The state {@code tag} holds. Empty when it cannot be read; a copy of {@code tag} is then kept. */
    public Optional<T> load(CompoundTag tag, HolderLookup.Provider registries) {
        Optional<T> value = Persistence.read(codec, tag, registries, log, owner, check);
        unreadable = value.isPresent() ? Optional.empty() : Optional.of(tag.copy());
        return value;
    }

    /** Writes the kept bytes back unchanged and nothing of {@code state}; with none kept, writes {@code state}. */
    public void save(CompoundTag tag, HolderLookup.Provider registries, Supplier<T> state) {
        if (unreadable.isPresent()) tag.merge(unreadable.get());
        else Persistence.write(codec, state.get(), registries, tag);
    }

    /** Puts the kept bytes on the item, and nothing else of the state; with none kept, {@code readable} runs. */
    public void collectComponents(DataComponentMap.Builder components, Runnable readable) {
        collectComponents(components, readable, List.of());
    }

    /**
     * As {@link #collectComponents(DataComponentMap.Builder, Runnable)}, but the item carries the kept bytes without
     * the keys in {@code stayBehind}: state that stays with the block, as it does when the save is readable.
     */
    public void collectComponents(DataComponentMap.Builder components, Runnable readable, List<String> stayBehind) {
        if (unreadable.isEmpty()) {
            readable.run();
            return;
        }
        CompoundTag carried = unreadable.get().copy();
        stayBehind.forEach(carried::remove);
        components.set(unreadableSave, carried);
    }

    /**
     * Takes back what the item carries and returns the state the owner adopts. Carried bytes become the kept bytes.
     * Otherwise {@code carried} reads the state from the item; state that fails the check is logged and kept as its
     * encoded tag. Empty when nothing is to be adopted.
     *
     * @param input the block entity's component input: the item's component of a type, or null
     * @param level the owner's level, whose registries encode failed state; an owner outside a level keeps an empty
     *     tag and still refuses
     */
    public Optional<T> applyComponents(
            Function<DataComponentType<CompoundTag>, CompoundTag> input,
            Supplier<Optional<T>> carried,
            @Nullable Level level) {
        return applyComponents(input, carried, value -> Optional.empty(), level);
    }

    /**
     * As {@link #applyComponents(Function, Supplier, Level)}; carried state must also pass {@code carriedCheck}, which
     * judges what an item never carries though a saved block may hold it.
     */
    public Optional<T> applyComponents(
            Function<DataComponentType<CompoundTag>, CompoundTag> input,
            Supplier<Optional<T>> carried,
            Function<T, Optional<String>> carriedCheck,
            @Nullable Level level) {
        CompoundTag bytes = input.apply(unreadableSave);
        if (bytes != null) {
            unreadable = Optional.of(bytes.copy());
            return Optional.empty();
        }
        Optional<T> value = carried.get();
        Optional<String> problem = value.flatMap(check).or(() -> value.flatMap(carriedCheck));
        if (problem.isEmpty()) return value;
        log.warn("{} keeps unreadable carried state: {}", owner, problem.get());
        unreadable = Optional.of(
                level == null
                        ? new CompoundTag()
                        : Persistence.encode(codec, value.orElseThrow(), level.registryAccess()));
        return Optional.empty();
    }
}
