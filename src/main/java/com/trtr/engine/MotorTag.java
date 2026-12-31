package com.trtr.engine;

import com.trtr.component.MixtureNbt;
import com.trtr.process.EngineRules.Motor;
import com.trtr.process.EngineRules.State;
import net.minecraft.nbt.CompoundTag;

/** 发动机的存档：机座上的和车上的写法一样。 */
final class MotorTag {
    static CompoundTag write(Motor motor) {
        State state = motor.state();
        CompoundTag tag = new CompoundTag();
        tag.put("fuel", MixtureNbt.write(state.fuel()));
        tag.putDouble("water", state.water());
        tag.putDouble("kelvin", state.kelvin());
        tag.putDouble("oil", state.oil());
        tag.putDouble("wear", state.wear());
        tag.putDouble("charge", state.charge());
        tag.putBoolean("running", state.running());
        tag.putBoolean("radiator", state.radiator());
        tag.putBoolean("starter", state.starter());
        tag.putString("stopped", state.stopped());
        return tag;
    }

    static void read(Motor motor, CompoundTag tag) {
        if (!tag.contains("stopped")) return;
        motor.restore(new State(MixtureNbt.read(tag.getCompound("fuel")), tag.getDouble("water"), tag.getDouble("kelvin"), tag.getDouble("oil"),
                tag.getDouble("wear"), tag.getDouble("charge"), tag.getBoolean("running"), tag.getBoolean("radiator"), tag.getBoolean("starter"),
                tag.getString("stopped")));
    }

    private MotorTag() {}
}
