package com.trtr.electric;

import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 汞弧整流器（Cooper Hewitt 1902）：玻璃泡里一池汞做阴极，电弧只肯朝一个方向走，交流的两个半周都拧成同向。
 * 自带变压器的二次绕组，所以和变压器线圈面对面放；弧上掉二十来伏，圈数要多绕一点。只能由交流变直流，倒不回去。
 */
public class RectifierBlockEntity extends TransformerCoilBlockEntity {
    /** 全波整流后的平均值是有效值的 2√2/π。 */
    private static final double MEAN = 2 * Math.sqrt(2) / Math.PI;
    /** 汞弧上的压降，V。 */
    public static final double ARC_DROP = 20;

    public RectifierBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.RECTIFIER_ENTITY.get(), pos, state);
    }

    public static double directVolts(double alternating) {
        return Math.max(0, MEAN * alternating - ARC_DROP);
    }

    @Override
    protected ElectricSupply shaped(ElectricSupply coupled) {
        double volts = directVolts(coupled.volts());
        return volts <= 0 ? null : new ElectricSupply(volts, 0);
    }

    @Override
    public double generationWatts() {
        ElectricSupply out = supply();
        return out == null ? 0 : super.generationWatts() * out.volts() / (out.volts() + ARC_DROP);
    }

    @Override
    protected void work(com.trtr.network.ElectricSettlement.Result result, double ratio, double amperes) {
        super.work(result, ratio, amperes);
        com.trtr.block.RunningState.show(this, generationWatts() > 0); // the arc burns only while current passes
    }

    /** 直流网要多少，对面就得多送电弧上掉的那一截。 */
    @Override
    public void gridWants(double watts) {
        ElectricSupply out = supply();
        super.gridWants(out == null ? watts : watts * (out.volts() + ARC_DROP) / out.volts());
    }

    /** 直流那一侧有别的电源也不会倒灌回去。 */
    @Override
    protected boolean takesPrimary() {
        return false;
    }
}
