package com.trtr.process;

/**
 * 塞在活塞和缸壁之间的那一圈（docs/018 活塞环和填料）。它磨薄了、没弹力了，缸就是镗得再圆也漏：汽、气、水从边上溜过去，
 * 推不动活塞，该烧的煤、该费的劲一点不少。
 *
 * <pre>
 * 皮碗   水压把它撑开贴着缸壁，跟得上一毫米；过七十度就缩、就硬        水泵、鼓风机
 * 麻丝   浸牛油拧成绳盘在槽里，压紧一点又能用一阵，跟得上一毫米半；过一百五十度就焦      瓦特的低压机
 * 铁环   开口的铸铁环自己弹开（Ramsbottom，1854），不怕烫，只跟得上零点一毫米        高压的汽、压缩机、内燃机
 * </pre>
 */
public enum Packing {
    LEATHER(1000, 3000, 0.15e9, 345), HEMP(1500, 2500, 0.15e9, 425), RINGS(100, 300, Wear.pascals(CastIron.HARDNESS), Double.POSITIVE_INFINITY);

    /** 新的时候跟得上缸壁多少不圆；磨到头薄了多少。微米。 */
    public final double follows, limit;
    /** 压痕硬度，Pa。皮和麻浸着牛油，按几个星期到几个月换一回折算：瓦特的机器每天浇牛油，个把月换一次麻。 */
    private final double pascals;
    /** 再热就焦、就缩了。 */
    public final double spoilsK;

    Packing(double follows, double limit, double pascals, double spoilsK) {
        this.follows = follows;
        this.limit = limit;
        this.pascals = pascals;
        this.spoilsK = spoilsK;
    }

    /** 比压和活塞走多快，见 {@link Fits#bore}。 */
    private static final double PRESSED = 0.15e6, SPEED = 1;
    /** 焦了、缩了的，磨得快这么多倍：几十分钟就碎成渣。 */
    private static final double SPOILT = 200;

    /** 额定转速的 ratio 倍转一秒，磨掉几成。dryness 是油膜断了几成：给轴承上的油也淌进缸里。 */
    public double worn(double ratio, double dryness, double kelvin) {
        return Wear.rubbed(Wear.coefficient(false, dryness), pascals, PRESSED, SPEED * ratio, 300) / (limit * 1e-6) * (kelvin > spoilsK ? SPOILT : 1);
    }

    /**
     * 一只活塞干的是什么活。
     *
     * @param flux   缝里每平方米每秒漏过去多少，和 flow 一个单位（kg 或 mol）
     * @param flow   机器每秒正经送多少
     * @param kelvin 填料挨着多热的东西
     * @param sealed 纽科门的机器在活塞上盖一层水，缸差一厘米也封得住；别的是 0
     * @param built  造的时候塞的是哪一种
     */
    public record Duty(double flux, double flow, double kelvin, double sealed, Packing built) {
        /**
         * 还剩几成没漏掉。
         *
         * @param form 缸不圆多少，微米
         * @param worn 填料磨掉了几成：薄下去的先由弹力补上，弹力自己也跟着没了，所以前一半看不出来，后一半越漏越快
         */
        public double kept(double form, Packing packing, double worn) {
            return Fits.kept(form + worn * worn * packing.limit, Math.max(sealed, packing.follows) * (1 - worn), flux, flow);
        }

        public boolean suits(Packing packing) {
            return kelvin <= packing.spoilsK;
        }
    }

    /** 温度 kelvin、压差 atm 个大气压的空气从缝里冲出去，mol/(s·m²)：音速喷口的老公式。一圈里只有压到头的那十分之一时间顶着这么高。 */
    public static double airFlux(double atm, double kelvin) {
        return 0.1 * 0.0404 * (atm + 1) * 101_325 / Math.sqrt(kelvin) / 0.029;
    }
}
