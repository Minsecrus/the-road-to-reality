package com.trtr.electric;

import java.util.Locale;

import com.trtr.chem.Solution;
import com.trtr.compat.api.Climate;
import com.trtr.power.MechanicalBlockEntity;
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
 * 水头越高过的水越多（{@link WaterScale#turbineIntakeMb}）；轴上用多少，闸门就开多少。
 */
public class TurbineBlockEntity extends MechanicalBlockEntity {
    private double head;
    private double flow;
    private BlockPos intake;
    private BlockPos tail;
    private double output;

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
        double above = Waters.surface(server, intake);
        for (Direction side : Direction.values()) {
            BlockPos beside = worldPosition.relative(side);
            if (side == Direction.UP || !(side == Direction.DOWN ? Waters.room(server, beside) > 1 : Waters.drains(server, beside))) continue;
            // Running out into the air it leaves at the level of the runner; into water, it has to push against that.
            double below = level.getFluidState(beside).is(FluidTags.WATER) ? Waters.surface(server, beside)
                    : worldPosition.getY() + Waters.datum(server, worldPosition);
            if (tail == null || above - below > head) {
                head = above - below;
                tail = beside;
            }
        }
        head = Math.max(0, head);
    }

    @Override
    public double supplyWatts() {
        flow = 0;
        output = 0;
        if (!(level instanceof ServerLevel server)) return 0;
        survey(server);
        if (head <= 0 || tail == null) return 0;
        if (Climate.isFreezing(level, intake)) {
            server.sendParticles(ParticleTypes.SNOWFLAKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1, worldPosition.getZ() + 0.5,
                    3, 0.4, 0.1, 0.4, 0.01);
            return 0;
        }
        flow = Waters.reserve(server, intake, Math.min(WaterScale.turbineIntakeMb(head), Waters.room(server, tail)), worldPosition);
        output = WaterScale.turbineWatts(flow, head);
        return output;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || flow <= 0 || !(level instanceof ServerLevel server)) return;
        Solution used = Waters.draw(server, intake, flow * drawn(), worldPosition);
        flow = 0;
        if (used.isEmpty()) return;
        Waters.release(server, tail, used, worldPosition);
        server.sendParticles(ParticleTypes.SPLASH, tail.getX() + 0.5, tail.getY() + 0.5, tail.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.05);
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && output > 0;
    }

    @Override
    public void useEmpty(Player player) {
        Waters.recheck(level);
        double watts = supplyWatts();
        Component line = intake == null ? Component.translatable("message.trtr.turbine_no_penstock")
                : tail == null ? Component.translatable("message.trtr.turbine_no_tail")
                : head <= 0 ? Component.translatable("message.trtr.turbine_no_head")
                : Component.translatable("message.trtr.turbine", String.format(Locale.ROOT, "%.1f", head),
                        String.format(Locale.ROOT, "%.0f", WaterScale.cubicMetresPerSecond(flow) * 1000), watts(watts));
        player.displayClientMessage(Component.empty().append(line).append(" · ").append(status()), true);
    }
}
