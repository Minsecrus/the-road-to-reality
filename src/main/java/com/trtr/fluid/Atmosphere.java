package com.trtr.fluid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.GasRules;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 空气里的气体（docs/018「气体」）。公共接口：
 * <ul>
 * <li>{@link #release} 在某处放出气体。放气点正上方有烟囱、旁边有气管或烟道时，气体先沿它们走：
 * 烟道每格截下 25% 的粉尘升华物，遇到吸收塔就进塔，遇到储气柜就存进去，烟囱每格把到达地面的量减 15%。</li>
 * <li>{@link #concentration} 某处某种气体的浓度 mol/格（纯气体常压为 40）。</li>
 * </ul>
 * 气体到了空气里：从出口洪泛，4096 格以内围得住就是密闭空间，气体留在里面按体积算浓度，
 * 重气体（Cl2、CO2、SO2）每高一格减半；围不住就是露天，只在一团 4 格的范围内有效，每秒散掉四分之一，顺风飘一格。
 * 状态只在内存里，不存档；密闭空间每 5 秒重新洪泛一次，墙被打开后里面的气体散到露天。
 */
public final class Atmosphere {
    /** 烟囱方块：与陶窑用的是同一个标签。 */
    public static final TagKey<Block> CHIMNEY = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "chimney"));
    public static final int RESCAN_TICKS = 100;
    private static final int MAX_CONDUIT = 128;

    private static final class Pocket {
        LongOpenHashSet cells;
        int minY;
        int[] layers;
        BlockPos seed;
        long scannedAt;
        Mixture gas = Mixture.empty(Heat.AMBIENT_K);

        void adopt(LongOpenHashSet cells) {
            this.cells = cells;
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            for (long cell : cells) {
                int y = BlockPos.getY(cell);
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
            minY = low;
            layers = new int[high - low + 1];
            for (long cell : cells) {
                layers[BlockPos.getY(cell) - low]++;
            }
        }
    }

    private static final class Plume {
        BlockPos pos;
        Mixture gas;

        Plume(BlockPos pos, Mixture gas) {
            this.pos = pos;
            this.gas = gas;
        }
    }

    private static final class Air {
        final List<Pocket> pockets = new ArrayList<>();
        final List<Plume> plumes = new ArrayList<>();
    }

    private static final Map<ServerLevel, Air> AIR = new WeakHashMap<>();

    /** 气体到了露天时的回调（docs/018 污染）：gas 是真正散到空气里的那一份，已经扣掉烟囱的稀释。 */
    @FunctionalInterface
    public interface OpenAirListener {
        void onOpenAir(ServerLevel level, BlockPos pos, Mixture gas);
    }

    private static final List<OpenAirListener> OPEN_AIR = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：污染模块登记"有气体散到露天"之后要做的事。进了密闭空间、吸收塔、储气柜的不通知。 */
    public static void registerOpenAirListener(OpenAirListener listener) {
        OPEN_AIR.add(listener);
    }

    private static void notifyOpenAir(ServerLevel level, BlockPos pos, Mixture gas) {
        if (!gas.isEmpty()) {
            for (OpenAirListener listener : OPEN_AIR) {
                listener.onOpenAir(level, pos, gas);
            }
        }
    }

    private static Air air(ServerLevel level) {
        return AIR.computeIfAbsent(level, key -> new Air());
    }

    /** 在 pos 处放出 mol 的气体。pos 是放气的设备所在的格子（或它的出口）。 */
    public static void release(ServerLevel level, BlockPos pos, Substance substance, double mol) {
        if (mol > 0) {
            release(level, pos, Mixture.of(Heat.AMBIENT_K, substance, mol));
        }
    }

    /** 同上，一次放出一份混合气体。 */
    public static void release(ServerLevel level, BlockPos pos, Mixture gas) {
        conduct(level, pos, gas, false);
    }

    /** 只从头顶走的废气（内燃机）：正上方有烟囱、烟道、气管就进去，没有就散在头顶；不找侧面的气路，那边接的是它的进气管。 */
    public static void releaseUp(ServerLevel level, BlockPos pos, Mixture gas) {
        BlockState up = level.getBlockState(pos.above());
        if (up.is(CHIMNEY) || isDuct(up)) release(level, pos, gas);
        else if (!gas.isEmpty()) emit(level, exitOf(level, pos.above()), gas, 0);
    }

    /**
     * 存着气的设备（储气柜）往气路里送气：管路的末端贴着收气的设备（{@link GasReceiver}、储气柜）时，
     * 这是一条封闭的管线——对方收不下的退回来（返回值），不放空。末端敞着，或者根本没有气路，
     * 就和 {@link #release} 一样全部放出去，返回空混合物。
     */
    public static Mixture offer(ServerLevel level, BlockPos pos, Mixture gas) {
        return conduct(level, pos, gas, true);
    }

    private static Mixture conduct(ServerLevel level, BlockPos pos, Mixture gas, boolean keepIfPlumbed) {
        List<BlockPos> pipes = new ArrayList<>();
        Mixture left = conduct(level, pos, gas, keepIfPlumbed, pipes);
        WetChlorine.attack(level, pipes, gas);
        return left;
    }

    /** pipes：沿途经过的铁气管，记下来查耐蚀（{@link WetChlorine}）。 */
    private static Mixture conduct(ServerLevel level, BlockPos pos, Mixture gas, boolean keepIfPlumbed, List<BlockPos> pipes) {
        Mixture none = Mixture.empty(Heat.AMBIENT_K);
        if (gas.isEmpty()) {
            return none;
        }
        BlockPos start = conduitNear(level, pos);
        if (start == null) {
            emit(level, exitOf(level, pos), gas, 0);
            return none;
        }
        Set<BlockPos> visited = new HashSet<>();
        visited.add(pos.immutable());
        visited.add(start);
        BlockPos current = start;
        Mixture rest = gas;
        int chimney = 0;
        boolean plumbed = false;
        // 走到头还有剩的，就退回最近的岔口走另一边；都走完了，剩下的从第一个到头的地方出去。
        Deque<BlockPos> trail = new ArrayDeque<>();
        BlockPos end = null;
        boolean closed = false;
        for (int i = 0; i < MAX_CONDUIT; i++) {
            plumbed = false;
            BlockState state = level.getBlockState(current);
            boolean inChimney = state.is(CHIMNEY);
            if (state.is(FluidModule.GAS_PIPE.get())) {
                pipes.add(current);
            }
            if (inChimney) {
                chimney++;
            } else if (level.getBlockEntity(current) instanceof FlueBlockEntity flue) {
                rest = flue.pass(rest);
            }
            if (!inChimney) {
                for (Direction direction : Direction.values()) {
                    BlockPos side = current.relative(direction);
                    if (visited.contains(side)) {
                        continue;
                    }
                    BlockEntity entity = level.getBlockEntity(side);
                    if (entity instanceof VesselBlockEntity vessel && vessel.kind().role() == VesselKind.Role.TOWER) {
                        vessel.acceptGas(rest);
                        return none;
                    }
                    if (entity instanceof GasHolderBlockEntity discharging && discharging.isDischarging()) {
                        plumbed = true; // 同一根管上一起放气的储气柜：不收气，但管口是封着的
                    }
                    if (entity instanceof GasHolderBlockEntity holder && !holder.isDischarging()) {
                        visited.add(side);
                        plumbed = true;
                        rest = WetChlorine.condensed(holder.accept(rest));
                        if (rest.isEmpty()) {
                            return none;
                        }
                    }
                    if (entity instanceof GasReceiver receiver) {
                        visited.add(side);
                        plumbed = true;
                        rest = WetChlorine.condensed(receiver.receiveGas(rest));
                        if (rest.isEmpty()) {
                            return none;
                        }
                    }
                }
            }
            BlockPos next = nextDuct(level, current, inChimney, visited);
            if (next == null) {
                if (inChimney || end == null) {
                    end = current;
                    closed = plumbed && !inChimney;
                }
                if (inChimney) {
                    break;
                }
                while (next == null && !trail.isEmpty()) {
                    current = trail.pop();
                    next = nextDuct(level, current, false, visited);
                }
                if (next == null) {
                    break;
                }
            }
            if (!level.getBlockState(current).is(CHIMNEY)) {
                trail.push(current);
            }
            visited.add(next);
            current = next;
        }
        if (end == null) {
            end = current;
            closed = plumbed;
        }
        if (keepIfPlumbed && closed) {
            return rest;
        }
        emit(level, level.getBlockState(end).is(CHIMNEY) ? end.above() : exitOf(level, end), rest, chimney);
        return none;
    }

    /** 气路的下一段：先往上（烟囱、气路），再往四周，最后往下；都走过了返回 null。烟囱里只往上。 */
    private static BlockPos nextDuct(ServerLevel level, BlockPos current, boolean inChimney, Set<BlockPos> visited) {
        BlockPos up = current.above();
        if (!visited.contains(up) && (level.getBlockState(up).is(CHIMNEY) || isDuct(level.getBlockState(up)) && com.trtr.steel.Threading.joined(level, current, up))) {
            return up;
        }
        if (!inChimney) {
            for (Direction direction : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
                BlockPos side = current.relative(direction);
                if (!visited.contains(side) && isDuct(level.getBlockState(side)) && com.trtr.steel.Threading.joined(level, current, side)) {
                    return side;
                }
            }
        }
        return null;
    }

    private static boolean isDuct(BlockState state) {
        return state.is(FluidModule.GAS_PIPE.get()) || state.is(FluidModule.FLUE.get());
    }

    /** 放气点接着的第一段气路：自己就是气路、正上方的烟囱或气路、四周和下方的气管烟道。 */
    private static BlockPos conduitNear(ServerLevel level, BlockPos pos) {
        if (isDuct(level.getBlockState(pos))) {
            return pos.immutable();
        }
        BlockPos up = pos.above();
        if (level.getBlockState(up).is(CHIMNEY) || isDuct(level.getBlockState(up))) {
            return up;
        }
        for (Direction direction : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
            BlockPos side = pos.relative(direction);
            if (isDuct(level.getBlockState(side))) {
                return side;
            }
        }
        return null;
    }

    /** 气体能进的格子：空气和不挡路的东西（火把、草）；水、门、台阶、完整方块都算墙。 */
    public static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || (state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty());
    }

    private static BlockPos exitOf(ServerLevel level, BlockPos pos) {
        if (passable(level, pos)) {
            return pos.immutable();
        }
        for (Direction direction : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
            if (passable(level, pos.relative(direction))) {
                return pos.relative(direction);
            }
        }
        return pos.above();
    }

    /** 从 seed 洪泛；围得住返回空格集合，围不住（超过 4096 格、出了世界或已加载范围）返回 null。 */
    private static LongOpenHashSet flood(ServerLevel level, BlockPos seed) {
        if (!passable(level, seed)) {
            return null;
        }
        LongOpenHashSet cells = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        cells.add(seed.asLong());
        queue.add(seed.immutable());
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = cell.relative(direction);
                if (cells.contains(next.asLong())) {
                    continue;
                }
                if (level.isOutsideBuildHeight(next) || !level.isLoaded(next)) {
                    return null;
                }
                if (passable(level, next)) {
                    if (cells.size() >= GasRules.ROOM_LIMIT) {
                        return null;
                    }
                    cells.add(next.asLong());
                    queue.add(next);
                }
            }
        }
        return cells;
    }

    private static Pocket pocketAt(Air air, BlockPos pos) {
        long key = pos.asLong();
        for (Pocket pocket : air.pockets) {
            if (pocket.cells.contains(key)) {
                return pocket;
            }
        }
        return null;
    }

    private static void emit(ServerLevel level, BlockPos pos, Mixture gas, int chimneyHeight) {
        Air air = air(level);
        Pocket pocket = pocketAt(air, pos);
        if (pocket == null) {
            LongOpenHashSet cells = flood(level, pos);
            if (cells != null) {
                pocket = new Pocket();
                pocket.adopt(cells);
                pocket.seed = pos.immutable();
                pocket.scannedAt = level.getGameTime();
                air.pockets.add(pocket);
            }
        }
        if (pocket != null) {
            pocket.gas = pocket.gas.plusAll(gas);
        } else if (!intercepted(level, pos, gas)) {
            Mixture diluted = gas.scaled(GasRules.chimneyFactor(chimneyHeight));
            air.plumes.add(new Plume(pos.immutable(), diluted));
            notifyOpenAir(level, pos, diluted);
        }
    }

    /** pos 处该气体的浓度 mol/格。 */
    public static double concentration(ServerLevel level, BlockPos pos, Substance substance) {
        Air air = AIR.get(level);
        double total = external(level, pos, substance);
        if (air == null) {
            return total;
        }
        Pocket pocket = pocketAt(air, pos);
        if (pocket != null) {
            total += GasRules.roomConcentration(pocket.gas.amountOf(substance), pocket.layers, pos.getY() - pocket.minY,
                    GasRules.isHeavy(substance));
        }
        for (Plume plume : air.plumes) {
            total += GasRules.plumeConcentration(plume.gas.amountOf(substance), Math.sqrt(plume.pos.distSqr(pos)));
        }
        return total;
    }

    /** pos 是否在一个存着气体的密闭空间里。 */
    public static boolean inSealedPocket(ServerLevel level, BlockPos pos) {
        Air air = AIR.get(level);
        return air != null && pocketAt(air, pos) != null;
    }

    /** pos 所在的空间是否围得住（现算，不缓存）。 */
    public static boolean isEnclosed(ServerLevel level, BlockPos pos) {
        return flood(level, pos) != null;
    }

    // —— 这里几度 ——

    /** 制冷模块装上的实现：贴着蒸发器盘管或者站在冷库里就不是外面的气温。 */
    public interface Coolant {
        double ambientK(ServerLevel level, BlockPos pos);
    }

    private static volatile Coolant coolant;

    /** 制冷模块在 init 里装上自己的实现。 */
    public static void setCoolant(Coolant service) {
        coolant = service;
    }

    /** 生活模块装上的实现：玻璃房、有散热管的屋子里比外面热多少、潮多少。 */
    public interface Shelter {
        /** 比外面热几度；allDay 是昼夜平均。不在屋里是 0。 */
        double warmerK(ServerLevel level, BlockPos pos, boolean allDay);

        /** 屋里的相对湿度；outside 是同一股空气到了屋里的温度时的湿度。 */
        double humidity(ServerLevel level, BlockPos pos, double outside);
    }

    private static volatile Shelter shelter;

    public static void setShelter(Shelter service) {
        shelter = service;
    }

    private static double warmerK(Level level, BlockPos pos, boolean allDay) {
        Shelter service = shelter;
        return service != null && level instanceof ServerLevel server ? service.warmerK(server, pos, allDay) : 0;
    }

    private static double sheltered(Level level, BlockPos pos, double outside) {
        Shelter service = shelter;
        return service != null && level instanceof ServerLevel server ? service.humidity(server, pos, outside) : outside;
    }

    /**
     * 这个地方此刻几度：自然气温（{@link #naturalK}），有冷源时是冷源那边的温度。
     * 设备向它趋近，没有温度记录的料以它为初温，温度计读的也是它。每秒问一次不贵。
     */
    public static double ambientK(Level level, BlockPos pos) {
        Coolant service = coolant;
        double natural = naturalK(level, pos);
        double here = service != null && level instanceof ServerLevel server ? service.ambientK(server, pos) : natural;
        return here == natural ? natural + warmerK(level, pos, false) : here; // a coil in the room has the last word
    }

    /** 自然气温：群系、海拔、昼夜、天气、遮蔽（{@link com.trtr.process.AirTemperature}），不看冷源。两端都能问。 */
    public static double naturalK(Level level, BlockPos pos) {
        return level == null ? Heat.AMBIENT_K : NaturalAir.at(level, pos);
    }

    /** 这一处昼夜平均的自然气温，深处的岩石终日就是它。 */
    public static double meanK(Level level, BlockPos pos) {
        return level == null ? Heat.AMBIENT_K : NaturalAir.mean(level, pos);
    }

    /** 按天结算的东西（化冰、腐坏、作物）用的温度：在冷库里是库温，别处是昼夜平均，不随查看的时刻变。 */
    public static double dailyK(Level level, BlockPos pos) {
        Coolant service = coolant;
        double natural = naturalK(level, pos);
        double here = service != null && level instanceof ServerLevel server ? service.ambientK(server, pos) : natural;
        return here == natural ? meanK(level, pos) + warmerK(level, pos, true) : here;
    }

    /**
     * 这个地方此刻的相对湿度 0～1：群系的干湿、昼夜、雨、地窖和矿道的返潮；冷库里的空气凉下来，同样的水汽就饱和了。
     * 晾晒、腐坏、作物、冷却塔都问它。
     */
    public static double humidity(Level level, BlockPos pos) {
        return level == null ? com.trtr.process.AirTemperature.meanHumidity(0.4) : sheltered(level, pos, NaturalAir.humidity(level, pos, ambientK(level, pos)));
    }

    /** 昼夜平均的湿度，不算下雨。 */
    public static double dailyHumidity(Level level, BlockPos pos) {
        return level == null ? com.trtr.process.AirTemperature.meanHumidity(0.4) : sheltered(level, pos, NaturalAir.meanHumidity(level, pos, dailyK(level, pos)));
    }

    /** 湿东西晾在这里干得多快，平原平均的天气是 1；淋着雨、泡着水的由晾的东西自己看。 */
    public static double dryingPower(Level level, BlockPos pos) {
        return com.trtr.process.AirTemperature.drying(ambientK(level, pos), humidity(level, pos));
    }

    /** 昼夜平均的天气晒得多快，平原是 1：一天蒸掉多少水、按天结算的都用它，不随查看的时刻变。 */
    public static double dailyDrying(Level level, BlockPos pos) {
        return com.trtr.process.AirTemperature.drying(dailyK(level, pos), dailyHumidity(level, pos));
    }

    /** 这里的水靠蒸发最多凉到几度，K。冷却塔、喷淋的底线。 */
    public static double wetBulbK(Level level, BlockPos pos) {
        return com.trtr.process.AirTemperature.wetBulbK(ambientK(level, pos), humidity(level, pos));
    }

    /** 当地的河水、井水：终日是昼夜平均的气温，冰面下不低于冰点。冷却水和刚打来的清水都是它。 */
    public static double waterK(Level level, BlockPos pos) {
        return Math.max(FREEZING_K, meanK(level, pos));
    }

    /**
     * 放在这里的水溶液会凉到、或者回暖到几度。天冷时停在冰点：一缸水要放出全部熔化热才冻得透，
     * 模组不算这一段，容器里的水就停在 273 K（和沸腾时停在沸点同一个道理）。冷源压得下去，不受这一条限制。
     */
    public static double liquorK(Level level, BlockPos pos) {
        double here = ambientK(level, pos);
        return here < FREEZING_K && here >= naturalK(level, pos) ? FREEZING_K : here;
    }

    private static final double FREEZING_K = 273;

    /** 每秒一步：露天的散掉，密闭空间到时重新洪泛，对玩家结算毒性。 */
    public static void step(ServerLevel level) {
        Air air = AIR.get(level);
        if (air == null) {
            return;
        }
        for (Iterator<Plume> iterator = air.plumes.iterator(); iterator.hasNext();) {
            Plume plume = iterator.next();
            plume.gas = plume.gas.scaled(GasRules.PLUME_KEEP);
            plume.pos = downwind(level, plume.pos);
            if (plume.gas.totalMoles() < 1e-3) {
                iterator.remove();
            }
        }
        List<Plume> escaped = new ArrayList<>();
        for (Iterator<Pocket> iterator = air.pockets.iterator(); iterator.hasNext();) {
            Pocket pocket = iterator.next();
            if (pocket.gas.totalMoles() < 1e-6) {
                iterator.remove();
            } else if (level.getGameTime() - pocket.scannedAt >= RESCAN_TICKS) {
                LongOpenHashSet cells = flood(level, pocket.seed);
                if (cells == null) {
                    escaped.add(new Plume(pocket.seed, pocket.gas));
                    iterator.remove();
                } else {
                    pocket.adopt(cells);
                    pocket.scannedAt = level.getGameTime();
                }
            }
        }
        air.plumes.addAll(escaped);
        for (Plume plume : escaped) {
            notifyOpenAir(level, plume.pos, plume.gas);
        }
        if (level.getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS) && !(air.pockets.isEmpty() && air.plumes.isEmpty())) {
            for (ServerPlayer player : level.players()) {
                if (!player.isCreative() && !player.isSpectator()) {
                    afflict(level, player);
                }
            }
        }
    }

    /** 露天的气体每秒顺盛行风飘一格（与污染账同一个风向）；头顶不见天、或前面有东西挡着就不动。 */
    private static BlockPos downwind(ServerLevel level, BlockPos pos) {
        var wind = com.trtr.environment.Pollution.wind(level);
        BlockPos next = pos.offset(wind.dx, 0, wind.dz);
        return level.isLoaded(next) && level.canSeeSky(pos) && passable(level, next) ? next : pos;
    }

    /** 立刻重新洪泛全部密闭空间（墙刚被打开或补上时）。 */
    public static void rescan(ServerLevel level) {
        Air air = AIR.get(level);
        if (air != null) {
            air.pockets.forEach(pocket -> pocket.scannedAt = Long.MIN_VALUE / 2);
            step(level);
        }
    }

    /** 清空这个世界里的全部气体。 */
    public static void clear(ServerLevel level) {
        AIR.remove(level);
    }

    /**
     * docs/016 危险物：CO 先发暗再伤害，没有提示；SO2 咳嗽、轻伤；Cl2 伤害更重。
     * 每秒对每个非创造模式玩家调用一次；返回最重的一档（0 无事，1 有征兆，2 伤害）。
     */
    public static int afflict(ServerLevel level, ServerPlayer player) {
        return afflict(level, (net.minecraft.world.entity.LivingEntity) player);
    }

    /**
     * 同一条毒性结算，对任何活物（居民）：征兆和伤害一样，提示文字只发给玩家。
     * 调用方负责游戏规则 trtrGasHazards 和调用的节奏（每秒一次）。
     */
    public static int afflict(ServerLevel level, net.minecraft.world.entity.LivingEntity victim) {
        ServerPlayer player = victim instanceof ServerPlayer server ? server : null;
        BlockPos head = BlockPos.containing(victim.getEyePosition());
        int worst = 0;
        for (GasRules.Hazard hazard : GasRules.Hazard.values()) {
            Substance substance = TRTRSubstances.byId(hazard.substanceId());
            if (substance == null) {
                continue;
            }
            int severity = hazard.level(concentration(level, head, substance));
            if (severity == 0) {
                continue;
            }
            // 追加（docs/020 防护）：木炭滤罐面具挡酸性气体和氯，每挡一秒耗一点滤罐；对一氧化碳无效。
            if (hazard != GasRules.Hazard.CARBON_MONOXIDE && com.trtr.life.Protection.reduces(victim,
                    com.trtr.process.ProtectionRules.Hazard.ACID_GAS) >= 1) {
                if (player != null) com.trtr.life.Protection.wear(player, com.trtr.process.ProtectionRules.Hazard.ACID_GAS);
                continue;
            }
            worst = Math.max(worst, severity);
            switch (hazard) {
                case CARBON_MONOXIDE -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false));
                    // 进度树"看不见的气体"：没有提示，只有眼前发暗
                    if (player != null) com.trtr.knowledge.Milestones.award(player, com.trtr.knowledge.Milestones.INVISIBLE_GAS);
                }
                case SULFUR_DIOXIDE -> {
                    level.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.8F, 0.6F);
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_sulfur_dioxide"), true);
                }
                case CHLORINE -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, true, false));
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_chlorine"), true);
                }
                case ACID_MIST -> {
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, victim.getX(), victim.getEyeY(), victim.getZ(), 6, 0.6, 0.4, 0.6, 0.0);
                    level.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.8F, 0.6F);
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_acid_mist"), true);
                }
                case BENZENE -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, true, false));
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_benzene"), true);
                }
                case HYDROGEN_CHLORIDE -> {
                    level.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.8F, 0.6F);
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_hydrogen_chloride"), true);
                }
                case VINYL_CHLORIDE -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, true, false));
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_vinyl_chloride"), true);
                }
                case STYRENE -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, true, false));
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_styrene"), true);
                }
                case HEXAMETHYLENEDIAMINE -> {
                    level.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.8F, 0.6F);
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_hexamethylenediamine"), true);
                }
                case AMMONIA -> {
                    level.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.8F, 0.6F);
                    if (player != null) player.displayClientMessage(Component.translatable("message.trtr.gas_ammonia"), true);
                }
            }
            if (hazard == GasRules.Hazard.ACID_MIST) {
                if (severity >= 2) burnInMist(level, victim);
            } else if (severity >= 2) {
                victim.hurt(level.damageSources().magic(), hazard.damage());
            }
        }
        return worst;
    }

    private static final String MIST_SECONDS = "trtr_mist_seconds";
    private static final String MIST_LAST = "trtr_mist_last";

    /** 酸雾里的一秒：连着待够 {@link GasRules.Hazard#MIST_GRACE_SECONDS} 秒才开始灼伤；粉尘口罩挡一部分，磨它一点。 */
    private static void burnInMist(ServerLevel level, net.minecraft.world.entity.LivingEntity victim) {
        var data = victim.getPersistentData();
        long now = level.getGameTime();
        int seconds = now - data.getLong(MIST_LAST) <= 100 ? data.getInt(MIST_SECONDS) + 1 : 1; // out of it for five seconds: start over
        data.putLong(MIST_LAST, now);
        data.putInt(MIST_SECONDS, seconds);
        if (seconds <= GasRules.Hazard.MIST_GRACE_SECONDS) return;
        double stopped = com.trtr.life.Protection.reduces(victim, com.trtr.process.ProtectionRules.Hazard.DUST);
        if (stopped > 0 && victim instanceof ServerPlayer player) com.trtr.life.Protection.wear(player, com.trtr.process.ProtectionRules.Hazard.DUST);
        victim.hurt(level.damageSources().magic(), (float) (GasRules.Hazard.ACID_MIST.damage() * (1 - stopped)));
    }

    // —— 扩展点（井巷模块）：有开口的井下空间由别的模块记账，这里只转交 ——

    /** 气体本来要散到露天（没有密闭空间接住）时先问一遍：返回 true 表示对方收下了，不再成羽流。 */
    public interface Interceptor {
        boolean take(ServerLevel level, BlockPos pos, Mixture gas);
    }

    /** 别的模块记着的气体：{@link #concentration} 把它加进读数，毒性结算因此也认。 */
    public interface Source {
        double concentration(ServerLevel level, BlockPos pos, Substance substance);
    }

    private static final List<Interceptor> INTERCEPTORS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<Source> SOURCES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerInterceptor(Interceptor interceptor) {
        INTERCEPTORS.add(interceptor);
    }

    public static void registerSource(Source source) {
        SOURCES.add(source);
    }

    private static boolean intercepted(ServerLevel level, BlockPos pos, Mixture gas) {
        for (Interceptor interceptor : INTERCEPTORS) {
            if (interceptor.take(level, pos, gas)) {
                return true;
            }
        }
        return false;
    }

    private static double external(ServerLevel level, BlockPos pos, Substance substance) {
        double total = 0;
        for (Source source : SOURCES) {
            total += source.concentration(level, pos, substance);
        }
        return total;
    }

    /** 从 pos 所在的密闭空间里取走至多 mol 的某种气体（烧掉、吸收）；返回实际取走的量。 */
    public static double take(ServerLevel level, BlockPos pos, Substance substance, double mol) {
        Air air = AIR.get(level);
        Pocket pocket = air == null ? null : pocketAt(air, pos);
        if (pocket == null || mol <= 0) {
            return 0;
        }
        double taken = Math.min(mol, pocket.gas.amountOf(substance));
        if (taken > 0) {
            pocket.gas = pocket.gas.plus(substance, -taken);
        }
        return taken;
    }

    /** pos 所在的密闭空间里某种气体的总量 mol；不在密闭空间里返回 0。 */
    public static double amountIn(ServerLevel level, BlockPos pos, Substance substance) {
        Air air = AIR.get(level);
        Pocket pocket = air == null ? null : pocketAt(air, pos);
        return pocket == null ? 0 : pocket.gas.amountOf(substance);
    }

    /** 这个世界的空气里（密闭空间或羽流）此刻有没有记着气体：有的话 {@link #step} 自己会结算毒性。 */
    public static boolean hasGas(ServerLevel level) {
        Air air = AIR.get(level);
        return air != null && !(air.pockets.isEmpty() && air.plumes.isEmpty());
    }

    /** 扩展点（危险物）：看一遍这个世界里存着气体的密闭空间。cells 是空间的全部空格（只读），gas 是里面的气体。 */
    @FunctionalInterface
    public interface PocketVisitor {
        void visit(BlockPos seed, it.unimi.dsi.fastutil.longs.LongSet cells, Mixture gas);
    }

    /** 对每个存着气体的密闭空间调用一次 visitor；visitor 里可以用 {@link #take} 取走气体。 */
    public static void forEachPocket(ServerLevel level, PocketVisitor visitor) {
        Air air = AIR.get(level);
        if (air == null) {
            return;
        }
        for (Pocket pocket : List.copyOf(air.pockets)) {
            visitor.visit(pocket.seed, it.unimi.dsi.fastutil.longs.LongSets.unmodifiable(pocket.cells), pocket.gas);
        }
    }

    private Atmosphere() {}
}
