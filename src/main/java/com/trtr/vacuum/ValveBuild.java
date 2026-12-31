package com.trtr.vacuum;

import java.util.Locale;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.circuit.Part;
import com.trtr.vacuum.ValveRules.Anode;
import com.trtr.vacuum.ValveRules.Cathode;
import com.trtr.vacuum.VacuumRules.Getter;
import org.jetbrains.annotations.Nullable;

/**
 * 一只管子是怎么做的：芯柱、没抽气的毛坯和成品都带着它（组件 trtr:valve_build），性能从这里算。不可变。
 *
 * @param glass     芯柱的玻璃（GlassRules.GlassType 的 key）
 * @param lead      引线是什么：platinum、nickel_iron、tungsten、copper
 * @param expansion 引线的膨胀系数，1e-6/K
 * @param pitch     栅极螺距的档，-1 是没有栅极
 * @param screen    玻壳里涂了荧光粉
 */
public record ValveBuild(String glass, String lead, double expansion, boolean annealed, @Nullable Cathode cathode, int filament, int pitch,
        @Nullable Anode anode, int gap, Getter getter, boolean screen) {

    private static <E extends Enum<E>> Optional<String> key(@Nullable E value) {
        return value == null ? Optional.empty() : Optional.of(value.name().toLowerCase(Locale.ROOT));
    }

    private static <E extends Enum<E>> E of(Class<E> type, Optional<String> key, @Nullable E otherwise) {
        for (E value : type.getEnumConstants()) if (key.isPresent() && value.name().equalsIgnoreCase(key.get())) return value;
        return otherwise;
    }

    public static final Codec<ValveBuild> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("glass").forGetter(ValveBuild::glass),
            Codec.STRING.optionalFieldOf("lead", "").forGetter(ValveBuild::lead),
            Codec.DOUBLE.optionalFieldOf("expansion", 0.0).forGetter(ValveBuild::expansion),
            Codec.BOOL.optionalFieldOf("annealed", true).forGetter(ValveBuild::annealed),
            Codec.STRING.optionalFieldOf("cathode").forGetter(build -> key(build.cathode)),
            Codec.INT.optionalFieldOf("filament", 1).forGetter(ValveBuild::filament),
            Codec.INT.optionalFieldOf("pitch", -1).forGetter(ValveBuild::pitch),
            Codec.STRING.optionalFieldOf("anode").forGetter(build -> key(build.anode)),
            Codec.INT.optionalFieldOf("gap", 1).forGetter(ValveBuild::gap),
            Codec.STRING.optionalFieldOf("getter").forGetter(build -> key(build.getter)),
            Codec.BOOL.optionalFieldOf("screen", false).forGetter(ValveBuild::screen)
    ).apply(instance, (glass, lead, expansion, annealed, cathode, filament, pitch, anode, gap, getter, screen) -> new ValveBuild(glass, lead,
            expansion, annealed, of(Cathode.class, cathode, null), clamp(filament, ValveRules.FILAMENT_MM.length),
            Math.max(-1, Math.min(pitch, ValveRules.PITCH_MM.length - 1)), of(Anode.class, anode, null), clamp(gap, ValveRules.ANODE_MM.length),
            of(Getter.class, getter, Getter.NONE), screen)));

    private static int clamp(int value, int size) {
        return Math.max(0, Math.min(size - 1, value));
    }

    public static ValveBuild stem(String glass, String lead, double expansion, boolean annealed) {
        return new ValveBuild(glass, lead, expansion, annealed, null, 1, -1, null, 1, Getter.NONE, false);
    }

    public ValveBuild withAnnealed(boolean done) {
        return new ValveBuild(glass, lead, expansion, done, cathode, filament, pitch, anode, gap, getter, screen);
    }

    public ValveBuild withCathode(@Nullable Cathode value, int size) {
        return new ValveBuild(glass, lead, expansion, annealed, value, size, pitch, anode, gap, getter, screen);
    }

    public ValveBuild withPitch(int value) {
        return new ValveBuild(glass, lead, expansion, annealed, cathode, filament, value, anode, gap, getter, screen);
    }

    public ValveBuild withAnode(@Nullable Anode value, int size) {
        return new ValveBuild(glass, lead, expansion, annealed, cathode, filament, pitch, value, size, getter, screen);
    }

    public ValveBuild withGetter(Getter value) {
        return new ValveBuild(glass, lead, expansion, annealed, cathode, filament, pitch, anode, gap, value, screen);
    }

    public ValveBuild withScreen(boolean value) {
        return new ValveBuild(glass, lead, expansion, annealed, cathode, filament, pitch, anode, gap, getter, value);
    }

    /** 够不够封玻壳。 */
    public boolean complete() {
        return cathode != null && anode != null;
    }

    public ValveRules.Kind kind() {
        return ValveRules.kind(anode, pitch >= 0, screen);
    }

    public boolean sealed() {
        return ValveRules.sealHolds(glass, expansion, annealed);
    }

    private static double round(double value) {
        if (value == 0) return 0;
        double scale = Math.pow(10, 2 - Math.floor(Math.log10(Math.abs(value))));
        return Math.rint(value * scale) / scale;
    }

    /** 装进电路板时的参数；X 射线管和显像管不是电路元件，返回 null。取三位有效数字，同样做法的才叠得起来。 */
    @Nullable
    public Part part(double emission) {
        double a = round(ValveRules.usefulPerveance(cathode, filament, anode, gap, pitch, emission));
        double watts = round(ValveRules.filamentWatts(cathode, filament, anode));
        return switch (kind()) {
            case DIODE, RECTIFIER -> new Part(Part.Kind.VACUUM_DIODE, a, 0, watts);
            case TRIODE, POWER_TRIODE -> new Part(Part.Kind.TRIODE, a, round(ValveRules.mu(anode, gap, pitch)), watts);
            case XRAY, CATHODE_RAY -> null;
        };
    }
}
