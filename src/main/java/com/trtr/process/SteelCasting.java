package com.trtr.process;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 钢水怎么凝住（docs/014 钢锭与连铸）。纯数值。
 *
 * <pre>
 * 钢锭  凝固缩 6%，最后凝住的锭头中间留一根缩管，一整段只能切掉回炉。吹完没脱氧的钢，碳和溶在里头的氧碰成一氧化碳，
 *       一边凝一边冒泡（沸腾钢）：气泡占了地方，缩管短得多，切得少；可是满身气孔，含碳低的轧过能焊合，含碳高的焊不上。
 * 连铸  一根坯不断地往下拉，后来的钢水总能补上前面的缩，只有头尾各一段要切。坯壳从水冷的铜模里出来时要够厚，
 *       兜得住里面的钢水；拉得太快、水不够、钢水太烫，壳就薄，漏钢。钢水还会沸腾的，坯壳里净是泡，也漏。
 * </pre>
 */
public final class SteelCasting {
    /** 镇静钢、沸腾到底的钢，锭头要切掉几成。没有保温帽的镇静钢锭切 15～20%，沸腾钢 5% 上下（Campbell，1900 年代的厂里的数）。 */
    public static final double KILLED_CROP = 0.18, RIMMED_CROP = 0.05;
    /** 加了保温帽的：帽子里的钢水最后才凝，一直往下补，缩管短得多（Hadfield，1910 年前后，镇静钢锭只切 7～9%）。 */
    public static final double KILLED_HOT_TOP = 0.08, RIMMED_HOT_TOP = 0.03;
    /** 锭头那一截里缩管占体积的百分数。 */
    public static final double PIPE_VOIDS = 8;
    /** 沸腾钢身上的气孔，体积 %。 */
    public static final double RIMMED_VOIDS = 1.6;
    /** 溶着这么多氧化亚铁（重量 %）就沸腾得起来；碳低于这个数也不冒泡。 */
    private static final double BOILING_OXIDE = 0.3, BOILING_CARBON = 0.03;
    /** 气孔的内壁是干净的，含碳不过这个数的钢轧一道就焊合；再高焊不上。缩管的内壁见过空气，怎么轧都焊不上。 */
    public static final double WELDS_CARBON = 0.3;

    /** 钢水凝固时冒泡冒得多厉害，0～1。加锰、硅、铝脱了氧的是 0，叫镇静钢。 */
    public static double boil(Mixture steel) {
        double quiet = IronProperties.metalWeightPercent(steel, Element.SI) + 3 * IronProperties.metalWeightPercent(steel, Element.AL);
        if (quiet >= 0.15 || IronProperties.carbonPercent(steel) < BOILING_CARBON) return 0;
        return Math.min(1, Steelmaking.oxidePercent(steel) / BOILING_OXIDE);
    }

    /** 浇成钢锭，锭头占几成；hotTop 锭模上加了保温帽。 */
    public static double crop(Mixture steel, boolean hotTop) {
        double killed = hotTop ? KILLED_HOT_TOP : KILLED_CROP, rimmed = hotTop ? RIMMED_HOT_TOP : RIMMED_CROP;
        return killed + (rimmed - killed) * boil(steel);
    }

    /** bars 根的一炉里，几根是锭头。再小的锭也有头。 */
    public static int heads(Mixture steel, int bars) {
        return heads(steel, bars, false);
    }

    public static int heads(Mixture steel, int bars, boolean hotTop) {
        return bars <= 0 ? 0 : (int) Math.clamp(Math.round(crop(steel, hotTop) * bars), 1, bars);
    }

    public static Flaw head() {
        return Flaw.of(PIPE_VOIDS, 0);
    }

    public static Flaw body(Mixture steel) {
        return Flaw.of(0, RIMMED_VOIDS * boil(steel));
    }

    /** 热轧、热锻一道以后还剩什么。 */
    public static Flaw worked(Flaw flaw, double carbonPercent) {
        return carbonPercent > WELDS_CARBON ? flaw : new Flaw(flaw.shrink(), 0, flaw.crack());
    }

    // ---- 连铸：三厘米见方的小方坯。长度、速度、凝固都是真的，不压缩；一格算一米

    /** 坯的边长，m。 */
    public static final double SECTION = 0.03;
    /** 每米坯多少 mol 铁：7.1 kg。 */
    public static final double IRON_PER_METRE = SECTION * SECTION * 7870 * 1000 / Element.FE.atomicMass();
    /** 铜模有效的长度，m。 */
    public static final double MOULD = 0.7;
    /** 坯壳 = K √t，mm、分钟。方坯的 K 在 26～30 之间（连铸手册）。 */
    private static final double SHELL = 28;
    /** 出铜模时坯壳薄于此就兜不住，mm。 */
    public static final double MIN_SHELL = 4;
    /** 钢的熔化热 kJ/kg，钢水的比热 kJ/(kg·K)。 */
    private static final double FUSION = 247, LIQUID_HEAT = 0.82;
    /** 一根（10 mol 铁）要淋掉多少水，mB：壳上的水烧成汽，每千克钢约两百克。真的连铸机用的是循环水，多十倍。 */
    public static final double WATER_PER_BAR = 120;
    /** 拉速至多，m/s：小方坯机的实际上限每分钟七八米，这种细坯能到二十几米。 */
    public static final double MAX_SPEED = 0.45;
    /** 空手换的几档拉速，m/s。出厂在第二档：两段夹辊、刚出转炉的钢也漏不了。 */
    public static final double[] SPEEDS = {0.05, 0.10, 0.15, 0.22, 0.32, MAX_SPEED};
    public static final int NEW_SPEED = 1;
    /** 中间包的水口要高出液相线这么多度才不冻。 */
    public static final double NOZZLE_K = 8;
    /**
     * 坯心里的疏松：过热超过四十度，柱状晶从两边长到头碰上，中间补不进钢水。每高一度多这么多，体积 %；
     * 按半个百分点分档，同一包钢前后拉出来的才叠得到一起。
     */
    private static final double CENTRE_FROM = 40, CENTRE = 0.02;

    /** 钢水比液相线高出多少度。 */
    public static double superheat(Mixture steel, double temperatureK) {
        return temperatureK - AlloySteel.liquidusK(steel);
    }

    /** 坯壳长得多快，mm/√min：过热的热也要先拿走；water 是冷却水够几成。 */
    private static double growth(double superheat, double water) {
        return SHELL * Math.sqrt(FUSION / (FUSION + LIQUID_HEAT * Math.max(0, superheat))) * (0.35 + 0.65 * Math.clamp(water, 0, 1));
    }

    /** 走了 metres 米，坯壳多厚，mm；凝透了就是半个边长。 */
    public static double shell(double metres, double speed, double superheat, double water) {
        return speed <= 0 ? 500 * SECTION : Math.min(500 * SECTION, growth(superheat, water) * Math.sqrt(metres / speed / 60));
    }

    /** 从好到坏。 */
    public enum Strand { SOUND, BULGING, THIN, LIQUID }

    /**
     * 这样拉，坯壳兜不兜得住。guides：铜模下面有几段带水的夹辊。BULGING：快要兜不住了，壳鼓着肚子。
     * THIN：一出铜模就漏；LIQUID：拉到头了里面还是水，一剪就淌出来。
     */
    public static Strand strand(int guides, double speed, double superheat, double water, double boil) {
        double out = shell(MOULD, speed, superheat, water) * (1 - 0.6 * boil), through = shell(MOULD + guides, speed, superheat, water) / (500 * SECTION);
        return out < MIN_SHELL ? Strand.THIN : through < 1 - 1e-9 ? Strand.LIQUID : out < 1.2 * MIN_SHELL ? Strand.BULGING : Strand.SOUND;
    }

    /** 包里的钢水流得下来：还是液态，水口也没冻。 */
    public static boolean feeds(Mixture melt, double temperatureK) {
        return Thermite.molten(melt, temperatureK) && superheat(melt, temperatureK) > NOZZLE_K;
    }

    /** 拉矫机拉一秒：坯壳兜不兜得住，放下去多少铁（mol）。 */
    public record Pull(Strand strand, double iron) {
        /** 漏了。 */
        public boolean broke() {
            return strand == Strand.THIN || strand == Strand.LIQUID;
        }
    }

    public static Pull pull(Mixture melt, double temperatureK, int guides, double speed, double water) {
        return new Pull(strand(guides, speed, superheat(melt, temperatureK), water, boil(melt)), speed * IRON_PER_METRE);
    }

    /** 坯停在辊子里不动，几秒钟就从皮凝到心，再也拉不动。 */
    public static double setsIn(double superheat, double water) {
        return 60 * Math.pow(500 * SECTION / growth(superheat, water), 2);
    }

    /** 这么多段夹辊、这样的钢水，最快能拉多快还凝得透，m/s。 */
    public static double fastest(int guides, double superheat, double water) {
        double growth = growth(superheat, water), minutes = Math.pow(500 * SECTION / growth, 2), mould = Math.pow(MIN_SHELL / growth, 2);
        return Math.min(MAX_SPEED, Math.min((MOULD + guides) / minutes, MOULD / mould) / 60);
    }

    /** 连铸坯的中心疏松。 */
    public static Flaw centre(double superheat) {
        return Flaw.of(0, Math.floor(Math.max(0, superheat - CENTRE_FROM) * CENTRE / 0.5) * 0.5);
    }

    // ---- 脱氧

    /** 脱氧：锰、硅、铝把溶在钢里的氧夺走，氧化物浮进渣里。返回 {钢, 渣}。铝最抢氧，硅其次，锰最后。 */
    public static Mixture[] deoxidised(Mixture steel) {
        Mixture out = steel, slag = Mixture.empty(steel.temperatureK());
        double oxygen = out.amountOf(com.trtr.chem.IronworksChemistry.WUSTITE);
        double aluminium = Math.min(oxygen / 1.5, out.amountOf(com.trtr.chem.ElectricSubstances.ALUMINUM));
        oxygen -= 1.5 * aluminium;
        double silicon = Math.min(oxygen / 2, out.amountOf(com.trtr.chem.IronworksChemistry.SILICON));
        oxygen -= 2 * silicon;
        double manganese = Math.min(oxygen, out.amountOf(com.trtr.chem.IronworksChemistry.MANGANESE));
        double freed = 1.5 * aluminium + 2 * silicon + manganese;
        out = out.plus(com.trtr.chem.ElectricSubstances.ALUMINUM, -aluminium).plus(com.trtr.chem.IronworksChemistry.SILICON, -silicon)
                .plus(com.trtr.chem.IronworksChemistry.MANGANESE, -manganese).plus(com.trtr.chem.IronworksChemistry.WUSTITE, -freed)
                .plus(com.trtr.chem.TRTRSubstances.IRON, freed);
        slag = slag.plus(com.trtr.chem.ElectricSubstances.ALUMINA, aluminium / 2).plus(com.trtr.chem.TRTRSubstances.SILICA, silicon)
                .plus(com.trtr.chem.IronworksChemistry.MANGANOUS_OXIDE, manganese);
        return new Mixture[] {out, slag};
    }

    private SteelCasting() {}
}
