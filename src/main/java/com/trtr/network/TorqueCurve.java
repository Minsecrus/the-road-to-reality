package com.trtr.network;

/**
 * 扭矩随转速的样子：给出转速（rad/s），得到这时的扭矩（N·m，恒为正）。动力源使多大劲、机器吃多大劲，都用它说。
 * 使劲的应当越快越小，吃劲的应当越快越大或者不变；结算时靠这一点找到两边相等的转速。
 */
@FunctionalInterface
public interface TorqueCurve {
    double at(double speed);

    /** 转快转慢都一样重：提重物、往复泵、切削、碾磨、往复的锤和捣杆。 */
    static TorqueCurve steady(double torque) {
        return speed -> torque;
    }

    /** 随转速平方涨：风扇、搅动液体的桨。慢转几乎不吃力。 */
    static TorqueCurve fan(double ratedTorque, double ratedSpeed) {
        return speed -> ratedTorque * speed * speed / (ratedSpeed * ratedSpeed);
    }

    /**
     * 越快越使不上劲的原动机，三点连成两段直线：停着时 stall 倍，额定转速时一倍，到 runaway 倍转速时为零。
     */
    static TorqueCurve prime(double ratedTorque, double ratedSpeed, double stall, double runaway) {
        return speed -> {
            double s = speed / ratedSpeed;
            double share = s < 1 ? stall + (1 - stall) * s : (runaway - s) / (runaway - 1);
            return ratedTorque * Math.max(0, share);
        };
    }

    /** 两条里小的那条：调速器关着的汽门、供不上的电。 */
    default TorqueCurve atMost(TorqueCurve other) {
        return speed -> Math.min(at(speed), other.at(speed));
    }
}
