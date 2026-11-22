package org.jd.infestusfrontier.testmod;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.ecology.EcologyModule;
import org.jd.infestusfrontier.freight.FreightMenu;
import org.jd.infestusfrontier.freight.FreightModule;
import org.jd.infestusfrontier.storage.api.BiomassCapabilities;

/**
 * Builds and reads Rift bodies for freight tests: a core on Living Substrate with its Sac to the north and Cisterns
 * on the east, south and west, as many as asked. Everything is read from the saved tag or the real capabilities.
 */
final class FreightRig {
    private FreightRig() {}

    /** The core at {@code core} with its Sac and {@code cisterns} Cisterns; returns the first Cistern's position. */
    static BlockPos body(ServerLevel level, BlockPos core, Block type, int cisterns) {
        level.setBlockAndUpdate(
                core.below(), EcologyModule.LIVING_SUBSTRATE.get().defaultBlockState());
        level.setBlockAndUpdate(core, type.defaultBlockState());
        part(level, core, Direction.NORTH, FreightModule.SAC.get());
        Direction[] sides = {Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int i = 0; i < cisterns; i++) part(level, core, sides[i], FreightModule.CISTERN.get());
        return core.east();
    }

    static void part(ServerLevel level, BlockPos core, Direction side, Block part) {
        level.setBlockAndUpdate(
                core.relative(side),
                part.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side.getOpposite()));
    }

    static CompoundTag saved(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) throw new IllegalStateException("no core at " + pos);
        return entity.saveWithoutMetadata(level.registryAccess());
    }

    static int water(ServerLevel level, BlockPos core) {
        return saved(level, core).getInt("water");
    }

    static int biomass(ServerLevel level, BlockPos core) {
        return saved(level, core).getCompound("tank").getInt("stored");
    }

    /** The batch in flight as {amount, ticks}, or {0, 0}. */
    static int[] batch(ServerLevel level, BlockPos core) {
        CompoundTag batch = saved(level, core).getCompound("batch");
        return new int[] {batch.getInt("amount"), batch.getInt("ticks")};
    }

    /** Water a Gullet accounts for: what it holds and its batch. */
    static int accounted(ServerLevel level, BlockPos core) {
        return water(level, core) + batch(level, core)[0];
    }

    /** Rewrites the core's saved state, as a reload would read it. */
    static void load(ServerLevel level, BlockPos pos, Consumer<CompoundTag> change) {
        BlockEntity entity = level.getBlockEntity(pos);
        CompoundTag tag = entity.saveWithoutMetadata(level.registryAccess());
        change.accept(tag);
        entity.loadWithComponents(tag, level.registryAccess());
        entity.setChanged();
    }

    static IFluidHandler port(ServerLevel level, BlockPos cistern) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, cistern, Direction.UP);
    }

    /** What the port at {@code cistern} took in; a block with no port takes none. */
    static int fill(ServerLevel level, BlockPos cistern, int amount) {
        IFluidHandler port = port(level, cistern);
        return port == null ? 0 : port.fill(new FluidStack(Fluids.WATER, amount), IFluidHandler.FluidAction.EXECUTE);
    }

    static void feed(ServerLevel level, BlockPos core, int units) {
        var handler = level.getCapability(BiomassCapabilities.BLOCK, core, Direction.UP);
        if (handler == null || !handler.insert(Biomass.of(units), false).isDone())
            throw new IllegalStateException("could not feed the Gullet");
    }

    /** The refusal key of the core's screen state, as the server sends it. */
    static String stop(ServerLevel level, BlockPos core) {
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.setPos(Vec3.atCenterOf(core));
        var menu =
                (FreightMenu) ((MenuProvider) level.getBlockEntity(core)).createMenu(0, player.getInventory(), player);
        return menu.stop().key();
    }

    /** Uses {@code tether} on {@code pos} as a player in that level would. */
    static InteractionResult use(ServerLevel level, BlockPos pos, ItemStack tether) {
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, tether);
        return tether.useOn(new UseOnContext(
                level,
                player,
                InteractionHand.MAIN_HAND,
                tether,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    /** Tunes a fresh tether on the Wellspring and uses it on the Gullet. */
    static void link(ServerLevel overworld, BlockPos gullet, ServerLevel nether, BlockPos wellspring) {
        ItemStack tether = new ItemStack(FreightModule.TETHER.get());
        if (use(nether, wellspring, tether) != InteractionResult.CONSUME)
            throw new IllegalStateException("tether not tuned");
        if (use(overworld, gullet, tether) != InteractionResult.CONSUME)
            throw new IllegalStateException("route not linked");
    }
}
