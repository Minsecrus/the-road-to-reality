package com.trtr.scene;

import java.util.BitSet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRItems.CastShape;
import com.trtr.crafting.MoldClay;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

/** 刻了一半的湿范坯上留下的：照着哪种形状刮，刮掉了哪些格。没动过的范坯不带它，所以照样叠得起来。 */
public record CarvedClay(String shape, BitSet dug) {
    public static final Codec<CarvedClay> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("shape").forGetter(CarvedClay::shape),
            ExtraCodecs.BIT_SET.fieldOf("dug").forGetter(CarvedClay::dug)).apply(instance, CarvedClay::new));
    public static final StreamCodec<FriendlyByteBuf, CarvedClay> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CarvedClay::shape,
            StreamCodec.of(FriendlyByteBuf::writeBitSet, FriendlyByteBuf::readBitSet), CarvedClay::dug, CarvedClay::new);

    /** 组件不能变：进出都是拷贝，界外的格子也在这里去掉。 */
    public CarvedClay {
        dug = new MoldClay(dug).dug();
    }

    @Override
    public BitSet dug() {
        return (BitSet) dug.clone();
    }

    /** 照着刮的形状；认不出来（比如删掉了的）就照第一种。 */
    public CastShape cast() {
        return MoldMenu.style(shape);
    }
}
