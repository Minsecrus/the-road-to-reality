package com.trtr.control;

import com.trtr.chem.GasMixture;
import com.trtr.chem.Heat;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 调节器量的是什么。调节器贴在设备上，直接读设备自己的数，不经过红石：红石只有十六档，一档就是几十度，
 * 守不住一个窗口。真的调节器也是这样接的——热电偶的补偿导线一直通到表的背后。
 *
 * <p>读不到就是 NaN：面板上写"读不到"，输出归零。什么设备能给出什么数全在 {@link #read} 里，加一种设备就加一行。
 */
public enum Measure implements StringRepresentable {
    /** 液位，占容量的百分数。 */
    LEVEL("%", 0, 100, 1, 2),
    /** 温度，K。 */
    TEMPERATURE("K", 273, 1873, 10, 4),
    /** 压力，kPa。储气柜满压一个大气压。 */
    PRESSURE("kPa", 0, 200, 5, 2);

    /** 一个大气压，kPa（国际计量大会 1954 年定的 101325 Pa）。 */
    public static final double ATM_KPA = 101.325;

    public final String unit;
    /** 量程的两头，和拨一下设定值走多少。 */
    public final double low, high;
    public final int stepBy;
    /**
     * 测量元件慢多少秒。热电偶套在保护管里，管子自己要先热起来，所以表上的数总比炉子里的晚几秒；
     * 浮子和压力表短一些。调节器要和这个滞后打交道——没有滞后的环路怎么调都稳，有了它才要讲究。
     */
    public final int lag;

    Measure(String unit, double low, double high, int stepBy, int lag) {
        this.unit = unit;
        this.low = low;
        this.high = high;
        this.stepBy = stepBy;
        this.lag = lag;
    }

    public double span() {
        return high - low;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public Component label() {
        return Component.translatable("message.trtr.control.measure." + getSerializedName());
    }

    /** 读数后面带单位；读不到写两道杠。 */
    public Component show(double value) {
        return Component.literal(Double.isNaN(value) ? "--" : Math.round(value) + " " + unit);
    }

    /** pos 处的设备此刻这一项读数；读不到返回 NaN。只看一格，并且只在那一格装得进来的时候看。 */
    public double read(Level level, BlockPos pos) {
        if (level == null || !level.isLoaded(pos)) return Double.NaN;
        BlockEntity entity = level.getBlockEntity(pos);
        BlockState state = level.getBlockState(pos);
        switch (this) {
            case LEVEL -> {
                if (entity instanceof VesselBlockEntity vessel) {
                    return vessel.capacityMb() <= 0 ? Double.NaN : 100 * vessel.volumeMb() / vessel.capacityMb();
                }
                if (entity instanceof GasHolderBlockEntity holder) {
                    return 100 * Math.min(1, new GasMixture(holder.gas(), 1, Heat.AMBIENT_K).pressureAtm() / GasHolderBlockEntity.MAX_PRESSURE_ATM);
                }
                // 任何给得出比较器读数的方块（浮子、比重计、料位计……）：十六档折成百分数。
                if (state.hasAnalogOutputSignal()) return 100.0 * state.getAnalogOutputSignal(level, pos) / 15;
            }
            case TEMPERATURE -> {
                if (entity instanceof FurnaceBlockEntity furnace) return furnace.temperature();
                if (entity instanceof VesselBlockEntity vessel) {
                    return vessel.solution().isEmpty() ? Double.NaN : vessel.solution().temperatureK();
                }
                if (entity instanceof com.trtr.cold.RefrigeratorBlockEntity cabinet) return cabinet.insideK();
            }
            case PRESSURE -> {
                if (entity instanceof GasHolderBlockEntity holder) {
                    return ATM_KPA * new GasMixture(holder.gas(), 1, Heat.AMBIENT_K).pressureAtm();
                }
            }
        }
        return Double.NaN;
    }
}
