package org.jd.infestusfrontier.processing;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jd.infestusfrontier.foundation.menu.OrganMenu;
import org.jd.infestusfrontier.ui.Bounds;
import org.jd.infestusfrontier.ui.Sheet;
import org.jd.infestusfrontier.ui.SlotGrid;

/**
 * The server half of every batch organ's screen: the kind's ingredient slots and the output slot backed by the block
 * entity's own handlers and nine synced ints (water, biomass, biomass capacity, progress percent, state, growth
 * stage, batches to the next stage, full outputs, dirty water). Nothing here decides a batch; the block entity does, and credits it to the player whose click last
 * changed the ingredients.
 */
public final class BatchOrganMenu extends OrganMenu {
    static final int INSPECT = 1;

    boolean chamber() {
        return kind == ProcessingModule.CHAMBER;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (button != INSPECT
                || !chamber()
                || organ.isEmpty()
                || !stillValid(player)
                || !(player instanceof net.minecraft.server.level.ServerPlayer server)) return false;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new org.jd.infestusfrontier.processing.api.InspectEquipmentEvent(
                        server, organ.orElseThrow().getBlockPos()));
        return true;
    }

    public static final int IDLE = 0;
    public static final int WORKING = 1;
    public static final int PAUSED = 2;
    private static final int WATER = 0;
    private static final int STORED = 1;
    private static final int CAPACITY = 2;
    private static final int PERCENT = 3;
    private static final int STATE = 4;
    private static final int STAGE = 5;
    private static final int TO_NEXT = 6;
    private static final int BLOCKED = 7;
    private static final int DIRTY = 8;
    private static final int SYNCED = 9;

    private final BatchOrganKind kind;
    private final Optional<BatchOrganBlockEntity> organ;

    /** Server side. */
    BatchOrganMenu(MenuType<BatchOrganMenu> type, int id, Inventory inventory, BatchOrganBlockEntity organ) {
        this(
                type,
                organ.kind(),
                id,
                inventory,
                organ.ingredients(),
                organ.output(),
                reading(
                        () -> organ.water().getFluidAmount(),
                        () -> organ.tank().stored().units(),
                        () -> organ.tank().capacity().units(),
                        organ::percent,
                        organ::state,
                        organ::stage,
                        organ::toNextStage,
                        organ::blocked,
                        organ::dirty),
                at(organ),
                Optional.of(organ));
    }

    /** Client side. The position arrives as extra data; the kind comes with the menu type. */
    BatchOrganMenu(
            MenuType<BatchOrganMenu> type,
            BatchOrganKind kind,
            int id,
            Inventory inventory,
            RegistryFriendlyByteBuf extra) {
        this(
                type,
                kind,
                id,
                inventory,
                new ItemStackHandler(kind.slots()),
                new ItemStackHandler(kind.outputs()),
                new SimpleContainerData(SYNCED),
                at(inventory, extra),
                Optional.empty());
    }

    private BatchOrganMenu(
            MenuType<BatchOrganMenu> type,
            BatchOrganKind kind,
            int id,
            Inventory inventory,
            IItemHandler ingredients,
            IItemHandler output,
            ContainerData data,
            ContainerLevelAccess access,
            Optional<BatchOrganBlockEntity> organ) {
        super(type, id, access, kind.block().get(), data);
        this.kind = kind;
        this.organ = organ;
        for (int i = 0; i < kind.slots(); i++) {
            Bounds cell = ingredientWell(kind, i);
            addSlot(new SlotItemHandler(ingredients, i, cell.x() + 1, cell.y() + 1));
        }
        for (int i = 0; i < kind.outputs(); i++) {
            Bounds out = outputWell(kind, i);
            addSlot(new SlotItemHandler(output, i, out.x() + 1, out.y() + 1) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                /** Whoever takes the output takes the smelting experience that waits with it. */
                @Override
                public void onTake(Player player, ItemStack stack) {
                    super.onTake(player, stack);
                    organ.ifPresent(entity -> entity.awardExperience(player));
                }

                /**
                 * A shift-click that moves part of the stack shrinks it where it lies and only calls this, which the
                 * handler never hears of; the organ still must, as a batch may wait for that room.
                 */
                @Override
                public void setChanged() {
                    super.setChanged();
                    organ.ifPresent(BatchOrganBlockEntity::outputChanged);
                }
            });
        }
        addPlayer(inventory, kind.strips());
    }

    /** Where the kind's ingredient well {@code index} sits on the panel: a 3x3 grid for nine slots, else the parts row. */
    static Bounds ingredientWell(BatchOrganKind kind, int index) {
        if (kind.slots() > 3) return SlotGrid.standard3x3().cell(index);
        return new Bounds(
                Sheet.FIRST_PART_X + index * (Sheet.SLOT.width() + Sheet.GAP),
                Sheet.PARTS_Y,
                Sheet.SLOT.width(),
                Sheet.SLOT.height());
    }

    /**
     * Where the kind's output well sits: under the vein on a grid panel; after the vein on a row panel when it fits
     * before the tank, else at the start of the second row.
     */
    static Bounds outputWell(BatchOrganKind kind) {
        if (kind.slots() > 3)
            return new Bounds(Sheet.SLOT_X + 57, Sheet.ROW2_Y, Sheet.SLOT.width(), Sheet.SLOT.height());
        int afterVein = Sheet.FIRST_PART_X
                + kind.slots() * (Sheet.SLOT.width() + Sheet.GAP)
                + Sheet.VEIN_EMPTY.width()
                + Sheet.GAP;
        int limit = kind.holdsBiomass() ? Sheet.PARTS_END : Sheet.RIGHT_EDGE;
        if (afterVein + Sheet.SLOT.width() <= limit)
            return new Bounds(afterVein, Sheet.PARTS_Y, Sheet.SLOT.width(), Sheet.SLOT.height());
        return new Bounds(Sheet.FIRST_PART_X, Sheet.ROW2_Y, Sheet.SLOT.width(), Sheet.SLOT.height());
    }

    /** The pitch of the later output wells along the second row: a label above each, up to 40 pixels wide, fits. */
    private static final int LABELLED_PITCH = 42;

    /**
     * Where output well {@code index} sits: the first as {@link #outputWell(BatchOrganKind)} says, each later one in
     * turn along the second row, far enough apart for the labels above them.
     */
    static Bounds outputWell(BatchOrganKind kind, int index) {
        if (index == 0) return outputWell(kind);
        return new Bounds(
                Sheet.FIRST_PART_X + Sheet.GAP + (index - 1) * LABELLED_PITCH,
                Sheet.ROW2_Y,
                Sheet.SLOT.width(),
                Sheet.SLOT.height());
    }

    /** The first output well's place on the panel, for the screen that draws it. */
    public Bounds outputWell() {
        return outputWell(kind);
    }

    /** The place of output well {@code index}, from 0. */
    public Bounds outputWell(int index) {
        return outputWell(kind, index);
    }

    public int outputSlots() {
        return kind.outputs();
    }

    public int ingredientSlots() {
        return kind.slots();
    }

    /** The slot index of the first output well; the others follow it. */
    public int outputSlot() {
        return kind.slots();
    }

    public int waterCapacity() {
        return kind.waterMb();
    }

    public int water() {
        return synced(WATER);
    }

    public int dirtyCapacity() {
        return kind.dirtyMb();
    }

    /** The dirty water the organ holds, in mB. */
    public int dirty() {
        return synced(DIRTY);
    }

    @Override
    public int stored() {
        return synced(STORED);
    }

    @Override
    public int capacity() {
        return Math.max(1, synced(CAPACITY));
    }

    public int percent() {
        return Math.clamp(synced(PERCENT), 0, 100);
    }

    /** The output slots with no room for the batch that waits, bit {@code n} for output {@code n}; 0 when none waits. */
    public int blocked() {
        return Math.max(0, synced(BLOCKED));
    }

    /** One of {@link #IDLE}, {@link #WORKING}, {@link #PAUSED}. */
    public int state() {
        return Math.clamp(synced(STATE), IDLE, PAUSED);
    }

    /** The organ's growth stage, from 0. Synced as a small int, so it is right however many batches the organ has done. */
    public int stage() {
        return Math.clamp(synced(STAGE), 0, kind.growth().stages() - 1);
    }

    /** Batches to the next stage, 0 at the last. */
    public int toNextStage() {
        return Math.max(0, synced(TO_NEXT));
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        List<ItemStack> before = ingredientsHeld();
        super.clicked(slotId, button, type, player);
        if (!ItemStack.listMatches(before, ingredientsHeld())) organ.ifPresent(entity -> entity.fedBy(player));
    }

    private List<ItemStack> ingredientsHeld() {
        List<ItemStack> held = new ArrayList<>();
        for (int i = 0; i < kind.slots(); i++) held.add(getSlot(i).getItem().copy());
        return held;
    }
}
