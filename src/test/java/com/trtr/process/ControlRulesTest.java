package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.ControlRules.State;
import org.junit.jupiter.api.Test;

/**
 * docs/052：比例积分调节的三件事，都是看不见的，坏了也不报错，所以在这里守住。
 * 一阶被控对象：开度 u 把温度往 hot 拉，关着就往环境落，和容器、炉子里的一步一样。
 */
class ControlRulesTest {
    private static final double SPAN = 1200, AMBIENT = 293, HOT = 1493;

    /** 热电偶套管慢四秒，和温度那一项的实际滞后一样。没有滞后的环路怎么调都稳，有了它才分得出调得好不好。 */
    private static final int LAG = 4;

    /** 跑 seconds 秒，返回最后三分钟里温度的最低、最高和平均。 */
    private double[] run(double band, double reset, double setpoint, int seconds) {
        State state = State.RESET;
        double temperature = AMBIENT;
        double[] well = new double[LAG];
        java.util.Arrays.fill(well, AMBIENT);
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE, sum = 0;
        int counted = 0;
        for (int second = 0; second < seconds; second++) {
            state = ControlRules.step(state, well[second % LAG], setpoint, SPAN, band, reset, false);
            boolean on = ControlRules.on(state.output(), 10, second);
            double target = on ? HOT : AMBIENT;
            temperature += (target - temperature) * (on ? 0.02 : 0.01);
            well[second % LAG] = temperature;
            if (second > seconds - 180) {
                low = Math.min(low, temperature);
                high = Math.max(high, temperature);
                sum += temperature;
                counted++;
            }
        }
        return new double[] {low, high, sum / counted};
    }

    @Test
    void proportionalAloneSettlesShortOfTheSetpoint() {
        // 纯比例：输出要靠偏差撑着，所以稳下来时一定低于设定值。这就是静差，玩家在趋势图上看得见。
        double[] result = run(20, 0, 900, 2400);
        assertTrue(result[2] < 880, "pure proportional should droop below the setpoint, was " + result[2]);
        assertTrue(result[2] > 600, "but it should still hold a useful temperature, was " + result[2]);
    }

    @Test
    void integralClosesTheGap() {
        double[] result = run(20, 60, 900, 3000);
        assertEquals(900, result[2], 15, "with reset the loop should sit on the setpoint");
    }

    @Test
    void tooSharpATuningHunts() {
        // 比例带窄、积分又急，套管的滞后就把环路带起来：振幅比调好的大出一截。
        double[] tuned = run(20, 60, 900, 3000);
        double[] hunting = run(5, 10, 900, 3000);
        assertTrue(hunting[1] - hunting[0] > 1.5 * (tuned[1] - tuned[0]),
                "a badly tuned loop should swing much further: " + (hunting[1] - hunting[0]) + " against " + (tuned[1] - tuned[0]));
    }

    @Test
    void integralDoesNotWindUpWhileTheOutputIsSaturated() {
        // 设定值够不着（1800 K 超过了这台炉子的本事）：积分不该一直攒下去。
        State state = State.RESET;
        for (int second = 0; second < 600; second++) state = ControlRules.step(state, 400, 1800, SPAN, 20, 30, false);
        assertTrue(state.integral() <= 2.0001, "the integral must be held, was " + state.integral());
        assertEquals(1, state.output(), 1e-9);
    }

    @Test
    void timeProportioningSpreadsTheOpeningOverTheCycle() {
        int on = 0;
        for (int second = 0; second < 100; second++) {
            if (ControlRules.on(0.4, 10, second)) on++;
        }
        assertEquals(40, on);
        assertFalse(ControlRules.on(0, 10, 0), "a shut valve stays shut");
        for (int second = 0; second < 10; second++) assertTrue(ControlRules.on(1, 10, second), "a full opening stays open");
    }

    @Test
    void reverseActionOpensWhenTheReadingRises() {
        State high = ControlRules.step(State.RESET, 80, 50, 100, 20, 0, true);
        State low = ControlRules.step(State.RESET, 20, 50, 100, 20, 0, true);
        assertTrue(high.output() > 0.9, "a full vessel should open the drain");
        assertEquals(0, low.output(), 1e-9, "an empty one should shut it");
    }

    @Test
    void stepsAreLeftOnlyWhenTheirConditionIsMet() {
        int[] inputs = {9};
        assertFalse(ControlRules.satisfied(ControlRules.Test.WAIT, 10, Double.NaN, inputs, 9));
        assertTrue(ControlRules.satisfied(ControlRules.Test.WAIT, 10, Double.NaN, inputs, 10));
        assertTrue(ControlRules.satisfied(ControlRules.Test.ABOVE, 1300, 1301, inputs, 1));
        assertFalse(ControlRules.satisfied(ControlRules.Test.ABOVE, 1300, Double.NaN, inputs, 1), "a reading that cannot be taken never passes");
        assertTrue(ControlRules.satisfied(ControlRules.Test.BELOW, 5, 4, inputs, 1));
        assertTrue(ControlRules.satisfied(ControlRules.Test.INPUT, 9, Double.NaN, inputs, 1));
        assertFalse(ControlRules.satisfied(ControlRules.Test.INPUT, 10, Double.NaN, inputs, 1));
        assertTrue(ControlRules.satisfied(ControlRules.Test.ALWAYS, 0, Double.NaN, inputs, 0));
    }
}
