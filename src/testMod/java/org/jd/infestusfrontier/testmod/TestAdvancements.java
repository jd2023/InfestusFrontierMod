package org.jd.infestusfrontier.testmod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.fml.ModList;

/** The mod's advancements as the server loaded them, a player who earns them, and the shipped text that names them. */
final class TestAdvancements {
    private TestAdvancements() {}

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("infestusfrontier", path);
    }

    static AdvancementHolder holder(GameTestHelper h, String path) {
        AdvancementHolder holder = h.getLevel().getServer().getAdvancements().get(id(path));
        h.assertTrue(holder != null, "advancement " + path + " loaded");
        return holder;
    }

    static boolean done(GameTestHelper h, ServerPlayer player, String path) {
        return player.getAdvancements().getOrStartProgress(holder(h, path)).isDone();
    }

    /**
     * A player the server does not list. Placing a player in the GameTest server makes the guide build its books,
     * and from then on every advancement an unplaced player earns tries to send them a packet; so the tests use
     * unplaced players, whose batches leave a credit, and the real client capture covers the online player.
     */
    static ServerPlayer player(GameTestHelper h) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "starter-tester");
        ServerPlayer player =
                new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
        // A recipe an advancement unlocks is sent to the player: give the unplaced player a wire that goes nowhere.
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(
                h.getLevel().getServer(), connection, player, CommonListenerCookie.createInitial(profile, false));
        return player;
    }

    /** The shipped English text, read from the mod's own files; the server's resource manager holds data only. */
    static JsonObject lang() {
        Path file = ModList.get()
                .getModFileById("infestusfrontier")
                .getFile()
                .findResource("assets", "infestusfrontier", "lang", "en_us.json");
        try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
