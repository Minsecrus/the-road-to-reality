package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.trtr.semiconductor.Wafer.Layer;
import com.trtr.semiconductor.Wafer.Surface;

/**
 * 硅片上的平面工艺：氧化、开窗、扩散（Frosch, Derick 1957；Hoerni 1959）。
 * 锗做不了：二氧化锗遇水就化，长不出能当掩模、能护住结的氧化层。
 */
public final class Planar {
    /** 炉子里的一秒当一分钟。温度、浓度、扩散系数都是真的，只有时间压缩。 */
    public static final double PROCESS_SECONDS = 60;
    /** 低到这个温度以下，扩散和氧化慢得看不出来，K。 */
    public static final double PROCESS_K = 1100;

    public enum Ambient { INERT, OXYGEN, STEAM }

    /** 挡住掺杂要多厚的氧化层，nm：磷走得快，硼慢。1100 ℃、一小时上下（Wolf, Tauber, Silicon Processing）。 */
    static double maskNeeded(Dopant dopant) {
        return dopant == Dopant.BORON ? 60 : 250;
    }

    /** 曝光前氧化层至少要这么厚，否则刻出来的窗挡不住下一次扩散。 */
    public static final double FIELD_OXIDE = 250;

    /**
     * 氧化 dt 秒以后的厚度，nm：Deal, Grove 1965，x² + A·x = B·(t + τ)，(111) 硅片。
     * 薄的时候按时间成正比，厚了氧气要穿过已有的氧化层，按时间的平方根。
     */
    public static double oxidised(double nm, double kelvin, double seconds, Ambient ambient) {
        if (ambient == Ambient.INERT || kelvin < PROCESS_K) return nm;
        boolean steam = ambient == Ambient.STEAM;
        double kt = Semiconductor.BOLTZMANN_EV * kelvin;
        double b = steam ? 386 * Math.exp(-0.78 / kt) : 772 * Math.exp(-1.23 / kt); // µm²/h
        double linear = steam ? 1.63e8 * Math.exp(-2.05 / kt) : 6.23e6 * Math.exp(-2.0 / kt); // B/A, µm/h
        double a = b / linear;
        double x = nm / 1000;
        double done = (x * x + a * x) / b + seconds / 3600;
        return 1000 * (-a + Math.sqrt(a * a + 4 * b * done)) / 2;
    }

    /**
     * 炉里的一秒。source 是源那一头放着的掺杂剂，没有是 null。
     */
    public static Wafer second(Wafer wafer, double kelvin, Ambient ambient, Dopant source) {
        if (wafer.material() != Semiconductor.SILICON || kelvin < PROCESS_K) return wafer;
        if (wafer.work().resist() != 0) return wafer.spoilt("burnt_resist");
        if (wafer.work().metal()) return kelvin > 933 ? wafer.spoilt("melted_metal") : wafer;
        Surface surface = wafer.surface();
        List<Layer> layers = new ArrayList<>();
        for (Layer layer : wafer.layers()) {
            layers.add(new Layer(layer.dopant(), layer.dose(), layer.dt() + layer.dopant().diffusivity(kelvin) * PROCESS_SECONDS));
        }
        Wafer next = wafer;
        if (source != null) {
            boolean open = surface.window() || surface.oxide() < 5;
            boolean leaks = !open && surface.oxide() < maskNeeded(source) || surface.oxide() >= 5 && !source.maskedByOxide()
                    || surface.window() && surface.oxide() < maskNeeded(source);
            if (leaks) next = next.spoilt(source.maskedByOxide() ? "thin_oxide" : "oxide_transparent");
            if (open || leaks) deposit(layers, source, kelvin);
        }
        // In oxygen the window heals; from then on the new oxide in it is the thinnest place on the wafer, and that is what is kept.
        boolean heals = surface.window() && ambient != Ambient.INERT && source == null;
        double oxide = oxidised(heals ? 0 : surface.oxide(), kelvin, PROCESS_SECONDS, ambient);
        boolean window = surface.window() && !heals;
        return next.withLayers(layers).withSurface(new Surface(surface.micron(), surface.damage(), oxide, window, surface.defects()));
    }

    /** 表面一直保持在固溶极限（有源）：进去的量 = 2·C·√(Dt/π)，随时间的平方根涨。 */
    private static void deposit(List<Layer> layers, Dopant source, double kelvin) {
        double dt = source.diffusivity(kelvin) * PROCESS_SECONDS;
        int top = layers.size() - 1;
        if (top < 0 || layers.get(top).dopant() != source) {
            layers.add(new Layer(source, 2 * source.limit() * Math.sqrt(dt / Math.PI), dt));
            return;
        }
        Layer layer = layers.get(top);
        layers.set(top, new Layer(source, Math.max(layer.dose(), 2 * source.limit() * Math.sqrt(layer.dt() / Math.PI)), layer.dt()));
    }

    // —— 光刻 ——

    /** 涂胶。不能涂返回原因（译文键的末段），能涂返回 null。 */
    public static String refusesResist(Wafer wafer) {
        if (wafer.material() != Semiconductor.SILICON) return "germanium_oxide";
        if (!wafer.work().flaw().isEmpty()) return "spoilt";
        if (wafer.work().resist() != 0) return "already_coated";
        if (wafer.surface().damage() > 0) return "rough";
        if (wafer.surface().window()) return "window_open";
        return wafer.surface().oxide() < FIELD_OXIDE ? "no_oxide" : null;
    }

    public static Wafer coated(Wafer wafer) {
        return wafer.withWork(wafer.work().withResist(1));
    }

    /** 曝光、显影：胶上印出下一块版的图。版次不能中途换图。 */
    public static Wafer exposed(Wafer wafer, Optional<ChipDesign> design) {
        if (wafer.work().masks() > 0 && !wafer.work().design().equals(design)) return wafer.withWork(wafer.work().exposed(design)).spoilt("other_mask");
        return wafer.withWork(wafer.work().exposed(design));
    }

    // —— 腐蚀 ——

    /** 一次抛光腐蚀带走两面各多少，µm。 */
    public static final double ETCH_MICRON = 20;

    /** 氢氟酸加硝酸：整片往下溶，锯磨的碎裂层没了；有图形的片子全毁。 */
    public static Wafer etched(Wafer wafer) {
        Surface surface = wafer.surface();
        if (!wafer.layers().isEmpty() || wafer.work().bead() > 0 || wafer.work().masks() > 0) return wafer.spoilt("etched_away");
        double left = surface.micron() - 2 * ETCH_MICRON;
        if (left <= 20) return wafer.spoilt("etched_away");
        return wafer.withSurface(new Surface(left, Math.max(0, surface.damage() - ETCH_MICRON), 0, false, 0)).withWork(Wafer.Work.NONE);
    }

    /** 只有氢氟酸：吃氧化层不吃硅。有曝过光的胶就只开窗，没有胶就整片褪掉。 */
    public static Wafer stripped(Wafer wafer) {
        Surface surface = wafer.surface();
        if (wafer.work().metal()) return wafer.spoilt("etched_away");
        if (wafer.work().resist() == 1) return wafer; // the resist covers everything
        if (wafer.work().resist() == 2) {
            return wafer.withSurface(new Surface(surface.micron(), surface.damage(), surface.oxide(), true, surface.defects()))
                    .withWork(wafer.work().withResist(0));
        }
        return wafer.withSurface(new Surface(surface.micron(), surface.damage(), 0, false, surface.defects()));
    }

    /** 清水冲洗：浮在表面、还没印进图里的灰冲得掉。 */
    public static Wafer rinsed(Wafer wafer) {
        Surface surface = wafer.surface();
        return wafer.work().resist() != 0 || wafer.work().masks() > 0 ? wafer
                : wafer.withSurface(new Surface(surface.micron(), surface.damage(), surface.oxide(), surface.window(), 0));
    }

    private Planar() {}
}
