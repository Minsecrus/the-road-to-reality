package com.trtr.process;

import static com.trtr.chem.IronworksChemistry.CALCIUM_SULFIDE;
import static com.trtr.chem.IronworksChemistry.COULSONITE;
import static com.trtr.chem.IronworksChemistry.FAYALITE;
import static com.trtr.chem.IronworksChemistry.MAGNESIUM_OXIDE;
import static com.trtr.chem.IronworksChemistry.MANGANESE;
import static com.trtr.chem.IronworksChemistry.MANGANOUS_OXIDE;
import static com.trtr.chem.IronworksChemistry.PHOSPHORUS;
import static com.trtr.chem.IronworksChemistry.SILICON;
import static com.trtr.chem.IronworksChemistry.TRICALCIUM_PHOSPHATE;
import static com.trtr.chem.IronworksChemistry.VANADIUM;
import static com.trtr.chem.IronworksChemistry.WUSTITE;
import static com.trtr.chem.TRTRSubstances.CALCIUM_OXIDE;
import static com.trtr.chem.TRTRSubstances.CARBON;
import static com.trtr.chem.TRTRSubstances.CARBON_MONOXIDE;
import static com.trtr.chem.TRTRSubstances.HEMATITE;
import static com.trtr.chem.TRTRSubstances.IRON;
import static com.trtr.chem.TRTRSubstances.MAGNETITE;
import static com.trtr.chem.TRTRSubstances.OXYGEN;
import static com.trtr.chem.TRTRSubstances.SILICA;
import static com.trtr.chem.TRTRSubstances.TROILITE;

import java.util.Set;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.ElectricReactions;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionLog;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;

/**
 * 化平的钢水和浮在上面的渣，一秒一秒地分东西（docs/014 电弧炉精炼）。纯数值：成分进，成分出，一样元素也不多不少。
 *
 * <pre>
 * 谁先烧   铝、硅最先；碳和铬谁先看温度；锰跟着渣里的氧化铁走；铁烧成氧化铁进渣。铜、锡、镍、钼、钨不动
 * 磷       要石灰、要氧化铁、要凉：三样占齐才进渣。氧化铁没了、炉子烫了，渣里的磷又跑回钢里
 * 硫       要石灰、要没有氧化铁：和磷正好相反。所以先氧化、扒掉渣，再造一炉还原的白渣
 * </pre>
 *
 * 顺序不用另外规定，错了自己会吃亏：铬铁加早了，先烧的是铬；氧化渣不扒就去还原，磷全回来。
 *
 * <p>转炉、平炉、电弧炉走的是同一条律，长短都从三样不同里出来（{@link Hearth}）：搅得多凶，氧从哪里来，衬里留不留得住石灰。
 */
public final class Refining {
    /**
     * 一种炉子。
     *
     * @param settling 渣和钢之间的差距多少秒缩到三分之一：真的炉子里，风从钢水里吹过去的几十秒，弧和沸腾搅着的五到十分钟，
     *                 平炉只有自己冒的泡在搅，要十来分钟到半个小时。冶炼的时间都压缩十倍上下
     * @param basic    碱性的衬里：渣里留得住石灰，磷、硫才有地方去。硅砖衬里的渣总是被硅石喂饱的
     * @param through  风从钢水里头穿过去。钢里溶着多少氧就由碳说了算，碳多的时候磷一点不肯走，要等碳烧完再吹，这就是后吹；
     *                 静着的池子，渣底下那一层由渣说了算，碳还高着磷就进渣了
     * @param brisk    碳到这么多以上，氧来多少烧多少；再低，碳就来不及凑到氧跟前，慢下来，多的氧去烧铁，重量 %。看供氧和搅拌哪个快：
     *                 转炉搅得凶，平炉的氧来得慢，都到半个百分点上下；电弧炉拿管子往静静的池子里吹，早早就开始烧铁，所以渣早早就黑，磷去得也早
     */
    public record Hearth(double settling, boolean basic, boolean through, double brisk) {
        public static final Hearth ARC = new Hearth(45, true, false, 1);

        public static Hearth converter(boolean basic) {
            return new Hearth(5, basic, true, 0.5);
        }

        public static Hearth open(boolean basic) {
            return new Hearth(60, basic, false, 0.5);
        }

        double settles() {
            return 1 - Math.exp(-1 / settling);
        }

        /** 溶在钢水里的硅、铬碰上氧化铁，比渣和钢的交换快几倍：一边沸腾一边烧。 */
        double boils() {
            return 1 - Math.exp(-3 / settling);
        }
    }

    /** 碳从渣里夺硅，不管搅得多凶都慢：硅石又稠又粘。 */
    private static final double REDUCES = 1 - Math.exp(-1 / 120.0);
    /** 渣里的氧化铁每占 1%，铬在渣里比在钢里浓这么多倍（碱性渣，一千六百度上下；0.2～0.4）。 */
    private static final double CHROMIUM_PER_OXIDE = 0.3;
    /**
     * 渣里的石灰最多化得开这么多（重量 %），再多的是一块块浮着的：氧化铁少的渣，两千度上下的液相到这里为止（CaO–SiO2 相图）。
     * 不封顶的话，{@link #phosphorusShare} 外推出去会有上万倍，真渣只有几十到几百。
     */
    private static final double DISSOLVED_LIME = 65;
    /** 石灰加到这里渣就饱和了，再加也只是一块块浮着，碱度不再往上走。 */
    private static final double SATURATED = 0.80;

    private static final Substance ALUMINUM = ElectricSubstances.ALUMINUM, ALUMINA = ElectricSubstances.ALUMINA;
    private static final Substance CHROMIUM = ElectricSubstances.CHROMIUM, CHROMIA = SynthesisSubstances.CHROMIA;

    /** 炼钢的渣里会有的东西；另有别的氧化物，说明还有矿没还原完，那是冶炼，不是精炼。 */
    private static final Set<Substance> SLAG = Set.of(WUSTITE, HEMATITE, MAGNETITE, FAYALITE, MANGANOUS_OXIDE, SILICA, ALUMINA, CHROMIA, CALCIUM_OXIDE, MAGNESIUM_OXIDE,
            CALCIUM_SULFIDE, TRICALCIUM_PHOSPHATE, COULSONITE);

    /** 一池化平的钢：大半是铁，碳是溶得住的那么多，没有还没还原的矿。 */
    public static boolean isSteel(Mixture contents, double kelvin) {
        Mixture metal = IronProperties.metalPart(contents);
        if (metal.weightPercent(Element.FE) < 50 || metal.weightPercent(Element.SI) > 5 || IronProperties.carbonPercent(metal) > 4.5) return false;
        double ore = contents.filter(substance -> IronProperties.isSlag(substance) && !SLAG.contains(substance)).totalMass();
        return ore <= 0.02 * metal.totalMass() && kelvin >= AlloySteel.liquidusK(metal);
    }

    /** 看得出来的那么多，才算有人看见了这个反应（笔记本）。 */
    private static void saw(Reaction reaction, double mol) {
        if (mol > 1e-4) ReactionLog.record(reaction);
    }

    /** 这一秒以后的炉料，和从里面冒出来的气（一氧化碳、氩）。 */
    public record Second(Mixture bath, Mixture gas) {}

    /** 正在改的那一份炉料。 */
    private static final class Pool {
        final Hearth hearth;
        final double settles, boils;
        Mixture now;
        double monoxide;

        Pool(Mixture now, Hearth hearth) {
            this.now = now;
            this.hearth = hearth;
            settles = hearth.settles();
            boils = hearth.boils();
        }

        double has(Substance substance) {
            return now.amountOf(substance);
        }

        void add(Substance substance, double mol) {
            now = now.plus(substance, mol);
        }

        /** 氧化铁把 share 份的氧给了别人，铁回到钢里。 */
        void reduceIron(double oxygen) {
            add(WUSTITE, -oxygen);
            add(IRON, oxygen);
        }
    }

    /**
     * 精炼一秒。
     *
     * @param blown  氧枪这一秒吹进来的气：氧，和掺在里面的氩
     */
    public static Second second(Mixture contents, double kelvin, Mixture blown) {
        return second(contents, kelvin, blown, Hearth.ARC);
    }

    /** 同上，哪种炉子。 */
    public static Second second(Mixture contents, double kelvin, Mixture blown, Hearth hearth) {
        Pool pool = new Pool(dissolved(contents), hearth);
        double oxygen = 2 * blown.amountOf(OXYGEN), inert = blown.totalMoles() - blown.amountOf(OXYGEN);
        // What bubbles through the steel: undiluted carbon monoxide, or the same thinned by argon.
        double pressure = oxygen + inert <= 1e-9 || inert <= 0 ? 1 : Math.clamp(oxygen / (oxygen + inert), 0.02, 1);
        blow(pool, kelvin, oxygen, pressure);
        boil(pool, kelvin, pressure);
        settle(pool, kelvin);
        Mixture gas = blown.plus(OXYGEN, -blown.amountOf(OXYGEN)).plus(CARBON_MONOXIDE, pool.monoxide);
        return new Second(pool.now, gas);
    }

    /**
     * 平炉的氧从炉火里来：火焰在渣面上扫过去，把渣里的铁氧化，渣再把氧带给底下的钢。给得再多，渣里的氧化铁到这个份额也就和火焰平衡了
     * （平炉出钢前的渣，氧化铁占三四成），所以碳越低，炼得越慢。
     */
    private static final double FLAME_OXIDE = 0.4;
    /** 渣有钢水的这么重，才把池面盖严。 */
    private static final double COVER = 0.03;

    /** 炉火这一秒给渣添 most 这么多氧（mol 氧原子）至多；渣里的氧化铁已经多了就少添。 */
    public static Mixture scorched(Mixture bath, double most) {
        Mixture slag = dissolved(bath);
        double bare = 1 - Math.min(1, slag.filter(IronProperties::isSlag).totalMass() / (COVER * IronProperties.metalPart(slag).totalMass())); // where there is no slag the flame burns the steel itself
        double oxygen = Math.min(slag.amountOf(IRON), most * Math.max(bare, 1 - ironOxide(slag) / FLAME_OXIDE));
        return slag.plus(IRON, -oxygen).plus(WUSTITE, oxygen);
    }

    /** 炉膛里的一池钢精炼一秒：料换成这一秒以后的，烧掉的热进炉子的账，要吸的从炉子里取。返回冒出来的气。 */
    public static Mixture second(FurnaceModel furnace, Mixture blown) {
        Mixture before = furnace.contents().atTemperature(furnace.temperature());
        Second after = second(before, furnace.temperature(), blown);
        double joules = com.trtr.chem.Enthalpies.absorbed(before.plusAll(blown), after.bath().plusAll(after.gas()));
        furnace.setContents(after.bath());
        if (joules < 0) furnace.heat(-joules);
        else furnace.draw(joules, com.trtr.chem.Heat.AMBIENT_K);
        return after.gas();
    }

    /** 铁橄榄石、矿石落进钢水里，化成渣里的氧化铁和硅石。 */
    private static Mixture dissolved(Mixture contents) {
        double fayalite = contents.amountOf(FAYALITE), iron = contents.amountOf(IRON);
        double hematite = Math.min(contents.amountOf(HEMATITE), iron / 2), magnetite = Math.min(contents.amountOf(MAGNETITE), iron / 2);
        return contents.plus(FAYALITE, -fayalite).plus(SILICA, fayalite).plus(HEMATITE, -hematite).plus(MAGNETITE, -magnetite)
                .plus(IRON, -hematite - magnetite).plus(WUSTITE, 2 * fayalite + 3 * hematite + 4 * magnetite);
    }

    // ---- 氧先给谁

    /**
     * 钢里有这么多铬，氧不动铬、只烧碳，碳最低降得到多少（重量 %）。Hilty 1948 年量出来的：lg(Cr/C) = 8.76 − 13800/T，
     * 一氧化碳被氩冲淡几倍，就再低几倍（1968 年起的氩氧炉）。越烫、越稀，铬越保得住。
     */
    public static double carbonFloor(double chromiumPercent, double kelvin, double monoxide) {
        return Math.max(0.02, chromiumPercent * monoxide / Math.pow(10, 8.76 - 13800 / kelvin));
    }

    private static double carbonAbove(Pool pool, double kelvin, double pressure) {
        double floor = carbonFloor(IronProperties.metalWeightPercent(pool.now, Element.CR), kelvin, pressure);
        double metal = IronProperties.metalPart(pool.now).totalMass();
        return Math.max(0, pool.has(CARBON) - floor / 100 * metal / Element.C.atomicMass());
    }

    /** 氧枪：三成的氧总是先把铁烧了（和转炉一样），其余的找最抢氧的那个。oxygen 是氧原子，mol。 */
    private static void blow(Pool pool, double kelvin, double oxygen, double pressure) {
        if (oxygen <= 0) return;
        double left = oxygen * Steelmaking.SILICON_PERIOD_SHARE;
        double aluminium = Math.min(pool.has(ALUMINUM), left * 2 / 3);
        pool.add(ALUMINUM, -aluminium);
        pool.add(ALUMINA, aluminium / 2);
        left -= 1.5 * aluminium;
        double silicon = Math.min(pool.has(SILICON), left / 2);
        pool.add(SILICON, -silicon);
        pool.add(SILICA, silicon);
        saw(IronworksChemistry.SILICON_BLOW, silicon);
        left -= 2 * silicon;
        double carbon = Math.min(carbonAbove(pool, kelvin, pressure), left);
        pool.add(CARBON, -carbon);
        pool.monoxide += carbon;
        left -= carbon;
        double chromium = Math.min(pool.has(CHROMIUM), left * 2 / 3);
        pool.add(CHROMIUM, -chromium);
        pool.add(CHROMIA, chromium / 2);
        saw(ElectricReactions.CHROMIUM_BLOW, chromium);
        left -= 1.5 * chromium;
        double burnt = Math.min(pool.has(IRON), oxygen * (1 - Steelmaking.SILICON_PERIOD_SHARE) + left);
        pool.add(IRON, -burnt);
        pool.add(WUSTITE, burnt);
        saw(IronworksChemistry.IRON_BLOW, burnt);
    }

    /** 钢水里抢氧的去夺渣里的氧：铝、硅夺铬、锰、铁的，碳夺铁的；够烫、碳够多，碳也夺得了铬和硅的。 */
    private static void boil(Pool pool, double kelvin, double pressure) {
        double aluminium = pool.has(ALUMINUM);
        double fromIron = Math.min(pool.has(WUSTITE), 1.5 * aluminium);
        pool.reduceIron(fromIron);
        double fromChromia = Math.min(pool.has(CHROMIA), (1.5 * aluminium - fromIron) / 3);
        pool.add(CHROMIA, -fromChromia);
        pool.add(CHROMIUM, 2 * fromChromia);
        double used = (fromIron + 3 * fromChromia) / 1.5;
        pool.add(ALUMINUM, -used);
        pool.add(ALUMINA, used / 2);

        double silicon = pool.has(SILICON) * pool.boils;
        double iron = Math.min(pool.has(WUSTITE), 2 * silicon);
        pool.reduceIron(iron);
        double chromia = Math.min(pool.has(CHROMIA), (2 * silicon - iron) / 3);
        pool.add(CHROMIA, -chromia);
        pool.add(CHROMIUM, 2 * chromia);
        double burnt = (iron + 3 * chromia) / 2;
        pool.add(SILICON, -burnt);
        pool.add(SILICA, burnt);

        double vanadium = Math.min(pool.has(VANADIUM) * pool.boils, pool.has(WUSTITE) / 2);
        pool.add(VANADIUM, -vanadium);
        pool.add(WUSTITE, -2 * vanadium); // FeO.V2O3: three of the four irons come back
        pool.add(IRON, 1.5 * vanadium);
        pool.add(COULSONITE, vanadium / 2);

        // Carbon only meets the iron oxide where slag and steel touch, and the less carbon there is the slower it goes: so a heat blown low has a black slag.
        double above = carbonAbove(pool, kelvin, pressure);
        double carbon = Math.min(above, pool.has(WUSTITE) * pool.settles * Math.min(1, IronProperties.carbonPercent(pool.now) / pool.hearth.brisk()));
        pool.reduceIron(carbon);
        double chromiaBurnt = Math.min((above - carbon) / 3, pool.has(CHROMIA) * pool.settles);
        pool.add(CHROMIA, -chromiaBurnt);
        pool.add(CHROMIUM, 2 * chromiaBurnt);
        pool.add(CARBON, -carbon - 3 * chromiaBurnt);
        pool.monoxide += carbon + 3 * chromiaBurnt;
        if (above <= 0) { // the chromium guards the carbon now: what iron oxide is left burns chromium
            double chromium = Math.min(pool.has(CHROMIUM) * pool.boils, pool.has(WUSTITE) * 2 / 3);
            pool.add(CHROMIUM, -chromium);
            pool.add(CHROMIA, chromium / 2);
            pool.reduceIron(1.5 * chromium);
        }

        if (ironOxide(pool.now) > 0.01 || pool.has(CHROMIA) > 0.02 * pool.has(SILICA)) return; // while there is easier oxygen to be had the silica keeps its own
        // SiO2 + 2C = Si + 2CO, lg K = 15.54 - 27774/T. Lime ties the silica up, and then there is none for the carbon to take.
        double steel = IronProperties.metalPart(pool.now).totalMass(), percent = IronProperties.carbonPercent(pool.now);
        double most = Math.pow(10, 15.54 - 27774 / kelvin) * percent * percent * freeSilica(pool.now) * steel / 100 / Element.SI.atomicMass();
        double raised = Math.min(Math.min(pool.has(SILICA), pool.has(CARBON) / 2), Math.max(0, most - pool.has(SILICON))) * REDUCES;
        pool.add(SILICA, -raised);
        pool.add(CARBON, -2 * raised);
        pool.add(SILICON, raised);
        pool.monoxide += 2 * raised;
    }

    /** 没被石灰、镁砂拴成硅酸二钙的硅石占几成。 */
    private static double freeSilica(Mixture bath) {
        double silica = bath.amountOf(SILICA);
        return silica <= 1e-9 ? 0 : Math.max(0.002, 1 - (bath.amountOf(CALCIUM_OXIDE) + bath.amountOf(MAGNESIUM_OXIDE)) / (2 * silica));
    }

    // ---- 渣和钢之间

    /** 渣里的氧化铁按 mol 占几成。 */
    private static double ironOxide(Mixture bath) {
        double phosphate = bath.amountOf(TRICALCIUM_PHOSPHATE);
        double all = bath.amountOf(CALCIUM_OXIDE) + bath.amountOf(MAGNESIUM_OXIDE) + bath.amountOf(SILICA) + bath.amountOf(ALUMINA) + bath.amountOf(CHROMIA)
                + bath.amountOf(MANGANOUS_OXIDE) + bath.amountOf(WUSTITE) + bath.amountOf(CALCIUM_SULFIDE) + 4 * phosphate;
        return all <= 1e-9 ? 0 : bath.amountOf(WUSTITE) / all;
    }

    /**
     * 渣的光学碱度：每种氧化物里的氧有多肯给出电子，按氧的多少平均（Duffy、Ingram 1976）。纯石灰是 1，硅石 0.48。
     */
    public static double basicity(Mixture bath) {
        double phosphate = bath.amountOf(TRICALCIUM_PHOSPHATE);
        double[][] oxides = {{bath.amountOf(CALCIUM_OXIDE) + 3 * phosphate, 1}, {bath.amountOf(MAGNESIUM_OXIDE), 0.78}, {2 * bath.amountOf(SILICA), 0.48},
                {3 * bath.amountOf(ALUMINA), 0.605}, {3 * bath.amountOf(CHROMIA), 0.55}, {bath.amountOf(WUSTITE), 0.51}, {bath.amountOf(MANGANOUS_OXIDE), 0.59}, {5 * phosphate, 0.40}};
        double oxygen = 0, sum = 0;
        for (double[] oxide : oxides) {
            oxygen += oxide[0];
            sum += oxide[0] * oxide[1];
        }
        return oxygen <= 1e-9 ? 0.48 : sum / oxygen;
    }

    /**
     * 磷在渣里是钢里的多少倍，按重量：lg L = 22350/T − 16 + 0.08(%CaO) + 2.5 lg(%Fe)。没有石灰就留不住。%Fe 是渣里的总铁，
     * 这里渣里的铁都已化成氧化铁。出处：G. Healy, A new look at phosphorus distribution, Journal of the Iron and Steel Institute
     * 208 (1970) 664–668；Broseghini 等 2018（REM – International Engineering Journal 71(2)，doi 10.1590/0370-44672016710072）式 4 引了原式。
     */
    public static double phosphorusShare(Mixture bath, double kelvin) {
        return phosphorusShare(bath, kelvin, false);
    }

    /** 这一炉渣、这么烫，吹下去钢里的磷最低到多少，重量 %。 */
    public static double phosphorusLeft(Mixture bath, double kelvin) {
        double steel = IronProperties.metalPart(bath).totalMass(), slag = bath.filter(IronProperties::isSlag).totalMass();
        double all = (4 * bath.amountOf(PHOSPHORUS) + 2 * bath.amountOf(TRICALCIUM_PHOSPHATE)) * Element.P.atomicMass();
        return steel <= 0 ? 0 : 100 * all / (steel + phosphorusShare(bath, kelvin, true) * slag);
    }

    private static double phosphorusShare(Mixture bath, double kelvin, boolean through) {
        Mixture slag = bath.filter(IronProperties::isSlag);
        double lime = 100 * (bath.amountOf(CALCIUM_OXIDE) + 3 * bath.amountOf(TRICALCIUM_PHOSPHATE)) * CALCIUM_OXIDE.molarMass() / Math.max(1e-9, slag.totalMass());
        double iron = 100 * bath.amountOf(WUSTITE) * Element.FE.atomicMass() / Math.max(1e-9, slag.totalMass());
        if (through) { // [C][O] = 0.0025 by weight per cent: the slag that oxygen would answer to
            double oxygen = 0.0025 / Math.max(0.01, IronProperties.carbonPercent(bath));
            iron = Math.min(iron, 100 * oxygen / saturated(kelvin) * IRON_IN_WUSTITE);
        }
        return lime < 1 ? 0 : Math.pow(10, 22350 / kelvin - 16 + 0.08 * Math.min(DISSOLVED_LIME, lime) + 2.5 * Math.log10(Math.max(0.05, iron)));
    }

    /**
     * 硫在渣里是钢里的多少倍，按重量。渣的硫容量由碱度和温度定（Sosinsky、Sommerville 1986），
     * 再看渣里的氧化铁让钢水里溶着多少氧：氧越少，硫越肯走。
     */
    public static double sulfurShare(Mixture bath, double kelvin) {
        double basicity = Math.min(SATURATED, basicity(bath));
        double capacity = (22690 - 54640 * basicity) / kelvin + 43.6 * basicity - 25.2;
        double oxygen = dissolvedOxygen(bath, kelvin);
        return Math.pow(10, 1.375 - 935 / kelvin + capacity + 0.11 * Math.min(4, IronProperties.carbonPercent(bath)) - Math.log10(oxygen));
    }

    /** 渣底下的钢水里溶着多少氧，重量 %：纯氧化铁渣底下最多溶这么多（lg = 2.604 − 6150/T），渣里氧化铁少就少。 */
    private static double dissolvedOxygen(Mixture bath, double kelvin) {
        return Math.clamp(1.5 * ironOxide(bath), 0.003, 1) * saturated(kelvin);
    }

    /** 纯氧化铁渣底下的铁溶着多少氧，重量 %。 */
    private static double saturated(double kelvin) {
        return Math.pow(10, 2.604 - 6150 / kelvin);
    }

    private static final double IRON_IN_WUSTITE = Element.FE.atomicMass() / WUSTITE.molarMass();

    /** 出钢的那一份：金属，连着溶在里面的氧（记作 FeO）。氧多的钢浇下去还冒泡，所以还原得不干净的炉子出的是沸腾钢。 */
    public static Mixture steel(Mixture contents, double kelvin) {
        Mixture metal = IronProperties.metalPart(contents);
        double oxide = dissolvedOxygen(contents, kelvin) / 100 * metal.totalMass() / Element.O.atomicMass();
        // What is left of manganese, silicon and aluminium in the steel has hold of the oxygen.
        oxide *= Math.clamp(1 - metal.weightPercent(Element.MN) / 0.25 - metal.weightPercent(Element.SI) / 0.1 - metal.weightPercent(Element.AL) / 0.03, 0, 1);
        return metal.plus(WUSTITE, Math.min(contents.amountOf(WUSTITE), oxide));
    }

    /** 这样东西一共 total，渣里该有多少：share 是渣里比钢里浓几倍，按重量。 */
    private static double inSlag(double total, double share, double steel, double slag) {
        return total * share * slag / (steel + share * slag);
    }

    private static void settle(Pool pool, double kelvin) {
        double steel = IronProperties.metalPart(pool.now).totalMass(), slag = pool.now.filter(IronProperties::isSlag).totalMass();
        if (slag <= 0) return;
        // Manganese: lg K = 6440/T - 2.95 for FeO + Mn = MnO + Fe, the manganese by weight per cent.
        double ratio = Math.pow(10, 6440 / kelvin - 2.95) * pool.has(WUSTITE) * 100 * Element.MN.atomicMass() / steel;
        double manganese = pool.has(MANGANESE) + pool.has(MANGANOUS_OXIDE);
        double burnt = Math.min((pool.has(MANGANESE) - manganese / (1 + ratio)) * pool.settles, pool.has(WUSTITE));
        pool.add(MANGANESE, -burnt);
        pool.add(MANGANOUS_OXIDE, burnt);
        pool.reduceIron(burnt);
        saw(IronworksChemistry.MANGANESE_DEOXIDATION, burnt);

        // 2Cr + 3FeO = Cr2O3 + 3Fe, either way, where a quiet slag lies on the steel: about a third of the iron oxide's own per cent.
        if (!pool.hearth.through()) {
            double oxide = 100 * pool.has(WUSTITE) * WUSTITE.molarMass() / slag, chromia = pool.has(CHROMIA);
            double chromium = (inSlag(pool.has(CHROMIUM) + 2 * chromia, CHROMIUM_PER_OXIDE * oxide, steel, slag) - 2 * chromia) * pool.settles;
            chromium = Math.max(-2 * chromia, Math.min(chromium, Math.min(pool.has(CHROMIUM), pool.has(WUSTITE) * 2 / 3)));
            if (chromium > 0 || pool.has(ALUMINUM) + pool.has(SILICON) > 0) {
                pool.add(CHROMIUM, -chromium);
                pool.add(CHROMIA, chromium / 2);
                pool.reduceIron(1.5 * chromium);
                saw(ElectricReactions.CHROMIUM_BLOW, chromium);
            }
        }

        // 2P + 5FeO + 3CaO = Ca3(PO4)2 + 5Fe, either way.
        double phosphate = pool.has(TRICALCIUM_PHOSPHATE), phosphorus = 4 * pool.has(PHOSPHORUS) + 2 * phosphate;
        double tied = (inSlag(phosphorus, pool.hearth.basic() ? phosphorusShare(pool.now, kelvin, pool.hearth.through()) : 0, steel, slag) / 2 - phosphate) * pool.settles;
        tied = Math.max(-phosphate, Math.min(tied, Math.min(pool.has(CALCIUM_OXIDE) / 3, pool.has(WUSTITE) / 5)));
        pool.add(TRICALCIUM_PHOSPHATE, tied);
        pool.add(PHOSPHORUS, -tied / 2);
        pool.add(CALCIUM_OXIDE, -3 * tied);
        pool.reduceIron(5 * tied);
        saw(IronworksChemistry.PHOSPHATE_SLAG, tied);

        // FeS + CaO = CaS + FeO, either way.
        double sulfide = pool.has(CALCIUM_SULFIDE), sulfur = pool.has(TROILITE) + sulfide;
        double moved = (inSlag(sulfur, pool.hearth.basic() ? sulfurShare(pool.now, kelvin) : 0, steel, slag) - sulfide) * pool.settles;
        moved = Math.max(Math.max(-sulfide, -pool.has(WUSTITE)), Math.min(moved, Math.min(pool.has(TROILITE), pool.has(CALCIUM_OXIDE))));
        pool.add(TROILITE, -moved);
        pool.add(CALCIUM_OXIDE, -moved);
        pool.add(CALCIUM_SULFIDE, moved);
        saw(IronworksChemistry.SLAG_DESULFURIZATION, moved);
        pool.add(WUSTITE, moved);
    }

    // ---- 看得出的

    /** 一池钢此刻的样子：碳和渣里的氧碰上就冒一氧化碳，碳越少泡越少。从成分读，哪座炉子都一样问。 */
    public enum Look {
        /** 还有整块的料。 */
        PASTY,
        /** 滚着大泡，碳在一以上。 */
        ROLLING,
        /** 冒碎泡。 */
        BUBBLING,
        /** 零星几个泡。 */
        WINKING,
        /** 平得像镜子，碳快光了。 */
        FLAT;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 渣的颜色：氧化铁多的发黑，锰、铬的发褐发绿，都还原回去就冷成一把白粉。 */
    public enum SlagColour {
        NONE, BLACK, BROWN, GREEN, GREY, WHITE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 熔池的读数，给界面、取样、记录用：重量 % 都按钢或渣各自算。
     *
     * @param slagShare  渣占炉里的重量 %
     * @param lime       渣里石灰对硅石的重量比（碱度）；没有硅石是 99
     */
    public record Reading(Look look, double carbon, double silicon, double manganese, double phosphorus, double sulfur, double chromium,
            SlagColour slag, double slagShare, double lime, double ironOxide) {}

    /** 读一池钢水；kelvin 是池子的温度。 */
    public static Reading read(Mixture contents, double kelvin) {
        Mixture metal = IronProperties.metalPart(contents), slag = contents.filter(IronProperties::isSlag);
        double carbon = IronProperties.carbonPercent(metal), slagMass = slag.totalMass(), silica = contents.amountOf(SILICA) * SILICA.molarMass();
        Look look = metal.isEmpty() || kelvin < AlloySteel.liquidusK(metal) ? Look.PASTY
                : carbon >= 1 ? Look.ROLLING : carbon >= 0.4 ? Look.BUBBLING : carbon >= 0.1 ? Look.WINKING : Look.FLAT;
        double lime = contents.amountOf(CALCIUM_OXIDE) * CALCIUM_OXIDE.molarMass();
        double oxide = slagMass <= 0 ? 0 : 100 * (slag.amountOf(WUSTITE) * WUSTITE.molarMass() + slag.amountOf(HEMATITE) * HEMATITE.molarMass()
                + slag.amountOf(MAGNETITE) * MAGNETITE.molarMass()) / slagMass;
        double chromia = slagMass <= 0 ? 0 : 100 * slag.amountOf(CHROMIA) * CHROMIA.molarMass() / slagMass;
        double manganous = slagMass <= 0 ? 0 : 100 * slag.amountOf(MANGANOUS_OXIDE) * MANGANOUS_OXIDE.molarMass() / slagMass;
        SlagColour colour = slagMass < 0.002 * contents.totalMass() ? SlagColour.NONE : oxide > 8 ? SlagColour.BLACK : chromia > 2 ? SlagColour.GREEN
                : manganous > 4 ? SlagColour.BROWN : oxide > 1.5 || lime < silica ? SlagColour.GREY : SlagColour.WHITE;
        return new Reading(look, carbon, metal.weightPercent(Element.SI), metal.weightPercent(Element.MN), metal.weightPercent(Element.P),
                metal.weightPercent(Element.S), metal.weightPercent(Element.CR), colour, contents.isEmpty() ? 0 : 100 * slagMass / contents.totalMass(),
                silica <= 0 ? 99 : Math.min(99, lime / silica), oxide);
    }

    private Refining() {}
}
