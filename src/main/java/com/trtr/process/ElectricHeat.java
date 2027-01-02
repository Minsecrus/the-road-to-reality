package com.trtr.process;

import com.trtr.chem.ElectricReactions;
import com.trtr.chem.Heat;

/**
 * 电热（docs/014 M4c 电热与电弧）：不靠燃烧取得高温。两种炉子都记在通用炉窑模型的那本焦耳账上：调温器按炉子、炉料、
 * 炉壁要的热向电网要电（{@link FurnaceModel#wantedJoules}），电网给多少瓦，炉子就得多少焦。没有“供电比例对应几度”这回事：
 * 电少了热得慢，少到抵不住炉壁散的热，才停在半路上。
 *
 * <pre>
 * 电阻炉  可设定温度，最高 1500 K，设多少就是多少（精确控温）；装的全是生电极时改作石墨化炉，2800 K
 * 电弧炉  最高 3300 K，要石墨电极，电极跟着用电烧损；烧过头金属会沸腾跑掉（锰 2334 K、铬 2944 K）
 * </pre>
 */
public final class ElectricHeat {
    public static final double RESISTANCE_MAX_K = 1500;
    /** 一格大小、衬着轻质保温砖的马弗炉，在最高设定上守着要 3 kW（同尺寸的工业炉两三千瓦）；电阻丝有它的两倍大，才升得起温。 */
    public static final double RESISTANCE_WATTS = 6_000;
    /**
     * 炉膛里每立一根石墨棒，多给多少瓦：五厘米粗、一米高的棒，表面每平方厘米散十几瓦，一根约二十四千瓦（石墨发热体的常用表面负荷）。
     * 要多大的功率就装多少根，电网也得供得起。
     */
    public static final double ROD_WATTS = 24_000;
    /** 一米见方的炉膛，四面墙各贴四根，再多就没有地方装料。 */
    public static final int RODS = 16;
    public static final double RESISTANCE_LOSS_W_PER_K = 3_000 / (RESISTANCE_MAX_K - Heat.AMBIENT_K);
    /** 轻质保温砖跟着热起来的只有薄薄一层，J/K。 */
    private static final double RESISTANCE_BODY_J_PER_K = 1_000;
    /** 设定温度的步长，K。 */
    public static final double SETPOINT_STEP_K = 50;
    public static final double SETPOINT_MIN_K = 400;
    /** 电阻炉开机时的默认设定：正好够处理阳极泥。 */
    public static final double SLIME_HOLD_K = 1350;
    /** 石墨化：生电极在电阻炉里自己当电阻，烧到 2800 K。 */
    public static final double GRAPHITISING_K = 2800;
    /** 料自己当电阻，电流走得进去多少是炉子定的，和电弧炉一样大：碳化硅每千克要吃近二十 MJ，小了一炉要烧半个钟头。 */
    public static final double GRAPHITISING_WATTS = 60_000;

    /** 阿奇逊炉（docs/014 M4e 碳化硅）：电阻炉装砂和焦炭，2500 K 保温同样的 60 秒。 */
    public static final double CARBORUNDUM_K = 2500;
    /** 在石墨化温度下保持这么多秒，生电极变成石墨电极。 */
    public static final int GRAPHITISING_SECONDS = 60;

    public static final double ARC_K = 3300;
    /** 一根电极的弧。再添一根就再起一个弧，三根接三相，正好是一座真的电弧炉。 */
    public static final double ARC_WATTS = 60_000;
    /** 钢壳里砌着镁砖，炉盖盖着：每热 1 K 散 10 W，两千度上守着要十几千瓦，其余都进了料。 */
    public static final double ARC_LOSS_W_PER_K = 10;
    public static final double ARC_MIN_K = 1500;
    public static final double ARC_DEFAULT_K = 2000;
    public static final double ARC_STEP_K = 100;
    /** 一根石墨电极能烧的秒数。 */
    public static final int ELECTRODE_SECONDS = 600;
    /** 电弧炉一炉能装的炉料，mol。 */
    public static final double ARC_CAPACITY_MOL = 400;

    /** 设定温度夹在可用范围里，取整到步长。 */
    public static double clampSetpoint(double kelvin) {
        double stepped = Math.round(kelvin / SETPOINT_STEP_K) * SETPOINT_STEP_K;
        return Math.max(SETPOINT_MIN_K, Math.min(RESISTANCE_MAX_K, stepped));
    }

    public static double clampArc(double kelvin) {
        double stepped = Math.round(kelvin / ARC_STEP_K) * ARC_STEP_K;
        return Math.max(ARC_MIN_K, Math.min(ARC_K, stepped));
    }

    /** 不抽风，不烧东西，热全从 {@link FurnaceModel#heat} 来。 */
    public static final FurnaceParams RESISTANCE = FurnaceParams.builder().grate(0).air(0, 0).fuelCapacity(0)
            .loss(RESISTANCE_LOSS_W_PER_K).body(RESISTANCE_BODY_J_PER_K).build();
    public static final FurnaceParams ARC = FurnaceParams.builder().grate(0).air(0, 0).fuelCapacity(0).loss(ARC_LOSS_W_PER_K)
            .reactions(ElectricReactions.arcFurnace()).contentsCapacity(ARC_CAPACITY_MOL).build();

    /** 炉里已经是一池化平的钢：氧怎么分归 {@link Refining}，炉料自己只剩受热分解这几条，再就是烧过头沸腾跑掉。 */
    public static final FurnaceParams ARC_STEEL = ARC.toBuilder().reactions(ElectricReactions.decompositions()).build();

    private ElectricHeat() {}
}
