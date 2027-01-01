package com.trtr.process;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 描述器的规则（docs/022 一）：同一份成分按信息层次给出不同的文字。百分数一律按重量，天平称的就是重量。纯函数，不依赖 Minecraft；
 * 输出是"语言键 + 参数"，由 com.trtr.knowledge.Descriptor 变成界面文字。
 *
 * <ul>
 * <li>描述：只说主次，"主要是孔雀石，有些石英"；10% 以下的不点名，只说"还有杂质"。</li>
 * <li>比较（样品条、试金石、吹管）：少量与微量的组分也点名，仍然没有数字。</li>
 * <li>测量（天平）：取整到 1% 的百分数；不足 1% 的合并成"其余未知"。</li>
 * <li>分析（化验过）：全部组分，一位小数。</li>
 * </ul>
 */
public final class Describing {
    /** 一段待翻译的文字。参数可以是 Phrase、字符串或数字。key 为 {@link #JOIN} 时表示把各参数用分隔符连起来。 */
    public record Phrase(String key, List<Object> args) {
        public static Phrase of(String key, Object... args) {
            return new Phrase(key, List.of(args));
        }
    }

    public static final String JOIN = "describe.trtr.join";
    public static final double MAJOR_PERCENT = 50;
    public static final double MINOR_PERCENT = 10;
    public static final double LITTLE_PERCENT = 1;

    /** 火色卡给出的温度区间宽度：±50 K。 */
    public static final int CARD_BAND_K = 100;
    public static final double GLOW_FROM_K = 800;
    public static final int PYROMETER_STEP_K = 5;
    public static final double THERMOMETER_MIN_K = 240;
    public static final double THERMOMETER_MAX_K = 630;
    /** 测温锥：±20 K，低于此温度不弯。 */
    public static final int CONE_STEP_K = 20;
    public static final double CONE_MIN_K = 800;
    public static final int TOUCHSTONE_STEP_PERCENT = 5;

    /** 玩家此刻对一件物品能达到的最高层次：化验过即分析；否则看手边仪器。 */
    public static InfoLevel level(Set<Instrument> reach, boolean assayed) {
        if (assayed) {
            return InfoLevel.ANALYSIS;
        }
        InfoLevel best = InfoLevel.DESCRIPTION;
        for (Instrument instrument : reach) {
            if (instrument.unlocks() != null && instrument.unlocks().atLeast(best)) {
                best = instrument.unlocks();
            }
        }
        return best;
    }

    private record Share(String id, double percent) {}

    /** 各组分占多少，按重量：天平称的是重量，青铜的“一成锡”、钢的“千分之几碳”说的也都是重量。 */
    private static List<Share> shares(Map<String, Double> amounts) {
        Map<String, Double> masses = new java.util.LinkedHashMap<>();
        double total = 0;
        for (Map.Entry<String, Double> entry : amounts.entrySet()) {
            total += grams(entry);
        }
        List<Share> shares = new ArrayList<>();
        if (total <= 0) {
            return shares;
        }
        for (Map.Entry<String, Double> entry : amounts.entrySet()) {
            if (grams(entry) > 0) {
                shares.add(new Share(entry.getKey(), 100.0 * grams(entry) / total));
            }
        }
        shares.sort(Comparator.comparingDouble(Share::percent).reversed().thenComparing(Share::id));
        return shares;
    }

    /** 这种物质有多重，克。认不出的物质不知道多重，不列。 */
    private static double grams(Map.Entry<String, Double> entry) {
        return Math.max(0, entry.getValue()) * com.trtr.chem.TRTRSubstances.orUnknown(entry.getKey()).molarMass();
    }

    private static Phrase name(String substanceId) {
        return Phrase.of("substance.trtr." + substanceId);
    }

    /** 成分（物质 id → mol）在该层次下的若干行文字。感官层没有文字。 */
    public static List<Phrase> composition(Map<String, Double> amounts, InfoLevel level) {
        return composition(amounts, level, Quality.STANDARD);
    }

    /** 同上；balance 是手边那架天平的质量，只影响测量一层的取整（粗天平取整到 4%）。 */
    public static List<Phrase> composition(Map<String, Double> amounts, InfoLevel level, Quality balance) {
        List<Share> shares = shares(amounts);
        double step = step(BALANCE_STEP_PERCENT, 0.5, balance);
        List<Phrase> lines = new ArrayList<>();
        if (level != InfoLevel.SENSORY && amounts.keySet().stream().anyMatch(id -> com.trtr.chem.TRTRSubstances.byId(id) == null)) {
            lines.add(Phrase.of("describe.trtr.unidentified"));
        }
        if (shares.isEmpty() || level == InfoLevel.SENSORY) {
            return lines;
        }
        switch (level) {
            case DESCRIPTION, COMPARISON -> lines.add(qualitative(shares, level == InfoLevel.COMPARISON));
            case MEASUREMENT -> {
                double rest = 0;
                for (Share share : shares) {
                    if (share.percent() >= Math.max(LITTLE_PERCENT, step)) {
                        double shown = rounded(share.percent(), step);
                        lines.add(Phrase.of("tooltip.trtr.component", name(share.id()),
                                step >= 1 ? String.valueOf(Math.round(shown)) : String.format(Locale.ROOT, "%.1f", shown)));
                    } else {
                        rest += share.percent();
                    }
                }
                if (rest > 0) {
                    lines.add(Phrase.of("describe.trtr.rest_unknown"));
                }
            }
            default -> {
                for (Share share : shares) {
                    lines.add(Phrase.of("tooltip.trtr.component", name(share.id()), exact(share.percent())));
                }
            }
        }
        return lines;
    }

    private static String exact(double percent) {
        return percent < 0.05 ? "<0.1" : String.format(Locale.ROOT, "%.1f", percent);
    }

    private static Phrase qualitative(List<Share> shares, boolean nameMinor) {
        List<Object> parts = new ArrayList<>();
        boolean impurities = false;
        for (int index = 0; index < shares.size(); index++) {
            Share share = shares.get(index);
            String key;
            if (share.percent() >= MAJOR_PERCENT) {
                key = "mostly";
            } else if (share.percent() >= MINOR_PERCENT || index == 0) {
                key = "some";
            } else if (!nameMinor) {
                impurities = true;
                continue;
            } else {
                key = share.percent() >= LITTLE_PERCENT ? "little" : "trace";
            }
            parts.add(Phrase.of("describe.trtr." + key, name(share.id())));
        }
        if (impurities) {
            parts.add(Phrase.of("describe.trtr.impurities"));
        }
        return new Phrase(JOIN, List.copyOf(parts));
    }

    // ---- 温度读数

    public enum FireKind { COLOUR, RANGE, EXACT }

    /** 炉温读数：COLOUR 只有火色词；RANGE 为 [lowK, highK]；EXACT 时两者相等。 */
    public record FireReading(FireKind kind, int lowK, int highK) {}

    /** 高温计 ±5 K；水银温度计只在 240～630 K 有读数；火色卡把发光的火归到 100 K 宽的一档；否则只有颜色。 */
    public static FireReading fire(double temperatureK, Set<Instrument> reach) {
        if (reach.contains(Instrument.PYROMETER)) {
            int value = (int) Math.round(temperatureK / PYROMETER_STEP_K) * PYROMETER_STEP_K;
            return new FireReading(FireKind.EXACT, value, value);
        }
        if (reach.contains(Instrument.MERCURY_THERMOMETER) && thermometerReads(temperatureK)) {
            int value = (int) Math.round(temperatureK);
            return new FireReading(FireKind.EXACT, value, value);
        }
        if (reach.contains(Instrument.FIRE_COLOUR_CARD) && temperatureK >= GLOW_FROM_K) {
            int low = (int) Math.floor(temperatureK / CARD_BAND_K) * CARD_BAND_K;
            return new FireReading(FireKind.RANGE, low, low + CARD_BAND_K);
        }
        int rounded = (int) Math.round(temperatureK);
        return new FireReading(FireKind.COLOUR, rounded, rounded);
    }

    public static boolean thermometerReads(double temperatureK) {
        return temperatureK >= THERMOMETER_MIN_K && temperatureK <= THERMOMETER_MAX_K;
    }

    /** 测温锥在该窑温下记下的读数（取整到 20 K）；不到 800 K 不弯，返回 0。 */
    public static int coneReading(double temperatureK) {
        if (temperatureK < CONE_MIN_K) {
            return 0;
        }
        return (int) Math.round(temperatureK / CONE_STEP_K) * CONE_STEP_K;
    }

    /** 试金石：成色取整到 5%。 */
    public static int touchstoneFineness(double percent) {
        int rounded = (int) Math.round(percent / TOUCHSTONE_STEP_PERCENT) * TOUCHSTONE_STEP_PERCENT;
        return Math.max(0, Math.min(100, rounded));
    }

    // ---- 仪器的制造质量（docs/022 三：精度受制造质量影响——玻璃是否退火、砝码材料）

    /** 粗：读数的步长是标准的 4 倍；精：一半（不小于仪器的最小分度）。 */
    public enum Quality {
        CRUDE(4.0), STANDARD(1.0), FINE(0.5);

        private final double factor;

        Quality(double factor) {
            this.factor = factor;
        }

        public double factor() {
            return factor;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Quality byKey(String key) {
            for (Quality quality : values()) {
                if (quality.key().equals(key)) return quality;
            }
            return STANDARD;
        }
    }

    /** 这件仪器的读数步长：标准步长 × 质量系数，不小于 minimum。 */
    public static double step(double standard, double minimum, Quality quality) {
        return Math.max(minimum, standard * quality.factor());
    }

    /** 把读数取整到步长。 */
    public static double rounded(double value, double step) {
        return Math.round(value / step) * step;
    }

    /** 高温计：标准 ±5 K，粗 ±20 K，精 ±2.5 K。水银温度计：标准 1 K，粗 4 K，精 0.5 K。比重计：标准 0.01，粗 0.04，精 0.005。天平：标准 1%，粗 4%，精 0.5%。 */
    public static final double BALANCE_STEP_PERCENT = 1;

    // ---- 气压计（docs/022 三：天气预报）

    /** 多少刻以内要变天，气压计才看得出来：5 分钟。 */
    public static final int BAROMETER_NOTICE_TICKS = 6000;

    /** 气压计的读数：falling 要下雨，rising 要放晴，low 雨还要下一阵，steady 晴稳。 */
    public static String barometer(boolean raining, int ticksUntilChange) {
        boolean soon = ticksUntilChange > 0 && ticksUntilChange <= BAROMETER_NOTICE_TICKS;
        if (raining) return soon ? "rising" : "low";
        return soon ? "falling" : "steady";
    }

    // ---- 定性检验

    /**
     * 吹管在炭块上的征象（docs/015 找矿·吹管试金）：Pb 黄色升华圈，Zn 热黄冷白，As 蒜臭，Sb 白烟。
     * 返回语言键后缀；该元素没有特别的征象返回 null。
     */
    public static String blowpipeSign(String elementSymbol) {
        return switch (elementSymbol) {
            case "PB" -> "lead";
            case "ZN" -> "zinc";
            case "AS" -> "arsenic";
            case "SB" -> "antimony";
            default -> null;
        };
    }

    /** 钠的黄光会盖住钾的淡紫：不隔蓝玻璃看不见钾；隔着蓝玻璃钠黄被滤掉（docs/015 焰色、022 蓝玻璃片）。 */
    public static List<String> flameColours(List<String> elementSymbols, boolean blueGlass) {
        boolean sodium = elementSymbols.contains("NA");
        List<String> colours = new ArrayList<>();
        for (String symbol : elementSymbols) {
            String colour = flameColour(symbol);
            if (colour == null || (blueGlass && symbol.equals("NA")) || (!blueGlass && sodium && symbol.equals("K"))) continue;
            colours.add(colour);
        }
        return colours;
    }

    /** 钾被钠盖住了没有。 */
    public static boolean potassiumMasked(List<String> elementSymbols, boolean blueGlass) {
        return !blueGlass && elementSymbols.contains("NA") && elementSymbols.contains("K");
    }


    /** 焰色（docs/022 焰色丝：碱金属、碱土、铜、硼）。返回语言键后缀；该元素不显色返回 null。 */
    public static String flameColour(String elementSymbol) {
        return switch (elementSymbol) {
            case "NA" -> "yellow";
            case "K" -> "lilac";
            case "LI" -> "crimson";
            case "CA" -> "brick_red";
            case "BA" -> "apple_green";
            case "CU" -> "blue_green";
            case "B" -> "bright_green";
            default -> null;
        };
    }

    private static final Set<String> NON_METALS = Set.of("H", "B", "C", "N", "O", "F", "SI", "P", "S", "CL", "BR", "I");

    /** 吹管定性认得出的是金属元素。 */
    public static boolean isMetal(String elementSymbol) {
        return !NON_METALS.contains(elementSymbol);
    }

    /** 样品条比较：样品相对标准条的差别，返回语言键后缀。两个量都是重量百分数之差（样品 − 标准）。 */
    public static String compareToStandard(double copperDelta, double tinDelta, double ironDelta) {
        if (ironDelta > 0.5) {
            return "greyer";
        }
        if (tinDelta > 1.0) {
            return "paler";
        }
        if (copperDelta > 1.0 || tinDelta < -1.0) {
            return "redder";
        }
        return "same";
    }

    private Describing() {}
}
