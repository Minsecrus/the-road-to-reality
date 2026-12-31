package com.trtr.showcase;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Headless generation and upkeep of the exhibition save (Gradle task {@code buildShowcaseWorld}, docs/035). Only active
 * with {@code -Dtrtr.showcase.headless=true} on a dedicated server: builds the exhibition in a new world, or updates
 * the one the world already has at its remembered origin, optionally keeps the world running for a number of game
 * minutes with every plot loaded (the soak run) and reports rigs that changed, then saves and stops the server.
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ShowcaseHeadless {
    private static final boolean ACTIVE = Boolean.getBoolean("trtr.showcase.headless");
    private static final int SOAK_MINUTES = Integer.getInteger("trtr.showcase.soakMinutes", 0);
    /** Rebuild every hall at the remembered origin, not only those whose registered content changed. */
    private static final boolean REBUILD = Boolean.getBoolean("trtr.showcase.rebuild");
    /** Throwaway run: trigger every hazard exhibit as a visitor would, let the world run, report what happened. */
    private static final boolean HAZARDS = Boolean.getBoolean("trtr.showcase.hazards");
    private static boolean armed;
    /** "running" or "fixed": switch the day cycle and the weather of the world on or off before doing anything else. */
    private static final String CLOCK = System.getProperty("trtr.showcase.clock", "").isEmpty() ? null : System.getProperty("trtr.showcase.clock");
    private static final String LEVEL_NAME = "TRTR Showcase";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile int exitCode = -1;
    private static long soakUntil = -1;
    private static long builtAt;
    private static Showcase.Report built;
    private static final List<String> lines = new ArrayList<>();
    /** What was burning and turning a few seconds after the build, to compare with the end of the soak. */
    private static java.util.Map<String, int[]> before;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStarted(ServerStartedEvent event) {
        if (!ACTIVE) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        if (CLOCK != null) ShowcaseCommands.clock(server, CLOCK.equals("running"));
        ShowcaseData data = ShowcaseData.get(level);
        boolean fresh = data.origin() == null;
        BlockPos origin = fresh ? new BlockPos(0, level.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0), 0) : data.origin();
        if (fresh) {
            // Only when the world is new: later runs keep whatever the owner has set since.
            level.setDefaultSpawnPos(origin.offset(-5, 0, 0), -90.0F);
            GameRules rules = server.getGameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, server);
            rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, server);
            server.setDifficulty(Difficulty.PEACEFUL, true);
            level.setDayTime(6000);
            level.setWeatherParameters(1_000_000, 0, false, false);
            allowCommands(server);
            // Everything is on show, so everything is unlocked: trader stock, professions and loot follow this level.
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, com.trtr.civ.Milestone.ELECTROLYSIS.level());
        }
        LOGGER.info("TRTR showcase: {} the exhibition at {}", fresh ? "building" : "updating", origin.toShortString());
        Showcase.start(level, origin, fresh || REBUILD ? Showcase.Mode.BUILD : Showcase.Mode.UPDATE, null, true, report -> {
            built = report;
            builtAt = level.getGameTime();
            soakUntil = level.getGameTime() + SOAK_MINUTES * 1200L;
            if (SOAK_MINUTES > 0) server.tickRateManager().requestGameToSprint(SOAK_MINUTES * 1200);
        });
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (!ACTIVE || built == null || exitCode >= 0) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        if (before == null && level.getGameTime() >= builtAt + 100) before = Showcase.activity(level);
        if (HAZARDS && !armed && level.getGameTime() >= builtAt + 60) {
            armed = true;
            ShowcaseHazards.arm(level);
            ShowcaseHazards.light(level);
        }
        if (HAZARDS && armed && level.getGameTime() % 1200 == 0) ShowcaseHazards.tend(level);
        if (HAZARDS && armed && level.getGameTime() % 200 == 0) ShowcaseHazards.work(level);
        if (level.getGameTime() < Math.max(soakUntil, builtAt + 120)) return;
        List<String> audit = Showcase.audit(level);
        lines.add("halls rebuilt: " + built.rebuilt);
        lines.add("blocks " + built.blocks + ", state samples " + built.samples + ", items " + built.items + ", rigs " + built.rigs);
        lines.add("exhibited ids: " + ShowcaseData.get(level).exhibited().size());
        built.halls.forEach((hall, counts) -> lines.add("HALL " + (hall.ordinal() + 1) + " " + hall.key() + ": blocks " + counts[0]
                + ", state samples " + counts[1] + ", items " + counts[2] + ", rigs " + counts[3]));
        lines.add("soak minutes: " + SOAK_MINUTES + " (game time " + level.getGameTime() + ")");
        if (before == null) before = Showcase.activity(level);
        Showcase.activity(level).forEach((rig, now) -> {
            int[] then = before.getOrDefault(rig, new int[2]);
            if (now[0] + now[1] + then[0] + then[1] == 0) return;
            String verdict = SOAK_MINUTES > 0 && now[0] + now[1] == 0 ? "STOPPED " : "ACTIVE ";
            lines.add(verdict + rig + ": lit " + then[0] + " -> " + now[0] + ", running " + then[1] + " -> " + now[1]);
        });
        built.problems.forEach(problem -> lines.add("BUILD PROBLEM " + problem));
        audit.forEach(problem -> lines.add("RIG CHANGED " + problem));
        if (HAZARDS) lines.addAll(ShowcaseHazards.verdicts(level));
        lines.addAll(ShowcaseChecks.read(level));
        lines.forEach(line -> LOGGER.info("TRTR showcase report: {}", line));
        Showcase.stores(level).forEach(line -> lines.add("STORE " + line));
        Showcase.statuses(level).forEach(line -> lines.add("STATUS " + line));
        for (var settlement : com.trtr.settler.SettlementData.get(level).all()) {
            java.util.Map<String, Integer> store = new java.util.TreeMap<>();
            for (BlockPos flag : settlement.storageFlags()) {
                for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                    if (level.getBlockEntity(flag.relative(side)) instanceof net.minecraft.world.Container chest) {
                        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                            var stack = chest.getItem(slot);
                            if (!stack.isEmpty()) store.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), stack.getCount(), Integer::sum);
                        }
                    }
                }
            }
            lines.add("SETTLEMENT at " + settlement.center().toShortString() + ": population " + settlement.population() + ", store " + store);
        }
        for (var settler : level.getEntitiesOfClass(com.trtr.settler.SettlerEntity.class, Showcase.bounds(ShowcaseData.get(level).origin()))) {
            int carried = 0;
            for (int slot = 0; slot < settler.inventory().getContainerSize(); slot++) carried += settler.inventory().getItem(slot).getCount();
            lines.add("SETTLER " + (settler.isTrader() ? "trader" : settler.profession() == null ? "idle" : settler.profession().id())
                    + " at " + settler.blockPosition().toShortString()
                    + (settler.workstation() == null ? "" : ", station " + settler.workstation().toShortString()) + ", carrying " + carried
                    + (com.trtr.settler.Profession.reported(settler).isEmpty() ? "" : ", says: " + net.minecraft.network.chat.Component.translatable(com.trtr.settler.Profession.reported(settler)).getString()));
        }
        try {
            Files.write(Path.of("showcase-report.txt"), lines, StandardCharsets.UTF_8);
        } catch (Exception error) {
            LOGGER.warn("TRTR showcase: could not write the report", error);
        }
        Showcase.release();
        exitCode = 0;
        LOGGER.info("TRTR showcase world ready");
        server.halt(false);
    }

    /** The save is meant to be opened in single player with the showcase commands available. */
    private static void allowCommands(MinecraftServer server) {
        try {
            if (server.getWorldData() instanceof PrimaryLevelData data) {
                Field field = PrimaryLevelData.class.getDeclaredField("settings");
                field.setAccessible(true);
                LevelSettings old = (LevelSettings) field.get(data);
                field.set(data, new LevelSettings(LEVEL_NAME, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, old.gameRules(),
                        old.getDataConfiguration()));
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOGGER.warn("TRTR showcase: could not switch commands on in level.dat", error);
        }
    }

    /** After the save is written: end the process directly (System.exit and the server's shutdown hook wait on each other). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStopped(ServerStoppedEvent event) {
        if (!ACTIVE) return;
        int code = exitCode < 0 ? 2 : exitCode;
        System.out.println("TRTR showcase: exit " + code);
        System.out.flush();
        System.err.flush();
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(code);
    }

    private ShowcaseHeadless() {}
}
