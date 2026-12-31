package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.civ.Milestone;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.process.MachineTools;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 机工（docs/021 职业表；docs/014 机床）：工位是一台机床（脚踏车床、镗床、丝杠车床、刨床、磨床）。
 * 从仓库取这台机床加工得了的毛坯装上，零件出来就取下交货。脚踏车床由他自己踩（每隔一秒半踩一脚）；
 * 别的机床要轴上有动力，没动力他只是装好料等着。手里有 {@code machine/…} 订单时只做订单上的那种零件，
 * 没有订单就是什么毛坯能加工做什么。机床出什么零件由机床、毛坯和丝杠决定（{@code IronworksModule.machined}），
 * 所以他自己换丝杠：有订单就装车得出那种零件的一根，没有订单就装仓库里最准的一根。刀具（锻造模块的凿头，磨床是碳化硅砂轮）
 * 仓库里有切得更快的就换上，换下来的交仓库——刀具和丝杠在本模组里不会磨损，没有"磨钝了"这回事。"带徒弟"的凭据：主人背包里有过机床出的零件。
 */
public final class MachinistJob extends Profession {
    private static final String LAST_TREADLE = "treadle";
    private static final int TREADLE_INTERVAL = 30;

    MachinistJob() {
        super("machinist", Milestone.STEAM.level());
    }

    /** 踩一脚只转两秒。 */
    @Override
    public int pause() {
        return 20;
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
        if (tool.input().isEmpty()) {
            Task change = changeOver(worker, level, station, tool, ordered);
            if (change != null) return change;
        }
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
            settled(worker);
            return new Task(station, 20, () -> {
                ItemStack stock = worker.findCarried(blank);
                if (!stock.isEmpty()) tool.insert(stock);
            });
        }
        if (worker.carriedCount() > 0) {
            Task deposit = deposit(worker, level, stack -> false);
            if (deposit != null) return deposit;
        }
        Task stock = fetch(worker, level, blank, 4);
        if (stock == null && ordered != null) report(worker, level, "message.trtr.machinist_no_stock");
        return stock;
    }

    /** 开工前换丝杠、换刀。不用换返回 null。 */
    @Nullable
    private static Task changeOver(SettlerEntity worker, ServerLevel level, BlockPos station, MachineToolBlockEntity tool, @Nullable Item ordered) {
        Settlement settlement = worker.settlement();
        if (settlement == null) return null;
        if (tool.tool() == MachineTools.Tool.SCREW_LATHE) {
            for (int precision = 3; precision > 0; precision--) {
                int wanted = precision;
                if (ordered == null && wanted <= tool.screwPrecision()) break;
                ItemStack part = IronworksModule.machined(tool.tool(), new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get()), wanted);
                if (wanted == tool.screwPrecision() || ordered != null && !part.is(ordered)) continue;
                Task fit = fit(worker, level, station, stack -> IronworksModule.screwPrecision(stack) == wanted);
                if (fit != null) return fit;
            }
        }
        // A faster cutter (high-speed steel; carborundum for the grinder).
        double now = tool.cutter().isEmpty() ? 1 : tool.cuttingSpeed();
        return fit(worker, level, station, stack -> tool.isCutter(stack) && speed(tool, stack) > now + 1e-9);
    }

    private static double speed(MachineToolBlockEntity tool, ItemStack cutter) {
        return tool.tool() == MachineTools.Tool.GRINDER ? MachineToolBlockEntity.CARBORUNDUM_SPEED
                : com.trtr.chem.AlloySteel.cuttingSpeedFactor(com.trtr.component.Compositions.of(cutter));
    }

    /** 从仓库取一件装上机床；换下来的那件回到他身上，随后交仓库。 */
    @Nullable
    private static Task fit(SettlerEntity worker, ServerLevel level, BlockPos station, Predicate<ItemStack> part) {
        if (worker.carried(part) > 0) return new Task(station, 20, () -> Hands.click(worker, level, station, part));
        return fetch(worker, level, part, 1);
    }
}
