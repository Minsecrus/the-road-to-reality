package com.trtr.fit;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.Size;
import com.trtr.process.Wear;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 哪些零件有要配合的尺寸，是哪一种配合，做成了什么样。 */
public final class Parts {
    public enum Feature {
        /** 轴颈。 */
        JOURNAL,
        /** 轴瓦的孔。 */
        SEAT,
        /** 机架上刨平、镗正的轴承座：没有轴瓦时轴直接转在里面，有轴瓦时它歪多少轴就歪多少。 */
        FRAME,
        /** 气缸：只看圆不圆，活塞是照着它配的。 */
        CYLINDER,
        GEAR, SCREW,
        /** 阀面、量规：只看平不平。 */
        FACE;

        /** 尺寸要和别的零件对得上；别的只看形状。 */
        public boolean mates() {
            return this == JOURNAL || this == SEAT || this == FRAME;
        }
    }

    /** 不是要配合的零件返回 null。 */
    @Nullable
    public static Feature feature(ItemStack stack) {
        if (stack.is(IronworksModule.STEEL_SHAFT.get())) return Feature.JOURNAL;
        if (stack.is(IronworksModule.TURNED_BUSHING.get()) || stack.is(IronworksModule.BEARING.get())
                || stack.is(com.trtr.arms.ArmsModule.CERAMIC_BUSHING.get())) return Feature.SEAT;
        if (stack.is(IronworksModule.MACHINED_FRAME.get())) return Feature.FRAME;
        if (stack.is(IronworksModule.ROUGH_CYLINDER.get()) || stack.is(IronworksModule.BORED_CYLINDER.get())) return Feature.CYLINDER;
        if (stack.is(IronworksModule.CUT_GEAR.get())) return Feature.GEAR;
        if (IronworksModule.isScrew(stack)) return Feature.SCREW;
        if (stack.is(IronworksModule.VALVE_GEAR.get()) || stack.is(FitModule.LIMIT_GAUGE.get())) return Feature.FACE;
        return null;
    }

    /** 做成了什么样。没有记录的（旧存档、行商、战利品箱）按从前的做法折算：尺寸是合的，形状看它当年要哪一档机床。 */
    public static Size size(ItemStack stack) {
        Size made = stack.get(FitModule.SIZE.get());
        return made != null ? made : new Size(0, usualForm(stack));
    }

    private static int usualForm(ItemStack stack) {
        // Smeaton found a cast cylinder out of round by more than a finger's breadth; eight millimetres on this smaller one.
        if (stack.is(IronworksModule.ROUGH_CYLINDER.get())) return 8000;
        if (stack.is(IronworksModule.TURNED_BUSHING.get()) || stack.is(IronworksModule.CRUDE_LEAD_SCREW.get())) return 250;
        if (stack.is(IronworksModule.BORED_CYLINDER.get())) return 125;
        if (stack.is(IronworksModule.LEAD_SCREW.get())) return 80;
        if (stack.is(FitModule.LIMIT_GAUGE.get())) return 20; // filed by hand, as Hall's were at Harpers Ferry
        if (stack.is(com.trtr.arms.ArmsModule.CERAMIC_BUSHING.get())) return 40;
        if (stack.is(IronworksModule.BEARING.get()) || stack.is(IronworksModule.VALVE_GEAR.get())) return 5;
        return 32;
    }

    /** 这件量具自己偏了多少，微米：正的是照它做出来的东西偏大。量规偏的是锉的时候差的那一点；千分尺读数偏大，做出来就偏小。 */
    public static double deviation(ItemStack measure) {
        if (measure.is(FitModule.LIMIT_GAUGE.get())) return size(measure).spare();
        return measure.is(com.trtr.knowledge.KnowledgeModule.MICROMETER.get()) ? -com.trtr.knowledge.InstrumentItem.zero(measure) : 0;
    }

    /** 尺寸偏大 microns 的一件，按余量算是多少：轴粗了是多留了料，孔大了是切多了。不讲究尺寸的零件是 0。 */
    public static double spareOf(@Nullable Feature feature, double microns) {
        return feature == null || !feature.mates() ? 0 : feature == Feature.JOURNAL ? microns : -microns;
    }

    /** 写上尺寸；和没有记录的一样就不写，好和旧的叠在一起。 */
    public static ItemStack sized(ItemStack stack, Size size) {
        stack.remove(FitModule.SIZE.get());
        if (!size(stack).equals(size)) stack.set(FitModule.SIZE.get(), size);
        return stack;
    }

    /** 轴在这样的瓦里转，瓦比纯铜耐磨几倍：硬一级耐磨一倍（process.Wear），青铜、黄铜看成分，磨出来的钢瓦、铸铁孔硬得多。 */
    public static double hardness(ItemStack seat) {
        Mixture metal = Compositions.of(seat);
        if (metal.isEmpty()) return 1;
        // Steel is as hard as its heat treatment left it, and on a cased shaft only the skin rubs.
        return Wear.pascals(steel(metal) ? com.trtr.forge.Workpieces.hardness(seat) : Wear.hardness(metal)) / Wear.pascals(Wear.COPPER);
    }

    private static boolean steel(Mixture metal) {
        return metal.weightPercent(com.trtr.chem.Element.FE) >= 50 && com.trtr.chem.IronProperties.carbonPercent(metal) < 2;
    }

    /** 淬火要变形：一头先凉一头后凉，轴弯、齿轮翘，微米。水里凉得急，翘得多；油里少。磨一道就正了。 */
    public static void warp(ItemStack part, com.trtr.chem.IronProperties.Quench medium) {
        if (feature(part) == null) return;
        double warped = switch (medium) {
            case AIR -> 0;
            case OIL -> 40;
            case WATER -> 120;
            case BRINE -> 160;
        };
        Size was = size(part);
        sized(part, Size.of(was.spare(), Math.hypot(was.form(), warped)));
    }

    /**
     * 这件零件扛着负载时，顶得上里面有百分之几的空洞（{@link com.trtr.process.Soundness#cracking} 照它算）。铸件就看空洞；
     * 钢件硬的经得住，孔边上裂得慢；淬完没回火的、晶粒粗大的脆，自己就会裂。
     */
    public static double weakness(ItemStack part) {
        double voids = com.trtr.ironworks.Castings.flaw(part).voids();
        if (feature(part) == Feature.CYLINDER || !steel(Compositions.of(part))) return voids;
        return voids / com.trtr.forge.Workpieces.endurance(part) + 5 * Math.max(0, 0.5 - com.trtr.forge.Workpieces.toughness(part, false));
    }

    /** 一副瓦受着轴的那一面：轴颈直径 × 十厘米长，cm²。 */
    private static final double FACE_CM2 = com.trtr.process.Fits.JOURNAL_MM / 10 * 10;

    /** 从这件瓦上去掉 microns 微米厚的一层：瓦轻了多少，返回的屑就有多少。 */
    public static Mixture shave(ItemStack seat, double microns) {
        Mixture metal = Compositions.of(seat);
        double volume = com.trtr.chem.MaterialProperties.volumeCm3(metal);
        if (microns <= 0 || volume <= 0) return Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        seat.set(com.trtr.TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(metal.scaled(1 - Math.min(0.9, microns * 1e-4 * FACE_CM2 / volume))));
        return metal.minus(Compositions.of(seat)).scaled(seat.getCount());
    }

    private Parts() {}
}
