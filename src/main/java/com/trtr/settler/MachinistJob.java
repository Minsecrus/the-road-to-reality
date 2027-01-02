package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.engine.EngineModule;
import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.knowledge.KnowledgeModule;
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
 * 没有订单就是什么毛坯能加工做什么。零件有多准看机床，
 * 所以他总把仓库里最准的丝杠换上去走刀：要精密丝杠的订单，他就一根接一根地车，车出更准的就换上再车。床边没有量具时从仓库拿量规，没有就拿千分尺。
 * 刀具（锻造模块的凿头，磨床是碳化硅砂轮）仓库里有切得快得多的就换上，钝的交仓库，守磨床的机工把它磨快。床子的轴承缺油了，
 * 他从仓库拿牛油、植物油来抹，顺手把够得着的一起抹了。背后贴着数控柜的机床，做什么照纸带，他管上料、下料、换刀、对刀、回零、按开始，
 * 手边有千分尺就量一件、补一回。"带徒弟"的凭据：主人背包里有过机床出的零件。
 */
public final class MachinistJob extends Profession {
    private static final String LAST_TREADLE = "treadle";
    private static final int TREADLE_INTERVAL = 30;

    MachinistJob() {
        super("machinist");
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
        MachineToolBlockEntity.Guide guide = tool.guide();
        if (!tool.output().isEmpty()) {
            return new Task(station, 10, () -> {
                if (guide != null) check(level, tool, guide);
                while (!tool.output().isEmpty()) worker.carry(tool.takeOutput());
                tool.takeChips().forEach(worker::carry);
            });
        }
        Item ordered = guide == null ? WorkOrderItem.machined(worker.sheet()) : guide.part();
        if (guide != null) {
            if (ordered == null) return null; // nothing on the tape: that is somebody else's to write
            // A blunt one is on the machine's own list of what it wants (changeOver); after a crash there is none at all, and nothing moves.
            if (tool.cutter().isEmpty()) {
                Task keen = fit(worker, level, station, tool::isCutter);
                if (keen != null) return keen;
            }
            if (guide.needsHand()) return new Task(station, 20, guide::attend);
        }
        if (tool.input().isEmpty()) {
            Task change = changeOver(worker, level, station, tool, ordered);
            if (change != null) return change;
        }
        Predicate<ItemStack> blank = stack -> {
            // Without an order he does not take the same finished part round and round the grinder.
            if (ordered == null) return tool.partOf(stack) != null && tool.partOf(stack) != stack.getItem();
            IronworksModule.Job job = IronworksModule.job(tool.tool(), stack, turned(ordered));
            return job != null && job.part() == turned(ordered) && !stack.is(ordered);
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
                tool.choose(ordered == null ? null : turned(ordered));
                if (!stock.isEmpty()) tool.insert(stock);
            });
        }
        if (worker.carriedCount() > 0) {
            Task deposit = deposit(worker, level, stack -> false);
            if (deposit != null) return deposit;
        }
        if (enough(worker, WorkOrderItem.icon(worker.sheet()))) return null;
        Task stock = fetch(worker, level, blank, 4);
        if (stock == null && ordered != null) report(worker, level, "message.trtr.machinist_no_stock");
        return stock;
    }

    /** 拿床边的千分尺量一件刚做好的，多留了多少就让柜子往回补多少。 */
    private static void check(ServerLevel level, MachineToolBlockEntity tool, MachineToolBlockEntity.Guide guide) {
        Parts.Feature feature = Parts.feature(tool.output());
        if (feature == null || !feature.mates() || !tool.measure().is(KnowledgeModule.MICROMETER.get())) return;
        double read = Parts.size(tool.output()).spare() + MachineTools.Measuring.MICROMETER.error() * level.getRandom().nextGaussian();
        if (Math.abs(read) > guide.repeats()) guide.correct(read);
    }

    /** 床子上的毛病里，机工自己会弄的：上油、换刀。 */
    private static final java.util.Set<String> HIS_OWN = java.util.Set.of(com.trtr.upkeep.Upkeep.OILING, MachineToolBlockEntity.CUTTING);

    /** 开工前照床子说的上油、换刀，再看有没有更准的丝杠、量具和更快的刀。不用换返回 null。 */
    @Nullable
    private static Task changeOver(SettlerEntity worker, ServerLevel level, BlockPos station, MachineToolBlockEntity tool, @Nullable Item ordered) {
        Settlement settlement = worker.settlement();
        if (settlement == null) return null;
        // What the machine asks for, as far as the man at it does such things himself: bearings and broken parts are for the fitter.
        com.trtr.upkeep.Fault due = com.trtr.upkeep.Upkeep.due(tool);
        if (due != null && due.repair() != null && due.first() != com.trtr.upkeep.Fault.First.DRAIN && HIS_OWN.contains(due.job())) {
            Need[] needs = due.spares().stream().map(spare -> new Need(spare.part(), spare.count())).toArray(Need[]::new);
            if (java.util.Arrays.stream(needs).allMatch(need -> available(worker, level, need))) {
                Task fetch = equip(worker, level, stack -> due.spares().stream().anyMatch(spare -> spare.part().test(stack)), needs);
                return fetch != null ? fetch : new Task(station, due.ticks(), () -> due.repair().by(Hands.mender(worker, level)));
            }
        }
        // The truest screw there is, if it is truer than the one in the machine; then something to measure with.
        double now = tool.screw().isEmpty() ? Double.POSITIVE_INFINITY : tool.screwForm() / WORTH_CHANGING;
        Task screw = fit(worker, level, station, stack -> IronworksModule.isScrew(stack) && Parts.size(stack).form() < now);
        if (screw != null) return screw;
        if (!tool.measure().is(FitModule.LIMIT_GAUGE.get())) {
            Task gauge = fit(worker, level, station, stack -> stack.is(FitModule.LIMIT_GAUGE.get()));
            if (gauge == null && tool.measure().isEmpty()) gauge = fit(worker, level, station, stack -> stack.is(KnowledgeModule.MICROMETER.get()));
            if (gauge != null) return gauge;
        }
        // Something to hold the work true, if the shop has one for this job.
        if (!tool.jigged()) {
            Task fixture = fit(worker, level, station, tool::isFixtureForThis);
            if (fixture != null) return fixture;
        }
        // A faster cutter (high-speed steel; carborundum for the grinder).
        double cutting = tool.cutter().isEmpty() ? 1 : tool.cuttingSpeed();
        return fit(worker, level, station, stack -> tool.isCutter(stack) && speed(tool, stack) > WORTH_CHANGING * cutting);
    }

    /** 订单上写精密丝杠，活还是车丝杠：够不够准，车出来才知道。 */
    private static Item turned(Item ordered) {
        return ordered == IronworksModule.PRECISION_LEAD_SCREW.get() ? IronworksModule.LEAD_SCREW.get() : ordered;
    }

    /** 快出这么多才值得停下来换刀：不然刚钝一点就来回换。 */
    private static final double WORTH_CHANGING = 1.25;

    private static double speed(MachineToolBlockEntity tool, ItemStack cutter) {
        double keen = tool.tool() == MachineTools.Tool.GRINDER ? MachineToolBlockEntity.CARBORUNDUM_SPEED
                : com.trtr.chem.AlloySteel.cuttingSpeedFactor(com.trtr.component.Compositions.of(cutter));
        return 1 + (keen - 1) * (1 - Workpieces.wear(cutter));
    }

    /** 从仓库取一件装上机床；换下来的那件回到他身上，随后交仓库。 */
    @Nullable
    private static Task fit(SettlerEntity worker, ServerLevel level, BlockPos station, Predicate<ItemStack> part) {
        if (worker.carried(part) > 0) return new Task(station, 20, () -> Hands.click(worker, level, station, part));
        return fetch(worker, level, part, 1);
    }
}
