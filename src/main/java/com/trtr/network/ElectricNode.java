package com.trtr.network;

/**
 * 电网节点（docs/018 电）。每个节点是一段导体，自己给出这一段的电阻；
 * 发电机给出功率，用电器给出需求。电气方块由后续模块实现，这里只有接口和结算规则。
 */
public interface ElectricNode {
    /**
     * 这个节点往网上送的是什么电；不是电源返回 null。电源没在出力也要报：变压器和用电器靠它知道线上是什么电。
     */
    default ElectricSupply supply() {
        return battery() != null ? ElectricSupply.DC : null;
    }

    /** 这种电它用不用得了。默认按 110 V 的用电器：直流交流都行，电压差两成以内。 */
    default boolean accepts(ElectricSupply supply) {
        return supply.near(ElectricSupply.LOW_VOLTS);
    }

    /**
     * 无功功率，var：线圈占着电流建磁场，不做功（正）；电容器正相反（负）。只在交流里有。
     * 它不耗电，但电流照样流过导线，线更热。
     */
    default double reactiveVars() {
        return 0;
    }

    /** 不靠方块活着：架空线的支点记在世界数据里，区块停了照样带电。其余的见 {@link NetworkType#awake}。 */
    default boolean alwaysAwake() {
        return false;
    }

    /** 这一段的电阻，欧姆。导线用 {@link ElectricSettlement#segmentResistance}；设备本身通常为 0。 */
    default double resistanceOhm() {
        return 0;
    }

    /** 里头是好的。绕组烧断了的不取电，也得不到电。 */
    default boolean working() {
        return true;
    }

    /** 对地的绝缘电阻，欧姆：绕组、电缆皮潮了老了就小。无穷大是不漏。 */
    default double leakOhms() {
        return Double.POSITIVE_INFINITY;
    }

    /** 接地极：它和大地之间的电阻，欧姆。别的设备不接地，是无穷大。 */
    default double earthOhms() {
        return Double.POSITIVE_INFINITY;
    }

    /**
     * 经过这一段漏到地里去的电流，A：它自己漏的，和它往下那些设备漏的加起来。在 {@link #settled} 之前告诉它。
     *
     * @param earthOhms 这张网的接地电阻；没打接地极是无穷大，那就漏不出电流，只是外壳带着电
     */
    default void leaking(double amperes, double earthOhms) {
    }

    /** 这一秒最多给得出多少，W。实际送出去的由 {@link #supplied} 告知。 */
    default double generationWatts() {
        return 0;
    }

    /** 天给多少就出多少的电源（太阳电池板）：没有调节，所以先用它的，缺的那一截才由别的电源补。 */
    default boolean unregulated() {
        return false;
    }

    /** 这一秒真正从它这里送出去多少，W；在 {@link #settled} 之前告诉它。没人用的那一份不算。 */
    default void supplied(double watts) {
    }

    /** 此刻的用电需求，W（在母线电压下）。 */
    default double demandWatts() {
        return 0;
    }

    /** 蓄电池组；没有返回 null。 */
    default EnergyBuffer battery() {
        return null;
    }

    /**
     * 结算结果写回。
     *
     * @param ratio   可用比例 0～1：电解槽按它降电流，电动机按它降速，电灯按它变暗
     * @param amperes 流过这一段的电流
     */
    default void settled(ElectricSettlement.Result result, double ratio, double amperes) {
    }

    /** 发电机：把机械功率变成电功率的端点。 */
    interface Generator extends ElectricNode {
        /** 输入的机械功率，W。 */
        double shaftWatts();

        @Override
        default ElectricSupply supply() {
            return ElectricSupply.DC;
        }

        @Override
        default double generationWatts() {
            return shaftWatts() * ElectricSettlement.GENERATOR_EFFICIENCY;
        }
    }

    /** 电动机：机械输出 = 得到的电功率 × 85%。 */
    interface Motor extends ElectricNode {
        static double shaftWatts(double electricWatts) {
            return electricWatts * ElectricSettlement.MOTOR_EFFICIENCY;
        }
    }

    /** 串联电解槽组，见 {@link SeriesCellGroup}。 */
    interface CellGroup extends ElectricNode {
        SeriesCellGroup cells();

        @Override
        default double demandWatts() {
            return cells().demandWatts();
        }
    }
}
