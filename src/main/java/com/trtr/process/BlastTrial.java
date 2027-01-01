package com.trtr.process;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import com.trtr.chem.Mixture;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastFurnaceRules.Result;
import com.trtr.process.BlastFurnaceRules.State;

/**
 * 高炉的试算：把炉膛抄一份（{@link BlastHearth}），没点着的先点着，风一直吹着，一秒一秒推到料走完；铁水、渣满了当有人放掉。
 * 装进去的层改不动，要紧的是最上面那一批还差几块焦、几块石灰石，和开炉前底焦够不够把炉缸烧透。
 */
public final class BlastTrial {
    /** 再多也没有用：一批料里加到这么多块还不够，问题就不在它身上（风没来、矿里没铁）。 */
    private static final int HOPELESS = 1 << 12;
    /** 往前看这么远，秒。 */
    private static final int HORIZON = 7200;

    /**
     * 各项时间都是多少秒以后，看得到的这段时间里不会发生的是 −1。
     *
     * @param states   从下往上，和料柱一一对着：走到炉缸会怎样。烘炉时烧掉的那几层是 IDLE
     * @param bed      只有焦、还没下矿时：底焦还差几块才烧得透炉缸
     * @param coke     最上面那一批还差几块焦，flux 是还差几块熔剂；tooBasic 是熔剂多了，渣熔不开，要添矿
     * @param warm     烘透；已经在出铁是 0，烘不透是 −1
     * @param ironFull 铁水淹到风口，slagFull 是渣，freezes 是炉缸冻住
     * @param silicon  下一批出的铁含硅，%；没有矿是 NaN
     * @param hearthK  最上面那一批走到炉缸有多热，没有矿是 0
     * @param ironMol  现有的料一共还出多少铁
     */
    public record Plan(List<State> states, int bed, int coke, int flux, boolean tooBasic, int warm, int ironFull, int slagFull, int freezes, double silicon, double hearthK,
            double ironMol) {
        public State top() {
            return states.isEmpty() ? State.IDLE : states.getLast();
        }
    }

    /** 这座炉子和它的风。ratio 是 0 时按满风算，界面另外说没有风。 */
    public record Setup(double ratio, double blastK, int height, double bodyJoulesPerK, double ambientK) {
        private BlastHearth.Second second(BlastHearth hearth) {
            return hearth.second(ratio > 0 ? ratio : 1, blastK, height, bodyJoulesPerK, ambientK);
        }

        private Result solve(Burden batch) {
            return BlastFurnaceRules.solve(batch, blastK, height, ratio > 0 ? ratio : 1);
        }
    }

    /** cokePiece、fluxPiece 是一块焦、一块熔剂的成分：添的就是玩家手边那一种。 */
    public static Plan plan(BlastHearth now, Setup setup, Mixture cokePiece, Mixture fluxPiece) {
        int layers = now.column().size();
        boolean ore = now.column().stream().anyMatch(BlastTrial::ore);
        BlastHearth hearth = now.copy();
        if (hearth.frozen() || layers == 0) return new Plan(now.column().stream().map(layer -> State.IDLE).toList(), 0, 0, 0, false, now.blown() ? 0 : -1, -1, -1, -1, Double.NaN, 0, 0);
        hearth.ignite();
        int second = warm(hearth, setup), warm = hearth.blown() ? second : -1;
        int bed = ore || hearth.blown() ? 0 : fewest(extra -> {
            BlastHearth more = now.copy();
            for (int i = 0; i < extra; i++) more.charge(cokePiece, 1, Double.MAX_VALUE);
            more.ignite();
            warm(more, setup);
            return more.blown();
        });
        // What the warming left of the burden: the lowest layers are burnt, and the ore of theirs has thinned the coke above.
        List<Burden> left = hearth.column();
        List<State> states = new ArrayList<>();
        for (int i = left.size(); i < layers; i++) states.add(State.IDLE);
        double silicon = Double.NaN, top = 0;
        for (Burden batch : left.subList(Math.max(0, left.size() - layers), left.size())) {
            Result result = setup.solve(batch);
            states.add(ore(batch) ? result.state() : State.IDLE);
            if (!ore(batch) || result.fraction() <= 0) continue;
            if (Double.isNaN(silicon)) silicon = result.siliconPercent();
            top = result.hearthK();
        }
        int ironFull = -1, slagFull = -1, freezes = -1;
        double made = 0, had = hearth.ironMol();
        while (hearth.lit() && !hearth.column().isEmpty() && second < HORIZON) {
            BlastHearth.Second step = setup.second(hearth);
            second++;
            if (step.froze()) freezes = second;
            made += hearth.ironMol() - had;
            if (hearth.ironMol() > BlastHearth.IRON_MOL) {
                if (ironFull < 0) ironFull = second;
                hearth.setIron(Mixture.empty(hearth.hearthK()));
            }
            if (hearth.slag().totalMoles() >= BlastHearth.SLAG_MOL) {
                if (slagFull < 0) slagFull = second;
                hearth.setSlag(Mixture.empty(hearth.hearthK()));
            }
            had = hearth.ironMol();
        }
        int coke = 0, flux = 0;
        boolean tooBasic = false;
        if (!left.isEmpty() && ore(left.getLast())) {
            Burden batch = left.getLast();
            tooBasic = BlastFurnaceRules.basicity(batch) > BlastFurnaceRules.MAX_BASICITY + 1e-9;
            // The ash of the coke wants flux and the flux wants heat: a round of each settles it.
            for (int round = 0; round < 3; round++) {
                int lime = flux;
                coke = fewest(n -> burns(with(batch, cokePiece, n, fluxPiece, lime), setup));
                int fuel = coke;
                flux = tooBasic ? 0 : fewest(n -> BlastFurnaceRules.basicity(with(batch, cokePiece, fuel, fluxPiece, n)) >= BlastFurnaceRules.MIN_BASICITY - 1e-9);
                if (flux == lime) break;
            }
        }
        return new Plan(List.copyOf(states), bed, coke, flux, tooBasic, now.blown() ? 0 : warm, ironFull, slagFull, freezes, silicon, top, made);
    }

    /** 烘炉：推到炉缸热透，或者焦烧光。返回用了几秒。 */
    private static int warm(BlastHearth hearth, Setup setup) {
        int second = 0;
        for (; !hearth.blown() && hearth.column().stream().anyMatch(layer -> layer.coke().totalMoles() > 1e-6) && second < HORIZON; second++) setup.second(hearth);
        return second;
    }

    private static boolean ore(Burden batch) {
        return BlastFurnaceRules.ironMol(batch.ore()) > 1e-9;
    }

    /** 这一批够热：炉缸不偏冷。熔剂眼下多了是另一回事，只按化得开的那么多算，不然一块焦配一批石灰石冻住了，也会当成不缺焦。 */
    private static boolean burns(Burden batch, Setup setup) {
        double basicity = BlastFurnaceRules.basicity(batch);
        Burden runs = basicity <= BlastFurnaceRules.MAX_BASICITY ? batch
                : new Burden(batch.ore(), batch.coke(), batch.flux().scaled(0.999 * BlastFurnaceRules.MAX_BASICITY / basicity));
        return setup.solve(runs).state() == State.RUNNING;
    }

    private static Burden with(Burden batch, Mixture coke, int cokes, Mixture flux, int fluxes) {
        return new Burden(batch.ore(), batch.coke().plusAll(coke.scaled(cokes)), batch.flux().plusAll(flux.scaled(fluxes)));
    }

    /** 最少几块；一块不用就是 0，加多少都没用也是 0。 */
    private static int fewest(IntPredicate enough) {
        if (enough.test(0)) return 0;
        int many = 1;
        while (!enough.test(many)) if ((many *= 2) > HOPELESS) return 0;
        return many == 1 ? 1 : FurnaceTrial.least(many, enough);
    }

    private BlastTrial() {}
}
