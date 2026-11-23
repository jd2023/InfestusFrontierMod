package org.jd.infestusfrontier.testmod;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * A server player that is never in the player list, so no login event or other test sees it. It opens a menu the way
 * the server does, without the transfer to a client it does not have. Its id comes from its name, so two players of
 * one name are one player to whatever remembers who placed or used something.
 */
final class MenuPlayer extends FakePlayer {
    private final Map<Stat<?>, Integer> awarded = new HashMap<>();

    /** The last message the player was shown above the hotbar, or null. */
    private Component said;

    MenuPlayer(ServerLevel level, String name) {
        super(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
    }

    /** A fake player drops statistics; this one keeps what the crafting slot awards. */
    @Override
    public void awardStat(Stat<?> stat, int amount) {
        awarded.merge(stat, amount, Integer::sum);
    }

    @Override
    public void displayClientMessage(Component message, boolean overlay) {
        said = message;
    }

    /** The translation key of the last message shown, or an empty string; the message is then forgotten. */
    String saidKey() {
        Component message = said;
        said = null;
        return message != null && message.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    int crafted(Item item) {
        return awarded.getOrDefault(Stats.ITEM_CRAFTED.get(item), 0);
    }

    @Override
    public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extra) {
        containerMenu = provider.createMenu(1, getInventory(), this);
        return OptionalInt.of(1);
    }
}
