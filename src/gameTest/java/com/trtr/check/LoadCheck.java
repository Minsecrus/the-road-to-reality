package com.trtr.check;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TestPlayers;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.network.NetworkNodeBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.power.WheelBlock;
import com.trtr.process.CivLedger;
import com.trtr.process.WatchRules;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * 量一座厂子要服务器花多少。只在 {@code -Dtrtr.loadCheck=<场景>} 的专用服务器上运行，
 * 自己搭场景、自己跑、自己写报告（{@code load-report.txt}），跑完就停。玩的时候什么也不做。
 *
 * <p>场景：
 * <ul>
 *   <li>{@code watch}：先空跑一段作底，再依次立 1、3、5 口值班钟，每口钟旁边一片在转的机器。
 *       钟的那一片按游戏规则 {@code trtrWatchRadius} 展开，默认 9，即一口钟 19×19 = 361 个区块。</li>
 *   <li>{@code lines}：一根机械轴上挂 50 台机器，一条电网上挂 50 盏灯，量 {@code NetworkType} 一次结算整网的代价。</li>
 * </ul>
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LoadCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String SCENARIO = System.getProperty("trtr.loadCheck", "");
    /** 每一段量多少游戏分钟。 */
    private static final int MINUTES = Integer.getInteger("trtr.loadCheck.minutes", 3);
    /** 两口钟之间隔多少格：一片 19×19 区块是 304 格，隔开免得重叠。 */
    private static final int SPACING = 1024;

    private static volatile int exitCode = -1;
    private static LoadSampler sampler;
    private static ServerPlayer player;
    private static final List<BlockPos> posts = new ArrayList<>();
    private static final Deque<Step> plan = new ArrayDeque<>();
    private static Step step;
    private static long until;

    /** 一段测量：名字、开始前做什么、至多量多少分钟、满足了就提前进入下一段的条件（没有就是 null）。 */
    private record Step(String name, Runnable before, int minutes, java.util.function.BooleanSupplier until) {
        Step(String name, Runnable before, int minutes) {
            this(name, before, minutes, null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStarted(ServerStartedEvent event) {
        if (SCENARIO.isEmpty()) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        GameRules rules = server.getGameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, server);
        rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, server);
        rules.getRule(SettlerModule.RULE_WATCH_RADIUS).set(WatchRules.DEFAULT_RADIUS, server);
        server.setDifficulty(Difficulty.PEACEFUL, true);
        level.setDayTime(1000); // the day watch, and it stays the day watch
        level.setWeatherParameters(1_000_000, 0, false, false);
        Civilization.set(server, CivLedger.SERVER, Milestone.ELECTROLYSIS.level());

        sampler = LoadSampler.current(); // LoadSampler 自己在开服时装上了
        player = TestPlayers.mock(level);
        player.setNoGravity(true);
        LOGGER.info("TRTR load check: scenario {}, {} minutes a step", SCENARIO, MINUTES);
        if (SCENARIO.equals("watch")) planWatch(level);
        else if (SCENARIO.equals("lines")) planLines(level);
        else {
            LOGGER.error("TRTR load check: no such scenario {}", SCENARIO);
            exitCode = 2;
            return;
        }
        // One sprint for the whole run: ticks come back to back, so the time a tick takes is the work it does.
        int ticks = 1200 * plan.stream().mapToInt(Step::minutes).sum() + 1200;
        server.tickRateManager().requestGameToSprint(ticks);
        advance(level);
    }

    // ---- the plans

    private static void planWatch(ServerLevel level) {
        BlockPos spawn = ground(level, new BlockPos(0, 0, 0));
        teleport(level, spawn.above(2));
        floor(level, spawn, 7);
        plan.add(new Step("idle", () -> {}, 1));
        for (int n = 1; n <= 5; n++) {
            final int clocks = n;
            // A watch is stood by the men themselves, so the owner has to be at that clock once for them to enrol.
            // Only then does the square keep itself open with nobody there, which is the thing being measured.
            plan.add(new Step("standing " + clocks, () -> clocks(level, clocks), 10, () -> standing(level, clocks)));
            if (clocks % 2 == 0) continue;
            // Back home, and the square's chunks are generated the first time it opens: let that settle first.
            plan.add(new Step("clocks=" + clocks + " warming", () -> teleport(level, spawn.above(2)), 2));
            plan.add(new Step("clocks=" + clocks, () -> {}, MINUTES));
        }
    }

    private static void planLines(ServerLevel level) {
        BlockPos base = ground(level, new BlockPos(0, 0, 0));
        teleport(level, base.above(8));
        plan.add(new Step("idle", () -> {}, 1));
        plan.add(new Step("shaft=50", () -> shaftLine(level, base.offset(0, 0, 8), 50), MINUTES));
        plan.add(new Step("electric=50", () -> electricLine(level, base.offset(0, 0, -8), 50), MINUTES));
    }

    // ---- the scenes

    /** Stands clocks until there are `count` of them, each with its own crew, bunks and a working rig. */
    private static void clocks(ServerLevel level, int count) {
        while (posts.size() < count) {
            BlockPos post = ground(level, new BlockPos(SPACING * (posts.size() + 1), 0, 0));
            floor(level, post, 8);
            level.setBlockAndUpdate(post, SettlerModule.WATCHMAN_CLOCK.get().defaultBlockState());
            for (int z = -3; z <= 3; z += 6) {
                BlockPos foot = post.offset(-4, 0, z);
                BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
                level.setBlockAndUpdate(foot.east().above(2), Blocks.OAK_PLANKS.defaultBlockState());
                level.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), Block.UPDATE_CLIENTS);
                level.setBlock(foot.east(), bed.setValue(BedBlock.PART, BedPart.HEAD), Block.UPDATE_CLIENTS);
            }
            // Its own store, so that the men are fed and paid where they stand: a new settler is sent walking to
            // his settlement's centre, and a works a thousand blocks from home would be deserted before the first round.
            level.setBlockAndUpdate(post.east(3), Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(post.east(2), SettlerModule.STORAGE_FLAG.get().defaultBlockState());
            stock(level, post.east(3), new ItemStack(Items.BREAD, 64), new ItemStack(Items.BREAD, 64),
                    new ItemStack(SettlerModule.COIN.get(), 64), new ItemStack(SettlerModule.COIN.get(), 64));
            // A settlement of its own: a new settler walks to the middle of his settlement, and off the clock if that is elsewhere.
            Settlement works = Settlements.found(level, post, player.getUUID());
            works.setRadius(2);
            // A rig that keeps working on its own: a battery feeding four lamps, and a wheel turning four machines.
            electricLine(level, post.offset(3, 0, 3), 4);
            shaftLine(level, post.offset(-6, 0, 6), 4);
            for (int i = 0; i < 2; i++) {
                Settlements.spawnSettler(level, works, post.offset(2, 0, 1 + i)).assign(Professions.WATCHMAN, post);
            }
            posts.add(post);
            teleport(level, post.above(2)); // the men only act where the world is running
        }
    }

    /** A battery and `count` lamps on one busbar: one electric network with count + 2 nodes. */
    private static void electricLine(ServerLevel level, BlockPos base, int count) {
        join(level, base, ElectricModule.LEAD_ACID_BATTERY.get());
        for (int i = 1; i <= count; i++) {
            join(level, base.east(i), ElectricModule.BUSBAR.get());
            join(level, base.east(i).above(), ElectricModule.INCANDESCENT_LAMP.get());
        }
        if (level.getBlockEntity(base) instanceof BatteryBlockEntity battery) {
            battery.fill();
            battery.setStoredJoules(battery.capacityJoules());
        }
    }

    /** An overshot wheel and `count` powered bellows on one shaft: one mechanical network. */
    private static void shaftLine(ServerLevel level, BlockPos base, int count) {
        for (int i = 0; i < 2; i++) {
            join(level, base.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z));
        }
        // The launder the water runs in, walled so that it cannot spread over the shaft line and wash it away.
        for (int i = 0; i < 9; i++) {
            BlockPos lip = base.above(2).east(i);
            for (Direction side : List.of(Direction.NORTH, Direction.SOUTH, Direction.UP)) {
                level.setBlockAndUpdate(lip.relative(side), Blocks.STONE.defaultBlockState());
            }
            if (i > 0) level.setBlockAndUpdate(lip.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(lip, i == 8 ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
        }
        com.trtr.water.Waters.openSpring(level, base.above(2), 400_000);
        // Camshafts, not plain shafts: a machine takes its drive from a cam, so this is one network, not fifty.
        for (int i = 1; i <= count; i++) {
            join(level, base.north(i), PowerModule.CAMSHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
            join(level, base.north(i).west(), PowerModule.POWERED_BELLOWS.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.WEST));
            level.setBlockAndUpdate(base.north(i).west(2), TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState());
        }
    }

    /** Every clock stood up to now has somebody on duty. */
    private static boolean standing(ServerLevel level, int clocks) {
        if (posts.size() < clocks) return false;
        for (BlockPos post : posts) {
            if (watchAt(level, post) == null || watchAt(level, post).onDuty() == null) return false;
        }
        return true;
    }

    private static com.trtr.settler.Watch watchAt(ServerLevel level, BlockPos post) {
        for (Settlement settlement : SettlementData.get(level).all()) {
            com.trtr.settler.Watch watch = settlement.watch(post);
            if (watch != null) return watch;
        }
        return null;
    }

    private static void join(ServerLevel level, BlockPos pos, Block block) {
        join(level, pos, block.defaultBlockState());
    }

    /** Put the block down and let its node join its network at once, as the game tests do. */
    private static void join(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        Object entity = level.getBlockEntity(pos);
        if (entity instanceof NetworkNodeBlockEntity<?, ?> node) node.ensureJoined();
        if (entity instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
    }

    // ---- the run

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (SCENARIO.isEmpty() || exitCode >= 0 || step == null) return;
        ServerLevel level = event.getServer().overworld();
        boolean done = step.until() != null && step.until().getAsBoolean();
        if (level.getGameTime() < until && !done) return;
        record(level);
        advance(level);
    }

    private static void advance(ServerLevel level) {
        if (plan.isEmpty()) {
            finish(level);
            return;
        }
        step = plan.poll();
        try {
            step.before().run();
        } catch (RuntimeException error) {
            LOGGER.error("TRTR load check: could not build {}", step.name(), error);
        }
        if (sampler != null) sampler.phase(step.name());
        until = level.getGameTime() + 1200L * step.minutes();
        LOGGER.info("TRTR load check: {} for {} game minutes", step.name(), step.minutes());
    }

    /** What the world looked like at the end of a step: size, heap, how long a save takes, who is on watch. */
    private static void record(ServerLevel level) {
        if (sampler == null) return;
        sampler.note("SIZE\t" + step.name() + "\t" + LoadSampler.worldSize(level));
        sampler.note("SAVE\t" + step.name() + "\t" + LoadSampler.saveMs(level.getServer()) + " ms");
        for (BlockPos post : posts) {
            com.trtr.settler.Watch watch = watchAt(level, post);
            sampler.note("WATCH\t" + step.name() + "\t" + post.toShortString()
                    + (watch == null ? " no watch at all"
                            : watch.onDuty() == null ? " nobody: " + watch.why() : " on duty")
                    + ", square running: " + level.isPositionEntityTicking(post));
        }
    }

    private static void finish(ServerLevel level) {
        step = null;
        if (sampler != null) sampler.note("POSTS\t" + posts.size()); // 报告由 LoadSampler 在关服前写

        exitCode = 0;
        LOGGER.info("TRTR load check done");
        level.getServer().halt(false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStopped(ServerStoppedEvent event) {
        if (SCENARIO.isEmpty()) return;
        int code = exitCode < 0 ? 2 : exitCode;
        System.out.println("TRTR load check: exit " + code);
        System.out.flush();
        System.err.flush();
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(code);
    }

    // ---- helpers

    private static BlockPos ground(ServerLevel level, BlockPos at) {
        level.getChunk(at); // generate it first: getHeight on a chunk that is not there answers the bottom of the world
        return new BlockPos(at.getX(), level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()), at.getZ());
    }

    private static void floor(ServerLevel level, BlockPos centre, int reach) {
        BlockPos.betweenClosed(centre.offset(-reach, -1, -reach), centre.offset(reach, -1, reach))
                .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        BlockPos.betweenClosed(centre.offset(-reach, 0, -reach), centre.offset(reach, 3, reach))
                .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
    }

    private static void teleport(ServerLevel level, BlockPos pos) {
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        level.getChunkSource().move(player);
    }

    private static void stock(ServerLevel level, BlockPos chest, ItemStack... stacks) {
        if (!(level.getBlockEntity(chest) instanceof ChestBlockEntity container)) return;
        int slot = 0;
        for (ItemStack stack : stacks) container.setItem(slot++, stack);
    }

    private LoadCheck() {}
}
