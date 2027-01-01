package com.trtr.process;

/**
 * 一团陶泥的料性（docs/012 陶）：什么黏土，掺什么，掺多少；做成坯以后再加上壁是怎么成形的。收缩、开裂、耐冷热、渗水都从这里算。
 *
 * <pre>
 * 掺得少  泥黏，好拉坯，烧出来密实不渗水；可是缩得厉害，一干就裂，也怕急冷急热
 * 掺得多  缩得少，不裂，耐冷热；可是渗水，拉不起坯，再多就捏不拢
 * </pre>
 *
 * 没有哪一种配比样样都好，所以坩埚、陶范用瘦泥，装水的罐子用肥泥。
 *
 * @param temper 掺料占体积的百分数
 */
public record ClayBody(Clay clay, Temper kind, int temper, Wall wall) {
    /** 从前唯一的那种陶泥：三份河泥一份沙，手捏。没有记录的都按它算。 */
    public static final ClayBody USUAL = new ClayBody(Clay.RIVER, Temper.SAND, 25, Wall.COILED);

    /**
     * shrink 纯泥从湿坯到烧成缩多少，%；quartz 自带的细石英占几成；hotter 比河泥要多烧多少度；lasting 坩埚经得起几倍的冷热（助熔的铁和碱少，高温下不发软）。
     */
    public enum Clay {
        /** 河边、水下的冲积黏土：细、黏，含铁，烧成红色。一般的塑性黏土干缩加烧缩 8～10%。 */
        RIVER(9, 0.2, 0, 1, 0xB5603C),
        /** 煤层底下的耐火黏土：碱和铁早被淋走，要更高的火，烧成浅黄，经得起高温。 */
        FIRE(7, 0.1, 100, 1.5, 0xD9C08E);

        public final double shrink, quartz, hotter, lasting;
        /** 烧成以后的颜色。 */
        public final int color;

        Clay(double shrink, double quartz, double hotter, double lasting, int color) {
            this.shrink = shrink;
            this.quartz = quartz;
            this.hotter = hotter;
            this.lasting = lasting;
            this.color = color;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 掺料。toughness 掺同样多，耐冷热是石英砂的几倍：石英在 846 K 晶型一转就胀百分之零点几，自己先把坯撑出细缝；
     * 熟料、碎陶和坯体一起胀缩，裂缝走到它那里就停住。
     */
    public enum Temper {
        SAND(1), FLINT(0.9), GROG(1.6);

        public final double toughness;

        Temper(double toughness) {
            this.toughness = toughness;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 怎么成的形。stretch 坯体经得起多少收缩，%：壁匀的各处一起缩，扯不裂；clay 用料；thickness 壁厚，都拿手捏的当 1。
     */
    public enum Wall {
        /** 手捏、盘泥条：壁厚，厚薄不匀，多大的器形都做得出。 */
        COILED(5.5, 1),
        /** 陶轮上拉出来的：壁薄而匀，省泥，干得快；大缸拉不动，瘦泥拉不起来。 */
        THROWN(7, 0.5);

        public final double stretch, thickness;

        Wall(double stretch, double thickness) {
            this.stretch = stretch;
            this.thickness = thickness;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public ClayBody {
        temper = Math.clamp(temper, 0, 90);
    }

    public ClayBody withWall(Wall made) {
        return new ClayBody(clay, kind, temper, made);
    }

    private double share() {
        return temper / 100.0;
    }

    /** 从湿坯到烧成，长度缩多少，%。掺料自己不缩，还彼此顶着：占到六成就顶死了。 */
    public double shrinkage() {
        return clay.shrink * Math.max(0, 1 - share() / 0.6);
    }

    /** 掺料超过这么多，泥就捏不拢了。 */
    public static final double LEAN = 0.45;
    /** 拉坯的泥最多掺这么多，再多一提就撕开。 */
    public static final double THROWABLE = 0.3;

    /** 一件坯从晾干到烧成，裂掉的机会。收缩超过坯体扯得开的就裂；太瘦的泥本来就没粘住。 */
    public double cracks() {
        double torn = (shrinkage() - wall.stretch) / 4, crumbled = (share() - LEAN) / 0.15;
        return Math.clamp(Math.max(torn, crumbled), 0, 1);
    }

    /** 拉得起坯。 */
    public boolean throwable() {
        return share() <= THROWABLE + 1e-9;
    }

    /** 同样的急冷急热，经得起几回，拿 {@link #USUAL} 当 1。掺料多，裂缝走不远；薄壁里外差得少，可坩埚壁薄了先烧穿，见 {@link #heats}。 */
    public double toughness() {
        return (0.3 + 0.7 * kind.toughness * share() / 0.25) * clay.lasting;
    }

    /** 用这种泥做的坩埚受得住几次冷热；usual 是从前那种泥的。薄壁的坩埚给熔渣蚀穿得快。 */
    public int heats(int usual) {
        return Math.max(1, (int) Math.round(usual * toughness() * Math.sqrt(wall.thickness)));
    }

    /** 陶范能浇几次。 */
    public int casts(int usual) {
        return Math.max(1, (int) Math.round(usual * toughness()));
    }

    /** 渗水是 {@link #USUAL} 的几倍：掺料四周总有一圈细缝，缝连起来水就走得通；壁薄的路短。 */
    public double seepage() {
        return Math.pow(4, (share() - 0.25) / 0.15) / wall.thickness;
    }

    /** 干透要多少秒，平原上平均的天气。真实的是几天；这里压缩得更多，为的是不叫人干等：够去劈一趟柴。 */
    public double dryingSeconds() {
        return 240 * wall.thickness * (1 - share());
    }

    /**
     * 还带着 wetness（0～1）的水就进了火，炸掉的机会。水在坯里烧成汽，出不来就把坯崩开；掺料多的透气，薄壁的出得快。
     */
    public double bursts(double wetness) {
        return Math.clamp(wetness * (1 - share()) * wall.thickness * 1.2, 0, 1);
    }

    /** 比河泥要多烧多少度。 */
    public double hotter() {
        return clay.hotter;
    }

    /** 两团泥揉到一起：各占 weight 和 1 − weight。黏土、掺料以多的那团为准。 */
    public ClayBody kneadedWith(ClayBody other, double weight) {
        ClayBody more = weight >= 0.5 ? this : other;
        return new ClayBody(more.clay, more.kind, (int) Math.round(temper * weight + other.temper * (1 - weight)), more.wall);
    }
}
