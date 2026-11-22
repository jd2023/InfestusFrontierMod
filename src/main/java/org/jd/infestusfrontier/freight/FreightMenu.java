package org.jd.infestusfrontier.freight;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.level.block.Block;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.foundation.Refusal;
import org.jd.infestusfrontier.core.freight.Freight;
import org.jd.infestusfrontier.core.freight.Sender;
import org.jd.infestusfrontier.foundation.menu.OrganMenu;

/**
 * The screen state of a Rift core. A Gullet shows its water, biomass, batch, destination and stop; a Wellspring its
 * water, body and stop. Nothing here decides anything; positions are synced as 16-bit halves, as vanilla syncs shorts.
 */
public final class FreightMenu extends OrganMenu {
    static final int STRIPS = 3;
    private static final int VALUES = 12;
    private final boolean sender;

    FreightMenu(int id, Inventory inventory, GulletBlockEntity gullet) {
        this(
                id,
                inventory,
                at(gullet),
                gullet.getBlockState().getBlock(),
                reading(
                        () -> gullet.sender().water(),
                        () -> gullet.sender().tank().stored().units(),
                        () -> gullet.sender().batch().map(Sender.Batch::amount).orElse(0),
                        () -> gullet.sender().batch().map(Sender.Batch::ticks).orElse(0),
                        () -> Freight.STOPS.indexOf(gullet.stop()),
                        () -> cisterns(gullet),
                        () -> gullet.destination().isPresent() ? 1 : 0,
                        () -> low(gullet.destination().map(p -> p.pos().getX()).orElse(0)),
                        () -> high(gullet.destination().map(p -> p.pos().getX()).orElse(0)),
                        () -> gullet.destination().map(p -> p.pos().getY()).orElse(0),
                        () -> low(gullet.destination().map(p -> p.pos().getZ()).orElse(0)),
                        () -> high(gullet.destination().map(p -> p.pos().getZ()).orElse(0))));
    }

    FreightMenu(int id, Inventory inventory, WellspringBlockEntity wellspring) {
        this(
                id,
                inventory,
                at(wellspring),
                wellspring.getBlockState().getBlock(),
                reading(
                        wellspring::water,
                        () -> 0,
                        () -> 0,
                        () -> 0,
                        () -> Freight.RECEIVER_STOPS.indexOf(wellspring
                                .stop()
                                .orElse(
                                        wellspring.water() > Freight.WATER_CAPACITY - Freight.BATCH_PER_CISTERN
                                                ? Freight.DESTINATION_FULL
                                                : Freight.TRAVELLING)),
                        () -> wellspring.getLevel() == null
                                ? 0
                                : RiftBody.of(wellspring.getLevel(), wellspring.getBlockPos())
                                                instanceof Outcome.Done<RiftBody>(RiftBody body)
                                        ? body.cisterns()
                                        : 0,
                        () -> 0,
                        () -> 0,
                        () -> 0,
                        () -> 0,
                        () -> 0,
                        () -> 0));
    }

    public FreightMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, extra.readBlockPos());
    }

    private FreightMenu(int id, Inventory inventory, BlockPos pos) {
        this(
                id,
                inventory,
                ContainerLevelAccess.create(inventory.player.level(), pos),
                inventory.player.level().getBlockState(pos).getBlock(),
                new SimpleContainerData(VALUES));
    }

    private FreightMenu(int id, Inventory inventory, ContainerLevelAccess access, Block block, ContainerData data) {
        super(FreightModule.MENU.get(), id, access, block, data);
        this.sender = block == FreightModule.GULLET.get();
        addPlayer(inventory, STRIPS);
    }

    private static int cisterns(GulletBlockEntity gullet) {
        return gullet.getLevel() != null
                        && RiftBody.of(gullet.getLevel(), gullet.getBlockPos())
                                instanceof Outcome.Done<RiftBody>(RiftBody body)
                ? body.cisterns()
                : 0;
    }

    private static int low(int value) {
        return value & 0xFFFF;
    }

    private static int high(int value) {
        return value >>> 16;
    }

    private int joined(int low, int high) {
        return (synced(high) & 0xFFFF) << 16 | synced(low) & 0xFFFF;
    }

    public boolean sender() {
        return sender;
    }

    @Override
    public int stored() {
        return synced(1);
    }

    @Override
    public int capacity() {
        return Freight.BIOMASS_CAPACITY;
    }

    public int water() {
        return synced(0);
    }

    public Optional<Sender.Batch> batch() {
        int amount = synced(2);
        int ticks = synced(3);
        return amount > 0
                        && amount <= Freight.batchSize(Freight.MAX_CISTERNS)
                        && ticks >= 0
                        && ticks <= Freight.TRAVEL_TICKS
                ? Optional.of(new Sender.Batch(amount, ticks))
                : Optional.empty();
    }

    /** The named state, or the working state for an index the client does not know. */
    public Refusal stop() {
        var stops = sender ? Freight.STOPS : Freight.RECEIVER_STOPS;
        int index = synced(4);
        return index >= 0 && index < stops.size() ? stops.get(index) : Freight.TRAVELLING;
    }

    public int cisterns() {
        return synced(5);
    }

    public Optional<BlockPos> destination() {
        return synced(6) == 0 ? Optional.empty() : Optional.of(new BlockPos(joined(7, 8), synced(9), joined(10, 11)));
    }
}
