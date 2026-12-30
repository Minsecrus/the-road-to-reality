package com.trtr.process;

import com.trtr.chem.ElectricReactions;
import com.trtr.chem.Heat;

/**
 * 电热（docs/014 M4c 电热与电弧）：不靠燃烧取得高温。两种炉子都跑在通用炉窑模型上：
 * 电当作一种"燃料"，每秒烧一份，火温就是炉子的温度上限；供电不足时上限按比例降低。
 *
 * <pre>
 * 电阻炉  1500 K，可设定温度，设多少就是多少（精确控温）；装的全是生电极时改作石墨化炉，2800 K
 * 电弧炉  最高 3300 K，要石墨电极，电极慢慢烧损；功率可调，烧过头金属会沸腾跑掉（锰 2334 K、铬 2944 K）
 * </pre>
 */
public final class ElectricHeat {
    public static final double RESISTANCE_MAX_K = 1500;
    public static final double RESISTANCE_WATTS = 3_000;
    /** 设定温度的步长，K。 */
    public static final double SETPOINT_STEP_K = 50;
    public static final double SETPOINT_MIN_K = 400;
    /** 电阻炉开机时的默认设定：正好够处理阳极泥。 */
    public static final double SLIME_HOLD_K = 1350;
    /** 石墨化：生电极在电阻炉里自己当电阻，烧到 2800 K。 */
    public static final double GRAPHITISING_K = 2800;
    public static final double GRAPHITISING_WATTS = 20_000;

    /** 阿奇逊炉（docs/014 M4e 碳化硅）：电阻炉装砂和焦炭，2500 K 保温同样的 60 秒。 */
    public static final double CARBORUNDUM_K = 2500;
    /** 在石墨化温度下保持这么多秒，生电极变成石墨电极。 */
    public static final int GRAPHITISING_SECONDS = 60;

    public static final double ARC_K = 3300;
    public static final double ARC_WATTS = 60_000;
    public static final double ARC_MIN_K = 1500;
    public static final double ARC_DEFAULT_K = 2000;
    public static final double ARC_STEP_K = 100;
    /** 一根石墨电极能烧的秒数。 */
    public static final int ELECTRODE_SECONDS = 600;
    /** 电弧炉一炉能装的炉料，mol。 */
    public static final double ARC_CAPACITY_MOL = 400;

    /** 电当燃料：每份一秒，不要抽风，不吃鼓风。 */
    public static final FurnaceFuel RESISTANCE = FurnaceFuel.register(
            new FurnaceFuel("electric_resistance", 1, GRAPHITISING_K, 0, 0, GRAPHITISING_K, 0));
    public static final FurnaceFuel ARC = FurnaceFuel.register(new FurnaceFuel("electric_arc", 1, ARC_K, 0, 0, ARC_K, 0));

    /** 电阻炉保持 setpoint 要的功率：与温升成正比，1500 K 时 3 kW。 */
    public static double resistanceWatts(double setpointK) {
        return RESISTANCE_WATTS * Math.max(0, setpointK - Heat.AMBIENT_K) / (RESISTANCE_MAX_K - Heat.AMBIENT_K);
    }

    /** 供电比例为 ratio 时炉子能到的温度：电不够，温升按比例少。 */
    public static double reachableK(double fullK, double ratio) {
        return Heat.AMBIENT_K + (fullK - Heat.AMBIENT_K) * Math.max(0, Math.min(1, ratio));
    }

    /** 设定温度夹在可用范围里，取整到步长。 */
    public static double clampSetpoint(double kelvin) {
        double stepped = Math.round(kelvin / SETPOINT_STEP_K) * SETPOINT_STEP_K;
        return Math.max(SETPOINT_MIN_K, Math.min(RESISTANCE_MAX_K, stepped));
    }

    /** 电弧炉在 setpoint 下的功率：与温升成正比，3300 K 时 60 kW。 */
    public static double arcWatts(double setpointK) {
        return ARC_WATTS * Math.max(0, setpointK - Heat.AMBIENT_K) / (ARC_K - Heat.AMBIENT_K);
    }

    public static double clampArc(double kelvin) {
        double stepped = Math.round(kelvin / ARC_STEP_K) * ARC_STEP_K;
        return Math.max(ARC_MIN_K, Math.min(ARC_K, stepped));
    }

    public static FurnaceParams resistanceParams(double targetK) {
        return FurnaceParams.builder().stack(0, 0).maxTarget(targetK).air(0, 0).fuelCapacity(1).build();
    }

    public static FurnaceParams arcParams(double targetK) {
        return FurnaceParams.builder().stack(0, 0).maxTarget(targetK).air(0, 0).fuelCapacity(1)
                .reactions(ElectricReactions.arcFurnace()).contentsCapacity(ARC_CAPACITY_MOL).build();
    }

    private ElectricHeat() {}
}
