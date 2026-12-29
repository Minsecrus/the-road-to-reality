package com.trtr.network;

/**
 * 串联电解槽组（docs/018 电）。发电机电压固定 110 V，把 110 ÷ 单槽电压 个槽串起来正好吃满电压；
 * 槽少了，多出来的电压耗在限流电阻上；槽多了，电压不够，一个也不出产品。
 *
 * @param cellVolts    单槽电压
 * @param cells        串联的槽数
 * @param ratedAmperes 额定电流（串联，各槽相同）
 */
public record SeriesCellGroup(double cellVolts, int cells, double ratedAmperes) {
    /** 正好吃满母线电压的槽数。 */
    public static int idealCount(double cellVolts) {
        return (int) Math.floor(ElectricSettlement.BUS_VOLTS / cellVolts + 1e-9);
    }

    /** 槽组两端需要的电压。 */
    public double stackVolts() {
        return cellVolts * cells;
    }

    /** 电压够不够让电流通过。 */
    public boolean runs() {
        return cells > 0 && stackVolts() <= ElectricSettlement.BUS_VOLTS + 1e-9;
    }

    /** 从母线取的功率：整条支路都在 110 V 下通过额定电流。 */
    public double demandWatts() {
        return runs() ? ElectricSettlement.BUS_VOLTS * ratedAmperes : 0;
    }

    /** 用在电解上的比例；其余耗在电阻上。 */
    public double usefulFraction() {
        return runs() ? stackVolts() / ElectricSettlement.BUS_VOLTS : 0;
    }

    /** 额定电流下白白耗掉的功率，W。 */
    public double wastedWatts() {
        return demandWatts() * (1 - usefulFraction());
    }

    /** 电网只给得出 ratio 时每个槽里的电流；产量与它成正比（法拉第定律）。 */
    public double cellAmperes(double ratio) {
        return runs() ? ratedAmperes * ratio : 0;
    }
}
