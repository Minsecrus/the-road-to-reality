package com.trtr.settler;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.SupplyContract;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 供货合同：邻镇写的单子，在自家的仓库旗上右键签字（{@link Contracts}）。没签的只是一张纸。 */
public class ContractItem extends Item {
    /** 单子上写的：哪座镇子的第几份，要什么、几件、一件多少钱，送到哪儿。 */
    public record Paper(int town, int id, String good, int count, double price, BlockPos where) {
        public static final Codec<Paper> CODEC = RecordCodecBuilder.create(fields -> fields.group(
                Codec.INT.fieldOf("town").forGetter(Paper::town), Codec.INT.fieldOf("id").forGetter(Paper::id),
                Codec.STRING.fieldOf("good").forGetter(Paper::good), Codec.INT.fieldOf("count").forGetter(Paper::count),
                Codec.DOUBLE.fieldOf("price").forGetter(Paper::price), BlockPos.CODEC.fieldOf("where").forGetter(Paper::where)).apply(fields, Paper::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Paper> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Paper::town,
                ByteBufCodecs.VAR_INT, Paper::id, ByteBufCodecs.STRING_UTF8, Paper::good, ByteBufCodecs.VAR_INT, Paper::count,
                ByteBufCodecs.DOUBLE, Paper::price, BlockPos.STREAM_CODEC, Paper::where, Paper::new);
    }

    public ContractItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Paper paper = stack.get(SettlerModule.CONTRACT.get());
        if (paper == null) return;
        ResourceLocation id = ResourceLocation.tryParse(paper.good());
        Component good = id == null ? Component.empty() : BuiltInRegistries.ITEM.get(id).getDescription();
        lines.add(Component.translatable("tooltip.trtr.supply_contract.goods", good, paper.count(), Trading.number(paper.price()),
                Trading.number(paper.price() * paper.count())).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("tooltip.trtr.supply_contract.terms", SupplyContract.DAYS, paper.where().getX(), paper.where().getZ()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.trtr.supply_contract.quality", Math.round(100 * SupplyContract.QUALITY)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.trtr.supply_contract.sign").withStyle(ChatFormatting.GRAY));
    }
}
