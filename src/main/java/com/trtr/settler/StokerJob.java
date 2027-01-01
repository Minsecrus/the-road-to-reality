package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.chem.Solution;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.WaterPails;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.SteamRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 司炉（docs/021 职业表"锅炉：添煤、看水位"；docs/014 蒸汽）。工位是一口锅炉。每次过来依次做这几件：
 *
 * <ul>
 * <li><b>配齐仪表</b>：没有水位计、安全阀、压力表而仓库里有，就装上。</li>
 * <li><b>该撤火就撤火</b>：水快干了又上不了水；没有安全阀而压力表过了额定的 {@value #OVERPRESSURE} 倍；
 * 水垢厚到 {@value #SCALE_STOP}（到一半就炸）。撤火的缘故告诉主人一次。</li>
 * <li><b>上水</b>：点火前灌到 {@value #FIRST_WATER}，烧起来以后水位低于 {@value #LOW_WATER} 就提桶（仓库里的满桶，或 {@value #WATER_RANGE} 格内的水）。
 * 没有水位计他看不见水位，只好每次都灌到再倒不进一桶为止。</li>
 * <li><b>软化、除垢</b>：锅里是硬水而仓库里有纯碱、钾碱就投一份；水垢过了 {@value #SCALE_WASH} 而仓库里有稀盐酸，
 * 就先熄火，再用酸洗。锅炉没有排污口，沉渣放不掉，除垢只有酸洗这一条路。</li>
 * <li><b>添煤、点火</b>：燃料快见底就添；水、压力、水垢都放心了才点火。安全阀和压力表一样都没有，他不敢点。</li>
 * </ul>
 * 每一件都是他的"手"去点锅炉，和玩家同一段代码。
 * "带徒弟"的门槛是文明等级 6（蒸汽机带动过负载）：那一刻是机器自己到的，没有物品可作凭据。
 */
public final class StokerJob extends Profession {
    public static final double LOW_WATER = 0.5;
    /** 先灌到这么多就生火，边升汽边接着提水：满满一锅要二十桶，等灌够了再点火，半天就过去了。 */
    public static final double FIRST_WATER = 0.2;
    public static final double DRY_WATER = 0.1;
    /** 炉膛里剩的燃料不到这么多焦耳就添：锅炉吃满负荷时一块木炭只烧十秒，要留出走一趟仓库的工夫。 */
    public static final double LOW_FUEL_JOULES = 2.4e7;
    public static final int WATER_RANGE = 4;
    private static final int FUEL_BATCH = 16;
    private static final Predicate<ItemStack> FUEL = stack -> FurnaceBlockEntity.fuelOf(stack) != null;
    private static final Predicate<ItemStack> WATER = com.trtr.fluid.WaterPails::full;
    public static final double OVERPRESSURE = 1.25;
    public static final double SCALE_WASH = 0.1;
    public static final double SCALE_STOP = 0.4;
    /** 软化剂：整份都是纯碱或钾碱的东西（配合料之类里头也有碱，不拿它喂锅炉）。 */
    private static final Predicate<ItemStack> SODA = stack -> {
        Mixture mixture = Compositions.of(stack);
        return FluidItems.capacity(stack) == 0 && !mixture.isEmpty() && alkali(mixture) >= 0.9 * mixture.totalMoles();
    };
    private static final Predicate<ItemStack> ACID = stack -> {
        Substance acid = TRTRSubstances.byId("hydrochloric_acid");
        return acid != null && FluidItems.capacity(stack) > 0 && FluidItems.content(stack).solutes().amountOf(acid) > 0;
    };

    private static double alkali(Mixture mixture) {
        double sum = 0;
        for (String id : new String[] {"sodium_carbonate", "potassium_carbonate"}) {
            Substance substance = TRTRSubstances.byId(id);
            if (substance != null) sum += mixture.amountOf(substance);
        }
        return sum;
    }

    StokerJob() {
        super("stoker", Milestone.STEAM.level());
    }

    @Override
    public int pause() {
        return 40;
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

    /** 提一桶水来：身上有、仓库里有、旁边有水。 */
    private static boolean canFeed(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return available(worker, level, new Need(WATER, 1)) || waterBeside(level, station);
    }

    private static boolean waterBeside(ServerLevel level, BlockPos station) {
        return Work.nearest(level, station, WATER_RANGE, 2, station, (pos, state) -> state.getFluidState().is(FluidTags.WATER)) != null;
    }

    /** 这口锅炉此刻为什么不能烧（译文键）；能烧返回 null。 */
    @Nullable
    private static String danger(BoilerBlockEntity entity, boolean canFeed) {
        SteamRules.Boiler boiler = entity.boiler();
        if (boiler.scale() >= SCALE_STOP) return "message.trtr.stoker_scale";
        // With no glass on the boiler he can only trust the water he can pour in himself.
        boolean dry = entity.hasWaterGauge() ? boiler.waterFraction() < DRY_WATER : entity.freeMb() >= WaterPails.BUCKET_MB;
        if (dry && !canFeed) return "message.trtr.stoker_no_water";
        if (!boiler.safetyValve()) {
            if (!entity.hasPressureGauge()) return "message.trtr.stoker_no_valve";
            if (boiler.gaugeAtm() > OVERPRESSURE * boiler.tier().ratedGaugeAtm()) return "message.trtr.stoker_pressure";
        }
        return null;
    }

    @Nullable
    private static Task fit(SettlerEntity worker, ServerLevel level, BlockPos station, boolean missing, Item part) {
        if (!missing) return null;
        Predicate<ItemStack> spare = stack -> stack.is(part);
        return worker.carried(spare) > 0 ? new Task(station, 40, () -> Hands.click(worker, level, station, spare)) : fetch(worker, level, spare, 1);
    }

    /** 提一桶水倒进锅里。 */
    @Nullable
    private static Task water(SettlerEntity worker, ServerLevel level, BlockPos station, BoilerBlockEntity entity) {
        if (worker.carried(WATER) > 0) return new Task(station, 20, () -> Hands.click(worker, level, station, WATER));
        Task bucket = fetch(worker, level, WATER, 1);
        if (bucket != null) return bucket;
        BlockPos source = Work.nearest(level, station, WATER_RANGE, 2, station, (pos, state) -> state.getFluidState().is(FluidTags.WATER));
        return source == null ? null : new Task(station, 40, () -> {
            Solution drawn = com.trtr.water.Waters.draw(level, source, WaterPails.BUCKET_MB);
            if (drawn.waterMb() > 1e-6 && BoilerBlockEntity.feedWater(drawn)) entity.addWater(drawn);
        });
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof BoilerBlockEntity entity)) return null;
        SteamRules.Boiler boiler = entity.boiler();
        String danger = danger(entity, canFeed(worker, level, station));
        boolean wash = boiler.scale() >= SCALE_WASH && available(worker, level, new Need(ACID, 1));
        if (boiler.lit() && (danger != null || wash)) {
            return new Task(station, 10, () -> {
                boiler.extinguish();
                entity.setChanged();
                if (danger != null) report(worker, level, danger);
            });
        }
        for (Task fitting : new Task[] {fit(worker, level, station, !entity.hasWaterGauge(), IronworksModule.WATER_GAUGE.get()),
                fit(worker, level, station, !boiler.safetyValve(), IronworksModule.SAFETY_VALVE.get()),
                fit(worker, level, station, !entity.hasPressureGauge(), IronworksModule.PRESSURE_GAUGE.get())}) {
            if (fitting != null) return fitting;
        }
        if (wash) {
            return worker.carried(ACID) == 0 ? fetch(worker, level, ACID, 1)
                    : new Task(station, 100, () -> Hands.click(worker, level, station, ACID));
        }
        boolean blind = !entity.hasWaterGauge();
        if (blind ? entity.freeMb() >= WaterPails.BUCKET_MB : boiler.waterFraction() < FIRST_WATER) {
            Task water = water(worker, level, station, entity);
            if (water != null) return water;
        }
        if (boiler.hardWater() && boiler.waterMb() > 0) {
            if (worker.carried(SODA) > 0) return new Task(station, 20, () -> Hands.click(worker, level, station, SODA));
            Task soda = fetch(worker, level, SODA, 1);
            if (soda != null) return soda;
        }
        Predicate<ItemStack> fuel = boiler.lit() ? FUEL
                : FUEL.and(stack -> FurnaceFuel.kindlingK(FurnaceBlockEntity.fuelOf(stack)) <= 0); // anthracite only takes on a burning fire
        if (worker.carried(FUEL.or(WATER).negate()) > 0) {
            Task deposit = deposit(worker, level, FUEL.or(WATER));
            if (deposit != null) return deposit;
        }
        if (lowFuel(boiler)) {
            if (worker.carried(fuel) > 0) {
                return new Task(station, 10, () -> {
                    for (int left = worker.carried(fuel); left > 0 && Hands.click(worker, level, station, fuel); left--) {
                        // each click shovels one piece in
                    }
                });
            }
            Task fetch = fetch(worker, level, fuel, FUEL_BATCH);
            if (fetch != null) return fetch;
        }
        if (danger != null) {
            report(worker, level, danger);
            return null;
        }
        if (boiler.lit() && !blind && boiler.waterFraction() < LOW_WATER) {
            Task water = water(worker, level, station, entity);
            if (water != null) return water;
        }
        if (!boiler.lit() && boiler.fuelJoules() > 0 && boiler.waterFraction() >= DRY_WATER) {
            return new Task(station, 10, () -> {
                if (!boiler.ignite()) return;
                entity.setChanged();
                settled(worker);
            });
        }
        return null;
    }
}
