package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.civ.Milestone;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.process.MachineTools;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 机工（docs/021 职业表；docs/014 机床）：工位是一台机床（脚踏车床、镗床、丝杠车床、刨床、磨床）。
 * 从仓库取这台机床加工得了的毛坯装上，零件出来就取下交货。脚踏车床由他自己踩（每隔一秒半踩一脚）；
 * 别的机床要轴上有动力，没动力他只是装好料等着。手里有 {@code machine/…} 订单时只做订单上的那种零件，
 * 没有订单就是什么毛坯能加工做什么。机床出什么零件由机床、毛坯和丝杠决定（{@code IronworksModule.machined}），
 * 丝杠和刀具他不换。"带徒弟"的凭据：主人背包里有过机床出的零件。
 */
public final class MachinistJob extends Profession {
    private static final String LAST_TREADLE = "treadle";
    private static final int TREADLE_INTERVAL = 30;

    MachinistJob() {
        super("machinist", Milestone.STEAM.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof MachineToolBlockEntity;
    }

    @Override
    public boolean proof(ItemStack stack) {
        return WorkOrderItem.isMachined(stack);
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof MachineToolBlockEntity tool)) return null;
        if (!tool.output().isEmpty()) {
            return new Task(station, 10, () -> worker.carry(tool.takeOutput()));
        }
        Item ordered = WorkOrderItem.machined(worker.sheet());
        Predicate<ItemStack> blank = stack -> {
            ItemStack part = IronworksModule.machined(tool.tool(), stack, tool.screwPrecision());
            return !part.isEmpty() && (ordered == null || part.is(ordered));
        };
        if (!tool.input().isEmpty()) {
            if (worker.carried(blank.negate()) > 0) {
                Task deposit = deposit(worker, level, blank);
                if (deposit != null) return deposit;
            }
            if (tool.tool() != MachineTools.Tool.TREADLE_LATHE) return null; // the shaft does the work
            long now = level.getGameTime();
            if (worker.jobData().contains(LAST_TREADLE) && now - worker.jobData().getLong(LAST_TREADLE) < TREADLE_INTERVAL) {
                return null;
            }
            return new Task(station, 5, () -> {
                tool.treadle();
                worker.jobData().putLong(LAST_TREADLE, level.getGameTime());
            });
        }
        if (worker.carried(blank) > 0) {
            return new Task(station, 20, () -> {
                ItemStack stock = worker.findCarried(blank);
                if (!stock.isEmpty()) tool.insert(stock);
            });
        }
        if (worker.carriedCount() > 0) {
            Task deposit = deposit(worker, level, stack -> false);
            if (deposit != null) return deposit;
        }
        return fetch(worker, level, blank, 4);
    }
}
