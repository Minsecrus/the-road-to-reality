package com.trtr.knowledge;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.multiblock.FurnaceBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 料签上写的字（docs/057 物质）：哪里来的、那座炉子的第几炉、什么时候。贴在一叠料上，那叠料就和没贴的分开放，
 * 化验单上也抄着同一张签，指得回这一批。来历只靠人记：不贴签的料成分相同就混成一堆。料一经加工，签就没了。
 *
 * @param source 在哪样东西旁边写的：方块的翻译键；对着空处写的是空字符串
 * @param heat   那座炉子点火以来的第几炉；不是炉子为 0
 * @param day    第几天，从 1 起
 * @param clock  那天的时刻，游戏刻（0 是早上六点）
 */
public record Label(String source, String dimension, BlockPos pos, int heat, int day, int clock) {
    public static final Codec<Label> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("source", "").forGetter(Label::source),
            Codec.STRING.optionalFieldOf("dimension", "").forGetter(Label::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(Label::pos),
            Codec.INT.optionalFieldOf("heat", 0).forGetter(Label::heat),
            Codec.INT.fieldOf("day").forGetter(Label::day),
            Codec.INT.optionalFieldOf("clock", 0).forGetter(Label::clock)).apply(instance, Label::new));
    public static final StreamCodec<ByteBuf, Label> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Label::source, ByteBufCodecs.STRING_UTF8, Label::dimension, BlockPos.STREAM_CODEC, Label::pos,
            ByteBufCodecs.VAR_INT, Label::heat, ByteBufCodecs.VAR_INT, Label::day, ByteBufCodecs.VAR_INT, Label::clock, Label::new);

    /** 此时此地写一张。at：对着的方块；null 是对着空处写，记脚下的位置。 */
    public static Label write(Level level, @Nullable BlockPos at, BlockPos standing) {
        long time = level.getDayTime();
        String source = at == null ? "" : level.getBlockState(at).getBlock().getDescriptionId();
        int heat = at != null && level.getBlockEntity(at) instanceof FurnaceBlockEntity furnace ? furnace.heatNumber() : 0;
        return new Label(source, level.dimension().location().toString(), at == null ? standing : at, heat,
                (int) Math.floorDiv(time, 24000L) + 1, (int) Math.floorMod(time, 24000L));
    }

    /** 几点几分：游戏里的一天从早上六点起，一千刻一小时。 */
    private String time() {
        int minutes = (clock * 60 / 1000 + 6 * 60) % (24 * 60);
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    public List<Component> lines() {
        Component place = Component.translatable(source.isEmpty() ? "label.trtr.spot" : source);
        Component where = Component.translatable("label.trtr.where", place, pos.getX(), pos.getY(), pos.getZ());
        Component when = Component.translatable("label.trtr.when", day, time());
        return List.of(Component.translatable("label.trtr.tag", where).withStyle(ChatFormatting.YELLOW),
                (heat > 0 ? Component.translatable("label.trtr.heat", heat, when) : when.copy()).withStyle(ChatFormatting.YELLOW));
    }
}
