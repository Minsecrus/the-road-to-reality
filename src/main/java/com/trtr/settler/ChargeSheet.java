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
public record ChargeSheet(List<Op> ops, int seconds, String device) {
    private static final Codec<Kind> KIND = Codec.STRING.xmap(name -> Kind.valueOf(name.toUpperCase(java.util.Locale.ROOT)),
            kind -> kind.name().toLowerCase(java.util.Locale.ROOT));
    private static final Codec<Op> OP = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("second").forGetter(Op::second),
            KIND.fieldOf("kind").forGetter(Op::kind),
            Codec.STRING.optionalFieldOf("item", "").forGetter(Op::item),
            Codec.STRING.optionalFieldOf("face", "up").forGetter(Op::face),
            Codec.BOOL.optionalFieldOf("sneak", false).forGetter(Op::sneak),
            Codec.intRange(0, 64).optionalFieldOf("used", 0).forGetter(Op::used)).apply(instance, Op::new));
    public static final Codec<ChargeSheet> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            OP.listOf().fieldOf("ops").forGetter(ChargeSheet::ops),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("seconds").forGetter(ChargeSheet::seconds),
            Codec.STRING.optionalFieldOf("device", "").forGetter(ChargeSheet::device))
            .apply(instance, ChargeSheet::new));
    public static final StreamCodec<ByteBuf, ChargeSheet> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public ChargeSheet {
        ops = List.copyOf(ops);
        device = device == null ? "" : device;
    }

    /** 坩埚炉的配料单（device 为空串）。 */
    public ChargeSheet(List<Op> ops, int seconds) {
        this(ops, seconds, "");
    }

    /** 是不是在坩埚炉以外的设备上录的：整张单子是一串原样重放的右键，只能用在同一种设备上。 */
    public boolean generic() {
        return !device.isEmpty();
    }

    public ChargeSheetRules.Summary summary() {
        return ChargeSheetRules.summarise(ops, seconds, com.trtr.process.FurnaceModel.BLAST_PER_PUMP,
                com.trtr.process.FurnaceModel.BLAST_LIMIT, false);
    }
}
