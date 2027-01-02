package com.trtr.process;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 轴承座抖得多厉害、抖的是哪一种（docs/018 听音与振动）。拿棒子抵着听，听得出是哪一种、大概多响；装上变送器，
 * 量得到一共每秒多少毫米，画在纸上看它怎么一天天往上爬。两样说的是同一份。
 *
 * <pre>
 * 偏心   轴、机架、齿轮做得不准，转一圈晃一下            嗡嗡
 * 歪斜   换了瓦没找正，轴每转一圈弯两回                  一圈两下
 * 松动   瓦旷了，轴在里面跳，转一圈撞一下                咯噔
 * 缺油   金属蹭金属                                      尖叫
 * 冲撞   活塞来回、锤头落下，机器本来就有的              突突
 * 扭振   活塞推的快慢合上了整根轴自己的快慢（{@link Torsion}） 哆嗦，换个转速就没了
 * 齿隙   齿磨薄了，一开一合                              哗啦
 * </pre>
 */
public final class Vibration {
    public enum Sound { HUM, WOBBLE, KNOCK, SCREECH, BEAT, SHUDDER, RATTLE }

    /** 轴承座连着机架和基础，比轴和轮子重两三倍，轴跳一毫米，座子只跟着动三成；再把振幅化成速度的有效值。 */
    private static final double FOLLOWED = 0.3 / 2 / Math.sqrt(2);
    /** 全干的瓦蹭出来的，合多少毫米的跳动：尖，可是座子动得不多。 */
    private static final double SCREECH_MM = 0.6;
    /** 隔着一格轴传过来的还剩几成。皮带是软的，传不过去。 */
    public static final double PASSED_ON = 0.5;
    /** 棒子抵着、耳朵贴着，听得出来的最小的一点，mm/s；再轻就只有油膜的沙沙声。 */
    public static final double AUDIBLE = 0.2;

    /** 多响。分界取小型机器评定振动的老标准（ISO 10816-1 的第一类）：0.71 以下是新机器，1.8 以上该打算修了，4.5 以上不能再开。 */
    public enum Loudness {
        FAINT(0.71), CLEAR(1.8), LOUD(4.5), VIOLENT(Double.POSITIVE_INFINITY);

        private final double below;

        Loudness(double below) {
            this.below = below;
        }

        public static Loudness of(double speed) {
            for (Loudness each : values()) if (speed < each.below) return each;
            return VIOLENT;
        }
    }

    public static final Vibration NONE = new Vibration(Map.of());

    /** 每一种的振动速度，mm/s 有效值。 */
    private final Map<Sound, Double> levels = new EnumMap<>(Sound.class);

    private Vibration(Map<Sound, Double> levels) {
        this.levels.putAll(levels);
    }

    /**
     * 以 speed（rad/s）转着的一副轴承。
     *
     * @param scale {@link Oiling.Make#scale}
     * @param beat  机器自己来回的那一份，合轴跳多少毫米；没有往复的是 0
     */
    public static Vibration of(Fits.Running fit, Oiling.State oil, double scale, double beat, double speed) {
        return of(fit, oil, scale, beat, speed, 0, 0);
    }

    /**
     * 轴扭来扭去，只通过曲柄、齿和皮带把座子往旁边推，按轴颈那一圈的线速度算。
     *
     * @param sway  在匀速之上来回扭得多快，rad/s 峰值
     * @param slack 齿磨出来的间隙，毫米
     */
    public static Vibration of(Fits.Running fit, Oiling.State oil, double scale, double beat, double speed, double sway, double slack) {
        if (speed <= 0) return NONE;
        Map<Sound, Double> levels = new EnumMap<>(Sound.class);
        levels.put(Sound.HUM, fit.form() / 1000 * scale);
        levels.put(Sound.WOBBLE, oil.offMm());
        // In a bearing as it should be the oil holds the shaft in the middle: only what is beyond the proper clearance lets it jump.
        levels.put(Sound.KNOCK, Math.max(0, fit.gap() - Fits.CLEARANCE) / 1000 * scale);
        levels.put(Sound.SCREECH, oil.dryness() * SCREECH_MM);
        levels.put(Sound.BEAT, beat);
        levels.put(Sound.RATTLE, slack);
        levels.replaceAll((sound, millimetres) -> millimetres * FOLLOWED * speed);
        levels.put(Sound.SHUDDER, sway * 1000 * Oiling.JOURNAL_RADIUS * 2 * FOLLOWED); // already a speed, peak; the follow factor halves a run-out
        return new Vibration(levels);
    }

    /** 轴在瓦里砸，油膜挤断，磨得快几倍：抖到不能再开的那一档（{@link Loudness}）加一倍，再往上按平方涨。 */
    public double pounding() {
        double over = level(Sound.SHUDDER) / Loudness.LOUD.below;
        return 1 + over * over;
    }

    public double level(Sound sound) {
        return levels.getOrDefault(sound, 0.0);
    }

    /** 一共多少，mm/s。几样各抖各的，按平方和算。 */
    public double total() {
        return Math.sqrt(levels.values().stream().mapToDouble(level -> level * level).sum());
    }

    /** 旁边 steps 格以外的那一副也传过来一点。 */
    public Vibration hearing(Vibration other, int steps) {
        double share = Math.pow(PASSED_ON, steps);
        Map<Sound, Double> both = new EnumMap<>(Sound.class);
        for (Sound sound : Sound.values()) both.put(sound, Math.hypot(level(sound), share * other.level(sound)));
        return new Vibration(both);
    }

    /** 隔多少格，连最吵的轴承也听不见了。 */
    public static int earshot(double loudest) {
        return loudest <= AUDIBLE ? 0 : (int) Math.ceil(Math.log(AUDIBLE / loudest) / Math.log(PASSED_ON));
    }

    /** 棒子上听得出来的几种，响的在前。 */
    public List<Sound> heard() {
        List<Sound> heard = new ArrayList<>(List.of(Sound.values()));
        heard.removeIf(sound -> level(sound) < AUDIBLE);
        heard.sort(Comparator.comparingDouble((Sound sound) -> -level(sound)));
        return heard;
    }
}
