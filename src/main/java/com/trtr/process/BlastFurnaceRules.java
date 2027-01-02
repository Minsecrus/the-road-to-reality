package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 鼓风炉的规则（docs/014 鼓风炉）。纯数值：炉料与风进，铁水、渣、炉顶煤气出。
 *
 * <pre>
 * 1 炉身    炉料自上而下经过各层，层温从炉顶 500 K 线性升到炉腹 1700 K；CO 在够热的层里逐级夺氧
 *           （≥700 K 赤铁矿→磁铁矿，≥850 K →浮氏体，≥1000 K →铁），每层最多夺走 0.2 O/Fe。
 *           走到炉腹还没还原完的 FeO 由碳直接还原（吸热 155 kJ/mol）。
 * 2 风口    2C + O2 → 2CO。每 mol 碳能留在炉缸里的有效热 = 燃烧热 + 焦炭显热 + 热风显热
 *           − 把燃烧产物加热到生铁熔点 1420 K 所需的热。冷风 27 kJ，700 K 热风 56 kJ。
 * 3 炉缸    热平衡：有效热 = 熔铁 + 直接还原 + 熔渣 + 还原硅 + 炉壁散热。焦炭富余，硅多还原（灰口）；
 *           硅降到 0.5% 仍不够热，炉缸变冷。
 * 4 渣      碱度 (CaO + MgO)/SiO2 应在 1.0～1.3：偏低渣黏、带走铁、留不住硫；偏高渣熔不开，炉缸冻结。
 * </pre>
 *
 * 一锭当量 = 10 mol 铁。内膛 3×3，高 7～11。
 */
public final class BlastFurnaceRules {
    public static final int MIN_HEIGHT = 7;
    public static final int MAX_HEIGHT = 11;
    /** 木炭脆：料柱再高，底下的炭就压成粉，风透不过去。烧木炭的高炉因此都不高，换了焦炭才越造越高。 */
    public static final int CHARCOAL_MAX_HEIGHT = 9;
    /** 无烟煤密实、着火难，冷风烧不起来；热风送到这个温度才能顶焦炭用。 */
    public static final double ANTHRACITE_BLAST_K = 550;
    public static final int BORE = 3;
    public static final double INGOT_FE_MOL = 10;
    public static final int DAY_SECONDS = 1200;

    // —— 炉身 ——
    public static final double TOP_K = 500;
    public static final double BOSH_K = 1700;
    public static final double LAYER_OXYGEN_PER_FE = 0.2;
    public static final double HEMATITE_STEP_K = 700;
    public static final double MAGNETITE_STEP_K = 850;
    public static final double WUSTITE_STEP_K = 1000;

    // —— 风口与炉缸（kJ/mol）——
    public static final double PIG_MELT_K = com.trtr.chem.AlloySteel.liquidusK(4.3);
    public static final double CO_HEAT = 110.5;
    public static final double COKE_SENSIBLE = 24.0;
    public static final double AIR_CP = 0.030;
    public static final double GAS_CP = 0.033;
    public static final double AIR_PER_O2 = 4.76;
    public static final double Q_IRON = 35;
    public static final double Q_DIRECT = 155;
    public static final double Q_SLAG = 30;
    public static final double Q_SILICON = 690;
    /** 炉壁散热，kW。 */
    public static final double WALL_LOSS_KW = 4;
    /** 冷风时到达风口的 O2，mol/秒（活塞鼓风机满速）。 */
    public static final double BLAST_O2_MOL = 0.975;
    /** 热风炉和管路的阻力：风温每升到 700 K，风量少 15%。 */
    public static final double HOT_BLAST_FLOW_LOSS = 0.15;
    public static final double COLD_BLAST_K = Heat.AMBIENT_K;
    public static final double HOT_BLAST_K = 700;
    public static final double COLD_BLAST_WATTS = 2000;
    public static final double HOT_BLAST_WATTS = 3000;

    // —— 生铁与渣 ——
    public static final double MIN_SILICON = 0.5;
    public static final double MAX_SILICON = 3.0;
    public static final double GREY_SILICON = 1.0;
    public static final double MIN_BASICITY = 1.0;
    public static final double MAX_BASICITY = 1.3;
    public static final double COLD_IRON_LOSS = 0.08;
    public static final double HOT_IRON_LOSS = 0.05;
    /** 碱度每低于 1.0 一个单位，渣多带走的铁。 */
    public static final double VISCOUS_SLAG_LOSS = 0.3;
    public static final double MANGANESE_RECOVERY = 0.7;
    public static final double MANGANESE_RECOVERY_ACID = 0.4;
    /** 钒随铁水走的份额；其余留在渣里。 */
    public static final double VANADIUM_RECOVERY = 0.85;
    /** 出铁周期，秒；炉缸最多存两个周期的铁，再多铁面升到风口。 */
    public static final int TAP_SECONDS = 300;
    /** 炉缸每热 1 K 经炉壁散多少瓦。 */
    public static final double HEARTH_LOSS_W_PER_K = WALL_LOSS_KW * 1000 / (1730 - Heat.AMBIENT_K);
    /** 要先热透才存得住铁水的是炉底和最下面一圈砖，往上都凉。 */
    public static final int HEARTH_COURSES = 2;
    /** 低于生铁的凝固点这么多，炉缸里的铁和渣就结成一块，冻住了。 */
    public static final double FREEZE_K = PIG_MELT_K - 30;
    /** 每 mol 在风口烧掉的碳，生成的煤气升高 1 K 要多少焦。 */
    private static final double TUYERE_GAS_J_PER_K = (1 + 0.5 * (AIR_PER_O2 - 1)) * GAS_CP * 1000;

    /** 炉缸走一秒。capacity 是它的热容，J/K；watts 是添进来的热；另有热容流 flow（W/K）的东西带着 flowK 流过，出去时和炉缸一样热。 */
    public static double hearthStep(double hearthK, double capacity, double watts, double flow, double flowK, double lossWattsPerK, double ambientK) {
        return (capacity * hearthK + watts + flow * flowK + lossWattsPerK * ambientK) / (capacity + flow + lossWattsPerK);
    }

    /** 每 mol 碳在风口前烧成一氧化碳给炉缸的热，J；焦炭下来时已经烘热，热风另外带热进来。 */
    public static double tuyereJoules(double blastK) {
        return 1000 * (CO_HEAT + COKE_SENSIBLE + 0.5 * AIR_PER_O2 * AIR_CP * (blastK - Heat.AMBIENT_K));
    }

    public static double tuyereGasJoulesPerK() {
        return TUYERE_GAS_J_PER_K;
    }

    // —— 热风炉 ——
    /** 一格格子砖约二十公斤，J/K。 */
    public static final double STOVE_J_PER_K = 20_000;
    /** 外壳砌着保温砖，每热 1 K 散几瓦。 */
    private static final double STOVE_LOSS_W_PER_K = 3;
    /** 没人烧、没人吹的时候，一秒后比周围热的那一截还剩几成。 */
    public static final double STOVE_KEPT = 1 - STOVE_LOSS_W_PER_K / STOVE_J_PER_K;
    /** 硅砖、黏土砖的格子烧到一千二百 K 就把煤气关小，再热要塌。 */
    public static final double STOVE_MAX_K = 1200;
    /** 烧掉 1 mol 一氧化碳，穿过格子砖的烟气升高 1 K 要的热，J：它自己，配的空气，跟着它来的氮和二氧化碳，一共五 mol 多。 */
    private static final double STOVE_SMOKE_J_PER_K = 175;
    /** 烧热一座热风炉每秒要的 CO，mol。 */
    public static final double STOVE_CO_MOL = 0.4;

    public enum State {
        /** 正常出铁。 */
        RUNNING,
        /** 焦炭不够，炉缸偏冷；持续下去会冻结。 */
        COLD,
        /** 碱度过高，渣熔不开，炉缸冻结。 */
        FROZEN,
        /** 没有风，或没有料。 */
        IDLE
    }

    /** 一批炉料：矿、焦、熔剂，各自是这一批的总量（mol）。 */
    public record Burden(Mixture ore, Mixture coke, Mixture flux) {
        public Mixture all() {
            return ore.plusAll(coke).plusAll(flux);
        }

        public boolean isEmpty() {
            return ore.isEmpty() && coke.isEmpty() && flux.isEmpty();
        }

        public Burden scaled(double factor) {
            return new Burden(ore.scaled(factor), coke.scaled(factor), flux.scaled(factor));
        }

        public Burden plus(Burden other) {
            return new Burden(ore.plusAll(other.ore), coke.plusAll(other.coke), flux.plusAll(other.flux));
        }

        public static Burden empty() {
            Mixture none = Mixture.empty(Heat.AMBIENT_K);
            return new Burden(none, none, none);
        }
    }

    /**
     * 一秒的结果。fraction 是这一秒吃掉的那批料的比例；hotMetal、slag、topGas 是这一秒的产物（mol）。
     * cokeRate 是焦比（焦炭质量 ÷ 生铁质量），ingotsPerDay 是按这个速度一个游戏日的产量。
     */
    public record Result(State state, double fraction, Mixture hotMetal, Mixture slag, Mixture topGas,
            double siliconPercent, double carbonPercent, double basicity, double recovery, double hearthK,
            double cokeRate, double ingotsPerDay, double directReduction, double heatKW) {
        static Result idle(State state, double basicity) {
            Mixture none = Mixture.empty(Heat.AMBIENT_K);
            return new Result(state, 0, none, none, none, 0, 0, basicity, 0, Heat.AMBIENT_K, 0, 0, 0, 0);
        }
    }

    // ---- reading the burden

    private static double amount(Mixture mixture, String id) {
        Substance substance = TRTRSubstances.byId(id);
        return substance == null ? 0 : mixture.amountOf(substance);
    }

    /** 炉料里的铁原子，mol。 */
    public static double ironMol(Mixture m) {
        return 2 * m.amountOf(TRTRSubstances.HEMATITE) + 3 * m.amountOf(TRTRSubstances.MAGNETITE)
                + amount(m, "wustite") + amount(m, "siderite") + amount(m, "goethite") + 2 * amount(m, "fayalite")
                + amount(m, "coulsonite") + m.amountOf(TRTRSubstances.IRON);
    }

    /** 与铁结合、要被夺走的氧，mol O。 */
    public static double ironOxygenMol(Mixture m) {
        return 3 * m.amountOf(TRTRSubstances.HEMATITE) + 4 * m.amountOf(TRTRSubstances.MAGNETITE)
                + amount(m, "wustite") + amount(m, "siderite") + 1.5 * amount(m, "goethite") + 2 * amount(m, "fayalite")
                + amount(m, "coulsonite");
    }

    public static double silicaMol(Mixture m) {
        return m.amountOf(TRTRSubstances.SILICA) + amount(m, "fayalite") + m.amountOf(TRTRSubstances.CALCIUM_SILICATE)
                + 2 * (m.amountOf(TRTRSubstances.KAOLINITE) + m.amountOf(TRTRSubstances.METAKAOLIN)
                        + m.amountOf(TRTRSubstances.MULLITE));
    }

    /** 碱性氧化物 CaO + MgO，mol（石灰石、白云石、生石灰、熟石灰都算）。 */
    public static double baseMol(Mixture m) {
        return m.amountOf(TRTRSubstances.CALCIUM_OXIDE) + m.amountOf(TRTRSubstances.CALCIUM_CARBONATE)
                + m.amountOf(TRTRSubstances.CALCIUM_HYDROXIDE) + m.amountOf(TRTRSubstances.CALCIUM_SILICATE)
                + 2 * amount(m, "dolomite") + amount(m, "magnesium_oxide") + 3 * amount(m, "tricalcium_phosphate");
    }

    public static double magnesiaMol(Mixture m) {
        return amount(m, "dolomite") + amount(m, "magnesium_oxide");
    }

    /** 磷原子，mol。 */
    public static double phosphorusMol(Mixture m) {
        return 4 * amount(m, "phosphorus") + 2 * amount(m, "tricalcium_phosphate") + 2 * amount(m, "phosphorus_pentoxide");
    }

    public static double manganeseMol(Mixture m) {
        return amount(m, "pyrolusite") + amount(m, "manganous_oxide") + amount(m, "manganese");
    }

    /** 钒原子，mol。 */
    public static double vanadiumMol(Mixture m) {
        return 2 * amount(m, "coulsonite") + amount(m, "vanadium");
    }

    public static double sulfurMol(Mixture m) {
        return 2 * amount(m, "pyrite") + m.amountOf(TRTRSubstances.TROILITE) + amount(m, "sulfur")
                + 2 * amount(m, "chalcopyrite");
    }

    /** 熔剂和矿石分解放出的 CO2，mol。 */
    public static double carbonateMol(Mixture m) {
        return m.amountOf(TRTRSubstances.CALCIUM_CARBONATE) + 2 * amount(m, "dolomite") + amount(m, "siderite");
    }

    public static double basicity(Burden burden) {
        Mixture all = burden.all();
        double silica = silicaMol(all);
        return silica <= 1e-9 ? Double.POSITIVE_INFINITY : baseMol(all) / silica;
    }

    // ---- shaft

    /** 第 layer 层（自上而下，1 起）的温度。 */
    public static double layerK(int layer, int height) {
        return TOP_K + (BOSH_K - TOP_K) * (layer - 0.5) / height;
    }

    /**
     * 逐层间接还原：返回炉料走到炉腹（最下一层）时每 mol 铁还带着的氧。
     * 最上一层只预热，最下一层是炉腹，中间各层按层温逐级还原。
     */
    public static double oxygenAtBosh(double oxygenPerIron, int height) {
        double oxygen = oxygenPerIron;
        for (int layer = 2; layer < height; layer++) {
            double temperature = layerK(layer, height);
            double left = LAYER_OXYGEN_PER_FE;
            if (temperature >= HEMATITE_STEP_K && oxygen > 4.0 / 3.0) {
                double step = Math.min(left, oxygen - 4.0 / 3.0);
                oxygen -= step;
                left -= step;
            }
            if (temperature >= MAGNETITE_STEP_K && oxygen > 1.0) {
                double step = Math.min(left, oxygen - 1.0);
                oxygen -= step;
                left -= step;
            }
            if (temperature >= WUSTITE_STEP_K && oxygen > 0) {
                oxygen -= Math.min(left, oxygen);
            }
        }
        return Math.max(0, oxygen);
    }

    // ---- tuyeres

    /** 风口每烧 1 mol 碳留在炉缸里的有效热，kJ。 */
    public static double usefulHeat(double blastK) {
        double blast = 0.5 * AIR_PER_O2 * AIR_CP * (blastK - Heat.AMBIENT_K);
        double products = (1 + 0.5 * (AIR_PER_O2 - 1)) * GAS_CP * (PIG_MELT_K - Heat.AMBIENT_K);
        return CO_HEAT + COKE_SENSIBLE + blast - products;
    }

    /** 到达风口的 O2，mol/秒。ratio 是鼓风机的转速比。 */
    public static double blastOxygen(double blastK, double ratio) {
        double hot = Math.max(0, Math.min(1, (blastK - COLD_BLAST_K) / (HOT_BLAST_K - COLD_BLAST_K)));
        return BLAST_O2_MOL * (1 - HOT_BLAST_FLOW_LOSS * hot) * Math.max(0, Math.min(1, ratio));
    }

    public static double blowerWatts(boolean throughStoves) {
        return throughStoves ? HOT_BLAST_WATTS : COLD_BLAST_WATTS;
    }

    /** 渣带走的铁的比例。 */
    public static double ironLoss(double blastK, double basicity) {
        double hot = Math.max(0, Math.min(1, (blastK - COLD_BLAST_K) / (HOT_BLAST_K - COLD_BLAST_K)));
        double loss = COLD_IRON_LOSS - (COLD_IRON_LOSS - HOT_IRON_LOSS) * hot;
        if (basicity < MIN_BASICITY) {
            loss += VISCOUS_SLAG_LOSS * (MIN_BASICITY - basicity);
        }
        return Math.min(0.6, loss);
    }

    /** 炉料里的硫进铁的比例：碱度 1.0 时 1.5%，1.3 时 0.5%；低于 1.0 每 0.1 多 2%。 */
    public static double sulfurToIron(double basicity) {
        if (basicity >= MIN_BASICITY) {
            return Math.max(0.005, 0.015 - (basicity - MIN_BASICITY) / 30.0);
        }
        return Math.min(1, 0.015 + 0.2 * (MIN_BASICITY - basicity));
    }

    public static double carbonPercent(double siliconPercent) {
        return Math.max(3.5, Math.min(4.5, 4.0 + 0.25 * (siliconPercent - 1.0)));
    }

    /** 炉缸温度：硅 1% 时 1730 K，每多 1% 高 160 K。 */
    public static double hearthK(double siliconPercent) {
        return 1730 + 160 * (siliconPercent - 1.0);
    }

    private record Balance(double tuyereCarbon, double surplus, double carbonPerIron, double siliconPerIron) {}

    /**
     * 一秒。burden 是炉底那一批料（只看比例，不看总量）；blastK 是风温；ratio 是鼓风机转速比（0～1）。
     */
    public static Result solve(Burden burden, double blastK, int height, double ratio) {
        Mixture all = burden.all();
        double ironIn = ironMol(all) + burden.coke().amountOf(TRTRSubstances.TROILITE); // the ash of coke holds iron sulfide
        double cokeCarbon = burden.coke().amountOf(TRTRSubstances.CARBON) + burden.ore().amountOf(TRTRSubstances.CARBON);
        double basicity = basicity(burden);
        double oxygenRate = blastOxygen(blastK, ratio);
        if (ironIn <= 1e-9 || cokeCarbon <= 1e-9 || oxygenRate <= 1e-9) {
            return Result.idle(State.IDLE, basicity);
        }
        if (basicity > MAX_BASICITY + 1e-9) {
            return Result.idle(State.FROZEN, basicity);
        }
        double tuyereRate = 2 * oxygenRate;
        double carbon = cokeCarbon / ironIn;
        double silica = silicaMol(all) / ironIn;
        double loss = ironLoss(blastK, basicity);
        double recovery = 1 - loss;
        double bosh = oxygenAtBosh(ironOxygenMol(all) / ironIn, height);
        double direct = Math.max(0, bosh - loss);
        boolean basicEnough = basicity >= MIN_BASICITY;
        double manganese = manganeseMol(all) / ironIn * (basicEnough ? MANGANESE_RECOVERY : MANGANESE_RECOVERY_ACID);
        double vanadium = vanadiumMol(all) / ironIn * VANADIUM_RECOVERY;
        // Carbon spent on the minor oxides: MnO takes one per metal atom, V2O3 one and a half.
        double minorCarbon = manganese + 1.5 * vanadium;
        double useful = usefulHeat(blastK);

        double low = MIN_SILICON;
        double high = MAX_SILICON;
        Balance cold = balance(low, carbon, recovery, direct, minorCarbon, silica, useful, tuyereRate);
        State state = State.RUNNING;
        double silicon;
        if (cold.tuyereCarbon() <= 1e-9) {
            return Result.idle(State.COLD, basicity);
        }
        if (cold.surplus() < 0) {
            silicon = low;
            state = State.COLD;
        } else if (balance(high, carbon, recovery, direct, minorCarbon, silica, useful, tuyereRate).surplus() >= 0) {
            silicon = high;
        } else {
            for (int i = 0; i < 50; i++) {
                double middle = (low + high) / 2;
                if (balance(middle, carbon, recovery, direct, minorCarbon, silica, useful, tuyereRate).surplus() > 0) {
                    low = middle;
                } else {
                    high = middle;
                }
            }
            silicon = low;
        }
        Balance settled = balance(silicon, carbon, recovery, direct, minorCarbon, silica, useful, tuyereRate);
        // Silicon cannot exceed the silica that is there.
        double siliconPerIron = Math.min(settled.siliconPerIron(), silica / Math.max(1e-9, recovery));
        double ironInRate = tuyereRate / settled.tuyereCarbon();
        double ironOut = ironInRate * recovery;
        double fraction = ironInRate / ironIn;

        double sulfurIn = sulfurMol(all) / ironIn * ironInRate;
        double sulfurMetal = sulfurIn * sulfurToIron(basicity);
        double phosphorus = phosphorusMol(all) / ironIn * ironInRate;
        double manganeseOut = manganese * ironInRate;
        double vanadiumOut = vanadium * ironInRate;
        double spinel = (vanadiumMol(all) / ironIn * ironInRate - vanadiumOut) / 2;
        double carbonOut = settled.carbonPerIron() * ironOut;
        double siliconOut = siliconPerIron * ironOut;
        double metalK = hearthK(silicon);
        Mixture hotMetal = Mixture.of(metalK, TRTRSubstances.IRON, Math.max(0, ironOut - sulfurMetal))
                .plus(TRTRSubstances.CARBON, carbonOut)
                .plus(IronworksChemistry.SILICON, siliconOut)
                .plus(IronworksChemistry.MANGANESE, manganeseOut)
                .plus(IronworksChemistry.VANADIUM, vanadiumOut)
                .plus(IronworksChemistry.PHOSPHORUS, phosphorus / 4)
                .plus(TRTRSubstances.TROILITE, sulfurMetal);

        double silicaSlag = Math.max(0, silica * ironInRate - siliconOut);
        double magnesia = magnesiaMol(all) / ironIn * ironInRate;
        double lime = Math.max(0, baseMol(all) / ironIn * ironInRate - magnesia);
        double sulfide = Math.min(lime, sulfurIn - sulfurMetal);
        lime -= sulfide;
        double silicate = Math.min(lime, silicaSlag);
        Mixture slag = Mixture.of(metalK, TRTRSubstances.CALCIUM_SILICATE, silicate)
                .plus(TRTRSubstances.CALCIUM_OXIDE, lime - silicate)
                .plus(TRTRSubstances.SILICA, silicaSlag - silicate)
                .plus(IronworksChemistry.MAGNESIUM_OXIDE, magnesia)
                .plus(IronworksChemistry.WUSTITE, Math.max(0, ironInRate * loss - spinel))
                .plus(IronworksChemistry.COULSONITE, Math.max(0, spinel))
                .plus(IronworksChemistry.MANGANOUS_OXIDE, Math.max(0, manganeseMol(all) / ironIn * ironInRate - manganeseOut))
                .plus(IronworksChemistry.CALCIUM_SULFIDE, sulfide);

        double gasified = carbon * ironInRate - carbonOut;
        double indirect = Math.max(0, ironOxygenMol(all) / ironIn - bosh) * ironInRate;
        double dioxide = Math.min(gasified, indirect);
        Mixture topGas = Mixture.of(TOP_K, TRTRSubstances.CARBON_MONOXIDE, Math.max(0, gasified - dioxide))
                .plus(TRTRSubstances.CARBON_DIOXIDE, dioxide + carbonateMol(all) / ironIn * ironInRate)
                .plus(IronworksChemistry.NITROGEN, (AIR_PER_O2 - 1) * oxygenRate);

        double cokeMass = burden.coke().totalMass() / ironIn * ironInRate;
        double pigMass = hotMetal.totalMass();
        return new Result(state, fraction, hotMetal, slag, topGas, silicon, carbonPercent(silicon), basicity, recovery,
                state == State.COLD ? PIG_MELT_K + 100 : metalK, pigMass <= 0 ? 0 : cokeMass / pigMass,
                ironOut * DAY_SECONDS / INGOT_FE_MOL, direct, settled.surplus() * ironInRate);
    }

    /** 给定含硅量下炉缸的热平衡；量都按每 mol 入炉铁计。 */
    private static Balance balance(double siliconPercent, double carbon, double recovery, double direct,
            double minorCarbon, double silica, double useful, double tuyereRate) {
        double carbonPercent = carbonPercent(siliconPercent);
        double iron = (100 - carbonPercent - siliconPercent) / 55.845;
        double carbonPerIron = carbonPercent / 12.011 / iron;
        double siliconPerIron = siliconPercent / 28.086 / iron;
        double fixed = recovery * (carbonPerIron + 2 * siliconPerIron) + direct + minorCarbon;
        double tuyere = carbon - fixed;
        double demand = recovery * Q_IRON + Q_DIRECT * direct + Q_SLAG * silica
                + Q_SILICON * recovery * siliconPerIron + WALL_LOSS_KW * tuyere / tuyereRate;
        return new Balance(tuyere, tuyere * useful - demand, carbonPerIron, siliconPerIron);
    }

    /** 标准矿：赤铁矿块，Fe2O3 9、SiO2 6、P4 0.0125（015）。 */
    public static Mixture standardOre() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HEMATITE, 9).plus(TRTRSubstances.SILICA, 6)
                .plus(IronworksChemistry.PHOSPHORUS, 0.0125);
    }

    /**
     * 按焦比（焦炭质量 ÷ 生铁质量，生铁按含碳 4%、硅 1% 估）和目标碱度配一批料：一块矿，配上焦炭和石灰石。
     */
    public static Burden burden(Mixture ore, Mixture cokePiece, double cokeRate, double blastK, double basicity) {
        double iron = ironMol(ore) * (1 - ironLoss(blastK, basicity));
        double pigMass = iron * 55.845 / 0.95;
        Mixture coke = cokePiece.scaled(cokeRate * pigMass / cokePiece.totalMass());
        double limestone = Math.max(0, basicity * silicaMol(ore.plusAll(coke)) - baseMol(ore.plusAll(coke)));
        return new Burden(ore, coke, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_CARBONATE, limestone));
    }

    // ---- hot-blast stoves

    /** 烧气的那座：煤气放的热，一部分跟着烟走，砖越热走得越多，剩下的存进格子砖。monoxide 是这一秒分到多少 mol。 */
    public static double stoveHeated(double temperatureK, double monoxide, double ambientK) {
        double joules = Math.max(0, monoxide) * (Combustion.joules(Mixture.of(ambientK, TRTRSubstances.CARBON_MONOXIDE, 1)) - STOVE_SMOKE_J_PER_K * (temperatureK - ambientK));
        double next = temperatureK + (Math.max(0, joules) - STOVE_LOSS_W_PER_K * (temperatureK - ambientK)) / STOVE_J_PER_K;
        return temperatureK >= STOVE_MAX_K ? Math.min(temperatureK, next) : Math.min(STOVE_MAX_K, next);
    }

    /** 送风的那座：airMol 的风进来时和周围一样冷，出去时是 {@link #stoveBlastK}；风得多少热，砖就少多少。 */
    public static double stoveBlown(double temperatureK, double airMol, double ambientK) {
        double taken = Math.max(0, airMol) * AIR_CP * 1000 * Math.max(0, stoveBlastK(temperatureK) - ambientK);
        return temperatureK - (taken + STOVE_LOSS_W_PER_K * (temperatureK - ambientK)) / STOVE_J_PER_K;
    }

    /** 送到风口的风温：混风阀把它稳在 700 K；格子砖不够热时就是格子砖的温度。 */
    public static double stoveBlastK(double temperatureK) {
        return Math.max(Heat.AMBIENT_K, Math.min(HOT_BLAST_K, temperatureK));
    }

    /** 两座轮流：正在送风的那座凉到 700 K 以下而另一座更热时换炉。返回送风的那座的序号。 */
    public static int stoveOnBlast(double firstK, double secondK, int current) {
        double mine = current == 0 ? firstK : secondK;
        double other = current == 0 ? secondK : firstK;
        return mine < HOT_BLAST_K && other > mine ? 1 - current : current;
    }

    private BlastFurnaceRules() {}
}
