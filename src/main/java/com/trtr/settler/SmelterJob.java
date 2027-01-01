package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.Bellows;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.civ.Milestone;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.ChargeSheetRules.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 冶工（docs/021 职业表）：工位是一座坩埚炉，手里要有一张配料单。
 *
 * <ol>
 * <li>备料：炉子熄着、坩埚空着（有残料先扒掉送回仓库）才开炉；按配料单从仓库取齐装料、燃料和要用的范。</li>
 * <li>重放：从开炉起数炉子走过的秒数（{@link ChargeSheets#furnaceSecond}），到了哪一秒就做配料单上那一秒的操作，
 * 调的是玩家用的同一套方块接口，条件也相同（合着盖装不进料、没化开浇不出来）。不判断、不补救：某一步做不成就跳过。</li>
 * <li>收尾：全程秒数走完，把铸件、渣和范送回仓库。</li>
 * </ol>
 *
 * 扒渣不要铲子，装料回炉的旧工具不退木柄。"带徒弟"的门槛是文明等级 2（浇出过铜工具）加一张录好的配料单。
 */
public final class SmelterJob extends Profession implements ChargeSheets.Replayer {
    private static final String RUNNING = "running";
    private static final String SECOND = "second";
    private static final String NEXT = "next";

    SmelterJob() {
        super("smelter");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(TRTRBlocks.CRUCIBLE_FURNACE.get())) return true;
        if (level.getBlockEntity(pos) instanceof com.trtr.furnacegear.Commanded) return true; // 按单子到点上料、放渣、出铁
        // 别的冶炼炉（灰吹炉、锌蒸馏罐、土高炉、搅炼炉、坩埚钢炉……）：照"设备通用"的配料单干，见 ChemistJob。
        return level.getBlockEntity(pos) instanceof com.trtr.multiblock.FurnaceBlockEntity furnace
                && SMELTING_MODULES.contains(ChargeSheets.module(furnace));
    }

    private static final java.util.Set<String> SMELTING_MODULES = java.util.Set.of("leadsilver", "ironworks", "bloomery");

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= Milestone.COPPER_TOOL.level();
    }

    @Nullable
    private static ChargeSheet sheetOf(SettlerEntity worker) {
        return worker.sheet().get(SettlerModule.SHEET.get());
    }

    public static boolean running(SettlerEntity worker) {
        return worker.jobData().getBoolean(RUNNING);
    }

    @Override
    public boolean replaying(SettlerEntity worker) {
        return running(worker);
    }

    @Override
    public void deviceSecond(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        ChargeSheet sheet = sheetOf(worker);
        if (sheet != null && sheet.generic()) {
            ChemistJob.replaySecond(worker, level, pos);
        } else {
            furnaceSecond(worker, level, pos);
        }
    }

    private static Predicate<ItemStack> item(String id) {
        return stack -> Store.id(stack).equals(id);
    }

    private static Predicate<ItemStack> mold(String shape) {
        return stack -> shape.equals(Coins.SHAPE) ? stack.is(SettlerModule.COIN_MOLD.get())
                : TRTRItems.CastShape.ofMold(stack) != null && TRTRItems.CastShape.ofMold(stack).key().equals(shape);
    }

    /** 这一炉要用、所以不交回仓库的东西。 */
    private static Predicate<ItemStack> needed(ChargeSheet sheet) {
        Map<String, Integer> items = ChargeSheetRules.requirements(sheet.ops());
        List<String> molds = ChargeSheetRules.molds(sheet.ops());
        return stack -> items.containsKey(Store.id(stack)) || molds.stream().anyMatch(shape -> mold(shape).test(stack));
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ChargeSheet sheet = sheetOf(worker);
        if (sheet != null && sheet.generic()) return ChemistJob.planReplay(worker, level, station);
        if (sheet == null || !(level.getBlockEntity(station) instanceof CrucibleFurnaceBlockEntity furnace)) return null;
        if (running(worker)) {
            ChargeSheets.registerReplay(level, station, worker);
            return null; // the furnace clock drives the batch
        }
        Predicate<ItemStack> needed = needed(sheet);
        if (worker.carried(needed.negate()) > 0 && !(furnace.cracked() && worker.carried(stack -> stack.is(TRTRItems.CRUCIBLE.get())) > 0)) {
            Task deposit = deposit(worker, level, needed);
            if (deposit != null) return deposit;
        }
        if (furnace.isLit()) {
            return null; // wait for the fire to die
        }
        if (furnace.cracked()) { // 坩埚裂了：从仓库拿一只换上
            Predicate<ItemStack> crucible = stack -> stack.is(TRTRItems.CRUCIBLE.get());
            if (worker.carried(crucible) == 0) return fetch(worker, level, crucible, 1);
            return new Task(station, 20, () -> {
                ItemStack fresh = worker.takeCarried(crucible);
                ItemStack rest = furnace.replaceCrucible(fresh);
                if (!rest.isEmpty()) worker.carry(cold(rest));
                worker.carry(com.trtr.handwork.Sherds.crucible());
            });
        }
        if (!furnace.crucible().isEmpty()) {
            return new Task(station, 20, () -> worker.carry(cold(furnace.skim())));
        }
        List<Need> charge = new ArrayList<>();
        ChargeSheetRules.requirements(sheet.ops()).forEach((id, count) -> charge.add(new Need(item(id), count)));
        ChargeSheetRules.molds(sheet.ops()).forEach(shape -> charge.add(new Need(mold(shape), 1)));
        if (!kit(worker, level, charge.toArray(Need[]::new))) return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
        for (Map.Entry<String, Integer> entry : ChargeSheetRules.requirements(sheet.ops()).entrySet()) {
            int missing = entry.getValue() - worker.carried(item(entry.getKey()));
            if (missing > 0) return fetch(worker, level, item(entry.getKey()), missing);
        }
        for (String shape : ChargeSheetRules.molds(sheet.ops())) {
            if (worker.carried(mold(shape)) == 0) return fetch(worker, level, mold(shape), 1);
        }
        return new Task(station, 20, () -> start(worker, level, station));
    }

    private static void start(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockState state = level.getBlockState(station);
        if (state.getValue(CrucibleFurnaceBlock.OPEN)) {
            level.setBlock(station, state.setValue(CrucibleFurnaceBlock.OPEN, false), 3);
        }
        CompoundTag data = worker.jobData();
        data.putBoolean(RUNNING, true);
        data.putInt(SECOND, 0);
        data.putInt(NEXT, 0);
        ChargeSheets.registerReplay(level, station, worker);
        applyDue(worker, level, station);
    }

    /** 炉子又走了一秒：做配料单上到点的操作；走完全程就收工。 */
    static void furnaceSecond(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!running(worker)) return;
        CompoundTag data = worker.jobData();
        data.putInt(SECOND, data.getInt(SECOND) + 1);
        applyDue(worker, level, station);
    }

    private static void applyDue(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ChargeSheet sheet = sheetOf(worker);
        CompoundTag data = worker.jobData();
        if (sheet == null || !(level.getBlockEntity(station) instanceof CrucibleFurnaceBlockEntity furnace)) {
            data.putBoolean(RUNNING, false);
            return;
        }
        int second = data.getInt(SECOND);
        int next = data.getInt(NEXT);
        List<Op> ops = sheet.ops();
        while (next < ops.size() && ops.get(next).second() <= second) {
            perform(worker, level, station, furnace, ops.get(next++));
        }
        data.putInt(NEXT, next);
        worker.markWorked();
        if (next >= ops.size() && second >= sheet.seconds()) {
            data.putBoolean(RUNNING, false);
        }
    }

    private static void perform(SettlerEntity worker, ServerLevel level, BlockPos station,
            CrucibleFurnaceBlockEntity furnace, Op op) {
        switch (op.kind()) {
            case FUEL -> {
                ItemStack fuel = worker.findCarried(item(op.item()));
                com.trtr.process.FurnaceFuel kind = com.trtr.block.entity.SmallFurnaceBlockEntity.smallFuelOf(fuel);
                if (kind != null && furnace.addFuel(kind)) fuel.shrink(1);
            }
            case CHARGE -> {
                ItemStack carried = worker.findCarried(item(op.item()));
                if (!carried.isEmpty() && furnace.lidOpen() && furnace.charge(carried.copyWithCount(1))) carried.shrink(1);
            }
            case LIGHT -> furnace.ignite();
            case LID -> level.setBlock(station, level.getBlockState(station).cycle(CrucibleFurnaceBlock.OPEN), 3);
            case PUMP -> {
                BlockPos bellows = Bellows.against(level, station);
                if (bellows != null) Bellows.stroke(level, bellows, null, 0);
            }
            case CAST -> cast(worker, level, furnace, op.item());
            case SKIM -> {
                if (furnace.lidOpen()) {
                    ItemStack slag = furnace.skim();
                    if (!slag.isEmpty()) worker.carry(cold(slag));
                }
            }
            case CLICK -> { } // sheets recorded on other devices are the chemist's
        }
    }

    private static void cast(SettlerEntity worker, ServerLevel level, CrucibleFurnaceBlockEntity furnace, String shape) {
        ItemStack mold = worker.findCarried(mold(shape));
        if (mold.isEmpty() || !furnace.lidOpen()) return;
        ItemStack cast;
        if (shape.equals(Coins.SHAPE)) {
            cast = Coins.cast(furnace);
        } else {
            TRTRItems.CastShape form = TRTRItems.CastShape.ofMold(mold);
            cast = form != null && furnace.canCast(form) ? furnace.cast(form) : ItemStack.EMPTY;
        }
        if (cast.isEmpty()) return;
        mold.hurtAndBreak(1, level, worker, item -> worker.carry(com.trtr.handwork.Sherds.mold()));
        worker.carry(cold(cast));
        worker.hotWork(); // molten metal spits: sparks every few pours, an apron stops them
    }

    /** 他把铸件和渣搁在炉边凉透了才收，仓库里才归得成一摞；那一两分钟不另算。 */
    private static ItemStack cold(ItemStack made) {
        made.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        return made;
    }

    @Override
    public void release(SettlerEntity worker) {
        worker.jobData().putBoolean(RUNNING, false);
    }
}
