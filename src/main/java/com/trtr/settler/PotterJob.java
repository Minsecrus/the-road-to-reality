package com.trtr.settler;

import java.util.List;
import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.civ.Milestone;
import com.trtr.crafting.KilnRecipes;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 陶工（docs/021 职业表）：工位是一座陶窑。从仓库取生坯（标签 {@code trtr:settler/potter_ware}）装窑，
 * 添燃料（先木炭，没有就木柴），点火，烧成后出窑送回仓库。制坯还得玩家自己合成。
 * 添几份由试算说了算（{@link KilnBlockEntity#trial}），和玩家在窑前看到的是同一个数：窑还热着就少添，
 * 这种燃料烧不到要的火候就换一种，都不行就不点火，报给主人。
 *
 * <p>"带徒弟"的门槛是文明等级 1（烧出过第一窑陶器）：出窑没有事件可观察。
 */
public final class PotterJob extends Profession {
    /** 先用木炭。 */
    private static final List<FurnaceFuel> FUELS = List.of(FurnaceFuel.CHARCOAL, FurnaceFuel.FIREWOOD);
    private static final Predicate<ItemStack> WARE = stack -> stack.is(SettlerModule.POTTER_WARE);
    private static final Predicate<ItemStack> FUEL = stack -> SmallFurnaceBlockEntity.smallFuelOf(stack) != null;

    PotterJob() {
        super("potter");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(TRTRBlocks.KILN.get());
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= Milestone.FIRED_POTTERY.level();
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof KilnBlockEntity kiln)) return null;
        boolean raw = false, wet = false;
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack item = kiln.getItem(slot);
            if (item.isEmpty()) continue;
            if (KilnRecipes.finished(item)) {
                // Glowing bricks crack for him as they do for the player: he lets the kiln cool.
                return kiln.cracksIfTaken(kiln.nextOut()) ? null : new Task(station, 10, () -> worker.carry(kiln.takeOut()));
            }
            raw = true;
            wet |= com.trtr.clay.Clays.wetness(item, level.getGameTime()) > 0;
        }
        if (worker.carried(WARE.or(FUEL).negate()) > 0) {
            return deposit(worker, level, WARE.or(FUEL));
        }
        if (kiln.isLit()) {
            return null; // firing: wait
        }
        if (!raw) {
            if (worker.carried(WARE) > 0) {
                return new Task(station, 20, () -> load(worker, kiln));
            }
            return fetch(worker, level, WARE, KilnBlockEntity.SLOTS * KilnBlockEntity.SLOT_LIMIT);
        }
        boolean hopeless = true;
        for (FurnaceFuel fuel : FUELS) {
            FurnaceTrial.Plan plan = kiln.trial(fuel).plan();
            if (plan.state() == FurnaceTrial.State.IDLE) { // nothing of his: a cone left in there
                return new Task(station, 10, () -> worker.carry(kiln.takeOut()));
            }
            if (plan.state() == FurnaceTrial.State.READY) {
                if (wet) return null; // set in the kiln, and left to dry
                settled(worker);
                return new Task(station, 10, kiln::ignite);
            }
            if (plan.state() != FurnaceTrial.State.SHORT) continue;
            hopeless = false;
            Predicate<ItemStack> kind = stack -> SmallFurnaceBlockEntity.smallFuelOf(stack) == fuel;
            if (worker.carried(kind) > 0) {
                return new Task(station, 10, () -> stoke(worker, kiln, kind, plan.missing()));
            }
            Task fetched = fetch(worker, level, kind, plan.missing());
            if (fetched != null) return fetched;
        }
        if (hopeless) report(worker, level, "message.trtr.potter_kiln_too_cool");
        return null;
    }

    private static void load(SettlerEntity worker, KilnBlockEntity kiln) {
        for (ItemStack stack : worker.inventory().getItems()) {
            if (!stack.isEmpty() && WARE.test(stack)) kiln.insert(stack);
        }
        worker.inventory().setChanged();
    }

    private static void stoke(SettlerEntity worker, KilnBlockEntity kiln, Predicate<ItemStack> kind, int missing) {
        for (int added = 0; added < missing && worker.carried(kind) > 0; added++) {
            ItemStack piece = worker.takeCarried(kind);
            if (!kiln.addFuel(SmallFurnaceBlockEntity.smallFuelOf(piece))) {
                worker.carry(piece);
                return;
            }
        }
    }
}
