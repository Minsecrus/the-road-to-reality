package com.trtr.electric;

import java.util.Set;

import com.trtr.chem.Solution;
import com.trtr.compat.api.Climate;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.network.TorqueCurve;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.EngineGoverning;
import com.trtr.process.Shafting;
import com.trtr.process.WaterScale;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水轮机（docs/058）：机械动力源，接轴带发电机。正上方连着一根水柱（压力钢管），用过的水从底下或侧面出去。
 * 出力 = 流量 × 落差。落差是水柱顶上那片水面到尾水面：蓄在高处的水按格数算；引的是河水，
 * 还要加上这条河从取水口到尾水口一路降下来的那一份，所以把河湾的两头接起来就有落差。
 * 水头越高过的水越多（{@link WaterScale#turbineIntakeMb}）。
 *
 * <p>导叶由机座里的调速器开关，轴上用多少就开多大，转速稳在额定上：十九世纪八十年代起，带发电机的水轮机都配着调速器，
 * 因为电灯受不了转速忽快忽慢。
 *
 * <p>轴上有别的动力带着它，又给了红石信号（或者蹲下扳过手柄），它就倒过来当水泵：从尾水那头吸，顺着水柱压回上池。
 * 一九三〇年代起的抽水蓄能电站就是这样一台机器两头用。电多的时候抽，缺电的时候放。导叶跟着轴速开：动力多就多抽，少就少抽。
 */
public class TurbineBlockEntity extends MechanicalBlockEntity implements Measured {
    private double head;
    private double flow;
    private BlockPos intake;
    private BlockPos tail;
    private double output;
    private boolean frozen;
    /** 上一秒真正过了多少水、给了轴多少功率：闸门跟着负荷开。 */
    private double passed;
    private double delivered;
    /** 手柄扳在抽水那边。 */
    private boolean handle;
    /** 抽水的时候导叶开几成：轴拖得动就开大，拖慢了就关小。 */
    private double vanes = VANES_LEAST;
    /** 抽水时水压到哪一格。 */
    private BlockPos delivery;
    /** 开过机以来：抽水吃掉的、放水给出的轴功，J。 */
    private double spent, returned;

    private static final double VANES_LEAST = 0.02;
    /** 转得比这慢，轮子甩不出那么高的水头，水压不上去：离心泵的扬程同转速的平方成正比，零流量时也只高出额定四分之一。 */
    private static final double LIFTS_FROM = 0.89;

    public TurbineBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.TURBINE_ENTITY.get(), pos, state);
    }

    /** 上一次看到的落差，格。 */
    public double head() {
        return head;
    }

    /** 上一秒给它留下的水，mB。 */
    public double flow() {
        return flow;
    }

    public double output() {
        return output;
    }

    private BlockPos topOfPenstock() {
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        BlockPos top = null;
        while (level.isLoaded(cursor.move(Direction.UP)) && level.getFluidState(cursor).is(FluidTags.WATER)) top = cursor.immutable();
        return top;
    }

    /** 尾水口：底下或侧面放得出水的地方，挑尾水面最低的。 */
    private void survey(ServerLevel server) {
        head = 0;
        intake = topOfPenstock();
        tail = null;
        if (intake == null) return;
        double above = Waters.leaves(server, intake);
        for (Direction side : Direction.values()) {
            BlockPos beside = worldPosition.relative(side);
            if (side == Direction.UP || !(side == Direction.DOWN || server.getFluidState(beside).is(FluidTags.WATER) ? Waters.room(server, Waters.over(server, beside)) > 1 : Waters.drains(server, beside))) continue;
            // Running out into the air it leaves at the level of the runner; into water, it has to push against that.
            double below = level.getFluidState(beside).is(FluidTags.WATER) ? Waters.lands(server, beside)
                    : worldPosition.getY() + Waters.datum(server, worldPosition);
            if (tail == null || above - below > head) {
                head = above - below;
                tail = beside;
            }
        }
        head = Math.max(0, head);
    }

    /** 水轮机的劲停着时最大，约额定的两倍。 */
    private static final double STALL = 2;
    /** 转轮和轴的惯量按这么大的机器算，W：一格机座里的转轮就这么大，不随水头变。 */
    private static final double FRAME_WATTS = 100_000;

    /** 此刻是当水泵使。 */
    public boolean pumping() {
        return handle || level != null && level.hasNeighborSignal(worldPosition);
    }

    /** 抽水：水从尾水那头来，压到水柱顶上去。水柱空着就从底下灌起。返回满开时每秒抽多少，mB；抽不了是 0。 */
    private double surveyPump(ServerLevel server) {
        intake = null;
        tail = null;
        head = 0;
        delivery = null;
        BlockPos.MutableBlockPos cursor = worldPosition.above().mutable();
        for (int up = 0; up < 384 && server.isLoaded(cursor) && Waters.open(server, cursor); up++, cursor.move(Direction.UP)) {
            delivery = cursor.immutable();
            if (!server.getFluidState(cursor).is(FluidTags.WATER) && !walled(server, cursor)) break; // the top of the shaft
        }
        if (delivery == null) return 0;
        BlockPos column = worldPosition.above();
        boolean full = server.getFluidState(column).is(FluidTags.WATER);
        double above = full ? Waters.lands(server, topOfPenstock()) : column.getY() + Waters.datum(server, column);
        intake = full ? topOfPenstock() : column;
        double available = 0;
        for (Direction side : Direction.values()) {
            BlockPos beside = worldPosition.relative(side);
            if (side == Direction.UP || !server.isLoaded(beside) || !server.getFluidState(beside).is(FluidTags.WATER)) continue;
            double here = Waters.available(server, beside, worldPosition);
            if (here <= available) continue;
            available = here;
            tail = beside;
            head = above - Waters.leaves(server, beside);
        }
        if (tail == null || Climate.isFreezing(level, tail)) return 0;
        head = Math.max(LEAST_LIFT, head);
        return Math.min(Math.min(WaterScale.turbineIntakeMb(head), available), Waters.room(server, delivery));
    }

    /** 上池比下池还低的时候也要把水推过转轮，格。 */
    private static final double LEAST_LIFT = 0.5;

    private static boolean walled(ServerLevel level, BlockPos pos) {
        int walls = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) if (!Waters.open(level, pos.relative(side))) walls++;
        return walls >= 3;
    }

    /** 抽水时这一秒要抽多少、要多大的轴功率。 */
    @Override
    public double demandWatts() {
        flow = 0;
        output = 0;
        if (!pumping() || !(level instanceof ServerLevel server)) return 0;
        flow = vanes * surveyPump(server);
        return WaterScale.watts(flow, head) / WaterScale.TURBINE_PUMPING;
    }

    /** 抽一秒。 */
    private void lift(ServerLevel server, double ratio) {
        // The governor on the vanes: as much as the shaft will bear and still keep its speed.
        vanes = Math.clamp(ratio < KEEPS ? vanes * Math.max(0.5, ratio / KEEPS) : vanes * 1.2 + 0.01, VANES_LEAST, 1);
        if (flow <= 0) return;
        spent += ratio * WaterScale.watts(flow, head) / WaterScale.TURBINE_PUMPING;
        if (ratio < LIFTS_FROM || tail == null) return;
        Solution water = Waters.draw(server, tail, flow * ratio, worldPosition);
        if (water.isEmpty()) return;
        passed = Waters.release(server, delivery, water, worldPosition);
        if (passed < water.waterMb() - 1e-6) Waters.release(server, Waters.over(server, tail), water.scaled(1 - passed / water.waterMb()), worldPosition.above());
        setChanged();
    }

    /** 轴掉到这么慢，导叶就关小。 */
    private static final double KEEPS = 0.97;

    @Override
    public TorqueCurve drive() {
        if (pumping()) return null;
        double rated = ratedSpeed(), torque = supplyWatts() / rated;
        return torque <= 0 ? null : speed -> torque * EngineGoverning.torque(true, 1, speed / rated, STALL);
    }

    @Override
    public double inertia() {
        return Shafting.rotor(FRAME_WATTS, ratedSpeed(), 0.5);
    }

    /** 导叶开了几成：上一秒真正用掉的水占水头、流量给得出的比例。 */
    public double gate() {
        return output <= 0 ? 0 : drawn(output);
    }

    /** 导叶全开、额定转速下出得了多少，W。 */
    public double supplyWatts() {
        flow = 0;
        output = 0;
        if (!(level instanceof ServerLevel server)) return 0;
        survey(server);
        frozen = false;
        if (head <= 0 || tail == null) return 0;
        if (Climate.isFreezing(level, intake)) {
            frozen = true;
            server.sendParticles(ParticleTypes.SNOWFLAKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1, worldPosition.getZ() + 0.5,
                    3, 0.4, 0.1, 0.4, 0.01);
            return 0;
        }
        flow = Waters.reserve(server, intake, Math.min(WaterScale.turbineIntakeMb(head), Waters.room(server, Waters.over(server, tail))), worldPosition);
        output = WaterScale.turbineWatts(flow, head);
        return output;
    }

    @Override
    protected void work(double ratio) {
        passed = 0;
        delivered = 0;
        if (pumping()) {
            if (level instanceof ServerLevel server) lift(server, ratio);
            return;
        }
        if (ratio <= 0 || flow <= 0 || !(level instanceof ServerLevel server)) return;
        Solution used = Waters.draw(server, intake, flow * drawn(output), worldPosition);
        passed = used.waterMb();
        delivered = WaterScale.turbineWatts(passed, head);
        if (used.isEmpty()) return;
        returned += delivered;
        Waters.release(server, Waters.over(server, tail), used, worldPosition);
        server.sendParticles(ParticleTypes.SPLASH, tail.getX() + 0.5, tail.getY() + 0.5, tail.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.05);
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && (output > 0 || passed > 0);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            handle = !handle;
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, handle ? 0.8F : 1);
            setChanged();
        }
        Waters.recheck(level);
        if (pumping()) demandWatts(); else supplyWatts();
        player.displayClientMessage(Component.empty().append(look()).append(" · ").append(status()), true);
    }

    /** 先是看得见、听得见的；壳子封着看不到水，所以带着自己的压力表和流量表。表压约十千帕就是一格落差。 */
    private Component look() {
        if (pumping()) {
            if (delivery == null) return Component.translatable("message.trtr.turbine_no_penstock");
            if (tail == null) return Component.translatable("message.trtr.turbine_no_source");
            String how = passed > 0 ? "lifting" : speed() < LIFTS_FROM * ratedSpeed() ? "too_slow" : "brimful";
            return Component.translatable("message.trtr.turbine", Component.translatable("sense.trtr.turbine." + how),
                    Senses.dial(this, Quantity.PRESSURE, measure(Quantity.PRESSURE, null), 200),
                    Senses.dial(this, Quantity.FLOW, measure(Quantity.FLOW, null), litres(WaterScale.turbineIntakeMb(head)))).append(balance());
        }
        if (intake == null) return Component.translatable("message.trtr.turbine_no_penstock");
        if (tail == null) return Component.translatable("message.trtr.turbine_no_tail");
        if (head <= 0) return Component.translatable("message.trtr.turbine_no_head");
        if (frozen) return Component.translatable("message.trtr.wheel_frozen");
        double wanted = WaterScale.turbineIntakeMb(head);
        String gate = flow < 0.9 * wanted ? "starved" : passed <= 0 ? "shut" : passed < 0.6 * wanted ? "part" : "open";
        var line = Component.translatable("message.trtr.turbine", Component.translatable("sense.trtr.turbine." + gate),
                Senses.dial(this, Quantity.PRESSURE, measure(Quantity.PRESSURE, null), 200),
                Senses.dial(this, Quantity.FLOW, measure(Quantity.FLOW, null), litres(wanted)));
        double stored = level instanceof ServerLevel server ? Waters.stored(server, intake) : 0;
        if (stored > 0 && passed > 0) line.append(Component.translatable("message.trtr.turbine_lasts", Math.round(stored / passed / 60)));
        return line.append(balance());
    }

    /** 抽水吃掉多少、放水还回多少，累计，兆焦。没抽过水不说。 */
    private Component balance() {
        return spent <= 0 ? Component.empty() : Component.translatable("message.trtr.turbine_balance",
                String.format(java.util.Locale.ROOT, "%.2f", spent / 1e6), String.format(java.util.Locale.ROOT, "%.2f", returned / 1e6));
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("handle", handle);
        tag.putDouble("vanes", vanes);
        tag.putDouble("spent", spent);
        tag.putDouble("returned", returned);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        handle = tag.getBoolean("handle");
        vanes = Math.clamp(tag.getDouble("vanes"), VANES_LEAST, 1);
        spent = tag.getDouble("spent");
        returned = tag.getDouble("returned");
    }

    /** 开机以来抽水吃掉、放水还回的轴功，J。 */
    public double spent() {
        return spent;
    }

    public double returned() {
        return returned;
    }

    private static double litres(double milliBuckets) {
        return WaterScale.litresPerSecond(milliBuckets);
    }

    // ---- 测点

    @Override
    public Set<Quantity> quantities(Direction side) {
        return Set.of(Quantity.FLOW, Quantity.PRESSURE, Quantity.POWER);
    }

    @Override
    public double measure(Quantity quantity, Direction side) {
        return switch (quantity) {
            case FLOW -> litres(passed);
            case PRESSURE -> intake == null ? 0 : WaterScale.WEIGHT * head / 1000;
            case POWER -> delivered;
            default -> Double.NaN;
        };
    }
}
