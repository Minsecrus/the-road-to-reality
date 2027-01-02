package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.multiblock.Cell;
import com.trtr.process.Steelmaking.Phase;

/**
 * 炼一炉钢的试算：把炉子抄一份，照它自己的一秒往前推，记下一路上含碳、热度、渣怎样变，什么时候倒得出来。
 * 搅炼炉、转炉、平炉、电弧炉都是一个 {@link Bath}：不同的只是这一秒怎么走。倒进钢包以后的事在 {@link LadleTrial}。
 */
public final class SteelTrial {
    /** 走到哪一步。 */
    public enum Stage {
        /** 没料。 */
        EMPTY,
        /** 料还没化平，或者炉子不够热，炼不动。 */
        SOLID,
        /** 硅、锰在烧。 */
        SILICON,
        /** 碳在烧。 */
        CARBON,
        /** 碱性转炉的后吹：磷进渣。 */
        AFTERBLOW,
        /** 碳降到底了。 */
        DONE,
        /** 吹过了头，铁在烧。 */
        OVERBLOWN,
        /** 整炉凝死。 */
        FROZEN
    }

    /**
     * 某一刻把它倒出来会是什么。
     *
     * @param kelvin   熔池的温度；freezingK 是这池钢的凝固点
     * @param steel    流得出来的钢；搅炼炉是铁团里的金属
     * @param slag     渣
     * @param pours    倒得出来
     */
    public record Moment(Stage stage, double kelvin, double freezingK, Mixture steel, Mixture slag, boolean pours) {
        public double carbon() {
            return steel.isEmpty() ? 0 : IronProperties.carbonPercent(steel);
        }

        /** 溶着的氧化亚铁，重量 %：多了钢脆。 */
        public double oxide() {
            return Steelmaking.oxidePercent(steel);
        }

        public double phosphorus() {
            return IronProperties.metalWeightPercent(steel, Element.P);
        }

        public double sulfur() {
            return IronProperties.metalWeightPercent(steel, Element.S);
        }

        public double ironMol() {
            return Steelmaking.ironMol(steel);
        }

        /** 倒出来之前池子里的样子：渣的颜色、磷、硫。 */
        public Refining.Reading reading() {
            return Refining.read(steel.plusAll(slag), kelvin);
        }

        /** 会烧掉的合金：铬、锰、钒。镍、铜、钼、钨碰不着氧。 */
        private static final Element[] BURN = {Element.CR, Element.MN, Element.V};

        /** 会烧掉的那几样合金，还有几成在钢里；其余的烧进渣里了。本来就没有是 NaN。 */
        public double kept() {
            double inSteel = 0, all = 0;
            for (Element element : BURN) {
                double metal = atoms(steel, element) * element.atomicMass();
                inSteel += metal;
                all += metal + atoms(slag, element) * element.atomicMass();
            }
            return all < .002 * steel.totalMass() ? Double.NaN : inSteel / all;
        }

        private static double atoms(Mixture mixture, Element element) {
            double sum = 0;
            for (var entry : mixture.asMap().entrySet()) sum += entry.getValue() * entry.getKey().formula().atoms().getOrDefault(element, 0);
            return sum;
        }
    }

    /** 一炉正在炼的钢，抄出来的一份。 */
    public interface Bath {
        Bath copy();

        /** 炉子自己的一秒，照现在这样烧、这样吹、这样搅。 */
        void second();

        Moment now();

        /** 再往下推也没有新鲜事了。 */
        boolean over();
    }

    /**
     * 一路上的样子：第 i 个是 i × step 秒以后。
     *
     * @param settles 走到头了；不然是推到 {@link #PATIENCE} 还在变
     */
    public record Plan(List<Moment> moments, int step, boolean settles) {
        public Moment at(int index) {
            return moments.get(Math.clamp(index, 0, moments.size() - 1));
        }

        public int seconds() {
            return (moments.size() - 1) * step;
        }

        /** 从第几个起倒得出来；一直不行是 −1。 */
        public int firstPour() {
            for (int i = 0; i < moments.size(); i++) if (moments.get(i).pours) return i;
            return -1;
        }
    }

    /** 画得下的点数：再长就隔一个留一个。 */
    private static final int POINTS = 160;
    /** 两个钟头还不见底就不往下推了，秒。 */
    public static final int PATIENCE = 7200;

    public static Plan plan(Bath now) {
        Bath bath = now.copy();
        List<Moment> moments = new ArrayList<>(List.of(bath.now()));
        int step = 1, second = 0;
        for (; second < PATIENCE && !bath.over(); ) {
            bath.second();
            second++;
            if (second % step != 0) continue;
            moments.add(bath.now());
            if (moments.size() <= 2 * POINTS) continue;
            List<Moment> half = new ArrayList<>();
            for (int i = 0; i < moments.size(); i += 2) half.add(moments.get(i));
            moments = half;
            step *= 2;
        }
        if (second % step != 0) moments.add(bath.now());
        return new Plan(moments, step, bath.over());
    }

    /** 炼到了以后，炉子还要热这么多秒才算燃料够：搅炼的人手有停顿，开炉门、拿火钳也要工夫。 */
    private static final int SPARE = Steelmaking.STIR_HOLD_SECONDS;

    /** 添上几件燃料，才推得到含碳 carbon 以下；本来就行是 0，添满了也不行是 −1。不烧火的炉子一直是 0。 */
    public static int missing(Bath now, FurnaceFuel fuel, double carbon) {
        FurnaceModel furnace = now instanceof Puddling puddling ? puddling.furnace : now instanceof OpenHearth hearth ? hearth.furnace : null;
        FurnaceParams params = now instanceof Puddling puddling ? puddling.params : now instanceof OpenHearth hearth ? hearth.params : null;
        if (furnace == null || now.now().stage() == Stage.EMPTY) return 0;
        java.util.function.IntPredicate enough = extra -> {
            FurnaceModel stoked = furnace.copy();
            if (extra > 0) stoked.setFuel(fuel, stoked.fuelCount(fuel) + extra);
            Bath bath = now instanceof Puddling puddling ? new Puddling(puddling.inside.copy(), stoked, params)
                    : new OpenHearth(((OpenHearth) now).inside.copy(), stoked, params, ((OpenHearth) now).lining);
            for (int second = 0; second < PATIENCE && !bath.over(); second++) {
                bath.second();
                Moment moment = bath.now();
                if (!moment.pours || moment.carbon() > carbon) continue;
                for (int spare = 0; spare < SPARE; spare++) bath.second();
                return stoked.temperature() >= (now instanceof Puddling ? Steelmaking.PUDDLE_MIN_K : Steelmaking.OPEN_HEARTH_MIN_K);
            }
            return false;
        };
        int room = Math.max(0, params.fuelCapacity() - furnace.fuelCount());
        return enough.test(0) ? 0 : room == 0 || !enough.test(room) ? -1 : FurnaceTrial.least(room, enough);
    }

    // ---- 转炉

    /** ratio 是鼓风机给几成的风。 */
    public record Converter(ConverterBath inside, double ratio, Cell.Lining lining) implements Bath {
        /** 吹过头到这个份上就不看了：铁已经烧掉一大截。 */
        private static final double RUINED = 2 * Steelmaking.OVERBLOWN_OXIDE_PERCENT;

        @Override
        public Converter copy() {
            return new Converter(inside.copy(), ratio, lining);
        }

        @Override
        public void second() {
            inside.second(ratio, lining);
        }

        @Override
        public Moment now() {
            if (!inside.hasCharge()) return new Moment(inside.coldIronMol() > 1e-6 ? Stage.SOLID : Stage.EMPTY, Heat.AMBIENT_K, 0, Mixture.empty(Heat.AMBIENT_K), Mixture.empty(Heat.AMBIENT_K), false);
            Stage stage = inside.frozen() ? Stage.FROZEN : inside.cokeCarbonMol() > 1e-6 && (inside.coldIronMol() > 1e-6 || inside.chillK() > 1e-6) ? Stage.SOLID : switch (inside.phase(lining)) {
                case SILICON -> Stage.SILICON;
                case CARBON -> Stage.CARBON;
                case AFTERBLOW -> Stage.AFTERBLOW;
                case END -> Stage.DONE;
                case OVERBLOWN -> Stage.OVERBLOWN;
            };
            return new Moment(stage, inside.temperatureK(), ColdCharge.freezingK(inside.bath()), inside.steel(), Steelmaking.slag(inside.bath()), !inside.frozen() && inside.blown() > 0);
        }

        @Override
        public boolean over() {
            return inside.frozen() || inside.liningLeft() <= 0 || !inside.wantsBlast() || inside.hasCharge() && inside.phase(lining) == Phase.OVERBLOWN && Steelmaking.oxidePercent(inside.bath()) > RUINED;
        }
    }

    // ---- 烧火的两种：搅炼炉、平炉

    /** 炉子自己的一秒：称料，走一步，里头的反应走一步，再把变了样的料换上去。和 FurnaceBlockEntity 每秒做的一样。 */
    private static void fire(FurnaceModel furnace, FurnaceParams params, java.util.function.Supplier<Mixture> ware, Runnable process) {
        furnace.setWare(ware.get(), params.ambientK());
        furnace.step(params, true);
        process.run();
    }

    /** 火灭了，炉子凉到炼不动：没有下文了。 */
    private static boolean cold(FurnaceModel furnace, double neededK) {
        return !furnace.isLit() && furnace.temperature() < neededK;
    }

    public record Puddling(PuddleBath inside, FurnaceModel furnace, FurnaceParams params) implements Bath {
        @Override
        public Puddling copy() {
            return new Puddling(inside.copy(), furnace.copy(), params);
        }

        /** 点上火，一直有人搅。 */
        @Override
        public void second() {
            if (!furnace.isLit()) furnace.ignite();
            fire(furnace, params, inside::bath, () -> inside.second(furnace.temperature(), true));
        }

        @Override
        public Moment now() {
            if (inside.bath().isEmpty()) return new Moment(Stage.EMPTY, furnace.temperature(), 0, inside.bath(), inside.bath(), false);
            Steelmaking.Puddled made = inside.now();
            double done = inside.progress();
            Stage stage = done >= 1 ? Stage.DONE : !inside.fluid(furnace.temperature()) ? Stage.SOLID : done < 0.25 ? Stage.SILICON : Stage.CARBON; // silicon goes in the first quarter: Steelmaking.puddled
            return new Moment(stage, furnace.temperature(), ColdCharge.freezingK(made.metal()), made.metal(), made.slag(), inside.stirred() > 0);
        }

        @Override
        public boolean over() {
            return inside.bath().isEmpty() || inside.progress() >= 1 || furnace.fuelCount() == 0 && cold(furnace, Steelmaking.PUDDLE_MIN_K);
        }
    }

    public record OpenHearth(OpenHearthBath inside, FurnaceModel furnace, FurnaceParams params, Cell.Lining lining) implements Bath {
        @Override
        public OpenHearth copy() {
            return new OpenHearth(inside.copy(), furnace.copy(), params, lining);
        }

        @Override
        public void second() {
            if (!furnace.isLit()) furnace.ignite();
            fire(furnace, params, inside::bath, () -> inside.second(furnace.temperature(), lining));
        }

        @Override
        public Moment now() {
            Mixture bath = inside.bath();
            if (Steelmaking.ironMol(bath) <= 0) return new Moment(Stage.EMPTY, furnace.temperature(), 0, Mixture.empty(Heat.AMBIENT_K), bath, false);
            boolean hot = OpenHearthBath.hot(furnace.temperature());
            Stage stage = !hot ? Stage.SOLID : Steelmaking.percent(bath, Element.SI) > 0.05 ? Stage.SILICON : IronProperties.carbonPercent(bath) > FLOOR ? Stage.CARBON : Stage.DONE;
            return new Moment(stage, furnace.temperature(), ColdCharge.freezingK(bath), Steelmaking.steel(bath), Steelmaking.slag(bath), hot && inside.seconds() > 0);
        }

        /** 碳降到这里就不再降了（{@link Steelmaking#openHearthSecond}）。 */
        private static final double FLOOR = 0.021;

        @Override
        public boolean over() {
            Mixture bath = inside.bath();
            return Steelmaking.ironMol(bath) <= 0 || furnace.fuelCount() == 0 && cold(furnace, Steelmaking.OPEN_HEARTH_MIN_K)
                    || OpenHearthBath.hot(furnace.temperature()) && IronProperties.carbonPercent(bath) <= FLOOR && inside.seconds() > 0;
        }
    }

    // ---- 电弧炉

    /**
     * 照设定温度送电，先把料化开，化平了接着精炼。ratio 是电网此刻给得出几成，electrode 是电极还烧得几秒（几根就有几个弧），
     * beside 是旁边一直给过来的余热，blown 是氧枪一秒一秒照样吹进来的气。
     */
    public static final class Arc implements Bath {
        /** 铁、铬烧掉这么多还在吹，就不往下看了：再看也只是越烧越少。 */
        private static final double WASTED = .07;
        private final FurnaceModel furnace;
        private final FurnaceParams params;
        private final double setK, ratio;
        private final List<ArcBath.Warm> beside;
        private final Mixture blown;
        private double electrode, moved = Double.MAX_VALUE, best;

        public Arc(FurnaceModel furnace, FurnaceParams params, double setK, double ratio, double electrode, List<ArcBath.Warm> beside, Mixture blown) {
            this.furnace = furnace;
            this.params = params;
            this.setK = setK;
            this.ratio = ratio;
            this.electrode = electrode;
            this.beside = beside;
            this.blown = blown;
        }

        public FurnaceModel furnace() {
            return furnace;
        }

        public FurnaceParams params() {
            return params;
        }

        public double electrode() {
            return electrode;
        }

        public List<ArcBath.Warm> beside() {
            return beside;
        }

        public Mixture blown() {
            return blown;
        }

        public double setK() {
            return setK;
        }

        public double ratio() {
            return ratio;
        }

        /** 插着另外这么多电极的同一炉。 */
        public Arc withElectrode(double seconds) {
            return new Arc(furnace, params, setK, ratio, seconds, beside, blown);
        }

        @Override
        public Arc copy() {
            return new Arc(furnace.copy(), params, setK, ratio, electrode, beside, blown);
        }

        @Override
        public void second() {
            double was = furnace.temperature();
            Mixture before = furnace.contents();
            for (ArcBath.Warm warm : beside) furnace.heat(warm.taken(was));
            FurnaceParams here = params.toBuilder().reactions(ArcBath.params(furnace).reactions()).build();
            double watts = ArcBath.wantedWatts(furnace, here, ArcBath.ratedWatts(electrode), setK) * ratio;
            furnace.heat(watts);
            electrode = Math.max(0, electrode - watts / ElectricHeat.ARC_WATTS);
            furnace.step(here, false);
            ArcBath.refine(furnace, blown);
            moved = Math.abs(furnace.temperature() - was);
            Mixture after = furnace.contents();
            for (var entry : before.asMap().entrySet()) moved += Math.abs(entry.getValue() - after.amountOf(entry.getKey()));
            best = Math.max(best, IronProperties.metalPart(after).totalMass());
        }

        @Override
        public Moment now() {
            Mixture all = furnace.contents(), metal = ArcBath.metal(all, furnace.temperature());
            if (all.isEmpty()) return new Moment(Stage.EMPTY, furnace.temperature(), 0, all, all, false);
            double freezing = ColdCharge.freezingK(metal);
            return new Moment(stage(all, metal, freezing), furnace.temperature(), freezing, metal.atTemperature(Heat.AMBIENT_K), all.minus(metal).atTemperature(Heat.AMBIENT_K), true);
        }

        private Stage stage(Mixture all, Mixture metal, double freezing) {
            if (furnace.temperature() < freezing || metal.isEmpty()) return Stage.SOLID;
            if (!ArcBath.steel(furnace)) {
                return moved > 0.02 && all.amountOf(com.trtr.chem.TRTRSubstances.CARBON) > 1e-6 && all.totalMoles() > metal.totalMoles() + 1e-3 ? Stage.CARBON : Stage.DONE;
            }
            // What the oxygen is at, whether it comes down the lance or out of a black slag.
            Refining.Reading now = Refining.read(all, furnace.temperature());
            boolean lanced = blown.amountOf(com.trtr.chem.TRTRSubstances.OXYGEN) > 1e-6;
            if (!lanced && now.ironOxide() < BLACK) return Stage.DONE;
            if (now.silicon() > .05) return Stage.SILICON;
            double diluted = lanced ? blown.amountOf(com.trtr.chem.TRTRSubstances.OXYGEN) * 2 / (blown.totalMoles() + blown.amountOf(com.trtr.chem.TRTRSubstances.OXYGEN)) : 1;
            if (now.carbon() > 1.1 * Refining.carbonFloor(now.chromium(), furnace.temperature(), diluted) && (lanced || now.carbon() > .1)) return Stage.CARBON;
            return lanced ? Stage.OVERBLOWN : Stage.DONE;
        }

        /** 渣里的氧化铁比这多，就还在往钢水里送氧，重量 %（{@link Refining.SlagColour#BLACK}）。 */
        private static final double BLACK = 8;

        /** 一度一度都稳住了，里头也不再变；还在吹的，吹到白白烧掉一截就不看了。 */
        @Override
        public boolean over() {
            return furnace.contents().isEmpty() || moved < 0.001 || !blown.isEmpty() && ArcBath.steel(furnace) && IronProperties.metalPart(furnace.contents()).totalMass() < (1 - WASTED) * best;
        }
    }

    private SteelTrial() {}
}
