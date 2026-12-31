package com.trtr.mineworks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import com.trtr.chem.Heat;
import com.trtr.chem.MineSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.process.GasRules;
import com.trtr.process.MineAir;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * 井下空气（docs/019「通风」）。每个连通的井下空间记一份氧气亏空；CO、CO₂、瓦斯的量交给流体模块的
 * {@link Atmosphere}：封死的空间就是它的密闭空间，有开口的空间由这里经 Atmosphere 的转交接口接住。
 * 读浓度一律走 {@link Atmosphere#concentration}，所以毒性、传感器对两种空间一视同仁。
 * <p>
 * 空间只在玩家所在处建立（或由 {@link #spaceAt} 指定），洪泛上限 4096 格，每 5 秒重扫一次，状态只在内存里。
 * 井下 = 头顶有遮挡的格子；洪泛碰到露天的格子就记一个开口，不往外走。四壁多半不是岩土的空间算房屋，不记账。
 */
public final class MineAtmosphere {
    public static final int RESCAN_TICKS = Atmosphere.RESCAN_TICKS;
    private static final int MAX_SPACES = 32;
    private static final int IDLE_TICKS = 6000;
    private static final int ACTIVE_TICKS = 200;
    private static final int MAX_MOUTHS = 128;
    private static final int MAX_SHAFT_COLUMNS = 16;
    private static final int SCANS_PER_SECOND = 2;

    /** 一个连通的井下空间。 */
    public static final class Space {
        private final ServerLevel level;
        private LongOpenHashSet cells = new LongOpenHashSet();
        private int minY;
        private int[] layers = new int[0];
        private BlockPos seed;
        private long scannedAt;
        private long usedAt;
        private long occupiedAt = Long.MIN_VALUE / 2;
        private double deficit;
        private Mixture gas = Mixture.empty(Heat.AMBIENT_K);
        private List<BlockPos> flames = List.of();
        private List<BlockPos> largeFlames = List.of();
        private List<BlockPos> lamps = List.of();
        private List<BlockPos> birds = List.of();
        private List<BlockPos> fans = List.of();
        private boolean furnace;
        private int firedampFaces;
        private int uraniumFaces;
        /** 氡，kBq/m³；NaN：刚建的空间，按攒了很久算。 */
        private double radon = Double.NaN;
        private int openings;
        private int heightDifference;
        private double swept = 1;
        private int animals;
        private int explosions;
        private int seconds;

        private Space(ServerLevel level) {
            this.level = level;
        }

        public int volume() {
            return cells.size();
        }

        public boolean contains(BlockPos pos) {
            return cells.contains(pos.asLong());
        }

        /** 通地表的开口数。 */
        public int openings() {
            return openings;
        }

        public int heightDifference() {
            return heightDifference;
        }

        /** 风流扫到的格子占空间的比例。 */
        public double swept() {
            return swept;
        }

        /** 冒瓦斯的煤面数。 */
        public int firedampFaces() {
            return firedampFaces;
        }

        /** 扫到的明火数（火把、灯、营火、通风炉）。 */
        public int flames() {
            return flames.size() + largeFlames.size();
        }

        public int explosions() {
            return explosions;
        }

        public double methaneFraction() {
            return MineAir.fraction(Atmosphere.concentration(level, seed, MineSubstances.METHANE));
        }

        public double oxygenFraction() {
            return MineAir.oxygenFraction(deficit, cells.size(), methaneFraction());
        }

        /** 此刻每分钟换掉的空气比例。 */
        public double exchangePerMinute() {
            return MineAir.exchangePerMinute(openings, heightDifference, swept, furnace, fanRatio());
        }

        private double fanRatio() {
            double best = 0;
            for (BlockPos fan : fans) {
                if (level.isLoaded(fan) && level.getBlockEntity(fan) instanceof MineBlockEntities.FanBlockEntity entity) {
                    best = Math.max(best, entity.blowing());
                }
            }
            return best;
        }

        /** 这个空间过一秒（测试用；平时由 {@link MineAtmosphere#step} 调）。 */
        public void step() {
            stepSpace(level, this, level.getGameTime());
        }

        /** 立刻重扫。空间不成立了（挖通成大洞、种子被堵）返回 false。 */
        public boolean rescan() {
            return MineAtmosphere.rescan(level, this);
        }
    }

    private static final class State {
        final List<Space> spaces = new ArrayList<>();
        final Map<UUID, Long> lastScan = new HashMap<>();
    }

    private static final List<Substance> MINE_GASES = List.of(MineSubstances.METHANE, TRTRSubstances.CARBON_MONOXIDE,
            TRTRSubstances.CARBON_DIOXIDE);
    private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();
    private static boolean exploding;

    private static State state(ServerLevel level) {
        return STATES.computeIfAbsent(level, key -> new State());
    }

    public static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(MineWorksModule.RULE_MINE_ATMOSPHERE);
    }

    // ---- 查询

    /** pos 所在的井下空间；没有就地建立一个。不在井下、围不住、是房屋时返回 null。 */
    public static Space spaceAt(ServerLevel level, BlockPos pos) {
        State state = state(level);
        Space space = find(state, pos);
        if (space == null) {
            space = new Space(level);
            if (!scan(level, pos, space)) return null;
            state.spaces.add(space);
            trim(state);
        }
        space.usedAt = level.getGameTime();
        return space;
    }

    /** 已经记着的空间；不新建。 */
    public static Space existing(ServerLevel level, BlockPos pos) {
        State state = STATES.get(level);
        return state == null ? null : find(state, pos);
    }

    private static Space find(State state, BlockPos pos) {
        long key = pos.asLong();
        for (Space space : state.spaces) {
            if (space.cells.contains(key)) return space;
        }
        return null;
    }

    /** pos 处的含氧比例；不在记着的井下空间里就是新鲜空气。 */
    public static double oxygenAt(ServerLevel level, BlockPos pos) {
        Space space = existing(level, pos);
        return space == null ? MineAir.FRESH_OXYGEN
                : MineAir.oxygenFraction(space.deficit, space.cells.size(), methaneAt(level, pos));
    }

    public static double methaneAt(ServerLevel level, BlockPos pos) {
        return MineAir.fraction(Atmosphere.concentration(level, pos, MineSubstances.METHANE));
    }

    /** pos 处空气里的氡，kBq/m³（com.trtr.radiation 按它算吸进去的剂量）。 */
    public static double radonAt(ServerLevel level, BlockPos pos) {
        Space space = existing(level, pos);
        return space == null || Double.isNaN(space.radon) ? 0 : space.radon;
    }

    /** 明火的大小：0 不是，1 小火焰（火把、灯、蜡烛），2 大火（营火、柴堆、通风炉）。 */
    public static int flame(BlockState state) {
        if (state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) return 0;
        if (state.is(MineWorksModule.LARGE_FLAMES) || RockBreak.isHeatSource(state)) return 2;
        return state.is(MineWorksModule.OPEN_FLAMES) ? 1 : 0;
    }

    // ---- 与 Atmosphere 的接口

    /** Atmosphere 的转交：气体放在记着的井下空间里就由这个空间收下。 */
    static boolean intercept(ServerLevel level, BlockPos pos, Mixture gas) {
        Space space = existing(level, pos);
        if (space == null || !enabled(level)) return false;
        space.gas = space.gas.plusAll(gas);
        return true;
    }

    static double concentration(ServerLevel level, BlockPos pos, Substance substance) {
        State state = STATES.get(level);
        if (state == null) return 0;
        double total = 0;
        long key = pos.asLong();
        for (Space space : state.spaces) {
            if (!space.gas.isEmpty() && space.cells.contains(key)) {
                total += GasRules.roomConcentration(space.gas.amountOf(substance), space.layers, pos.getY() - space.minY,
                        GasRules.isHeavy(substance));
            }
        }
        return total;
    }

    /** 往空间里放气：封死的交给 Atmosphere 的密闭空间，有开口的自己记。 */
    private static void release(ServerLevel level, Space space, Substance substance, double mol) {
        if (mol <= 0) return;
        if (space.openings > 0) {
            space.gas = space.gas.plus(substance, mol);
        } else {
            Atmosphere.release(level, space.seed, substance, mol);
        }
    }

    private static double amount(ServerLevel level, Space space, Substance substance) {
        return space.gas.amountOf(substance) + Atmosphere.amountIn(level, space.seed, substance);
    }

    private static void remove(ServerLevel level, Space space, Substance substance, double mol) {
        double mine = Math.min(mol, space.gas.amountOf(substance));
        if (mine > 0) space.gas = space.gas.plus(substance, -mine);
        if (mol - mine > 0) Atmosphere.take(level, space.seed, substance, mol - mine);
    }

    // ---- 洪泛

    private static boolean passable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.isAir() || (state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty());
    }

    /** 露天：头顶没有任何遮挡。 */
    public static boolean outside(ServerLevel level, BlockPos pos) {
        return pos.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
    }

    private static boolean ground(BlockState state) {
        return RockBreak.isNaturalRock(state) || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)
                || state.is(MineWorksModule.FIREDAMP_SOURCE) || state.is(RockBreakModule.RUBBLE.get())
                || state.is(MineWorksModule.WASTE_ROCK.get());
    }

    /** 从 seed 洪泛并填好 space；不成立返回 false（space 不变）。 */
    private static boolean scan(ServerLevel level, BlockPos seed, Space space) {
        if (!level.isLoaded(seed) || !passable(level, seed, level.getBlockState(seed)) || outside(level, seed)) return false;
        LongOpenHashSet cells = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> flames = new LinkedHashSet<>();
        Set<BlockPos> large = new LinkedHashSet<>();
        Set<BlockPos> fans = new LinkedHashSet<>();
        List<BlockPos> lamps = new ArrayList<>();
        List<BlockPos> birds = new ArrayList<>();
        Map<BlockPos, BlockPos> mouths = new LinkedHashMap<>();
        int boundary = 0;
        int earth = 0;
        int faces = 0;
        int uranium = 0;
        boolean furnace = false;
        seed = seed.immutable();
        cells.add(seed.asLong());
        queue.add(seed);
        note(level.getBlockState(seed), seed, flames, lamps, birds);
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = cell.relative(direction);
                if (cells.contains(next.asLong())) continue;
                if (level.isOutsideBuildHeight(next) || !level.isLoaded(next)) return false;
                BlockState state = level.getBlockState(next);
                if (passable(level, next, state)) {
                    if (outside(level, next)) {
                        mouths.putIfAbsent(next, cell);
                        continue;
                    }
                    if (cells.size() >= MineAir.SPACE_LIMIT) return false;
                    cells.add(next.asLong());
                    queue.add(next);
                    note(state, next, flames, lamps, birds);
                } else {
                    boundary++;
                    if (ground(state)) earth++;
                    if (state.is(MineWorksModule.FIREDAMP_SOURCE)) faces++;
                    if (state.is(com.trtr.radiation.RadiationField.URANIUM_ORES)) uranium++;
                    int flame = flame(state);
                    if (flame == 2) {
                        large.add(next);
                        if (state.is(MineWorksModule.VENTILATION_FURNACE.get())) furnace = true;
                    } else if (flame == 1) {
                        flames.add(next);
                    }
                    if (state.is(MineWorksModule.MINE_FAN.get())) fans.add(next);
                }
            }
        }
        if (boundary > 0 && earth * 2 < boundary) return false; // a house, not a mine

        space.cells = cells;
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (long cell : cells) {
            int y = BlockPos.getY(cell);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        space.minY = low;
        space.layers = new int[high - low + 1];
        for (long cell : cells) space.layers[BlockPos.getY(cell) - low]++;
        space.seed = seed;
        space.scannedAt = level.getGameTime();
        space.flames = List.copyOf(flames);
        space.largeFlames = List.copyOf(large);
        space.lamps = lamps;
        space.birds = birds;
        space.fans = List.copyOf(fans);
        space.furnace = furnace;
        space.firedampFaces = faces;
        space.uraniumFaces = uranium;
        measureOpenings(level, space, mouths);
        space.animals = cells.size() < 8 ? 0 : level.getEntitiesOfClass(Animal.class,
                new AABB(seed).inflate(48), animal -> cells.contains(animal.blockPosition().asLong())).size();
        if (space.openings > 0) {
            // opened up: what Atmosphere held as a sealed pocket is now this space's to ventilate
            for (Substance substance : MINE_GASES) {
                double held = Atmosphere.take(level, seed, substance, Double.MAX_VALUE);
                if (held > 0) space.gas = space.gas.plus(substance, held);
            }
        } else if (!space.gas.isEmpty()) {
            // sealed off: the gas now belongs to Atmosphere's sealed pocket (it comes back through intercept if not)
            Mixture gas = space.gas;
            space.gas = Mixture.empty(Heat.AMBIENT_K);
            Atmosphere.release(level, seed, gas);
        }
        return true;
    }

    private static void note(BlockState state, BlockPos pos, Set<BlockPos> flames, List<BlockPos> lamps, List<BlockPos> birds) {
        if (state.isAir()) return;
        if (state.is(MineWorksModule.SAFETY_LAMP.get())) {
            lamps.add(pos);
        } else if (state.is(MineWorksModule.CAGED_BIRD.get())) {
            birds.add(pos);
        } else if (flame(state) > 0) {
            flames.add(pos);
        }
    }

    /** 把露天的格子并成开口，量出各自的高度和风流扫到的范围。 */
    private static void measureOpenings(ServerLevel level, Space space, Map<BlockPos, BlockPos> mouths) {
        List<BlockPos> cells = new ArrayList<>(mouths.keySet());
        if (cells.size() > MAX_MOUTHS) cells = cells.subList(0, MAX_MOUTHS);
        int[] group = new int[cells.size()];
        for (int i = 0; i < group.length; i++) group[i] = i;
        for (int i = 0; i < group.length; i++) {
            for (int j = i + 1; j < group.length; j++) {
                BlockPos a = cells.get(i);
                BlockPos b = cells.get(j);
                if (Math.abs(a.getX() - b.getX()) <= 1 && Math.abs(a.getY() - b.getY()) <= 1 && Math.abs(a.getZ() - b.getZ()) <= 1) {
                    int from = group[j];
                    int to = group[i];
                    if (from != to) {
                        for (int k = 0; k < group.length; k++) if (group[k] == from) group[k] = to;
                    }
                }
            }
        }
        Map<Integer, Integer> heights = new HashMap<>();
        Map<Integer, BlockPos> entries = new HashMap<>();
        for (int i = 0; i < group.length; i++) {
            if (!heights.containsKey(group[i])) {
                heights.put(group[i], mouthHeight(level, cells.get(i)));
                entries.put(group[i], mouths.get(cells.get(i)));
            }
        }
        space.openings = heights.size();
        space.heightDifference = 0;
        space.swept = 1;
        if (heights.size() < 2) return;
        int lowest = -1;
        int highest = -1;
        for (int key : heights.keySet()) {
            if (lowest < 0 || heights.get(key) < heights.get(lowest)) lowest = key;
            if (highest < 0 || heights.get(key) >= heights.get(highest)) highest = key;
        }
        if (lowest == highest) {
            for (int key : heights.keySet()) if (key != lowest) highest = key;
        }
        space.heightDifference = heights.get(highest) - heights.get(lowest);
        space.swept = swept(space.cells, entries.get(lowest), entries.get(highest));
    }

    /**
     * 开口的高度。竖井整条都露着天，洪泛是在井底碰到它的：顺着同一口井（地面不高于这一格的相邻列）找到井沿，
     * 取最低的井沿。山腰的平硐口外面是开阔地，没有井沿，就是这一格自己的高度。
     */
    private static int mouthHeight(ServerLevel level, BlockPos mouth) {
        LongOpenHashSet columns = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        BlockPos start = new BlockPos(mouth.getX(), 0, mouth.getZ());
        columns.add(start.asLong());
        queue.add(start);
        int rim = Integer.MAX_VALUE;
        while (!queue.isEmpty()) {
            BlockPos column = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = column.relative(side);
                if (columns.contains(next.asLong())) continue;
                if (!level.isLoaded(next)) return mouth.getY();
                int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, next.getX(), next.getZ());
                if (height <= mouth.getY()) {
                    if (columns.size() >= MAX_SHAFT_COLUMNS) return mouth.getY();
                    columns.add(next.asLong());
                    queue.add(next);
                } else {
                    rim = Math.min(rim, height);
                }
            }
        }
        return rim == Integer.MAX_VALUE ? mouth.getY() : Math.max(mouth.getY(), rim);
    }

    /** 风从 from 走最短路到 to，路线两侧 {@link MineAir#SWEEP_RADIUS} 格以内算有风；返回有风的格子占的比例。 */
    private static double swept(LongOpenHashSet cells, BlockPos from, BlockPos to) {
        if (from == null || to == null || cells.isEmpty()) return 1;
        Long2LongOpenHashMap parent = new Long2LongOpenHashMap();
        parent.defaultReturnValue(Long.MIN_VALUE);
        LongArrayList queue = new LongArrayList();
        long start = from.asLong();
        long goal = to.asLong();
        parent.put(start, start);
        queue.add(start);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int head = 0; head < queue.size() && !parent.containsKey(goal); head++) {
            long cell = queue.getLong(head);
            for (Direction direction : Direction.values()) {
                cursor.set(cell).move(direction);
                long next = cursor.asLong();
                if (cells.contains(next) && !parent.containsKey(next)) {
                    parent.put(next, cell);
                    queue.add(next);
                }
            }
        }
        if (!parent.containsKey(goal)) return 1;
        Long2LongOpenHashMap depth = new Long2LongOpenHashMap();
        depth.defaultReturnValue(-1);
        LongArrayList frontier = new LongArrayList();
        for (long cell = goal;; cell = parent.get(cell)) {
            depth.put(cell, 0);
            frontier.add(cell);
            if (cell == start) break;
        }
        for (int head = 0; head < frontier.size(); head++) {
            long cell = frontier.getLong(head);
            long distance = depth.get(cell);
            if (distance >= MineAir.SWEEP_RADIUS) continue;
            for (Direction direction : Direction.values()) {
                cursor.set(cell).move(direction);
                long next = cursor.asLong();
                if (cells.contains(next) && !depth.containsKey(next)) {
                    depth.put(next, distance + 1);
                    frontier.add(next);
                }
            }
        }
        return depth.size() / (double) cells.size();
    }

    private static boolean rescan(ServerLevel level, Space space) {
        if (scan(level, space.seed, space)) return true;
        // the seed got blocked: try a few other cells of the old space before giving up
        int tries = 0;
        for (long cell : space.cells) {
            if (tries++ >= 8) break;
            if (scan(level, BlockPos.of(cell), space)) return true;
        }
        State state = STATES.get(level);
        if (state != null) state.spaces.remove(space);
        space.cells = new LongOpenHashSet();
        return false;
    }

    private static void trim(State state) {
        while (state.spaces.size() > MAX_SPACES) {
            Space oldest = state.spaces.get(0);
            for (Space space : state.spaces) if (space.usedAt < oldest.usedAt) oldest = space;
            state.spaces.remove(oldest);
        }
    }

    // ---- 每秒

    /** 每秒一步：给井下的玩家建立空间，各空间记账、换气、结算后果。 */
    public static void step(ServerLevel level) {
        if (!enabled(level)) {
            STATES.remove(level);
            return;
        }
        long now = level.getGameTime();
        State state = state(level);
        int scans = 0;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            BlockPos head = BlockPos.containing(player.getEyePosition());
            Space space = find(state, head);
            if (space == null && scans < SCANS_PER_SECOND) {
                Long last = state.lastScan.get(player.getUUID());
                if (last == null || now - last >= RESCAN_TICKS) {
                    state.lastScan.put(player.getUUID(), now);
                    scans++;
                    space = spaceAt(level, head);
                }
            }
            if (space != null) {
                space.usedAt = now;
                space.occupiedAt = now;
            }
        }
        if (state.lastScan.size() > 256) state.lastScan.clear();
        for (Space space : new ArrayList<>(state.spaces)) {
            if (now - space.usedAt > IDLE_TICKS || !level.isLoaded(space.seed)
                    || !passable(level, space.seed, level.getBlockState(space.seed)) && !rescan(level, space)) {
                state.spaces.remove(space);
                continue;
            }
            if (now - space.scannedAt >= RESCAN_TICKS && now - space.occupiedAt <= ACTIVE_TICKS && !rescan(level, space)) {
                continue;
            }
            stepSpace(level, space, now);
        }
    }

    private static void stepSpace(ServerLevel level, Space space, long now) {
        int cells = space.cells.size();
        if (cells == 0) return;
        space.seconds++;
        List<ServerPlayer> inside = new ArrayList<>();
        int carried = 0;
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && space.cells.contains(BlockPos.containing(player.getEyePosition()).asLong())) {
                inside.add(player);
                if (MineLighting.candleLit(player)) carried++;
            }
        }
        double methane = space.methaneFraction();
        double oxygen = MineAir.oxygenFraction(space.deficit, cells, methane);

        // 耗氧与烟气
        boolean burning = oxygen > MineAir.OUT_OXYGEN;
        int litLamps = 0;
        for (BlockPos lamp : space.lamps) {
            if (!level.isLoaded(lamp)) continue;
            BlockState state = level.getBlockState(lamp);
            if (state.is(MineWorksModule.SAFETY_LAMP.get()) && state.getValue(BlockStateProperties.LIT)) litLamps++;
        }
        double small = burning ? (space.flames.size() + carried) * MineAir.TORCH_OXYGEN + litLamps * MineAir.LAMP_OXYGEN : 0;
        double large = burning ? space.largeFlames.size() * MineAir.FIRE_OXYGEN : 0;
        double breath = (inside.size() + space.animals) * MineAir.BREATH_OXYGEN;
        double room = MineAir.maxDeficit(cells) - space.deficit;
        double wanted = small + large + breath;
        if (wanted > 0 && room > 0) {
            double share = Math.min(1, room / wanted);
            space.deficit += wanted * share;
            double[] fromSmall = MineAir.combustionGases(small * share, MineAir.carbonMonoxideShare(oxygen, false));
            double[] fromLarge = MineAir.combustionGases(large * share, MineAir.carbonMonoxideShare(oxygen, true));
            release(level, space, TRTRSubstances.CARBON_MONOXIDE, fromSmall[0] + fromLarge[0]);
            release(level, space, TRTRSubstances.CARBON_DIOXIDE, fromSmall[1] + fromLarge[1] + breath * share);
        }
        // 煤面放瓦斯
        release(level, space, MineSubstances.METHANE, space.firedampFaces * MineAir.FIREDAMP_PER_FACE_MINUTE / 60);
        // 换气
        double exchange = space.exchangePerMinute();
        for (int past = Double.isNaN(space.radon) ? 1200 : 1; past > 0; past--) {
            space.radon = com.trtr.process.RadiationRules.radonStep(Double.isNaN(space.radon) ? 0 : space.radon, space.uraniumFaces, cells, exchange);
        }
        if (exchange > 0) {
            double keep = MineAir.keepPerSecond(exchange);
            space.deficit *= keep;
            space.gas = space.gas.scaled(keep);
        }

        methane = space.methaneFraction();
        oxygen = MineAir.oxygenFraction(space.deficit, cells, methane);

        // 瓦斯遇明火
        boolean anyFlame = carried > 0 || !space.flames.isEmpty() || !space.largeFlames.isEmpty();
        if (anyFlame && oxygen > MineAir.OUT_OXYGEN && MineAir.explosive(methane)) {
            BlockPos at = !space.flames.isEmpty() ? space.flames.get(0)
                    : !space.largeFlames.isEmpty() ? space.largeFlames.get(0) : space.seed;
            explode(level, space, at);
            methane = space.methaneFraction();
            oxygen = MineAir.oxygenFraction(space.deficit, cells, methane);
        } else if (anyFlame && methane > MineAir.UPPER_EXPLOSIVE) {
            // 不爆，火焰拉长变蓝
            int shown = 0;
            for (BlockPos flame : space.flames) {
                if (shown++ >= 8) break;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, flame.getX() + 0.5, flame.getY() + 0.9, flame.getZ() + 0.5,
                        3, 0.02, 0.15, 0.02, 0.005);
            }
        }

        // 火把：缺氧变暗、易灭，再低就全灭
        if (oxygen < MineAir.OUT_OXYGEN) {
            for (BlockPos flame : space.flames) MineLighting.extinguish(level, flame);
            for (BlockPos flame : space.largeFlames) MineLighting.extinguish(level, flame);
            for (BlockPos lamp : space.lamps) MineLighting.extinguish(level, lamp);
            space.flames = List.of();
            space.largeFlames = List.of();
            space.furnace = false;
        } else if (oxygen >= MineAir.DIM_OXYGEN) {
            for (BlockPos flame : space.flames) MineLighting.brighten(level, flame);
        }
        if (oxygen >= MineAir.OUT_OXYGEN && oxygen < MineAir.DIM_OXYGEN) {
            for (BlockPos flame : space.flames) MineLighting.dim(level, flame);
        }
        if (oxygen >= MineAir.OUT_OXYGEN && oxygen < MineAir.DIM_OXYGEN && space.seconds % 5 == 0 && !space.flames.isEmpty()) {
            List<BlockPos> left = new ArrayList<>();
            for (BlockPos flame : space.flames) {
                if (level.getRandom().nextFloat() < 0.1F) {
                    MineLighting.extinguish(level, flame);
                } else {
                    left.add(flame);
                }
            }
            space.flames = left;
        }
        // 安全灯的焰高
        int height = MineAir.flameHeight(methane);
        for (BlockPos lamp : space.lamps) {
            if (!level.isLoaded(lamp)) continue;
            BlockState state = level.getBlockState(lamp);
            if (state.is(MineWorksModule.SAFETY_LAMP.get()) && state.getValue(MineBlocks.SafetyLampBlock.FLAME) != height) {
                level.setBlock(lamp, state.setValue(MineBlocks.SafetyLampBlock.FLAME, height), 3);
            }
        }
        // 笼中鸟先倒下
        for (BlockPos bird : space.birds) {
            if (!level.isLoaded(bird)) continue;
            BlockState state = level.getBlockState(bird);
            if (state.is(MineWorksModule.CAGED_BIRD.get()) && state.getValue(MineBlocks.CagedBirdBlock.ALIVE)
                    && MineAir.birdFalls(oxygen, Atmosphere.concentration(level, bird, TRTRSubstances.CARBON_MONOXIDE), methane)) {
                level.setBlock(bird, state.setValue(MineBlocks.CagedBirdBlock.ALIVE, false), 3);
                level.playSound(null, bird, SoundEvents.PARROT_DEATH, SoundSource.BLOCKS, 0.8F, 1.4F);
            }
        }
        // 人
        if (!inside.isEmpty() && level.getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS)) {
            boolean elsewhere = Atmosphere.hasGas(level);
            for (ServerPlayer player : inside) {
                if (player.isCreative()) continue;
                BlockPos head = BlockPos.containing(player.getEyePosition());
                if (oxygen < MineAir.DIM_OXYGEN) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, true, false));
                }
                if (oxygen < MineAir.OUT_OXYGEN) {
                    player.hurt(level.damageSources().inWall(), 1.0F);
                }
                double dioxide = MineAir.fraction(Atmosphere.concentration(level, head, TRTRSubstances.CARBON_DIOXIDE));
                if (dioxide >= MineAir.CO2_NOTICE) {
                    level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.8F, 1.2F);
                }
                if (dioxide >= MineAir.CO2_HARM) {
                    player.hurt(level.damageSources().inWall(), 1.0F);
                }
                // CO 没有预兆：沿用 Atmosphere 的毒性结算；它自己这一秒不会结算时由这里代劳
                if (!elsewhere) Atmosphere.afflict(level, player);
            }
        }
    }

    /** 瓦斯爆炸：烧掉爆炸限内的瓦斯，耗氧，留下爆后气（CO）。 */
    private static void explode(ServerLevel level, Space space, BlockPos at) {
        double methane = amount(level, space, MineSubstances.METHANE);
        double[] after = MineAir.afterdamp(methane);
        double room = Math.max(0, MineAir.maxDeficit(space.cells.size()) - space.deficit);
        double share = after[2] <= 0 ? 0 : Math.min(1, room / after[2]);
        remove(level, space, MineSubstances.METHANE, methane * share);
        space.deficit += after[2] * share;
        release(level, space, TRTRSubstances.CARBON_MONOXIDE, after[0] * share);
        release(level, space, TRTRSubstances.CARBON_DIOXIDE, after[1] * share);
        space.explosions++;
        com.trtr.integration.ReactionWatch.near(level, at, MineSubstances.FIREDAMP_COMBUSTION, MineSubstances.FIREDAMP_AFTERDAMP);
        exploding = true;
        try {
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, MineAir.explosionPower(methane * share),
                    Level.ExplosionInteraction.NONE);
        } finally {
            exploding = false;
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isCreative() && !player.isSpectator()
                    && space.cells.contains(BlockPos.containing(player.getEyePosition()).asLong())) {
                player.hurt(level.damageSources().explosion(null, null), FLASH_DAMAGE);
            }
        }
        // 居民也是人：同一团火，同样的伤。
        for (var settler : level.getEntities(com.trtr.settler.SettlerModule.SETTLER.get(),
                settler -> settler.isAlive() && space.cells.contains(BlockPos.containing(settler.getEyePosition()).asLong()))) {
            settler.hurt(level.damageSources().explosion(null, null), FLASH_DAMAGE);
        }
    }

    /** 瓦斯烧遍整个空间：离得远、冲击波够不着的人至少也挨这么多。 */
    private static final float FLASH_DAMAGE = 12.0F;

    /** 井下的一次爆炸（放炮）：炮烟进空间，瓦斯在爆炸限内就跟着炸。 */
    public static void onExplosion(ServerLevel level, BlockPos center, float radius) {
        if (exploding || !enabled(level)) return;
        Space space = existing(level, center);
        for (Direction direction : Direction.values()) {
            if (space != null) break;
            space = existing(level, center.relative(direction));
        }
        if (space == null) return;
        double[] fumes = MineAir.blastFumes(radius);
        release(level, space, TRTRSubstances.CARBON_MONOXIDE, fumes[0]);
        release(level, space, TRTRSubstances.CARBON_DIOXIDE, fumes[1]);
        if (MineAir.explosive(space.methaneFraction()) && space.oxygenFraction() > MineAir.OUT_OXYGEN) {
            explode(level, space, center);
        }
    }

    /** 玩家戴着点着的帽上蜡烛时，头上那一格算不算明火由 {@link MineLighting#candleLit} 判断；这里给它查氧气。 */
    static boolean canBurn(ServerLevel level, BlockPos pos) {
        return oxygenAt(level, pos) > MineAir.OUT_OXYGEN;
    }

    static boolean wearsCap(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(MineWorksModule.CANDLE_CAP.get());
    }

    /** 清掉这个世界里记着的全部井下空间。 */
    public static void clear(ServerLevel level) {
        STATES.remove(level);
    }

    static Iterator<Space> spaces(ServerLevel level) {
        State state = STATES.get(level);
        return state == null ? List.<Space>of().iterator() : state.spaces.iterator();
    }

    private MineAtmosphere() {}
}
