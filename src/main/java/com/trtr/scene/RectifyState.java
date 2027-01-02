package com.trtr.scene;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Substance;
import com.trtr.component.MixtureNbt;
import com.trtr.semiconductor.Chlorosilanes;
import com.trtr.semiconductor.Dopant;
import com.trtr.semiconductor.RectifyingColumnBlockEntity;
import com.trtr.semiconductor.Trace;
import net.minecraft.nbt.CompoundTag;

/**
 * 精馏柱此刻的样子，和换一档回流、多叠几节会怎样：都问 {@link Chlorosilanes}，和它自己收的时候是同一条算法。
 *
 * @param heart     还收得出几 mol 好的
 * @param ratio     电网给得出几成，0 是没电
 * @param receiving 正接着的那瓶满了几成
 */
public record RectifyState(Mixture pot, int sections, int reflux, double heart, double kelvin, double ratio, int bottles, double receiving, int full) {
    public static final RectifyState NONE = new RectifyState(Mixture.empty(Heat.AMBIENT_K), 0, 0, 0, Heat.AMBIENT_K, 0, 0, 0, 0);
    /** 做晶体管的硅、锗，杂质每立方厘米不过 10¹⁴ 个：比基区掺进去的 10¹⁶ 少两个数量级，就不碍事。只在图上画一条线。 */
    public static final double CLEAN = 1e14;

    public static RectifyState of(RectifyingColumnBlockEntity column) {
        return new RectifyState(column.pot(), column.sections(), column.reflux(), column.heartLeft(), column.temperatureK(), column.powerRatio(), column.bottles(), column.receiving(), column.filled().size());
    }

    /** 釜里要蒸的那一种；没有是 null。 */
    public Substance product() {
        double silane = pot.amountOf(com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE), germane = pot.amountOf(com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_TETRACHLORIDE);
        return silane <= 1e-6 && germane <= 1e-6 ? null
                : silane >= germane ? com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE : com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_TETRACHLORIDE;
    }

    public double level() {
        return Oils.volumeMb(pot) / RectifyingColumnBlockEntity.POT_MB;
    }

    public boolean boiling() {
        return product() != null && ratio > 0 && sections > 0 && kelvin >= Chlorosilanes.boilK(pot) - 1;
    }

    /** 柱顶几度：爬到那里的蒸气是什么成分，就是那样的混合物沸腾的温度。 */
    public double topK() {
        return product() == null ? kelvin : Math.min(kelvin, Chlorosilanes.boilK(Chlorosilanes.risen(pot, product(), sections, Chlorosilanes.REFLUX[reflux])));
    }

    /** 收到的里头还有多少杂质：叠 sections 节、用第 reflux 档回流。 */
    public Trace made(int sections, int reflux) {
        Substance product = product() == null ? com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE : product();
        return Chlorosilanes.distilled(RectifyingColumnBlockEntity.crude(product), product.boilK(), sections, Chlorosilanes.REFLUX[reflux]);
    }

    /** 最脏的那一种，每立方厘米几个。 */
    public static double worst(Trace trace) {
        double worst = 0;
        for (Dopant dopant : Dopant.values()) worst = Math.max(worst, trace.of(dopant));
        return worst;
    }

    /** 第 reflux 档收满一瓶要几秒；没电照有电算。 */
    public double secondsPerBottle(int reflux) {
        Substance product = product() == null ? com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE : product();
        return RectifyingColumnBlockEntity.bottleMol(product) / Chlorosilanes.collected(RectifyingColumnBlockEntity.WATTS * (ratio > 0 ? ratio : 1), RectifyingColumnBlockEntity.heatPerMol(product), Chlorosilanes.REFLUX[reflux]);
    }

    public double bottlesLeft() {
        return product() == null ? 0 : heart / RectifyingColumnBlockEntity.bottleMol(product());
    }

    /** 硼、镓、铟、磷、砷、金属在图上各是什么颜色，和 {@link Dopant} 一个顺序。 */
    private static final int[] COLOURS = {0xff6a5a, 0xd8d060, 0xe0a060, 0xb58cff, 0x7fd88a, 0xaab4ba};

    /** 画面要的那些。 */
    public RectifyScene.View view() {
        java.util.List<RectifyScene.Line> lines = new java.util.ArrayList<>();
        for (Dopant dopant : Dopant.values()) {
            double[] log = new double[Chlorosilanes.MAX_SECTIONS + 1];
            for (int i = 0; i < log.length; i++) log[i] = Math.log10(Math.max(1, made(i, reflux).of(dopant)));
            if (log[0] > 1) lines.add(new RectifyScene.Line(COLOURS[dopant.ordinal()], log));
        }
        java.util.List<RectifyScene.Step> steps = new java.util.ArrayList<>();
        double slowest = secondsPerBottle(Chlorosilanes.REFLUX.length - 1);
        for (int i = 0; i < Chlorosilanes.REFLUX.length; i++) {
            steps.add(new RectifyScene.Step(Chlorosilanes.REFLUX[i], (18 - Math.log10(Math.max(1, worst(made(Math.max(1, sections), i))))) / 10, secondsPerBottle(i) / slowest));
        }
        return new RectifyScene.View(sections, Chlorosilanes.MAX_SECTIONS, level(), boiling(), kelvin, topK(), bottles, receiving, full, lines, Math.log10(CLEAN), steps, reflux);
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.put("pot", MixtureNbt.write(pot));
        tag.putInt("sections", sections);
        tag.putInt("reflux", reflux);
        tag.putDouble("heart", heart);
        tag.putDouble("kelvin", kelvin);
        tag.putDouble("ratio", ratio);
        tag.putInt("bottles", bottles);
        tag.putDouble("receiving", receiving);
        tag.putInt("full", full);
        return tag;
    }

    public static RectifyState read(CompoundTag tag) {
        return !tag.contains("pot") ? NONE : new RectifyState(MixtureNbt.read(tag.getCompound("pot")), tag.getInt("sections"), Math.floorMod(tag.getInt("reflux"), Chlorosilanes.REFLUX.length), tag.getDouble("heart"),
                tag.getDouble("kelvin"), tag.getDouble("ratio"), tag.getInt("bottles"), tag.getDouble("receiving"), tag.getInt("full"));
    }
}
