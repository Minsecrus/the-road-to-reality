package com.trtr.rockbreak;

import java.util.List;
import java.util.Locale;

import com.trtr.chem.IronProperties.Family;
import com.trtr.forge.Workpieces;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 石坯是什么岩石劈下来的（docs/019 石材）：软岩（砂岩、石灰岩、大理岩）铜凿就能修；
 * 硬岩（花岗岩、辉长岩、石英岩）熟铁凿啃不动，要钢凿；其余中等，铁凿钢凿都行。
 */
public enum StoneGrade {
    SOFT, MEDIUM, HARD;

    public static final double SOFT_BELOW = 3.6;
    public static final double HARD_FROM = 6.0;

    public static StoneGrade of(double hardness) {
        return hardness < SOFT_BELOW ? SOFT : hardness >= HARD_FROM ? HARD : MEDIUM;
    }

    /** 没有标记的（旧存档的石坯、方石）按中等。 */
    public static StoneGrade of(ItemStack stone) {
        String key = stone.get(RockBreakModule.STONE_GRADE.get());
        return "soft".equals(key) ? SOFT : "hard".equals(key) ? HARD : MEDIUM;
    }

    /** 从这样硬的岩石上劈下的一块石坯。中等的不写组件。 */
    public static ItemStack blank(double hardness) {
        ItemStack blank = new ItemStack(RockBreakModule.STONE_BLANK.get());
        StoneGrade grade = of(hardness);
        if (grade != MEDIUM) blank.set(RockBreakModule.STONE_GRADE.get(), grade.name().toLowerCase(Locale.ROOT));
        return blank;
    }

    public static boolean isChisel(ItemStack stack) {
        return stack.is(RockBreakModule.CHISELS) || stack.is(RockBreakModule.COPPER_CHISEL.get());
    }

    /** 这把凿子修得动这块石头吗。 */
    public boolean cutBy(ItemStack chisel) {
        if (chisel.is(RockBreakModule.COPPER_CHISEL.get())) return this == SOFT;
        return this != HARD || Workpieces.family(chisel) == Family.STEEL;
    }

    /** 石坯：提示里写要什么凿子。 */
    public static final class BlankItem extends Item {
        public BlankItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.trtr.stone_blank." + StoneGrade.of(stack).name().toLowerCase(Locale.ROOT))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** 铜凿：只修软石。 */
    public static final class CopperChiselItem extends Item {
        public CopperChiselItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.trtr.copper_chisel").withStyle(ChatFormatting.GRAY));
        }
    }
}
