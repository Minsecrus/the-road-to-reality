package com.trtr.life;

import com.trtr.chem.Fats;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.TRTRComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * 油脂这本账在物品上的那一头（docs/020「纤维与油脂」）：一件生脂、牛油、植物油里是多少甘油三酯，
 * 由 {@link Fats} 记成分，重量、体积、热量因此都从这一份算出来。从前重量表里另写着"油脂一件 0.2 kg"，
 * 删了：两本账总有一天对不上。
 *
 * <p>于是三处从前各写各的数现在读同一份：油灯亮多久（烧的焦耳 ÷ 灯的功率）、抹开多少毫升（体积 ÷ 密度）、
 * 算不算矿物油（{@link Fats#mineral}）。猪油比牛油软、植物油常温是液体，也都是成分自己说的。
 */
public final class Tallow {
    /**
     * 油榨一格装几件籽。一次压四格共十二件：油籽含油四成四（{@link Fats#SEED_OIL_SHARE}），十二件合半公斤上下的籽，
     * 榨得出 0.22 kg 油，正好一件。从前四件籽出一件油，油比籽还重，是凭空长出来的。
     */
    public static final int SEEDS_PER_FILL = 3;

    /** 真实的一小时合多少刻：一天 24 h = 24000 刻。 */
    private static final double TICKS_PER_HOUR = 24000.0 / 24;

    /** 没有记成分的油（旧存档、别的模组登记进 engine_lubricants 的东西）按一件 250 mL 算，和一件牛油一样。 */
    public static final double UNKNOWN_MB = 250;

    /** 一件生脂：牛羊的板油。 */
    public static Mixture rawFat(Substance fat) {
        return Mixture.of(Heat.AMBIENT_K, fat, Fats.ITEM_MOL).plus(TRTRSubstances.WATER, Fats.RAW_WATER_MOL);
    }

    /** 没有记来历的生脂、牛油按牛羊脂算。 */
    public static Mixture composition(ItemStack stack) {
        if (stack.is(LifeModule.RAW_FAT.get())) return rawFat(Fats.TRISTEARIN);
        if (stack.is(LifeModule.TALLOW.get())) return Mixture.of(Heat.AMBIENT_K, Fats.TRISTEARIN, Fats.ITEM_MOL);
        if (stack.is(LifeModule.PLANT_OIL.get())) return Mixture.of(Heat.AMBIENT_K, Fats.TRIOLEIN, Fats.ITEM_MOL);
        return null;
    }

    /**
     * 做出这样一件来，带上成分。和这种东西不记成分时一模一样的就不记，好和旧存档、别人做的叠在一起
     * （和浇锭的规矩一样，见 {@link Compositions#ingot}）。
     */
    public static ItemStack of(ItemLike item, Mixture mixture) {
        ItemStack plain = new ItemStack(item);
        Composition made = Composition.of(mixture);
        if (made.equals(Composition.of(Compositions.of(plain)))) return plain;
        plain.set(TRTRComponents.COMPOSITION.get(), made);
        return plain;
    }

    /** 这件东西里的油，烧得着的那些。 */
    public static Mixture oil(ItemStack stack) {
        return Compositions.of(stack).filter(Oils::isOil);
    }

    /** 这件油抹得开多少毫升；没记成分的按一件 250 mL。 */
    public static double millilitres(ItemStack stack) {
        Mixture oil = oil(stack);
        return oil.isEmpty() ? UNKNOWN_MB : Fats.millilitres(oil);
    }

    /** 这件油算不算矿物油：成分说了算。 */
    public static boolean mineral(ItemStack stack) {
        return Fats.mineral(Compositions.of(stack));
    }

    /** 一件油在灯里亮多少刻。没记成分的按一天。 */
    public static int lampTicks(ItemStack stack) {
        double hours = Fats.lampHours(oil(stack));
        return hours <= 0 ? (int) (24 * TICKS_PER_HOUR) : (int) Math.round(hours * TICKS_PER_HOUR);
    }

    public static void init() {
        Fats.bootstrap();
        Compositions.registerDefault(Tallow::composition);
    }

    private Tallow() {}
}
