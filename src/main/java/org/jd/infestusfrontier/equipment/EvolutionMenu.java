package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jd.infestusfrontier.core.equipment.Evolution;
import org.jd.infestusfrontier.core.equipment.Lineage;
import org.jd.infestusfrontier.core.equipment.Lineage.Graft;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.organ.api.Organs;
import org.jd.infestusfrontier.processing.ProcessingModule;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;

/** The host stays in the player's selected slot. No operation is queued by slot insertion. */
public final class EvolutionMenu extends AbstractContainerMenu {
    static final int CONFIRM = 32, TOGGLE = 64, NODES = 21, GRAFT_COST = 500;
    private final BlockPos pos;
    private final Optional<BlockEntity> chamber;
    private final Inventory inventory;
    private final ItemStack original;
    private final DataSlot fuel = DataSlot.standalone();
    private int selected = -1;
    private Lineage preview = Lineage.NEW;
    private boolean finished;

    static void open(PlayerInteractEvent.RightClickBlock e) {
        var p = e.getEntity();
        var level = p.level();
        var at = e.getPos();
        if (!p.isShiftKeyDown()
                || e.getHand() != InteractionHand.MAIN_HAND
                || !living(p.getMainHandItem())
                || !level.hasChunkAt(at)
                || !level.getBlockState(at).is(ProcessingModule.MUTATION_CHAMBER.get())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (p instanceof ServerPlayer sp) inspect(sp, at);
    }

    static void inspect(ServerPlayer sp, BlockPos at) {
        if (!living(sp.getMainHandItem())) {
            sp.displayClientMessage(text("hold"), true);
            return;
        }
        if ((EquipmentModule.survival(sp) || sp.isCreative()) && sp.level().mayInteract(sp, at))
            sp.openMenu(new SimpleMenuProvider((id, inv, player) -> new EvolutionMenu(id, inv, at), text("title")), at);
    }

    public EvolutionMenu(int id, Inventory inv, RegistryFriendlyByteBuf extra) {
        this(id, inv, extra.readBlockPos());
    }

    public EvolutionMenu(int id, Inventory inv, BlockPos at) {
        super(EquipmentModule.EVOLUTION_MENU.get(), id);
        inventory = inv;
        pos = at.immutable();
        original = inv.player.getMainHandItem();
        var level = inv.player.level();
        chamber = level.isClientSide || !level.hasChunkAt(pos)
                ? Optional.empty()
                : Optional.ofNullable(level.getBlockEntity(pos));
        addDataSlot(fuel);
    }

    ItemStack piece() {
        return inventory.player.getMainHandItem();
    }

    int stored() {
        return fuel.get();
    }

    @Override
    public void broadcastChanges() {
        if (stillValid(inventory.player)) {
            var tank = inventory.player.level().getCapability(BiomassCapabilities.BLOCK, pos, null);
            fuel.set(tank == null ? 0 : tank.tank().stored().units());
        }
        super.broadcastChanges();
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        return !finished
                && player == inventory.player
                && (EquipmentModule.survival(player) || player.isCreative())
                && player.getMainHandItem() == original
                && living(original)
                && player.level().hasChunkAt(pos)
                && chamber.filter(b -> !b.isRemoved() && player.level().getBlockEntity(pos) == b)
                        .isPresent()
                && stillValid(
                        ContainerLevelAccess.create(player.level(), pos),
                        player,
                        ProcessingModule.MUTATION_CHAMBER.get())
                && player.level().mayInteract(player, pos);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    private boolean refuse(String reason) {
        inventory.player.displayClientMessage(text(reason), false);
        return false;
    }

    static String construct(List<Evolution> tree, int index) {
        return index < NODES ? tree.get(index).construct : Graft.values()[index - NODES].construct;
    }

    static int price(List<Evolution> tree, int index) {
        return index < NODES ? tree.get(index).cost() : GRAFT_COST;
    }

    static int binders(List<Evolution> tree, int index) {
        return index < NODES ? tree.get(index).stage() : 1;
    }

    static Optional<String> reason(ItemStack s, int index) {
        var line = state(s);
        if (!fused(s)) return Optional.of("fusion");
        if (!line.valid(host(s))) return Optional.of("locked");
        if (down(s)) return Optional.of("collapsed");
        if (index < NODES) {
            var n = host(s).tree().get(index);
            if (!n.parent.equals(line.current())) return Optional.of("locked");
            if (!n.eligible(host(s), line.current(), work(s))) return Optional.of("practice");
        } else {
            var g = Graft.values()[index - NODES];
            if (free(s) < 1 || line.has(g) || (g == Graft.MEMBRANE && host(s).armor())) return Optional.of("anatomy");
        }
        return Optional.empty();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player) || button < 0 || button > TOGGLE) return false;
        if (button >= CONFIRM && !EquipmentModule.survival(player)) return refuse("survival");
        var s = piece();
        var line = state(s);
        if (button == TOGGLE) {
            save(s, line.toggle());
            finished = true;
            return true;
        }
        int index = button % CONFIRM;
        if (index >= NODES + Graft.values().length) return false;
        if (button < CONFIRM) {
            selected = index;
            preview = line;
            return true;
        }
        if (selected != index || !line.equals(preview)) return refuse("stale");
        selected = -1;
        var missing = reason(s, index);
        if (missing.isPresent()) return refuse(missing.get());
        var level = player.level();
        if (!Organs.hasFoundation(level, pos) || !ProcessingModule.idleChamber(chamber.orElseThrow()))
            return refuse("busy");
        var tree = host(s).tree();
        var item = EquipmentModule.CONSTRUCTS.get(construct(tree, index)).get();
        var binder = ProcessingModule.FUSION_BINDER.get();
        int count = binders(tree, index);
        if (inventory.countItem(item) < 1 || inventory.countItem(binder) < count) return refuse("supplies");
        var result = s.copy();
        if (index < NODES) {
            var n = tree.get(index);
            save(result, line.advance(n));
            expand(
                    result,
                    switch (n) {
                        case METABOLIC_CORE, RESERVOIR -> 80;
                        case DEEP_RESERVOIR -> 160;
                        case COLONY_CARRIER -> 120;
                        default -> 0;
                    });
        } else {
            var g = Graft.values()[index - NODES];
            save(result, line.graft(g));
            if (g == Graft.SAC) expand(result, 40);
        }
        var handler = level.getCapability(BiomassCapabilities.BLOCK, pos, null);
        if (handler == null || !(handler.extract(Biomass.of(price(tree, index)), false) instanceof Outcome.Done<?>))
            return refuse("cost");
        inventory.clearOrCountMatchingItems(stack -> stack.is(item), 1, inventory.player.inventoryMenu.getCraftSlots());
        inventory.clearOrCountMatchingItems(
                stack -> stack.is(binder), count, inventory.player.inventoryMenu.getCraftSlots());
        player.setItemInHand(InteractionHand.MAIN_HAND, result);
        if (index < NODES)
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                    new org.jd.infestusfrontier.organ.api.WorkshopActionEvent(
                            (ServerPlayer) player,
                            org.jd.infestusfrontier.organ.api.WorkshopActionEvent.Action.SPECIALIZED));
        finished = true;
        ((ServerPlayer) player)
                .serverLevel()
                .sendParticles(
                        net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                        pos.getX() + .5,
                        pos.getY() + 1.05,
                        pos.getZ() + .5,
                        14,
                        .22,
                        .12,
                        .22,
                        .04);
        level.playSound(
                null,
                pos,
                net.minecraft.sounds.SoundEvents.BEEHIVE_WORK,
                net.minecraft.sounds.SoundSource.BLOCKS,
                1f,
                0.7f);
        return true;
    }
}
