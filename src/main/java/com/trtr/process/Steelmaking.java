package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.multiblock.Cell;

/**
 * 从生铁到熟铁和钢（docs/014）。纯数值：熔池成分进，下一秒的熔池成分出。
 *
 * <pre>
 * 方法        产量              原理
 * 搅炼        每炉 20 锭，30 分钟  铁水表面氧化，搅拌使碳烧去，铁变稠成团
 * 坩埚钢      每埚 3 锭          泡钢或熟铁 + 生铁配碳，完全熔化均匀；1850 K
 * 酸性转炉    每炉 100 锭，90 秒   Si、Mn、C 依次烧去，自热；磷去不掉
 * 碱性转炉    同上              白云石衬 + 石灰，后吹阶段磷进渣；渣是磷肥
 * 平炉        每炉 200 锭，十几分钟 生铁 + 废钢 + 矿石，慢而可控，可取样
 * </pre>
 *
 * 化平以后氧归谁、磷硫锰铬在渣里还是在钢里，三种炉子走同一条律（{@link Refining}）；这里只管各自的氧从哪来、多快、多热。
 * 熔池里碳记作单质 C，磷记作 P4，硫记作 FeS；钢水里溶的氧记作 FeO。
 */
public final class Steelmaking {
    public static final double INGOT_FE_MOL = BlastFurnaceRules.INGOT_FE_MOL;

    // —— 搅炼 ——
    public static final int PUDDLE_INGOTS = 20;
    public static final double PUDDLE_MIN_K = 1600;
    /** 每锭当量要搅的秒数：20 锭 30 分钟。 */
    public static final double PUDDLE_SECONDS_PER_INGOT = 90;
    /** 搅一下顶多少秒。 */
    public static final int STIR_HOLD_SECONDS = 10;
    public static final double PUDDLED_CARBON_PERCENT = 0.05;
    /** 铁的烧损。 */
    public static final double PUDDLE_IRON_LOSS = 0.10;
    /** 搅炼渣（富氧化铁，碱性）带走的磷和硫。 */
    public static final double PUDDLE_PHOSPHORUS_REMOVED = 0.8;
    public static final double PUDDLE_SULFUR_REMOVED = 0.4;
    /** 搅成的铁团含渣（质量 %），要回锻炉挤渣。 */
    public static final double PUDDLE_BALL_SLAG_PERCENT = 10;
    /** 一个铁团的铁量：2.5 根条的料，与块炼铁坯相同。 */
    public static final double PUDDLE_BALL_FE_MOL = 25;

    // —— 坩埚钢 ——
    public static final int CRUCIBLE_INGOTS = 3;
    public static final double CRUCIBLE_MIN_K = 1850;
    public static final int CRUCIBLE_SECONDS = 60;

    // —— 转炉 ——
    public static final int CONVERTER_INGOTS = 100;
    /** 每 mol 铁每秒吹进的 O2。标准生铁（Si 1.5%、Mn 0.5%、C 4%）硅锰期 30 秒，约 80 秒到终点。 */
    public static final double BLOW_O2_PER_FE = 1.638e-3;
    /** 硅锰期里用在硅锰上的氧的份额；其余把铁烧成 FeO，碳期再被碳夺回。 */
    public static final double SILICON_PERIOD_SHARE = 0.7;
    public static final double END_CARBON_PERCENT = 0.1;
    /** 硅烧到这么少，火焰就从短红转成长白；磷还有这么多，后吹的浓烟就不散，重量 %。 */
    private static final double QUIET_SILICON = 0.1, AFTERBLOW_PHOSPHORUS = 0.08;
    /** 烧成 FeO 的铁超过钢水的这么多（重量 %），渣里三分之一以上又都是它：铁自己在烧了，棕烟。 */
    public static final double OVERBLOWN_OXIDE_PERCENT = 3.0, OVERBLOWN_SLAG_PERCENT = 35;
    public static final double CHARGE_K = 1550;
    /** 快吹完时的铁水，K。 */
    public static final double BLOWN_K = 1870;
    public static final double HEAT_PER_SILICON_PERCENT = 100;
    public static final double HEAT_PER_CARBON_PERCENT = 50;
    public static final double HEAT_PER_PHOSPHORUS_PERCENT = 150;
    /** 炉衬有多少砖，mol：被相克的渣吃掉这么多就穿了（每 mol 铁的装入量按 1000 mol 折算）。 */
    public static final double CONVERTER_LINING_MOL = 600;

    // —— 平炉 ——
    public static final int OPEN_HEARTH_INGOTS = 200;
    public static final double OPEN_HEARTH_MIN_K = 1900;
    /** 平炉的炉顶是硅砖，一千七百度就软：熔池保持在这个温度以下。 */
    public static final double OPEN_HEARTH_ROOF_K = 1960;

    public enum Phase {
        /** 0～30 秒：短、暗红、多火星。 */
        SILICON,
        /** 30～80 秒：长、亮白、轰鸣。 */
        CARBON,
        /** 碱性转炉的后吹：磷氧化进渣。 */
        AFTERBLOW,
        /** 火焰骤落，C < 0.1%。 */
        END,
        /** 棕烟：铁烧损，钢含氧发脆。 */
        OVERBLOWN;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    // ---- reading the bath

    public static double ironMol(Mixture bath) {
        return bath.amountOf(TRTRSubstances.IRON);
    }

    public static double carbonPercent(Mixture bath) {
        return IronProperties.carbonPercent(bath);
    }

    public static double percent(Mixture bath, Element element) {
        return IronProperties.metalWeightPercent(bath, element);
    }

    /** 钢水里溶的 FeO 占钢水（金属 + FeO）的质量百分数。 */
    public static double oxidePercent(Mixture bath) {
        double oxide = bath.amountOf(IronworksChemistry.WUSTITE) * IronworksChemistry.WUSTITE.molarMass();
        double metal = IronProperties.metalPart(bath).totalMass();
        return oxide + metal <= 0 ? 0 : 100 * oxide / (oxide + metal);
    }

    // ---- converter

    /** 碱性炉衬且渣里有游离石灰，磷才留得住。 */
    private static boolean holdsPhosphorus(Mixture bath, Cell.Lining lining) {
        return lining == Cell.Lining.BASIC && bath.amountOf(TRTRSubstances.CALCIUM_OXIDE) > 1e-9;
    }

    public static Phase phase(Mixture bath, Cell.Lining lining) {
        return phase(bath, lining, BLOWN_K);
    }

    /** 看火焰、看烟，吹到哪一步了；池子越烫，磷越早就去不动了。 */
    public static Phase phase(Mixture bath, Cell.Lining lining, double kelvin) {
        double carbon = carbonPercent(bath);
        if (carbon >= END_CARBON_PERCENT && percent(bath, Element.SI) > QUIET_SILICON) {
            return Phase.SILICON;
        }
        if (carbon >= END_CARBON_PERCENT) {
            return Phase.CARBON;
        }
        if (holdsPhosphorus(bath, lining) && percent(bath, Element.P) > Math.max(AFTERBLOW_PHOSPHORUS, 1.3 * Refining.phosphorusLeft(bath, kelvin))) {
            return Phase.AFTERBLOW;
        }
        return oxidePercent(bath) > OVERBLOWN_OXIDE_PERCENT && Refining.read(bath, kelvin).ironOxide() > OVERBLOWN_SLAG_PERCENT ? Phase.OVERBLOWN : Phase.END;
    }

    /** 一秒吹进的 O2：按装入的铁量。 */
    public static double blowOxygen(Mixture bath, double ratio) {
        return ironMol(bath) * BLOW_O2_PER_FE * Math.max(0, Math.min(1, ratio));
    }

    /** 吹一秒，不知道池子多热的时候照快吹完时的温度算。 */
    public static Mixture blowSecond(Mixture bath, Cell.Lining lining, double oxygen) {
        return blowSecond(bath, lining, oxygen, BLOWN_K);
    }

    /**
     * 吹一秒。氧归谁、磷和锰往哪边走都归 {@link Refining}；转炉和别的炉子不同在风从钢水里吹过去，搅得最凶，衬里留不留得住石灰看用什么砖。
     * 一氧化碳从炉口烧掉，不留在熔池里。
     */
    public static Mixture blowSecond(Mixture bath, Cell.Lining lining, double oxygen, double kelvin) {
        return Refining.second(bath, kelvin, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.OXYGEN, Math.max(0, oxygen)),
                Refining.Hearth.converter(lining == Cell.Lining.BASIC)).bath();
    }

    /** 吹完的炉温：装入 1550 K，烧掉的硅、碳、磷各自加热。 */
    public static double blowTemperature(Mixture charged, Mixture now) {
        return CHARGE_K
                + HEAT_PER_SILICON_PERCENT * Math.max(0, percent(charged, Element.SI) - percent(now, Element.SI))
                + HEAT_PER_CARBON_PERCENT * Math.max(0, carbonPercent(charged) - carbonPercent(now))
                + HEAT_PER_PHOSPHORUS_PERCENT * Math.max(0, percent(charged, Element.P) - percent(now, Element.P));
    }

    /** 加镜铁：锰夺走钢水里的氧，碳留下。 */
    public static Mixture recarburise(Mixture bath, Mixture spiegel) {
        if (bath.amountOf(IronworksChemistry.WUSTITE) > 1e-9) com.trtr.chem.ReactionLog.record(IronworksChemistry.MANGANESE_DEOXIDATION);
        Mixture out = bath.plusAll(spiegel);
        // The manganese goes after the oxygen in the steel; the slag keeps its own.
        double deoxidised = Math.min(steel(bath).amountOf(IronworksChemistry.WUSTITE), out.amountOf(IronworksChemistry.MANGANESE));
        return out.plus(IronworksChemistry.WUSTITE, -deoxidised).plus(IronworksChemistry.MANGANESE, -deoxidised)
                .plus(TRTRSubstances.IRON, deoxidised).plus(IronworksChemistry.MANGANOUS_OXIDE, deoxidised);
    }

    /** 镜铁（每件 10 mol 铁）：Mn 15%、C 5%。 */
    public static Mixture spiegel() {
        double iron = INGOT_FE_MOL;
        double total = iron * Element.FE.atomicMass() / 0.80;
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, iron)
                .plus(IronworksChemistry.MANGANESE, total * 0.15 / Element.MN.atomicMass())
                .plus(TRTRSubstances.CARBON, total * 0.05 / Element.C.atomicMass());
    }

    /** 出钢：钢水（金属 + 溶在钢里的 FeO）。 */
    public static Mixture steel(Mixture bath) {
        return Refining.steel(bath, BLOWN_K).atTemperature(Heat.AMBIENT_K);
    }

    /** 出钢：渣（熔池里钢水以外的部分）。 */
    public static Mixture slag(Mixture bath) {
        Mixture steel = steel(bath);
        Mixture slag = bath.filter(IronProperties::isSlag).atTemperature(Heat.AMBIENT_K);
        return slag.plus(IronworksChemistry.WUSTITE, -steel.amountOf(IronworksChemistry.WUSTITE));
    }

    /** 这一秒的渣对炉衬的侵蚀，mol：酸性衬怕石灰，碱性衬怕没被石灰中和的硅石。 */
    public static double liningAttack(Mixture bath, Cell.Lining lining, Mixture before) {
        if (lining == Cell.Lining.ACIDIC) {
            return Wear.brick(0, bath.amountOf(TRTRSubstances.CALCIUM_OXIDE));
        }
        if (lining == Cell.Lining.BASIC) {
            double fresh = Math.max(0, bath.amountOf(TRTRSubstances.SILICA) - before.amountOf(TRTRSubstances.SILICA));
            double lime = bath.amountOf(TRTRSubstances.CALCIUM_OXIDE);
            return lime > bath.amountOf(TRTRSubstances.SILICA) ? 0 : fresh;
        }
        return 0;
    }

    /** 标准生铁：Si 1.5%、Mn 0.5%、C 4.0%，其余为铁。 */
    public static Mixture standardPig(double ironMol) {
        return pig(ironMol, 4.0, 1.5, 0.5, 0);
    }

    /** 按质量百分数配一份生铁。 */
    public static Mixture pig(double ironMol, double carbon, double silicon, double manganese, double phosphorus) {
        double total = ironMol * Element.FE.atomicMass() / (1 - (carbon + silicon + manganese + phosphorus) / 100);
        return Mixture.of(CHARGE_K, TRTRSubstances.IRON, ironMol)
                .plus(TRTRSubstances.CARBON, total * carbon / 100 / Element.C.atomicMass())
                .plus(IronworksChemistry.SILICON, total * silicon / 100 / Element.SI.atomicMass())
                .plus(IronworksChemistry.MANGANESE, total * manganese / 100 / Element.MN.atomicMass())
                .plus(IronworksChemistry.PHOSPHORUS, total * phosphorus / 100 / Element.P.atomicMass() / 4);
    }

    /**
     * 倒出的渣是不是钒渣：含钒尖晶石，而且没有游离石灰。加了石灰的炉子里钒成了钒酸钙散在大量石灰渣里，提不出来。
     */
    public static boolean isVanadiumSlag(Mixture slag) {
        return slag.amountOf(IronworksChemistry.COULSONITE) > 0.1 && slag.amountOf(TRTRSubstances.CALCIUM_OXIDE) <= 1e-9;
    }

    // ---- puddling

    /** 搅炼一炉要搅的总秒数。 */
    public static double puddleSeconds(Mixture bath) {
        return ironMol(bath) / INGOT_FE_MOL * PUDDLE_SECONDS_PER_INGOT;
    }

    /** 搅炼出来的三样：铁团里的金属、渣、跑掉的气。三样里的铁、硅、锰、磷、硫、碳加起来就是装进去的那些。 */
    public record Puddled(Mixture metal, Mixture slag, Mixture gases) {}

    /**
     * 搅到 progress（0～1）时炉里是什么：硅、锰先烧尽，碳随进度线性降到 0.05%，磷硫去掉一部分，铁烧损 10%。
     * 没搅完就取出的是含碳较高的“搅炼钢”。烧掉的硅和铁合成铁橄榄石，多的铁是浮氏体，锰、磷的氧化物也在渣里；
     * 碳成一氧化碳，硫成二氧化硫，从烟囱走。氧是空气里来的。
     */
    public static Puddled puddled(Mixture bath, double progress) {
        double done = Math.max(0, Math.min(1, progress));
        double early = Math.min(1, 4 * done);
        Mixture metal = IronProperties.metalPart(bath).atTemperature(Heat.AMBIENT_K);
        Mixture slag = bath.filter(IronProperties::isSlag).atTemperature(Heat.AMBIENT_K);

        double silicon = metal.amountOf(IronworksChemistry.SILICON) * early;
        double manganese = metal.amountOf(IronworksChemistry.MANGANESE) * early;
        double vanadium = metal.amountOf(IronworksChemistry.VANADIUM) * early;
        double phosphorus = metal.amountOf(IronworksChemistry.PHOSPHORUS) * PUDDLE_PHOSPHORUS_REMOVED * done;
        double sulfide = metal.amountOf(TRTRSubstances.TROILITE) * PUDDLE_SULFUR_REMOVED * done;
        double burnt = ironMol(metal) * PUDDLE_IRON_LOSS * done;
        metal = metal.plus(IronworksChemistry.SILICON, -silicon).plus(IronworksChemistry.MANGANESE, -manganese)
                .plus(IronworksChemistry.VANADIUM, -vanadium).plus(IronworksChemistry.PHOSPHORUS, -phosphorus)
                .plus(TRTRSubstances.TROILITE, -sulfide).plus(TRTRSubstances.IRON, -burnt);

        double oxidised = burnt + sulfide - vanadium / 2; // the vanadium takes half its own count of iron into the spinel
        double fayalite = Math.max(0, Math.min(silicon, oxidised / 2));
        slag = slag.plus(IronworksChemistry.FAYALITE, fayalite).plus(TRTRSubstances.SILICA, silicon - fayalite)
                .plus(IronworksChemistry.WUSTITE, Math.max(0, oxidised - 2 * fayalite)).plus(IronworksChemistry.MANGANOUS_OXIDE, manganese)
                .plus(IronworksChemistry.COULSONITE, vanadium / 2).plus(IronworksChemistry.PHOSPHORUS_PENTOXIDE, 2 * phosphorus);

        double before = metal.amountOf(TRTRSubstances.CARBON);
        double carbon = carbonPercent(bath);
        metal = IronProperties.withCarbonPercent(metal, Math.min(carbon, carbon + (PUDDLED_CARBON_PERCENT - carbon) * done));
        Mixture gases = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_MONOXIDE, Math.max(0, before - metal.amountOf(TRTRSubstances.CARBON)))
                .plus(TRTRSubstances.SULFUR_DIOXIDE, sulfide);
        return new Puddled(metal, slag, gases);
    }

    // ---- crucible steel

    /** 坩埚里完全熔化：金属部分混匀，渣浮起撇掉。 */
    public static Mixture crucibleMelt(Mixture charge) {
        return IronProperties.metalPart(charge).atTemperature(Heat.AMBIENT_K);
    }

    // ---- open hearth

    /** 每 mol 铁每秒从炉火里得的氧，mol 氧原子。标准配料（生铁、废钢各半，含碳约 2%）头两分钟烧硅，十来分钟炼到 0.1%。 */
    private static final double FLAME_O_PER_FE = 2.9e-4;

    /**
     * 平炉一秒：炉火先氧化渣，渣再把氧带给底下的钢（{@link Refining#scorched}），别的和转炉、电弧炉一条律。加进去的赤铁矿化成渣里的氧化铁，
     * 碳就掉得快。
     */
    public static Mixture openHearthSecond(Mixture bath, Cell.Lining lining) {
        double kelvin = Math.max(bath.temperatureK(), OPEN_HEARTH_MIN_K);
        return Refining.second(Refining.scorched(bath, ironMol(bath) * FLAME_O_PER_FE), kelvin, Mixture.empty(Heat.AMBIENT_K),
                Refining.Hearth.open(lining == Cell.Lining.BASIC)).bath();
    }

    /** 炼钢的温度下锌早就沸腾了：这一秒从池子里冒出来的锌，出了炉门烧成一股白烟。 */
    public static double zincFume(Mixture bath) {
        double zinc = bath.amountOf(com.trtr.chem.LeadSilverSubstances.ZINC);
        return zinc <= 0.01 ? zinc : zinc / 5;
    }

    /** 渣里的磷酸钙折成托马斯磷肥的份数：每份 1 mol Ca3(PO4)2。 */
    public static final double PHOSPHATE_PER_FERTILIZER = 1;

    public static int thomasPhosphate(Mixture slag) {
        return (int) Math.floor(slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE) / PHOSPHATE_PER_FERTILIZER + 1e-9);
    }

    private Steelmaking() {}
}
