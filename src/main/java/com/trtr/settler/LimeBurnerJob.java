package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 石灰工（docs/021 职业表；docs/017 石灰）：工位是一座竖窑的窑膛（{@code kiln_hearth}）。
 * 窑体完好时，从仓库取石灰石（或泥灰岩）装窑，加 {@value #FUEL_PER_FIRING} 份燃料，点火；火灭后把窑里的东西全部出窑
 * （生石灰、草木灰，连同没烧透的石灰石，后者下一窑再装）。他不鼓风、不判断窑温：砖窑加木炭够得着石灰石的分解温度，
 * 窑砌得不对就一直出生料。出窑要等窑凉到手拿得了（光手 330 K，戴皮手套 600 K）。"带徒弟"的凭据：主人背包里有过生石灰或水硬石灰。
 */
public final class LimeBurnerJob extends Profession {
    public static final int FUEL_PER_FIRING = 4;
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
        if (kiln.isLit()) return null; // burning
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
        if (kiln.fuelCount() >= FUEL_PER_FIRING) {
            return new Task(station, 10, () -> {
                if (kiln.ignite()) worker.jobData().putInt(PHASE, FIRED);
            });
        }
        if (worker.carried(FUEL) > 0) {
            return new Task(station, 10, () -> {
                while (kiln.fuelCount() < FUEL_PER_FIRING) {
                    ItemStack fuel = worker.takeCarried(FUEL);
                    FurnaceFuel kind = FurnaceBlockEntity.fuelOf(fuel);
                    if (kind == null || !kiln.addFuel(kind)) {
                        if (!fuel.isEmpty()) worker.carry(fuel);
                        break;
                    }
                }
            });
        }
        return fetch(worker, level, FUEL, FUEL_PER_FIRING - kiln.fuelCount());
    }
}
