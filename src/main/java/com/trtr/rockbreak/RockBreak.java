package com.trtr.rockbreak;

import java.util.IdentityHashMap;
import java.util.Map;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.fluid.Atmosphere;
import com.trtr.mining.RockHardness;
import com.trtr.process.FireSetting;
import com.trtr.process.RockDamage;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

/**
 * 岩石损伤池的世界接线（docs/019 一）。损伤和温度记在区块附加数据 {@link RockData} 里；
 * 这里提供读写、热步进、淬冷、碎裂。别的模块从这里的公开静态方法接入。
 */
public final class RockBreak {
    /** 作用的来源；决定碎裂后得到什么（木楔沿层理取下石坯）。 */
    public enum Cause { HAMMER, WEDGE, THERMAL, BLAST, DRILL, IRON_WEDGE, PNEUMATIC }

    /** 每个已加载的服务端世界的瞬时状态，不存档。 */
    static final class LevelState {
        /** 有火源或热岩、需要每秒步进的区块。 */
        final LongOpenHashSet active = new LongOpenHashSet();
        /** 本刻损伤有变化、要同步给客户端的区块。 */
        final LongOpenHashSet syncQueue = new LongOpenHashSet();
        final RoofCollapse.Watch roof = new RoofCollapse.Watch();
    }

    private static final Map<ServerLevel, LevelState> STATES = new IdentityHashMap<>();

    static LevelState state(ServerLevel level) {
        return STATES.computeIfAbsent(level, key -> new LevelState());
    }

    static void forget(ServerLevel level) {
        STATES.remove(level);
    }

    // ---- 岩石判定

    public static boolean isNaturalRock(BlockState state) {
        return state.is(RockBreakModule.NATURAL_ROCK);
    }

    public static boolean isLayered(BlockState state) {
        return state.is(RockBreakModule.LAYERED_ROCK);
    }

    public static boolean isOre(BlockState state) {
        return state.is(Tags.Blocks.ORES) || state.is(RockBreakModule.ORE_ROCK);
    }

    /** 这个位置的岩石：天然岩石本身，或炮眼方块里记着的原岩；不是岩石返回 null。 */
    @Nullable
    public static BlockState rockAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (isNaturalRock(state)) return state;
        if (state.is(RockBreakModule.DRILL_HOLE.get()) && level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole) {
            return hole.original();
        }
        return null;
    }

    public static boolean isHeatSource(BlockState state) {
        if (state.getBlock() instanceof FirewoodStackBlock) return state.getValue(FirewoodStackBlock.LIT);
        return state.is(RockBreakModule.ROCK_HEATERS) && state.hasProperty(BlockStateProperties.LIT)
                && state.getValue(BlockStateProperties.LIT);
    }

    public static boolean touchesWater(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Direction side : Direction.values()) {
            if (level.getFluidState(cursor.setWithOffset(pos, side)).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    // ---- 数据读写

    @Nullable
    static RockData existing(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getChunkAt(pos).getExistingDataOrNull(RockBreakModule.ROCK_DATA.get());
    }

    static RockData data(ServerLevel level, BlockPos pos) {
        return level.getChunkAt(pos).getData(RockBreakModule.ROCK_DATA.get());
    }

    @Nullable
    static RockData.Cell cell(Level level, BlockPos pos) {
        RockData data = existing(level, pos);
        return data == null ? null : data.get(pos.asLong());
    }

    private static void dirty(ServerLevel level, BlockPos pos, boolean sync) {
        level.getChunkAt(pos).setUnsaved(true);
        if (sync) state(level).syncQueue.add(ChunkPos.asLong(pos));
    }

    /** 岩石温度变过之后：发红的档和上次同步出去的不同，就把这个区块排进同步（客户端画红裂纹）。 */
    private static void glowChanged(ServerLevel level, BlockPos pos, RockData.Cell cell) {
        if (RockData.glowOf(cell.temperature) != cell.glow) state(level).syncQueue.add(ChunkPos.asLong(pos));
    }

    /** 记录被清掉的那一格原来亮着：客户端那份也得熄。 */
    private static void glowCleared(ServerLevel level, BlockPos pos, @Nullable RockData.Cell cell) {
        if (cell != null && cell.glow > 0) state(level).syncQueue.add(ChunkPos.asLong(pos));
    }

    /** 损伤值 D（0～100）。客户端读到的是同步过来的值。 */
    public static float damageAt(Level level, BlockPos pos) {
        RockData.Cell cell = cell(level, pos);
        return cell == null ? 0 : cell.damage;
    }

    /** 岩石温度（K）；没有烧过就和周围一样。 */
    public static double temperatureAt(Level level, BlockPos pos) {
        RockData.Cell cell = cell(level, pos);
        return cell == null || !cell.hot() ? Atmosphere.ambientK(level, pos) : cell.temperature;
    }

    public static boolean isWedged(Level level, BlockPos pos) {
        RockData.Cell cell = cell(level, pos);
        return cell != null && cell.wedged;
    }

    public static boolean isPlayerPlaced(Level level, BlockPos pos) {
        RockData data = existing(level, pos);
        return data != null && data.placed.contains(pos.asLong());
    }

    static void markPlaced(ServerLevel level, BlockPos pos) {
        RockData data = data(level, pos);
        data.remove(pos.asLong());
        data.placed.add(pos.asLong());
        dirty(level, pos, true);
    }

    /** 方块没了（被挖、塌落、碎裂）：丢掉它的全部记录。 */
    static void clear(ServerLevel level, BlockPos pos) {
        RockData data = existing(level, pos);
        if (data == null) return;
        long key = pos.asLong();
        RockData.Cell cell = data.get(key);
        boolean placed = data.placed.remove(key);
        if (cell == null && !placed) return;
        if (cell != null) {
            data.remove(key);
            if (RockDamage.stage(cell.damage) > 0) level.destroyBlockProgress(crackId(pos), pos, -1);
        }
        dirty(level, pos, cell != null && (cell.damage > 0 || cell.glow > 0));
    }

    // ---- 损伤

    /**
     * 对一个岩石方块施加一次作用：D += 强度 ÷ R × 100。
     * @return 方块是否就此碎裂
     */
    public static boolean damage(ServerLevel level, BlockPos pos, double strength, Cause cause) {
        if (strength <= 0 || !level.isLoaded(pos)) return false;
        BlockState rock = rockAt(level, pos);
        if (rock == null) return false;
        return addDamage(level, pos, rock, RockDamage.increment(strength, RockHardness.of(rock, level, pos)), cause);
    }

    private static boolean addDamage(ServerLevel level, BlockPos pos, BlockState rock, double amount, Cause cause) {
        if (amount <= 0) return false;
        pos = pos.immutable();
        RockData.Cell cell = data(level, pos).getOrCreate(pos.asLong());
        int before = RockDamage.stage(cell.damage);
        cell.damage = (float) Math.min(RockDamage.BROKEN, cell.damage + amount);
        if (RockDamage.broken(cell.damage)) {
            shatter(level, pos, rock, cause);
            return true;
        }
        if (RockDamage.stage(cell.damage) != before) {
            showCracks(level, pos, cell.damage);
            level.playSound(null, pos, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 0.5F, 0.7F);
        }
        dirty(level, pos, true);
        return false;
    }

    /** D 到 100：矿石按自己的掉落表出矿块，层理岩被木楔裂下石坯，其余变成碎石堆。 */
    private static void shatter(ServerLevel level, BlockPos pos, BlockState rock, Cause cause) {
        double hardness = RockHardness.of(rock, level, pos);
        clear(level, pos);
        for (ShatterListener listener : SHATTER_LISTENERS) listener.shattered(level, pos, rock, cause);
        level.levelEvent(2001, pos, Block.getId(rock));
        if (cause == Cause.THERMAL) com.trtr.knowledge.Milestones.awardNear(level, pos, 16, com.trtr.knowledge.Milestones.FIRE_AND_WATER);
        if (isOre(rock)) {
            Block.dropResources(rock, level, pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        } else if ((cause == Cause.WEDGE && isLayered(rock)) || cause == Cause.IRON_WEDGE) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            Block.popResource(level, pos, StoneGrade.blank(hardness));
        } else {
            level.setBlock(pos, RockBreakModule.RUBBLE.get().withLayers(RubbleBlock.MAX_LAYERS), 3);
        }
    }

    /** 扩展点：岩石方块被损伤打碎（D 到 100）时通知，在方块换掉之前调用。井巷模块用它登记采空区。 */
    public interface ShatterListener {
        void shattered(ServerLevel level, BlockPos pos, BlockState rock, Cause cause);
    }

    private static final java.util.List<ShatterListener> SHATTER_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerShatterListener(ShatterListener listener) {
        SHATTER_LISTENERS.add(listener);
    }

    /** 把岩石方块变成带炮眼的岩石，炮眼开在北面。 */
    public static boolean makeDrillHole(ServerLevel level, BlockPos pos) {
        return makeDrillHole(level, pos, Direction.NORTH);
    }

    /** 把岩石方块变成带炮眼的岩石，炮眼开在 face 一面；原岩记在方块实体里，已有的损伤保留。 */
    public static boolean makeDrillHole(ServerLevel level, BlockPos pos, Direction face) {
        BlockState rock = level.getBlockState(pos);
        if (!isNaturalRock(rock)) return false;
        level.setBlock(pos, RockBreakModule.DRILL_HOLE.get().defaultBlockState().setValue(DrillHoleBlock.FACING, face), 3);
        if (level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole) hole.setOriginal(rock);
        RockData data = existing(level, pos);
        if (data != null) {
            RockData.Cell cell = data.get(pos.asLong());
            if (cell != null) cell.drill = 0;
            data.placed.remove(pos.asLong());
            data.prune(pos.asLong());
        }
        level.playSound(null, pos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 0.8F, 1.4F);
        return true;
    }

    /** 压缩空气的来源（井巷模块的储气罐）：给这个玩家的风钻供 mol 的气，供不上返回 false。 */
    public interface AirSupply {
        boolean draw(ServerLevel level, net.minecraft.world.entity.player.Player player, double mol);
    }

    private static volatile AirSupply airSupply = (level, player, mol) -> false;

    public static void setAirSupply(AirSupply supply) {
        airSupply = java.util.Objects.requireNonNull(supply);
    }

    static boolean drawAir(ServerLevel level, net.minecraft.world.entity.player.Player player, double mol) {
        return player.isCreative() || airSupply.draw(level, player, mol);
    }

    /** 钢钎在同一方块上再打一下；打满 20 下成炮眼。返回是否打成。 */
    public static boolean drillStrike(ServerLevel level, BlockPos pos, Direction face) {
        return drillStrike(level, pos, face, 1);
    }

    /** 同上，一击顶 strikes 下（风钻）。 */
    public static boolean drillStrike(ServerLevel level, BlockPos pos, Direction face, int strikes) {
        RockData.Cell cell = data(level, pos).getOrCreate(pos.asLong());
        cell.drill += strikes;
        dirty(level, pos, false);
        return cell.drill >= RockDamage.DRILL_HOLE_STRIKES && makeDrillHole(level, pos, face);
    }

    /** 在裂纹里打入一根干木楔。 */
    static boolean insertWedge(ServerLevel level, BlockPos pos) {
        RockData.Cell cell = cell(level, pos);
        if (cell == null || cell.wedged || cell.damage < RockDamage.WEDGE_MIN_DAMAGE) return false;
        cell.wedged = true;
        dirty(level, pos, false);
        return true;
    }

    // ---- 火烧法

    /** 一团火一秒给得出的热，烤着的几面岩石平分；给出去的从那团火里扣。 */
    private static void heat(ServerLevel level, BlockPos fire, java.util.List<BlockPos> faces) {
        com.trtr.process.Flame flame = faces.isEmpty() ? null : com.trtr.heat.Fires.at(level, fire);
        if (flame == null) return;
        double wanted = 0;
        for (BlockPos face : faces) wanted += FireSetting.heatWanted(temperatureAt(level, face));
        double share = wanted <= 0 ? 0 : Math.min(1, flame.give(wanted) / wanted);
        for (BlockPos face : faces) heat(level, face, FireSetting.heatWanted(temperatureAt(level, face)) * share);
    }

    private static void heat(ServerLevel level, BlockPos pos, double joules) {
        RockData.Cell cell = data(level, pos).getOrCreate(pos.asLong());
        double temperature = temperatureAt(level, pos) + joules / FireSetting.SKIN_J_PER_K;
        cell.temperature = (float) temperature;
        cell.peak = Math.max(cell.peak, cell.temperature);
        level.getChunkAt(pos).setUnsaved(true);
        state(level).active.add(ChunkPos.asLong(pos));
        glowChanged(level, pos, cell);
    }

    /** 登记一个火源（点燃的柴堆、营火）。它会加热相邻的岩石。 */
    public static void registerHeatSource(ServerLevel level, BlockPos pos) {
        if (data(level, pos).fires.add(pos.asLong())) level.getChunkAt(pos).setUnsaved(true);
        state(level).active.add(ChunkPos.asLong(pos));
    }

    static void chunkLoaded(ServerLevel level, LevelChunk chunk) {
        RockData data = chunk.getExistingDataOrNull(RockBreakModule.ROCK_DATA.get());
        if (data != null && data.hasHeat()) state(level).active.add(chunk.getPos().toLong());
    }

    static void chunkUnloaded(ServerLevel level, LevelChunk chunk) {
        LevelState state = STATES.get(level);
        if (state == null) return;
        state.active.remove(chunk.getPos().toLong());
        state.syncQueue.remove(chunk.getPos().toLong());
    }

    @Nullable
    private static RockData loaded(ServerLevel level, long chunkKey) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(chunkKey), ChunkPos.getZ(chunkKey));
        return chunk == null ? null : chunk.getExistingDataOrNull(RockBreakModule.ROCK_DATA.get());
    }

    /**
     * 热步进，每秒一次：火源旁的岩石从那团火里取热，其余热岩冷却 1%；
     * 碰到水的热岩淬冷；自然冷透的只结算三分之一的强度。
     */
    public static void stepSecond(ServerLevel level) {
        LevelState state = state(level);
        if (state.active.isEmpty()) return;
        LongOpenHashSet heated = new LongOpenHashSet();
        BlockPos.MutableBlockPos fire = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
        for (long chunkKey : state.active.toLongArray()) {
            RockData data = loaded(level, chunkKey);
            if (data == null) {
                state.active.remove(chunkKey);
                continue;
            }
            for (LongIterator fires = data.fires.iterator(); fires.hasNext();) {
                fire.set(fires.nextLong());
                if (!isHeatSource(level.getBlockState(fire))) {
                    fires.remove();
                    continue;
                }
                java.util.List<BlockPos> faces = new java.util.ArrayList<>(6);
                for (Direction side : Direction.values()) {
                    near.setWithOffset(fire, side);
                    if (level.isLoaded(near) && rockAt(level, near) != null && heated.add(near.asLong())) faces.add(near.immutable());
                }
                heat(level, fire, faces);
            }
        }
        for (long chunkKey : state.active.toLongArray()) {
            RockData data = loaded(level, chunkKey);
            if (data == null) continue;
            LongArrayList hot = new LongArrayList();
            for (Long2ObjectMap.Entry<RockData.Cell> entry : data.cells.long2ObjectEntrySet()) {
                if (entry.getValue().hot()) hot.add(entry.getLongKey());
            }
            for (int i = 0; i < hot.size(); i++) {
                long key = hot.getLong(i);
                BlockPos pos = BlockPos.of(key);
                RockData.Cell cell = data.get(key);
                if (cell == null) continue;
                BlockState rock = rockAt(level, pos);
                if (rock == null) {
                    data.remove(key);
                    continue;
                }
                if (touchesWater(level, pos)) {
                    quench(level, pos);
                    continue;
                }
                if (!heated.contains(key)) {
                    double around = Atmosphere.ambientK(level, pos);
                    cell.temperature = (float) FireSetting.coolStep(cell.temperature, around);
                    if (cell.temperature < around + FireSetting.SETTLED_ABOVE_K) {
                        settle(level, pos, rock, data, cell);
                        continue;
                    }
                    glowChanged(level, pos, cell);
                }
                if (cell.temperature >= FireSetting.MIN_SHOCK_K && level.random.nextInt(3) == 0) {
                    level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                            1, 0.3, 0.0, 0.3, 0.0);
                }
            }
            if (!data.hasHeat()) state.active.remove(chunkKey);
        }
    }

    /** 岩性怎么影响火烧法：看含石英多还是暗色矿物多，不只看硬度。 */
    private static double spall(BlockState rock) {
        return rock.is(RockBreakModule.QUARTZ_ROCK) ? FireSetting.QUARTZ_SPALL : rock.is(RockBreakModule.MAFIC_ROCK) ? FireSetting.MAFIC_SPALL : 1;
    }

    /** 自然冷透：按烧到过的最高温度结算三分之一的强度。石灰岩只是烧成了一层生石灰，不裂。 */
    private static void settle(ServerLevel level, BlockPos pos, BlockState rock, RockData data, RockData.Cell cell) {
        double strength = rock.is(RockBreakModule.CALCINING_ROCK) ? 0 : FireSetting.airCooledStrength(cell.peak);
        cell.temperature = 0;
        cell.peak = 0;
        glowCleared(level, pos, cell);
        cell.glow = 0;
        data.prune(pos.asLong());
        level.getChunkAt(pos).setUnsaved(true);
        if (strength > 0) {
            addDamage(level, pos, rock, FireSetting.pulseDamage(strength * spall(rock), RockHardness.of(rock, level, pos)), Cause.THERMAL);
        }
    }

    /**
     * 水碰到这个方块：热岩受一次 (T − 293) ÷ 25 的热震并回到常温，放出蒸汽；
     * 打了木楔的岩石木楔吸水膨胀；装了药的炮眼报废。水流到时自动调用，陶罐泼水也调这里。
     * @return 是否发生了什么
     */
    public static boolean quench(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        boolean acted = false;
        if (level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole) {
            acted = hole.soak(level);
        }
        BlockState rock = rockAt(level, pos);
        RockData data = existing(level, pos);
        RockData.Cell cell = data == null ? null : data.get(pos.asLong());
        if (rock == null || cell == null) return acted;
        pos = pos.immutable();
        if (cell.wedged) {
            cell.wedged = false;
            acted = true;
            level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.8F, 0.6F);
            if (damage(level, pos, RockDamage.WOODEN_WEDGE, Cause.WEDGE)) return true;
        }
        if (cell.hot() && rock.is(RockBreakModule.CALCINING_ROCK)) {
            // 火烧法对石灰岩无效且有害（docs/019）：烧出来的是生石灰，泼水爆沸，岩石不裂。
            boolean burnt = FireSetting.calcines(cell.peak);
            cell.temperature = 0;
            cell.peak = 0;
            glowCleared(level, pos, cell);
            cell.glow = 0;
            data.prune(pos.asLong());
            dirty(level, pos, false);
            if (burnt) slake(level, pos);
            return true;
        }
        if (cell.hot()) {
            double temperature = cell.temperature;
            double strength = FireSetting.quenchStrength(temperature);
            if (strength <= 0) strength = FireSetting.airCooledStrength(cell.peak);
            cell.temperature = 0;
            cell.peak = 0;
            glowCleared(level, pos, cell);
            cell.glow = 0;
            acted = true;
            if (temperature >= FireSetting.STEAM_K) steam(level, pos, temperature >= FireSetting.MIN_SHOCK_K);
            if (strength > 0 && addDamage(level, pos, rock,
                    FireSetting.pulseDamage(strength * spall(rock), RockHardness.of(rock, level, pos)), Cause.THERMAL)) {
                return true;
            }
        }
        data.prune(pos.asLong());
        dirty(level, pos, false);
        return acted;
    }

    private static void steam(ServerLevel level, BlockPos pos, boolean scalding) {
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 1.0F);
        level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                16, 0.6, 0.6, 0.6, 0.02);
        if (!scalding) return;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(FireSetting.STEAM_RADIUS))) {
            entity.hurt(level.damageSources().hotFloor(), 2.0F);
        }
    }

    /** 生石灰遇水爆沸：比蒸汽烫得重，溅出一份熟石灰。 */
    private static void slake(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.5F, 1.6F);
        level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 0.8, 0.8, 0.8, 0.05);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(FireSetting.STEAM_RADIUS))) {
            entity.hurt(level.damageSources().hotFloor(), FireSetting.SLAKING_SCALD);
        }
        net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "slaked_lime"))
                .ifPresent(lime -> Block.popResource(level, pos.above(), new ItemStack(lime)));
    }

    /**
     * 铁楔与羽楔（docs/019 一）：打进一个空炮眼，连同同一直线上相邻的炮眼一起各受一次强度 12 的作用；
     * 裂下来的是石坯，不论岩石有没有层理。
     * @return 受到作用的炮眼数
     */
    public static int splitRow(ServerLevel level, BlockPos pos) {
        int best = 1;
        Direction.Axis line = null;
        for (Direction.Axis axis : Direction.Axis.values()) {
            int run = 1;
            for (Direction.AxisDirection sign : Direction.AxisDirection.values()) {
                BlockPos.MutableBlockPos cursor = pos.mutable();
                Direction direction = Direction.get(sign, axis);
                for (int i = 0; i < RockDamage.WEDGE_ROW && emptyHole(level, cursor.move(direction)); i++) run++;
            }
            if (run > best) {
                best = run;
                line = axis;
            }
        }
        int struck = 0;
        java.util.List<BlockPos> holes = new java.util.ArrayList<>();
        holes.add(pos.immutable());
        if (line != null) {
            for (Direction.AxisDirection sign : Direction.AxisDirection.values()) {
                BlockPos.MutableBlockPos cursor = pos.mutable();
                Direction direction = Direction.get(sign, line);
                for (int i = 0; i < RockDamage.WEDGE_ROW && emptyHole(level, cursor.move(direction)); i++) holes.add(cursor.immutable());
            }
        }
        for (BlockPos hole : holes) {
            damage(level, hole, RockDamage.IRON_WEDGE, Cause.IRON_WEDGE);
            struck++;
        }
        return struck;
    }

    private static boolean emptyHole(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole && hole.charge() == 0;
    }

    // ---- 裂纹显示与同步

    /** 裂纹用原版的方块破坏进度包显示；负的编号不会和实体编号（玩家自己的挖掘进度）相撞。 */
    static int crackId(BlockPos pos) {
        return -1 - (pos.hashCode() & 0x3FFFFFFF);
    }

    static void showCracks(ServerLevel level, BlockPos pos, double damage) {
        int stage = RockDamage.stage(damage);
        level.destroyBlockProgress(crackId(pos), pos, stage == 0 ? -1 : stage * 3 - 1);
    }

    /** 客户端的破坏进度 20 秒后自己消失，所以每 5 秒给附近的玩家重发一次；顺便清掉已经不是岩石的记录。 */
    static void refreshCracks(ServerLevel level) {
        if (level.players().isEmpty()) return;
        LongOpenHashSet chunks = new LongOpenHashSet();
        for (ServerPlayer player : level.players()) {
            ChunkPos center = player.chunkPosition();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) chunks.add(ChunkPos.asLong(center.x + dx, center.z + dz));
            }
        }
        for (long chunkKey : chunks) {
            RockData data = loaded(level, chunkKey);
            if (data == null || data.cells.isEmpty()) continue;
            LongArrayList stale = null;
            for (Long2ObjectMap.Entry<RockData.Cell> entry : data.cells.long2ObjectEntrySet()) {
                BlockPos pos = BlockPos.of(entry.getLongKey());
                if (rockAt(level, pos) == null) {
                    if (stale == null) stale = new LongArrayList();
                    stale.add(entry.getLongKey());
                } else if (RockDamage.stage(entry.getValue().damage) > 0) {
                    showCracks(level, pos, entry.getValue().damage);
                }
            }
            if (stale != null) {
                for (int i = 0; i < stale.size(); i++) data.remove(stale.getLong(i));
                state(level).syncQueue.add(chunkKey);
            }
        }
    }

    /** 每刻末尾：把损伤有变化的区块同步出去，一个区块一刻最多一次。 */
    static void flushSync(ServerLevel level) {
        LevelState state = STATES.get(level);
        if (state == null || state.syncQueue.isEmpty()) return;
        for (long chunkKey : state.syncQueue) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(chunkKey), ChunkPos.getZ(chunkKey));
            if (chunk != null) chunk.syncData(RockBreakModule.ROCK_DATA.get());
        }
        state.syncQueue.clear();
    }

    private RockBreak() {}
}
