package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

import com.trtr.process.SteamRules.Boiler;

/**
 * 反应堆往后推一程：堆、控制棒、风机、锅炉各抄一份，照控制台和它们自己的每秒一步走。同一座堆推两遍，
 * 一遍照现在这样，一遍当作冷却这会儿就没了：还来得及做什么，看两条线差多远。
 */
public final class PileTrial {
    /** 往后看多久，秒。氙几分钟就走完一个来回，断了冷却的燃料要十几分钟才烧坏。 */
    public static final int HORIZON = 1200;
    /** 隔几秒记一点。 */
    public static final int STEP = 8;

    /** 一根控制棒：提起几成，底下连着几格棒孔，信号准它提到几成。 */
    public record Rod(double withdrawn, int reach, double goal) {}

    /** 一台风机。boiler 是它吹的锅炉，没有是 null，热就排进空气；fed 是有水泵、水管补水。 */
    public static final class Fan {
        private final double speed;
        private final boolean fed;
        private final Boiler boiler;
        private double taken;

        public Fan(double speed, double taken, Boiler boiler, boolean fed) {
            this.speed = speed;
            this.taken = taken;
            this.boiler = boiler;
            this.fed = fed;
        }

        public double speed() {
            return speed;
        }

        public double taken() {
            return taken;
        }

        public Boiler boiler() {
            return boiler;
        }

        public boolean fed() {
            return fed;
        }

        private double wattsPerK() {
            return PileRules.BLOWER_WATTS_PER_K * speed * taken;
        }

        private double coldK(double ambientK) {
            return boiler == null ? ambientK : boiler.waterK();
        }

        private void deliver(double joules) {
            taken = boiler == null || joules <= 0 ? 1 : PileRules.taken(taken, joules, boiler.heat(joules));
        }

        private Fan copy() {
            return new Fan(speed, taken, boiler == null ? null : boiler.copy(), fed);
        }
    }

    /** 一座正在管着的堆。target 是定好的功率，W；powered 是控制台有电。 */
    public record Pile(PileRules.Core core, PileRules.Lattice lattice, List<Rod> rods, List<Fan> fans, boolean source, boolean powered, double target, boolean tripped) {
        /** 插在堆里的控制棒一共几格。 */
        public double inserted() {
            double total = 0;
            for (Rod rod : rods) total += (1 - rod.withdrawn) * rod.reach;
            return total;
        }

        /** 全插下去是几格。 */
        public int reach() {
            int total = 0;
            for (Rod rod : rods) total += rod.reach;
            return total;
        }

        /** 提起几成，平均。 */
        public double withdrawn() {
            return reach() == 0 ? 0 : 1 - inserted() / reach();
        }

        /** 定成另一档的样子。 */
        public Pile set(double watts) {
            return new Pile(core, lattice, rods, fans, source, powered, watts, tripped);
        }

        /** 锅炉里最少的那口还剩多少水，mB；没有锅炉是无穷多。 */
        private double water() {
            return fans.stream().filter(fan -> fan.boiler != null).mapToDouble(fan -> fan.boiler.waterMb()).min().orElse(Double.POSITIVE_INFINITY);
        }
    }

    /** 某一刻。broken 是到那时烂掉几成包壳。 */
    public record Moment(double watts, double fuelK, double xenon, double withdrawn, boolean tripped, double broken) {}

    /**
     * 每隔 {@link #STEP} 秒一点。
     *
     * @param trips  第几秒自动停堆，why 是为什么；不停是 −1
     * @param breaks 第几秒包壳开始烂；不烂是 −1
     * @param dry    第几秒有一口锅炉烧干；不干是 −1
     */
    public record Plan(List<Moment> moments, int trips, String why, int breaks, int dry) {
        public Moment at(int index) {
            return moments.get(Math.clamp(index, 0, moments.size() - 1));
        }
    }

    /** 试算工况：照现状、失冷（风机停）、甩负荷（汽轮机跳闸不再取汽）。 */
    private enum Mode { NORMAL, LOSS_OF_COOLING, LOSS_OF_LOAD }

    /** 正在往后推的那一份。 */
    private static final class Run {
        private final Mode mode;
        private final double ambientK;
        private final double[] drawn, returned, water;
        private Pile pile;
        private String why = "";

        Run(Pile now, double ambientK, Mode mode) {
            this.mode = mode;
            this.ambientK = ambientK;
            pile = new Pile(now.core.copy(), now.lattice, now.rods, now.fans.stream().map(Fan::copy).toList(), now.source, now.powered, now.target, now.tripped);
            drawn = now.fans.stream().mapToDouble(fan -> fan.boiler == null ? 0 : fan.boiler.drawnJoules()).toArray();
            returned = now.fans.stream().mapToDouble(fan -> fan.boiler == null ? 0 : fan.boiler.returnedMb()).toArray();
            water = now.fans.stream().mapToDouble(fan -> fan.boiler == null ? 0 : fan.boiler.waterMb()).toArray();
        }

        void second() {
            boolean cooled = mode != Mode.LOSS_OF_COOLING;
            PileRules.Core core = pile.core;
            double change = PileControl.order(core, pile.target, !pile.tripped && pile.powered);
            pile = new Pile(core, pile.lattice, pile.rods.stream().map(rod -> new Rod(PileControl.moved(rod.withdrawn, change, rod.goal), rod.reach, rod.goal)).toList(), pile.fans, pile.source, pile.powered, pile.target, pile.tripped);
            double pull = 0, cold = 0;
            if (cooled) for (Fan fan : pile.fans) {
                pull += fan.wattsPerK();
                cold += fan.wattsPerK() * fan.coldK(ambientK);
            }
            double heat = PileRules.step(core, pile.lattice, pile.inserted(), pile.source, pull, pull <= 0 ? ambientK : cold / pull, ambientK);
            for (int i = 0; cooled && i < pile.fans.size(); i++) {
                Fan fan = pile.fans.get(i);
                fan.deliver(pull <= 0 ? 0 : Math.min(heat, fan.wattsPerK() * Math.max(0, core.fuelK - fan.coldK(ambientK))));
                if (fan.boiler == null) continue;
                fan.boiler.step(ambientK);
                if (mode != Mode.LOSS_OF_LOAD) fan.boiler.drawAgain(drawn[i], returned[i]);
                // 补给水来自水池，温度是环境温度 ambientK，而不是锅里已经烧开的水。
                if (fan.fed) fan.boiler.addWater(water[i] - fan.boiler.waterMb(), fan.boiler.feedHardness(), ambientK);
            }
            String reason = pile.powered && !pile.tripped ? PileControl.trips(core, pile.target) : "";
            if (reason.isEmpty()) return;
            why = reason;
            pile = new Pile(core, pile.lattice, pile.rods, pile.fans, pile.source, pile.powered, pile.target, true);
        }
    }

    public static Plan plan(Pile now, double ambientK, boolean cooled) {
        return run(now, ambientK, cooled ? Mode.NORMAL : Mode.LOSS_OF_COOLING);
    }

    /** 汽轮机甩负荷：风机照转，但锅炉不再往外送汽（也没有冷凝水回锅）。 */
    public static Plan planLoadLoss(Pile now, double ambientK) {
        return run(now, ambientK, Mode.LOSS_OF_LOAD);
    }

    private static Plan run(Pile now, double ambientK, Mode mode) {
        Run run = new Run(now, ambientK, mode);
        boolean cooled = mode != Mode.LOSS_OF_COOLING;
        int trips = -1, breaks = -1, dry = -1;
        double whole = 1;
        List<Moment> moments = new ArrayList<>(List.of(moment(run.pile, 0)));
        for (int second = 1; second <= HORIZON; second++) {
            run.second();
            if (trips < 0 && !run.why.isEmpty()) trips = second;
            double broken = PileRules.damage(run.pile.core.fuelK);
            if (broken > 0 && breaks < 0) breaks = second;
            whole *= 1 - broken;
            if (cooled && dry < 0 && run.pile.water() <= 1e-6) dry = second;
            if (second % STEP == 0) moments.add(moment(run.pile, 1 - whole));
        }
        return new Plan(moments, trips, run.why, breaks, dry);
    }

    private static Moment moment(Pile pile, double broken) {
        return new Moment(pile.core.watts, pile.core.fuelK, pile.core.xenon, pile.withdrawn(), pile.tripped, broken);
    }

    /** 照现在这样过 seconds 秒以后的那座堆。 */
    public static Pile after(Pile now, double ambientK, int seconds) {
        Run run = new Run(now, ambientK, Mode.NORMAL);
        for (int second = 0; second < seconds; second++) run.second();
        return run.pile;
    }

    private PileTrial() {}
}
