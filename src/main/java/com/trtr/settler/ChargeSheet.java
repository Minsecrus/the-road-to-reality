package com.trtr.settler;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.ChargeSheetRules.Kind;
import com.trtr.process.ChargeSheetRules.Op;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 配料单的内容（数据组件 {@code trtr:charge_sheet}）：一炉的操作序列和全程秒数。不可变。
 * 开始记录时炉盖总是合着的（开着的话记录的第一步就是合盖之前的那次开盖）。
 */
public record ChargeSheet(List<Op> ops, int seconds) {
    private static final Codec<Kind> KIND = Codec.STRING.xmap(name -> Kind.valueOf(name.toUpperCase(java.util.Locale.ROOT)),
            kind -> kind.name().toLowerCase(java.util.Locale.ROOT));
    private static final Codec<Op> OP = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("second").forGetter(Op::second),
            KIND.fieldOf("kind").forGetter(Op::kind),
            Codec.STRING.optionalFieldOf("item", "").forGetter(Op::item)).apply(instance, Op::new));
    public static final Codec<ChargeSheet> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            OP.listOf().fieldOf("ops").forGetter(ChargeSheet::ops),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("seconds").forGetter(ChargeSheet::seconds))
            .apply(instance, ChargeSheet::new));
    public static final StreamCodec<ByteBuf, ChargeSheet> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public ChargeSheet {
        ops = List.copyOf(ops);
    }

    public ChargeSheetRules.Summary summary() {
        return ChargeSheetRules.summarise(ops, seconds, CrucibleFurnaceBlockEntity.BLAST_PER_PUMP,
                CrucibleFurnaceBlockEntity.BLAST_LIMIT, false);
    }
}
