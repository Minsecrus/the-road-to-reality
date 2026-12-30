package com.trtr.process;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 选矿规则（docs/019 三、选矿）：手选、重选、磁选、浮选。每道工序按一种物理性质分离，
 * 对成分表里的每种矿物分别算保留率，产物是精矿、尾矿和随水流走的矿泥三份，三份之和等于给料。
 * M2 的筛子淘洗（{@link OreDressing}）是这里 {@link Gravity#SIEVE} 在粗粒、已解离时的特例。
 */
public final class Dressing {
    /** 重选的默认密度分界。 */
    public static final double DEFAULT_CUT = OreDressing.DENSITY_CUT;
    /** 淘金盘只留极重的矿物（金、锡石、方铅矿）。 */
    public static final double PAN_CUT = 6.0;
    /** 摇床分开方铅矿（7.6）与闪锌矿（4.1）的分界。 */
    public static final double GALENA_SPHALERITE_CUT = 5.5;
    public static final double MIN_CUT = 3.0;
    public static final double MAX_CUT = 8.0;

    /** 手选：去掉 30% 的脉石，矿物损失 2%。 */
    public static final double PICK_GANGUE_REMOVED = 0.30;
    public static final double PICK_MINERAL_LOST = 0.02;

    /** 没解离（粒度比解离粒度粗）时，保留率向"重、轻两档的中点"靠拢的程度。 */
    public static final double LOCKED_BLEND = 0.5;
    /** 尾矿里剩下的是连生体和过细的颗粒：再重选时各矿物的保留率乘这个系数。 */
    public static final double TAILINGS_RETREAT = 2.0 / 3.0;
    /** 溜槽铺满这么多节才达到表列的保留率。 */
    public static final int SLUICE_FULL_LENGTH = 3;

    /** 重选设备（docs/019 重选表）：重矿物保留率、轻矿物保留率、默认分界。 */
    public enum Gravity {
        SIEVE(OreDressing.HEAVY_KEPT, OreDressing.LIGHT_KEPT, DEFAULT_CUT),
        PAN(0.97, 0.10, PAN_CUT),
        SLUICE(0.92, 0.20, DEFAULT_CUT),
        BUDDLE(0.95, 0.08, DEFAULT_CUT),
        JIG(0.96, 0.06, DEFAULT_CUT),
        SHAKING_TABLE(0.97, 0.03, DEFAULT_CUT);

        private final double heavyKept;
        private final double lightKept;
        private final double defaultCut;

        Gravity(double heavyKept, double lightKept, double defaultCut) {
            this.heavyKept = heavyKept;
            this.lightKept = lightKept;
            this.defaultCut = defaultCut;
        }

        public double heavyKept() {
            return heavyKept;
        }

        public double lightKept() {
            return lightKept;
        }

        public double defaultCut() {
            return defaultCut;
        }
    }

    /** 磁选设备（docs/019 磁选表）。天然磁石手选的数值是实现时定的。 */
    public enum Magnet {
        LODESTONE(0.80, 0.05),
        ELECTROMAGNET(0.95, 0.05);

        private final double magneticKept;
        private final double otherKept;

        Magnet(double magneticKept, double otherKept) {
            this.magneticKept = magneticKept;
            this.otherKept = otherKept;
        }

        public double magneticKept() {
            return magneticKept;
        }

        public double otherKept() {
            return otherKept;
        }
    }

    /** 浮选：硫化矿物留 92%，氧化物和脉石留 6%；只对细粒有效。 */
    public static final double FLOAT_SULFIDE_KEPT = 0.92;
    public static final double FLOAT_OTHER_KEPT = 0.06;

    /**
     * 一份给料。
     *
     * @param tailings 这份料本身是不是尾矿（再重选时打折）
     */
    public record Feed(Mixture ore, GrainSize grain, boolean tailings) {
        public static Feed of(Mixture ore, GrainSize grain) {
            return new Feed(ore, grain, false);
        }
    }

    /** 一次分离的三份产物：精矿、尾矿、流失的矿泥。 */
    public record Split(Mixture concentrate, Mixture tailings, Mixture lost) {
        public Mixture total() {
            return concentrate.plusAll(tailings).plusAll(lost);
        }
    }

    // —— 解离粒度 ——

    private static final Map<String, GrainSize> LIBERATION = new ConcurrentHashMap<>();
    /** 没登记的矿物按块状富矿算：粗碎就能解离。 */
    public static final GrainSize DEFAULT_LIBERATION = GrainSize.COARSE;

    private static final Set<String> MAGNETIC = ConcurrentHashMap.newKeySet();

    static {
        // 脉状、浸染状硫化矿要捣到中粒；条带状铁矿里的磁铁矿要磨细。
        registerLiberation("chalcopyrite", GrainSize.MEDIUM);
        registerLiberation("pyrite", GrainSize.MEDIUM);
        registerLiberation("galena", GrainSize.MEDIUM);
        registerLiberation("sphalerite", GrainSize.MEDIUM);
        registerLiberation("molybdenite", GrainSize.MEDIUM);
        registerLiberation("magnetite", GrainSize.FINE);
        registerMagnetic("magnetite");
        // 钒尖晶石与磁铁矿同晶共生，跟着它走。
        registerMagnetic("coulsonite");
    }

    /** 扩展点：以某种矿物为主的矿石要碎到多细才解离（docs/019 解离度）。 */
    public static void registerLiberation(String substanceId, GrainSize grain) {
        LIBERATION.put(substanceId, grain);
    }

    /** 扩展点：登记一种磁性矿物。 */
    public static void registerMagnetic(String substanceId) {
        MAGNETIC.add(substanceId);
    }

    public static boolean isMagnetic(Substance substance) {
        return MAGNETIC.contains(substance.id());
    }

    /** 脉石：密度低于默认分界（或没有密度数据）的成分。 */
    public static boolean isGangue(Substance substance) {
        return !isHeavy(substance, DEFAULT_CUT);
    }

    public static boolean isHeavy(Substance substance, double cut) {
        return !Double.isNaN(substance.density()) && substance.density() >= cut;
    }

    /** 硫化矿物：含硫不含氧。 */
    public static boolean isSulfide(Substance substance) {
        Map<Element, Integer> atoms = substance.formula().atoms();
        return atoms.containsKey(Element.S) && !atoms.containsKey(Element.O);
    }

    /** 主要矿物：非脉石成分里质量最大的一种；全是脉石返回 null。 */
    public static Substance dominantMineral(Mixture ore) {
        Substance best = null;
        double bestMass = 0;
        for (var entry : ore.asMap().entrySet()) {
            double mass = entry.getKey().molarMass() * entry.getValue();
            if (!isGangue(entry.getKey()) && mass > bestMass) {
                best = entry.getKey();
                bestMass = mass;
            }
        }
        return best;
    }

    /** 这份矿石的解离粒度：按主要矿物查表。 */
    public static GrainSize liberationOf(Mixture ore) {
        Substance mineral = dominantMineral(ore);
        return mineral == null ? DEFAULT_LIBERATION : LIBERATION.getOrDefault(mineral.id(), DEFAULT_LIBERATION);
    }

    public static boolean liberated(Mixture ore, GrainSize grain) {
        return grain.atOrFinerThan(liberationOf(ore));
    }

    // —— 手选 ——

    /** 手选一块整矿：精矿是选过的矿块，尾矿是挑出去的废石。 */
    public static Split handPick(Mixture chunk) {
        return split(chunk, substance -> isGangue(substance) ? 1 - PICK_GANGUE_REMOVED : 1 - PICK_MINERAL_LOST, 0);
    }

    // —— 重选 ——

    public static double clampCut(double cut) {
        return Math.max(MIN_CUT, Math.min(MAX_CUT, cut));
    }

    /** 某种成分在一次重选里进精矿的比例（不含矿泥流失）。 */
    public static double gravityKept(Substance substance, Gravity device, double cut, boolean liberated, boolean tailings) {
        double kept = isHeavy(substance, cut) ? device.heavyKept : device.lightKept;
        if (!liberated) {
            double middle = (device.heavyKept + device.lightKept) / 2;
            kept += (middle - kept) * LOCKED_BLEND;
        }
        return tailings ? kept * TAILINGS_RETREAT : kept;
    }

    public static Split gravity(Feed feed, Gravity device) {
        return gravity(feed, device, device.defaultCut, 1.0);
    }

    public static Split gravity(Feed feed, Gravity device, double cut) {
        return gravity(feed, device, cut, 1.0);
    }

    /**
     * 重选：密度 ≥ 分界的按"重"保留率，其余按"轻"保留率。
     *
     * @param efficiency 设备没达到额定状态时的折扣（溜槽太短），乘在保留率上
     */
    public static Split gravity(Feed feed, Gravity device, double cut, double efficiency) {
        boolean liberated = liberated(feed.ore(), feed.grain());
        double factor = Math.max(0, Math.min(1, efficiency));
        return split(feed.ore(),
                substance -> gravityKept(substance, device, cut, liberated, feed.tailings()) * factor,
                feed.grain().wetLoss());
    }

    /** 溜槽长度的折扣：每节拦下同样比例的重矿物，三节达到表列的 92%。 */
    public static double sluiceEfficiency(int segments) {
        if (segments <= 0) return 0;
        double passed = Math.pow(1 - Gravity.SLUICE.heavyKept, Math.min(segments, SLUICE_FULL_LENGTH) / (double) SLUICE_FULL_LENGTH);
        return (1 - passed) / Gravity.SLUICE.heavyKept;
    }

    // —— 磁选 ——

    /** 磁选（干式，没有矿泥流失）：精矿是磁性产物，尾矿是非磁性产物。没解离时同样分不干净。 */
    public static Split magnetic(Feed feed, Magnet device) {
        boolean liberated = liberated(feed.ore(), feed.grain());
        double middle = (device.magneticKept + device.otherKept) / 2;
        return split(feed.ore(), substance -> {
            double kept = isMagnetic(substance) ? device.magneticKept : device.otherKept;
            return liberated ? kept : kept + (middle - kept) * LOCKED_BLEND;
        }, 0);
    }

    public static boolean hasMagnetic(Mixture ore) {
        return ore.components().stream().anyMatch(Dressing::isMagnetic);
    }

    // —— 浮选 ——

    public static boolean floatable(GrainSize grain) {
        return grain == GrainSize.FINE;
    }

    /** 浮选：只吃细粒，粗一档就原样全进尾矿。细粒正是它要的，不计矿泥流失。
     * 游离态的贵金属（docs/014 M4e：铜矿痕量里的银金铂）天然可浮，跟硫化物一起上泡沫。 */
    public static Split flotation(Feed feed) {
        if (!floatable(feed.grain())) {
            return new Split(Mixture.empty(Heat.AMBIENT_K), feed.ore(), Mixture.empty(Heat.AMBIENT_K));
        }
        return split(feed.ore(), substance -> isSulfide(substance) || NobleMetals.isNoble(substance)
                ? FLOAT_SULFIDE_KEPT : FLOAT_OTHER_KEPT, 0);
    }

    private static Split split(Mixture feed, java.util.function.ToDoubleFunction<Substance> kept, double lostFraction) {
        Mixture concentrate = Mixture.empty(Heat.AMBIENT_K);
        Mixture tailings = Mixture.empty(Heat.AMBIENT_K);
        Mixture lost = Mixture.empty(Heat.AMBIENT_K);
        for (var entry : feed.asMap().entrySet()) {
            double amount = entry.getValue();
            double slime = amount * lostFraction;
            double fraction = Math.max(0, Math.min(1, kept.applyAsDouble(entry.getKey())));
            double kept1 = (amount - slime) * fraction;
            concentrate = concentrate.plus(entry.getKey(), kept1);
            tailings = tailings.plus(entry.getKey(), amount - slime - kept1);
            lost = lost.plus(entry.getKey(), slime);
        }
        return new Split(concentrate, tailings, lost);
    }

    private Dressing() {}
}
