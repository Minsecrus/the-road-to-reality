package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.multiblock.Cell;
import com.trtr.process.Steelmaking.Phase;

/**
 * 转炉里的一切（docs/014 炼钢、冷料重熔）：铁水、还没化的冷料和焦炭、为化冷料亏欠的温度、吹了几秒、炉衬吃掉多少、凝没凝死。
 * 每秒一步 {@link #second}，规则在 {@link Steelmaking} 和 {@link ColdCharge}。方块实体真吹的和试算（{@link SteelTrial}）往前推的是同一步。
 */
public final class ConverterBath {
    public static final double CAPACITY_FE_MOL = Steelmaking.CONVERTER_INGOTS * Steelmaking.INGOT_FE_MOL;
    private static final Mixture MOLTEN_NONE = Mixture.empty(Steelmaking.CHARGE_K), COLD_NONE = Mixture.empty(Heat.AMBIENT_K);

    private Mixture bath = MOLTEN_NONE;
    /** 装进来时的成分，炉温按它烧掉了多少算。 */
    private Mixture charged = MOLTEN_NONE;
    private Mixture solid = COLD_NONE;
    private Mixture coke = COLD_NONE;
    private double chillK;
    private double wear;
    private int blown;
    private boolean frozen;
    private double fumed;

    /** 吹的这一秒：没东西可吹；风白吹了；焦炭在化冷料；铁水在吹；炉衬吃穿了。 */
    public enum Second { IDLE, WASTED, MELTING, BLOWN, THROUGH }

    public ConverterBath copy() {
        ConverterBath out = new ConverterBath();
        out.restore(bath, charged, solid, coke, chillK, wear, blown, frozen);
        return out;
    }

    public void restore(Mixture bath, Mixture charged, Mixture solid, Mixture coke, double chillK, double wear, int blown, boolean frozen) {
        this.bath = bath.atTemperature(Steelmaking.CHARGE_K);
        this.charged = charged.atTemperature(Steelmaking.CHARGE_K);
        this.solid = solid.atTemperature(Heat.AMBIENT_K);
        this.coke = coke.atTemperature(Heat.AMBIENT_K);
        this.chillK = chillK;
        this.wear = wear;
        this.blown = blown;
        this.frozen = frozen;
    }

    // ---- 里头是什么

    public Mixture bath() { return bath; }
    public Mixture charged() { return charged; }
    public Mixture solid() { return solid; }
    public Mixture coke() { return coke; }
    public double chillK() { return chillK; }
    public double wear() { return wear; }
    public int blown() { return blown; }
    /** 冷料加多了，整炉凝死：吹不动。 */
    public boolean frozen() { return frozen; }

    public boolean hasCharge() {
        return Steelmaking.ironMol(bath) > 1e-6;
    }

    /** 还没化的冷生铁，mol 铁。 */
    public double coldIronMol() {
        return Steelmaking.ironMol(solid);
    }

    /** 炉里还没烧的焦炭，mol C。 */
    public double cokeCarbonMol() {
        return coke.amountOf(TRTRSubstances.CARBON);
    }

    /** 熔池的温度；没有铁水时别问。 */
    public double temperatureK() {
        return Steelmaking.blowTemperature(charged, bath) - chillK;
    }

    public Phase phase(Cell.Lining lining) {
        return Steelmaking.phase(bath, lining, temperatureK());
    }

    /** 刚过的这一秒里，废钢带进来的锌沸腾跑掉了多少，mol。 */
    public double fumed() {
        return fumed;
    }

    /** 炉衬还剩几成。 */
    public double liningLeft() {
        return Math.max(0, 1 - wear / Steelmaking.CONVERTER_LINING_MOL);
    }

    /** 鼓风机对着它有没有活干：有铁水，或者有冷料和化它的焦炭；凝死的炉子吹不动。 */
    public boolean wantsBlast() {
        return !frozen && (hasCharge() || coldIronMol() > 1e-6 && cokeCarbonMol() > 1e-6);
    }

    public double room() {
        return frozen ? 0 : Math.max(0, CAPACITY_FE_MOL - Steelmaking.ironMol(bath) - coldIronMol());
    }

    // ---- 往里加

    /** 装一份冷生铁（成分已把渗碳体拆开）：返回收下的铁量，mol。凝死的炉子不收；铁水加冷料不超过容量。 */
    public double chargeCold(Mixture pig) {
        double room = room(), available = IronProperties.ironMol(pig);
        if (room <= 1e-6 || available <= 1e-6) return 0;
        double taken = Math.min(room, available);
        solid = solid.plusAll(CastIron.portion(pig, taken).atTemperature(Heat.AMBIENT_K));
        return taken;
    }

    /** 装焦炭当化铁的燃料。 */
    public void chargeCoke(Mixture fuel) {
        coke = coke.plusAll(fuel.atTemperature(Heat.AMBIENT_K));
    }

    /** 兑铁水（成分已把渗碳体拆开）：返回收下的铁量，mol。吹过的炉子要先出钢才能再兑。 */
    public double accept(Mixture hotMetal) {
        double room = room(), available = IronProperties.ironMol(hotMetal);
        if (blown > 0 || room <= 1e-6 || available <= 1e-6) return 0;
        double taken = Math.min(room, available);
        Mixture portion = CastIron.portion(hotMetal, taken).atTemperature(Steelmaking.CHARGE_K);
        chillK = ColdCharge.mixedChill(chillK, Steelmaking.ironMol(bath), taken, 0);
        bath = bath.plusAll(portion);
        charged = charged.plusAll(portion);
        return taken;
    }

    public void addLime(double mol) {
        bath = bath.plus(TRTRSubstances.CALCIUM_OXIDE, mol);
    }

    public void recarburise(Mixture spiegel) {
        bath = Steelmaking.recarburise(bath, spiegel);
    }

    /** 舀走一勺以后剩下的。 */
    public void setBath(Mixture left) {
        bath = left;
    }

    // ---- 炉衬

    /** 补上 mol 这么多砖。 */
    public void patch(double mol) {
        wear = Math.max(0, wear - mol);
    }

    // ---- 一秒

    /** 鼓风机吹一秒，ratio 是额定风量的几成。 */
    public Second second(double ratio, Cell.Lining lining) {
        fumed = 0;
        if (frozen) return Second.IDLE;
        Second melting = meltSecond(ratio);
        if (melting != null) return melting;
        if (!hasCharge()) return Second.IDLE;
        Mixture before = bath;
        bath = Steelmaking.blowSecond(bath, lining, Steelmaking.blowOxygen(bath, ratio), temperatureK());
        fumed = Steelmaking.zincFume(bath);
        if (fumed > 0) bath = bath.plus(LeadSilverSubstances.ZINC, -fumed);
        blown++;
        wear += Steelmaking.liningAttack(bath, lining, before) * 1000 / Math.max(1, Steelmaking.ironMol(bath));
        if (wear >= Steelmaking.CONVERTER_LINING_MOL) return Second.THROUGH;
        dissolveCold();
        return Second.BLOWN;
    }

    /**
     * 化铁期的一秒：炉里有焦炭、又有冷料（或熔池还欠着温度）时，这一秒的风全烧焦炭，不吹炼。
     * 只有冷料、没有焦炭也没有铁水时风白吹。返回 null 是这一秒没用掉，接着吹炼。
     */
    private Second meltSecond(double ratio) {
        double cold = coldIronMol(), carbon = cokeCarbonMol();
        if (carbon <= 1e-6 || cold <= 1e-6 && chillK <= 1e-6) return cold > 1e-6 && !hasCharge() ? Second.WASTED : null;
        double liquid = Steelmaking.ironMol(bath);
        double oxygen = (liquid + cold) * Steelmaking.BLOW_O2_PER_FE * Math.max(0, Math.min(1, ratio));
        ColdCharge.Melt melt = ColdCharge.meltWithCoke(cold, carbon, oxygen);
        if (melt.carbonBurnt() <= 0) return Second.WASTED;
        double share = Math.min(1, melt.carbonBurnt() / carbon);
        Mixture ash = coke.scaled(share).filter(substance -> substance != TRTRSubstances.CARBON).atTemperature(Steelmaking.CHARGE_K);
        coke = share >= 1 - 1e-9 ? COLD_NONE : coke.scaled(1 - share);
        if (melt.ironMelted() > 0) {
            melted(melt.ironMelted(), cold);
            chillK = ColdCharge.mixedChill(chillK, liquid, melt.ironMelted(), 0);
        }
        bath = bath.plusAll(ash);
        charged = charged.plusAll(ash);
        chillK = ColdCharge.reheated(chillK, Steelmaking.ironMol(bath), melt.spareKj());
        return Second.MELTING;
    }

    /** 冷料里化开了 iron 这么多，进了熔池。 */
    private void melted(double iron, double cold) {
        Mixture portion = CastIron.portion(solid, iron).atTemperature(Steelmaking.CHARGE_K);
        solid = iron >= cold - 1e-9 ? COLD_NONE : solid.scaled(1 - iron / cold);
        bath = bath.plusAll(portion);
        charged = charged.plusAll(portion);
    }

    /** 吹炼的一秒之后：泡在铁水里的冷料化进去一些，热从熔池里出；炉温掉到凝固点以下就凝死。 */
    private void dissolveCold() {
        double cold = coldIronMol();
        ColdCharge.Dissolve step = ColdCharge.dissolve(cold, Steelmaking.ironMol(bath), chillK);
        if (step.ironMelted() > 0) {
            melted(step.ironMelted(), cold);
            chillK = step.chillK();
        }
        if (chillK > 0 && ColdCharge.frozen(bath, temperatureK())) frozen = true;
    }

    // ---- 倒空

    /** 倒出来的：流走的钢、渣、热度；没化的冷料和没烧的焦炭；凝在炉壁上的那一份留给下一炉。 */
    public record Poured(Mixture steel, Mixture slag, double kelvin, Mixture solid, Mixture coke) {}

    /** 此刻倒得出多少钢：不够热的那一份凝在炉壁上，不在里头。 */
    public Mixture steel() {
        return Steelmaking.steel(bath).scaled(1 - ColdCharge.skullShare(bath, temperatureK()));
    }

    public Poured pour() {
        double kelvin = temperatureK(), skull = ColdCharge.skullShare(bath, kelvin);
        Poured out = new Poured(steel(), Steelmaking.slag(bath), kelvin, solid, coke);
        Mixture stuck = skull > 0 ? IronProperties.metalPart(Steelmaking.steel(bath)).scaled(skull) : COLD_NONE;
        restore(MOLTEN_NONE, MOLTEN_NONE, stuck, COLD_NONE, 0, wear, 0, false);
        return out;
    }

    /** 凿空凝死的（或者漏光了的）一炉，返回里头的全部；炉衬伤掉一截。 */
    public Poured dugOut() {
        Poured out = new Poured(IronProperties.metalPart(bath), bath.filter(IronProperties::isSlag), Heat.AMBIENT_K, solid, coke);
        restore(MOLTEN_NONE, MOLTEN_NONE, COLD_NONE, COLD_NONE, 0, wear + ColdCharge.SKULL_LINING_DAMAGE * Steelmaking.CONVERTER_LINING_MOL, 0, false);
        return out;
    }

    /** 没化完的冷生铁和没烧的焦炭拿走了。 */
    public void clearCold() {
        solid = coke = COLD_NONE;
    }
}
