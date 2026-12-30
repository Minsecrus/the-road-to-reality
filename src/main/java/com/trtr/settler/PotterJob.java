package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.civ.Milestone;
import com.trtr.crafting.KilnRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 陶工（docs/021 职业表）：工位是一座陶窑。从仓库取生坯（标签 {@code trtr:settler/potter_ware}）装窑，
 * 加四份燃料（先木炭，没有就木柴），点火，烧成后出窑送回仓库。制坯还得玩家自己合成。
 * 他不判断窑温：没有烟囱的窑烧不成坩埚，他会一直添柴。
 *
 * <p>"带徒弟"的门槛是文明等级 1（烧出过第一窑陶器）：出窑没有事件可观察。
 */
public final class PotterJob extends Profession {
    public static final int FUEL_PER_FIRING = 4;
    private static final Predicate<ItemStack> WARE = stack -> stack.is(SettlerModule.POTTER_WARE);
    private static final Predicate<ItemStack> FUEL = stack -> SmallFurnaceBlockEntity.smallFuelOf(stack) != null;

    PotterJob() {
        super("potter", Milestone.FIRED_POTTERY.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(TRTRBlocks.KILN.get());
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= minLevel();
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof KilnBlockEntity kiln)) return null;
        boolean raw = false;
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack item = kiln.getItem(slot);
            if (item.isEmpty()) continue;
            if (KilnRecipes.finished(item)) {
                return new Task(station, 10, () -> worker.carry(kiln.takeOut()));
            }
            raw = true;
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
        if (kiln.fuelCount() >= FUEL_PER_FIRING) {
            return new Task(station, 10, kiln::ignite);
        }
        if (worker.carried(FUEL) > 0) {
            return new Task(station, 10, () -> stoke(worker, kiln));
        }
        int missing = FUEL_PER_FIRING - kiln.fuelCount();
        Task charcoal = fetch(worker, level, stack -> stack.is(Items.CHARCOAL), missing);
        return charcoal != null ? charcoal : fetch(worker, level, FUEL, missing);
    }

    private static void load(SettlerEntity worker, KilnBlockEntity kiln) {
        for (ItemStack stack : worker.inventory().getItems()) {
            if (!stack.isEmpty() && WARE.test(stack)) kiln.insert(stack);
        }
        worker.inventory().setChanged();
    }

    private static void stoke(SettlerEntity worker, KilnBlockEntity kiln) {
        while (kiln.fuelCount() < FUEL_PER_FIRING) {
            ItemStack fuel = worker.takeCarried(FUEL);
            com.trtr.process.FurnaceFuel kind = SmallFurnaceBlockEntity.smallFuelOf(fuel);
            if (kind == null || !kiln.addFuel(kind)) break;
        }
    }
}
