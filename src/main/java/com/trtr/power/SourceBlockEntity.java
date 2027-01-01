package com.trtr.power;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import com.trtr.network.TorqueCurve;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Muscle;
import com.trtr.process.Shafting;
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
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/**
 * 动力源（docs/018 动力源）：人力曲柄、畜力绞盘、下击水轮、上击水轮、风车。
 * 额定转速下有多少功率在 process.MechanicalPower，这里从世界里读出条件，再按 {@link Kind} 换成随转速变的扭矩。
 */
public class SourceBlockEntity extends MechanicalBlockEntity {
    /**
     * 每种动力源的劲怎么随转速变：停着时使得出额定扭矩的 stall 倍，到额定转速的 runaway 倍就使不上劲。
     * <ul>
     * <li>人：停着能把全身压上去，约两倍；手跟不上每分钟六十转。</li>
     * <li>牲口：起步能拉出平时两倍的劲，走得再快也快不出几成。</li>
     * <li>下击轮：水推桨叶，轮缘追上水流就没劲了，走到水流一半快时功率最大。</li>
     * <li>上击轮：靠水的重量。转得越慢每只斗里的水越满，所以慢下来功率也不掉，直到斗满为止；快了水被甩出来。</li>
     * <li>风车：和下击轮一个道理，帆尖追上风就空转。功率是风速的立方，合适的转速跟着风速走，所以风小的时候主要是转得慢，
     * 劲只掉到风速的平方。</li>
     * </ul>
     */
    public enum Kind {
        CRANK(2, 2, 1), WHIM(2, 1.4, 30), UNDERSHOT(2, 2, 30), OVERSHOT(2, 1.5, 40), WINDMILL(2, 2, 150);

        private final double stall, runaway, inertia;

        Kind(double stall, double runaway, double inertia) {
            this.stall = stall;
            this.runaway = runaway;
            this.inertia = inertia;
        }

        private TorqueCurve curve(double watts) {
            double best = Shafting.MILL * (this == WINDMILL ? Math.cbrt(watts / MechanicalPower.WINDMILL_MAX_WATTS) : 1);
            double torque = watts / best;
            TorqueCurve prime = TorqueCurve.prime(torque, best, stall, runaway);
            if (this != OVERSHOT) return prime;
            return speed -> speed >= Shafting.MILL ? prime.at(speed) : Math.min(stall * torque, watts / speed);
        }
    }

    private static final int CRANK_HOLD_TICKS = 30;
    private static final int FLOW_CACHE_TICKS = 100;
    private static final int ANIMAL_RANGE = 5;
    private static final int GUST_PERIOD_TICKS = 2400;

    private long crankedUntil = Long.MIN_VALUE;
    private long crankPaidUntil = Long.MIN_VALUE;
    private int fodder;
    /** 还没凑够一份的草料。 */
    private double eaten;
    private int flow;
    private boolean flowKnown;
    private long flowCheckedAt;
    private double output;
    /** 风车的帆：收着、破了；这场雷雨从什么时候开始扯着张开的帆。 */
    private boolean furled;
    private boolean torn;
    private long stormSince = -1;
    private long stormWarnedAt;

    public SourceBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.SOURCE_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        if (getBlockState().getBlock() instanceof WheelBlock wheel) return wheel.kind();
        if (getBlockState().getBlock() instanceof SourceMachineBlock machine) return machine.kind();
        return Kind.CRANK;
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

    /** 此刻在额定转速下出得了多少功率，W。转得快慢、使多大劲由 {@link #drive} 换算。 */
    public double supplyWatts() {
        output = level == null ? 0 : switch (kind()) {
            case CRANK -> level.getGameTime() <= crankedUntil ? MechanicalPower.CRANK_WATTS : 0;
            case WHIM -> fodder > 0 ? draughtWatts() : 0;
            case UNDERSHOT -> MechanicalPower.undershot(inFlowingWater(), frozen());
            case OVERSHOT -> overshotWatts();
            case WINDMILL -> furled || torn ? 0 : windmillWatts();
        };
        if (kind() == Kind.WINDMILL) storm();
        return output;
    }

    @Override
    public TorqueCurve drive() {
        double watts = supplyWatts();
        return watts > 0 ? kind().curve(watts) : null;
    }

    @Override
    public double ratedSpeed() {
        return Shafting.MILL;
    }

    @Override
    public double inertia() {
        return kind().inertia;
    }

    @Override
    protected boolean turnsInView() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        if (output <= 0) return;
        if (kind() == Kind.WHIM) {
            eaten += output / Muscle.Beast.OX.watts(); // what does twice the work eats twice as much
            fodder = Math.max(0, fodder - (int) eaten);
            eaten -= (int) eaten;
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

    /** 拴在杠上的牲口一起推，各出各的力。一头牲口一刻只推一座绞盘。 */
    private double draughtWatts() {
        double watts = 0;
        long now = level.getGameTime();
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(worldPosition).inflate(ANIMAL_RANGE), mob -> mob.isAlive() && mob.isLeashed() && !mob.isBaby())) {
            Muscle.Beast beast = beast(mob);
            if (beast == null) continue;
            CompoundTag mark = mob.getPersistentData();
            boolean elsewhere = mark.getLong(HARNESSED) != worldPosition.asLong() && mark.contains(HARNESSED) && Math.abs(now - mark.getLong(HARNESSED_AT)) <= 40;
            if (elsewhere) continue;
            mark.putLong(HARNESSED, worldPosition.asLong());
            mark.putLong(HARNESSED_AT, now);
            watts += beast.watts();
        }
        return watts;
    }

    private static final String HARNESSED = "trtr_whim", HARNESSED_AT = "trtr_whim_at";

    /** 这是哪种大牲口；拉不了东西的返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static Muscle.Beast beast(net.minecraft.world.entity.Entity animal) {
        return animal instanceof Cow ? Muscle.Beast.OX : animal instanceof Mule ? Muscle.Beast.MULE : animal instanceof Donkey ? Muscle.Beast.DONKEY
                : animal instanceof AbstractHorse ? Muscle.Beast.HORSE : null;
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

    /** 雷雨里帆还张着，扯满这么久就破。 */
    public static final int STORM_TICKS = 90 * 20;
    private static final int STORM_WARN_TICKS = 30 * 20;
    private static final double STORM_HEARD = 48;

    /**
     * 雷雨里不收帆，帆布会扯破：先吱嘎响、提醒附近的人，够久了才破。附近没有人就不算，免得出门一趟回来帆没了。
     * 历史上风大时磨坊主也是收帆，不是脱开传动：没有负载的风车转得更快。
     */
    private void storm() {
        if (!(level instanceof ServerLevel server)) return;
        boolean strained = output > 0 && server.isThundering() && com.trtr.integration.MachineHazards.enabled(server)
                && server.getNearestPlayer(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), STORM_HEARD, false) != null;
        strain(server, server.getGameTime(), strained);
    }

    /** 帆在 now 这一刻是不是正被扯着；测试直接调用，不用真等一场雷雨。 */
    public void strain(ServerLevel server, long now, boolean strained) {
        if (!strained) {
            stormSince = -1;
            return;
        }
        if (stormSince < 0 || now < stormSince) {
            stormSince = now;
            stormWarnedAt = now - STORM_WARN_TICKS;
        }
        if (now - stormSince >= STORM_TICKS) {
            torn = true;
            output = 0;
            stormSince = -1;
            setChanged();
            server.playSound(null, worldPosition, SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, 2.0F, 0.6F);
            tellNear(server, "message.trtr.windmill_torn");
        } else if (now - stormWarnedAt >= STORM_WARN_TICKS) {
            stormWarnedAt = now;
            server.playSound(null, worldPosition, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 2.0F, 0.5F);
            tellNear(server, "message.trtr.windmill_creaks");
        }
    }

    private void tellNear(ServerLevel server, String key) {
        for (var player : server.players()) {
            if (player.distanceToSqr(worldPosition.getCenter()) <= STORM_HEARD * STORM_HEARD) player.displayClientMessage(Component.translatable(key), true);
        }
    }

    private static net.minecraft.world.item.Item canvas() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "canvas"));
    }

    public boolean torn() {
        return torn;
    }

    public boolean furled() {
        return furled;
    }

    // —— 交互 ——

    @Override
    public boolean wants(ItemStack held) {
        return kind() == Kind.WHIM && fodderOf(held) > 0 || torn && held.is(canvas());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (torn) {
            torn = false;
            held.consume(1, player);
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
            player.displayClientMessage(Component.translatable("message.trtr.windmill_mended"), true);
            return;
        }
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
                    draughtWatts() > 0 ? "message.trtr.whim_fodder" : "message.trtr.whim_no_animal", fodder / 60).append(" · ").append(status()), true);
            default -> {
                if (torn) {
                    player.displayClientMessage(Component.translatable("message.trtr.windmill_torn"), true);
                    return;
                }
                if (kind() == Kind.WINDMILL && player.isShiftKeyDown()) {
                    furled = !furled;
                    setChanged();
                    level.playSound(null, worldPosition, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
                    player.displayClientMessage(Component.translatable(furled ? "message.trtr.windmill_furled" : "message.trtr.windmill_set"), true);
                    return;
                }
                recheckWater();
                player.displayClientMessage(Component.translatable("message.trtr.source_status", strength(), status()), true);
            }
        }
    }

    /** 水斗满不满、帆绷得紧不紧，看得出它使得上多大劲。 */
    private Component strength() {
        double most = switch (kind()) {
            case CRANK -> MechanicalPower.CRANK_WATTS;
            case WHIM -> Muscle.Beast.OX.watts();
            case UNDERSHOT -> MechanicalPower.UNDERSHOT_WATTS;
            case OVERSHOT -> MechanicalPower.OVERSHOT_WATTS_PER_HEAD;
            case WINDMILL -> MechanicalPower.WINDMILL_MAX_WATTS;
        };
        double share = supplyWatts() / most;
        return Component.translatable("sense.trtr." + (kind() == Kind.WINDMILL ? "sails." : "wheel.")
                + (share <= 0 ? "none" : share < 0.3 ? "weak" : share < 0.75 ? "half" : "full"));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("fodder", fodder);
        if (furled) tag.putBoolean("furled", true);
        if (torn) tag.putBoolean("torn", true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fodder = tag.getInt("fodder");
        furled = tag.getBoolean("furled");
        torn = tag.getBoolean("torn");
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
