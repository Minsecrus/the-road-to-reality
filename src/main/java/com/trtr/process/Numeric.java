package com.trtr.process;

/**
 * 数控机床的刀尖和程序里写的差多少，微米（直径上算，正的是多留了料）。1952 年麻省理工那台三坐标铣床起，
 * 伺服电机拿丝杠一格一格数着走，不停下来量，所以：
 *
 * <pre>
 * 省掉的：每件停车量尺寸的工夫，操作的人怕切过头多留的那点料；件件一样
 * 多出来的：它不知道刀尖真在哪里，差多少就件件差多少
 *   对刀差   换一把刀，刀尖伸出来多少和上一把不一样。拿手夹上去差十几丝，对过一次只差量具那么多
 *   零点差   断了电，数到哪里就忘了；回一次零（碰行程开关）又找回来
 *   磨钝     刀尖越磨越秃，往后退，切下来的越来越少
 *   丝杠差   螺距不匀原样传到零件上；量过一遍记下来，就补得回去
 * </pre>
 *
 * 加工完拿千分尺量一件，多了多少就往回拨多少（刀补）。
 */
public final class Numeric {
    /** 同一处来回定位几次，落点散开这么多：六十年代的数控机床写着万分之五英寸。 */
    public static final double REPEAT = 12;
    /** 刀具寿命按后刀面磨出 0.3 mm 算（ISO 3685），后角六度，刀尖退回去 0.3 × tan 6°，直径上两倍。 */
    public static final double WORN_BACK = 2 * 300 * Math.tan(Math.toRadians(6));
    /** 行程开关每次断开的位置差这么多。 */
    public static final double HOMED = 10;
    /** 不知道零点在哪里：停电的时候走到哪里，就差到哪里，几毫米。 */
    public static final double ASTRAY = 4000;
    /** 差出一次吃刀的量，快走的刀就直接撞在料上。 */
    public static final double CRASH = 2000;
    /** 刀补拨轮的范围。 */
    public static final double WHEEL = 500;
    /** 一条纸带过这么多遍读带头就靠不住了；聚酯薄膜的带子能过几千遍。 */
    public static final double TAPE_LIFE = 400;

    private double seat, axis, offset, cut, dullThen, pitch = Double.NaN;
    private boolean touched, homed;

    /** 换了刀：新刀伸出来多少不知道，手夹的差一把卡钳看得出的那么多。luck 是标准正态分布里抽的。 */
    public void toolChanged(double dull, double luck) {
        seat = MachineTools.Measuring.CALLIPERS.error() * luck;
        touched = false;
        cut = 0;
        dullThen = dull;
    }

    /** 对刀：拿量具碰一下，差多少就是量具的误差。刀补跟着归零。 */
    public void touch(MachineTools.Measuring with, double dull, double luck) {
        seat = with.error() * luck;
        touched = true;
        offset = 0;
        cut = 0;
        dullThen = dull;
    }

    /** 断电，又没有东西替它记着。luck 取 −1～1。 */
    public void lost(double luck) {
        axis = ASTRAY * luck;
        homed = false;
        pitch = Double.NaN;
    }

    public void home(double luck) {
        axis = HOMED * luck;
        homed = true;
    }

    public boolean homed() {
        return homed;
    }

    public boolean touched() {
        return touched;
    }

    public double offset() {
        return offset;
    }

    public void dial(double microns) {
        offset = Math.clamp(Math.rint(microns / 5) * 5, -WHEEL, WHEEL);
    }

    /** 把丝杠量一遍记下来，以后按这张表补。 */
    public void survey(double screwForm, double luck) {
        pitch = Math.max(0, screwForm + MachineTools.Measuring.MICROMETER.error() * luck);
    }

    public boolean surveyed() {
        return !Double.isNaN(pitch);
    }

    /** 补过以后，丝杠还剩多少误差传下去：量过以后又磨松的那些，和量的时候自己的误差。 */
    public double screw(double form) {
        return surveyed() ? Math.hypot(form - pitch, MachineTools.Measuring.MICROMETER.error()) : form;
    }

    /** 切了一秒。 */
    public void second() {
        cut++;
    }

    /** 照这样走下去会不会撞刀：空走一遍看的就是这个。 */
    public boolean crashes() {
        return Math.abs(seat + axis + offset) > CRASH;
    }

    /**
     * 下一件留多少料。
     *
     * @param dull        刀刃此刻钝了几成
     * @param compensates 有寄存器记着切了多久，按一把淬过火的刀该钝多少替它补；刀软、本来就钝的，补得就不对
     */
    public double spare(double dull, boolean compensates, double luck) {
        double worn = WORN_BACK * (dull - dullThen), guessed = compensates ? WORN_BACK * Math.min(1, cut / Wear.EDGE_SECONDS) : 0;
        return seat + axis + offset + worn - guessed + REPEAT * Math.clamp(luck, -2, 2);
    }

    /**
     * 归到同一批的尺寸：相差不到它自己散开的那么多的，分开记没有意思，千分尺上也就一两格。不归拢，件件都差一两个微米，没有两件叠得到一起。
     */
    public static double lot(double spare) {
        double step = com.trtr.measure.Gauges.nice(2 * REPEAT);
        return Math.round(spare / step) * step;
    }

    /** 过了 passes 遍的纸带，这一遍读错的机会。带上有校验孔，读错了它知道，停下来，不会切错。 */
    public static double misreads(int passes) {
        return Math.min(1, 0.5 * Math.pow(passes / TAPE_LIFE, 6));
    }

    /** 存档用的八个数。 */
    public double[] save() {
        return new double[] {seat, axis, offset, cut, dullThen, pitch, touched ? 1 : 0, homed ? 1 : 0};
    }

    public void restore(double[] saved) {
        if (saved.length < 8) return;
        seat = saved[0];
        axis = saved[1];
        offset = saved[2];
        cut = saved[3];
        dullThen = saved[4];
        pitch = saved[5];
        touched = saved[6] > 0;
        homed = saved[7] > 0;
    }
}
