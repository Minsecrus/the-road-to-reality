package com.trtr.network;

/**
 * 扭矩随转速的样子：给出转速（rad/s），得到这时的扭矩（N·m）。动力源使多大劲、机器吃多大劲，都用它说，都是正的；
 * 动力源给出负数，是断了油汽的机器反过来拖着轴。使劲的应当越快越小，吃劲的应当越快越大或者不变；
 * 结算时靠这一点找到两边相等的转速。
 */
@FunctionalInterface
public interface TorqueCurve {
    double at(double speed);

    /** 转快转慢都一样重。 */
    static TorqueCurve steady(double torque) {
        return speed -> torque;
    }

    /**
     * 一件活要多少功是定的：提重物、往复泵、切削、碾磨、锤和捣杆。转快转慢一样重；快过 most 倍额定转速，
     * 料来不及喂、锤来不及落，一秒干的活不再多，每转摊到的劲就小了。
     */
    static TorqueCurve work(double ratedTorque, double ratedSpeed, double most) {
        return speed -> ratedTorque * Math.min(1, most * ratedSpeed / speed);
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

    /** 重物往下放：劲由重量定，快慢都一样大；快过额定转速，闸就一点点抱紧，到 1.25 倍时全抱住，多出来的磨成热。 */
    static TorqueCurve lowered(double torque, double ratedSpeed) {
        double most = com.trtr.process.Shafting.USEFUL_OVERSPEED;
        return speed -> torque * Math.clamp((most - speed / ratedSpeed) / (most - 1), 0, 1);
    }

    /** 两条里小的那条：调速器关着的汽门、供不上的电。 */
    default TorqueCurve atMost(TorqueCurve other) {
        return speed -> Math.min(at(speed), other.at(speed));
    }
}
