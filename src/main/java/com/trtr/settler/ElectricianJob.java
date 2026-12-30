package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.electric.CellBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 电工（docs/021 职业表"发电机、电解槽：换阳极、出槽、打壳"；docs/014 电解）。工位是一座电解槽。他看着槽子做三件事，
 * 每一件都是他的"手"去点电解槽，和玩家同一段代码：
 *
 * <ul>
 * <li><b>换阳极</b>：铝电解槽的碳阳极烧到不足 {@value #LOW_ANODE_MOL} mol 碳，就从仓库取碳阳极块挂上
 * （没有阳极块才用别的碳料）；铜精炼槽的粗铜阳极溶到不足 {@value #LOW_ANODE_MOL} mol，取粗铜挂上。</li>
 * <li><b>打壳加料</b>：铝电解槽缺氧化铝、进了阳极效应（槽压跳到 30 V，比较器输出满格），他取一份氧化铝投进去。
 * 平时不加：他只认阳极效应这个信号，所以一份氧化铝吃完才有下一份。</li>
 * <li><b>出槽</b>：阴极上攒下的产物到 {@value #TAP_MOL} mol 就出一次槽，连同阳极泥交回仓库。</li>
 * </ul>
 * 他不管电：没电的槽子他只是守着。"带徒弟"的门槛是文明等级 8（电解槽出过产品）——那一刻是槽子自己到的。
 */
public final class ElectricianJob extends Profession {
    public static final double LOW_ANODE_MOL = 15;
    public static final double TAP_MOL = 10;
    /** 槽里的氧化铝占到这个份额就算加过料了，不再加。 */
    public static final double FED_FRACTION = 0.05;
    private static final Predicate<ItemStack> ANODE_BLOCK = stack -> stack.is(SynthesisModule.CARBON_ANODE.get());

    ElectricianJob() {
        super("electrician", Milestone.ELECTROLYSIS.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof CellBlockEntity;
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= minLevel();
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
        if (!(level.getBlockEntity(station) instanceof CellBlockEntity cell)) return null;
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
        Predicate<ItemStack> keep = stack -> anode != null && anode.test(stack) || feed != null && feed.test(stack);
        if (worker.carried(keep.negate()) > 0) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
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
