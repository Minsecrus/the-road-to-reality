package com.trtr.process;

/**
 * 绕组和电缆的绝缘：潮了会漏，老了会漏，又潮又老就击穿。纯规则，一台机器、一格电缆各带一份。
 *
 * <p>三样东西一直在变：潮到几成、老到几成、绕组比周围热多少。棉纱、漆布、橡胶这些东西吸着空气里的水，
 * 机器开着自己是热的，潮气进不去；停上一阵，尤其停在返潮的地方，就不一样了。老化只进不退，热十度快一倍。
 *
 * <p>算的是两件事：对地的绝缘电阻（摇表量的就是它，漏多少电也由它定），和还扛得住多高的电压。
 */
public final class Insulation {
    /** 造成什么样的。 */
    public enum Kind {
        /** 电机和变压器的绕组：纱包线、漆布、纸，A 级绝缘。 */
        WINDING(1e9, 65, 600, true, 0, 0, true),
        /** 天然胶、丁钠胶的皮：晒着太阳，双键被臭氧一处处剪断，几年就裂。 */
        RUBBER(1e10, 40, 600, false, 1, 0, false),
        /** 聚乙烯、聚氯乙烯：链上没有双键，不怕晒，也不吸水。 */
        PLASTIC(1e10, 40, 600, false, 0, 0, false),
        /** 瓷灯座、仪表柜里的胶木接线板：不吸水也不老，淋湿了表面上爬过去一点。户外的灯多了，一下雨漏电继电器就跳。 */
        FITTING(1e10, 20, 600, false, 0, 5, false),
        /** 电解槽架在瓷砖、玻璃砖上，四周总溅着电解液，干着也只有一兆欧上下；淋了雨再少两个数量级。 */
        CELL(1e6, 20, 600, false, 0, 2, false),
        /** 电炉的炉衬、氧化镁粉里的电热丝：停久了的凉炉子吸着潮，头一次通电漏得厉害，烧一阵自己就干了。烧不穿，本来就是耐火的。 */
        HEATER(1e8, 300, 900, true, 0, 0, false);

        /** 新的、干的、二十度时的绝缘电阻，Ω。新的小电机摇出来几百到几千兆欧。 */
        final double ohms;
        /** 满载时比周围热多少，K。A 级绝缘的电机按六十五度设计；电缆皮里外差约四十度。 */
        final double rise;
        /** 热起来、凉下去的快慢，s。十千瓦上下的电机十到二十分钟。 */
        final double warms;
        /** 吸水的料，潮气进得到里面去；不吸水的只有皮裂了、外面湿着才漏。 */
        final boolean soaks;
        /** 晒着露天老得有多快，一天里按 {@link #SUN_LIFE} 算；0 是不怕晒。 */
        final double sun;
        /** 外面湿着的时候，表面上少几个数量级。 */
        final double surface;
        /** 扛不住会击穿；别的只漏，不穿。 */
        final boolean breaks;

        Kind(double ohms, double rise, double warms, boolean soaks, double sun, double surface, boolean breaks) {
            this.ohms = ohms;
            this.rise = rise;
            this.warms = warms;
            this.soaks = soaks;
            this.sun = sun;
            this.surface = surface;
            this.breaks = breaks;
        }

        public boolean breaks() {
            return breaks;
        }
    }

    /**
     * 此刻周围怎么样。
     *
     * @param wet      雨淋着，或者泡在水里
     * @param humidity 相对湿度 0～1
     * @param open     头顶是天
     */
    public record Air(boolean wet, double humidity, boolean open) {}

    /** 淋着雨潮透的快慢，s。真的开启式电机一场大雨就进水；五分钟是为玩取的。 */
    private static final double SOAK = 300;
    /** 在返潮的空气里吸潮的快慢，s；绕组每热十度，水汽压翻一倍，也就快一倍，方向是往外赶。 */
    private static final double BREATHE = 3600;
    /** 空气湿到这个份上，棉和纸里的水才连成片（纤维素的吸湿曲线在六成以上陡起来）；饱和时潮到这么多。 */
    private static final double DRY_AIR = 0.6, MUGGY = 0.6;
    /** 潮透了绝缘电阻少几个数量级，老透了再少几个。进过水的绕组摇出来几千到几万欧。 */
    private static final double WET_DECADES = 5, AGED_DECADES = 3, CRACKED_DECADES = 7;
    /** A 级绝缘在一百零五度上的寿命，s：IEEE 1 按两万小时定级。 */
    private static final double CLASS_LIFE = 20_000 * 3600.0, CLASS_RISE = 65 + 20;
    /** 橡胶皮晒着太阳裂透要这么久，s：游戏里七十二天。真的露天一两年，为玩取短；屋里慢十倍。 */
    private static final double SUN_LIFE = 72 * 1200.0, SHADE = 0.1;
    /** 出厂要加两倍额定电压再加一千伏试一分钟（IEC 60034-1），没击穿才算好。潮和老各吃掉其中多少。 */
    private static final double TEST_VOLTS = 1000, AGED_LOSES = 0.9, DAMP_LOSES = 0.7;

    /** 坏到什么地步。 */
    public enum Damage {
        NONE,
        /** 击穿了一点：铜贴着铁，烘干也没用。 */
        PUNCTURED,
        /** 短路没人切断，整只绕组烧成了炭，里面也断了。 */
        BURNT
    }

    private final Kind kind;
    private double damp, aged, warmth;
    private Damage damage = Damage.NONE;

    public Insulation(Kind kind) {
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public double damp() {
        return damp;
    }

    public double aged() {
        return aged;
    }

    public double warmth() {
        return warmth;
    }

    /** 击穿过就要重绕。 */
    public Damage damage() {
        return damage;
    }

    public boolean sound() {
        return damage == Damage.NONE;
    }

    /**
     * 过了 seconds 秒，这段时间里电流一直是额定的 load 倍。隔多久问一次都行：几样都按指数趋近，绕组的温度还没稳下来时才分几步走。
     * 转不动的电动机没有自己的风，load 由机器自己折算。
     */
    public void pass(double seconds, double load, Air air) {
        double target = kind.rise * load * load, step = kind.warms / 4;
        while (seconds > step && Math.abs(target - warmth) > 1) {
            once(step, target, air);
            seconds -= step;
        }
        if (seconds > 0) once(seconds, target, air);
    }

    private void once(double seconds, double target, Air air) {
        double before = warmth;
        warmth = near(before, target, seconds / kind.warms);
        double hot = (before + warmth) / 2;
        if (kind.soaks) {
            // The air against a warm winding is the same air with its relative humidity halved for every ten kelvin.
            double pace = Math.pow(2, hot / 10), felt = air.humidity / pace;
            double rests = Math.max(0, (felt - DRY_AIR) / (1 - DRY_AIR)) * MUGGY;
            damp = air.wet ? near(damp, 1, seconds / SOAK) : near(damp, rests, seconds * pace / BREATHE);
        } else {
            damp = air.wet ? 1 : 0;
        }
        double life = kind.breaks ? seconds / CLASS_LIFE * Math.pow(2, (hot - CLASS_RISE) / 10) : 0;
        if (kind.sun > 0) life += seconds / SUN_LIFE * kind.sun * (air.open ? 1 : SHADE) * Math.pow(2, hot / 10);
        aged = Math.min(1, aged + life);
    }

    private static double near(double from, double to, double constants) {
        return to + (from - to) * Math.exp(-constants);
    }

    /** 对地的绝缘电阻，Ω。绕组热着的时候也低，每十度减半，所以摇表要等凉了再摇。 */
    public double ohms() {
        if (damage == Damage.PUNCTURED) return 1;
        if (damage == Damage.BURNT) return kind.ohms * Math.pow(10, -damp * WET_DECADES);
        double decades = kind.soaks ? damp * WET_DECADES + aged * AGED_DECADES : damp * (aged * CRACKED_DECADES + kind.surface);
        return kind.ohms * Math.pow(10, -decades) * Math.pow(2, -Math.min(warmth, 65) / 10);
    }

    /** 皮裂到露出铜来：和裸线一样碰不得。 */
    public boolean bare() {
        return kind.sun > 0 && aged > 0.7;
    }

    /** 在这个电压下还站得住。不吸水的皮厚，这里用到的电压击不穿它。 */
    public boolean holds(double volts) {
        return damage != Damage.PUNCTURED && (damage == Damage.BURNT || !kind.breaks || volts <= (2 * volts + TEST_VOLTS) * (1 - AGED_LOSES * aged) * (1 - DAMP_LOSES * damp));
    }

    /** 击穿了；cleared 是保护当场切断了，没切断的一直烧到烧断为止。 */
    public void breakDown(boolean cleared) {
        damage = cleared ? Damage.PUNCTURED : Damage.BURNT;
    }

    /** 重绕：绝缘是新的。 */
    public void rewind() {
        restore(0, 0, 0, Damage.NONE);
    }

    public void restore(double damp, double aged, double warmth, Damage damage) {
        this.damp = Math.clamp(damp, 0, 1);
        this.aged = Math.clamp(aged, 0, 1);
        this.warmth = Math.max(0, warmth);
        this.damage = damage;
    }

    // ---- 人

    /** 人站在地上，从手到脚约一千欧（IEC 60479）。 */
    public static final double BODY_OHMS = 1000;

    /**
     * 摸着外壳时流过人的电流，A。外壳通过绝缘电阻挂在电压上；接了地，地线和人并着，电走地线。
     *
     * @param earthOhms 接地电阻；没接地是无穷大
     */
    public static double touch(double volts, double insulationOhms, double earthOhms) {
        double ground = Double.isInfinite(earthOhms) ? BODY_OHMS : BODY_OHMS * earthOhms / (BODY_OHMS + earthOhms);
        return volts * ground / (insulationOhms + ground) / BODY_OHMS;
    }

    /** 挨这么大的电流受多重的伤，半颗心：半毫安以下没感觉，十毫安以下只是麻，再大手就松不开了，零点三安要命。 */
    public static float hurt(double amperes) {
        return amperes < 0.01 ? 0 : (float) Math.min(20, 2 + 12 * Math.log10(amperes / 0.01));
    }

    public static boolean felt(double amperes) {
        return amperes >= 0.0005;
    }
}
