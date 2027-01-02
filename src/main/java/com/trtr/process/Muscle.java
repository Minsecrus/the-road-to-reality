package com.trtr.process;

/**
 * 人和牲口使得出多大的力，走得多快，吃进去的饭有几成变成了功。摇曲柄、踩踏板、压风箱、摇辘轳、套牲口、推车、拉犁都从这里取数：
 * 同样的活谁来干、用什么干，功一样多，饿得多少只差在手臂和腿的效率上。
 */
public final class Muscle {
    /** 用哪里使劲。把食物变成功的效率：蹬车约两成，摇臂功率计低一截（运动生理学的对照测量，取常见的量级）。 */
    public enum Limb {
        ARMS(0.16), LEGS(0.21);

        final double efficiency;

        Limb(double efficiency) {
            this.efficiency = efficiency;
        }
    }

    /**
     * 一点疲劳值合多少焦食物。一点饱食是五百千卡（和 component.ItemWeights 算食物重量用的是同一条），四点疲劳掉一点饱食；
     * 一天只有二十分钟，所以再按世界的钟折到玩家的一秒上。
     */
    private static final double FOOD_JOULES = 500 * 4184 / 4.0 / Wear.CLOCK;

    /** 一个人一天到晚摇得动、踩得动的功率，W：手摇七十五，脚踩多三成。 */
    public static final double CRANKING = 75, TREADING = 100;

    /** 出 joules 焦的功，累多少（原版的疲劳值）。 */
    public static float exhaustion(double joules, Limb limb) {
        return (float) (joules / limb.efficiency / FOOD_JOULES);
    }

    /** 把 kg 重的东西提上 metres 米，绳轮和辘轳的轴吃掉 1 − efficiency。 */
    public static double hoisting(double kg, double metres, double efficiency) {
        return kg * 9.81 * metres / efficiency;
    }

    /** 人在这个世界里一秒走 4.3 格，真人一秒走一米三：走同样一段路，这里快这么多倍。牲口、车跟着快一样多。 */
    public static final double STRIDE = 4.317 / 1.3;

    /**
     * 拉车推车的。拉得住一整天的力和步子：牲口取联合国粮农组织畜力资料里常用的那张表的中间值，牛慢而有劲，马快，驴小；
     * 人推着走取库仑 1785 年量搬运工、后来各种手册沿用的数，十二公斤力、每秒六七十厘米，合手摇脚踩的那个功率。
     */
    public enum Beast {
        OX(600, 0.67), HORSE(680, 1.1), MULE(530, 0.95), DONKEY(330, 0.75), MAN(120, 0.65);

        /** 长时间拉得出的力，N。 */
        public final double pull;
        /** 拉着走多快，m/s。 */
        public final double pace;

        Beast(double pull, double pace) {
            this.pull = pull;
            this.pace = pace;
        }

        public double watts() {
            return pull * pace;
        }

        /** 实在拖不动的，推一把、别一下，也还能一点一点挪。 */
        private static final double CREEP = 0.05;

        /**
         * 顶着 newtons 的阻力走多快，m/s。劲使得越大走得越慢，一条直线降下来：空着手快一倍，阻力大一倍就站住了。
         * 正中那一点出的功最多，就是拉得住一整天的那个力。
         */
        public double paceAgainst(double newtons) {
            return 2 * pace * Math.max(CREEP, 1 - newtons / (2 * pull));
        }
    }

    private Muscle() {}
}
