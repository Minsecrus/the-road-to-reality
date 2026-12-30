package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.chem.Solution;
import com.trtr.civ.Milestone;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.SteamRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 司炉（docs/021 职业表；docs/014 蒸汽）：工位是一台锅炉。看水位、添煤、点火：
 *
 * <ul>
 * <li>水位低于 {@value #LOW_WATER} 就上水：仓库里有水桶就一桶一桶提来倒（空桶带回仓库），
 * 否则锅炉旁 {@value #WATER_RANGE} 格内有水就直接打水。</li>
 * <li>炉膛里的燃料剩不到两块木炭的热量就添燃料（工人的"手"拿着燃料点锅炉，和玩家同一段代码）。</li>
 * <li>有水有燃料而火灭着就点火。<b>没水绝不点火；烧着的锅炉水快干了又上不了水，他就撤火</b>——干烧 30 秒锅炉就炸。</li>
 * </ul>
 * 他不管水垢和安全阀：硬水结垢、没装安全阀超压，都还得主人自己操心。
 * "带徒弟"的门槛是文明等级 6（蒸汽机带动过负载）：那一刻是机器自己到的，没有物品可作凭据。
 */
public final class StokerJob extends Profession {
    public static final double LOW_WATER = 0.5;
    public static final double DRY_WATER = 0.1;
    /** 炉膛里剩的燃料不到这么多焦耳（约两块木炭）就添。 */
    public static final double LOW_FUEL_JOULES = 8.0e6;
    public static final int WATER_RANGE = 4;
    private static final int FUEL_BATCH = 8;
    private static final Predicate<ItemStack> FUEL = stack -> FurnaceBlockEntity.fuelOf(stack) != null;
    private static final Predicate<ItemStack> WATER = stack -> stack.is(Items.WATER_BUCKET);

    StokerJob() {
        super("stoker", Milestone.STEAM.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof BoilerBlockEntity;
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Settlements.civLevel(level, settlement) >= minLevel();
    }

    private static boolean lowFuel(SteamRules.Boiler boiler) {
        return boiler.fuelJoules() < LOW_FUEL_JOULES;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof BoilerBlockEntity entity)) return null;
        SteamRules.Boiler boiler = entity.boiler();
        Settlement settlement = worker.settlement();
        if (boiler.waterFraction() < LOW_WATER) {
            if (worker.carried(WATER) > 0) {
                return new Task(station, 20, () -> Hands.click(worker, level, station, WATER));
            }
            Task bucket = fetch(worker, level, WATER, 1);
            if (bucket != null) return bucket;
            if (Work.nearest(level, station, WATER_RANGE, 2, station, (pos, state) -> state.getFluidState().is(FluidTags.WATER)) != null) {
                return new Task(station, 40, () -> entity.addWater(Solution.water(1000)));
            }
            if (boiler.lit() && boiler.waterFraction() < DRY_WATER) {
                return new Task(station, 10, () -> {
                    boiler.extinguish();
                    entity.setChanged();
                });
            }
        }
        if (worker.carried(FUEL.or(WATER).negate()) > 0) {
            Task deposit = deposit(worker, level, FUEL.or(WATER));
            if (deposit != null) return deposit;
        }
        if (lowFuel(boiler)) {
            if (worker.carried(FUEL) > 0) {
                return new Task(station, 10, () -> {
                    while (worker.carried(FUEL) > 0 && Hands.click(worker, level, station, FUEL)) {
                        // each click shovels one piece in
                    }
                });
            }
            Task fuel = fetch(worker, level, FUEL, FUEL_BATCH);
            if (fuel != null) return fuel;
        }
        if (!boiler.lit() && boiler.fuelJoules() > 0 && boiler.waterFraction() >= DRY_WATER) {
            return new Task(station, 10, () -> {
                if (boiler.ignite()) entity.setChanged();
            });
        }
        return settlement != null && worker.carried(stack -> stack.is(Items.BUCKET)) > 0 ? deposit(worker, level, FUEL) : null;
    }
}
