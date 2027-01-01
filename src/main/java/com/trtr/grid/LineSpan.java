package com.trtr.grid;

import com.trtr.chem.MaterialProperties;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.electric.ElectricLink;
import com.trtr.network.LineLink;
import com.trtr.process.Conductors;
import com.trtr.process.PowerLines;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** 两座支架之间的一档线。在电网图里它是一条有电阻的连接；断了就不在图里，但线还在地上，接得回去。 */
public final class LineSpan implements ElectricLink, LineLink {
    /** 为什么断的。 */
    public enum Down { UP, OVERLOAD, ICE, FLASHOVER }

    public final LineSupport a, b;
    /** 一卷线的金属。 */
    public final Composition metal;
    public final PowerLines.Conductor conductor;
    public final double length;
    private final double ohm;
    final PowerLines.Wire wire;
    /** 架了几卷避雷线（钢丝绳）；0 就是没有。 */
    int ropes;
    Down down = Down.UP;
    double iceMm, heat;
    private double amperes, carried;
    /** 画出来的那几级，变了才通知客户端。 */
    int shownIce, shownHeat;
    boolean warned;

    LineSpan(LineSupport a, LineSupport b, Composition metal) {
        this.a = a;
        this.b = b;
        this.metal = metal;
        this.conductor = PowerLines.Conductor.of(metal.toMixture());
        this.wire = PowerLines.Wire.of(metal.toMixture());
        this.length = a.end().centre().distanceTo(b.end().centre());
        this.ohm = length * Conductors.wireOhm(MaterialProperties.relativeResistance(metal.toMixture()));
    }

    public LineSupport other(LineSupport end) {
        return end == a ? b : a;
    }

    public boolean isUp() {
        return down == Down.UP;
    }

    public Down down() {
        return down;
    }

    public boolean earthed() {
        return ropes > 0;
    }

    public int coils() {
        return PowerLines.coils(length);
    }

    public double amperes() {
        return amperes;
    }

    public double iceMm() {
        return iceMm;
    }

    @Override
    public double resistanceOhm() {
        return ohm;
    }

    @Override
    public void carried(double amperes) {
        carried = amperes;
    }

    /** 每次结算以后走一秒。 */
    void second() {
        amperes = carried;
        carried = 0;
        heat = Conductors.heat(heat, amperes, Conductors.WIRE_AMPACITY);
    }

    boolean parting() {
        return isUp() && heat >= Conductors.WIRE_HEAT;
    }

    ItemStack coil(int count) {
        ItemStack stack = Compositions.with(conductor == PowerLines.Conductor.STEEL_CORED ? GridModule.STEEL_CORED_COIL.get()
                : GridModule.CONDUCTOR_COIL.get(), metal.toMixture());
        stack.setCount(count);
        return stack;
    }

    /** 画这一档要的东西，随支架的方块实体发给客户端。 */
    public record View(LineEnd a, LineEnd b, PowerLines.Conductor conductor, boolean earthed, boolean down, int ice, int heat) {
        CompoundTag write() {
            CompoundTag tag = new CompoundTag();
            tag.put("a", a.write());
            tag.put("b", b.write());
            tag.putByte("conductor", (byte) conductor.ordinal());
            tag.putBoolean("earthed", earthed);
            tag.putBoolean("down", down);
            tag.putByte("ice", (byte) ice);
            tag.putByte("heat", (byte) heat);
            return tag;
        }

        static View read(CompoundTag tag) {
            PowerLines.Conductor[] kinds = PowerLines.Conductor.values();
            return new View(LineEnd.read(tag.getCompound("a")), LineEnd.read(tag.getCompound("b")), kinds[Math.floorMod(tag.getByte("conductor"), kinds.length)],
                    tag.getBoolean("earthed"), tag.getBoolean("down"), tag.getByte("ice"), tag.getByte("heat"));
        }
    }

    public View view() {
        return new View(a.end(), b.end(), conductor, earthed(), !isUp(), shownIce, shownHeat);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("a", a.pos.asLong());
        tag.putLong("b", b.pos.asLong());
        tag.put("metal", MixtureNbt.write(metal.toMixture()));
        tag.putInt("ropes", ropes);
        tag.putByte("down", (byte) down.ordinal());
        tag.putDouble("ice", iceMm);
        tag.putDouble("heat", heat);
        return tag;
    }

    static LineSpan load(LineData data, CompoundTag tag) {
        LineSupport a = data.support(BlockPos.of(tag.getLong("a"))), b = data.support(BlockPos.of(tag.getLong("b")));
        if (a == null || b == null) return null;
        LineSpan span = new LineSpan(a, b, Composition.of(MixtureNbt.read(tag.getCompound("metal"))));
        span.ropes = tag.getInt("ropes");
        span.down = Down.values()[Math.floorMod(tag.getByte("down"), Down.values().length)];
        span.iceMm = tag.getDouble("ice");
        span.heat = tag.getDouble("heat");
        span.shownIce = PowerLines.iceStep(span.iceMm);
        span.shownHeat = PowerLines.heatStep(span.heat, 0);
        return span;
    }
}
