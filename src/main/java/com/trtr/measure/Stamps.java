package com.trtr.measure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.NotebookData.Stamp;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;

/** 读数、试样、化验单上写的时间和地点（{@link Stamp}）怎么盖、怎么存、怎么念。 */
public final class Stamps {
    public static final Codec<Stamp> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("clock").forGetter(Stamp::clock),
            Codec.STRING.optionalFieldOf("dimension", "").forGetter(Stamp::dimension),
            Codec.INT.optionalFieldOf("x", 0).forGetter(Stamp::x),
            Codec.INT.optionalFieldOf("y", 0).forGetter(Stamp::y),
            Codec.INT.optionalFieldOf("z", 0).forGetter(Stamp::z),
            Codec.STRING.optionalFieldOf("subject", "").forGetter(Stamp::subject)).apply(instance, Stamp::new));
    public static final StreamCodec<ByteBuf, Stamp> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    /** 此刻、这里、对着 subject（语言键）。 */
    public static Stamp here(Level level, BlockPos pos, String subject) {
        return new Stamp(level.getDayTime(), level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ(), subject);
    }

    /** 对着 pos 的那个方块。 */
    public static Stamp at(Level level, BlockPos pos) {
        return here(level, pos, level.getBlockState(pos).isAir() ? "" : level.getBlockState(pos).getBlock().getDescriptionId());
    }

    /** “第 3 天 14:05 · (12, 64, -30) 平炉”。没记过的返回空。 */
    public static MutableComponent text(Stamp stamp) {
        if (!stamp.known()) return Component.empty();
        MutableComponent text = Component.translatable("stamp.trtr.when", stamp.day(), stamp.hour(), stamp.x(), stamp.y(), stamp.z());
        return stamp.subject().isEmpty() ? text : text.append(" ").append(Component.translatable(stamp.subject()));
    }

    private Stamps() {}
}
