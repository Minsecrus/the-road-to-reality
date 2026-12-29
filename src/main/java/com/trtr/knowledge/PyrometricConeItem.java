package com.trtr.knowledge;

import java.util.List;

import com.trtr.crafting.KilnRecipes;
import com.trtr.process.Describing;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 测温锥（docs/022）：到温即弯倒，事后读出窑里到过的最高温度，±20 K。
 * 接在 KilnRecipes 上：窑每保温一轮，锥就把当时的窑温（高于已记的才算）记到组件里。
 */
public class PyrometricConeItem extends Item {
    public static final KilnRecipes.Rule KILN_RULE = new KilnRecipes.Rule() {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.getItem() instanceof PyrometricConeItem;
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            int reading = Describing.coneReading(temperatureK);
            if (reading <= peak(stack)) {
                return null;
            }
            ItemStack bent = stack.copy();
            bent.set(KnowledgeModule.PEAK_TEMPERATURE.get(), reading);
            return bent;
        }
    };

    public PyrometricConeItem(Properties properties) {
        super(properties);
    }

    /** 这只锥记下的最高窑温，K；没进过热窑为 0。 */
    public static int peak(ItemStack stack) {
        return stack.getOrDefault(KnowledgeModule.PEAK_TEMPERATURE.get(), 0);
    }

    public static Component reading(ItemStack stack) {
        int peak = peak(stack);
        return peak == 0 ? Component.translatable("message.trtr.knowledge.cone_straight")
                : Component.translatable("message.trtr.knowledge.cone_bent", peak, Describing.CONE_STEP_K);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            server.displayClientMessage(reading(stack), true);
            if (peak(stack) > 0) {
                Notebook.reading(server, "pyrometric_cone", "message.trtr.knowledge.cone_bent",
                        String.valueOf(peak(stack)), String.valueOf(Describing.CONE_STEP_K));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.knowledge.pyrometric_cone").withStyle(ChatFormatting.GRAY));
        lines.add(reading(stack).copy().withStyle(peak(stack) == 0 ? ChatFormatting.DARK_GRAY : ChatFormatting.GOLD));
    }
}
