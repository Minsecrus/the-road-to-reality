package com.trtr.clientcheck;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import com.trtr.TRTRCreativeTabs;
import com.trtr.TRTRItems;
import com.trtr.check.RegistryDump;
import com.trtr.scene.client.KnappingScreen;
import com.trtr.clientcheck.CheckScreens.Cell;
import com.trtr.clientcheck.CheckScreens.HoldScreen;
import com.trtr.clientcheck.CheckScreens.ItemSheetScreen;
import com.trtr.clientcheck.CheckScreens.Label;
import com.trtr.clientcheck.CheckScreens.TooltipSheetScreen;
import com.trtr.crafting.KnappingMenu;
import com.trtr.knowledge.Notebook;
import com.trtr.knowledge.client.NotebookScreen;
import com.trtr.process.NotebookData;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/**
 * 客户端自检（docs/032）：只在 {@code -Dtrtr.clientCheck=true} 时启用。进入游戏后不需要任何输入：
 * 新建一个创造模式的超平坦世界，按模块把每个方块的每种外观摆在灰色地面上截图，再截物品表、提示框、
 * 模组的界面和居民，最后写出清单并退出。在 gameTest 源集里，不进发布的 jar。
 *
 * 鼠标：自检期间始终把窗口标成“未激活”（{@code MouseHandler.grabMouse} 因此什么都不做），世界里始终开着一个
 * 空界面，每帧还把 GLFW 的光标模式改回普通。启动时 {@link DesktopGuard} 确认进程在隐藏桌面上。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ClientCheck {
    public static final boolean ACTIVE = Boolean.getBoolean("trtr.clientCheck");
    public static final double FOV = 60.0;
    static final String MARK = "[trtr-client-check] ";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String WORLD = "trtr_client_check";
    private static final int COLUMNS = 6;
    private static final int ROWS = 3;
    private static final int SPACING = 3;
    private static final int MAX_STATES_PER_BLOCK = 16;
    private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Pattern RAW_KEY = Pattern.compile("(^|[\\s(\\[])[a-zA-Z_]+\\.trtr\\.[a-z0-9_.]+");
    private static final Pattern FORMAT_ERROR = Pattern.compile("%[sd]|%\\d\\$s|Format error");

    static {
        if (ACTIVE) {
            String desktop = DesktopGuard.requireHiddenDesktop();
            LOGGER.info(MARK + "active on hidden desktop '{}'", desktop);
        }
    }

    // ---- 脚本：一串步骤，每个客户端刻推进一次

    private interface Step {
        String name();

        default void begin() throws Exception {}

        default boolean done() throws Exception {
            return true;
        }

        default int timeoutTicks() {
            return 20 * 90;
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    private static final List<Step> steps = new ArrayList<>();
    private static int cursor;
    private static boolean begun;
    private static int stepStartedAt;
    private static int ticks;
    private static int frames;
    private static boolean finished;
    private static int cursorResets;
    private static final HoldScreen HOLD = new HoldScreen();
    private static final AtomicInteger savedShots = new AtomicInteger();
    private static final JsonObject manifest = new JsonObject();
    private static final JsonArray shots = new JsonArray();
    private static final JsonArray problems = new JsonArray();
    private static final JsonArray notes = new JsonArray();
    private static final JsonObject appearances = new JsonObject();
    private static int floorY;

    private static Step act(String name, Action action) {
        return new Step() {
            @Override public String name() { return name; }
            @Override public void begin() throws Exception { action.run(); }
        };
    }

    private static Step await(String name, BooleanSupplier condition, int timeoutTicks) {
        return new Step() {
            @Override public String name() { return name; }
            @Override public boolean done() { return condition.getAsBoolean(); }
            @Override public int timeoutTicks() { return timeoutTicks; }
        };
    }

    /** Tells the game, not the system, where the mouse is (GUI coordinates): no real cursor is moved. */
    private static void pointAt(int x, int y) throws ReflectiveOperationException {
        Minecraft minecraft = Minecraft.getInstance();
        var window = minecraft.getWindow();
        double[] at = {(double) x * window.getScreenWidth() / window.getGuiScaledWidth(), (double) y * window.getScreenHeight() / window.getGuiScaledHeight()};
        String[] names = {"xpos", "ypos"};
        for (int i = 0; i < 2; i++) {
            var field = net.minecraft.client.MouseHandler.class.getDeclaredField(names[i]);
            field.setAccessible(true);
            field.setDouble(minecraft.mouseHandler, at[i]);
        }
    }

    private static Step waitTicks(int count) {
        return new Step() {
            private int until;
            @Override public String name() { return "wait " + count + " ticks"; }
            @Override public void begin() { until = ticks + count; }
            @Override public boolean done() { return ticks >= until; }
        };
    }

    private static Step waitFrames(int count) {
        return new Step() {
            private int until;
            @Override public String name() { return "wait " + count + " frames"; }
            @Override public void begin() { until = frames + count; }
            @Override public boolean done() { return frames >= until; }
        };
    }

    private static Step onServer(String name, Consumer<MinecraftServer> work) {
        return new Step() {
            private CompletableFuture<Void> future;
            @Override public String name() { return name; }
            @Override public void begin() {
                MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
                if (server == null) throw new IllegalStateException("no integrated server");
                future = server.submit(() -> work.accept(server));
            }
            @Override public boolean done() {
                if (!future.isDone()) return false;
                future.join();
                return true;
            }
        };
    }

    /** 等区块重建完、画过几帧，再用原版的截图代码存盘。 */
    private static List<Step> shot(String file, String kind, String module, JsonArray entries) {
        Minecraft minecraft = Minecraft.getInstance();
        Step grab = new Step() {
            private int expected;
            @Override public String name() { return "screenshot " + file; }
            @Override public void begin() throws IOException {
                Path target = minecraft.gameDirectory.toPath().resolve("screenshots").resolve(file);
                Files.deleteIfExists(target);
                expected = savedShots.get() + 1;
                Screenshot.grab(minecraft.gameDirectory, file, minecraft.getMainRenderTarget(), message -> savedShots.incrementAndGet());
                JsonObject json = new JsonObject();
                json.addProperty("file", file);
                json.addProperty("kind", kind);
                json.addProperty("module", module);
                json.add("entries", entries);
                shots.add(json);
            }
            @Override public boolean done() { return savedShots.get() >= expected; }
        };
        return List.of(
                await("chunks rendered for " + file, () -> minecraft.level == null || minecraft.levelRenderer.hasRenderedAllSections(), 20 * 30),
                waitFrames(4), grab);
    }

    private static void plan(Collection<Step> more) {
        steps.addAll(cursor + 1, more);
    }

    // ---- 事件

    @SubscribeEvent
    public static void onFramePre(RenderFrameEvent.Pre event) {
        if (ACTIVE) keepPassive();
    }

    @SubscribeEvent
    public static void onFramePost(RenderFrameEvent.Post event) {
        if (!ACTIVE) return;
        frames++;
        keepPassive();
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (ACTIVE && event.usedConfiguredFov()) event.setFOV(FOV);
    }

    @SubscribeEvent
    public static void onTickPre(ClientTickEvent.Pre event) {
        if (ACTIVE) keepPassive();
    }

    @SubscribeEvent
    public static void onTickPost(ClientTickEvent.Post event) {
        if (!ACTIVE || finished) return;
        keepPassive();
        ticks++;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.screen == null && minecraft.getOverlay() == null) {
            minecraft.setScreen(HOLD);
        }
        if (steps.isEmpty()) script();
        try {
            // 一刻里可以连着做完几个立即完成的步骤，但等待类步骤每刻只查一次。
            for (int guard = 0; guard < 64 && cursor < steps.size(); guard++) {
                Step step = steps.get(cursor);
                if (!begun) {
                    begun = true;
                    stepStartedAt = ticks;
                    step.begin();
                }
                if (!step.done()) {
                    if (ticks - stepStartedAt > step.timeoutTicks()) {
                        throw new IllegalStateException("timed out after " + step.timeoutTicks() + " ticks");
                    }
                    return;
                }
                cursor++;
                begun = false;
            }
            if (cursor >= steps.size()) finish("ok");
        } catch (Throwable error) {
            String where = cursor < steps.size() ? steps.get(cursor).name() : "end";
            LOGGER.error(MARK + "FAILED in step '{}'", where, error);
            finish("failed in step '" + where + "': " + error);
        }
    }

    /** 不让游戏认为窗口在前台（不抓鼠标），并保证光标模式是普通。 */
    private static void keepPassive() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setWindowActive(false);
        if (minecraft.getWindow() == null) return;
        long window = minecraft.getWindow().getWindow();
        if (GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) != GLFW.GLFW_CURSOR_NORMAL) {
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            cursorResets++;
            LOGGER.error(MARK + "the cursor mode was not NORMAL and has been reset ({} time(s))", cursorResets);
        }
    }

    private static void finish(String status) {
        finished = true;
        Minecraft minecraft = Minecraft.getInstance();
        manifest.addProperty("status", status);
        manifest.addProperty("cursor_resets", cursorResets);
        manifest.addProperty("ticks", ticks);
        manifest.addProperty("frames", frames);
        manifest.addProperty("language", minecraft.getLanguageManager().getSelected());
        manifest.addProperty("window", minecraft.getWindow().getWidth() + "x" + minecraft.getWindow().getHeight());
        manifest.add("screenshots", shots);
        manifest.add("problems", problems);
        manifest.add("notes", notes);
        try {
            Files.writeString(minecraft.gameDirectory.toPath().resolve("client-check-manifest.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(manifest), StandardCharsets.UTF_8);
        } catch (IOException error) {
            LOGGER.error(MARK + "could not write the manifest", error);
        }
        LOGGER.info(MARK + "finished: {}; {} screenshot(s); stopping the client", status, shots.size());
        minecraft.stop();
    }

    private static void problem(String kind, String subject, String detail) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", kind);
        json.addProperty("subject", subject);
        json.addProperty("detail", detail);
        problems.add(json);
        LOGGER.warn(MARK + "{}: {} - {}", kind, subject, detail);
    }

    private static void note(String kind, String subject, String detail) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", kind);
        json.addProperty("subject", subject);
        json.addProperty("detail", detail);
        notes.add(json);
    }

    // ---- 脚本内容

    private static void script() {
        Minecraft minecraft = Minecraft.getInstance();
        steps.add(await("title screen", () -> minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null, 20 * 240));
        steps.add(waitTicks(10));
        steps.add(act("create the world", ClientCheck::createWorld));
        steps.add(await("joined the world", () -> minecraft.level != null && minecraft.player != null
                && minecraft.getSingleplayerServer() != null && minecraft.screen == HOLD, 20 * 180));
        steps.add(waitTicks(40));
        if (EXHIBITION) {
            steps.add(onServer("build the exhibition", ClientCheck::buildExhibition));
            steps.add(await("exhibition built", () -> exhibitionReport != null, 20 * 240));
            steps.add(waitTicks(60));
            steps.add(act("plan the exhibition tour", ClientCheck::planExhibitionTour));
            return;
        }
        if (VIEWER != null) {
            planViewer();
            return;
        }
        steps.add(onServer("prepare the stage", ClientCheck::prepareStage));
        steps.add(waitTicks(20));
        if (TURNING) {
            planTurning(steps);
            return;
        }
        if (YARDS) {
            planYards(steps);
            planTown(steps);
            return;
        }
        if (CARE) {
            planCare(steps);
            return;
        }
        if (STEEL) {
            planSteel(steps);
            return;
        }
        if (WATER) {
            planWater(steps);
            return;
        }
        if (HEAT) {
            planHeat(steps);
            return;
        }
        if (SCREENS) {
            planKiln(steps);
            planShafts(steps);
            planBathsAndCells(steps);
            planSignals(steps);
            return;
        }
        steps.add(act("plan the showcase", ClientCheck::planShowcase));
    }

    // ---- viewer mode: run_client_check.ps1 -Viewer jei|emi. The recipe viewer is on the classpath; every category of the
    // mod is opened in its own screen and photographed, with every reaction known so that nothing is held back.

    private static final String VIEWER = switch (String.valueOf(System.getenv("TRTR_CLIENT_CHECK_MODE"))) {
        case "jei" -> "com.trtr.compat.jei.TrtrJeiPlugin";
        case "emi" -> "com.trtr.compat.emi.TrtrEmiPlugin";
        default -> null;
    };

    private static boolean openInViewer(String category) {
        try {
            return (boolean) Class.forName(VIEWER).getMethod("open", String.class).invoke(null, category);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the viewer plugin cannot be opened", e);
        }
    }

    private static void planViewer() {
        Minecraft minecraft = Minecraft.getInstance();
        steps.add(onServer("know every reaction", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            Notebook.catalog().values().forEach(reaction -> Notebook.causedReaction(player, reaction));
        }));
        steps.add(waitTicks(100));
        steps.add(await("viewer ready", () -> openInViewer("LIME"), 20 * 120));
        for (com.trtr.compat.recipes.ProcessCategory category : com.trtr.compat.recipes.ProcessCategory.values()) {
            steps.add(act("open " + category, () -> {
                minecraft.setScreen(HOLD);
                if (!openInViewer(category.name())) problem("viewer_category_empty", category.key(), "nothing to show");
            }));
            steps.add(waitTicks(6));
            steps.addAll(shot("viewer_" + String.format("%02d_", category.ordinal() + 1) + category.key() + ".png", "screen", "compat", array(VIEWER + ", " + category.key())));
        }
        steps.add(act("close the viewer", () -> minecraft.setScreen(HOLD)));
    }

    // ---- exhibition mode (docs/035): run_client_check.ps1 -Showcase. Builds the exhibition with the real builder in a
    // fresh flat world, then flies down the street: one overview and one gallery shot per hall, one close-up per rig.

    private static final boolean EXHIBITION = "showcase".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));
    private static volatile com.trtr.showcase.Showcase.Report exhibitionReport;
    private static BlockPos exhibitionOrigin;

    private static void buildExhibition(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.setDayTime(6000);
        level.setWeatherParameters(1_000_000, 0, false, false);
        exhibitionOrigin = new BlockPos(0, level.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0), 0);
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SPECTATOR);
        com.trtr.showcase.Showcase.start(level, exhibitionOrigin, com.trtr.showcase.Showcase.Mode.BUILD, null, true,
                report -> exhibitionReport = report);
    }

    private static void planExhibitionTour() {
        Minecraft minecraft = Minecraft.getInstance();
        ServerLevel level = minecraft.getSingleplayerServer().overworld();
        com.trtr.showcase.Showcase.Report report = exhibitionReport;
        manifest.addProperty("exhibition_blocks", report.blocks);
        manifest.addProperty("exhibition_state_samples", report.samples);
        manifest.addProperty("exhibition_items", report.items);
        manifest.addProperty("exhibition_rigs", report.rigs);
        for (String problem : report.problems) problem("exhibition_build", "showcase", problem);
        List<Step> plan = new ArrayList<>();
        BlockPos o = exhibitionOrigin;
        plan.add(onServer("camera at the street head", server -> camera(server, o.getX() - 12.5, o.getY() + 5, o.getZ() + 0.5, -90, 12)));
        plan.add(waitTicks(40));
        plan.addAll(shot("showcase_00_street.png", "exhibition", "street", array("the head of the street: directory board and lectern")));
        for (com.trtr.showcase.Hall hall : com.trtr.showcase.Hall.values()) {
            com.trtr.showcase.Stage stage = com.trtr.showcase.Showcase.stage(level, o, hall);
            String prefix = String.format("showcase_%02d_%s", hall.ordinal() + 1, hall.key());
            int side = stage.side;
            float yaw = side > 0 ? 0 : 180;
            double midX = stage.at(stage.width / 2, 0, 0).getX() + 0.5;
            double frontZ = stage.at(0, 0, 0).getZ() + 0.5;
            plan.add(onServer("camera over " + hall.key(), server -> camera(server, midX, o.getY() + 30, frontZ - side * 22, yaw, 38)));
            plan.add(waitTicks(30));
            plan.addAll(shot(prefix + ".png", "exhibition", hall.key(), array("hall " + hall.key() + " from above the street")));
            plan.add(onServer("camera in the gallery of " + hall.key(), server -> camera(server, midX - 12, o.getY() + 7, frontZ - side * 2, yaw, 32)));
            plan.add(waitTicks(20));
            plan.addAll(shot(prefix + "_gallery.png", "exhibition", hall.key(), array("gallery of " + hall.key() + ": blocks, state samples, labels")));
            for (var rig : com.trtr.showcase.Showcase.rigBoxes(level, hall).entrySet()) {
                int[] box = rig.getValue();
                double centreX = (box[0] + box[3] + 1) / 2.0;
                double span = Math.max(Math.max(box[3] - box[0] + 1, box[5] - box[2] + 1), 6);
                double near = side > 0 ? box[2] : box[5] + 1;
                // Steep, from above the near edge: the wheel troughs overhang the front of many rigs.
                double eyeY = Math.max(box[4] + 3.0, o.getY() + 5.0) + span * 0.55;
                String name = rig.getKey().replace("hazard:", "");
                plan.add(onServer("camera at rig " + name, server -> camera(server, centreX, eyeY, near - side * (span * 0.25 + 1.5), yaw, 56)));
                plan.add(waitTicks(20));
                plan.addAll(shot(prefix + "_" + name + ".png", "exhibition", hall.key(), array("rig " + rig.getKey())));
                if (name.equals("settlement")) { // its library is a corner of a big plot, under a roof
                    plan.add(onServer("camera at the library", server -> camera(server, box[0] + 41.0, o.getY() + 2.4, box[2] - 3.5, 0, 14)));
                    plan.add(waitTicks(20));
                    plan.addAll(shot(prefix + "_library.png", "exhibition", hall.key(), array("the settlement's library with the scribe at the lectern")));
                }
            }
        }
        plan.add(onServer("audit the rigs", server -> {
            for (String changed : com.trtr.showcase.Showcase.audit(server.overworld())) problem("exhibition_rig_changed", "showcase", changed);
            com.trtr.showcase.Showcase.release();
        }));
        plan(plan);
    }

    private static void createWorld() throws IOException {
        Minecraft minecraft = Minecraft.getInstance();
        Path save = minecraft.gameDirectory.toPath().resolve("saves").resolve(WORLD);
        if (Files.exists(save)) {
            try (var walk = Files.walk(save)) {
                for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        minecraft.options.hideGui = true;
        minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261229L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                minecraft.screen);
    }

    private static final int STAGE_MIN_X = -14;
    private static final int STAGE_MAX_X = 30;
    private static final int STAGE_MIN_Z = -16;
    private static final int STAGE_MAX_Z = 26;
    private static final int STAGE_HEIGHT = 8;

    private static void prepareStage(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.setDayTime(6000);
        level.setWeatherParameters(1_000_000, 0, false, false);
        floorY = level.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0) - 1;
        for (int x = STAGE_MIN_X; x <= STAGE_MAX_X; x++) {
            for (int z = STAGE_MIN_Z; z <= STAGE_MAX_Z; z++) {
                level.setBlock(new BlockPos(x, floorY, z), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), PLACE_FLAGS);
            }
        }
        clearStage(level);
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, 8, floorY + 6, 12, 180, 40);
        server.tickRateManager().setFrozen(true);
    }

    private static void clearStage(ServerLevel level) {
        List<Entity> doomed = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof Player)) doomed.add(entity);
        }
        doomed.forEach(Entity::discard);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = STAGE_MIN_X; x <= STAGE_MAX_X; x++) {
            for (int z = STAGE_MIN_Z; z <= STAGE_MAX_Z; z++) {
                pos.set(x, floorY, z);
                if (!level.getBlockState(pos).is(Blocks.LIGHT_GRAY_CONCRETE)) {
                    level.removeBlockEntity(pos);
                    level.setBlock(pos, Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), PLACE_FLAGS | Block.UPDATE_SUPPRESS_DROPS);
                }
                for (int y = floorY + 1; y <= floorY + STAGE_HEIGHT; y++) {
                    pos.set(x, y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), PLACE_FLAGS | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
        doomed.clear();
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof Player)) doomed.add(entity);
        }
        doomed.forEach(Entity::discard);
        Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) mc.particleEngine.setLevel(mc.level);
        });
    }

    private record Shown(Block block, BlockState state, String label) {}

    private static void planShowcase() {
        Minecraft minecraft = Minecraft.getInstance();
        Map<Object, String> owners = RegistryDump.owners();
        ResourceLocation missingSprite = MissingTextureAtlasSprite.getLocation();
        BakedModel missingModel = minecraft.getModelManager().getMissingModel();
        BlockModelShaper shaper = minecraft.getBlockRenderer().getBlockModelShaper();

        // 方块：每个模块一组，每个方块取所有“模型不同”的状态。
        Map<String, List<Shown>> blocksByModule = new TreeMap<>();
        int blockCount = 0;
        int stateCount = 0;
        for (var entry : new TreeMap<>(idMap(BuiltInRegistries.BLOCK.entrySet())).entrySet()) {
            Block block = entry.getValue();
            String id = entry.getKey().getPath();
            String module = RegistryDump.moduleOf(block, owners);
            // 按烘焙出来的四边形和染色结果分，不按模型对象：多部件模型每个状态一个对象，空罐子的四种液体颜色其实是一个样子。
            Map<Object, BlockState> distinct = new HashMap<>();
            List<BlockState> chosen = new ArrayList<>();
            // 同一个模型有含水和不含水两种状态时，摆不含水的那个。
            List<BlockState> states = new ArrayList<>(block.getStateDefinition().getPossibleStates());
            states.sort(Comparator.comparing((BlockState state) -> state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED)));
            Set<String> gaps = new LinkedHashSet<>();
            Set<String> halos = new LinkedHashSet<>();
            for (BlockState state : states) {
                BakedModel model = shaper.getBlockModel(state);
                boolean first = distinct.putIfAbsent(appearance(model, state), state) == null;
                if (first) chosen.add(state);
                if (model == missingModel) problem("missing_block_model", "trtr:" + id, describe(state, null));
                if (first && !coversAllFaces(model, state)) {
                    if (state.isSolidRender(minecraft.level, BlockPos.ZERO)) {
                        gaps.add(describe(state, null));
                    }
                    // 模型有敞开的面，方块却还按整块遮挡、按整块算环境光遮蔽——截图里非整块模型周围那一圈方形暗影。
                    List<String> why = new ArrayList<>();
                    if (state.canOcclude() && !state.useShapeForLightOcclusion()) why.add("canOcclude"); // layers occlude by their shape, as snow does
                    if (state.getShadeBrightness(minecraft.level, BlockPos.ZERO) < 1.0F) why.add("full-cube ambient occlusion");
                    if (state.getLightBlock(minecraft.level, BlockPos.ZERO) > 1) why.add("blocks light " + state.getLightBlock(minecraft.level, BlockPos.ZERO));
                    if (!why.isEmpty()) halos.add(String.join(" + ", why));
                }
            }
            if (!halos.isEmpty()) {
                problem("open_model_lit_as_full_cube", "trtr:" + id, "the model leaves sides of the cube open, but the block state "
                        + "still behaves as a full cube for lighting or culling: " + String.join("; ", halos));
            }
            if (!gaps.isEmpty()) {
                problem("occluding_block_with_open_faces", "trtr:" + id, "the block hides the faces of its neighbours and blocks light, "
                        + "but its model does not fill every side of the cube (missing noOcclusion?): " + String.join("; ", gaps));
            }
            if (chosen.size() > 1 && chosen.stream().allMatch(state -> spritesAllMissing(shaper.getBlockModel(state), state, missingSprite))) {
                note("unpainted_block_shown_once", "trtr:" + id, chosen.size() + " appearances, none of them has a painted texture");
                chosen = new ArrayList<>(chosen.subList(0, 1));
            }
            if (chosen.size() > MAX_STATES_PER_BLOCK) {
                note("states_truncated", "trtr:" + id, chosen.size() + " distinct appearances, showing " + MAX_STATES_PER_BLOCK);
                chosen = chosen.subList(0, MAX_STATES_PER_BLOCK);
            }
            Set<Property<?>> varying = new LinkedHashSet<>();
            for (Property<?> property : block.getStateDefinition().getProperties()) {
                Set<Object> values = new LinkedHashSet<>();
                for (BlockState state : chosen) values.add(state.getValue(property));
                if (values.size() > 1) varying.add(property);
            }
            JsonArray looks = new JsonArray();
            for (BlockState state : chosen) looks.add(net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state));
            appearances.add("trtr:" + id, looks);
            Set<String> missing = new LinkedHashSet<>();
            for (BlockState state : chosen) {
                if (spritesMissing(shaper.getBlockModel(state), state, missingSprite)) missing.add(describe(state, varying));
                blocksByModule.computeIfAbsent(module, key -> new ArrayList<>()).add(new Shown(block, state, describe(state, varying)));
                stateCount++;
            }
            if (!missing.isEmpty()) {
                note("block_with_missing_texture", "trtr:" + id, String.join("; ", missing));
            }
            blockCount++;
        }
        // Read by scripts/generate_x_showcase_data.py: the exhibition shows one cell per distinct appearance (docs/035).
        manifest.add("appearances", appearances);
        manifest.addProperty("blocks", blockCount);
        manifest.addProperty("block_appearances", stateCount);

        // 物品：按创造模式物品栏的顺序，分到各模块。
        Map<String, List<Cell>> itemsByModule = new TreeMap<>();
        List<ItemStack> withTooltips = new ArrayList<>();
        Map<ItemStack, Integer> tooltipLength = new IdentityHashMap<>();
        int itemCount = 0;
        for (var holder : TRTRItems.ITEMS.getEntries()) {
            Item item = holder.get();
            String id = holder.getId().getPath();
            ItemStack stack = item.getDefaultInstance();
            String module = RegistryDump.moduleOf(item, owners);
            itemsByModule.computeIfAbsent(module, key -> new ArrayList<>()).add(new Cell(stack, id));
            itemCount++;
            try {
                BakedModel model = minecraft.getItemRenderer().getModel(stack, minecraft.level, minecraft.player, 0);
                if (model == missingModel) {
                    problem("missing_item_model", "trtr:" + id, "the item renders as the missing model");
                } else if (!model.isCustomRenderer() && spritesMissing(model, null, missingSprite)) {
                    note("item_with_missing_texture", "trtr:" + id, "");
                }
            } catch (Throwable error) {
                problem("item_model_error", "trtr:" + id, error.toString());
            }
            String name = stack.getHoverName().getString();
            if (RAW_KEY.matcher(name).find() || name.equals(item.getDescriptionId())) {
                problem("untranslated_name", "trtr:" + id, name);
            }
            try {
                List<Component> lines = stack.getTooltipLines(Item.TooltipContext.of(minecraft.level), minecraft.player, TooltipFlag.Default.NORMAL);
                for (Component line : lines) {
                    String text = line.getString();
                    if (RAW_KEY.matcher(text).find()) problem("untranslated_tooltip", "trtr:" + id, text);
                    else if (FORMAT_ERROR.matcher(text).find()) problem("tooltip_format", "trtr:" + id, text);
                }
                tooltipLength.put(stack, lines.size());
                if (lines.size() > 1) withTooltips.add(stack);
            } catch (Throwable error) {
                problem("tooltip_error", "trtr:" + id, error.toString());
            }
        }
        manifest.addProperty("items", itemCount);
        manifest.addProperty("items_with_tooltip_lines", withTooltips.size());

        List<Step> plan = new ArrayList<>();
        for (var entry : blocksByModule.entrySet()) {
            List<Shown> all = entry.getValue();
            int perPage = COLUMNS * ROWS;
            for (int start = 0, page = 1; start < all.size(); start += perPage, page++) {
                List<Shown> part = List.copyOf(all.subList(start, Math.min(all.size(), start + perPage)));
                String file = entry.getKey() + "_" + page + ".png";
                String caption = entry.getKey() + " blocks " + page + "/" + ((all.size() + perPage - 1) / perPage);
                JsonArray entries = new JsonArray();
                for (Shown shown : part) {
                    entries.add(BuiltInRegistries.BLOCK.getKey(shown.block()) + (shown.label().isEmpty() ? "" : "[" + shown.label() + "]"));
                }
                plan.add(onServer("build " + file, server -> buildPage(server, part)));
                plan.add(act("label " + file, () -> HOLD.show(caption, labels(part))));
                plan.add(waitTicks(8));
                plan.addAll(shot(file, "blocks", entry.getKey(), entries));
            }
        }
        plan.add(onServer("clear the stage", server -> clearStage(server.overworld())));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));

        // 居民：解冻（否则客户端不插值朝向），三个不同衣色，前后各一张。
        plan.add(onServer("spawn settlers", ClientCheck::spawnSettlers));
        plan.add(waitTicks(30));
        plan.add(onServer("camera in front of the settlers", server -> camera(server, 8.5, floorY + 2.5, 8.5 + 4.0, 180, 8)));
        plan.add(waitTicks(15));
        plan.addAll(shot("settler_entity_1.png", "entity", "settler", array("trtr:settler x3, seen from the front")));
        plan.add(onServer("camera behind the settlers", server -> camera(server, 8.5, floorY + 2.5, 8.5 - 4.0, 0, 8)));
        plan.add(waitTicks(15));
        plan.addAll(shot("settler_entity_2.png", "entity", "settler", array("trtr:settler x3, seen from the back")));
        plan.add(onServer("remove the settlers", server -> {
            clearStage(server.overworld());
            camera(server, 8, floorY + 6, 12, 180, 40);
        }));

        // 盔甲穿在玩家身上（docs/047）：客户端自己造几个假玩家，前后各一张。
        plan.add(act("dress the players", ClientCheck::dressPlayers));
        plan.add(onServer("camera in front of the suits", server -> camera(server, 8.5, floorY + 2.4, 8.5 + 5.2, 180, 4)));
        plan.add(waitTicks(15));
        plan.addAll(shot("arms_worn_1.png", "entity", "arms", array("quilt, bronze, mail, plate, the ceramic suit, the nylon vest, on players from the front")));
        plan.add(onServer("camera behind the suits", server -> camera(server, 8.5, floorY + 2.4, 8.5 - 5.2, 0, 4)));
        plan.add(waitTicks(15));
        plan.addAll(shot("arms_worn_2.png", "entity", "arms", array("the same from behind")));
        plan.add(act("undress the players", () -> {
            for (int i = 0; i < com.trtr.arms.ArmsModule.SUITS.size(); i++) minecraft.level.removeEntity(FIRST_MODEL - i, Entity.RemovalReason.DISCARDED);
        }));
        planTurning(plan);
        planYards(plan);
        planTown(plan);
        planCare(plan);
        planSteel(plan);
        planWater(plan);
        planHeat(plan);
        plan.add(onServer("camera back", server -> camera(server, 8, floorY + 6, 12, 180, 40)));

        // 田里看得出的毛病（docs/020“看得见”）：真的耕地上种着熟麦子，每样毛病一块、好的一块；一头壮牛、一头瘦牛。俯拍一张。
        plan.add(onServer("lay out the fields", ClientCheck::layFields));
        plan.add(waitTicks(30));
        plan.add(onServer("camera over the fields", server -> camera(server, 9.5, floorY + 11, 9.0, 180, 58)));
        plan.add(waitTicks(15));
        plan.addAll(shot("life_fields.png", "world", "life", array("trtr field looks on farmland sown with ripe wheat, west to east: "
                + String.join(", ", FIELD_PLOTS) + "; behind them a cow in good flesh (west) and a thin one (east)."
                + " Drowned needs a swamp and chilled a cold biome, so those two are not staged here.")));
        plan.add(onServer("clear the fields", server -> {
            clearStage(server.overworld());
            camera(server, 8, floorY + 6, 12, 180, 40);
        }));
        planLife(plan);

        // 物品表
        for (var entry : itemsByModule.entrySet()) {
            List<Cell> all = entry.getValue();
            int perPage = ItemSheetScreen.columns(minecraft.getWindow().getGuiScaledWidth())
                    * ItemSheetScreen.rows(minecraft.getWindow().getGuiScaledHeight());
            for (int start = 0, page = 1; start < all.size(); start += perPage, page++) {
                List<Cell> part = List.copyOf(all.subList(start, Math.min(all.size(), start + perPage)));
                String file = entry.getKey() + "_items_" + page + ".png";
                String caption = entry.getKey() + " items " + page + "/" + ((all.size() + perPage - 1) / perPage);
                JsonArray entries = new JsonArray();
                part.forEach(cell -> entries.add("trtr:" + cell.caption()));
                plan.add(act("open " + file, () -> minecraft.setScreen(new ItemSheetScreen(caption, part))));
                plan.addAll(shot(file, "items", entry.getKey(), entries));
            }
        }

        // 提示框：提示最长的几件
        // 每个模块取提示最长的两件，免得满页都是同一类工具。
        withTooltips.sort(Comparator.comparingInt((ItemStack stack) -> -tooltipLength.get(stack)));
        Map<String, Integer> taken = new TreeMap<>();
        withTooltips.removeIf(stack -> taken.merge(RegistryDump.moduleOf(stack.getItem(), owners), 1, Integer::sum) > 2);
        for (int page = 0; page < 8 && page * 4 < withTooltips.size(); page++) {
            List<ItemStack> part = List.copyOf(withTooltips.subList(page * 4, Math.min(withTooltips.size(), page * 4 + 4)));
            String file = "screen_tooltips_" + (page + 1) + ".png";
            JsonArray entries = new JsonArray();
            part.forEach(stack -> entries.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
            plan.add(act("open " + file, () -> minecraft.setScreen(new TooltipSheetScreen("tooltips " + file, part))));
            plan.addAll(shot(file, "screen", "tooltips", entries));
        }
        plan.add(act("back to the world", () -> minecraft.setScreen(HOLD)));

        planScreens(plan);
        plan(plan);
        LOGGER.info(MARK + "planned {} block appearances of {} blocks and {} items", stateCount, blockCount, itemCount);
    }

    private static <T> Map<ResourceLocation, T> idMap(Set<? extends Map.Entry<? extends net.minecraft.resources.ResourceKey<T>, T>> entries) {
        Map<ResourceLocation, T> map = new LinkedHashMap<>();
        for (var entry : entries) {
            if (entry.getKey().location().getNamespace().equals(TRTR.MODID)) map.put(entry.getKey().location(), entry.getValue());
        }
        return map;
    }

    private static JsonArray array(String... values) {
        JsonArray array = new JsonArray();
        for (String value : values) array.add(value);
        return array;
    }

    private static boolean spritesMissing(BakedModel model, BlockState state, ResourceLocation missingSprite) {
        RandomSource random = RandomSource.create(42);
        List<Direction> sides = new ArrayList<>(List.of(Direction.values()));
        sides.add(null);
        for (Direction side : sides) {
            for (BakedQuad quad : model.getQuads(state, side, random, ModelData.EMPTY, null)) {
                if (quad.getSprite().contents().name().equals(missingSprite)) return true;
            }
        }
        return false;
    }

    private static boolean spritesAllMissing(BakedModel model, BlockState state, ResourceLocation missingSprite) {
        RandomSource random = RandomSource.create(42);
        List<Direction> sides = new ArrayList<>(List.of(Direction.values()));
        sides.add(null);
        int quads = 0;
        for (Direction side : sides) {
            for (BakedQuad quad : model.getQuads(state, side, random, ModelData.EMPTY, null)) {
                quads++;
                if (!quad.getSprite().contents().name().equals(missingSprite)) return false;
            }
        }
        return quads > 0;
    }

    /** 一个状态看上去的样子：全部四边形（顶点、贴图、染色后的颜色）。两个状态的这个值相同，画出来就一样。 */
    private static Object appearance(BakedModel model, BlockState state) {
        Minecraft minecraft = Minecraft.getInstance();
        RandomSource random = RandomSource.create(42);
        List<Direction> sides = new ArrayList<>(List.of(Direction.values()));
        sides.add(null);
        List<Object> key = new ArrayList<>();
        for (Direction side : sides) {
            for (BakedQuad quad : model.getQuads(state, side, random, ModelData.EMPTY, null)) {
                key.add(java.util.Arrays.hashCode(quad.getVertices()));
                key.add(quad.getSprite().contents().name());
                key.add(quad.isTinted() ? minecraft.getBlockColors().getColor(state, minecraft.level, BlockPos.ZERO, quad.getTintIndex()) : -1);
            }
            key.add(side);
        }
        return key.size() == sides.size() ? model : key; // nothing baked (missing or invisible): fall back to the object
    }

    /** 模型在立方体的六个面上是否都铺满了（按贴在面上的四边形面积算）。 */
    private static boolean coversAllFaces(BakedModel model, BlockState state) {
        RandomSource random = RandomSource.create(42);
        List<Direction> sides = new ArrayList<>(List.of(Direction.values()));
        sides.add(null);
        double[] area = new double[6];
        for (Direction side : sides) {
            for (BakedQuad quad : model.getQuads(state, side, random, ModelData.EMPTY, null)) {
                int[] data = quad.getVertices();
                int stride = data.length / 4;
                float[][] corner = new float[4][3];
                for (int vertex = 0; vertex < 4; vertex++) {
                    for (int axis = 0; axis < 3; axis++) corner[vertex][axis] = Float.intBitsToFloat(data[vertex * stride + axis]);
                }
                for (Direction face : Direction.values()) {
                    int axis = face.getAxis().ordinal();
                    float plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
                    boolean onFace = true;
                    for (float[] point : corner) onFace &= Math.abs(point[axis] - plane) < 1.0E-3F;
                    if (!onFace) continue;
                    double ax = corner[2][0] - corner[0][0], ay = corner[2][1] - corner[0][1], az = corner[2][2] - corner[0][2];
                    double bx = corner[3][0] - corner[1][0], by = corner[3][1] - corner[1][1], bz = corner[3][2] - corner[1][2];
                    double cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
                    area[face.ordinal()] += 0.5 * Math.sqrt(cx * cx + cy * cy + cz * cz);
                }
            }
        }
        for (double value : area) {
            if (value < 0.99) return false;
        }
        return true;
    }

    private static String describe(BlockState state, Set<Property<?>> only) {
        List<String> parts = new ArrayList<>();
        for (Property<?> property : state.getProperties()) {
            if (only == null || only.contains(property)) parts.add(property.getName() + "=" + value(state, property));
        }
        return String.join(",", parts);
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static BlockPos cell(int index) {
        return new BlockPos(index % COLUMNS * SPACING, floorY + 1, index / COLUMNS * SPACING);
    }

    private static void buildPage(MinecraftServer server, List<Shown> part) {
        ServerLevel level = server.overworld();
        clearStage(level);
        for (int index = 0; index < part.size(); index++) {
            Shown shown = part.get(index);
            BlockPos pos = cell(index);
            String id = BuiltInRegistries.BLOCK.getKey(shown.block()).toString();
            try {
                level.setBlock(pos, shown.state(), PLACE_FLAGS);
                BlockState actual = level.getBlockState(pos);
                if (actual != shown.state()) {
                    note("state_changed_on_placement", id, shown.label() + " became " + actual);
                }
            } catch (Throwable error) {
                problem("placement_error", id, shown.label() + ": " + error);
            }
        }
        int rows = (part.size() + COLUMNS - 1) / COLUMNS;
        double front = (rows - 1) * SPACING + 0.5;
        camera(server, (COLUMNS - 1) * SPACING / 2.0 + 0.5, floorY + 1 + 7.5, front + 6.0, 180, 46);
    }

    /** 把（旁观模式的）玩家放到让眼睛位于给定位置的地方。 */
    private static void camera(MinecraftServer server, double x, double eyeY, double z, float yaw, float pitch) {
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.teleportTo(server.overworld(), x, eyeY - player.getEyeHeight(), z, yaw, pitch);
    }

    private static List<Label> labels(List<Shown> part) {
        List<Label> labels = new ArrayList<>();
        for (int index = 0; index < part.size(); index++) {
            Shown shown = part.get(index);
            BlockPos pos = cell(index);
            List<String> lines = new ArrayList<>();
            lines.add(BuiltInRegistries.BLOCK.getKey(shown.block()).getPath());
            if (!shown.label().isEmpty()) {
                for (String piece : shown.label().split(",")) lines.add(piece);
            }
            labels.add(new Label(new Vec3(pos.getX() + 0.5, pos.getY() - 0.02, pos.getZ() + 1.45), lines));
        }
        return labels;
    }

    /** 假玩家的实体号，客户端自己的，取负数免得撞上服务端的。 */
    private static final int FIRST_MODEL = -7000;

    private static void dressPlayers() {
        var level = Minecraft.getInstance().level;
        ItemStack[] held = {com.trtr.forge.ToolKind.SPEAR.tool().getDefaultInstance(), new ItemStack(com.trtr.TRTRItems.COPPER_SWORD.get()), com.trtr.forge.ToolKind.CROSSBOW.tool().getDefaultInstance(),
                com.trtr.forge.ToolKind.SWORD.tool().getDefaultInstance(), new ItemStack(com.trtr.arms.ArmsModule.COMPOUND_CROSSBOW.get()), new ItemStack(com.trtr.arms.ArmsModule.CHAINSAW.get())};
        int index = 0;
        for (var suit : com.trtr.arms.ArmsModule.SUITS) {
            var model = new net.minecraft.client.player.RemotePlayer(level, new com.mojang.authlib.GameProfile(new java.util.UUID(7, index), "suit" + index));
            model.setId(FIRST_MODEL - index);
            model.moveTo(4.5 + index * 1.6, floorY + 1, 8.5, 0, 0);
            model.setOldPosAndRot();
            for (var piece : suit) model.setItemSlot(piece.get().getEquipmentSlot(), new ItemStack(piece.get()));
            model.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held[index]);
            if (index == 3) model.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(com.trtr.arms.ArmsModule.SHIELD.get()));
            level.addEntity(model);
            index++;
        }
    }

    /** 摆拍的几块田，从西往东。 */
    private static final String[] FIELD_PLOTS = {"healthy", "short of nitrogen (yellow)", "short of phosphorus (purple)",
            "short of potassium (scorched edges)", "too acid (stunted)", "too alkaline (veined)", "salted, with a salt crust",
            "wheat after wheat (sparse, blighted)", "over-fertilised (a fertiliser crust on the soil)", "in a closed glass box (mould)"};

    /** 一排耕地，每块隔一格；土壤账按各样毛病写好，麦子种熟，马上算一遍样子送出去。 */
    private static void layFields(MinecraftServer server) {
        ServerLevel level = server.overworld();
        clearStage(level);
        var holds = com.trtr.process.SoilRules.HOLDS;
        com.trtr.process.SoilRules.Soil good = com.trtr.process.SoilRules.Soil.filled(90, 90, 90, 6.5);
        com.trtr.process.SoilRules.Soil[] soils = {
                good,
                com.trtr.process.SoilRules.Soil.filled(5, 90, 90, 6.5),
                com.trtr.process.SoilRules.Soil.filled(90, 4, 90, 6.5),
                com.trtr.process.SoilRules.Soil.filled(90, 90, 4, 6.5),
                good.withPh(4.6),
                good.withPh(8.7),
                good.withSalt(12 * com.trtr.process.SoilRules.SALT_PER_DS),
                good.sickFor("cereal", 1),
                good.with(new com.trtr.process.Nutrients(holds.n() * 1.6, holds.p() * 1.6, holds.k() * 1.6)),
                good};
        for (int i = 0; i < soils.length; i++) {
            BlockPos farmland = new BlockPos(i * 2, floorY + 1, 4);
            level.setBlock(farmland, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), PLACE_FLAGS);
            level.setBlock(farmland.above(), ((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).getStateForAge(7), PLACE_FLAGS);
            if (i == soils.length - 1) {
                // A box of glass shut tight over the last plot: the leaves breathe it damp.
                for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    level.setBlock(farmland.above().relative(side), Blocks.GLASS.defaultBlockState(), PLACE_FLAGS);
                }
                level.setBlock(farmland.above(2), Blocks.GLASS.defaultBlockState(), PLACE_FLAGS);
            }
            com.trtr.life.Soils.set(level, farmland, soils[i]);
        }
        for (int i = 0; i < soils.length; i++) com.trtr.life.FieldLooks.showNow(level, new BlockPos(i * 2, floorY + 1, 4));
        double[] flesh = {1, 0.2};
        for (int i = 0; i < flesh.length; i++) {
            var cow = net.minecraft.world.entity.EntityType.COW.create(level);
            if (cow == null) throw new IllegalStateException("cow could not be created");
            cow.setNoAi(true);
            cow.setPersistenceRequired();
            cow.moveTo(5.5 + i * 7, floorY + 1, 1.5, 90, 0);
            cow.setYHeadRot(90);
            cow.setYBodyRot(90);
            level.addFreshEntity(cow);
            com.trtr.life.Husbandry.setCondition(cow, flesh[i]);
        }
    }

    /**
     * 土地与生命（docs/020）：栽下的小树一年比一年高、树桩上的萌条一年比一年多、玻璃房里发霉和打蔫的苗、
     * 一排看得出里面是什么的酿缸、翻了塘漂着的鱼。摆设在 {@link LifeScenes}。
     */
    private static void planLife(List<Step> plan) {
        row(plan, "trees and stools", "life_wood.png", "life", new BlockPos(2, floorY + 1, 8), 6.8, 2.2, 16, LifeScenes::wood);
        row(plan, "a glasshouse", "life_glasshouse.png", "life", new BlockPos(5, floorY + 1, 8), 6.0, 2.4, 18, LifeScenes::glasshouse);
        row(plan, "crocks", "life_crocks.png", "life", new BlockPos(1, floorY + 1, 8), 8.6, 4.0, 26, LifeScenes::crocks);
        row(plan, "a pond turned over", "life_pond.png", "life", new BlockPos(8, floorY + 1, 8), 4.6, 2.4, 18, LifeScenes::pond);
        plan.add(onServer("clear the life stage", server -> {
            clearStage(server.overworld());
            camera(server, 8, floorY + 6, 12, 180, 40);
        }));
    }

    /** 搭一排东西，给每样写上名字，拍一张。builder 返回从西到东每样叫什么。 */
    private static void row(List<Step> plan, String what, String file, String module, BlockPos west, double back, double up, float pitch,
            java.util.function.BiFunction<ServerLevel, BlockPos, List<String>> builder) {
        List<String> names = new ArrayList<>();
        plan.add(onServer(what, server -> {
            ServerLevel level = server.overworld();
            clearStage(level);
            names.clear();
            names.addAll(builder.apply(level, west));
            camera(server, west.getX() + names.size() - 0.5, west.getY() + up, west.getZ() + back, 180, pitch);
        }));
        plan.add(act("name " + what, () -> {
            List<Label> labels = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                labels.add(new Label(new Vec3(west.getX() + 2 * i + 0.5, west.getY() - 0.05, west.getZ() + 1.4), List.of(names.get(i).split(", "))));
            }
            HOLD.show(what, labels);
        }));
        plan.add(waitTicks(10));
        plan.addAll(shot(file, "scene", module, array("west to east: " + String.join("; ", names))));
        plan.add(act("unname " + what, () -> HOLD.show("", List.of())));
    }

    private static void spawnSettlers(MinecraftServer server) {
        ServerLevel level = server.overworld();
        server.tickRateManager().setFrozen(false);
        int[] tints = {0xB5533C, 0x4F7CAC, 0xD9C98A};
        for (int index = 0; index < tints.length; index++) {
            SettlerEntity settler = SettlerModule.SETTLER.get().create(level);
            if (settler == null) throw new IllegalStateException("settler entity could not be created");
            settler.setTint(tints[index]);
            settler.setNoAi(true);
            settler.setPersistenceRequired();
            settler.moveTo(7.0 + index * 1.5, floorY + 1, 8.5, 0, 0);
            settler.setYHeadRot(0);
            settler.setYBodyRot(0);
            level.addFreshEntity(settler);
        }
    }

    // ---- 转着的轴（docs/018）：run_client_check.ps1 -Turning 只拍这一组；平常的全套里也有。

    private static final boolean TURNING = "turning".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));
    /** 一前一后的齿比，和连拍之间隔的刻数。 */
    private static final int TURNING_RATIO = 5, TICKS_APART = 3;
    private static BlockPos slowWheel, fastPulley, farPulley;
    private static volatile double beltKelvin;
    /** 上一张照片里慢的、快的各转到哪儿了，rad。 */
    private static final double[] lastTurn = new double[2];

    private static com.trtr.power.MechanicalBlockEntity drawn(BlockPos pos) {
        return Minecraft.getInstance().level.getBlockEntity(pos) instanceof com.trtr.power.MechanicalBlockEntity part ? part : null;
    }

    /** 画出来的转速和这一刻的角度，写在它旁边。 */
    private static Label reading(String name, BlockPos pos) {
        var part = drawn(pos);
        return new Label(new Vec3(pos.getX() + 0.5, pos.getY() - 0.25, pos.getZ() + 1), part == null ? List.of(name, "gone") : List.of(name,
                String.format(java.util.Locale.ROOT, "%.1f r/min", com.trtr.process.Shafting.toRpm(part.shownSpeed())),
                String.format(java.util.Locale.ROOT, "at %.0f deg", Math.toDegrees(net.minecraft.util.Mth.positiveModulo(part.shownTurn(1), 2 * Math.PI)))));
    }

    /**
     * 一只上击水轮带着木轴、刻了凸块的凸轮轴和锻锤，五倍的齿轮箱把它加快，铁轴、皮带轮、皮带，那头一台车床。水轮和两只皮带轮都正对镜头。
     * 世界先冻住，每张之间正好走三刻，所以三张照片里转了多少、快慢差不差五倍，量得出来。再来一张：二十千瓦的汽油机带着一台
     * 塞满料的破碎机，带不动，皮带在轮子上打滑冒烟。
     */
    // ---- 检修（docs/018）：run_client_check.ps1 -Care 只拍这一组；平常的全套里也有。黄牌在货场那一组里。

    private static final boolean CARE = "care".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));

    private static void planCare(List<Step> plan) {
        BlockPos[] at = new BlockPos[1];
        plan.add(onServer("a workshop where all is sound", server -> {
            server.tickRateManager().setFrozen(false);
            clearStage(server.overworld());
            at[0] = new BlockPos(6, floorY + 1, 6);
            CareScenes.workshop(server.overworld(), at[0]);
            camera(server, at[0].getX() + 0.5, at[0].getY() + 1.9, at[0].getZ() + 4.2, 180, 8);
        }));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
        plan.add(waitTicks(40));
        plan.addAll(shot("repair_board_sound.png", "scene", "upkeep", array("the slate in green: all sound")));
        plan.add(onServer("the lathe knocks, and the store is empty", server -> {
            String wrong = CareScenes.knocks(server.overworld());
            if (wrong != null) problem("scene", "the repair board", wrong);
        }));
        plan.add(waitTicks(30));
        plan.addAll(shot("repair_board_wanting.png", "scene", "upkeep", array("the slate in red: a bush is wanted and not in store")));
        plan.add(onServer("spares for the fitter", server -> {
            CareScenes.spares(server.overworld());
            camera(server, at[0].getX() - 0.4, at[0].getY() + 1.9, at[0].getZ() + 3.6, 165, 12);
        }));
        plan.add(waitTicks(200)); // he walks over, and a new hand takes forty seconds over it
        plan.addAll(shot("fitter_at_work.png", "scene", "upkeep", array("the fitter changing the bush of a lathe")));
        plan.add(waitTicks(700));
        plan.add(onServer("is it mended", server -> {
            String wrong = CareScenes.mended(server.overworld());
            if (wrong != null) problem("scene", "the fitter", wrong);
            CareScenes.disband(server.overworld());
            clearStage(server.overworld());
            wrong = CareScenes.oilers(server.overworld(), at[0]);
            if (wrong != null) problem("scene", "the oilers", wrong);
            camera(server, at[0].getX() + 3.5, at[0].getY() + 1.8, at[0].getZ() + 4.6, 180, 12);
        }));
        plan.add(waitTicks(30));
        plan.addAll(shot("drip_oilers.png", "scene", "power", array("drip oilers: empty, nearly empty, half full, nearly full")));
        plan.add(onServer("flanges", server -> {
            clearStage(server.overworld());
            String wrong = CareScenes.flanges(server.overworld(), at[0], server.getPlayerList().getPlayers().getFirst());
            if (wrong != null) problem("scene", "the flanges", wrong);
            camera(server, at[0].getX() + 4, at[0].getY() + 2.2, at[0].getZ() + 5.6, 180, 12);
        }));
        plan.add(waitTicks(30));
        plan.addAll(shot("shaft_flanges.png", "scene", "power", array("flanges, below: bolted, nails for shear pins, the nails gone; above: collars of leather, of rubber")));
        plan.add(onServer("clear it all away", server -> clearStage(server.overworld())));
    }

    private static void planTurning(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        plan.add(onServer("a wheel, gears, a belt and two machines", server -> {
            ServerLevel level = server.overworld();
            server.tickRateManager().setFrozen(false);
            clearStage(level);
            slowWheel = new BlockPos(3, floorY + 3, 8);
            fastPulley = slowWheel.east(2);
            farPulley = slowWheel.east(6);
            ShaftScenes.turning(level, slowWheel, TURNING_RATIO);
            camera(server, slowWheel.getX() + 3.2, slowWheel.getY() + 3.6, slowWheel.getZ() + 6.2, 180, 27);
        }));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
        plan.add(waitTicks(100)); // until every part has told the client how fast it goes
        plan.add(onServer("stop the clock", server -> server.tickRateManager().setFrozen(true)));
        plan.add(waitTicks(10));
        for (int number = 1; number <= 3; number++) {
            int shot = number;
            if (shot > 1) {
                plan.add(onServer(TICKS_APART + " ticks on", server -> server.tickRateManager().stepGameIfPaused(TICKS_APART)));
                plan.add(waitTicks(TICKS_APART + 12));
            }
            plan.add(act("read the shafts, " + shot, () -> {
                HOLD.show("shafts turning, " + shot + "/3, " + TICKS_APART + " ticks apart (tick " + minecraft.level.getGameTime() + ")",
                        List.of(reading("water wheel", slowWheel), reading("pulley behind the 5:1 gearbox", fastPulley), reading("pulley across the belt", farPulley)));
                compareTurning(shot);
            }));
            plan.addAll(shot("shafts_turning_" + shot + ".png", "scene", "power", array("wheel, camshaft, gearbox 5:1, belt and lathe, " + (shot - 1) * TICKS_APART + " ticks after the first")));
        }

        plan.add(onServer("a belt that slips", server -> {
            ServerLevel level = server.overworld();
            server.tickRateManager().setFrozen(false);
            ShaftScenes.dry(level, slowWheel);
            clearStage(level);
            fastPulley = new BlockPos(5, floorY + 2, 8);
            farPulley = fastPulley.east(4);
            String wrong = ShaftScenes.slipping(level, fastPulley, server.getPlayerList().getPlayers().getFirst());
            if (wrong != null) problem("scene", "the slipping belt", wrong);
            beltKelvin = ((com.trtr.power.PulleyBlockEntity) level.getBlockEntity(fastPulley)).beltKelvin();
            camera(server, fastPulley.getX() + 2.5, fastPulley.getY() + 2.4, fastPulley.getZ() + 5.0, 180, 22);
        }));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
        plan.add(waitTicks(110)); // the smoke of a few seconds, and the line above the hotbar gone
        plan.add(act("read the belt", () -> HOLD.show(String.format(java.util.Locale.ROOT, "a belt slipping, %.0f K on the pulley", beltKelvin),
                List.of(reading("engine's pulley", fastPulley), reading("crusher's pulley, held fast", farPulley)))));
        plan.addAll(shot("belt_slipping.png", "scene", "power", array("petrol engine, belt slipping and smoking, a jaw crusher it cannot start")));
        plan.add(onServer("clear the shafts away", server -> clearStage(server.overworld())));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
    }

    /** 上一场的烟和火星扫干净。 */
    private static Step sweep() {
        return act("sweep the smoke away", () -> Minecraft.getInstance().particleEngine.setLevel(Minecraft.getInstance().level));
    }

    /** TRTR_CLIENT_CHECK_MODE=steel：只拍钢和釉这一组。 */
    private static final boolean STEEL = "steel".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));

    /** 钢和釉（docs/012 釉、docs/014 钢锭与连铸）：连铸机拉着、漏了，落锤，罐子，砂轮的火花，最后是试片、锭头、锻模的物品表和提示框。 */
    /** Only the water works (docs/058): run_client_check.ps1 -Water. */
    private static final boolean WATER = "water".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));

    private static void planWater(List<Step> plan) {
        List<String> names = new ArrayList<>();
        BlockPos row = new BlockPos(0, floorY + 1, 8);
        plan.add(onServer("water treatment", server -> {
            server.tickRateManager().setFrozen(true);
            clearStage(server.overworld());
            names.addAll(com.trtr.water.WaterScenes.treatment(server.overworld(), row));
            camera(server, row.getX() + 8.5, row.getY() + 6.2, row.getZ() + 9.5, 180, 32);
        }));
        plan.add(act("name them", () -> {
            List<Label> labels = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) labels.add(new Label(new Vec3(row.getX() + 2 * i + 0.5, row.getY() - 0.02, row.getZ() + 1.45), List.of(names.get(i).split(", "))));
            HOLD.show("water treatment in the line of a pipe", labels);
        }));
        plan.add(waitTicks(8));
        plan.addAll(shot("water_treatment.png", "scene", "water", array("west to east along one pipe: tailings pond, liming basin, sand filter clean, muddy, choked; softener; trickling filter bare, thin, slimy")));

        List<String> pieces = new ArrayList<>();
        plan.add(onServer("gates and silt", server -> {
            clearStage(server.overworld());
            pieces.addAll(com.trtr.water.WaterScenes.pieces(server.overworld(), row.east(4)));
            camera(server, row.getX() + 8.5, row.getY() + 2.6, row.getZ() + 5.2, 180, 20);
        }));
        plan.add(act("name the pieces", () -> {
            List<Label> labels = new ArrayList<>();
            for (int i = 0; i < pieces.size(); i++) labels.add(new Label(new Vec3(row.getX() + 4 + 2 * i + 0.5, row.getY() - 0.02, row.getZ() + 1.45), List.of(pieces.get(i).split(", "))));
            HOLD.show("gates and silt", labels);
        }));
        plan.add(waitTicks(8));
        plan.addAll(shot("water_gates.png", "scene", "water", array("west to east: tide gate shut, tide gate with its board swung in, river silt, lock gate, weir")));

        plan.add(onServer("a lock", server -> {
            clearStage(server.overworld());
            com.trtr.water.WaterScenes.lock(server.overworld(), new BlockPos(1, floorY + 1, 6));
            camera(server, 8.5, floorY + 7.5, 16.5, 180, 34);
        }));
        plan.add(act("name the lock", () -> HOLD.show("a lock: lower gate open (west), barge in the chamber, upper gate shut with its paddles drawn", List.of())));
        plan.add(waitTicks(10));
        plan.addAll(shot("water_lock.png", "scene", "water", array("lock: open gate folded to the walls (west), barge afloat in the chamber, shut gate with paddles drawn holding two more blocks of water (east)")));

        plan.add(onServer("pumped storage", server -> {
            clearStage(server.overworld());
            com.trtr.water.WaterScenes.pumpedStorage(server.overworld(), new BlockPos(7, floorY + 1, 7));
            camera(server, 9.5, floorY + 5.4, 15.0, 172, 14);
        }));
        plan.add(act("name the turbine", () -> HOLD.show("a turbine running backwards: lever on, filling the glass pond from the trough", List.of())));
        plan.add(waitTicks(10));
        plan.addAll(shot("water_pumped_storage.png", "scene", "water", array("water turbine with a lever on, glass penstock and pond above, trough of water beside it")));

        plan.add(onServer("where a wall wants blocks", server -> {
            server.tickRateManager().setFrozen(false);
            clearStage(server.overworld());
            com.trtr.water.WaterScenes.weir(server.overworld(), new BlockPos(2, floorY + 1, 4), server.getPlayerList().getPlayers().getFirst());
            camera(server, 15.5, floorY + 7.0, 8.5, 90, 34);
        }));
        plan.add(act("name the weir", () -> HOLD.show("a weir set up before its wall: blue marks where the wall wants blocks", List.of())));
        plan.add(waitTicks(44));
        plan.addAll(shot("water_weir_marks.png", "scene", "water", array("a weir on a post in a river, asked where its wall wants blocks: a line of blue dust from bank to bank")));
        plan.add(onServer("the river over its banks", server -> {
            com.trtr.water.WaterScenes.noRiver(server.overworld());
            clearStage(server.overworld());
            com.trtr.water.WaterScenes.flood(server.overworld(), new BlockPos(-1, floorY + 1, 0));
            camera(server, 8.5, floorY + 11.5, 19.0, 180, 46);
        }));
        plan.add(act("name the flood", () -> HOLD.show("a river over its banks: the west field under water, the east one dry behind its dyke", List.of())));
        plan.add(waitTicks(200));
        plan.addAll(shot("water_flood.png", "scene", "water", array("river in the middle, a block of flood water over the west field, wheat still standing in the east field behind a brick dyke")));
        plan.add(onServer("the river goes back", server -> {
            com.trtr.water.WaterScenes.noRiver(server.overworld());
            clearStage(server.overworld());
            server.tickRateManager().setFrozen(true);
            camera(server, 8, floorY + 6, 12, 180, 40);
        }));
    }

    private static void planSteel(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        for (String stage : new String[] {"drawing", "broken_out"}) {
            boolean hurried = stage.equals("broken_out");
            plan.add(onServer("a strand caster, " + stage, server -> {
                ServerLevel level = server.overworld();
                server.tickRateManager().setFrozen(false);
                clearStage(level);
                BlockPos foot = new BlockPos(8, floorY + 1, 8);
                if (hurried) for (int side = -1; side <= 1; side += 2) level.setBlock(foot.offset(side, 0, 1), Blocks.OAK_PLANKS.defaultBlockState(), PLACE_FLAGS);
                SteelScenes.strand(level, foot, hurried);
                camera(server, foot.getX() + 3.4, foot.getY() + 4.4, foot.getZ() + 6.4, 153, 18);
            }));
            plan.add(act("name it", () -> HOLD.show("strand caster, " + stage.replace('_', ' '), List.of())));
            plan.add(waitTicks(hurried ? 12 : 6)); // the shower of sparks is over in a second
            plan.addAll(shot("steel_strand_" + stage + ".png", "scene", "steel", array("strand caster, three lengths of rolls, " + stage.replace('_', ' '))));
        }
        plan.add(onServer("drop hammers", server -> {
            ServerLevel level = server.overworld();
            clearStage(level);
            BlockPos at = new BlockPos(7, floorY + 1, 8);
            SteelScenes.hammers(level, at);
            camera(server, at.getX() + 1.5, at.getY() + 2.2, at.getZ() + 4.2, 180, 22);
        }));
        plan.add(act("name them", () -> HOLD.show("board drop hammers: at work, and waiting with a die in", List.of())));
        plan.add(sweep());
        plan.add(waitTicks(30));
        for (int blow = 0; blow < 3; blow++) { // a second from one blow to the next, as the machine does it
            if (blow > 0) plan.add(waitTicks(20));
            plan.add(onServer("one blow", server -> SteelScenes.blow(server.overworld(), new BlockPos(7, floorY + 1, 8))));
        }
        plan.add(waitTicks(4));
        plan.addAll(shot("steel_drop_hammers.png", "scene", "steel", array("drop hammer at work (west), idle with its die in (east)")));

        List<String> names = new ArrayList<>();
        BlockPos row = new BlockPos(4, floorY + 1, 8);
        plan.add(onServer("jars and tanks", server -> {
            ServerLevel level = server.overworld();
            clearStage(level);
            names.addAll(SteelScenes.jars(level, row));
            camera(server, row.getX() + 4.5, row.getY() + 3.2, row.getZ() + 5.6, 180, 26);
        }));
        plan.add(act("name the jars", () -> {
            List<Label> labels = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) labels.add(new Label(new Vec3(row.getX() + 2 * i + 0.5, row.getY() - 0.02, row.getZ() + 1.45), List.of(names.get(i).split(", "))));
            HOLD.show("glaze and enamel", labels);
        }));
        plan.add(sweep());
        plan.add(waitTicks(40)); // the floor under them is drawn again after the clearing
        plan.addAll(shot("steel_glaze_and_enamel.png", "scene", "steel", array("west to east: " + "glazed jar sound, crazed, flaked; enamelled tank sound, chipped")));

        BlockPos wheel = new BlockPos(4, floorY + 2, 8);
        plan.add(onServer("three grindstones", server -> {
            clearStage(server.overworld());
            SteelScenes.wheels(server.overworld(), wheel);
        }));
        plan.add(sweep());
        plan.add(waitTicks(30));
        String[] metals = {"soft_iron", "tool_steel", "cast_iron"}, told = {"soft iron: long straw-yellow lines that do not fork", "tool steel: white lines full of stars", "cast iron: short and dull red"};
        for (int shown = 0; shown <= metals.length; shown++) {
            int which = shown; // the last picture is of all three together, from as far off as tells them apart
            boolean all = which == metals.length;
            double x = all ? wheel.getX() + SteelScenes.WHEELS_APART + 1 : wheel.getX() + SteelScenes.WHEELS_APART * which + 1.1;
            plan.add(onServer("stand at the wheel", server -> camera(server, x, wheel.getY() + 1.3, wheel.getZ() + (all ? 6.2 : 3.4), 180, all ? 12 : 16)));
            plan.add(act("name the sparks", () -> HOLD.show(all ? "soft iron, tool steel, cast iron" : told[which], List.of())));
            plan.add(waitTicks(12));
            plan.add(onServer("strike sparks", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                for (int i = 0; i < metals.length; i++) {
                    if (all || i == which) com.trtr.steel.Scrap.spark(server.overworld(), wheel.east(SteelScenes.WHEELS_APART * i), player, SteelScenes.samples().get(i));
                }
            }));
            plan.add(waitTicks(14)); // the shower lasts a second and a half
            plan.addAll(shot("steel_sparks_" + (all ? "all" : metals[which]) + ".png", "scene", "steel", array(all ? "three wheels side by side: soft iron, tool steel, cast iron" : told[which])));
            plan.add(waitTicks(40));
        }
        plan.add(onServer("clear the steel away", server -> {
            clearStage(server.overworld());
            server.tickRateManager().setFrozen(true);
        }));
        plan.add(act("open the pieces", () -> {
            List<Cell> cells = new ArrayList<>();
            SteelScenes.pieces().forEach(piece -> cells.add(new Cell(piece.getKey(), piece.getValue())));
            minecraft.setScreen(new ItemSheetScreen("glazes on tiles and pots, ingot heads, dies, threads, scrap", cells));
        }));
        plan.addAll(shot("steel_items.png", "items", "steel", array("glazed tiles: ash, lead, salt on sand, grog and flint; bare tiles; crocks and jars; bar and ingot head; dies; hot tops; taps, adapter; tinplate, red-short plate")));
        plan.add(act("open the tooltips", () -> minecraft.setScreen(new TooltipSheetScreen("steel tooltips", SteelScenes.told()))));
        plan.addAll(shot("steel_tooltips.png", "screen", "tooltips", array("ingot head, forging die, pipe adapter, red-short plate")));
        plan.add(act("back to the world", () -> {
            minecraft.setScreen(HOLD);
            HOLD.show("", List.of());
        }));
    }

    private static final boolean HEAT = "heat".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));
    private static final boolean SCREENS = "screens".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));

    /** 一幅摆拍：搭好，站好，等 ticks 刻，拍。 */
    private static void scene(List<Step> plan, String file, String title, int ticks, java.util.function.Consumer<ServerLevel> build, double x, double up, double z, float yaw, float pitch, String caption) {
        plan.add(onServer(title, server -> {
            clearStage(server.overworld());
            server.tickRateManager().setFrozen(false);
            build.accept(server.overworld());
            camera(server, x, floorY + up, z, yaw, pitch);
        }));
        plan.add(act("name it", () -> HOLD.show(title, List.of())));
        plan.add(waitTicks(ticks));
        plan.addAll(shot(file, "scene", "heat", array(caption)));
    }

    /** 汽和热（docs/059）：积水撞响的汽管，暖气片，蓄汽器和减压阀、换热器，陶窑三座，电阻炉四台，冷却塔。 */
    private static void planHeat(List<Step> plan) {
        scene(plan, "heat_main_hammering.png", "exhaust main with water in the dip", 90, level -> HeatScenes.hammering(level, new BlockPos(4, floorY + 2, 8)), 7.5, 4.2, 13.5, 180, 24,
                "west to east: copper boiler, bare exhaust pipe with a sag in it, two radiators; the sag is flooded, so now and then a spit of water and a wisp of steam leave the joints");
        scene(plan, "heat_radiators.png", "radiators and a drying rack", 60, level -> HeatScenes.warmRoom(level, new BlockPos(4, floorY + 2, 7)), 8.5, 3.8, 12.2, 180, 18,
                "copper boiler, stop valve, lagged exhaust pipe, three radiators with a drying rack over the middle one, a steam trap at the far end over an iron tank");
        scene(plan, "heat_accumulator.png", "accumulator, reducing valve, calorifier", 40, level -> HeatScenes.store(level, new BlockPos(4, floorY + 1, 7)), 8.5, 3.4, 12.4, 180, 20,
                "steel boiler, thin live pipe bare and then lagged, the accumulator in front of it, a reducing valve, wide exhaust pipe, a calorifier with a water pipe through it");
        scene(plan, "heat_kilns.png", "three kilns", 120, level -> HeatScenes.kilns(level, new BlockPos(5, floorY + 1, 8)), 8.5, 3.6, 13.0, 180, 18,
                "west to east: kiln under a recuperator and a damper; kiln whose walls have slumped and cracked; kiln lagged on three sides with insulating bricks");
        scene(plan, "heat_rod_furnaces.png", "resistance furnaces with 0, 4, 16 and 8 graphite rods", 6, level -> HeatScenes.rods(level, new BlockPos(5, floorY + 1, 8)), 8.5, 3.0, 12.4, 180, 18,
                "west to east: no rods; four; sixteen, at work; eight, lagged with insulating bricks. The rods show as a row of copper-capped ends under the door");
        com.trtr.heat.CoolingTower[] tower = new com.trtr.heat.CoolingTower[1];
        scene(plan, "heat_cooling_tower_idle.png", "cooling tower, idle", 10, level -> tower[0] = HeatScenes.tower(level, new BlockPos(7, floorY + 1, 7)), 8.0, 4.6, 15.5, 180, 12, "a tower two square and three high over a pool, with nothing to do");
        for (int second = 0; second < 4; second++) {
            plan.add(onServer("heat to the tower", server -> HeatScenes.heat(tower[0])));
            plan.add(waitTicks(20));
        }
        plan.add(act("name the working tower", () -> HOLD.show("cooling tower, working", List.of())));
        plan.addAll(shot("heat_cooling_tower.png", "scene", "heat", array("the same with half a megawatt to get rid of: wet slats, a plume off the top")));
        plan.add(onServer("clear the heat away", server -> {
            clearStage(server.overworld());
            server.tickRateManager().setFrozen(true);
        }));
        plan.add(act("name nothing", () -> HOLD.show("", List.of())));
    }

    /** 客户端画的和它自己说的对不对得上：快的是慢的五倍，两张之间转过的角度正是这几刻该转的。 */
    private static void compareTurning(int shot) {
        BlockPos[] parts = {slowWheel, fastPulley};
        double[] speed = new double[2];
        for (int i = 0; i < 2; i++) {
            var part = drawn(parts[i]);
            if (part == null || part.shownSpeed() <= 0) {
                problem("shafts", parts[i].toShortString(), "is not turning for the client");
                return;
            }
            speed[i] = part.shownSpeed();
            double turn = part.shownTurn(1), due = lastTurn[i] + speed[i] * TICKS_APART / 20;
            if (shot > 1 && Math.abs(Math.IEEEremainder(turn - due, 2 * Math.PI)) > 0.05) {
                problem("shafts", parts[i].toShortString(), "turned " + Math.toDegrees(turn - lastTurn[i]) + " degrees in " + TICKS_APART + " ticks at " + speed[i] + " rad/s");
            }
            lastTurn[i] = turn;
        }
        note("shafts", "shot " + shot, String.format(java.util.Locale.ROOT, "wheel %.3f rad/s at %.1f deg, pulley %.3f rad/s at %.1f deg, ratio %.3f", speed[0],
                Math.toDegrees(lastTurn[0]), speed[1], Math.toDegrees(lastTurn[1]), speed[1] / speed[0]));
        if (Math.abs(speed[1] / speed[0] / TURNING_RATIO - 1) > 0.02) problem("shafts", "the gearbox", "drawn " + speed[1] / speed[0] + " times as fast, not " + TURNING_RATIO);
    }

    // ---- 货场、单线、撞车、检修牌（docs/018）：run_client_check.ps1 -Yards 只拍这一组；平常的全套里也有。

    private static final boolean YARDS = "yards".equals(System.getenv("TRTR_CLIENT_CHECK_MODE"));

    private static ServerLevel server() {
        return Minecraft.getInstance().getSingleplayerServer().overworld();
    }

    /** 问服务端的事，到服务端线程上去问：从客户端线程翻它正在改的表，碰巧就会撞上。 */
    private static boolean asked(java.util.function.BooleanSupplier question) {
        return server().getServer().submit(question::getAsBoolean).join();
    }

    /** 世界走着拍：吊臂、列车都要时间才到位。 */
    private static void planYards(List<Step> plan) {
        BlockPos[] at = new BlockPos[1];
        plan.add(onServer("a yard that is blocked", server -> {
            server.tickRateManager().setFrozen(false);
            clearStage(server.overworld());
            at[0] = new BlockPos(6, floorY + 1, 6);
            YardScenes.yard(server.overworld(), at[0], 9, true, false);
            camera(server, at[0].getX() + 2, at[0].getY() + 2.1, at[0].getZ() + 4.6, 180, 16);
        }));
        plan.add(act("no labels", () -> HOLD.show("the wagon cannot be unloaded, the stands are full; what is on them waits for a wagon", List.of())));
        plan.add(waitTicks(50));
        plan.addAll(shot("yard_boards.png", "scene", "yard", array("two yard boards with their writing: red, blocked; yellow, goods waiting")));

        // ---- the derrick: one lift out of the wagon, then one on to the cart; the boom half way round, and there
        plan.add(onServer("a yard with a derrick", server -> {
            clearStage(server.overworld());
            YardScenes.yard(server.overworld(), at[0], 8, false, true);
            camera(server, at[0].getX() + 1, at[0].getY() + 4.2, at[0].getZ() + 7.5, 180, 24);
        }));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
        plan.add(waitTicks(20));
        for (int lift = 1; lift <= 2; lift++) {
            int number = lift;
            plan.add(onServer("lift " + lift, server -> {
                String wrong = YardScenes.lift(server.overworld());
                if (wrong != null) problem("scene", "the derrick, lift " + number, wrong);
            }));
            plan.add(waitTicks(14));
            plan.addAll(shot("derrick_" + lift + "_swinging.png", "scene", "yard", array("the boom on its way, lift " + lift)));
            plan.add(waitTicks(70));
            plan.addAll(shot("derrick_" + lift + "_there.png", "scene", "yard", array(lift == 1 ? "the boom over the wagon" : "the boom over the ox cart")));
        }

        plan.add(onServer("a stevedore", server -> {
            clearStage(server.overworld());
            YardScenes.yard(server.overworld(), at[0], 27, false, false);
            YardScenes.stevedore(server.overworld());
            camera(server, at[0].getX() + 1.5, at[0].getY() + 2.6, at[0].getZ() + 4.2, 165, 22);
        }));
        plan.add(waitTicks(120));
        plan.addAll(shot("stevedore.png", "scene", "yard", array("a stevedore at the wagon, the board says it is being worked")));
        plan.add(onServer("send him away", server -> YardScenes.disband(server.overworld())));

        plan.add(onServer("a repair board", server -> {
            clearStage(server.overworld());
            YardScenes.repairs(server.overworld(), at[0].above());
            camera(server, at[0].getX() + 0.5, at[0].getY() + 1.6, at[0].getZ() + 2.6, 180, 3);
        }));
        plan.add(waitTicks(40));
        plan.addAll(shot("repair_board.png", "scene", "upkeep", array("the slate: a saw that knocks, a shaft that squeals for oil")));

        // ---- the single line: held at the arm, and through
        BlockPos[] line = new BlockPos[1];
        plan.add(onServer("a train held at the arm", server -> {
            clearStage(server.overworld());
            line[0] = new BlockPos(-4, floorY + 1, 6);
            YardScenes.singleLine(server.overworld(), line[0]);
            camera(server, line[0].getX() + 8.5, line[0].getY() + 2.6, line[0].getZ() + 6.5, 180, 16);
        }));
        plan.add(waitTicks(120));
        plan.add(act("what the post says", () -> note("rail", "the west post", YardScenes.said(server(), line[0].offset(8, 0, 1)).stream().map(Component::getString).toList().toString())));
        plan.addAll(shot("token_post_held.png", "scene", "haulage", array("the arm level, a train waiting before it, a wagon left on the line beyond")));
        plan.add(onServer("the line is cleared", server -> YardScenes.clearLine(server.overworld())));
        plan.add(await("the train to pass the post", () -> asked(() -> YardScenes.along(server(), line[0]) > 9.5), 20 * 40));
        plan.addAll(shot("token_post_passing.png", "scene", "haulage", array("the train passing the post, the staff gone from its hook")));

        plan.add(onServer("a train about to run into standing wagons", server -> {
            clearStage(server.overworld());
            YardScenes.collision(server.overworld(), line[0]);
            camera(server, line[0].getX() + 20.5, line[0].getY() + 3.6, line[0].getZ() + 7.5, 180, 22);
        }));
        plan.add(await("the collision", () -> asked(() -> YardScenes.along(server(), line[0]) > 12 && YardScenes.stopped(server())), 20 * 60));
        plan.add(waitTicks(8));
        plan.addAll(shot("derailed.png", "scene", "haulage", array("wagons thrown off the rails on either side, the engine stopped dead")));
        plan.add(onServer("clear the yard away", server -> clearStage(server.overworld())));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
    }

    /** 镇上的日子（docs/021）：告示牌上红的黄的，提着空桶的人，着火了提水来泼，照着工程牌补墙。 */
    private static void planTown(List<Step> plan) {
        BlockPos at = new BlockPos(6, floorY + 1, 6);
        plan.add(onServer("a town whose well is dry", server -> {
            server.tickRateManager().setFrozen(false);
            clearStage(server.overworld());
            server.overworld().setDayTime(1500);
            TownScenes.dry(server.overworld(), at);
            camera(server, at.getX() + 1.5, at.getY() + 2.4, at.getZ() + 4.6, 180, 14);
        }));
        plan.add(act("no labels", () -> HOLD.show("", List.of())));
        plan.add(await("somebody to stand there with an empty pail", () -> asked(() -> TownScenes.holding(server(), Items.BUCKET)), 20 * 40));
        plan.add(waitTicks(110));
        plan.add(onServer("what the board says", server -> note("town", "the town board", TownScenes.said(server.overworld(), at))));
        plan.addAll(shot("town_board.png", "scene", "town", array("the town board, water in red; a settler at the dry well with an empty pail, one lying ill, pale")));

        plan.add(onServer("the well fills and a wall burns", server -> TownScenes.fire(server.overworld())));
        plan.add(await("somebody to come with a full pail", () -> asked(() -> TownScenes.holding(server(), Items.WATER_BUCKET)), 20 * 60));
        plan.addAll(shot("town_fire.png", "scene", "town", array("fire on a wooden wall, settlers running with pails")));
        plan.add(await("the fire to be out", () -> asked(() -> TownScenes.out(server())), 20 * 120));
        plan.addAll(shot("town_fire_out.png", "scene", "town", array("the fire is out, the wall still stands")));
        plan.add(onServer("the town goes", server -> TownScenes.disband(server.overworld())));

        plan.add(onServer("works in two stages", server -> {
            clearStage(server.overworld());
            TownScenes.works(server.overworld(), at);
            camera(server, at.getX() + 1, at.getY() + 2.6, at.getZ() + 5.5, 180, 14);
        }));
        plan.add(await("the builder to be half way", () -> asked(() -> TownScenes.built(server(), at) > 9), 20 * 120));
        plan.add(onServer("what the works board says", server -> note("town", "the works board", TownScenes.said(server.overworld(), at))));
        plan.addAll(shot("works_board.png", "scene", "town", array("the works board with its writing, the finished hut to the left, the second going up to the right, the builder with a block in his hand")));
        plan.add(onServer("clear the town away", server -> {
            TownScenes.disband(server.overworld());
            clearStage(server.overworld());
        }));
    }

    // ---- 模组的界面

    private static void planScreens(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();

        // 打制界面：先截初始状态，再敲掉三格。
        plan.add(onServer("open the knapping menu", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.CREATIVE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.FLINT.get(), 8));
            KnappingMenu.open(player, InteractionHand.MAIN_HAND);
        }));
        plan.add(await("knapping screen", () -> minecraft.screen instanceof KnappingScreen, 20 * 20));
        plan.addAll(shot("screen_knapping_1.png", "screen", "core", array("KnappingScreen, untouched flint")));
        plan.add(act("knock three corners off", () -> {
            int cell = com.trtr.scene.KnapScene.CELL, x = com.trtr.scene.KnapScene.STONE_X + cell / 2, y = com.trtr.scene.KnapScene.STONE_Y + cell / 2;
            for (int[] corner : new int[][] {{0, 0}, {4, 0}, {0, 4}}) dragInScene(x + corner[0] * cell, y + corner[1] * cell, x + corner[0] * cell, y + corner[1] * cell);
        }));
        plan.add(await("the server took them off", () -> minecraft.screen instanceof KnappingScreen screen && Integer.bitCount(screen.getMenu().mask()) == 22, 20 * 20));
        plan.add(waitTicks(5));
        plan.addAll(shot("screen_knapping_2.png", "screen", "core", array("KnappingScreen, three corners knocked off, pointing at the last")));
        plan.add(act("close the knapping screen", () -> {
            if (minecraft.player != null) minecraft.player.closeContainer();
        }));
        plan.add(waitTicks(5));

        planMold(plan);
        planCrucible(plan);

        // 笔记本：先空的，再记上几样东西，每章一张。
        plan.add(onServer("open the empty notebook", server -> Notebook.open(server.getPlayerList().getPlayers().getFirst())));
        plan.add(await("notebook screen", () -> minecraft.screen instanceof NotebookScreen, 20 * 20));
        plan.addAll(shot("screen_notebook_1.png", "screen", "knowledge", array("NotebookScreen, nothing recorded")));
        plan.add(act("close the notebook", () -> minecraft.setScreen(HOLD)));
        plan.add(onServer("fill and open the notebook", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            int count = 0;
            List<String> seen = new ArrayList<>();
            // one of each reaction arrow first: catalysed and heated, precipitate, gas
            List<com.trtr.chem.Reaction> reactions = new ArrayList<>();
            for (String id : List.of("contact_oxidation", "causticizing_soda", "ammonia_recovery")) {
                if (Notebook.reaction(id) != null) reactions.add(Notebook.reaction(id));
            }
            reactions.addAll(Notebook.catalog().values());
            for (var reaction : reactions) {
                if (count++ >= 10) break;
                Notebook.causedReaction(player, reaction);
                reaction.products().keySet().forEach(substance -> seen.add(substance.id()));
                reaction.reactants().keySet().forEach(substance -> seen.add(substance.id()));
            }
            seen.forEach(id -> Notebook.learnFormula(player, id));
            Map<String, Double> charge = new LinkedHashMap<>();
            for (int index = 0; index < Math.min(3, seen.size()); index++) charge.put(seen.get(index), 3.0 - index);
            Notebook.logCharge(player, new NotebookData.Charge("crucible_furnace", charge, "orange_yellow", 240, "bright", 99.1));
            Notebook.of(player).logSheet(com.trtr.settler.ChargeSheets.notes(new com.trtr.settler.ChargeSheet(List.of(
                    sheetStep(0, "FUEL", "minecraft:charcoal", 8), sheetStep(4, "CHARGE", "trtr:ore_concentrate", 4), sheetStep(6, "CHARGE", "minecraft:charcoal", 2),
                    sheetStep(8, "LIGHT", "", 1), sheetStep(10, "LID", "", 1), sheetStep(12, "PUMP", "", 9), sheetStep(95, "LID", "", 1),
                    sheetStep(97, "CAST", "ingot", 1)), 97, "trtr:crucible_furnace")));
            Notebook.markSite(player, "malachite_float", new BlockPos(120, 64, -48));
            Notebook.reading(player, "assay_bench", "message.trtr.knowledge.assayed", "#" + TRTRItems.FLINT.get().getDescriptionId());
            Notebook.wroteDown(player, "temper", "deed.trtr.temper", List.of("#enchantment.minecraft.sharpness"));
            Notebook.wroteDown(player, "machine_tools", "deed.trtr.machine_tools", List.of("#enchantment.minecraft.efficiency"));
            Notebook.open(player);
        }));
        plan.add(await("notebook screen", () -> minecraft.screen instanceof NotebookScreen, 20 * 20));
        for (int chapter = 0; chapter < NotebookData.Chapter.values().length; chapter++) {
            int which = chapter;
            String name = NotebookData.Chapter.values()[chapter].name().toLowerCase(java.util.Locale.ROOT);
            plan.add(act("notebook chapter " + name, () -> {
                if (!(minecraft.screen instanceof NotebookScreen screen)) throw new IllegalStateException("the notebook closed itself");
                List<Button> buttons = new ArrayList<>();
                for (GuiEventListener child : screen.children()) {
                    if (child instanceof Button button) buttons.add(button);
                }
                // 末尾两个是翻页；前面按章的顺序。
                if (which < buttons.size() - 2) {
                    if (buttons.get(which).active) buttons.get(which).onPress();
                } else {
                    note("notebook_chapter_absent", name, "no button for this chapter");
                }
            }));
            plan.addAll(shot("screen_notebook_" + (chapter + 2) + ".png", "screen", "knowledge", array("NotebookScreen, chapter " + name)));
        }
        plan.add(act("close the notebook", () -> minecraft.setScreen(HOLD)));

        // 背着装了东西的背篓按 E：427×240 的逻辑分辨率，先看开头，再滚到第 81 格；然后是单独的界面。
        plan.add(onServer("wear a loaded basket", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            com.trtr.haulage.WornPack.wear(player, new ItemStack(com.trtr.haulage.HaulageModule.BACK_BASKET.get()));
            var pack = com.trtr.haulage.PackContainer.of(player);
            for (int slot = 0; slot < 20; slot++) pack.setItem(slot, new ItemStack(slot % 2 == 0 ? Items.COBBLESTONE : Items.RAW_COPPER, 64 - slot));
            pack.setItem(80, new ItemStack(Items.DIAMOND, 3));
        }));
        plan.add(act("gui scale 3", () -> {
            minecraft.options.guiScale().set(3);
            minecraft.resizeDisplay();
        }));
        plan.add(waitTicks(20));
        plan.add(act("open the inventory", () -> minecraft.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(minecraft.player))));
        plan.add(waitTicks(5));
        plan.addAll(shot("screen_pack_1.png", "screen", "haulage", array("InventoryScreen with a worn back basket, 427 x 240")));
        plan.add(act("scroll to the last slot", () -> {
            for (GuiEventListener child : minecraft.screen.children()) {
                if (child instanceof com.trtr.haulage.client.ScrollSlots grid) grid.scrollTo(Integer.MAX_VALUE);
            }
        }));
        plan.addAll(shot("screen_pack_2.png", "screen", "haulage", array("The same, scrolled to slot 81")));
        plan.add(act("open the pack on its own", () -> {
            minecraft.setScreen(HOLD);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.trtr.haulage.HaulagePayloads.OpenPack());
        }));
        plan.add(await("pack screen", () -> minecraft.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> open
                && open.getMenu() instanceof com.trtr.haulage.PackMenu, 20 * 20));
        plan.addAll(shot("screen_pack_3.png", "screen", "haulage", array("PackScreen of the worn back basket, 427 x 240")));
        plan.add(onServer("open a chest beside it", server -> server.getPlayerList().getPlayers().getFirst().openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inventory, who) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inventory, new net.minecraft.world.SimpleContainer(27)),
                net.minecraft.network.chat.Component.translatable("container.chest")))));
        plan.add(await("chest screen", () -> minecraft.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen, 20 * 20));
        plan.addAll(shot("screen_pack_4.png", "screen", "haulage", array("A chest with the worn back basket beside it, 427 x 240")));
        plan.add(act("close the pack", () -> {
            if (minecraft.player != null) minecraft.player.closeContainer();
            minecraft.setScreen(HOLD);
            minecraft.options.guiScale().set(2);
            minecraft.resizeDisplay();
        }));
        plan.add(onServer("take the basket off", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            com.trtr.haulage.WornPack.wear(player, ItemStack.EMPTY);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        }));
        plan.add(waitTicks(10));

        // 创造模式物品栏里模组自己的那一页（原版界面，看图标、页名和排布）。
        plan.add(act("open the creative tab", () -> {
            CreativeModeInventoryScreen screen = new CreativeModeInventoryScreen(minecraft.player,
                    minecraft.player.connection.enabledFeatures(), false);
            minecraft.setScreen(screen);
            try {
                Method select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
                select.setAccessible(true);
                select.invoke(screen, TRTRCreativeTabs.MAIN.get());
            } catch (ReflectiveOperationException error) {
                note("creative_tab_not_selected", "trtr:main", error.toString());
            }
        }));
        plan.add(waitTicks(5));
        plan.addAll(shot("screen_creative_tab.png", "screen", "core", array("CreativeModeInventoryScreen, tab trtr:main")));
        plan.add(act("close the creative screen", () -> minecraft.setScreen(HOLD)));

        // 交易界面（移民模块）：行商的货架、账上的余额、"卖出"格里放着铜锭时的报价。
        int[] civBefore = {0};
        plan.add(onServer("open the trading screen", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            net.minecraft.server.level.ServerLevel level = player.serverLevel();
            civBefore[0] = com.trtr.civ.Civilization.level(level);
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, 4);
            com.trtr.settler.Settlement settlement = com.trtr.settler.Settlements.found(level, player.blockPosition(), player.getUUID());
            SettlerEntity trader = com.trtr.settler.Settlements.spawnTrader(level, settlement, player.blockPosition());
            settlement.addCredit(50);
            player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 3));
            com.trtr.settler.TradeMenu.openTrader(player, settlement, trader);
        }));
        plan.add(await("trading screen", () -> minecraft.screen instanceof com.trtr.settler.client.TradeScreen, 20 * 20));
        plan.add(waitTicks(10));
        plan.add(act("point at the first of his goods", () -> {
            if (minecraft.screen instanceof com.trtr.settler.client.TradeScreen screen) {
                var slot = screen.getMenu().getSlot(0);
                pointAt(screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8);
            }
        }));
        plan.add(waitTicks(5));
        plan.addAll(shot("screen_trade_1.png", "screen", "settler", array("TradeScreen, an itinerant trader's shelf with prices, the account, the tooltip of one good")));
        plan.add(act("point away", () -> pointAt(0, 0)));
        plan.add(act("put copper in the sell slot", () -> {
            if (minecraft.screen instanceof com.trtr.settler.client.TradeScreen screen && minecraft.gameMode != null) {
                var menu = screen.getMenu();
                for (int slot = com.trtr.settler.TradeMenu.OFFERS + 1; slot < menu.slots.size(); slot++) {
                    if (menu.getSlot(slot).getItem().is(net.minecraft.world.item.Items.COPPER_INGOT)) {
                        minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE, minecraft.player);
                        break;
                    }
                }
            }
        }));
        plan.add(waitTicks(10));
        plan.addAll(shot("screen_trade_2.png", "screen", "settler", array("TradeScreen with copper ingots offered for sale")));
        plan.add(act("close the trading screen", () -> {
            if (minecraft.player != null) minecraft.player.closeContainer();
        }));
        planScribe(plan);
        plan.add(onServer("put the civilisation level back", server ->
                com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, civBefore[0])));
        plan.add(waitTicks(5));

        planKiln(plan);
        planShafts(plan);
        planBathsAndCells(plan);
        planCircuits(plan);

        // 进度树：把模组的进度全部授予，每个标签页一张。
        plan.add(onServer("grant the advancements", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
                if (!holder.id().getNamespace().equals(TRTR.MODID) || holder.value().display().isEmpty()) continue;
                for (String criterion : holder.value().criteria().keySet()) player.getAdvancements().award(holder, criterion);
            }
        }));
        plan.add(waitTicks(20));
        plan.add(act("plan the advancement tabs", () -> {
            var advancements = minecraft.player.connection.getAdvancements();
            List<Step> tabs = new ArrayList<>();
            // 界面只开一次；换页时告诉服务端（否则服务端对上一次选择的回包会把页签改回去）。
            tabs.add(act("open the advancements", () -> minecraft.setScreen(new AdvancementsScreen(advancements))));
            tabs.add(waitTicks(10));
            int index = 1;
            for (AdvancementNode root : advancements.getTree().roots()) {
                if (!root.holder().id().getNamespace().equals(TRTR.MODID)) continue;
                AdvancementHolder holder = root.holder();
                String file = "screen_advancements_" + index++ + ".png";
                tabs.add(act("select " + holder.id(), () -> advancements.setSelectedTab(holder, true)));
                tabs.add(waitTicks(10));
                tabs.addAll(shot(file, "screen", "civ", array("AdvancementsScreen, tab " + holder.id())));
            }
            tabs.add(act("close the advancements", () -> minecraft.setScreen(HOLD)));
            plan(tabs);
        }));
    }

    /** 刻范：用鼠标在泥上刮，走的是玩家那条路（先画、抬手送出、服务端重放）。刮了两刀拍一张，四刀刮成再拍一张。 */
    private static void planMold(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        plan.add(onServer("open the mold carving table", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.CREATIVE);
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.MOLD_BLANK.get(), 3));
            player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.BRICK, 4));
            player.getInventory().add(new ItemStack(TRTRItems.FLINT_AXE.get()));
            com.trtr.scene.MoldMenu.open(player, InteractionHand.MAIN_HAND);
        }));
        plan.add(await("mold carving screen", () -> minecraft.screen instanceof com.trtr.scene.client.MoldScreen screen && screen.getMenu().hasBlank(), 20 * 20));
        plan.add(waitFrames(3));
        plan.add(act("pick the sword", () -> {
            int[] tile = com.trtr.scene.MoldScene.tile(com.trtr.scene.MoldMenu.STYLES.indexOf(TRTRItems.CastShape.SWORD), com.trtr.scene.MoldMenu.STYLES.size());
            dragInScene(30, tile[0] + 4, 30, tile[0] + 4);
        }));
        plan.add(await("the sword outline", () -> minecraft.screen instanceof com.trtr.scene.client.MoldScreen screen && screen.getMenu().shape() == TRTRItems.CastShape.SWORD, 20 * 20));
        for (int stroke = 0; stroke < com.trtr.MoldGameTests.SWORD.length; stroke++) {
            double[] line = com.trtr.MoldGameTests.SWORD[stroke];
            plan.add(act("scrape stroke " + (stroke + 1), () -> dragInScene(com.trtr.scene.MoldScene.GRID_X + line[0] * 2, com.trtr.scene.MoldScene.GRID_Y + line[1] * 2,
                    com.trtr.scene.MoldScene.GRID_X + line[2] * 2, com.trtr.scene.MoldScene.GRID_Y + line[3] * 2)));
            plan.add(waitTicks(10));
            if (stroke == 1) plan.addAll(shot("screen_mold_1.png", "screen", "scene", array("MoldScreen, half of a sword scraped out")));
        }
        plan.add(await("the server calls the sword finished", () -> minecraft.screen instanceof com.trtr.scene.client.MoldScreen screen && screen.getMenu().finished(), 20 * 20));
        plan.addAll(shot("screen_mold_2.png", "screen", "scene", array("MoldScreen, the sword is done and ready to take")));
        plan.add(act("close the mold carving table", () -> {
            pointAt(0, 0);
            if (minecraft.player != null) minecraft.player.closeContainer();
        }));
        plan.add(waitTicks(5));
        plan.add(onServer("clear the table", server -> server.getPlayerList().getPlayers().getFirst().getInventory().clearContent()));
    }

    /** 在机器界面的画面里按下左键拖一段再松开，坐标是画面里的像素。 */
    private static void dragInScene(double x0, double y0, double x1, double y1) throws ReflectiveOperationException {
        if (!(Minecraft.getInstance().screen instanceof com.trtr.scene.client.SceneScreen<?> screen)) throw new IllegalStateException("no machine screen is open");
        double left = (screen.width - com.trtr.scene.SceneCanvas.WIDTH) / 2, top = screen.getGuiTop();
        screen.mouseClicked(left + x0, top + y0, 0);
        for (int step = 1; step <= 20; step++) screen.mouseDragged(left + x0 + (x1 - x0) * step / 20, top + y0 + (y1 - y0) * step / 20, 0, 0, 0);
        screen.mouseReleased(left + x1, top + y1, 0);
        pointAt((int) (left + x1), (int) (top + y1)); // the ring shows where the scraper is
    }

    /** 订书的界面（docs/048）：一间有十二架书的书房，抄到一半的一本，排着两本；看写得出的一本和还差两件事的一本。 */
    private static void planScribe(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        plan.add(onServer("open the scribe's lectern", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            net.minecraft.server.level.ServerLevel level = player.serverLevel();
            var settlement = com.trtr.settler.SettlementData.get(level).nearest(player.blockPosition(), 32);
            BlockPos desk = player.blockPosition().offset(2, 0, 0);
            scribeDesk = desk;
            level.setBlock(desk, net.minecraft.world.level.block.Blocks.LECTERN.defaultBlockState(), 3);
            for (int shelf = 0; shelf < 12; shelf++) {
                level.setBlock(desk.offset(2 + shelf / 9, shelf / 3 % 3, shelf % 3 - 1), net.minecraft.world.level.block.Blocks.BOOKSHELF.defaultBlockState(), 3);
            }
            for (String deed : new String[] {"temper", "lead", "repair", "river_power", "pitch", "nails"}) {
                com.trtr.settler.Mastery.grant(level, player.getUUID(), "deed:" + deed);
            }
            SettlerEntity scribe = com.trtr.settler.Settlements.spawnSettler(level, settlement, player.blockPosition());
            scribe.assign(com.trtr.settler.Professions.SCRIBE, desk);
            var sharpness = net.minecraft.world.item.enchantment.Enchantments.SHARPNESS.location();
            settlement.openDesk(desk).begin(new com.trtr.settler.Desk.Copy(sharpness, 3, true), 90);
            com.trtr.settler.ScribeDesk.order(level, settlement, desk, net.minecraft.world.item.enchantment.Enchantments.DENSITY.location(), 2);
            com.trtr.settler.ScribeDesk.order(level, settlement, desk, net.minecraft.world.item.enchantment.Enchantments.FLAME.location(), 1);
            com.trtr.settler.ScribeDesk.open(player, settlement, desk);
        }));
        plan.add(await("the scribe's screen", () -> minecraft.screen instanceof com.trtr.settler.client.ScribeScreen, 20 * 20));
        plan.add(waitTicks(10));
        plan.addAll(shot("screen_scribe_1.png", "screen", "settler", array("ScribeScreen, a book that can be written, one being copied, two on order")));
        // With the mouse, as a player does it: order what is chosen, then strike the first off the list.
        plan.add(act("click Order", () -> click(Component.translatable("screen.trtr.scribe.order").getString())));
        plan.add(await("the order to reach the lectern and come back", () -> scribeOrders() == 3 && buttons(" ×") == 3, 20 * 10));
        plan.add(act("click the first order away", () -> click(" ×")));
        plan.add(await("the order to be struck off", () -> scribeOrders() == 2 && buttons(" ×") == 2, 20 * 10));
        plan.add(act("choose a book that cannot be written yet", () -> {
            if (minecraft.screen instanceof com.trtr.settler.client.ScribeScreen screen) {
                screen.choose(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY.location(), 4);
            }
        }));
        plan.add(waitTicks(5));
        plan.addAll(shot("screen_scribe_2.png", "screen", "settler", array("ScribeScreen, Efficiency IV: which deeds and how many shelves are lacking")));
        plan.add(act("close the scribe's screen", () -> minecraft.setScreen(HOLD)));
        plan.add(waitTicks(5));
    }

    /** 陶窑的界面：冷窑缺柴、正在烧、烧成还烫（点了一下通红的砖，露出裂纹）。 */
    private static void planKiln(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        for (String stage : new String[] {"short_of_fuel", "firing", "done_hot"}) {
            plan.add(act("point away", () -> pointAt(0, 0)));
            // One of them with a loaded basket on the back, in the narrow window: the pack's cells sit beside the carried ones.
            // The pack reaches the client with the inventory, so it goes on before the screen opens.
            plan.add(onServer("the basket on or off", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                boolean packed = stage.equals("firing");
                com.trtr.haulage.WornPack.wear(player, packed ? new ItemStack(com.trtr.haulage.HaulageModule.BACK_BASKET.get()) : ItemStack.EMPTY);
                for (int slot = 0; packed && slot < 50; slot++) {
                    com.trtr.haulage.PackContainer.of(player).setItem(slot, new ItemStack(slot % 2 == 0 ? Items.CLAY_BALL : Items.CHARCOAL, 64 - slot));
                }
            }));
            plan.add(waitTicks(5));
            plan.add(onServer("a kiln, " + stage, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                ServerLevel level = player.serverLevel();
                BlockPos at = player.blockPosition().above(3);
                for (BlockPos pos : List.of(at, at.above(), at.above(2), at.west())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(at, com.trtr.TRTRBlocks.KILN.get().defaultBlockState(), 3);
                if (!(level.getBlockEntity(at) instanceof com.trtr.block.entity.KilnBlockEntity kiln)) return;
                kiln.insert(new ItemStack(com.trtr.bronze.BronzeModule.RAW_JAR.get(), 2));
                kiln.insert(new ItemStack(net.minecraft.world.item.Items.CLAY_BALL, 16));
                kiln.insert(new ItemStack(TRTRItems.CastShape.SWORD.rawMold()));
                kiln.insert(new ItemStack(com.trtr.life.LifeModule.RAW_OIL_LAMP.get(), 3));
                player.getInventory().clearContent();
                player.getInventory().add(new ItemStack(TRTRItems.FIREWOOD.get(), 24));
                player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.TORCH));
                player.getInventory().setItem(20, new ItemStack(com.trtr.knowledge.KnowledgeModule.PYROMETER.get()));
                if (!stage.equals("short_of_fuel")) {
                    level.setBlock(at.west(), com.trtr.furnacegear.FurnaceGearModule.DAMPER.get().defaultBlockState(), 3);
                    for (int cell = 1; cell <= 2; cell++) level.setBlock(at.above(cell), Blocks.BRICKS.defaultBlockState(), 3);
                    for (int piece = 0; piece < 2; piece++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
                    kiln.addFuel(com.trtr.process.FurnaceFuel.FIREWOOD);
                    kiln.ignite();
                    int seconds = stage.equals("firing") ? 42 : 225;
                    for (int second = 0; second < seconds; second++) kiln.stepSecond();
                }
                player.openMenu(com.trtr.scene.KilnMenu.of(kiln));
            }));
            plan.add(act("gui scale", () -> {
                minecraft.options.guiScale().set(stage.equals("firing") ? 3 : 2);
                minecraft.resizeDisplay();
            }));
            plan.add(await("the kiln's screen", () -> minecraft.screen instanceof com.trtr.scene.client.KilnScreen, 20 * 20));
            plan.add(waitTicks(10));
            if (stage.equals("done_hot")) {
                plan.add(act("touch the glowing bricks", () -> {
                    if (minecraft.screen instanceof com.trtr.scene.client.KilnScreen screen) {
                        double x = (screen.width - com.trtr.scene.SceneCanvas.WIDTH) / 2.0 + com.trtr.scene.KilnScene.SLOTS[1][0];
                        double y = screen.getGuiTop() + com.trtr.scene.KilnScene.SLOTS[1][1];
                        screen.mouseClicked(x, y, 0);
                    }
                }));
                plan.add(waitTicks(6));
            }
            plan.addAll(shot("screen_kiln_" + stage + ".png", "screen", "scene", array("KilnScreen, " + stage.replace('_', ' '))));
            if (stage.equals("firing")) held(plan, "screen_kiln_firing", "scene");
            plan.add(act("close the kiln", () -> {
                if (minecraft.player != null) minecraft.player.closeContainer();
            }));
            plan.add(waitTicks(3));
        }
    }

    /** 一圈砖围起来的竖井，底也铺上；half 是内膛的半边。 */
    private static void shaftOf(ServerLevel level, BlockPos bottom, int half, int height, net.minecraft.world.level.block.state.BlockState wall) {
        for (int dx = -half - 1; dx <= half + 1; dx++) for (int dz = -half - 1; dz <= half + 1; dz++) for (int dy = -1; dy <= height + 1; dy++) {
            boolean inside = Math.abs(dx) <= half && Math.abs(dz) <= half;
            level.setBlock(bottom.offset(dx, dy, dz), dy < 0 || !inside && dy < height ? wall : Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** 块炼炉、高炉、锅炉的界面，每台三个时刻：刚装料（拿着料，看得见虚影）、正烧着、要动手了。 */
    private static void planShafts(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockPos[] spot = new BlockPos[1];
        net.minecraft.core.Direction north = net.minecraft.core.Direction.NORTH, south = net.minecraft.core.Direction.SOUTH, west = net.minecraft.core.Direction.WEST, east = net.minecraft.core.Direction.EAST;
        for (String stage : new String[] {"bloomery_loading", "bloomery_running", "bloomery_done", "blast_charging", "blast_running", "blast_tapping", "boiler_bare", "boiler_running", "boiler_low"}) {
            String machine = stage.substring(0, stage.indexOf('_')), moment = stage.substring(stage.indexOf('_') + 1);
            plan.add(onServer("a screen: " + stage, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                ServerLevel level = player.serverLevel();
                player.getInventory().clearContent();
                if (spot[0] == null) spot[0] = player.blockPosition().offset(0, 3, 4);
                BlockPos at = spot[0];
                var coal = com.trtr.process.FurnaceFuel.COAL;
                ItemStack charcoal = new ItemStack(Items.CHARCOAL, 64), coke = new ItemStack(com.trtr.ironworks.IronworksModule.COKE.get(), 64);
                player.getInventory().add(new ItemStack(Items.TORCH));
                player.getInventory().setItem(20, new ItemStack(com.trtr.knowledge.KnowledgeModule.PYROMETER.get()));
                switch (machine) {
                    case "bloomery" -> {
                        if (moment.equals("loading")) {
                            shaftOf(level, at, 0, 4, com.trtr.lime.LimeModule.MORTARED_BRICKS.get().defaultBlockState().setValue(com.trtr.multiblock.MasonryTags.CURED, true));
                            level.setBlock(at.north(), com.trtr.bloomery.BloomeryModule.TAP_HOLE.get().defaultBlockState().setValue(com.trtr.lime.FurnaceCoreBlock.FACING, north), 3);
                            level.setBlock(at.south(), com.trtr.bloomery.BloomeryModule.TUYERE.get().defaultBlockState().setValue(com.trtr.bloomery.TuyereBlock.FACING, south), 3);
                            level.setBlock(at.west(), com.trtr.bloomery.BloomeryModule.DOOR.get().defaultBlockState().setValue(com.trtr.bloomery.FurnaceDoorBlock.FACING, west), 3);
                            level.setBlock(at.south(2), com.trtr.TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(com.trtr.block.BellowsBlock.FACING, north), 3);
                        }
                        if (!(level.getBlockEntity(at.north()) instanceof com.trtr.bloomery.BloomeryBlockEntity furnace)) return;
                        ItemStack ore = new ItemStack(com.trtr.bloomery.BloomeryModule.ROASTED_IRON_ORE.get(), 32);
                        if (moment.equals("loading")) {
                            for (int i = 0; i < 8; i++) furnace.charge(charcoal);
                            furnace.ignite();
                            for (int second = 0; second < 150; second++) furnace.stepSecond();
                            for (int layer = 0; layer < 6; layer++) {
                                for (int i = 0; i < 2; i++) furnace.charge(charcoal);
                                for (int i = 0; i < (layer == 5 ? 0 : 2); i++) furnace.charge(ore);
                            }
                        } else {
                            while (furnace.charge(charcoal) && furnace.charge(charcoal) && furnace.charge(ore) && furnace.charge(ore));
                            for (int second = 0; second < 1500 && (moment.equals("running") ? furnace.shaft().slagLevel() < com.trtr.process.BloomeryTrial.TAP_AT : furnace.shaft().layerCount() > 0); second++) {
                                if (second % 5 == 0) furnace.blow(at.south(), com.trtr.process.FurnaceModel.STROKE_MOL, Double.NaN);
                                if (moment.equals("done") && furnace.shaft().slagLevel() > com.trtr.process.BloomeryTrial.TAP_AT) furnace.tap(player);
                                furnace.stepSecond();
                            }
                            if (moment.equals("done")) com.trtr.bloomery.FurnaceDoorBlock.swing(level, at.west(), level.getBlockState(at.west()));
                        }
                        player.getInventory().setItem(9, ore.copyWithCount(20));
                        player.getInventory().setItem(10, charcoal.copyWithCount(20));
                        player.getInventory().setItem(11, new ItemStack(com.trtr.forge.ForgeModule.WOODEN_TONGS.get()));
                        player.getInventory().setItem(12, new ItemStack(Items.STICK, 3));
                        furnace.open(player);
                    }
                    case "blast" -> {
                        BlockPos core = at.offset(0, -1, 2);
                        if (moment.equals("charging")) {
                            shaftOf(level, core.above(), 1, 7, com.trtr.lime.LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(com.trtr.multiblock.MasonryTags.CURED, true));
                            level.setBlock(core, com.trtr.ironworks.IronworksModule.BLAST_FURNACE_HEARTH.get().defaultBlockState(), 3);
                            level.setBlock(core.offset(2, 1, 0), com.trtr.ironworks.IronworksModule.BLAST_TUYERE.get().defaultBlockState().setValue(com.trtr.ironworks.FurnacePartBlock.FACING, east), 3);
                            level.setBlock(core.offset(0, 1, -2), com.trtr.ironworks.IronworksModule.IRON_TAP_HOLE.get().defaultBlockState().setValue(com.trtr.ironworks.FurnacePartBlock.FACING, north), 3);
                            level.setBlock(core.offset(-2, 1, 0), com.trtr.ironworks.IronworksModule.SLAG_NOTCH.get().defaultBlockState().setValue(com.trtr.ironworks.FurnacePartBlock.FACING, west), 3);
                            level.setBlock(core.above(8), com.trtr.ironworks.IronworksModule.CHARGING_BELL.get().defaultBlockState(), 3);
                        }
                        if (!(level.getBlockEntity(core) instanceof com.trtr.ironworks.BlastFurnaceBlockEntity furnace)) return;
                        ItemStack ore = com.trtr.geology.GeoOres.chunk(com.trtr.process.geo.OreType.HEMATITE, com.trtr.process.Ores.Grade.MEDIUM);
                        ItemStack stone = new ItemStack(com.trtr.lime.LimeModule.LIMESTONE_ITEM.get(), 16);
                        if (moment.equals("charging")) furnace.charge(coke.copyWithCount(28), null);
                        for (int round = 0; round < (moment.equals("charging") ? 4 : 2); round++) {
                            furnace.charge(ore.copyWithCount(2), null);
                            furnace.charge(coke.copyWithCount(24), null);
                            furnace.charge(stone.copyWithCount(2), null);
                        }
                        if (moment.equals("charging")) furnace.charge(ore.copyWithCount(2), null);
                        else if (!furnace.isLit()) furnace.ignite();
                        for (int second = 0; second < 900 && !moment.equals("charging") && furnace.hearthIronMol() < (moment.equals("running") ? 120 : 320); second++) {
                            if (furnace.column().size() < 4) for (ItemStack each : new ItemStack[] {ore.copyWithCount(2), coke.copyWithCount(24), stone.copyWithCount(2)}) furnace.charge(each, null);
                            if (furnace.slagPieces() > 15) furnace.drawSlag(64);
                            furnace.blast(1, 293);
                            furnace.stepSecond();
                        }
                        furnace.blast(1, 293);
                        player.getInventory().setItem(9, ore.copyWithCount(8));
                        player.getInventory().setItem(10, coke);
                        player.getInventory().setItem(11, stone);
                        com.trtr.scene.BlastMenu.open(player, furnace, core);
                    }
                    default -> {
                        BlockPos pos = at.offset(0, -1, 0);
                        boolean iron = moment.equals("running");
                        if (!moment.equals("low")) level.setBlock(pos, (iron ? com.trtr.ironworks.IronworksModule.IRON_BOILER : com.trtr.ironworks.IronworksModule.COPPER_BOILER).get().defaultBlockState(), 3);
                        if (!(level.getBlockEntity(pos) instanceof com.trtr.ironworks.BoilerBlockEntity boiler)) return;
                        player.getInventory().setItem(9, new ItemStack(com.trtr.ironworks.IronworksModule.SAFETY_VALVE.get()));
                        player.getInventory().setItem(10, new ItemStack(com.trtr.ironworks.IronworksModule.WATER_GAUGE.get()));
                        player.getInventory().setItem(11, new ItemStack(Items.WATER_BUCKET));
                        player.getInventory().setItem(12, new ItemStack(com.trtr.multiblock.FurnaceBlockEntity.itemOf(coal), 64));
                        if (!moment.equals("bare")) {
                            for (var part : List.of(com.trtr.ironworks.IronworksModule.SAFETY_VALVE, com.trtr.ironworks.IronworksModule.WATER_GAUGE, com.trtr.ironworks.IronworksModule.PRESSURE_GAUGE)) {
                                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part.get()));
                                boiler.use(player, InteractionHand.MAIN_HAND, player.getMainHandItem());
                            }
                            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                            if (iron) boiler.fitFeedPump();
                            boiler.boiler().addWater(iron ? 14_000 : 1_800, false);
                            for (int i = 0; i < 14; i++) boiler.boiler().addFuel(coal);
                            boiler.boiler().ignite();
                            for (int second = 0; second < (iron ? 90 : 12); second++) {
                                boiler.stepSecond();
                                boiler.boiler().draw(iron ? com.trtr.process.SteamRules.Engine.HIGH_PRESSURE : com.trtr.process.SteamRules.Engine.ATMOSPHERIC, .8);
                            }
                        }
                        com.trtr.scene.BoilerMenu.open(player, pos);
                    }
                }
            }));
            plan.add(await("the screen of " + stage, () -> minecraft.screen instanceof com.trtr.scene.client.BloomeryScreen || minecraft.screen instanceof com.trtr.scene.client.BlastScreen
                    || minecraft.screen instanceof com.trtr.scene.client.BoilerScreen, 20 * 20));
            plan.add(act("point at what matters", () -> {
                // At the ore carried while loading, so that the layer it would make shows; else at the part that wants a hand.
                int left = (minecraft.screen.width - com.trtr.scene.SceneCanvas.WIDTH) / 2, top = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) minecraft.screen).getGuiTop();
                if (moment.equals("loading") || moment.equals("charging") || moment.equals("bare")) {
                    var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) minecraft.screen;
                    var slot = screen.getMenu().getSlot(moment.equals("charging") ? 1 : 0);
                    pointAt(screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8);
                } else if (moment.equals("done")) {
                    pointAt(left + 173, top + 128);
                } else {
                    pointAt(0, 0);
                }
            }));
            plan.add(waitTicks(15));
            plan.addAll(shot("screen_" + stage + ".png", "screen", "scene", array("The " + machine + " screen, " + moment)));
            if (moment.equals("running")) held(plan, "screen_" + stage, "scene");
            plan.add(act("close it", () -> {
                if (minecraft.player != null) minecraft.player.closeContainer();
                pointAt(0, 0);
            }));
            plan.add(waitTicks(3));
        }
        plan.add(onServer("clear the furnaces away", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.getInventory().clearContent();
            for (BlockPos pos : BlockPos.betweenClosed(spot[0].offset(-4, -2, -2), spot[0].offset(4, 9, 6))) player.serverLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }));
        plan.add(waitTicks(5));
    }

    /** 封着顶的一格炉膛，顶上立烟囱：搅炼炉和平炉。 */
    private static void chamberOf(ServerLevel level, BlockPos core, BlockState wall, int chimney) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) level.setBlock(core.above().relative(side), wall, 3);
        level.setBlock(core.above(), Blocks.AIR.defaultBlockState(), 3);
        for (int i = 2; i <= 2 + chimney; i++) level.setBlock(core.above(i), i == 2 ? wall : com.trtr.lime.LimeModule.REFRACTORY_BRICKS.get().defaultBlockState(), 3);
    }

    /** 七格见方的石墨堆，九孔装满，六根控制棒，一台风机；控制台在装料面旁边。 */
    private static void pileOf(ServerLevel level, BlockPos corner) {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(6, 6, 6))) {
            int x = pos.getX() - corner.getX(), y = pos.getY() - corner.getY(), z = pos.getZ() - corner.getZ();
            level.setBlock(pos, x % 2 == 1 && y % 2 == 1 ? com.trtr.reactor.ReactorModule.FUEL_CHANNEL.get().defaultBlockState().setValue(com.trtr.reactor.FuelChannelBlock.AXIS, net.minecraft.core.Direction.Axis.Z)
                    : (x == 2 || x == 4) && z % 2 == 1 ? com.trtr.reactor.ReactorModule.ROD_CHANNEL.get().defaultBlockState() : com.trtr.reactor.ReactorModule.NUCLEAR_GRAPHITE.get().defaultBlockState(), 2);
        }
        for (int x : new int[] {2, 4}) for (int z : new int[] {1, 3, 5}) {
            level.setBlock(corner.offset(x, 7, z), com.trtr.reactor.ReactorModule.ROD_DRIVE.get().defaultBlockState(), 3);
            level.setBlock(corner.offset(x, 8, z), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        }
        ItemStack slug = com.trtr.reactor.Fuel.INSPECTED.on(new ItemStack(com.trtr.reactor.ReactorModule.METAL_SLUG.get()));
        for (int x = 1; x < 7; x += 2) for (int y = 1; y < 7; y += 2) for (int i = 0; i < 28; i++) {
            com.trtr.reactor.FuelChannelBlock.push(level, corner.offset(x, y, 0), net.minecraft.core.Direction.SOUTH, slug.copy());
        }
        level.setBlock(corner.offset(7, 0, 3), com.trtr.reactor.ReactorModule.CIRCULATOR.get().defaultBlockState(), 3);
        level.setBlock(corner.offset(-1, 0, 0), com.trtr.reactor.ReactorModule.CONSOLE.get().defaultBlockState(), 3);
    }

    /** 有电的一秒：提棒机、风机、控制台。 */
    private static void pileSecond(ServerLevel level, BlockPos corner, com.trtr.reactor.PileConsoleBlockEntity console) {
        var line = new com.trtr.network.ElectricSettlement.Result(60_000, 20_000, 0, 0, 1);
        for (int x : new int[] {2, 4}) for (int z : new int[] {1, 3, 5}) if (level.getBlockEntity(corner.offset(x, 7, z)) instanceof com.trtr.electric.ElectricBlockEntity drive) drive.settled(line, 1, 0);
        if (level.getBlockEntity(corner.offset(7, 0, 3)) instanceof com.trtr.electric.ElectricBlockEntity fan) fan.settled(line, 1, 0);
        console.settled(line, 1, 0);
    }

    /** 石灰竖窑、四种炼钢炉、电解槽：装料、正炼、该出了；电解槽有一张正捏着电流那道推子。 */
    private static void planBathsAndCells(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockPos[] spot = new BlockPos[1];
        net.minecraft.core.Direction north = net.minecraft.core.Direction.NORTH;
        for (String stage : new String[] {"lime_loading", "lime_going", "converter_charged", "converter_blowing", "converter_tap", "puddling_stirring", "open_hearth_boiling", "arc_melting", "cell_copper", "cell_brine", "cell_aluminium", "column_running", "pile_running"}) {
            String machine = stage.substring(0, stage.lastIndexOf('_')), moment = stage.substring(stage.lastIndexOf('_') + 1);
            plan.add(onServer("a screen: " + stage, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                ServerLevel level = player.serverLevel();
                player.getInventory().clearContent();
                if (spot[0] == null) spot[0] = player.blockPosition().offset(0, 4, 4);
                BlockPos at = spot[0];
                boolean sameAgain = moment.equals("going") || moment.equals("blowing") || moment.equals("tap");
                if (!sameAgain) for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -4, -2), at.offset(4, 14, 4))) if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                ItemStack charcoal = new ItemStack(Items.CHARCOAL, 64), stone = new ItemStack(com.trtr.lime.LimeModule.LIMESTONE_ITEM.get(), 32), pig = new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get(), 64);
                player.getInventory().add(new ItemStack(Items.TORCH));
                player.getInventory().setItem(20, new ItemStack(com.trtr.knowledge.KnowledgeModule.PYROMETER.get()));
                switch (machine) {
                    case "lime" -> {
                        if (!sameAgain) {
                            shaftOf(level, at.above(), 0, 3, Blocks.BRICKS.defaultBlockState());
                            level.setBlock(at, com.trtr.lime.LimeModule.KILN_HEARTH.get().defaultBlockState().setValue(com.trtr.lime.FurnaceCoreBlock.FACING, north), 3);
                        }
                        if (!(level.getBlockEntity(at) instanceof com.trtr.lime.KilnHearthBlockEntity kiln)) return;
                        if (!sameAgain) {
                            for (int i = 0; i < 2; i++) for (ItemStack each : new ItemStack[] {stone, charcoal, charcoal}) kiln.chargeColumn(each);
                            kiln.insertAt(3, new ItemStack(com.trtr.lime.LimeModule.RAW_CROCK.get(), 2), 2);
                            kiln.insertAt(4, new ItemStack(com.trtr.lime.LimeModule.RAW_REFRACTORY_BRICK.get(), 8), 8);
                        } else {
                            for (int i = 0; i < 20; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
                            kiln.ignite();
                            for (int second = 0, next = 0; second < 1200; second++) {
                                for (; kiln.columnSize() < kiln.columnCapacity() && second < 1150; next++) kiln.chargeColumn(next % 3 == 0 ? stone : charcoal);
                                kiln.stepSecond();
                            }
                        }
                        player.getInventory().setItem(9, stone);
                        player.getInventory().setItem(10, charcoal);
                        com.trtr.scene.LimeMenu.open(player, kiln);
                    }
                    case "converter" -> {
                        BlockPos core = at.above();
                        if (!sameAgain) {
                            level.setBlock(core, com.trtr.ironworks.IronworksModule.ACID_CONVERTER.get().defaultBlockState().setValue(com.trtr.ironworks.DeviceBlock.FACING, north), 3);
                            level.setBlock(core.north(), com.trtr.synthesis.SynthesisModule.STEEL_LADLE.get().defaultBlockState(), 3);
                            level.setBlock(core.north().below(), com.trtr.steel.SteelModule.STRAND_MOULD.get().defaultBlockState(), 3);
                            for (int i = 2; i <= 3; i++) level.setBlock(core.north().below(i), com.trtr.steel.SteelModule.STRAND_GUIDE.get().defaultBlockState(), 3);
                            level.setBlock(core.north().below(4), com.trtr.steel.SteelModule.STRAND_ROLLS.get().defaultBlockState(), 3);
                        }
                        if (!(level.getBlockEntity(core) instanceof com.trtr.ironworks.ConverterBlockEntity vessel)) return;
                        if (!sameAgain) vessel.accept(com.trtr.process.Steelmaking.standardPig(800));
                        for (int second = 0; second < (moment.equals("blowing") ? 48 : moment.equals("tap") ? 40 : 0) && vessel.phase() != com.trtr.process.Steelmaking.Phase.END; second++) vessel.blow(1);
                        player.getInventory().setItem(9, pig.copyWithCount(20));
                        player.getInventory().setItem(10, new ItemStack(com.trtr.ironworks.IronworksModule.SPIEGELEISEN.get(), 3));
                        com.trtr.scene.BathMenu.open(player, vessel);
                    }
                    case "puddling", "open_hearth" -> {
                        boolean big = machine.equals("open_hearth");
                        chamberOf(level, at, (big ? com.trtr.ironworks.IronworksModule.SILICA_BRICKS.get().defaultBlockState()
                                : com.trtr.lime.LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(com.trtr.multiblock.MasonryTags.CURED, true)), big ? 8 : 10);
                        level.setBlock(at, (big ? com.trtr.ironworks.IronworksModule.OPEN_HEARTH : com.trtr.ironworks.IronworksModule.PUDDLING_FURNACE).get().defaultBlockState(), 3);
                        var fuel = big ? com.trtr.process.FurnaceFuel.COKE : com.trtr.process.FurnaceFuel.COAL;
                        if (big) for (BlockPos side : List.of(at.east(), at.west())) level.setBlock(side, com.trtr.ironworks.IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState(), 3);
                        if (level.getBlockEntity(at) instanceof com.trtr.ironworks.PuddlingFurnaceBlockEntity basin) {
                            for (int i = 0; i < 12; i++) basin.charge(com.trtr.process.Steelmaking.standardPig(10));
                            for (int second = 0; second < 700; second++) {
                                while (basin.fuelCount() < 12) basin.addFuel(fuel);
                                if (!basin.isLit()) basin.ignite();
                                basin.stir();
                                basin.stepSecond();
                            }
                        } else if (level.getBlockEntity(at) instanceof com.trtr.ironworks.OpenHearthBlockEntity hearth) {
                            for (int i = 0; i < 60; i++) hearth.charge(pig.copyWithCount(1));
                            for (int i = 0; i < 60; i++) hearth.charge(new ItemStack(com.trtr.forge.ForgeModule.WROUGHT_IRON_BAR.get()));
                            level.setBlock(at.north(), com.trtr.synthesis.SynthesisModule.STEEL_LADLE.get().defaultBlockState(), 3);
                            for (int second = 0; second < 3000 && hearth.seconds() < 200; second++) {
                                while (hearth.fuelCount() < 30) hearth.addFuel(fuel);
                                if (!hearth.isLit()) hearth.ignite();
                                hearth.stepSecond();
                            }
                        }
                        player.getInventory().setItem(9, new ItemStack(com.trtr.multiblock.FurnaceBlockEntity.itemOf(fuel), 64));
                        player.getInventory().setItem(10, new ItemStack(com.trtr.ironworks.IronworksModule.RABBLE.get()));
                        player.getInventory().setItem(11, new ItemStack(com.trtr.ironworks.IronworksModule.SAMPLING_SPOON.get()));
                        com.trtr.scene.BathMenu.open(player, level.getBlockEntity(at));
                    }
                    case "arc" -> {
                        level.setBlock(at, com.trtr.electric.ElectricModule.ARC_FURNACE.get().defaultBlockState(), 3);
                        level.setBlock(at.below(), com.trtr.synthesis.SynthesisModule.STEEL_LADLE.get().defaultBlockState(), 3);
                        if (!(level.getBlockEntity(at) instanceof com.trtr.electric.ElectricFurnaceBlockEntity arc)) return;
                        for (int i = 0; i < 2; i++) arc.insert(new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get()));
                        for (int i = 0; i < 16; i++) arc.insert(new ItemStack(com.trtr.forge.ForgeModule.WROUGHT_IRON_BAR.get()));
                        for (int i = 0; i < 4; i++) arc.insert(pig.copyWithCount(1));
                        arc.setSetpoint(2000);
                        arc.setOn(true);
                        for (int second = 0; second < 60; second++) {
                            arc.supply(1);
                            arc.stepSecond();
                        }
                        player.getInventory().setItem(9, new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get()));
                        com.trtr.scene.BathMenu.open(player, arc);
                    }
                    case "column" -> {
                        level.setBlock(at, com.trtr.semiconductor.SemiconductorModule.RECTIFYING_COLUMN.get().defaultBlockState(), 3);
                        for (int i = 1; i <= 3; i++) level.setBlock(at.above(i), com.trtr.semiconductor.SemiconductorModule.COLUMN_SECTION.get().defaultBlockState(), 3);
                        if (!(level.getBlockEntity(at) instanceof com.trtr.semiconductor.RectifyingColumnBlockEntity column)) return;
                        column.fill(com.trtr.chem.Oils.of(com.trtr.chem.Mixture.of(293, com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE, 20)));
                        for (int i = 0; i < 8; i++) column.insertItem(new ItemStack(com.trtr.semiconductor.SemiconductorModule.REAGENT_BOTTLE.get()), false);
                        for (int second = 0; second < 1200 && column.filled().size() < 2; second++) {
                            column.supply(1);
                            column.stepSecond();
                        }
                        column.useEmpty(player);
                    }
                    case "pile" -> {
                        pileOf(level, at.offset(-3, 0, -2));
                        if (!(level.getBlockEntity(at.offset(-4, 0, -2)) instanceof com.trtr.reactor.PileConsoleBlockEntity console)) return;
                        console.setSource(true);
                        console.survey();
                        for (int step = 0; step < 5; step++) console.change(1);
                        for (int second = 0; second < 1500; second++) pileSecond(level, at.offset(-3, 0, -2), console);
                        com.trtr.scene.PileMenu.open(player, console);
                    }
                    default -> {
                        var block = switch (moment) {
                            case "copper" -> com.trtr.electric.ElectricModule.COPPER_REFINING_CELL;
                            case "brine" -> com.trtr.electric.ElectricModule.DIAPHRAGM_CELL;
                            default -> com.trtr.electric.ElectricModule.HALL_HEROULT_CELL;
                        };
                        level.setBlock(at.east(2), com.trtr.electric.ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState(), 3);
                        if (level.getBlockEntity(at.east(2)) instanceof com.trtr.electric.BatteryBlockEntity battery) {
                            battery.fill();
                            battery.setStoredJoules(com.trtr.process.ElectricSources.LEAD_ACID_JOULES);
                        }
                        for (int x = -3; x <= 1; x++) {
                            if (!moment.equals("aluminium")) {
                                level.setBlock(at.offset(x, -1, 0), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.LEAD_TANK).defaultBlockState(), 3);
                                if (level.getBlockEntity(at.offset(x, -1, 0)) instanceof com.trtr.fluid.VesselBlockEntity vat) {
                                    vat.setSolution(moment.equals("copper") ? com.trtr.chem.Solution.of(3200, com.trtr.chem.FluidSubstances.COPPER_SULFATE, 3).plusSolute(com.trtr.chem.FluidSubstances.SULFURIC_ACID, 3)
                                            : com.trtr.chem.Solution.of(3200, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 15));
                                }
                            }
                            level.setBlock(at.offset(x, 0, 0), block.get().defaultBlockState(), 3);
                            if (!(level.getBlockEntity(at.offset(x, 0, 0)) instanceof com.trtr.electric.CellBlockEntity cell)) continue;
                            cell.setRating(3);
                            if (moment.equals("copper")) for (int i = 0; i < 9; i++) cell.addAnode(com.trtr.component.Compositions.of(new ItemStack(Items.COPPER_INGOT)));
                            if (moment.equals("aluminium")) {
                                cell.charge(com.trtr.chem.Mixture.of(293, com.trtr.chem.ElectricSubstances.CRYOLITE, 60).plus(com.trtr.chem.ElectricSubstances.ALUMINA, 14));
                                cell.addAnode(com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.CARBON, 90));
                            }
                            for (int second = 0; second < 900; second++) cell.electrolyse(moment.equals("brine") ? 200 : 1000, 1);
                        }
                        player.getInventory().setItem(9, new ItemStack(Items.COPPER_INGOT, 8));
                        if (level.getBlockEntity(at) instanceof com.trtr.electric.CellBlockEntity cell) com.trtr.scene.CellMenu.open(player, cell);
                    }
                }
            }));
            plan.add(await("the screen of " + stage, () -> minecraft.screen instanceof com.trtr.scene.client.LimeScreen || minecraft.screen instanceof com.trtr.scene.client.BathScreen
                    || minecraft.screen instanceof com.trtr.scene.client.CellScreen || minecraft.screen instanceof com.trtr.scene.client.RectifyScreen
                    || minecraft.screen instanceof com.trtr.scene.client.PileScreen, 20 * 20));
            plan.add(act("point at what matters", () -> {
                var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) minecraft.screen;
                int left = (screen.width - com.trtr.scene.SceneCanvas.WIDTH) / 2, top = screen.getGuiTop();
                if (moment.equals("loading") || moment.equals("charged") || moment.equals("copper")) { // held over it: where it would go, and what it would do
                    var slot = screen.getMenu().getSlot(0);
                    pointAt(screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8);
                } else if (moment.equals("brine")) { // the current held at the top tap: the other three follow
                    double x = left + com.trtr.scene.CellScene.slideX(0) + 8;
                    screen.mouseClicked(x, top + 60, 0);
                    screen.mouseDragged(x, top + 26, 0, 0, 0);
                    pointAt((int) x, top + 26);
                } else {
                    pointAt(0, 0);
                }
            }));
            plan.add(waitTicks(20)); // the trials run on a worker thread
            if (machine.equals("pile")) { // no line feeds it here, so it is fed by hand, or it lets go of its rods
                plan.add(onServer("keep the current on", server -> {
                    ServerLevel level = server.getPlayerList().getPlayers().getFirst().serverLevel();
                    if (level.getBlockEntity(spot[0].offset(-4, 0, -2)) instanceof com.trtr.reactor.PileConsoleBlockEntity console) for (int second = 0; second < 300; second++) pileSecond(level, spot[0].offset(-3, 0, -2), console);
                }));
                plan.add(waitTicks(8));
            }
            if (machine.equals("converter") && !moment.equals("charged")) {
                plan.add(onServer("keep the blast on", server -> {
                    if (moment.equals("blowing") && server.getPlayerList().getPlayers().getFirst().serverLevel().getBlockEntity(spot[0].above()) instanceof com.trtr.ironworks.ConverterBlockEntity vessel) vessel.blow(1);
                }));
                plan.add(waitTicks(8));
            }
            plan.addAll(shot("screen_" + stage + ".png", "screen", "scene", array("The " + machine + " screen, " + moment)));
            if (java.util.Set.of("going", "melting", "running").contains(moment)) held(plan, "screen_" + stage, "scene");
            plan.add(act("close it", () -> {
                if (moment.equals("brine") && minecraft.screen != null) minecraft.screen.mouseReleased(0, 0, 0);
                if (minecraft.player != null) minecraft.player.closeContainer();
                pointAt(0, 0);
            }));
            plan.add(waitTicks(3));
        }
        plan.add(onServer("clear the steelworks away", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.getInventory().clearContent();
            for (BlockPos pos : BlockPos.betweenClosed(spot[0].offset(-4, 0, -2), spot[0].offset(4, 8, 4))) player.serverLevel().removeBlockEntity(pos); // or the slugs roll out, hot as they are
            for (BlockPos pos : BlockPos.betweenClosed(spot[0].offset(-4, -4, -2), spot[0].offset(4, 14, 4))) {
                if (!player.serverLevel().getBlockState(pos).isAir()) player.serverLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }));
        plan.add(waitTicks(5));
    }

    /** 记下来，不从玩家的位置推：居民会把人挤开。 */
    private static BlockPos scribeDesk;

    private static int scribeOrders() {
        var level = Minecraft.getInstance().getSingleplayerServer().overworld();
        return com.trtr.settler.SettlementData.get(level).at(scribeDesk).openDesk(scribeDesk).orders().size();
    }

    private static java.util.stream.Stream<net.minecraft.client.gui.components.Button> labelled(String part) {
        return Minecraft.getInstance().screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                .map(net.minecraft.client.gui.components.Button.class::cast).filter(button -> button.getMessage().getString().contains(part));
    }

    private static int buttons(String part) {
        return (int) labelled(part).count();
    }

    /** 在写着这几个字的第一个按钮正中按一下鼠标左键：走界面自己的点击，不直接调按钮。 */
    private static void click(String part) {
        var button = labelled(part).findFirst().orElseThrow(() -> new IllegalStateException("no button " + part));
        double x = button.getX() + button.getWidth() / 2.0, y = button.getY() + button.getHeight() / 2.0;
        if (!Minecraft.getInstance().screen.mouseClicked(x, y, 0)) throw new IllegalStateException("the click on " + part + " did nothing");
        Minecraft.getInstance().screen.mouseReleased(x, y, 0);
    }

    /** 电工台上摆几块搭好的板子各拍一张（攻略里的图就是这几张），再拍做元件的一页、机器面板和示波器。 */
    /** 坩埚炉界面：同一锅四份碎矿，冷的缺炭、出了铜粒、化开、凝住，各拍一张。后三张指着斧范，看得见能浇到哪里。 */
    private static void planCrucible(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockPos[] spot = new BlockPos[1];
        for (String stage : List.of("raw", "beads", "molten", "set")) {
            plan.add(onServer("crucible: " + stage, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                if (spot[0] == null) spot[0] = player.blockPosition().above(3);
                BlockPos at = spot[0];
                var open = com.trtr.block.CrucibleFurnaceBlock.OPEN;
                if (stage.equals("raw")) {
                    level.setBlock(at, com.trtr.TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState(), 3);
                    level.setBlock(at.south(), com.trtr.TRTRBlocks.BELLOWS.get().defaultBlockState()
                            .setValue(com.trtr.block.BellowsBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
                }
                if (!(level.getBlockEntity(at) instanceof com.trtr.block.entity.CrucibleFurnaceBlockEntity furnace)) return;
                level.setBlock(at, level.getBlockState(at).setValue(open, false), 3);
                ItemStack charcoal = new ItemStack(net.minecraft.world.item.Items.CHARCOAL);
                switch (stage) {
                    case "raw" -> {
                        for (int i = 0; i < 4; i++) furnace.charge(com.trtr.component.Compositions.with(TRTRItems.CRUSHED_ORE.get(),
                                com.trtr.process.Ores.malachite(com.trtr.process.Ores.Grade.MEDIUM)));
                        furnace.dies().place(0, new ItemStack(TRTRItems.CastShape.SWORD.mold()));
                        furnace.dies().place(1, new ItemStack(TRTRItems.CastShape.AXE.mold()));
                    }
                    case "beads" -> {
                        for (int i = 0; i < 2; i++) furnace.charge(charcoal);
                        for (int i = 0; i < 5; i++) furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
                        furnace.ignite();
                        for (int second = 0; second < 120; second++) furnace.stepSecond();
                    }
                    case "molten" -> {
                        for (int i = 0; i < 4; i++) furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
                        if (!furnace.isLit()) furnace.ignite();
                        for (int second = 0; second < 60; second++) {
                            if (second % 5 == 0) furnace.pump();
                            furnace.stepSecond();
                        }
                        level.setBlock(at, level.getBlockState(at).setValue(open, true), 3);
                        furnace.castInto(0, level, null, () -> { });
                    }
                    default -> {
                        for (int second = 0; second < 600 && furnace.crucible().molten(furnace.temperature()); second++) furnace.stepSecond();
                    }
                }
                level.setBlock(at, level.getBlockState(at).setValue(open, true), 3);
                com.trtr.scene.CrucibleMenu.open(player, at);
            }));
            plan.add(await("crucible screen", () -> minecraft.screen instanceof com.trtr.scene.client.CrucibleScreen screen && screen.getMenu().version() > 0, 20 * 20));
            plan.add(act("point at the axe mould", () -> {
                if (!stage.equals("raw")) pointAt(minecraft.screen.width / 2 + 120, (minecraft.screen.height - 234) / 2 + 74);
            }));
            plan.add(waitTicks(20));
            plan.addAll(shot("screen_crucible_" + stage + ".png", "screen", "core", array("CrucibleScreen, four pieces of crushed ore: " + stage)));
            plan.add(act("close the crucible", () -> {
                if (minecraft.player != null) minecraft.player.closeContainer();
                pointAt(0, 0);
            }));
            plan.add(waitTicks(5));
        }
    }

    private static void planCircuits(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        record Shown(String name, java.util.function.Supplier<com.trtr.circuit.Board> board, com.trtr.circuit.Trial.Use use) {}
        for (Shown shown : List.of(
                new Shown("crystal", () -> com.trtr.circuit.Examples.crystalSet(50), com.trtr.circuit.Trial.Use.RECEIVER),
                new Shown("reaction", () -> com.trtr.circuit.Examples.reactionSet(0.2), com.trtr.circuit.Trial.Use.RECEIVER),
                new Shown("sender", () -> com.trtr.circuit.Examples.sender(com.trtr.circuit.Examples.receivingValve(), 90), com.trtr.circuit.Trial.Use.TRANSMITTER),
                new Shown("latch", com.trtr.circuit.Examples::latch, com.trtr.circuit.Trial.Use.CONTROL),
                new Shown("flasher", com.trtr.circuit.Examples::flasher, com.trtr.circuit.Trial.Use.CONTROL))) {
            plan.add(onServer("lay out the " + shown.name() + " board", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                BlockPos at = player.blockPosition().above(3);
                player.serverLevel().setBlock(at, com.trtr.circuit.CircuitModule.ELECTRICIAN_BENCH.get().defaultBlockState(), 3);
                if (player.serverLevel().getBlockEntity(at) instanceof com.trtr.circuit.BenchBlockEntity bench) {
                    ItemStack board = new ItemStack(shown.board().get().kind() == com.trtr.circuit.Board.Kind.WOODEN
                            ? com.trtr.circuit.CircuitModule.WOODEN_BOARD.get() : com.trtr.circuit.CircuitModule.CHASSIS_BOARD.get());
                    board.set(com.trtr.circuit.CircuitModule.BOARD.get(), shown.board().get());
                    bench.items.setItem(0, board);
                    player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, who) -> new com.trtr.circuit.BenchMenu(id, inventory, bench),
                            net.minecraft.network.chat.Component.translatable("block.trtr.electrician_bench")));
                }
            }));
            plan.add(await("bench screen", () -> minecraft.screen instanceof com.trtr.circuit.client.BenchScreen, 20 * 20));
            plan.add(waitTicks(5));
            plan.addAll(shot("screen_bench_" + shown.name() + "_wiring.png", "screen", "circuit", array("BenchScreen, " + shown.name() + " board")));
            plan.add(act("try it", () -> {
                if (minecraft.screen instanceof com.trtr.circuit.client.BenchScreen screen) screen.show(false, shown.use());
            }));
            plan.add(waitTicks(40));
            plan.addAll(shot("screen_bench_" + shown.name() + ".png", "screen", "circuit", array("BenchScreen, " + shown.name() + " board on trial")));
        }
        plan.add(act("the page for making parts", () -> {
            if (minecraft.screen instanceof com.trtr.circuit.client.BenchScreen screen) screen.show(true, null);
        }));
        plan.add(waitTicks(5));
        plan.addAll(shot("screen_bench_parts.png", "screen", "circuit", array("BenchScreen, making a coil")));
        plan.add(act("close the bench", () -> {
            if (minecraft.player != null) minecraft.player.closeContainer();
        }));
        for (boolean scope : new boolean[] {false, true}) {
            plan.add(onServer(scope ? "open the oscilloscope" : "open a sender's panel", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                BlockPos at = player.blockPosition().above(3);
                var level = player.serverLevel();
                level.setBlock(at, com.trtr.circuit.CircuitModule.RADIO_TRANSMITTER.get().defaultBlockState(), 3);
                for (int up = 1; up <= 9; up++) level.setBlock(at.above(up), com.trtr.circuit.CircuitModule.AERIAL_WIRE.get().defaultBlockState(), 3);
                for (int along = 1; along <= 12; along++) level.setBlock(at.above(9).west(along), com.trtr.circuit.CircuitModule.AERIAL_WIRE.get().defaultBlockState(), 3);
                level.setBlock(at.east(), com.trtr.circuit.CircuitModule.OSCILLOSCOPE.get().defaultBlockState(), 3);
                if (level.getBlockEntity(at) instanceof com.trtr.circuit.TransmitterBlockEntity sender) {
                    ItemStack board = new ItemStack(com.trtr.circuit.CircuitModule.CHASSIS_BOARD.get());
                    board.set(com.trtr.circuit.CircuitModule.BOARD.get(), com.trtr.circuit.Examples.sender(com.trtr.circuit.Examples.receivingValve(), 90));
                    sender.setBoard(board);
                    sender.setFitting(new ItemStack(com.trtr.circuit.CircuitModule.MORSE_KEY.get()));
                    sender.setCell(new ItemStack(com.trtr.electric.ElectricModule.DRY_CELL.get()));
                    sender.collect(true);
                    if (!scope) com.trtr.circuit.CircuitPayloads.open(player, sender);
                }
                if (scope && level.getBlockEntity(at.east()) instanceof com.trtr.circuit.ScopeBlockEntity tube) {
                    com.trtr.circuit.CircuitPayloads.show(player, at.east(), tube.panel(level.registryAccess()), true);
                }
            }));
            plan.add(waitTicks(60));
            plan.addAll(shot(scope ? "screen_scope.png" : "screen_panel.png", "screen", "circuit", array(scope ? "ScopeScreen on a valve sender" : "PanelScreen of a valve sender")));
            plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        }
        planControl(plan);
    }

    /** 自动控制的两块面板：调节器的趋势图（守着一炉 1300 K），和程序卡上的步序表。 */
    private static void planControl(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        for (boolean program : new boolean[] {false, true}) {
            plan.add(onServer(program ? "open a program card" : "open a controller", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                BlockPos at = player.blockPosition().above(3);
                var level = player.serverLevel();
                BlockPos furnaceAt = at.west();
                level.setBlock(furnaceAt, com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get().defaultBlockState(), 3);
                level.setBlock(at, (program ? com.trtr.control.ControlModule.PROGRAMMABLE_CONTROLLER.get()
                        : com.trtr.control.ControlModule.PROCESS_CONTROLLER.get()).defaultBlockState()
                        .setValue(com.trtr.control.ControlBlock.FACING, net.minecraft.core.Direction.EAST), 3);
                if (level.getBlockEntity(furnaceAt) instanceof com.trtr.electric.ElectricFurnaceBlockEntity furnace) {
                    furnace.setSetpoint(com.trtr.process.ElectricHeat.RESISTANCE_MAX_K);
                    furnace.setOn(true);
                    furnace.supply(1);
                    for (int second = 0; second < 90; second++) furnace.stepSecond();
                }
                if (level.getBlockEntity(at) instanceof com.trtr.control.ProcessControllerBlockEntity controller) {
                    controller.settings(com.trtr.measure.Quantity.TEMPERATURE, 1300, 20, 60, 10, false);
                    for (int second = 0; second < 200; second++) controller.settled(
                            new com.trtr.network.ElectricSettlement.Result(400, 25, 0, 0, 1), 1, 1);
                    com.trtr.control.ControlMenu.open(player, controller);
                }
                if (level.getBlockEntity(at) instanceof com.trtr.control.SequencerBlockEntity sequencer) {
                    sequencer.setQuantity(com.trtr.measure.Quantity.TEMPERATURE);
                    sequencer.load(new com.trtr.control.Program(List.of(
                            new com.trtr.control.Program.Step(0, com.trtr.process.ControlRules.Test.WAIT, 8, 1),
                            new com.trtr.control.Program.Step(0b011, com.trtr.process.ControlRules.Test.ABOVE, 1350, 2),
                            new com.trtr.control.Program.Step(0b011, com.trtr.process.ControlRules.Test.WAIT, 45, 3),
                            new com.trtr.control.Program.Step(0b010, com.trtr.process.ControlRules.Test.BELOW, 1000, 0)))
                            .on(new ItemStack(com.trtr.control.ControlModule.PROGRAM_CARD.get())));
                    sequencer.settled(new com.trtr.network.ElectricSettlement.Result(400, 40, 0, 0, 1), 1, 1);
                    com.trtr.control.ControlMenu.open(player, sequencer);
                }
            }));
            plan.add(waitTicks(40));
            plan.addAll(shot(program ? "screen_program.png" : "screen_controller.png", "screen", "control",
                    array(program ? "ProgramScreen, a four-step batch on a card" : "ControllerScreen holding a furnace at 1300 K")));
            plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        }
        planSignals(plan);
    }

    /** 按着查看键再拍一张：表盘和标尺旁边写出读数。 */
    private static void held(List<Step> plan, String file, String module) {
        plan.add(act("hold the key", () -> com.trtr.scene.client.SceneKeys.hold(true)));
        plan.add(waitTicks(3));
        plan.addAll(shot(file + "_held.png", "screen", module, array(file + ", the inspection key held down")));
        plan.add(act("let it go", () -> com.trtr.scene.client.SceneKeys.hold(false)));
    }

    /** 走线的仪表：长图记录仪、变送器的铭牌（量程写得最长的那一种），和两张叠着看的记录纸。 */
    private static void planSignals(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        for (boolean plate : new boolean[] {false, true}) {
            plan.add(onServer(plate ? "read a transmitter's plate" : "open a chart recorder", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                BlockPos at = player.blockPosition().above(3);
                var level = player.serverLevel();
                if (!plate && !(level.getBlockEntity(at.west()) instanceof com.trtr.electric.ElectricFurnaceBlockEntity)) {
                    level.setBlock(at.west(), com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get().defaultBlockState(), 3);
                    if (level.getBlockEntity(at.west()) instanceof com.trtr.electric.ElectricFurnaceBlockEntity furnace) {
                        furnace.setSetpoint(com.trtr.process.ElectricHeat.RESISTANCE_MAX_K);
                        furnace.setOn(true);
                    }
                }
                level.setBlock(at, (plate ? com.trtr.control.ControlModule.TRANSMITTER.get().defaultBlockState().setValue(com.trtr.control.MountedBlock.FACING, net.minecraft.core.Direction.WEST)
                        : com.trtr.control.ControlModule.CHART_RECORDER.get().defaultBlockState().setValue(com.trtr.control.ControlBlock.FACING, net.minecraft.core.Direction.EAST)), 3);
                if (level.getBlockEntity(at) instanceof com.trtr.control.RecorderBlockEntity recorder && level.getBlockEntity(at.west()) instanceof com.trtr.electric.ElectricFurnaceBlockEntity furnace) {
                    recorder.settings(com.trtr.measure.Quantity.TEMPERATURE, 0, com.trtr.control.RecorderBlockEntity.Feed.LEVEL, 1);
                    for (int second = 0; second < 220; second++) {
                        furnace.supply(second < 120 ? 1 : 0);
                        furnace.stepSecond();
                        recorder.settled(new com.trtr.network.ElectricSettlement.Result(400, 8, 0, 0, 1), 1, 1);
                    }
                    com.trtr.control.ControlMenu.open(player, recorder);
                }
                if (level.getBlockEntity(at) instanceof com.trtr.control.SenderBlockEntity head) {
                    head.dial(com.trtr.measure.Quantity.ENERGY, 3);
                    head.second();
                    com.trtr.control.ControlMenu.open(player, head);
                }
            }));
            plan.add(waitTicks(40));
            plan.addAll(shot(plate ? "screen_transmitter.png" : "screen_recorder.png", "screen", "control",
                    array(plate ? "HeadScreen of a transmitter with the longest scale there is" : "RecorderScreen: a furnace heated and let go")));
            if (plate) held(plan, "screen_transmitter", "control");
            plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        }
        plan.add(onServer("open an actuator on a valve two fifths open", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            BlockPos at = player.blockPosition().above(3);
            var level = player.serverLevel();
            level.setBlock(at.west(), com.trtr.fluid.FluidModule.VALVE.get().defaultBlockState(), 3);
            level.setBlock(at, com.trtr.control.ControlModule.POSITIONER.get().defaultBlockState().setValue(com.trtr.control.ControlBlock.FACING, net.minecraft.core.Direction.EAST), 3);
            if (level.getBlockEntity(at) instanceof com.trtr.control.PositionerBlockEntity actuator && actuator.target() != null) {
                actuator.target().setOpening(.42);
                com.trtr.control.ControlMenu.open(player, actuator);
            }
        }));
        plan.add(await("the actuator's screen", () -> minecraft.screen instanceof com.trtr.control.client.HeadScreen, 20 * 10));
        plan.add(waitTicks(30));
        plan.addAll(shot("screen_actuator.png", "screen", "control", array("HeadScreen of an actuator on a valve two fifths open")));
        held(plan, "screen_actuator", "control");
        plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        planWall(plan);
        plan.add(act("lay one chart over another", () -> com.trtr.control.client.ControlClient.read(strip(1, false), strip(2, true))));
        plan.add(waitTicks(10));
        plan.addAll(shot("screen_chart.png", "screen", "control", array("ChartScreen, yesterday's good shift in red behind today's")));
        plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
    }

    /** 控制屏：表头点开的样子，和出过一次事以后的事件记录仪；还有断开了、正等着电够的减载开关。 */
    private static void planWall(List<Step> plan) {
        Minecraft minecraft = Minecraft.getInstance();
        plan.add(onServer("open a load switch that has let go", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            BlockPos at = player.blockPosition().above(3);
            player.serverLevel().setBlock(at, com.trtr.control.ControlModule.LOAD_SWITCH.get().defaultBlockState(), 3);
            var branch = (com.trtr.control.LoadSwitchBlockEntity) player.serverLevel().getBlockEntity(at);
            for (int second = 0; second < 8; second++) branch.settled(new com.trtr.network.ElectricSettlement.Result(400, 25, 0, 0, 1), 1, 1);
            com.trtr.control.ControlMenu.open(player, branch);
        }));
        plan.add(waitTicks(40));
        plan.addAll(shot("screen_load_switch.png", "screen", "control", array("LoadSwitchScreen open: red and green pointers on a dial, grade plate, reading, knob, button, three-way lever")));
        plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        plan.add(onServer("open a numerical control behind a lathe", server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            BlockPos at = player.blockPosition().above(3);
            var level = player.serverLevel();
            level.setBlock(at.north(), com.trtr.ironworks.IronworksModule.SCREW_LATHE.get().defaultBlockState(), 3);
            level.setBlock(at, com.trtr.control.ControlModule.NUMERIC_CONTROLLER.get().defaultBlockState().setValue(com.trtr.control.ControlBlock.FACING, net.minecraft.core.Direction.SOUTH), 3);
            var cabinet = (com.trtr.control.NumericControllerBlockEntity) level.getBlockEntity(at);
            cabinet.load(new com.trtr.control.Tape(List.of(new com.trtr.control.Tape.Line(com.trtr.ironworks.IronworksModule.STEEL_SHAFT.get(), 12), new com.trtr.control.Tape.Line(com.trtr.ironworks.IronworksModule.TURNED_BUSHING.get(), 24)), 210)
                    .on(new ItemStack(com.trtr.control.ControlModule.PUNCHED_TAPE.get())));
            cabinet.remember(new ItemStack(com.trtr.control.ControlModule.MEMORY_BOARD.get()), new ItemStack(com.trtr.electric.ElectricModule.DRY_CELL.get()));
            cabinet.home();
            for (int second = 0; second < 5; second++) cabinet.settled(new com.trtr.network.ElectricSettlement.Result(4000, 800, 0, 0, 1), 1, 1);
            cabinet.correct(120);
            com.trtr.control.ControlMenu.open(player, cabinet);
        }));
        plan.add(waitTicks(40));
        plan.addAll(shot("screen_numeric.png", "screen", "control", array("NumericScreen: tape on its reels, two blocks with their part icons, offset -0.120, six push buttons")));
        plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        for (boolean events : new boolean[] {false, true}) {
            plan.add(onServer(events ? "open an event recorder after a trip" : "open a panel meter", server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                BlockPos at = player.blockPosition().above(3);
                var level = player.serverLevel();
                var wall = new java.util.ArrayList<com.trtr.electric.ElectricBlockEntity>();
                net.minecraft.world.level.block.Block[] panels = {com.trtr.control.ControlModule.EVENT_RECORDER.get(), com.trtr.control.ControlModule.WALL_METER.get(),
                        com.trtr.control.ControlModule.WALL_LAMP.get(), com.trtr.control.ControlModule.WALL_LAMP.get()};
                for (int k = 0; k < panels.length; k++) {
                    level.setBlock(at.south(k), panels[k].defaultBlockState().setValue(com.trtr.control.WallBlock.FACING, net.minecraft.core.Direction.EAST), 3);
                    wall.add((com.trtr.electric.ElectricBlockEntity) level.getBlockEntity(at.south(k)));
                }
                com.trtr.control.WallMeterBlockEntity meter = (com.trtr.control.WallMeterBlockEntity) wall.get(1);
                meter.settings(com.trtr.measure.Quantity.LEVEL, 0);
                meter.limits(0.3, 0.85);
                level.setBlock(at.south().west(), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL).defaultBlockState(), 3);
                com.trtr.fluid.VesselBlockEntity tank = (com.trtr.fluid.VesselBlockEntity) level.getBlockEntity(at.south().west());
                tank.fill(com.trtr.chem.Solution.water(0.7 * tank.freeMb()));
                com.trtr.control.EventRecorderBlockEntity recorder = (com.trtr.control.EventRecorderBlockEntity) wall.get(0);
                for (int second = 0; second < 8; second++) for (var panel : wall) panel.settled(new com.trtr.network.ElectricSettlement.Result(400, 25, 0, 0, 1), 1, 1);
                if (events) {
                    level.setBlock(at.south(2).west(), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                    tank.drain(0.6 * tank.volumeMb());
                    for (int second = 0; second < 8; second++) for (var panel : wall) panel.settled(new com.trtr.network.ElectricSettlement.Result(400, 25, 0, 0, 1), 1, 1);
                }
                com.trtr.control.ControlMenu.open(player, events ? recorder : meter);
            }));
            plan.add(waitTicks(40));
            plan.addAll(shot(events ? "screen_events.png" : "screen_wall_meter.png", "screen", "control",
                    array(events ? "EventsScreen: a lamp went first, the level after it" : "MeterScreen with both alarm pointers set")));
            plan.add(act("close it", () -> minecraft.setScreen(HOLD)));
        }
    }

    private static com.trtr.control.Chart strip(int day, boolean good) {
        StringBuilder pen = new StringBuilder();
        for (int k = 0; k < 240; k++) pen.append(k < 12 || !good && k > 150 && k < 175 ? ' ' : (char) ('!' + Math.round(50 + 20 * Math.sin(k / 9.0) - (good || k < 120 ? 0 : (k - 120) / 4.0))));
        return new com.trtr.control.Chart(com.trtr.measure.Quantity.PRESSURE, 0, 1000, good ? Double.NaN : 500, 10, pen.toString(), "",
                new com.trtr.process.NotebookData.Stamp(day * 24_000L, "minecraft:overworld", 120, 64, -30, "block.trtr.iron_boiler", 0));
    }

    private ClientCheck() {}

    private static com.trtr.process.ChargeSheetRules.Op sheetStep(int second, String kind, String item, int used) {
        return new com.trtr.process.ChargeSheetRules.Op(second, com.trtr.process.ChargeSheetRules.Kind.valueOf(kind), item, "up", false, used);
    }
}
