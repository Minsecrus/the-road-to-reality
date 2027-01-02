package com.trtr.settler;

import java.util.List;
import java.util.function.Predicate;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Substance;
import com.trtr.electric.AlternatorBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.CapacitorBankBlockEntity;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.Synchronism;
import com.trtr.electric.SynchroscopeBlockEntity;
import com.trtr.fluid.FluidItems;
import com.trtr.process.ElectricSources;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 电工（docs/021 职业表"发电机、电解槽：换阳极、出槽、打壳"；docs/014 电解）。工位是一座电解槽、一台发电机或一组电池。
 * 每一件都是他的"手"去点那台设备，和玩家同一段代码：
 *
 * <ul>
 * <li><b>换阳极</b>：铝电解槽的碳阳极烧到不足 {@value #LOW_ANODE_MOL} mol 碳，就从仓库取碳阳极块挂上
 * （没有阳极块才用别的碳料）；铜精炼槽的粗铜阳极溶到不足 {@value #LOW_ANODE_MOL} mol，取粗铜挂上。</li>
 * <li><b>打壳加料</b>：铝电解槽缺氧化铝、进了阳极效应（槽压跳到 30 V，比较器输出满格），他取一份氧化铝投进去。
 * 平时不加：他只认阳极效应这个信号，所以一份氧化铝吃完才有下一份。</li>
 * <li><b>出槽</b>：阴极上攒下的产物到 {@value #TAP_MOL} mol 就出一次槽，连同阳极泥交回仓库。</li>
 * <li><b>巡线</b>：工位周围 {@value #ROUND} 格内，烧断的熔断器换熔丝；电堆、丹尼尔电池的锌快用完了补锌，
 * 丹尼尔电池添硫酸铜溶液（用乏了先拿空罐舀出一罐硫酸锌）、取下铜极上沉的铜；没灌酸的铅酸电池灌 30% 硫酸。
 * 附近有绕组烧坏的机器时不换熔丝：换上也是当场再断，先喊人来重绕。</li>
 * <li><b>并网</b>：同步灯左右两边都有交流发电机在转、中间的闸刀拉开着，他守在闸刀旁，灯全暗的那一刻合上。
 * 两边频率一点不差，灯就永远不变，他去把没带负载的那台调速器拨一档。</li>
 * <li><b>电容器</b>：线上的电动机开了、停了，电容器组就该换档，换到剩下的无功最少那一档。</li>
 * </ul>
 * 烧断的灯换一只同样的（没抽气的碳丝灯一通电就碎，连灯座一起没了，无从更换）。发电机在本模组里没有电刷和油要管，
 * 所以派在发电机旁的电工管的是它那一片的熔断器和电池。"带徒弟"的门槛是文明等级 8（电解槽出过产品）——那一刻是槽子自己到的。
 */
public final class ElectricianJob extends Profession {
    public static final double LOW_ANODE_MOL = 15;
    public static final double TAP_MOL = 10;
    /** 槽里的氧化铝占到这个份额就算加过料了，不再加。 */
    public static final double FED_FRACTION = 0.05;
    private static final Predicate<ItemStack> ANODE_BLOCK = stack -> stack.is(SynthesisModule.CARBON_ANODE.get());

    ElectricianJob() {
        super("electrician");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof CellBlockEntity || entity instanceof DynamoBlockEntity || entity instanceof BatteryBlockEntity
                || entity instanceof CapacitorBankBlockEntity || entity instanceof SynchroscopeBlockEntity;
    }

    // ---- 巡线

    /** 电工照看工位周围这么多格。 */
    public static final int ROUND = 8;
    private static final int ROUND_HEIGHT = 4;
    /** 锌剩不到这么多 mol 就补。 */
    public static final double LOW_ZINC_MOL = 3;
    /** 铜极上沉了这么多铜就取下来。 */
    private static final double COPPER_PLATE_MOL = 5;
    /** 丹尼尔电池里硫酸铜剩不到这么多 mol 就是用乏了。 */
    private static final double SPENT_SULFATE_MOL = 0.05;
    private static final Predicate<ItemStack> COPPER_LIQUOR = stack -> solute(stack, FluidSubstances.COPPER_SULFATE) > 0;
    private static final Predicate<ItemStack> EMPTY_VESSEL = stack -> FluidItems.capacity(stack) > 0 && FluidItems.content(stack).isEmpty();
    private static final Predicate<ItemStack> FUSE_LINK = stack -> stack.is(ElectricModule.FUSE_LINK.get());

    private static double solute(ItemStack stack, Substance substance) {
        return FluidItems.capacity(stack) <= 0 ? 0 : FluidItems.content(stack).solutes().amountOf(substance);
    }

    /** 这组电池此刻要添的东西；不缺返回 null。 */
    @Nullable
    private static Predicate<ItemStack> batteryWants(BatteryBlockEntity battery) {
        return switch (battery.kind()) {
            case PILE -> battery.zincMol() < LOW_ZINC_MOL ? stack -> battery.insertItem(stack.copyWithCount(1), true) : null;
            case DANIELL -> battery.zincMol() < LOW_ZINC_MOL ? stack -> battery.insertItem(stack.copyWithCount(1), true)
                    : battery.freeMb() >= 100 ? COPPER_LIQUOR : null;
            case LEAD_ACID -> battery.isFilled() ? null : stack -> FluidItems.capacity(stack) > 0 && ElectricSources.fillsLeadAcid(
                    FluidItems.content(stack).volumeMb(), FluidItems.content(stack).massFraction(FluidSubstances.SULFURIC_ACID));
        };
    }

    /** 丹尼尔电池满是硫酸锌，新的硫酸铜倒不进去。 */
    private static boolean spent(BatteryBlockEntity battery) {
        return battery.kind() == BatteryBlockEntity.Kind.DANIELL && battery.freeMb() < 100
                && battery.solution().solutes().amountOf(FluidSubstances.COPPER_SULFATE) < SPENT_SULFATE_MOL;
    }

    /** 走一圈看看：先换熔丝，再管电池。都好返回 null。 */
    @Nullable
    private static Task round(SettlerEntity worker, ServerLevel level, BlockPos station) {
        // A lamp that has burnt out is swapped for one of its kind, as soon as the store has one: first where somebody lies ill, last where nobody sleeps.
        BlockPos dark = Work.all(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(), (pos, state) ->
                level.getBlockEntity(pos) instanceof com.trtr.electric.LampBlock.Worn lamp && lamp.wornOut()
                        && available(worker, level, new Need(stack -> stack.is(state.getBlock().asItem()), 1)))
                .stream().min(java.util.Comparator.comparing(pos -> com.trtr.town.Stakes.of(level, pos))).orElse(null);
        if (dark != null) {
            Predicate<ItemStack> bulb = stack -> stack.is(level.getBlockState(dark).getBlock().asItem());
            return worker.carried(bulb) > 0 ? new Task(dark, 40, () -> Hands.click(worker, level, dark, bulb)) : fetch(worker, level, bulb, 1);
        }
        BlockPos fuse = Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(),
                (pos, state) -> level.getBlockEntity(pos) instanceof ConductorBlockEntity wire && wire.isFuse() && wire.isOpen());
        // A winding that has broken down blows a new link the moment it is in: nothing to be done here but call for a rewind.
        BlockPos burnt = fuse == null ? null : Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(), (pos, state) ->
                level.getBlockEntity(pos) instanceof com.trtr.electric.ElectricEndpoint device && device.electricNode() instanceof com.trtr.electric.Insulated machine && !machine.skin().sound());
        if (burnt != null) report(worker, level, "message.trtr.electrician_burnt_out");
        if (fuse != null && burnt == null) {
            if (worker.carried(FUSE_LINK) > 0) {
                settled(worker);
                return new Task(fuse, 40, () -> Hands.click(worker, level, fuse, FUSE_LINK));
            }
            Task link = fetch(worker, level, FUSE_LINK, 1);
            if (link != null) return link;
            report(worker, level, "message.trtr.electrician_no_fuse");
        }
        BlockPos plated = Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(),
                (pos, state) -> level.getBlockEntity(pos) instanceof BatteryBlockEntity battery && battery.copperMol() >= COPPER_PLATE_MOL);
        if (plated != null) return new Task(plated, 40, () -> Hands.click(worker, level, plated, null));
        BlockPos spent = Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(),
                (pos, state) -> level.getBlockEntity(pos) instanceof BatteryBlockEntity battery && spent(battery));
        if (spent != null && available(worker, level, new Need(EMPTY_VESSEL, 1), new Need(COPPER_LIQUOR, 1))) {
            return worker.carried(EMPTY_VESSEL) > 0 ? new Task(spent, 40, () -> Hands.click(worker, level, spent, EMPTY_VESSEL))
                    : fetch(worker, level, EMPTY_VESSEL, 1);
        }
        BlockPos hungry = Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(), (pos, state) -> {
            Predicate<ItemStack> wants = level.getBlockEntity(pos) instanceof BatteryBlockEntity battery ? batteryWants(battery) : null;
            return wants != null && available(worker, level, new Need(wants, 1));
        });
        if (hungry == null) return null;
        Predicate<ItemStack> wants = batteryWants((BatteryBlockEntity) level.getBlockEntity(hungry));
        return worker.carried(wants) > 0 ? new Task(hungry, 40, () -> Hands.click(worker, level, hungry, wants)) : fetch(worker, level, wants, 1);
    }

    // ---- 交流

    /** 频率差不到这么多，拍子差多少就一直差多少，等不到灯暗，Hz。 */
    private static final double SAME_HERTZ = 0.01;
    /** 剩下的无功能少这么多才去动电容器，kvar：电动机一开一停不值得跟着跑。 */
    private static final double WORTH_A_WALK_KVAR = 1;

    /** 附近的同步灯两边都有电、闸刀拉开着：等灯暗了合闸；灯不变就调一台的转速。没有这种事返回 null。 */
    @Nullable
    private static Task bringIntoStep(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos lamps = Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(), (pos, state) ->
                level.getBlockEntity(pos) instanceof SynchroscopeBlockEntity scope && !scope.pair().isEmpty() && scope.openSwitch() != null);
        if (lamps == null) return null;
        SynchroscopeBlockEntity scope = (SynchroscopeBlockEntity) level.getBlockEntity(lamps);
        List<Synchronism.Machine> pair = scope.pair();
        double slip = Math.abs(pair.get(0).hertz() - pair.get(1).hertz());
        if (slip > Synchronism.HERTZ_WINDOW) {
            report(worker, level, "message.trtr.electrician_off_speed");
            return null;
        }
        if (slip < SAME_HERTZ && !Synchronism.inStep(pair.get(0), pair.get(1))) {
            BlockPos governor = incoming(level, station, pair);
            return governor == null ? null : new Task(governor, 20, () -> Hands.click(worker, level, governor, Direction.UP, null, true));
        }
        BlockPos knife = scope.openSwitch();
        return new Task(knife, 5, () -> {
            // He looks once more before he throws it over: the lamps may have lit up again while he raised his hand.
            List<Synchronism.Machine> now = scope.pair();
            if (now.isEmpty() || !Synchronism.inStep(now.get(0), now.get(1)) || !knife.equals(scope.openSwitch())) return;
            settled(worker);
            Hands.click(worker, level, knife, null);
        });
    }

    /** 两台里等着并进去的那台：带的负载少的；够不着返回 null。 */
    @Nullable
    private static BlockPos incoming(ServerLevel level, BlockPos station, List<Synchronism.Machine> pair) {
        BlockPos best = null;
        double least = Double.POSITIVE_INFINITY;
        for (Synchronism.Machine machine : pair) {
            BlockPos governor = machine.leader() != null && level.getBlockEntity(machine.leader()) instanceof AlternatorBlockEntity ? machine.leader() : machine.pos();
            if (governor.distManhattan(station) > 3 * ROUND || !(level.getBlockEntity(governor) instanceof AlternatorBlockEntity alternator)) continue;
            if (alternator.electricResult().demand() < least) {
                least = alternator.electricResult().demand();
                best = governor;
            }
        }
        return best;
    }

    /** 附近有一组电容器的档不对：拨到最合适的一档。 */
    @Nullable
    private static Task matchCapacitors(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos bank = Work.nearest(level, station, ROUND, ROUND_HEIGHT, worker.blockPosition(), (pos, state) ->
                level.getBlockEntity(pos) instanceof CapacitorBankBlockEntity each && worthSwitching(each));
        if (bank == null) return null;
        return new Task(bank, 20, () -> {
            if (!(level.getBlockEntity(bank) instanceof CapacitorBankBlockEntity each)) return;
            int wanted = each.bestKvar();
            for (int clicks = 0; clicks < CapacitorBankBlockEntity.STEPS.length && each.kvar() != wanted; clicks++) {
                Hands.click(worker, level, bank, Direction.UP, null, true);
            }
        });
    }

    private static boolean worthSwitching(CapacitorBankBlockEntity bank) {
        double left = bank.lastResult().reactive() / 1000;
        return Math.abs(left) - Math.abs(left + bank.kvar() - bank.bestKvar()) >= WORTH_A_WALK_KVAR;
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= Milestone.ELECTROLYSIS.level();
    }

    private static boolean mostly(ItemStack stack, com.trtr.chem.Substance substance) {
        Mixture mixture = Compositions.of(stack);
        return !mixture.isEmpty() && mixture.amountOf(substance) >= 0.9 * mixture.totalMoles();
    }

    /** 这座槽子此刻要换的阳极料；不用换返回 null。 */
    @Nullable
    private static Predicate<ItemStack> anodeWanted(CellBlockEntity cell) {
        return switch (cell.kind()) {
            case HALL_HEROULT -> cell.anode().amountOf(TRTRSubstances.CARBON) < LOW_ANODE_MOL
                    ? stack -> mostly(stack, TRTRSubstances.CARBON) && cell.wants(stack) : null;
            case COPPER_REFINING -> cell.anode().totalMoles() < LOW_ANODE_MOL ? cell::wants : null;
            default -> null;
        };
    }

    /** 熔盐槽（钠、镁）缺料时要投的炉料；出槽之外他看的第二件事（docs/021"电工只会两种槽"已放宽到全部）。 */
    public static final double LOW_BATH_MOL = 10;

    @Nullable
    private static Predicate<ItemStack> chargeWanted(CellBlockEntity cell) {
        return switch (cell.kind()) {
            case DOWNS, MAGNESIUM -> cell.bath().totalMoles() < LOW_BATH_MOL ? cell::wants : null;
            default -> null;
        };
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Task task = level.getBlockEntity(station) instanceof CellBlockEntity cell ? tend(worker, level, station, cell) : null;
        if (task != null) return task;
        task = round(worker, level, station);
        if (task == null) task = bringIntoStep(worker, level, station);
        if (task == null) task = matchCapacitors(worker, level, station);
        return task != null ? task : deposit(worker, level, stack -> false);
    }

    @Nullable
    private static Task tend(SettlerEntity worker, ServerLevel level, BlockPos station, CellBlockEntity cell) {
        if (cell.deposit().totalMoles() >= TAP_MOL) {
            return new Task(station, 40, () -> Hands.click(worker, level, station, null));
        }
        Predicate<ItemStack> anode = anodeWanted(cell);
        // The alarm stays up until the pot has run again: he feeds once, and looks at the bath before feeding more.
        double bath = cell.bath().totalMoles();
        boolean starved = cell.anodeEffect() && (bath <= 0 || cell.bath().amountOf(ElectricSubstances.ALUMINA) / bath < FED_FRACTION);
        Predicate<ItemStack> alumina = cell.kind() == CellBlockEntity.Kind.HALL_HEROULT && starved
                ? stack -> mostly(stack, ElectricSubstances.ALUMINA) : null;
        Predicate<ItemStack> salts = chargeWanted(cell);
        Predicate<ItemStack> feed = alumina != null ? alumina : salts;
        if (anode != null) {
            if (worker.carried(anode) > 0) {
                return new Task(station, 40, () -> Hands.click(worker, level, station, anode));
            }
            Task block = fetch(worker, level, ANODE_BLOCK.and(anode), 1);
            if (block != null) return block;
            Task other = fetch(worker, level, anode, 1);
            if (other != null) return other;
        }
        if (feed != null) {
            if (worker.carried(feed) > 0) {
                return new Task(station, 20, () -> Hands.click(worker, level, station, feed));
            }
            return fetch(worker, level, feed, 1);
        }
        return null;
    }
}
