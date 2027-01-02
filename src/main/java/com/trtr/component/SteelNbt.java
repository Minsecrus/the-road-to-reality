package com.trtr.component;

import com.trtr.process.ConverterBath;
import com.trtr.process.OpenHearthBath;
import com.trtr.process.PuddleBath;
import net.minecraft.nbt.CompoundTag;

/** 炼钢的几种熔池 ↔ NBT：存盘用它，发给界面去画、去试算也用它。 */
public final class SteelNbt {
    public static void write(ConverterBath inside, CompoundTag tag) {
        tag.put("bath", MixtureNbt.write(inside.bath()));
        tag.put("charged", MixtureNbt.write(inside.charged()));
        tag.putDouble("lining_wear", inside.wear());
        tag.putInt("blown", inside.blown());
        tag.put("solid", MixtureNbt.write(inside.solid()));
        tag.put("coke", MixtureNbt.write(inside.coke()));
        tag.putDouble("chill", inside.chillK());
        tag.putBoolean("frozen", inside.frozen());
    }

    public static void read(CompoundTag tag, ConverterBath inside) {
        inside.restore(MixtureNbt.read(tag.getCompound("bath")), MixtureNbt.read(tag.getCompound("charged")), MixtureNbt.read(tag.getCompound("solid")),
                MixtureNbt.read(tag.getCompound("coke")), tag.getDouble("chill"), tag.getDouble("lining_wear"), tag.getInt("blown"), tag.getBoolean("frozen"));
    }

    public static void write(PuddleBath inside, CompoundTag tag) {
        tag.put("bath", MixtureNbt.write(inside.bath()));
        tag.putDouble("stirred", inside.stirred());
    }

    public static void read(CompoundTag tag, PuddleBath inside) {
        inside.restore(MixtureNbt.read(tag.getCompound("bath")), tag.getDouble("stirred"));
    }

    public static void write(OpenHearthBath inside, CompoundTag tag) {
        tag.put("bath", MixtureNbt.write(inside.bath()));
        tag.putInt("seconds", inside.seconds());
    }

    public static void read(CompoundTag tag, OpenHearthBath inside) {
        inside.restore(MixtureNbt.read(tag.getCompound("bath")), tag.getInt("seconds"));
    }

    private SteelNbt() {}
}
