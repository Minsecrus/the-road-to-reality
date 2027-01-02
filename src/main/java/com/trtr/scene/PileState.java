package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;

import com.trtr.fluid.Atmosphere;
import com.trtr.process.PileControl;
import com.trtr.process.PileRules;
import com.trtr.process.PileTrial;
import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.BoilerTier;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.reactor.PileConsoleBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 控制台此刻的样子：堆、棒、风机、锅炉抄出来的一份，试算拿去往前推；加上台面上的定值、停堆的缘由、样品管。
 *
 * @param why     停堆的缘由，没停是空的
 * @param sample  气动管里照着的样品，irradiated 是照到几成
 * @param verdict 这座堆行不行、差在哪
 */
public record PileState(PileTrial.Pile pile, int setting, String why, ItemStack sample, double irradiated, double ambientK, List<Component> verdict) {
    public static final PileState NONE = new PileState(new PileTrial.Pile(new PileRules.Core(), new PileRules.Lattice(0, 0, 0, 0, 1, 0, 0, 0, 1, 1, 1), List.of(), List.of(), false, false, 0, false), 0, "", ItemStack.EMPTY, 0,
            Heat.AMBIENT_K, List.of());

    public static PileState of(PileConsoleBlockEntity console) {
        return new PileState(console.now(), console.setting(), console.tripReason(), console.sample().copy(), console.irradiated(), Math.round(Atmosphere.ambientK(console.getLevel(), console.getBlockPos())), console.verdict());
    }

    /** 没有堆。 */
    public boolean empty() {
        return pile.lattice().channels() == 0;
    }

    public PileTrial.Plan plan(int setting, boolean cooled) {
        return PileTrial.plan(pile.set(PileControl.watts(setting)), ambientK, cooled);
    }

    // ---- 标签

    public CompoundTag write(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        PileRules.Core core = pile.core();
        tag.put("core", doubles(core.save()));
        tag.putDouble("reactivity", core.reactivity);
        tag.putDouble("rate", core.rate);
        PileRules.Lattice l = pile.lattice();
        tag.putIntArray("cells", new int[] {l.solid(), l.heavy(), l.channels(), l.slugs(), l.dx(), l.dy(), l.dz()});
        tag.put("lattice", doubles(l.metal(), l.poison(), l.fuelPoison(), l.wornMegawattDays()));
        ListTag rods = new ListTag();
        for (PileTrial.Rod rod : pile.rods()) rods.add(doubles(rod.withdrawn(), rod.reach(), rod.goal()));
        tag.put("rods", rods);
        ListTag fans = new ListTag();
        for (PileTrial.Fan fan : pile.fans()) {
            CompoundTag each = new CompoundTag();
            each.put("fan", doubles(fan.speed(), fan.taken(), fan.fed() ? 1 : 0));
            Boiler boiler = fan.boiler();
            if (boiler != null) {
                each.putInt("tier", boiler.tier().ordinal());
                each.put("boiler", doubles(boiler.waterMb(), boiler.waterK(), boiler.steamJoules(), boiler.scale(), boiler.safetyValve() ? 1 : 0, boiler.drawnJoules(), boiler.returnedMb()));
            }
            fans.add(each);
        }
        tag.put("fans", fans);
        tag.putBoolean("source", pile.source());
        tag.putBoolean("powered", pile.powered());
        tag.putBoolean("tripped", pile.tripped());
        tag.putInt("setting", setting);
        tag.putString("why", why);
        if (!sample.isEmpty()) tag.put("sample", sample.save(registries));
        tag.putDouble("irradiated", irradiated);
        tag.putDouble("ambient", ambientK);
        ListTag lines = new ListTag();
        for (Component line : verdict) lines.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(line, registries)));
        tag.put("verdict", lines);
        return tag;
    }

    public static PileState read(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains("core")) return NONE;
        PileRules.Core core = new PileRules.Core();
        core.load(doubles(tag.getList("core", Tag.TAG_DOUBLE)));
        core.reactivity = tag.getDouble("reactivity");
        core.rate = tag.getDouble("rate");
        int[] cells = tag.getIntArray("cells");
        double[] lattice = doubles(tag.getList("lattice", Tag.TAG_DOUBLE));
        List<PileTrial.Rod> rods = new ArrayList<>();
        for (Tag each : tag.getList("rods", Tag.TAG_LIST)) {
            double[] rod = doubles((ListTag) each);
            rods.add(new PileTrial.Rod(rod[0], (int) rod[1], rod[2]));
        }
        List<PileTrial.Fan> fans = new ArrayList<>();
        for (Tag each : tag.getList("fans", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            double[] fan = doubles(one.getList("fan", Tag.TAG_DOUBLE));
            Boiler boiler = null;
            if (one.contains("boiler")) {
                double[] b = doubles(one.getList("boiler", Tag.TAG_DOUBLE));
                boiler = new Boiler(BoilerTier.values()[one.getInt("tier")]);
                boiler.restore(b[0], b[2], 0, 0, b[3], false, b[4] > 0, false, 0);
                boiler.recall(Mixture.empty(Heat.AMBIENT_K), b[1]);
                boiler.recallDraw(b[5], b[6]);
            }
            fans.add(new PileTrial.Fan(fan[0], fan[1], boiler, fan[2] > 0));
        }
        List<Component> verdict = new ArrayList<>();
        for (Tag line : tag.getList("verdict", Tag.TAG_STRING)) verdict.add(Component.Serializer.fromJson(line.getAsString(), registries));
        int setting = PileControl.clamp(tag.getInt("setting"));
        return new PileState(new PileTrial.Pile(core, new PileRules.Lattice(cells[0], cells[1], cells[2], cells[3], lattice[0], lattice[1], lattice[2], lattice[3], cells[4], cells[5], cells[6]), rods, fans, tag.getBoolean("source"),
                tag.getBoolean("powered"), PileControl.watts(setting), tag.getBoolean("tripped")), setting, tag.getString("why"), ItemStack.parseOptional(registries, tag.getCompound("sample")), tag.getDouble("irradiated"),
                tag.getDouble("ambient"), verdict);
    }

    private static ListTag doubles(double... values) {
        ListTag list = new ListTag();
        for (double value : values) list.add(net.minecraft.nbt.DoubleTag.valueOf(value));
        return list;
    }

    private static double[] doubles(ListTag list) {
        double[] values = new double[list.size()];
        for (int i = 0; i < values.length; i++) values[i] = list.getDouble(i);
        return values;
    }
}
