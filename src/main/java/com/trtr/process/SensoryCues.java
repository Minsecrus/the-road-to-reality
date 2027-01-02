package com.trtr.process;

import java.util.Locale;

/**
 * 感官提示规范（docs/022 二）的数值表：火色与光照、烟的颜色与含义、声音与含义。纯数据，
 * 由 com.trtr.knowledge.Cues 变成粒子与声音。
 */
public final class SensoryCues {
    /** 火色表：温度下限、光照等级、粒子。 */
    public enum Glow {
        NONE(0, 0, "smoke"),
        DARK_RED(800, 4, "smoke"),
        CHERRY(1000, 7, "few_sparks"),
        ORANGE_RED(1150, 10, "sparks"),
        ORANGE_YELLOW(1300, 12, "flame"),
        YELLOW_WHITE(1450, 14, "bright_flame"),
        DAZZLING_WHITE(1650, 15, "white_sparks");

        private final double fromK;
        private final int light;
        private final String particle;

        Glow(double fromK, int light, String particle) {
            this.fromK = fromK;
            this.light = light;
            this.particle = particle;
        }

        public static Glow of(double temperatureK) {
            Glow result = NONE;
            for (Glow glow : values()) {
                if (temperatureK >= glow.fromK) {
                    result = glow;
                }
            }
            return result;
        }

        public double fromK() {
            return fromK;
        }

        public int light() {
            return light;
        }

        public String particle() {
            return particle;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 不发光的时候靠手和水滴分辨冷热。每一档都是随手试得出来的事。 */
    public enum Touch {
        /** 结霜。 */
        FROSTED(0),
        /** 冰手。 */
        COLD(274),
        /** 不冷不热。 */
        MILD(286),
        /** 温手，约四十度。 */
        WARM(303),
        /** 手放不住：五十度往上，皮肤几秒就受不了。 */
        HOT(323),
        /** 冒热气。 */
        STEAMING(345),
        /** 水滴上去滋滋响：过了沸点。 */
        HISSING(374),
        /** 水滴成珠乱跑（莱顿弗罗斯特现象，金属面上约二百度起）；还没发红。 */
        DANCING(470);

        private final double fromK;

        Touch(double fromK) {
            this.fromK = fromK;
        }

        public static Touch of(double temperatureK) {
            Touch result = FROSTED;
            for (Touch touch : values()) if (temperatureK >= touch.fromK) result = touch;
            return result;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 这么热的东西看上去、摸上去怎样，语言键：发红以上是火色，以下是手感。 */
    public static String heatKey(double temperatureK) {
        Glow glow = Glow.of(temperatureK);
        return glow == Glow.NONE ? "sense.trtr.heat." + Touch.of(temperatureK).key() : "fire.trtr." + glow.key();
    }

    public static int fireLight(double temperatureK) {
        return Glow.of(temperatureK).light();
    }

    /** {@link #heatStep} 的最高一档。 */
    public static final int HOTTEST_STEP = Glow.YELLOW_WHITE.ordinal() + 1;

    /** 小炉的炉体看得出多热：0 凉透，空手摸得；1 还烫手，但不发光；2 起照火色一档一档从暗红到黄白。 */
    public static int heatStep(double temperatureK) {
        return temperatureK < ProtectionRules.BARE_HAND_MAX_K ? 0 : Math.min(HOTTEST_STEP, 1 + Glow.of(temperatureK).ordinal());
    }

    /** 这一档发多少光，与 {@link Glow#light()} 相同。 */
    public static int heatLight(int step) {
        return Glow.values()[Math.max(0, step - 1)].light();
    }

    /** 烟：颜色（RGB）、是否贴地、浓度（每次提示的粒子数）。 */
    public enum Smoke {
        /** 水汽：还在脱水，没到火候。 */
        WHITE_LIGHT(0xF2F2F2, false, 6),
        /** 正常燃烧。 */
        GREY(0x8A8A8A, false, 4),
        /** 缺氧，燃料没烧透（还原气氛）。 */
        BLACK_DENSE(0x1C1C1C, false, 10),
        /** 硫在烧；柴堆里是焦油。 */
        YELLOW(0xD9C24A, false, 5),
        /** 砷、锌、铅的氧化物升华（毒）。 */
        WHITE_HEAVY(0xECECE4, true, 8),
        /** NO₂。 */
        BROWN_RED(0x8C3B1E, false, 6),
        /** 氯。 */
        YELLOW_GREEN(0xB5C948, true, 6),
        /** 稀薄的青烟：炭化完成。 */
        THIN_BLUE(0x9DB4D6, false, 1),
        /** 蓝焰：CO 在烧，封土处漏气。 */
        BLUE_FLAME(0x4A7DFF, false, 2);

        private final int rgb;
        private final boolean heavy;
        private final int density;

        Smoke(int rgb, boolean heavy, int density) {
            this.rgb = rgb;
            this.heavy = heavy;
            this.density = density;
        }

        public int rgb() {
            return rgb;
        }

        public boolean heavy() {
            return heavy;
        }

        public int density() {
            return density;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 煤和木头要炉膛热到这里，冒出来的油烟才烧得尽。 */
    public static final double CLEAN_FIRE_K = 950;

    /** 这样烧的火冒什么烟；烧得干净、没有烟是 null。木炭、焦炭里没有油，从头到尾不冒烟。 */
    public static Smoke fireSmoke(double temperatureK, boolean smothered, FurnaceFuel burning) {
        if (burning == null) return null;
        if (burning.wet()) return Smoke.WHITE_LIGHT;
        if (smothered) return Smoke.BLACK_DENSE;
        boolean tarry = burning.wood() || burning.made().amountOf(com.trtr.chem.TRTRSubstances.HYDROGEN) > 1;
        return tarry && temperatureK < CLEAN_FIRE_K ? Smoke.GREY : null;
    }

    /** 声音提示及其含义。 */
    public enum Sound {
        /** 木柴含水。 */
        CRACKLE,
        /** 抽风良好。 */
        ROAR,
        /** 水接触热物。 */
        HISS,
        /** 转炉碳期。 */
        BOIL,
        /** 敲击：烧透、致密。 */
        RING_CLEAR,
        /** 敲击：生烧、有气孔。 */
        RING_DULL,
        /** 顶板将塌。 */
        CREAK,
        /** 气体泄漏。 */
        LEAK,
        /** 汽管里积了水，汽推着它撞。 */
        HAMMER
    }

    /**
     * 柴堆烧炭看烟：白烟（脱水）→ 黄烟（焦油）→ 青烟变稀薄（炭化完成）。
     * step 是已烧完的步数，steps 是总步数。
     */
    public static Smoke heapSmoke(int step, int steps) {
        if (steps <= 0) {
            return Smoke.THIN_BLUE;
        }
        double progress = (double) Math.max(0, step) / steps;
        if (progress < 0.375) {
            return Smoke.WHITE_LIGHT;
        }
        return progress < 0.75 ? Smoke.YELLOW : Smoke.THIN_BLUE;
    }

    /** 柴堆此刻的声音：还在脱水时噼啪，之后安静。 */
    public static Sound heapSound(int step, int steps) {
        return heapSmoke(step, steps) == Smoke.WHITE_LIGHT ? Sound.CRACKLE : null;
    }

    private SensoryCues() {}
}
