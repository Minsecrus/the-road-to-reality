package com.trtr.petroleum;

import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.LiquidPort;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.PetroleumRules;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 油壶（docs/039）：从容器里灌满润滑油（250 mB），往轴承、齿轮箱上注油。站在一处，同一根轴上够得着的轴承一次浇一遍，
 * 缺多少加多少。矿物油撑得开油膜，摩擦比牛油小一半，几乎不磨（{@link com.trtr.process.Oiling}）。
 */
public final class OilCanItem extends Item {
    public OilCanItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    private static Mixture oilInside(ItemStack stack) {
        FluidContent content = stack.get(FluidModule.FLUID.get());
        return content == null ? Mixture.empty(com.trtr.chem.Heat.AMBIENT_K) : Oils.layer(content.toSolution());
    }

    public static double oilMb(ItemStack stack) {
        return Oils.volumeMb(oilInside(stack));
    }

    /** 倒出至多 mb 毫升，返回倒出了多少。 */
    public static double pourOut(ItemStack stack, double mb) {
        Mixture oil = oilInside(stack);
        double there = Oils.volumeMb(oil), out = Math.min(there, mb);
        if (out <= 0) return 0;
        stack.set(FluidModule.FLUID.get(), FluidContent.of(Oils.of(oil.scaled(1 - out / there))));
        return out;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        BlockEntity target = context.getLevel().getBlockEntity(context.getClickedPos());
        if (target instanceof MechanicalBlockEntity machine) {
            if (oilMb(stack) < 1) {
                if (player != null) player.displayClientMessage(Component.translatable("message.trtr.oil_can_empty"), true);
                return InteractionResult.CONSUME;
            }
            Mixture oil = oilInside(stack);
            double used = machine.journal().oilAround(player, Oils.volumeMb(oil));
            if (used <= 0) {
                if (player != null) player.displayClientMessage(Component.translatable("message.trtr.bearing.oiled_enough"), true);
                return InteractionResult.CONSUME;
            }
            stack.set(FluidModule.FLUID.get(), FluidContent.of(Oils.of(oil.scaled(Math.max(0, 1 - used / Oils.volumeMb(oil))))));
            context.getLevel().playSound(null, context.getClickedPos(), net.minecraft.sounds.SoundEvents.HONEY_DRINK,
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 1.4F);
            if (player != null) player.displayClientMessage(Component.translatable("message.trtr.oiled",
                    String.format(java.util.Locale.ROOT, "%.0f", oilMb(stack))), true);
            return InteractionResult.CONSUME;
        }
        if (target instanceof LiquidPort port && !(target instanceof MechanicalBlockEntity)) {
            double room = PetroleumRules.LAMP_TANK_MB - oilMb(stack);
            if (room < 1) return InteractionResult.PASS;
            Mixture offered = Oils.layer(port.peek(room));
            if (!PetroleumRules.lubricant(offered)) {
                if (player != null) player.displayClientMessage(Component.translatable("message.trtr.oil_can_not_lube"), true);
                return InteractionResult.CONSUME;
            }
            double volume = Math.min(room, Oils.volumeMb(offered));
            Mixture drained = Oils.layer(port.drain(volume));
            Mixture filled = oilInside(stack).plusAll(drained);
            stack.set(FluidModule.FLUID.get(), FluidContent.of(Oils.of(filled)));
            if (player != null) player.displayClientMessage(Component.translatable("message.trtr.oil_can_filled",
                    String.format(java.util.Locale.ROOT, "%.0f", oilMb(stack))), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.oil_can").withStyle(net.minecraft.ChatFormatting.GRAY));
        double mb = oilMb(stack);
        if (mb > 0) {
            lines.add(Component.translatable("tooltip.trtr.oil_can_level",
                    String.format(java.util.Locale.ROOT, "%.0f", mb)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }
}
