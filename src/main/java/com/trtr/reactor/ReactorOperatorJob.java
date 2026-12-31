package com.trtr.reactor;

import com.trtr.civ.Milestone;
import com.trtr.process.PileRules;
import com.trtr.settler.Profession;
import com.trtr.settler.Settlement;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 反应堆值班员。工位是控制台。平时看表：燃料热过头就把定值降一档；自动停了堆，等它凉下来复位，再一档一档升回原来的功率。
 * 有一排燃料烧到头、或者有破的，他把堆停下来，从仓库取新棒，从孔口一根根推进去，旧的从另一头滚进水池；换完照旧开起来。
 * 主人自己按下的停堆他不碰。"带徒弟"的门槛是反应堆的热带动过发电机：那一刻是机器自己到的。
 */
public final class ReactorOperatorJob extends Profession {
    /** 过了这么多就降一档，K。 */
    public static final double HOT_K = 780;
    private static final String WANTED = "pile_setting";
    private static final Predicate<ItemStack> FRESH = Fuel::isFresh;

    ReactorOperatorJob() {
        super("reactor_operator", Milestone.NUCLEAR.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(ReactorModule.CONSOLE.get());
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= minLevel();
    }

    @Override
    public int pause() {
        return 40;
    }

    /** 一排该换的燃料：从哪个孔口、朝哪边推。 */
    record Row(BlockPos mouth, Direction way) {}

    @Nullable
    static Row wornRow(ServerLevel level, PileConsoleBlockEntity console) {
        for (BlockPos at : console.channels()) {
            if (!(level.getBlockEntity(at) instanceof FuelChannelBlockEntity channel)
                    || channel.slugs().stream().noneMatch(slug -> slug.burst || slug.burned >= PileRules.SLUG_LIFE)) continue;
            Direction.Axis axis = channel.getBlockState().getValue(FuelChannelBlock.AXIS);
            for (Direction.AxisDirection sign : Direction.AxisDirection.values()) {
                Direction way = Direction.get(sign, axis);
                BlockPos mouth = at, end = at;
                while (FuelChannelBlock.channel(level, mouth.relative(way.getOpposite()), way) != null) mouth = mouth.relative(way.getOpposite());
                while (FuelChannelBlock.channel(level, end.relative(way), way) != null) end = end.relative(way);
                if (FuelChannelBlock.rackBelow(level, end.relative(way)) != null) return new Row(mouth, way);
            }
        }
        return null;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof PileConsoleBlockEntity console)) return null;
        var data = worker.jobData();
        var core = console.core();
        if (console.tripped()) {
            if (console.trippedByHand()) return null;
            report(worker, level, "message.trtr.operator_trip");
            return core.fuelK > 600 ? null : new Task(station, 20, console::scram);
        }
        if (console.setting() > 0 && core.fuelK > HOT_K) return new Task(station, 10, () -> {
            console.change(-1);
            data.putInt(WANTED, console.setting());
        });
        Row row = wornRow(level, console);
        boolean canRefuel = row != null && (worker.carried(FRESH) > 0 || worker.settlement() != null && Store.count(level, worker.settlement(), FRESH) > 0);
        if (row != null && !canRefuel) report(worker, level, "message.trtr.operator_no_fuel");
        if (canRefuel) {
            if (console.setting() > 0) return new Task(station, 20, () -> {
                data.putInt(WANTED, console.setting());
                console.change(-console.setting());
            });
            if (core.watts > 1000) return null; // the rods are still going down
            if (worker.carried(FRESH) == 0) return fetch(worker, level, FRESH, 16);
            return new Task(row.mouth.relative(row.way.getOpposite()), 40, () -> {
                ItemStack slug = worker.takeCarried(FRESH);
                if (!slug.isEmpty()) FuelChannelBlock.push(level, row.mouth, row.way, slug);
            });
        }
        int wanted = data.getInt(WANTED);
        if (console.setting() < wanted && core.fuelK < HOT_K - 60 && core.watts > 0.8 * console.target()) {
            return new Task(station, 20, () -> {
                console.change(1);
                settled(worker);
            });
        }
        if (console.setting() > wanted) data.putInt(WANTED, console.setting()); // the owner turned it up
        return worker.carried(FRESH) > 0 && row == null ? deposit(worker, level, stack -> false) : null;
    }
}
