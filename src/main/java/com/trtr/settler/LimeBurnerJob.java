package com.trtr.settler;

import java.util.List;
import java.util.function.Predicate;

import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 石灰工（docs/021 职业表；docs/017 石灰）：工位是一座竖窑的窑膛（{@code kiln_hearth}）。
 * 窑体完好时，从仓库取石灰石（或泥灰岩）装窑，添够燃料，点火，烧着时看着火、不够就接着添；火灭后把窑里的东西全部出窑
 * （生石灰、草木灰，连同没烧透的石灰石，后者下一窑再装）。他不鼓风；添几份由试算说了算（{@link KilnHearthBlockEntity#trial}），
 * 哪种燃料都烧不到分解温度就不点火，报给主人。出窑要等窑凉到手拿得了（光手 330 K，戴皮手套 600 K）。"带徒弟"的凭据：主人背包里有过生石灰或水硬石灰。
 */
public final class LimeBurnerJob extends Profession {
    /** 先用木炭：又热又干净。 */
    private static final List<FurnaceFuel> FUELS = List.of(FurnaceFuel.CHARCOAL, FurnaceFuel.COKE, FurnaceFuel.COAL, FurnaceFuel.FIREWOOD);
    /** 火膛里只剩这么几份时才又去看一眼够不够。 */
    private static final int LOW_FUEL = 3;
    private static final String PHASE = "phase";
    private static final int IDLE = 0;
    private static final int LOADED = 1;
    private static final int FIRED = 2;
    private static final Predicate<ItemStack> STONE =
            stack -> stack.is(LimeModule.LIMESTONE_ITEM.get()) || stack.is(LimeModule.MARLY_LIMESTONE_ITEM.get());
    private static final Predicate<ItemStack> FUEL = stack -> FurnaceBlockEntity.fuelOf(stack) != null;

    LimeBurnerJob() {
        super("lime_burner", 4);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(LimeModule.KILN_HEARTH.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(LimeModule.QUICKLIME.get()) || stack.is(LimeModule.HYDRAULIC_LIME.get());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof KilnHearthBlockEntity kiln) || !kiln.structureValid()) return null;
        int phase = worker.jobData().getInt(PHASE);
        if (kiln.isLit()) return kiln.fuelCount() <= LOW_FUEL ? stoke(worker, level, station, kiln) : null;
        if (phase == FIRED || (phase == IDLE && !kiln.isEmpty())) {
            // 出窑是伸手进去掏：窑还烫手就等它凉。戴着皮手套的 600 K 就能出，光手要等到 330 K。
            if (!kiln.isEmpty() && !worker.canHandle(kiln.temperature())) return null;
            if (kiln.isEmpty()) {
                worker.jobData().putInt(PHASE, IDLE);
            } else {
                return new Task(station, 20, () -> {
                    for (ItemStack taken = kiln.takeOut(); !taken.isEmpty(); taken = kiln.takeOut()) worker.carry(taken);
                    worker.jobData().putInt(PHASE, IDLE);
                });
            }
        }
        if (worker.carried(STONE.or(FUEL).negate()) > 0) {
            Task deposit = deposit(worker, level, STONE.or(FUEL));
            if (deposit != null) return deposit;
        }
        if (phase != LOADED) {
            if (worker.carried(STONE) > 0) {
                return new Task(station, 20, () -> {
                    ItemStack stone = worker.findCarried(STONE);
                    while (!stone.isEmpty() && kiln.insert(stone) > 0) stone = worker.findCarried(STONE);
                    if (!kiln.isEmpty()) worker.jobData().putInt(PHASE, LOADED);
                });
            }
            return fetch(worker, level, STONE, KilnHearthBlockEntity.SLOT_LIMIT);
        }
        return stoke(worker, level, station, kiln);
    }

    /** 照试算添燃料；够了就点火。一膛装不下一窑的燃料就先装满点着，烧下去再添。 */
    @Nullable
    private Task stoke(SettlerEntity worker, ServerLevel level, BlockPos station, KilnHearthBlockEntity kiln) {
        boolean hopeless = true;
        Task light = kiln.isLit() ? null : new Task(station, 10, () -> {
            if (kiln.ignite()) worker.jobData().putInt(PHASE, FIRED);
        });
        for (FurnaceFuel fuel : FUELS) {
            FurnaceTrial.Plan plan = kiln.trial(fuel);
            if (plan.state() == FurnaceTrial.State.IDLE) return null;
            if (plan.state() == FurnaceTrial.State.READY) {
                settled(worker);
                return light;
            }
            int missing = plan.missing();
            if (plan.state() == FurnaceTrial.State.TOO_COOL && kiln.stepParams().targetK(fuel, false) > plan.hottestNeed()) {
                missing = kiln.params().fuelCapacity() - kiln.fuelCount();
                if (missing <= 0) return light;
            }
            if (missing <= 0) continue;
            hopeless = false;
            Predicate<ItemStack> kind = stack -> FurnaceBlockEntity.fuelOf(stack) == fuel;
            int wanted = missing;
            if (worker.carried(kind) > 0) {
                return new Task(station, 10, () -> {
                    for (int left = wanted; left > 0 && worker.carried(kind) > 0 && kiln.addFuel(fuel); left--) worker.takeCarried(kind);
                });
            }
            Task fetched = fetch(worker, level, kind, wanted);
            if (fetched != null) return fetched;
        }
        if (hopeless) report(worker, level, "message.trtr.potter_kiln_too_cool");
        return null;
    }
}
