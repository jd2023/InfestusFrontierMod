package org.jd.infestusfrontier.testmod;

import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jd.infestusfrontier.InfestusFrontier;
import org.jd.infestusfrontier.core.foundation.Outcome;
import org.jd.infestusfrontier.core.foundation.TickQuota;
import org.jd.infestusfrontier.core.power.PowerStore;
import org.jd.infestusfrontier.power.PowerMenu;
import org.jd.infestusfrontier.power.api.SteamDrive;

record PowerRig(BlockEntity entity) {
    ServerLevel getLevel() {
        return (ServerLevel) entity.getLevel();
    }

    BlockPos getBlockPos() {
        return entity.getBlockPos();
    }

    CompoundTag saved() {
        return entity.saveWithoutMetadata(getLevel().registryAccess());
    }

    CompoundTag saveWithoutMetadata(HolderLookup.Provider registries) {
        return entity.saveWithoutMetadata(registries);
    }

    void loadWithComponents(CompoundTag tag, HolderLookup.Provider registries) {
        entity.loadWithComponents(tag, registries);
    }

    PowerStore store() {
        CompoundTag value = saved().getCompound("power");
        return new PowerStore(
                value.getInt("heat"),
                value.getInt("water"),
                value.getInt("steam"),
                value.getInt("charge"),
                value.getInt("cycles"));
    }

    /** A constant of the core's package-private class, such as PULSE_TICKS or IDLE_TICKS. */
    int constant(String name) {
        try {
            Field field = entity.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no constant " + name, e);
        }
    }

    /** The ticks until the core next asks for admission. It is not saved, so it is read from the field. */
    int countdown() {
        try {
            Field field = entity.getClass().getDeclaredField("ticks");
            field.setAccessible(true);
            return field.getInt(entity);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no pulse countdown", e);
        }
    }

    /**
     * Runs the core's ticker once by hand, for a core whose chunk nothing ticks, and returns how many admissions it
     * asked its dimension's power budget for. Fresh stand-ins take the place of the dimension's and the server's power
     * budgets for that tick and the real ones are put back, so the count sees only this core and spends nothing.
     */
    int tickAlone() {
        ServerLevel level = getLevel();
        return asked(
                level,
                budget("power_work"),
                () -> asked(
                        level.getServer().overworld(),
                        budget("server_power_work"),
                        () -> TestBlockEntities.tick(level, getBlockPos(), entity.getType())));
    }

    private static AttachmentType<?> budget(String name) {
        AttachmentType<?> type = NeoForgeRegistries.ATTACHMENT_TYPES.get(
                ResourceLocation.fromNamespaceAndPath(InfestusFrontier.MOD_ID, name));
        if (type == null) throw new IllegalStateException("no power budget " + name);
        return type;
    }

    /** Runs {@code tick} with a fresh {@code type} budget on {@code holder} and returns how much of it was taken. */
    private static <T> int asked(ServerLevel holder, AttachmentType<T> type, Runnable tick) {
        T real = holder.getData(type);
        holder.removeData(type);
        TickQuota stand = TickQuota.class.cast(holder.getData(type));
        long now = holder.getGameTime();
        // Spends the whole stand-in in the tick before, which tells its limit; the core's ask now starts afresh.
        int limit = stand.grant(now - 1, Integer.MAX_VALUE);
        try {
            tick.run();
        } finally {
            holder.setData(type, real);
        }
        return limit - stand.grant(now, Integer.MAX_VALUE);
    }

    IItemHandlerModifiable items() {
        return (IItemHandlerModifiable)
                getLevel().getCapability(Capabilities.ItemHandler.BLOCK, getBlockPos(), Direction.UP);
    }

    IFluidHandler fluids(boolean water) {
        return getLevel()
                .getCapability(
                        Capabilities.FluidHandler.BLOCK, water ? getBlockPos().west() : getBlockPos(), Direction.UP);
    }

    Outcome<Integer> pay(boolean simulate) {
        return getLevel()
                .getCapability(SteamDrive.BLOCK, getBlockPos(), Direction.UP)
                .pay(simulate);
    }

    private PowerMenu menu() {
        var player = FakePlayerFactory.getMinecraft(getLevel());
        player.setPos(Vec3.atCenterOf(getBlockPos()));
        return (PowerMenu) ((MenuProvider) entity).createMenu(0, player.getInventory(), player);
    }

    void toggle() {
        menu().clickMenuButton(FakePlayerFactory.getMinecraft(getLevel()), 0);
    }

    int stop() {
        return menu().stop();
    }
}
