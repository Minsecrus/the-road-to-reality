package com.trtr.haulage;

import com.trtr.component.Weights;
import net.minecraft.world.Container;

/** 一只货舱里的货有多重。每刻都要用的重量，一秒称一次就够。 */
public final class Load {
    private static final int EVERY = 20;

    private final Container hold;
    private double kg;
    private int weighed = Integer.MIN_VALUE;

    public Load(Container hold) {
        this.hold = hold;
    }

    /** @param tick 车自己的刻数（tickCount） */
    public double kg(int tick) {
        if (weighed == Integer.MIN_VALUE || tick < weighed || tick - weighed >= EVERY) {
            weighed = tick;
            kg = Weights.kg(hold);
        }
        return kg;
    }
}
