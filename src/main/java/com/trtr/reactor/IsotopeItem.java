package com.trtr.reactor;

import com.trtr.life.Soils;
import com.trtr.process.CropNeeds;
import com.trtr.process.RadiationRules;
import com.trtr.process.SoilRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 示踪磷：硫在堆里吃一个中子、吐一个质子，变成磷 32。浇在庄稼根边，拿计数器在叶子上一量，
 * 就知道它吸走了多少、地里还缺什么（1930 年代末起农学就这样查施肥）。半衰期两星期，过了几个就没用了。
 */
public class IsotopeItem extends Item {
    /** 照够这么多 MW·s（为玩而定：一兆瓦的堆照一分钟）。 */
    public static final double MEGAWATT_SECONDS = 60;
    /** 新照出来的一瓶，一米外 mSv/h：磷 32 只放贝塔，隔着瓶子剩不下多少。 */
    static final double STRENGTH = 0.02;
    private static final double USELESS = 0.05;

    public IsotopeItem(Properties properties) {
        super(properties);
    }

    static ItemStack activated(long now) {
        ItemStack stack = new ItemStack(ReactorModule.PHOSPHORUS_TRACER.get());
        stack.set(ReactorModule.MADE_AT.get(), now);
        return stack;
    }

    static double left(ItemStack stack, long now) {
        Long made = stack.get(ReactorModule.MADE_AT.get());
        return made == null ? 1 : RadiationRules.remaining(RadiationRules.days(now - made), RadiationRules.PHOSPHORUS_32_DAYS);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState state = context.getLevel().getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock)) return InteractionResult.PASS;
        if (context.getLevel() instanceof ServerLevel level && context.getPlayer() != null) {
            if (left(context.getItemInHand(), level.getGameTime()) < USELESS) {
                context.getPlayer().displayClientMessage(Component.translatable("message.trtr.tracer.decayed"), true);
                return InteractionResult.CONSUME;
            }
            SoilRules.Soil soil = Soils.get(level, pos.below());
            SoilRules.Needs needs = CropNeeds.of(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            double[] have = {100 * soil.fullN(), 100 * soil.fullP(), 100 * soil.fullK()}, want = {100 * needs.needN(), 100 * needs.needP(), 100 * needs.needK()};
            int worst = -1;
            for (int i = 0; i < 3; i++) if (have[i] < want[i] && (worst < 0 || have[i] / want[i] < have[worst] / want[worst])) worst = i;
            context.getItemInHand().consume(1, context.getPlayer());
            context.getPlayer().displayClientMessage(Component.translatable("message.trtr.tracer", state.getBlock().getName(),
                    Math.round(have[0]), Math.round(want[0]), Math.round(have[1]), Math.round(want[1]), Math.round(have[2]), Math.round(want[2]),
                    Component.translatable("message.trtr.tracer.lacks." + (worst < 0 ? "nothing" : worst == 0 ? "n" : worst == 1 ? "p" : "k"))), false);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (context.level() != null) lines.add(Component.translatable("tooltip.trtr.phosphorus_tracer.left",
                Math.round(100 * left(stack, context.level().getGameTime()))).withStyle(ChatFormatting.GRAY));
    }
}
