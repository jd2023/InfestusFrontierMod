package org.jd.infestusfrontier.processing.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jd.infestusfrontier.core.processing.Batch;

/**
 * A running organ batch: the progress, the results promised to the output slots, who started it and the smelting
 * experience it will earn. The promised results are saved so a recipe that disappears cannot lose a batch whose inputs
 * are already consumed. A value: the results are copied in and out and compared item for item. Result {@code n} goes
 * to output slot {@code slot + n}: the {@code result} first, then the {@code byproducts}.
 *
 * <p>A class rather than a record: {@link #advance()} hands its copied results to the batch one tick later instead of
 * copying them again, which a record's canonical constructor cannot do.
 */
public final class OrganBatch implements RunningBatch<OrganBatch> {
    private final Batch batch;
    private final ItemStack result;
    private final List<ItemStack> byproducts;
    private final int slot;
    private final Optional<UUID> starter;
    private final float experience;

    public OrganBatch(
            Batch batch,
            ItemStack result,
            List<ItemStack> byproducts,
            int slot,
            Optional<UUID> starter,
            float experience) {
        if (slot < 0 || slot + 1 + byproducts.size() > BatchOrganContents.MAX_OUTPUTS)
            throw new IllegalArgumentException("results from slot " + slot);
        if (!(experience >= 0 && experience <= BatchOrganContents.MAX_EXPERIENCE))
            throw new IllegalArgumentException("experience " + experience);
        this.batch = batch;
        this.result = result.copy();
        this.byproducts = byproducts.stream().map(ItemStack::copy).toList();
        this.slot = slot;
        this.starter = starter;
        this.experience = experience;
    }

    /** A batch whose results start at the first output slot. */
    public OrganBatch(
            Batch batch, ItemStack result, List<ItemStack> byproducts, Optional<UUID> starter, float experience) {
        this(batch, result, byproducts, 0, starter, experience);
    }

    /** A batch with one result. */
    public OrganBatch(Batch batch, ItemStack result, Optional<UUID> starter, float experience) {
        this(batch, result, List.of(), starter, experience);
    }

    /** {@code running} at the progress {@code batch}, sharing its results: no copy leaves either. */
    private OrganBatch(OrganBatch running, Batch batch) {
        this.batch = batch;
        this.result = running.result;
        this.byproducts = running.byproducts;
        this.slot = running.slot;
        this.starter = running.starter;
        this.experience = running.experience;
    }

    public Batch batch() {
        return batch;
    }

    public ItemStack result() {
        return result.copy();
    }

    public List<ItemStack> byproducts() {
        return byproducts.stream().map(ItemStack::copy).toList();
    }

    /** The output slot of the {@link #result()}; the byproducts go to the slots after it. */
    public int slot() {
        return slot;
    }

    @Override
    public Optional<UUID> starter() {
        return starter;
    }

    public float experience() {
        return experience;
    }

    /** Every result, in output slot order, the first for output slot {@link #slot()}. */
    public List<ItemStack> results() {
        List<ItemStack> all = new ArrayList<>();
        all.add(result());
        all.addAll(byproducts());
        return all;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof OrganBatch that
                && batch.equals(that.batch)
                && ItemStack.matches(result, that.result)
                && ItemStack.listMatches(byproducts, that.byproducts)
                && slot == that.slot
                && starter.equals(that.starter)
                && experience == that.experience;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                batch,
                ItemStack.hashItemAndComponents(result),
                ItemStack.hashStackList(byproducts),
                slot,
                starter,
                experience);
    }

    @Override
    public String toString() {
        return "OrganBatch[batch=" + batch + ", result=" + result + ", byproducts=" + byproducts + ", slot=" + slot
                + ", starter=" + starter + ", experience=" + experience + "]";
    }

    public static final Codec<OrganBatch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Batches.CODEC.fieldOf("batch").forGetter(OrganBatch::batch),
                    ItemStack.CODEC.fieldOf("result").forGetter(OrganBatch::result),
                    ItemStack.CODEC
                            .listOf(0, OrganBatchRecipe.MAX_BYPRODUCTS)
                            .optionalFieldOf("byproducts", List.of())
                            .forGetter(OrganBatch::byproducts),
                    Codec.intRange(0, BatchOrganContents.MAX_OUTPUTS - 1)
                            .optionalFieldOf("slot", 0)
                            .forGetter(OrganBatch::slot),
                    UUIDUtil.CODEC.optionalFieldOf("starter").forGetter(OrganBatch::starter),
                    Codec.floatRange(0, BatchOrganContents.MAX_EXPERIENCE)
                            .optionalFieldOf("experience", 0f)
                            .forGetter(OrganBatch::experience))
            .apply(instance, OrganBatch::new));

    @Override
    public Optional<ResourceLocation> recipe() {
        return Optional.ofNullable(ResourceLocation.tryParse(batch.recipe()));
    }

    /** One loaded tick of work; a finished batch stays this batch. */
    @Override
    public OrganBatch advance() {
        Batch next = batch.advance();
        return next == batch ? this : new OrganBatch(this, next);
    }

    @Override
    public boolean isDone() {
        return batch.isDone();
    }
}
