package com.trtr.settler;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.trtr.civ.Milestone;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.ChargeSheetRules.Kind;
import com.trtr.process.ChargeSheetRules.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 化工（docs/021 职业表"各类化工设备：投料、看液位、排渣"）。工位是化工、合成模块的任何一台设备，或一只容器
 * （釜、槽、塔、蒸馏器都是容器）；他手里要有一张在<b>同一种设备</b>上录下的配料单。
 *
 * <p>配料单在坩埚炉以外的设备上是"设备通用"的（{@link ChargeSheets}）：录的是玩家对这台设备的每一次生效的右键
 * ——手里拿的什么、点的哪一面、是否潜行、用掉几件——连同它发生在设备走过的第几秒。化工原样重放：
 * 开工前从仓库取齐单子上用掉的东西和要拿在手里的工具（火把、桶、钩子，各一件），
 * 然后设备每走一秒，他的"手"就去点到点的那几下，走的是玩家点击的同一段代码；一下点不成（料不对、设备满了）就跳过。
 * 全程走完，手里得到的东西（产物、空桶、渣）连同工具一起交回仓库，再开下一批。他不看液位、不判断：单子怎么写就怎么做。
 *
 * <p>别的职业认领的设备（石灰窑、玻璃窑、锅炉、机床、电解槽）不归他。"带徒弟"的门槛是文明等级 7（做出过硫酸）
 * 加一张录好的配料单——单子本身就是主人亲手做过一遍的记录。
 */
public final class ChemistJob extends Profession implements ChargeSheets.Replayer {
    private static final String RUNNING = "running";
    private static final String SECOND = "second";
    private static final String NEXT = "next";
    private static final java.util.Set<String> MODULES = java.util.Set.of("chemworks", "synthesis", "fluid");

    ChemistJob() {
        super("chemist", Milestone.SULFURIC_ACID.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity != null && ChargeSheets.isDevice(entity) && MODULES.contains(ChargeSheets.module(entity));
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= minLevel();
    }

    @Nullable
    private static ChargeSheet sheetFor(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ChargeSheet sheet = worker.sheet().get(SettlerModule.SHEET.get());
        return sheet != null && sheet.generic() && sheet.device().equals(ChargeSheets.deviceId(level, station)) ? sheet : null;
    }

    private static Predicate<ItemStack> item(String id) {
        return stack -> Store.id(stack).equals(id);
    }

    @Override
    public boolean replaying(SettlerEntity worker) {
        return worker.jobData().getBoolean(RUNNING);
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return planReplay(worker, level, station);
    }

    /** 照一张"设备通用"的配料单干一批；冶工在坩埚炉以外的炉子上也走这里。 */
    @Nullable
    static Task planReplay(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ChargeSheet sheet = sheetFor(worker, level, station);
        if (sheet == null) return null;
        if (worker.jobData().getBoolean(RUNNING)) {
            ChargeSheets.registerReplay(level, station, worker);
            return null; // the device's clock drives the batch
        }
        Map<String, Integer> needed = ChargeSheetRules.requirements(sheet.ops());
        // Between batches everything goes home: products, empties and the tools too.
        boolean complete = true;
        for (Map.Entry<String, Integer> entry : needed.entrySet()) {
            complete &= worker.carried(item(entry.getKey())) >= entry.getValue();
        }
        Predicate<ItemStack> wanted = stack -> needed.containsKey(Store.id(stack));
        if (worker.carried(wanted.negate()) > 0) {
            Task deposit = deposit(worker, level, wanted);
            if (deposit != null) return deposit;
        }
        if (!complete) {
            // Something is not to be had: put back what he took, and wait. He looks first, or he would carry the rest to and fro all day.
            Need[] needs = needed.entrySet().stream().map(entry -> new Need(item(entry.getKey()), entry.getValue())).toArray(Need[]::new);
            if (!available(worker, level, needs)) return deposit(worker, level, stack -> false);
            for (Need need : needs) {
                if (!need.met(worker)) return fetch(worker, level, need.what(), need.count() - worker.carried(need.what()));
            }
        }
        return new Task(station, 20, () -> start(worker, level, station));
    }

    private static void start(SettlerEntity worker, ServerLevel level, BlockPos station) {
        CompoundTag data = worker.jobData();
        data.putBoolean(RUNNING, true);
        data.putInt(SECOND, 0);
        data.putInt(NEXT, 0);
        ChargeSheets.registerReplay(level, station, worker);
        applyDue(worker, level, station);
    }

    @Override
    public void deviceSecond(SettlerEntity worker, ServerLevel level, BlockPos station) {
        replaySecond(worker, level, station);
    }

    static void replaySecond(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!worker.jobData().getBoolean(RUNNING)) return;
        worker.jobData().putInt(SECOND, worker.jobData().getInt(SECOND) + 1);
        applyDue(worker, level, station);
    }

    private static void applyDue(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ChargeSheet sheet = sheetFor(worker, level, station);
        CompoundTag data = worker.jobData();
        if (sheet == null) {
            data.putBoolean(RUNNING, false);
            return;
        }
        int second = data.getInt(SECOND);
        int next = data.getInt(NEXT);
        List<Op> ops = sheet.ops();
        while (next < ops.size() && ops.get(next).second() <= second) {
            Op op = ops.get(next++);
            if (op.kind() == Kind.PUMP) {
                // A stroke of the bellows that blow into the device, straight or through a tuyere, if they are still there.
                BlockPos bellows = ChargeSheets.bellows(level, station, op.face());
                if (bellows != null) com.trtr.block.Bellows.stroke(level, bellows, null, 0);
                continue;
            }
            if (op.kind() != Kind.CLICK) continue;
            Direction face = Direction.byName(op.face());
            Hands.click(worker, level, station, face == null ? Direction.UP : face,
                    op.item().isEmpty() ? null : item(op.item()), op.sneak());
        }
        data.putInt(NEXT, next);
        worker.markWorked();
        if (next >= ops.size() && second >= sheet.seconds()) {
            data.putBoolean(RUNNING, false);
        }
    }

    @Override
    public void release(SettlerEntity worker) {
        worker.jobData().putBoolean(RUNNING, false);
    }
}
