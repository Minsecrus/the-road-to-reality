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
 * 测温锥（docs/022、docs/055 第 53 条）：分号数档位（06 / 1 / 6 / 10 号，对应 1000～1350 K），
 * 未进窑前可潜行右键换号；进窑后随窑位温度由直立 → 微弯 → 弯倒 → 塌平，事后一眼看出窑角欠烧还是整窑火力不足，
 * 同时保留 ±20 K 的最高温度读数。
 */
public class PyrometricConeItem extends Item {
    public enum ConeGrade {
        CONE_06("06", 1000),
        CONE_1("1", 1150),
        CONE_6("6", 1250),
        CONE_10("10", 1350);

        private final String code;
        private final int kelvin;

        ConeGrade(String code, int kelvin) {
            this.code = code;
            this.kelvin = kelvin;
        }

        public String code() { return code; }
        public int kelvin() { return kelvin; }

        public ConeGrade next() {
            ConeGrade[] all = values();
            return all[(ordinal() + 1) % all.length];
        }
    }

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

    /** 这只锥的号数，未设置时默认 1 号锥（1150 K）。 */
    public static ConeGrade grade(ItemStack stack) {
        int idx = stack.getOrDefault(KnowledgeModule.CONE_GRADE.get(), ConeGrade.CONE_1.ordinal());
        ConeGrade[] all = ConeGrade.values();
        return all[Math.clamp(idx, 0, all.length - 1)];
    }

    public static void setGrade(ItemStack stack, ConeGrade grade) {
        if (grade == ConeGrade.CONE_1) stack.remove(KnowledgeModule.CONE_GRADE.get());
        else stack.set(KnowledgeModule.CONE_GRADE.get(), grade.ordinal());
    }

    /** 这只锥记下的最高窑温，K；没进过热窑为 0。 */
    public static int peak(ItemStack stack) {
        return stack.getOrDefault(KnowledgeModule.PEAK_TEMPERATURE.get(), 0);
    }

    /** 肉眼可见的弯曲档位：0 直立，1 微弯，2 弯倒，3 塌平过烧。 */
    public static int bendStage(ItemStack stack) {
        int p = peak(stack);
        if (p == 0) return 0;
        int target = grade(stack).kelvin();
        if (p < target - 100) return 0;
        if (p < target) return 1;
        if (p < target + 120) return 2;
        return 3;
    }

    public static Component reading(ItemStack stack) {
        int peak = peak(stack);
        if (peak == 0) {
            return Component.translatable("message.trtr.knowledge.cone_straight");
        }
        return Component.translatable("message.trtr.knowledge.cone_bent", peak, Describing.CONE_STEP_K);
    }

    public static Component gradeLabel(ItemStack stack) {
        ConeGrade g = grade(stack);
        String bendKey = switch (bendStage(stack)) {
            case 1 -> "leaning";
            case 2 -> "bent";
            case 3 -> "flat";
            default -> "upright";
        };
        return Component.translatable("tooltip.trtr.knowledge.cone_grade", g.code(), g.kelvin(),
                Component.translatable("tooltip.trtr.knowledge.cone_state." + bendKey));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSecondaryUseActive() && peak(stack) == 0) {
            if (!level.isClientSide()) {
                ConeGrade next = grade(stack).next();
                setGrade(stack, next);
                player.displayClientMessage(Component.translatable("message.trtr.knowledge.cone_grade_set", next.code(), next.kelvin()), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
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
        lines.add(gradeLabel(stack).copy().withStyle(bendStage(stack) == 0 ? ChatFormatting.GRAY : ChatFormatting.YELLOW));
        lines.add(reading(stack).copy().withStyle(peak(stack) == 0 ? ChatFormatting.DARK_GRAY : ChatFormatting.GOLD));
    }
}
