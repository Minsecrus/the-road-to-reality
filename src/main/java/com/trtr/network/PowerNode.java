package com.trtr.network;

import com.trtr.process.Shafting;

/**
 * 机械网络的节点（docs/018 机械动力）。咬死在一起的节点是一根轴：只有一份转速，各节点按齿比转。
 * 动力源给出随转速变的扭矩，机器给出随转速变的阻力矩，转动件都有惯量；每秒结算出这一秒的转速，
 * 写回每个节点（{@link #spin}），再调用一次 {@link #settled}，端点在里面干一秒的活。
 */
public interface PowerNode {
    /** 此刻的转速，rad/s。转动的能量就存在这里，所以要存档。 */
    double speed();

    /** 转到哪儿了，rad，从来不折回；同一根轴上的部件按齿比同拍。 */
    default double angle() {
        return 0;
    }

    /** 结算写回转速，和这一秒末转到的角度。 */
    void spin(double speed, double angle);

    /** 这一秒它使多大劲；没有力可出返回 null。每次结算只问一次，可以在里面看世界。 */
    default TorqueCurve drive() {
        return null;
    }

    /** 此刻手上这点活，按额定转速干要多少功率，瓦；没活干报 0。每次结算只问一次。 */
    default double demandWatts() {
        return 0;
    }

    /** 额定转速，rad/s。 */
    default double ratedSpeed() {
        return Shafting.LINE;
    }

    /**
     * 手上这点活的阻力矩；没活干返回 null。默认是每件活的功一定，转快转慢一样重，大小由 {@link #demandWatts} 和额定转速算出。
     * 慢转反而更省力的（风扇、发电机）覆写它。每次结算只问一次。
     */
    default TorqueCurve resistance() {
        double watts = demandWatts();
        return watts > 0 ? TorqueCurve.work(watts / ratedSpeed(), ratedSpeed(), Shafting.USEFUL_OVERSPEED) : null;
    }

    /** 停着时要比转着时多费几倍的劲才动得起来。 */
    default double breakaway() {
        return Shafting.BREAKAWAY;
    }

    /** 轴承的摩擦扭矩，N·m：转起来就有，和带不带活无关。 */
    default double drag() {
        return Shafting.MACHINE_DRAG;
    }

    /** 功率经过这个部件损失的比例：齿轮啮合、皮带弯折。 */
    default double loss() {
        return 0;
    }

    /** 转动惯量，kg·m²，对自己这根轴算；必须大于零，而且不随工况变。 */
    default double inertia() {
        return Shafting.MACHINE_INERTIA;
    }

    // ---- 扭来扭去（ShaftSway、process.Torsion）

    /** 它那一段轴扭过一弧度要多大劲，N·m。 */
    default double stiffness() {
        return Shafting.IRON_SHAFT_STIFFNESS;
    }

    /** 那一段来回扭一次，弹性的几成变成热（损耗因子）。 */
    default double twistLoss() {
        return Shafting.IRON_LOSS;
    }

    /** 它的劲不是匀着来的：一转推几下（{@link com.trtr.process.Torsion#unevenness}）。匀着转的是空的。 */
    default double[] pulses() {
        return com.trtr.process.Torsion.STEADY;
    }

    /** 这一秒它在匀速之上来回扭得多快（rad/s 峰值），两边的轴里来回的扭矩多大（N·m 峰值）。没扭的时候不一定告诉。 */
    default void swayed(double rate, double torque) {
    }

    /** 皮带有多长一段悬空，米。 */
    default double beltSpan() {
        return 1;
    }

    /** 皮带绕在这只轮上的半径，米。 */
    default double beltRadius() {
        return Shafting.coneRadius(Shafting.MIDDLE_STEP);
    }

    /** 挂着的这条皮带拉得动多少，N。 */
    default double beltPull() {
        return Shafting.LEATHER_BELT_PULL;
    }

    /** 皮带跑了一秒：带速差 slip（米每秒，正的是这头快），磨出 heatWatts 的热；slipping 是丢速超过了弹性滑动。 */
    default void beltRan(double slip, double heatWatts, boolean slipping) {
    }

    /** 这一秒的结果。 */
    default void settled(PowerSettlement.Result result) {
    }
}
