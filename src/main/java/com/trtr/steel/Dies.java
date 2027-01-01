package com.trtr.steel;

import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.CastForm;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.DieForging;
import com.trtr.process.Forging;
import com.trtr.process.Forging.Product;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 锻模刻的是什么：锻打成品里不用焊合的那些，还有齿轮坯。 */
public final class Dies {
    /** 一种模：几根料，出几件什么。 */
    public record Shape(String key, int bars, int count) {
        public Item item() {
            Product product = product();
            return product == null ? IronworksModule.GEAR_BLANK.get() : Workpieces.itemOf(product);
        }

        @Nullable
        private Product product() {
            for (Product product : Product.values()) if (product.key().equals(key)) return product;
            return null;
        }
    }

    /** 锻出来的齿轮坯顺着料的纤维，没有铸件的孔。 */
    private static final Shape GEAR = new Shape("gear_blank", CastForm.GEAR_BLANK.ingots(), 1);

    @Nullable
    private static Shape of(@Nullable Product product) {
        return product == null || product.needsWeld() || product.stock() != Forging.Stock.BAR || product == Product.PLATE ? null : new Shape(product.key(), product.bars(), product.count());
    }

    /** 照这件样品刻得出哪种模；刻不出返回 null。 */
    @Nullable
    public static Shape copied(ItemStack sample) {
        return sample.is(IronworksModule.GEAR_BLANK.get()) ? GEAR : of(Workpieces.productOf(sample));
    }

    /** 这副模、这块画了线的模坯刻的是什么。 */
    @Nullable
    public static Shape shape(ItemStack die) {
        String key = die.get(SteelModule.DIE.get());
        if (key == null) return null;
        if (key.equals(GEAR.key())) return GEAR;
        for (Product product : Product.values()) if (product.key().equals(key)) return of(product);
        return null;
    }

    /** 模坯刻成了模：形状、含碳跟过去。 */
    public static ItemStack sunk(ItemStack blank, ItemStack die) {
        die.set(SteelModule.DIE.get(), blank.get(SteelModule.DIE.get()));
        die.set(ForgeComponents.CARBON.get(), Profile.uniform(IronProperties.carbonPercent(Compositions.of(die))));
        return die;
    }

    /** 锻一件：成品和飞边。billet 是一根料，带着成分和温度。 */
    static ItemStack[] forged(Shape shape, ItemStack billet) {
        Mixture whole = Compositions.of(billet).scaled(shape.bars());
        ItemStack piece = billet.copyWithCount(1);
        Workpieces.setComposition(piece, whole.scaled(1 - DieForging.FLASH));
        return new ItemStack[] {Workpieces.convert(piece, shape.item(), shape.count()), IronworksModule.chips(whole.scaled(DieForging.FLASH))};
    }

    private Dies() {}
}
