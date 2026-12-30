package com.trtr.electric;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.ElectricSources;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 一台发电机或电动机是拿什么做的（docs/017 电阻率、docs/014 合金钢）：绕组铜线的相对电阻，铁芯的损耗系数。
 * 合成时写在物品上，放下去记在方块实体里，拆下来带走。没有这个组件的旧机器按电解铜绕组、普通铁芯算，还是 85%。
 */
public record MachineBuild(double winding, double core) {
    public static final MachineBuild STANDARD = new MachineBuild(1, 1);

    public static final Codec<MachineBuild> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("winding", 1.0).forGetter(MachineBuild::winding),
            Codec.DOUBLE.optionalFieldOf("core", 1.0).forGetter(MachineBuild::core)).apply(instance, MachineBuild::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, MachineBuild> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, MachineBuild::winding, ByteBufCodecs.DOUBLE, MachineBuild::core, MachineBuild::new);

    /** 电功率与轴功率之比。 */
    public double efficiency() {
        return ElectricSources.machineEfficiency(winding, core);
    }

    void save(CompoundTag tag) {
        tag.putDouble("winding", winding);
        tag.putDouble("core", core);
    }

    static MachineBuild load(CompoundTag tag) {
        return tag.contains("winding") ? new MachineBuild(tag.getDouble("winding"), tag.getDouble("core")) : STANDARD;
    }
}
