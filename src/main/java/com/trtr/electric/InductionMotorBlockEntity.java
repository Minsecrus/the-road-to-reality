package com.trtr.electric;

import com.trtr.network.ElectricSupply;
import com.trtr.process.ElectricSources;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 感应电动机（Tesla 1888）：定子的磁场自己转，转子跟着跑，没有电刷也没有换向器，只吃交流。
 * 磁场要靠电网送来的无功撑着：满载时功率因数约 0.85，空转时电流也不小；起步那一下电流是平常的好几倍。
 */
public class InductionMotorBlockEntity extends MotorBlockEntity {
    /** 撑磁场的无功，var：转着就有，和负载无关。 */
    private static final double MAGNETISING_VARS = 0.3 * ElectricSources.MOTOR_SHAFT_WATTS;
    /** 漏磁的无功，占有功的几成。加上撑磁场的，满载功率因数约 0.85。 */
    private static final double LEAKAGE = 0.32;
    /** 起步时的无功是有功的几倍。 */
    private static final double STARTING = 2.5;
    private static final int STARTING_SECONDS = 2;

    private int running;

    private final class Stator extends Node {
        @Override
        public boolean accepts(ElectricSupply supply) {
            return supply.alternating() && supply.near(ElectricSupply.LOW_VOLTS);
        }

        @Override
        public double reactiveVars() {
            if (wantedElectric <= 0) return 0;
            return running < STARTING_SECONDS ? STARTING * wantedElectric : MAGNETISING_VARS + LEAKAGE * wantedElectric;
        }
    }

    public InductionMotorBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.INDUCTION_MOTOR_ENTITY.get(), pos, state);
    }

    @Override
    protected Node createNode() {
        return new Stator();
    }

    @Override
    protected void work(double ratio) {
        super.work(ratio);
        running = electricWatts() > 0 ? Math.min(STARTING_SECONDS, running + 1) : 0;
    }

    /** 转子里的电是感应出来的，没有换向器，也没有电刷。 */
    @Override
    protected boolean commutated() {
        return false;
    }
}
