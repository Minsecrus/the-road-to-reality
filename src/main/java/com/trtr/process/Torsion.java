package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

/**
 * 一串轮子套在一根会扭的轴上（docs/018 轴系共振）。轮子有惯量，轴有弹性，所以整串东西扭起来有自己的快慢；活塞一下一下地推，
 * 推的快慢正好合上它，越扭越大，轴、齿、销都要多挨几倍的劲。这就是临界转速。
 *
 * <pre>
 * 每秒推几下 = 转速 × 一转推几下      蒸汽机双作用一转两下，四冲程单缸两转一下
 * 自己的快慢 = √(轴有多硬 ÷ 轮子有多重)
 * </pre>
 *
 * 部件连成一棵树，父在前、子在后。转得快慢不同的几段，先折到同一份转速上：惯量、硬度乘转速比的平方，扭矩乘转速比。
 */
public final class Torsion {
    private final int[] parent;
    private final double[] inertia, stiffness, loss;

    /**
     * @param parent    每个部件套在哪个部件后面；头一个是 −1，别的都比自己小
     * @param inertia   转动惯量，kg·m²
     * @param stiffness 它和父部件之间那段轴扭过一弧度要多大劲，N·m
     * @param loss      那段轴来回扭一次，把弹性势能的几成变成热（除以 2π，即损耗因子）
     */
    public Torsion(int[] parent, double[] inertia, double[] stiffness, double[] loss) {
        this.parent = parent;
        this.inertia = inertia;
        this.stiffness = stiffness;
        this.loss = loss;
    }

    /**
     * 有人一下一下地推时，扭成什么样。
     *
     * @param rate   每个部件在匀速之上来回多快，rad/s 峰值
     * @param torque 它和父部件之间那段轴里来回的扭矩，N·m 峰值
     * @param growth 扭得起来、停得下来有多快，1/s：阻尼小的越扭越大要好几秒，所以快快地越过去不要紧
     */
    public record Sway(double[] rate, double[] torque, double growth) {}

    /**
     * @param pushes  每秒推过几弧度：转速 × 一转几下
     * @param at      谁在推
     * @param push    推的劲比平均多、比平均少的那一份，N·m
     * @param viscous 每个部件转快一点就多吃多少劲，N·m·s：发电机、风扇、轴承里的油都把来回的那一份吃掉
     */
    public Sway sway(double pushes, int at, double push, double[] viscous) {
        int count = parent.length;
        double[] re = new double[count], im = new double[count], forceRe = new double[count], forceIm = new double[count];
        for (int i = 0; i < count; i++) {
            re[i] += -pushes * pushes * inertia[i];
            im[i] += pushes * viscous[i];
            if (parent[i] < 0) continue;
            re[i] += stiffness[i];
            im[i] += stiffness[i] * loss[i];
            re[parent[i]] += stiffness[i];
            im[parent[i]] += stiffness[i] * loss[i];
        }
        forceRe[at] = push;
        for (int i = count - 1; i > 0; i--) { // from the tips to the root: every branch is replaced by what it asks of its parent
            double kr = stiffness[i], ki = kr * loss[i], size = re[i] * re[i] + im[i] * im[i];
            double squareRe = kr * kr - ki * ki, squareIm = 2 * kr * ki;
            re[parent[i]] -= (squareRe * re[i] + squareIm * im[i]) / size;
            im[parent[i]] -= (squareIm * re[i] - squareRe * im[i]) / size;
            double passedRe = kr * forceRe[i] - ki * forceIm[i], passedIm = kr * forceIm[i] + ki * forceRe[i];
            forceRe[parent[i]] += (passedRe * re[i] + passedIm * im[i]) / size;
            forceIm[parent[i]] += (passedIm * re[i] - passedRe * im[i]) / size;
        }
        double[] angleRe = new double[count], angleIm = new double[count], rate = new double[count], torque = new double[count];
        double moving = 0, lost = 0;
        for (int i = 0; i < count; i++) {
            double fr = forceRe[i], fi = forceIm[i];
            if (parent[i] >= 0) {
                double kr = stiffness[i], ki = kr * loss[i];
                fr += kr * angleRe[parent[i]] - ki * angleIm[parent[i]];
                fi += kr * angleIm[parent[i]] + ki * angleRe[parent[i]];
            }
            double size = re[i] * re[i] + im[i] * im[i];
            angleRe[i] = (fr * re[i] + fi * im[i]) / size;
            angleIm[i] = (fi * re[i] - fr * im[i]) / size;
            rate[i] = pushes * Math.hypot(angleRe[i], angleIm[i]);
            moving += inertia[i] * rate[i] * rate[i];
            lost += viscous[i] * rate[i] * rate[i];
            if (parent[i] < 0) continue;
            double wound = Math.hypot(angleRe[i] - angleRe[parent[i]], angleIm[i] - angleIm[parent[i]]);
            torque[i] = stiffness[i] * wound;
            lost += stiffness[i] * loss[i] * pushes * wound * wound;
        }
        return new Sway(rate, torque, moving <= 0 ? 0 : lost / (2 * moving));
    }

    /** 整串轮子自己扭起来有多快，rad/s，慢的在前，到 top 为止。不算阻尼；整根轴一起转的那一种不算。 */
    public List<Double> natural(double top) {
        List<Double> found = new ArrayList<>();
        int below = slower(top);
        for (int which = 2; which <= below; which++) {
            double low = 0, high = top;
            for (int halving = 0; halving < 50; halving++) {
                double middle = (low + high) / 2;
                if (slower(middle) >= which) high = middle;
                else low = middle;
            }
            found.add(high);
        }
        return found;
    }

    /** 有几种扭法比 pushes 慢，连整根一起转的那一种（静止的）也在内：消元时有几个负的主元（Sylvester 惯性定理）。 */
    private int slower(double pushes) {
        double[] pivot = new double[parent.length];
        int negative = 0;
        for (int i = 0; i < pivot.length; i++) {
            pivot[i] += -pushes * pushes * inertia[i];
            if (parent[i] < 0) continue;
            pivot[i] += stiffness[i];
            pivot[parent[i]] += stiffness[i];
        }
        for (int i = pivot.length - 1; i >= 0; i--) {
            if (pivot[i] == 0) pivot[i] = 1e-12;
            if (pivot[i] < 0) negative++;
            if (parent[i] >= 0) pivot[parent[i]] -= stiffness[i] * stiffness[i] / pivot[i];
        }
        return negative;
    }

    /**
     * 活塞推一下的那股劲，拆成一转 order 下的正弦，占平均扭矩的几倍。一下推半转，像半个正弦；两下之间空着的越长，越不匀。
     * 半个正弦的傅里叶级数就是这个式子，几冲程、单作用双作用都合用，差只差在一转里有哪几档：
     * 四冲程单缸 ½、1、1½、2……，单作用 1、2、4……，双作用 2、4、6……
     */
    public static double unevenness(double order) {
        return Math.abs(order - 1) < 1e-9 ? Math.PI / 2 : 2 * Math.abs(Math.cos(order * Math.PI / 2)) / Math.abs(1 - order * order);
    }

    /** 各种机器一转推几下；高的几档小得看不出来，数到这里为止。 */
    public static final double[] STEADY = {}, FOUR_STROKE = {0.5, 1, 1.5, 2, 2.5}, SINGLE_ACTING = {1, 2, 4}, DOUBLE_ACTING = {2, 4, 6},
            TWO_CRANKS = {4, 8};
}
