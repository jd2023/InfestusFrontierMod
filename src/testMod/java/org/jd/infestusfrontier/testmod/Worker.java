package org.jd.infestusfrontier.testmod;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** A real server player with a wire that goes nowhere and a screen that opens without a packet. */
final class Worker extends ServerPlayer {
    Worker(GameTestHelper h, String name) {
        super(
                h.getLevel().getServer(),
                h.getLevel(),
                new GameProfile(UUID.randomUUID(), name),
                ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(
                h.getLevel().getServer(),
                connection,
                this,
                CommonListenerCookie.createInitial(getGameProfile(), false));
    }

    @Override
    public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extra) {
        containerMenu = provider.createMenu(1, getInventory(), this);
        return OptionalInt.of(1);
    }

    /** Stands by {@code at} and opens its screen, as a right-click does. */
    AbstractContainerMenu open(GameTestHelper h, BlockPos at) {
        BlockPos absolute = h.absolutePos(at);
        moveTo(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() - 1.5);
        openMenu((MenuProvider) h.getBlockEntity(at), absolute);
        containerMenu.broadcastChanges();
        return containerMenu;
    }

    /** Stands by the block at {@code absolute} and opens its screen. */
    AbstractContainerMenu openAbsolute(BlockPos absolute) {
        moveTo(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() - 1.5);
        openMenu((MenuProvider) serverLevel().getBlockEntity(absolute), absolute);
        containerMenu.broadcastChanges();
        return containerMenu;
    }

    /** Right-clicks the block at {@code absolute} holding {@code held}, as a player loads an organ by hand. */
    void useAbsolute(BlockPos absolute, ItemStack held) {
        moveTo(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() - 1.5);
        setItemInHand(InteractionHand.MAIN_HAND, held);
        gameMode.useItemOn(
                this,
                serverLevel(),
                held,
                InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(absolute), Direction.UP, absolute, false));
    }

    /** Right-clicks {@code at} holding {@code held}, as a player loads an organ by hand. */
    void use(GameTestHelper h, BlockPos at, ItemStack held) {
        BlockPos absolute = h.absolutePos(at);
        moveTo(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() - 1.5);
        setItemInHand(InteractionHand.MAIN_HAND, held);
        TestPlayers.use(h, this, at, Direction.UP);
    }
}
