package org.jd.infestusfrontier.testmod.capture;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.klikli_dev.modonomicon.book.Book;
import com.klikli_dev.modonomicon.book.entries.BookEntry;
import com.klikli_dev.modonomicon.bookstate.BookUnlockStateManager;
import com.klikli_dev.modonomicon.client.gui.BookGuiManager;
import com.klikli_dev.modonomicon.client.gui.book.BookAddress;
import com.klikli_dev.modonomicon.data.BookDataManager;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Drives a disposable client through the capture scenarios: fresh flat world, commands, one screenshot per view,
 * then exit. Started by {@link TestClient} only when {@code infestusfrontier.capture.dir} is set.
 */
final class CaptureClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String WORLD = "capture";
    private static final int WIDTH = 1280;
    private static final int HEIGHT = 720;
    private static final int STAGE_TIMEOUT_TICKS = 800;
    /**
     * The most client ticks a stage adds to its deadline for an integrated server that runs no tick while it is not
     * paused. A host that other builds share has held the server thread for two minutes while the client ticked on;
     * the views wait on the world, so that time is not theirs. A server held longer than this has hung.
     */
    private static final int STALLED_SERVER_TICKS = 20 * 60 * 15;

    private static final int SETTLE_TICKS = 40;
    private static final int MOVE_TICKS = 10;
    /**
     * Ticks before a block use whose screen has not opened is sent again. The server ignores a use that arrives before
     * it has heard the client accept the view's teleport, which a busy machine can delay past {@link #MOVE_TICKS}.
     */
    private static final int USE_RETRY_TICKS = 40;

    private static final int ACTION_START_TICKS = 25; // the opened screen is settled
    private static final int ACTION_GAP_TICKS = 8;
    private static final int WORLD_SCALE = 2; // the HUD stays small in a world shot
    private static final int SCREEN_SCALE = 3; // a screen is shot the size a player sees it
    private static final int READY_RADIUS = 2; // chunks around the view that must have arrived from the server
    private static final long TOAST_DWELL_MILLIS = 1500; // a toast slides in over 600 ms
    private static final int READY_FRAMES = 10; // consecutive frames with nothing left to compile
    /**
     * The world holds still for the camera. Random ticks stay off: a demo sapling that grew into a tree by chance once
     * filled a view with its leaves, and crops and leaves would likewise change between runs. Scheduled ticks and block
     * entities, which the colony's work uses, keep running.
     */
    private static final List<String> BASELINE = List.of(
            "gamerule sendCommandFeedback false",
            "gamerule doDaylightCycle false",
            "gamerule doWeatherCycle false",
            "gamerule doMobSpawning false",
            "gamerule randomTickSpeed 0",
            "time set noon",
            "weather clear");
    /**
     * Runs before every scenario's own commands, so nothing carries over from the scenario before: not the inventory,
     * not the night, not an item lying on the ground that the player would pick up.
     */
    private static final List<String> RESET = List.of(
            "execute in minecraft:overworld run tp @s 0 -60 0",
            "tick unfreeze",
            "clear @s",
            "kill @e[type=item]",
            "time set noon",
            "weather clear",
            "gamemode creative @s",
            "difficulty peaceful");

    private final Path outputDir;
    private final List<Scenario> scenarios;
    private final CommandFeed commands = new CommandFeed();
    private final JsonArray report = new JsonArray();
    private Stage stage = Stage.TITLE;
    private int ticksInStage;
    /** How many commands the current command stage started with; its deadline allows one tick each. */
    private int commandsInStage;
    /** Ticks the integrated server has run, counted on its own thread. */
    private final AtomicInteger serverTicks = new AtomicInteger();
    /** The server's tick count at the client's previous tick. */
    private int serverTicksSeen;
    /** Client ticks of the current stage in which the integrated server, not paused, ran no tick. */
    private int stalledTicksInStage;

    private int scenarioIndex;
    private int viewIndex;
    private int sequenceFrame;
    private boolean frameReady;
    private int readyFrames;
    private boolean resized;
    private int buttonMenu = -1;
    private int buttonTick;
    /** How many of the view's {@code press} and {@code quickMove} actions went out, and the tick the next may go. */
    private int actionsSent;

    private int nextActionTick;
    /** The container id the sent actions went to, -1 before the first. */
    private int actionMenu = -1;

    private boolean triggered;
    /** The view's block use has opened its container screen; it is never sent again after that. */
    private boolean useAnswered;

    private int tabShownTick = -1;
    private int scrolledTick = -1;
    private long toastSeenAt = -1;

    CaptureClient(Path outputDir, List<Scenario> scenarios) {
        this.outputDir = outputDir;
        this.scenarios = scenarios;
        NeoForge.EVENT_BUS.addListener(this::onTick);
        NeoForge.EVENT_BUS.addListener(this::onServerTick);
        NeoForge.EVENT_BUS.addListener(this::onLevelRendered);
        NeoForge.EVENT_BUS.addListener(this::onFrame);
    }

    private void onServerTick(ServerTickEvent.Post event) {
        serverTicks.incrementAndGet();
    }

    private void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        try {
            int ran = serverTicks.get();
            if (ran == serverTicksSeen && minecraft.getSingleplayerServer() != null && !minecraft.isPaused())
                stalledTicksInStage++;
            serverTicksSeen = ran;
            // the command stage sends one command a tick, so its deadline grows with the scenario
            int deadline = STAGE_TIMEOUT_TICKS
                    + (stage == Stage.COMMANDS ? commandsInStage : 0)
                    + Math.min(stalledTicksInStage, STALLED_SERVER_TICKS);
            if (++ticksInStage > deadline && stage != Stage.DONE) {
                throw new IllegalStateException("Timed out in stage " + stage + " with the server stalled for "
                        + stalledTicksInStage + " of " + ticksInStage + " ticks" + where(minecraft));
            }
            if (stage != Stage.DONE) commands.check(); // a view's trigger command can fail too
            switch (stage) {
                case TITLE -> createWorld(minecraft);
                case JOIN -> join(minecraft);
                case COMMANDS -> sendNextCommand(minecraft);
                case SETTLE -> {
                    if (ticksInStage >= SETTLE_TICKS) moveToView(minecraft);
                }
                case MOVE -> {
                    holdInAir(minecraft);
                    holdAim(minecraft);
                    if (ticksInStage >= MOVE_TICKS) {
                        currentView()
                                .use()
                                .ifPresent(block ->
                                        useBlock(minecraft, block, currentView().holding()));
                        if (currentView().inventory()) minecraft.setScreen(new InventoryScreen(minecraft.player));
                        if (currentView().advancements())
                            minecraft.setScreen(new AdvancementsScreen(
                                    minecraft.getConnection().getAdvancements()));
                        currentView()
                                .feed()
                                .ifPresent(block ->
                                        useBlock(minecraft, block, currentView().holding()));
                        currentView()
                                .book()
                                .ifPresent(
                                        entry -> openBook(entry, currentView().page()));
                        // The selection ring would be measured as icon pixels: park it on the last slot.
                        if (!currentView().icons().isEmpty()) minecraft.player.getInventory().selected = 8;
                        enter(Stage.FRAME);
                    }
                }
                case FRAME, GRABBING -> {
                    holdInAir(minecraft);
                    holdAim(minecraft);
                    if (stage == Stage.FRAME) useAgainIfUnanswered(minecraft);
                }
                case DISCONNECT -> disconnect(minecraft);
                case STOP -> stop(minecraft);
                case DONE -> {}
            }
        } catch (Exception e) {
            fail(minecraft, e);
        }
    }

    private void createWorld(Minecraft minecraft) {
        if (!FlatWorld.atTitle(minecraft)) {
            if (ticksInStage % 100 == 0) {
                LOGGER.info(
                        "INFESTUS_CAPTURE_WAIT loaded={} screen={} overlay={}",
                        minecraft.isGameLoadFinished(),
                        minecraft.screen == null
                                ? null
                                : minecraft.screen.getClass().getSimpleName(),
                        minecraft.getOverlay() == null
                                ? null
                                : minecraft.getOverlay().getClass().getSimpleName());
            }
            return;
        }
        if (!resized) {
            // One attempt only: a scaled or tiled desktop may give another size, which is still usable.
            resized = true;
            minecraft.getWindow().setWindowed(WIDTH, HEIGHT);
            return;
        }
        LOGGER.info(
                "INFESTUS_CAPTURE_TITLE window={}x{}",
                minecraft.getWindow().getWidth(),
                minecraft.getWindow().getHeight());
        minecraft.options.cloudStatus().set(CloudStatus.OFF);
        minecraft.options.bobView().set(false);
        guiScale(minecraft, WORLD_SCALE);
        LOGGER.info("INFESTUS_CAPTURE_WORLD_CREATE scenarios={}", scenarios.size());
        FlatWorld.create(minecraft, WORLD);
        enter(Stage.JOIN);
    }

    private void join(Minecraft minecraft) {
        if (!FlatWorld.joined(minecraft)) return;
        LOGGER.info("INFESTUS_CAPTURE_JOINED");
        commands.addAll(BASELINE);
        commands.addAll(RESET);
        commands.addAll(scenarios.get(scenarioIndex).commands());
        commandsInStage = commands.size();
        enter(Stage.COMMANDS);
    }

    private void sendNextCommand(Minecraft minecraft) {
        if (commands.tick(minecraft)) enter(Stage.SETTLE);
    }

    private void moveToView(Minecraft minecraft) {
        Scenario scenario = scenarios.get(scenarioIndex);
        Scenario.View view = scenario.views().get(viewIndex);
        String tp = String.format(
                Locale.ROOT,
                "execute in %s run tp @s %.3f %.3f %.3f %.2f %.2f",
                view.dimension(),
                view.x(),
                view.y(),
                view.z(),
                view.yaw(),
                view.pitch());
        FlatWorld.command(minecraft, tp);
        minecraft.options.hideGui = !view.gui();
        guiScale(minecraft, view.opensScreen() ? SCREEN_SCALE : WORLD_SCALE);
        minecraft.gui.getChat().clearMessages(true);
        minecraft.getToasts().clear(); // "New recipes unlocked" after a give
        frameReady = false;
        readyFrames = 0;
        enter(Stage.MOVE);
    }

    private static void guiScale(Minecraft minecraft, int scale) {
        if (minecraft.options.guiScale().get() == scale) return;
        minecraft.options.guiScale().set(scale);
        minecraft.resizeDisplay();
    }

    /** Sends the view's block use again while its screen has never opened, every {@link #USE_RETRY_TICKS}. */
    private void useAgainIfUnanswered(Minecraft minecraft) {
        Scenario.View view = currentView();
        if (view.use().isEmpty() || useAnswered) return;
        if (minecraft.screen instanceof AbstractContainerScreen<?>) {
            useAnswered = true;
            return;
        }
        if (ticksInStage % USE_RETRY_TICKS == 0) useBlock(minecraft, view.use().get(), view.holding());
    }

    private Scenario.View currentView() {
        return scenarios.get(scenarioIndex).views().get(viewIndex);
    }

    /** Opens the guide at {@code entry} (an entry id, or empty for the book's first screen) on page pair {@code page}. */
    private static void openBook(String entry, int page) {
        ResourceLocation bookId = ResourceLocation.fromNamespaceAndPath("infestusfrontier", "the_waking_genome");
        Book book = BookDataManager.get().getBook(bookId);
        if (book == null) throw new IllegalStateException("book " + bookId + " not loaded");
        if (entry.isEmpty()) {
            BookGuiManager.get().openBook(BookAddress.defaultFor(book));
            return;
        }
        ResourceLocation entryId = ResourceLocation.parse(entry);
        String category = entryId.getPath().substring(0, entryId.getPath().indexOf('/'));
        BookEntry bookEntry = book.getCategory(ResourceLocation.fromNamespaceAndPath(entryId.getNamespace(), category))
                .getEntries()
                .get(entryId);
        if (bookEntry == null) throw new IllegalStateException("entry " + entry + " not in " + bookId);
        if (!BookUnlockStateManager.get().isUnlockedFor(Minecraft.getInstance().player, bookEntry))
            throw new IllegalStateException(entry + " is locked for the capture player");
        BookGuiManager.get().openBook(BookAddress.defaultFor(book)); // an entry needs the book's screens behind it
        BookGuiManager.get()
                .openEntry(bookEntry, BookAddress.of(bookId, bookEntry.getCategoryId(), bookEntry.getId(), page));
    }

    /**
     * Right-clicks {@code block} the way a player opens an organ's screen: with an empty hotbar slot selected, or
     * with the hotbar slot holding the item {@code holding} names.
     */
    private static void useBlock(Minecraft minecraft, BlockPos block, Optional<String> holding) {
        var player = minecraft.player;
        var inventory = player.getInventory();
        int chosen = -1;
        for (int slot = 0; slot < Inventory.getSelectionSize() && chosen < 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            boolean matches = holding.isPresent()
                    ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(holding.get())
                    : stack.isEmpty();
            if (matches) chosen = slot;
        }
        if (chosen < 0)
            throw new IllegalStateException("No hotbar slot "
                    + holding.map(i -> "holding " + i).orElse("empty") + " to use " + block + " with");
        inventory.selected = chosen;
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        Vec3 hit = Vec3.atCenterOf(block).add(0, 0, -0.5);
        minecraft.gameMode.useItemOn(
                player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.NORTH, block, false));
    }

    /**
     * A Creative player stops flying the moment it stands on the ground and falls when it is in the air. So a view
     * on the ground just stands, and a view in the air flies and is pinned to its exact position once the teleport
     * has arrived.
     */
    private void holdInAir(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null || player.onGround()) return;
        Scenario.View view = scenarios.get(scenarioIndex).views().get(viewIndex);
        if (!player.getAbilities().flying) FlatWorld.fly(minecraft);
        if (player.position().distanceToSqr(view.x(), view.y(), view.z()) < 1.0) {
            player.setDeltaMovement(Vec3.ZERO);
            player.setPos(view.x(), view.y(), view.z());
        }
    }

    /**
     * Once the teleport has arrived the player keeps the view's yaw and pitch: the mouse grabbed again as a screen
     * closes can turn the camera after the teleport, and the shot would then wait for an aim that never returns.
     */
    private void holdAim(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null) return;
        Scenario.View view = currentView();
        if (player.position().distanceToSqr(view.x(), view.y(), view.z()) >= 1.0) return;
        player.setYRot(view.yaw());
        player.setXRot(view.pitch());
        player.yRotO = view.yaw();
        player.xRotO = view.pitch();
    }

    private void onLevelRendered(RenderLevelStageEvent event) {
        if (stage != Stage.FRAME || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        Scenario.View view = scenarios.get(scenarioIndex).views().get(viewIndex);
        boolean positioned = minecraft.player.position().distanceToSqr(view.x(), view.y(), view.z()) < 0.01;
        boolean aimed = Math.abs(wrap(event.getCamera().getYRot() - view.yaw())) < 0.01f
                && Math.abs(event.getCamera().getXRot() - view.pitch()) < 0.01f;
        var renderer = event.getLevelRenderer();
        // A newly arrived chunk is scheduled for compiling on a later frame, so the empty queue must hold for a while.
        boolean ready = positioned
                && aimed
                && renderer.countRenderedSections() > 0
                && renderer.hasRenderedAllSections()
                && chunksArrived(minecraft, view)
                && renderer.isSectionCompiled(BlockPos.containing(view.x(), view.y(), view.z()));
        readyFrames = ready ? readyFrames + 1 : 0;
        if (readyFrames >= READY_FRAMES) frameReady = true;
    }

    /** The chunks around the view have arrived from the server. Sections behind the camera are never compiled. */
    private static boolean chunksArrived(Minecraft minecraft, Scenario.View view) {
        if (minecraft.level == null
                || !minecraft.level.dimension().location().toString().equals(view.dimension())) return false;
        int cx = SectionPos.blockToSectionCoord(Mth.floor(view.x()));
        int cz = SectionPos.blockToSectionCoord(Mth.floor(view.z()));
        for (int dx = -READY_RADIUS; dx <= READY_RADIUS; dx++) {
            for (int dz = -READY_RADIUS; dz <= READY_RADIUS; dz++) {
                if (!minecraft.level.hasChunk(cx + dx, cz + dz)) return false;
            }
        }
        return true;
    }

    private void onFrame(RenderFrameEvent.Post event) {
        if (stage != Stage.FRAME || !frameReady) return;
        Minecraft minecraft = Minecraft.getInstance();
        Scenario scenario = scenarios.get(scenarioIndex);
        Scenario.View view = scenario.views().get(viewIndex);
        if (sequenceFrame > 0 && ticksInStage < view.frameTicks()) return;
        // A view that used a block waits for its container screen; every other view waits for no screen at all.
        boolean screenOpen = view.book().isPresent()
                ? minecraft.screen != null
                : view.advancements()
                        ? minecraft.screen instanceof AdvancementsScreen
                        : minecraft.screen instanceof AbstractContainerScreen<?>;
        if (view.opensScreen() ? !screenOpen || ticksInStage < MOVE_TICKS : minecraft.screen != null) return;
        if (view.menuButton().isPresent()) {
            if (!(minecraft.screen instanceof AbstractContainerScreen<?> screen)) return;
            if (buttonMenu < 0) {
                if (ticksInStage < 25) return;
                buttonMenu = screen.getMenu().containerId;
                buttonTick = ticksInStage;
                minecraft.gameMode.handleInventoryButtonClick(
                        buttonMenu, view.menuButton().get());
                return;
            }
            if (screen.getMenu().containerId == buttonMenu || ticksInStage < buttonTick + 10) return;
        }
        if (!view.press().isEmpty() || !view.quickMove().isEmpty()) {
            if (!(minecraft.screen instanceof AbstractContainerScreen<?> screen)) return;
            if (ticksInStage < ACTION_START_TICKS) return;
            int menu = screen.getMenu().containerId;
            // A use sent again before the first one's screen arrived can open a second menu. The server answers every
            // use before any action, which follows the first screen, so it closed the menu those actions named and
            // ignored them: send them again to this one, after it settles.
            if (actionsSent > 0 && menu != actionMenu) {
                LOGGER.info("INFESTUS_CAPTURE_REOPENED menu={} after actions to menu={}", menu, actionMenu);
                actionsSent = 0;
                nextActionTick = ticksInStage + ACTION_START_TICKS;
            }
            int total = view.press().size() + view.quickMove().size();
            if (actionsSent < total) {
                if (ticksInStage < nextActionTick) return;
                if (actionsSent < view.press().size())
                    minecraft.gameMode.handleInventoryButtonClick(
                            menu, view.press().get(actionsSent));
                else
                    minecraft.gameMode.handleInventoryMouseClick(
                            menu,
                            view.quickMove().get(actionsSent - view.press().size()),
                            0,
                            ClickType.QUICK_MOVE,
                            minecraft.player);
                actionsSent++;
                actionMenu = menu;
                nextActionTick = ticksInStage + ACTION_GAP_TICKS;
                return;
            }
            if (ticksInStage < nextActionTick) return;
        }
        // Trigger a state change only after the camera is ready, so the sequence includes its transition.
        if (!triggered) {
            triggered = true;
            view.trigger().ifPresent(command -> FlatWorld.command(minecraft, command));
        }
        if (view.advancements() && hasInfestusTab(minecraft)) {
            showInfestusTab(minecraft);
            if (!scrollSettled(minecraft, view)) return;
        }
        if (!expectationsMet(minecraft, view)) return;
        enter(Stage.GRABBING);
        try {
            Path scenarioDir = outputDir.resolve(scenario.name());
            Files.createDirectories(scenarioDir);
            String frameName =
                    view.name() + (sequenceFrame == 0 ? "" : String.format(Locale.ROOT, "_%03d", sequenceFrame));
            String file = frameName + ".png";
            Screenshot.grab(
                    scenarioDir.toFile(),
                    file,
                    minecraft.getMainRenderTarget(),
                    message -> minecraft.execute(() -> {
                        try {
                            Path grabbed = scenarioDir.resolve("screenshots");
                            Files.move(
                                    grabbed.resolve(file),
                                    scenarioDir.resolve(file),
                                    StandardCopyOption.REPLACE_EXISTING);
                            Files.deleteIfExists(grabbed);
                            JsonObject entry = new JsonObject();
                            entry.addProperty("scenario", scenario.name());
                            entry.addProperty("view", frameName);
                            entry.addProperty("capturedAtMillis", System.currentTimeMillis());
                            entry.addProperty("file", scenarioDir.resolve(file).toString());
                            report.add(entry);
                            LOGGER.info("INFESTUS_CAPTURE scenario={} view={}", scenario.name(), view.name());
                            if (++sequenceFrame < view.frames()) enter(Stage.FRAME);
                            else {
                                sequenceFrame = 0;
                                advance(minecraft);
                            }
                        } catch (IOException e) {
                            fail(minecraft, e);
                        }
                    }));
        } catch (IOException e) {
            fail(minecraft, e);
        }
    }

    /**
     * Whether the client shows what the view expects: the Infestus Frontier tab known or unknown, and a toast for an
     * advancement on screen. The shot waits for it; a wait that does not end is the stage timeout, which fails the
     * capture.
     */
    private boolean expectationsMet(Minecraft minecraft, Scenario.View view) {
        if (view.expectTab().isPresent() && view.expectTab().get() != hasInfestusTab(minecraft)) return false;
        if (view.expectToast().isEmpty()) return true;
        if (!toastShows(minecraft, ResourceLocation.parse(view.expectToast().get()))) {
            toastSeenAt = -1;
            return false;
        }
        // Shoot it once it has had time to be seen.
        if (toastSeenAt < 0) toastSeenAt = System.currentTimeMillis();
        return System.currentTimeMillis() - toastSeenAt >= TOAST_DWELL_MILLIS;
    }

    private static final ResourceLocation TAB_ROOT =
            ResourceLocation.fromNamespaceAndPath("infestusfrontier", "contact/root");

    private static boolean hasInfestusTab(Minecraft minecraft) {
        return minecraft.getConnection().getAdvancements().getTree().get(TAB_ROOT) != null;
    }

    /**
     * Whether the Advancements tab is ready to be shot with the view's {@code scroll} applied. A drag made after a
     * frame is drawn cannot appear in that frame, and the tab centres itself on its first draw, so the tab is selected
     * on one tick, dragged on the next (the first drag event only arms the drag) and shot on the tick after. A view
     * without a scroll is always ready. If the screen is not the Advancements screen when the drag is due, the wait
     * does not end and the stage timeout fails the capture.
     */
    private boolean scrollSettled(Minecraft minecraft, Scenario.View view) {
        if (view.scrollX() == 0 && view.scrollY() == 0) return true;
        if (tabShownTick < 0) {
            tabShownTick = ticksInStage;
            return false;
        }
        if (scrolledTick < 0) {
            if (ticksInStage > tabShownTick && minecraft.screen instanceof AdvancementsScreen screen) {
                screen.mouseDragged(0, 0, 0, 0, 0);
                screen.mouseDragged(0, 0, 0, view.scrollX(), view.scrollY());
                scrolledTick = ticksInStage;
            }
            return false;
        }
        return ticksInStage > scrolledTick;
    }

    /** Selects the Infestus Frontier tab, as a click on it does, so the Advancements screen shows it. */
    private static void showInfestusTab(Minecraft minecraft) {
        var advancements = minecraft.getConnection().getAdvancements();
        advancements.setSelectedTab(advancements.get(TAB_ROOT), false);
    }

    /** Whether a toast for {@code advancement} is on screen; the toast keeps its advancement private. */
    private static boolean toastShows(Minecraft minecraft, ResourceLocation advancement) {
        try {
            Field visible = ToastComponent.class.getDeclaredField("visible");
            visible.setAccessible(true);
            Field held = AdvancementToast.class.getDeclaredField("advancement");
            held.setAccessible(true);
            for (Object instance : (Iterable<?>) visible.get(minecraft.getToasts())) {
                Field toast = instance.getClass().getDeclaredField("toast");
                toast.setAccessible(true);
                if (toast.get(instance) instanceof AdvancementToast shown
                        && ((AdvancementHolder) held.get(shown)).id().equals(advancement)) return true;
            }
            return false;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read the toasts on screen", e);
        }
    }

    private void advance(Minecraft minecraft) {
        triggered = false;
        useAnswered = false;
        tabShownTick = -1;
        scrolledTick = -1;
        toastSeenAt = -1;
        buttonMenu = -1;
        actionsSent = 0;
        nextActionTick = 0;
        actionMenu = -1;
        if (minecraft.screen instanceof AbstractContainerScreen<?> && minecraft.player != null)
            minecraft.player.closeContainer();
        else if (minecraft.screen != null) minecraft.setScreen(null);
        viewIndex++;
        if (viewIndex < scenarios.get(scenarioIndex).views().size()) {
            moveToView(minecraft);
            return;
        }
        viewIndex = 0;
        scenarioIndex++;
        if (scenarioIndex < scenarios.size()) {
            commands.addAll(RESET);
            commands.addAll(scenarios.get(scenarioIndex).commands());
            commandsInStage = commands.size();
            enter(Stage.COMMANDS);
            return;
        }
        enter(Stage.DISCONNECT);
    }

    private void disconnect(Minecraft minecraft) {
        minecraft.options.hideGui = false;
        if (minecraft.level != null) minecraft.level.disconnect();
        minecraft.disconnect(new TitleScreen());
        enter(Stage.STOP);
    }

    private void stop(Minecraft minecraft) throws IOException {
        if (minecraft.level != null || minecraft.player != null || !(minecraft.screen instanceof TitleScreen)) return;
        writeReport(outputDir, report, null);
        LOGGER.info("INFESTUS_CAPTURE_DONE captures={}", report.size());
        enter(Stage.DONE);
        minecraft.stop();
    }

    private void fail(Minecraft minecraft, Exception e) {
        LOGGER.error("INFESTUS_CAPTURE_FAILURE stage={}", stage, e);
        try {
            String failure = stage + ": " + e;
            if (scenarioIndex < scenarios.size()
                    && System.getProperty("infestusfrontier.capture.folder", "captures")
                            .equals("captures")) {
                failure += "\nRerun: scripts/verify-capture.sh "
                        + scenarios.get(scenarioIndex).name();
            }
            writeReport(outputDir, report, failure);
        } catch (IOException io) {
            LOGGER.error("INFESTUS_CAPTURE_FAILURE report", io);
        }
        stage = Stage.DONE;
        minecraft.stop();
    }

    /** The run's {@code report.json}: the captures taken and, when the run failed, why. */
    static void writeReport(Path outputDir, JsonArray captures, String failure) throws IOException {
        Files.createDirectories(outputDir);
        JsonObject root = new JsonObject();
        root.add("captures", captures);
        if (failure != null) root.addProperty("failure", failure);
        Files.writeString(outputDir.resolve("report.json"), root.toString(), StandardCharsets.UTF_8);
    }

    /** Player position, camera angles and render state, for the timeout message. */
    private String where(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) return " (not in a world)";
        var renderer = minecraft.levelRenderer;
        var camera = minecraft.gameRenderer.getMainCamera();
        Scenario.View view = scenarioIndex < scenarios.size() ? currentView() : null;
        return String.format(
                Locale.ROOT,
                " at %.3f %.3f %.3f yaw %.2f pitch %.2f flying=%s sections=%d all=%s chunks=%s compiled=%s screen=%s tab=%s",
                minecraft.player.getX(),
                minecraft.player.getY(),
                minecraft.player.getZ(),
                camera.getYRot(),
                camera.getXRot(),
                minecraft.player.getAbilities().flying,
                renderer.countRenderedSections(),
                renderer.hasRenderedAllSections(),
                view != null && chunksArrived(minecraft, view),
                renderer.isSectionCompiled(minecraft.player.blockPosition()),
                minecraft.screen == null ? null : minecraft.screen.getClass().getSimpleName(),
                hasInfestusTab(minecraft)
                        + (view == null
                                ? ""
                                : view.expectToast()
                                        .map(toast -> " toast " + toast + "="
                                                + toastShows(minecraft, ResourceLocation.parse(toast)))
                                        .orElse("")));
    }

    private void enter(Stage next) {
        stage = next;
        ticksInStage = 0;
        stalledTicksInStage = 0;
    }

    private static float wrap(float degrees) {
        float d = degrees % 360f;
        if (d >= 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private enum Stage {
        TITLE,
        JOIN,
        COMMANDS,
        SETTLE,
        MOVE,
        FRAME,
        GRABBING,
        DISCONNECT,
        STOP,
        DONE
    }
}
