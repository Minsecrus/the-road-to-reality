package com.trtr.power;

import com.trtr.chem.Solution;
import com.trtr.compat.api.Climate;
import com.trtr.network.TorqueCurve;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Muscle;
import com.trtr.process.Shafting;
import com.trtr.process.WaterScale;
import com.trtr.water.Waters;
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
    private static final int ANIMAL_RANGE = 5;
    private static final int GUST_PERIOD_TICKS = 2400;

    private long crankedUntil = Long.MIN_VALUE;
    private long crankPaidUntil = Long.MIN_VALUE;
    private int fodder;
    /** 还没凑够一份的草料。 */
    private double eaten;
    private double output;
    /** 这一秒给轮子留下的水，mB；上击水轮记在最上面那一格。 */
    private double reserved;
    private long reservedAt = -1;
    /** 水轮为什么没有出力：看样子知道，右键也说。 */
    private Trouble trouble = Trouble.NONE;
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
            case UNDERSHOT -> undershotWatts();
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
            if (ratio > 0) spend();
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

    private enum Trouble { NONE, DRY, FROZEN, DROWNED }

    /** 每一格轮子只知道自己；水从最上面那一格进，从最下面那一格出，一路推过每一格。 */
    private SourceBlockEntity end(Direction way) {
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        SourceBlockEntity last = this;
        while (level.getBlockEntity(cursor.move(way)) instanceof SourceBlockEntity next && next.getBlockState().is(getBlockState().getBlock())) {
            last = next;
        }
        return last;
    }

    /** 轮子底下的水往哪里排：正下方，那里实着就从两侧。都堵着返回 null，水没处去，轮子泡在水里转不动。 */
    private BlockPos tail() {
        BlockPos bottom = end(Direction.DOWN).worldPosition;
        ServerLevel server = (ServerLevel) level;
        if (Waters.room(server, bottom.below()) > 1) return bottom.below();
        Direction.Axis axis = getBlockState().getValue(WheelBlock.AXIS);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side.getAxis() != axis && Waters.drains(server, bottom.relative(side))) return bottom.relative(side);
        }
        return null;
    }

    /** 上击水轮顶上这一秒能接多少水；只由最上面那一格去问，别的格子问它。 */
    private double feed() {
        long now = level.getGameTime();
        if (reservedAt == now) return reserved;
        reservedAt = now;
        reserved = 0;
        BlockPos above = worldPosition.above();
        if (!level.getFluidState(above).is(FluidTags.WATER)) {
            trouble = Trouble.DRY;
        } else if (Climate.isFreezing(level, worldPosition)) {
            trouble = Trouble.FROZEN;
        } else if (tail() instanceof BlockPos tail) {
            ServerLevel server = (ServerLevel) level;
            reserved = Waters.reserve(server, above, Math.min(WaterScale.overshotIntakeMb(), Waters.room(server, tail)), worldPosition);
            trouble = reserved > 0 ? Trouble.NONE : Trouble.DRY;
        } else {
            trouble = Trouble.DROWNED;
        }
        show();
        return reserved;
    }

    /** 每格轮子吃一格落差；叠得越高落差越大，用的是同一股水。 */
    private double overshotWatts() {
        if (!(level instanceof ServerLevel)) return 0;
        SourceBlockEntity top = end(Direction.UP);
        double flow = top.feed();
        trouble = top.trouble;
        return WaterScale.overshotWatts(flow, 1);
    }

    /** 下击水轮只吃流速：河里看这一段流得多快，别处看水从多高淌下来。 */
    private double undershotWatts() {
        reserved = 0;
        if (!(level instanceof ServerLevel server)) return 0;
        BlockPos below = worldPosition.below();
        if (Climate.isFreezing(level, worldPosition)) {
            trouble = Trouble.FROZEN;
            show();
            return 0;
        }
        double speed = Waters.speed(server, below);
        double[] race = Waters.race(server, below);
        if (race != null) { // right under a sluice: the jet out of it
            speed = race[0];
            reserved = Math.min(WaterScale.undershotIntakeMb(speed), race[1]);
        } else if (speed > 0) {
            reserved = Waters.skim(server, below, WaterScale.undershotIntakeMb(speed), worldPosition);
        } else if (Waters.running(server, below)) {
            double drop = Waters.surface(server, below) - Waters.datum(server, below) - 1 / 9.0 - below.getY()
                    - level.getFluidState(below).getOwnHeight();
            speed = Math.sqrt(2 * 9.81 * Math.max(0, drop));
            reserved = Waters.reserve(server, below, WaterScale.undershotIntakeMb(speed), worldPosition);
        }
        trouble = reserved > 0 ? Trouble.NONE : Trouble.DRY;
        return WaterScale.undershotWatts(reserved, speed);
    }

    /** 站在旁边看得出为什么不转：冻住的挂着冰屑，泡在尾水里的冒气泡，没水的什么也没有。 */
    private void show() {
        if (!(level instanceof ServerLevel server) || trouble != Trouble.FROZEN && trouble != Trouble.DROWNED) return;
        server.sendParticles(trouble == Trouble.FROZEN ? ParticleTypes.SNOWFLAKE : ParticleTypes.BUBBLE_POP,
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.3, worldPosition.getZ() + 0.5, 3, 0.4, 0.3, 0.4, 0.01);
    }

    /** 轴上用了几成的力，就放过几成的水：守轮子的人会收小闸门。用过的水从轮底走。 */
    private void spend() {
        if (!(level instanceof ServerLevel server) || reserved <= 0) return;
        double water = reserved * drawn(output);
        reserved = 0;
        reservedAt = -1;
        if (kind() == Kind.UNDERSHOT) {
            BlockPos below = worldPosition.below();
            if (Waters.race(server, below) != null || Waters.living(server, below)) return; // it never left the river
            Waters.release(server, below, Waters.draw(server, below, water, worldPosition), worldPosition);
            return;
        }
        BlockPos tail = tail();
        Solution used = Waters.draw(server, worldPosition.above(), water, worldPosition);
        if (tail != null) Waters.release(server, tail, used, worldPosition);
    }

    /** 让水的缓存作废（水槽改动后）。 */
    public void recheckWater() {
        reservedAt = -1;
        Waters.recheck(level);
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
            com.trtr.life.PlantFood.droppings(this, held);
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
                Component strength = strength();
                player.displayClientMessage(Component.translatable("message.trtr.source_status", trouble == Trouble.NONE ? strength
                        : Component.translatable("message.trtr.wheel_" + trouble.name().toLowerCase(java.util.Locale.ROOT)), status()), true);
            }
        }
    }

    /** 大河下游的流速，m/s：下击水轮的劲足不足和它比。 */
    private static final double BIG_RIVER_SPEED = 1.1;

    /** 水斗满不满、帆绷得紧不紧，看得出它使得上多大劲。 */
    private Component strength() {
        double most = switch (kind()) {
            case CRANK -> MechanicalPower.CRANK_WATTS;
            case WHIM -> Muscle.Beast.OX.watts();
            case UNDERSHOT -> WaterScale.undershotWatts(WaterScale.undershotIntakeMb(BIG_RIVER_SPEED), BIG_RIVER_SPEED);
            case OVERSHOT -> WaterScale.overshotWatts(WaterScale.overshotIntakeMb(), 1);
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

    private static volatile java.util.function.ToDoubleBiFunction<net.minecraft.world.level.Level, BlockPos> windFactor =
            (level, pos) -> 1.0;

    /** 扩展点：风车功率的气候系数（默认 1）。 */
    public static void setWindFactor(java.util.function.ToDoubleBiFunction<net.minecraft.world.level.Level, BlockPos> factor) {
        windFactor = java.util.Objects.requireNonNull(factor);
    }
}
