package com.trtr.heat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.trtr.chem.Solution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.InlineDevice;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.ironworks.Device;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Heated;
import com.trtr.process.Evaporative;
import com.trtr.process.PipeFlow;
import com.trtr.process.Solutions;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 冷却塔的一格：木板条，里面绕着一圈盘管。往上摞、往旁边拼，连着的算一座塔；越高抽风越猛，占地越大带走的热越多。
 * 底下踩着的水（一只缸、一只罐，或者一池水）一遍遍淋下来，蒸发掉一点，把热带走；没有水就只剩风。
 *
 * <p>热从两处来：挨着塔的设备（蒸汽机的冷凝器、压缩机）把不要的热直接交给它（{@link WasteHeat.Taker}）；
 * 管子从左右两头穿过去，里面的热水、母液也在这里凉下来（{@link InlineDevice}）。规则在 {@link Evaporative}。
 */
public final class CoolingTower extends BlockEntity implements Device, WasteHeat.Taker, InlineDevice, Heated {
    private static final PipeFlow.Bore COIL = new PipeFlow.Bore(0.05, 130);
    /** 一格里的盘管约一平方米，里外都是水。 */
    private static final double COIL_W_PER_K = 1000;
    /** 塔的样子五秒看一次。 */
    private static final int SURVEY_TICKS = 100;

    /** 连着的一座塔。每一格都指着同一份，所以这一秒还剩多少本事也只有一个数。 */
    private static final class Body {
        final List<BlockPos> foot = new ArrayList<>(), tops = new ArrayList<>();
        Evaporative.Tower shape = new Evaporative.Tower(0, 0, 0);
        long until;
        /** 这一秒已经用掉几成；上一秒带走了多少热、蒸掉多少水。 */
        double used, joules, water, lastJoules, lastWater;
        double airK, wetBulbK;
        boolean wet;
        double owed;
    }

    private Body body;
    private double inK = Double.NaN, outK = Double.NaN;

    public CoolingTower(BlockPos pos, BlockState state) {
        super(HeatModule.COOLING_TOWER_ENTITY.get(), pos, state);
    }

    // ---- 认塔

    private Body body() {
        long now = level.getGameTime();
        if (body == null || now >= body.until || now < body.until - SURVEY_TICKS) survey(now);
        return body;
    }

    private void survey(long now) {
        Body made = new Body();
        made.until = now + SURVEY_TICKS;
        Set<BlockPos> cells = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        cells.add(worldPosition);
        queue.add(worldPosition);
        int inlets = 0;
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            if (level.getBlockEntity(cell) instanceof CoolingTower each) {
                if (each.body != null && each.body != made) {
                    made.owed = Math.max(made.owed, each.body.owed);
                    made.lastJoules = Math.max(made.lastJoules, each.body.lastJoules);
                    made.lastWater = Math.max(made.lastWater, each.body.lastWater);
                }
                each.body = made;
            }
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (level.isLoaded(next) && level.getBlockState(next).is(HeatModule.COOLING_TOWER.get()) && cells.add(next)) queue.add(next);
            }
        }
        for (BlockPos cell : cells) {
            if (!cells.contains(cell.below())) {
                made.foot.add(cell);
                for (Direction side : Direction.Plane.HORIZONTAL) if (open(cell.relative(side))) inlets++;
            }
            if (!cells.contains(cell.above()) && open(cell.above())) made.tops.add(cell);
        }
        // A column roofed over draws nothing; the height that counts is what stands on the average square of ground.
        made.shape = new Evaporative.Tower(Math.min(made.foot.size(), made.tops.size()), made.foot.isEmpty() ? 0 : (double) cells.size() / made.foot.size(), inlets);
        airs(made);
    }

    private boolean open(BlockPos pos) {
        return level.isLoaded(pos) && level instanceof ServerLevel server && Atmosphere.passable(server, pos);
    }

    private void airs(Body tower) {
        tower.airK = Atmosphere.ambientK(level, worldPosition);
        tower.wetBulbK = Atmosphere.wetBulbK(level, worldPosition);
        tower.wet = false;
        for (BlockPos cell : tower.foot) tower.wet |= water(cell) > 0;
    }

    /** 新的一秒：上一秒蒸掉的水从底下扣，本事重新算。 */
    private void turn() {
        body.owed += body.water;
        body.lastJoules = body.joules;
        body.lastWater = body.water;
        body.joules = body.water = body.used = 0;
        for (BlockPos cell : body.foot) {
            if (body.owed <= 1e-6) break;
            body.owed -= draw(cell, body.owed);
        }
        body.owed = Math.min(body.owed, 1); // dry: what was not there did not evaporate
        airs(body);
    }

    /** cell 这一格脚下有多少水淋得上来，mB。 */
    private double water(BlockPos cell) {
        BlockPos below = cell.below();
        if (!level.isLoaded(below)) return 0;
        if (level.getBlockEntity(below) instanceof VesselBlockEntity vessel) return vessel.solution().waterMb();
        return level.getFluidState(below).is(net.minecraft.tags.FluidTags.WATER) ? 1000 : 0;
    }

    /** 蒸掉的只是水，里面的盐和钙留在缸里，越来越浓。 */
    private double draw(BlockPos cell, double milliBuckets) {
        BlockPos below = cell.below();
        if (!level.isLoaded(below) || !(level instanceof ServerLevel server)) return 0;
        if (level.getBlockEntity(below) instanceof VesselBlockEntity vessel) {
            double had = vessel.solution().waterMb();
            if (had > 0) vessel.evaporate(Math.min(milliBuckets, had), false);
            return had - vessel.solution().waterMb();
        }
        return level.getFluidState(below).is(net.minecraft.tags.FluidTags.WATER) ? Waters.draw(server, below, milliBuckets, worldPosition).waterMb() : 0;
    }

    // ---- 带走热

    /** 这一秒，对 kelvin 度的东西还带得走多少焦耳。 */
    private double room(double kelvin) {
        Body tower = body();
        return (1 - tower.used) * most(tower, kelvin);
    }

    private static double most(Body tower, double kelvin) {
        return tower.wet ? Evaporative.most(tower.shape, kelvin, tower.wetBulbK) : Evaporative.dry(tower.shape, kelvin, tower.airK);
    }

    private void carry(double joules, double kelvin) {
        Body tower = body();
        double most = most(tower, kelvin);
        if (most <= 0 || joules <= 0) return;
        tower.used = Math.min(1, tower.used + joules / most);
        tower.joules += joules;
        if (tower.wet) tower.water += Evaporative.evaporated(tower.shape, joules, kelvin, tower.wetBulbK, tower.airK);
    }

    @Override
    public double takeHeat(double joules, double kelvin) {
        if (level == null || level.isClientSide()) return 0;
        double taken = Math.min(joules, room(kelvin));
        carry(taken, kelvin);
        return taken;
    }

    @Override
    public boolean discards() {
        return true;
    }

    @Override
    public PipeFlow.Bore bore() {
        return COIL;
    }

    @Override
    public double metres() {
        return 10;
    }

    @Override
    public Solution through(Solution liquid) {
        double in = liquid.temperatureK(), capacity = Solutions.heatCapacity(liquid);
        if (capacity <= 0) return liquid;
        Body tower = body();
        double floor = tower.wet ? tower.wetBulbK : tower.airK;
        if (in <= floor) return liquid;
        double drop = Math.min(room(in) / capacity, (in - floor) * (1 - Math.exp(-COIL_W_PER_K / capacity)));
        return liquid.atTemperature(in - drop);
    }

    @Override
    public void passed(Solution before, Solution after) {
        inK = before.temperatureK();
        outK = after.temperatureK();
        carry(Solutions.heatCapacity(before) * (inK - outK), inK);
    }

    // ---- 看得见的

    @Override
    public void stepSecond() {
        if (!(level instanceof ServerLevel server)) return;
        Body tower = body();
        if (!tower.foot.isEmpty() && tower.foot.getFirst().equals(worldPosition)) turn(); // one of them keeps the time for all
        DeviceBlock.setLit(level, worldPosition, tower.wet && tower.lastJoules > 1);
        if (!tower.tops.contains(worldPosition) || tower.lastWater <= 0.01) return;
        // The plume: the vapour condenses as soon as it meets cold air, and in a dry heat hardly shows at all.
        double cold = Math.clamp((303 - tower.airK) / 20, 0.15, 1), share = tower.lastWater / tower.tops.size();
        int puffs = (int) Math.ceil(Math.min(8, share / 4) * cold);
        server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, puffs, 0.3, 0.2, 0.3, 0.03);
        if (level.random.nextInt(4) == 0) level.playSound(null, worldPosition, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.4F, 1.3F);
    }

    /** 整座塔上一秒带走多少热，W；蒸掉多少水，mB。 */
    public double watts() {
        return body == null ? 0 : body().lastJoules;
    }

    public double evaporating() {
        return body == null ? 0 : body().lastWater;
    }

    /** 塔里此刻降得到的底温：有水淋着是湿球温度，干塔是气温。 */
    public double sinkK() {
        Body tower = body();
        return tower.wet ? tower.wetBulbK : tower.airK;
    }

    /** 塔通着风、脚下有水：正在靠蒸发降温。 */
    public boolean wet() {
        Body tower = body();
        return tower.wet && tower.shape.plan() > 0 && tower.shape.inlets() > 0;
    }

    /** 紧挨着 pos、正在淋水通风的冷却塔；没有返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static CoolingTower beside(net.minecraft.world.level.Level level, BlockPos pos) {
        if (level == null) return null;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof CoolingTower tower && tower.wet()) return tower;
        }
        return null;
    }

    /** 管子里的水出来几度；没接管子是塔里的湿球温度。 */
    @Override
    public double measuredK() {
        return Double.isNaN(outK) ? body().wetBulbK : outK;
    }

    @Override
    public boolean wants(ItemStack held) {
        return false;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {}

    @Override
    public void useEmpty(Player player) {
        Body tower = body();
        String state = tower.shape.plan() <= 0 || tower.shape.inlets() <= 0 ? "stifled" : !tower.wet ? "dry" : tower.lastJoules > 1 ? "working" : "idle";
        player.displayClientMessage(Component.translatable("message.trtr.cooling_tower." + state, Senses.heat(this, measuredK()), String.format(java.util.Locale.ROOT, "%.1f", tower.lastWater)), true);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (body != null) body.until = 0;
    }
}
