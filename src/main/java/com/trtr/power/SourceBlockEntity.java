package com.trtr.power;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/**
 * 动力源（docs/018 动力源）：人力曲柄、畜力绞盘、下击水轮、上击水轮、风车。
 * 功率规则在 process.MechanicalPower，这里只负责从世界里读出条件。
 */
public class SourceBlockEntity extends MechanicalBlockEntity {
    public enum Kind { CRANK, WHIM, UNDERSHOT, OVERSHOT, WINDMILL }

    private static final int CRANK_HOLD_TICKS = 30;
    private static final int FLOW_CACHE_TICKS = 100;
    private static final int ANIMAL_RANGE = 5;
    private static final int GUST_PERIOD_TICKS = 2400;

    private long crankedUntil = Long.MIN_VALUE;
    private long crankPaidUntil = Long.MIN_VALUE;
    private int fodder;
    private int flow;
    private boolean flowKnown;
    private long flowCheckedAt;
    private double output;

    public SourceBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.SOURCE_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        if (getBlockState().getBlock() instanceof WheelBlock wheel) return wheel.kind();
        if (getBlockState().getBlock() instanceof SourceMachineBlock machine) return machine.kind();
        return Kind.CRANK;
    }

    /** 上次结算时的输出功率，W。 */
    public double output() {
        return output;
    }

    public int fodderSeconds() {
        return fodder;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        if (kind() == Kind.OVERSHOT && side.getAxis() == Direction.Axis.Y) {
            // Stacked overshot wheel blocks form one wheel.
            return other.getBlockState().is(getBlockState().getBlock())
                    && other.getBlockState().getValue(WheelBlock.AXIS) == getBlockState().getValue(WheelBlock.AXIS);
        }
        return super.connects(side, other) && !other.isReciprocating();
    }

    @Override
    public double supplyWatts() {
        output = level == null ? 0 : switch (kind()) {
            case CRANK -> level.getGameTime() <= crankedUntil ? MechanicalPower.CRANK_WATTS : 0;
            case WHIM -> fodder > 0 && hasDraughtAnimal() ? MechanicalPower.WHIM_WATTS : 0;
            case UNDERSHOT -> MechanicalPower.undershot(inFlowingWater(), frozen());
            case OVERSHOT -> overshotWatts();
            case WINDMILL -> windmillWatts();
        };
        return output;
    }

    @Override
    protected void work(double ratio) {
        if (output <= 0) return;
        if (kind() == Kind.WHIM) {
            fodder--;
            setChanged();
        }
        if (kind() == Kind.UNDERSHOT || kind() == Kind.OVERSHOT) {
            com.trtr.integration.ProgressLinks.waterWheelTurning(level, worldPosition);
        }
        if (level instanceof ServerLevel server && (kind() == Kind.UNDERSHOT || kind() == Kind.OVERSHOT)
                && server.getGameTime() % 3 == 0) {
            server.sendParticles(ParticleTypes.SPLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 0.1,
                    worldPosition.getZ() + 0.5, 4, 0.3, 0.05, 0.3, 0.02);
        }
    }

    // —— 人力曲柄 ——

    /** 摇一下：之后 1.5 秒内出力。按住右键时每 4 刻触发一次，所以是连续的。饥饿按出力时间计。 */
    public void crank(Player player) {
        long now = level.getGameTime();
        if (now >= crankPaidUntil) {
            player.causeFoodExhaustion(MechanicalPower.CRANK_EXHAUSTION_PER_SECOND);
            crankPaidUntil = now + 20;
            level.playSound(null, worldPosition, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.3F, 1.4F);
        }
        crankedUntil = now + CRANK_HOLD_TICKS;
    }

    // —— 畜力绞盘 ——

    private boolean hasDraughtAnimal() {
        AABB area = new AABB(worldPosition).inflate(ANIMAL_RANGE);
        return !level.getEntitiesOfClass(Mob.class, area,
                mob -> (mob instanceof Cow || mob instanceof AbstractHorse) && mob.isAlive() && mob.isLeashed()).isEmpty();
    }

    /** 加草料；装不下返回 false。 */
    public boolean feed(int seconds) {
        if (fodder + seconds > MechanicalPower.FODDER_CAPACITY_SECONDS) return false;
        fodder += seconds;
        setChanged();
        return true;
    }

    private static int fodderOf(ItemStack stack) {
        if (stack.is(Items.WHEAT)) return MechanicalPower.FODDER_SECONDS_PER_WHEAT;
        if (stack.is(Items.HAY_BLOCK)) return 9 * MechanicalPower.FODDER_SECONDS_PER_WHEAT;
        return 0;
    }

    // —— 水轮 ——

    private boolean frozen() {
        return freezeTest.test(level, worldPosition);
    }

    private boolean isWater(BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
    }

    private boolean inFlowingWater() {
        BlockPos below = worldPosition.below();
        if (!isWater(below)) return false;
        FluidState fluid = level.getFluidState(below);
        return !fluid.isSource() || fluid.getFlow(level, below).lengthSqr() > 1.0E-4;
    }

    /** 这一格在轮子里从上往下数第几格（0 起）；轮顶没有水返回 -1。 */
    private int depthBelowFeed() {
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        for (int depth = 0; depth < MechanicalPower.OVERSHOT_MAX_HEAD * 2; depth++) {
            cursor.move(Direction.UP);
            BlockState above = level.getBlockState(cursor);
            if (above.is(getBlockState().getBlock())) continue;
            return isWater(cursor) ? depth : -1;
        }
        return -1;
    }

    private BlockPos feedPos(int depth) {
        return worldPosition.above(depth + 1);
    }

    /** 每格轮子贡献一格落差的功率；只有最上面 4 格算数，整只轮子合计 ≤ 1600 W。 */
    private double overshotWatts() {
        int depth = depthBelowFeed();
        if (depth < 0 || depth >= MechanicalPower.OVERSHOT_MAX_HEAD) return 0;
        long now = level.getGameTime();
        if (!flowKnown || now - flowCheckedAt >= FLOW_CACHE_TICKS || now < flowCheckedAt) {
            flow = countSources(feedPos(depth));
            flowCheckedAt = now;
            flowKnown = true;
        }
        return MechanicalPower.overshot(1, flow, frozen());
    }

    /** 流量：从引水口沿水体往上游找，16 格内的水源方块数，封顶 8。不往引水口以下找。 */
    private int countSources(BlockPos feed) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(feed);
        seen.add(feed);
        int sources = 0;
        while (!queue.isEmpty() && sources < MechanicalPower.FLOW_CAP) {
            BlockPos current = queue.poll();
            if (level.getFluidState(current).isSource()) sources++;
            for (Direction side : Direction.values()) {
                BlockPos next = current.relative(side);
                if (next.getY() < feed.getY() || next.distManhattan(feed) > MechanicalPower.FLOW_SEARCH) continue;
                if (isWater(next) && seen.add(next)) queue.add(next);
            }
        }
        return sources;
    }

    /** 让流量缓存作废（水槽改动后）。 */
    public void recheckWater() {
        flowKnown = false;
    }

    // —— 风车 ——

    private double windmillWatts() {
        // The heightmap, not sky light: light is updated late, the heightmap at once.
        if (!level.dimensionType().hasSkyLight() || level.getHeight(Heightmap.Types.MOTION_BLOCKING,
                worldPosition.getX(), worldPosition.getZ()) > worldPosition.getY() + 1) {
            return 0;
        }
        int open = 0;
        int sampled = 0;
        for (int dx = -2; dx <= 2; dx += 2) {
            for (int dz = -2; dz <= 2; dz += 2) {
                if (dx == 0 && dz == 0) continue;
                BlockPos sample = worldPosition.offset(dx, 0, dz);
                sampled++;
                if (!level.isLoaded(sample) || level.getBlockState(sample).getCollisionShape(level, sample).isEmpty()) open++;
            }
        }
        MechanicalPower.Weather weather = level.isThundering() ? MechanicalPower.Weather.THUNDER
                : level.isRaining() ? MechanicalPower.Weather.RAIN : MechanicalPower.Weather.CLEAR;
        double phase = Math.floorMod(level.getGameTime() + worldPosition.hashCode(), GUST_PERIOD_TICKS) / (double) GUST_PERIOD_TICKS;
        double gust = 0.5 + 0.5 * Math.sin(phase * 2 * Math.PI);
        return MechanicalPower.windmill(worldPosition.getY(), weather, (double) open / sampled, gust)
                * windFactor.applyAsDouble(level, worldPosition);
    }

    // —— 交互 ——

    @Override
    public boolean wants(ItemStack held) {
        return kind() == Kind.WHIM && fodderOf(held) > 0;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (feed(fodderOf(held))) {
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        player.displayClientMessage(Component.translatable("message.trtr.whim_fodder", fodder / 60), true);
    }

    @Override
    public void useEmpty(Player player) {
        switch (kind()) {
            case CRANK -> crank(player);
            case WHIM -> player.displayClientMessage(Component.translatable(
                    hasDraughtAnimal() ? "message.trtr.whim_fodder" : "message.trtr.whim_no_animal", fodder / 60), true);
            default -> {
                recheckWater();
                player.displayClientMessage(Component.translatable("message.trtr.source_status", watts(supplyWatts()), status()), true);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("fodder", fodder);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fodder = tag.getInt("fodder");
    }

    // —— 气候接缝（compat-world）：默认只看群系，季节模组接入时由 com.trtr.compat 换掉 ——

    private static volatile java.util.function.BiPredicate<net.minecraft.world.level.Level, BlockPos> freezeTest =
            (level, pos) -> level.getBiome(pos).value().coldEnoughToSnow(pos);
    private static volatile java.util.function.ToDoubleBiFunction<net.minecraft.world.level.Level, BlockPos> windFactor =
            (level, pos) -> 1.0;

    /** 扩展点：水轮封冻的判据（默认：群系冷到会下雪）。 */
    public static void setFreezeTest(java.util.function.BiPredicate<net.minecraft.world.level.Level, BlockPos> test) {
        freezeTest = java.util.Objects.requireNonNull(test);
    }

    /** 扩展点：风车功率的气候系数（默认 1）。 */
    public static void setWindFactor(java.util.function.ToDoubleBiFunction<net.minecraft.world.level.Level, BlockPos> factor) {
        windFactor = java.util.Objects.requireNonNull(factor);
    }
}
