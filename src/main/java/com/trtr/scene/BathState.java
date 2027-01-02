package com.trtr.scene;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.FurnaceNbt;
import com.trtr.component.MixtureNbt;
import com.trtr.component.SteelNbt;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.OpenHearthBlockEntity;
import com.trtr.ironworks.PuddlingFurnaceBlockEntity;
import com.trtr.multiblock.Cell;
import com.trtr.process.ArcBath;
import com.trtr.process.ConverterBath;
import com.trtr.process.Describing;
import com.trtr.process.ElectricHeat;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.LadleTrial;
import com.trtr.process.OpenHearthBath;
import com.trtr.process.PuddleBath;
import com.trtr.process.SteelTrial;
import com.trtr.scene.BathScene.Kind;
import com.trtr.steel.StrandRollsBlockEntity;
import com.trtr.synthesis.LadleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 炼钢炉此刻的样子：界面画它，试算从它往下推。服务端从方块实体取，写成标签发给看着的人，客户端再读出来。
 *
 * @param bath     炉里的一切，抄出来的一份，直接能往前推
 * @param working  正在吹、正在搅、正在送电
 * @param on       电弧炉合着闸
 * @param pours    此刻就倒得出来
 * @param stoves   贴着平炉的蓄热室有几座
 * @param electrode 电弧炉的电极还烧得几秒
 * @param lining   转炉炉衬还剩几成
 * @param ladle    出钢口接着钢包；held 是包里原有的，heldK 是它的温度，hotTops 是包边搁着保温帽
 * @param caster   钢包底下的连铸机，没有是 null
 * @param lagged   外壁贴着保温砖的有几成；砌的炉子墙厚，不算
 * @param lowK     手边的仪器读出的温度，没有仪器是 0
 */
public record BathState(Kind kind, SteelTrial.Bath bath, boolean working, boolean on, boolean pours, int stoves, int electrode, double lining, boolean ladle, Mixture held, double heldK, boolean hotTops,
        LadleTrial.Caster caster, double ambientK, double lagged, int lowK, int highK) {
    private static final Mixture NOTHING = Mixture.empty(Heat.AMBIENT_K);
    public static final BathState NONE = new BathState(Kind.CONVERTER, new SteelTrial.Converter(new ConverterBath(), 1, Cell.Lining.ACIDIC), false, false, false, 0, 0, 1, false, NOTHING, Heat.AMBIENT_K, false, null,
            Heat.AMBIENT_K, 0, 0, 0);

    public static Kind kindOf(BlockEntity furnace) {
        return furnace instanceof PuddlingFurnaceBlockEntity ? Kind.PUDDLING : furnace instanceof OpenHearthBlockEntity ? Kind.OPEN_HEARTH : furnace instanceof ConverterBlockEntity ? Kind.CONVERTER
                : furnace instanceof ElectricFurnaceBlockEntity ? Kind.ARC : null;
    }

    public static BathState of(BlockEntity furnace, Player viewer) {
        Level level = furnace.getLevel();
        double ambient = Math.round(Atmosphere.ambientK(level, furnace.getBlockPos())), kelvin;
        SteelTrial.Bath bath;
        boolean working, on = false, pours;
        int stoves = 0, electrode = 0;
        double lining = 1;
        List<BlockPos> places = List.of();
        switch (furnace) {
            case PuddlingFurnaceBlockEntity puddling -> {
                bath = new SteelTrial.Puddling(puddling.inside().copy(), puddling.furnace().copy(), puddling.stepParams());
                working = puddling.stirringSeconds() > 1; // about to run out: whoever holds the bar stirs again in time
                pours = puddling.inside().stirred() > 0;
                kelvin = puddling.temperature();
            }
            case OpenHearthBlockEntity hearth -> {
                bath = new SteelTrial.OpenHearth(hearth.inside().copy(), hearth.furnace().copy(), hearth.stepParams(), hearth.lining());
                working = hearth.isLit();
                pours = hearth.canTap();
                stoves = hearth.regenerators();
                places = hearth.ladlePlaces();
                kelvin = hearth.temperature();
            }
            case ElectricFurnaceBlockEntity arc -> {
                bath = new SteelTrial.Arc(arc.furnace().copy(), arc.stepParams(), arc.setpoint(), arc.on() ? arc.powerRatio() : 1, arc.electrodeSeconds(), arc.beside(), arc.blown());
                working = arc.isLit();
                on = arc.on();
                pours = !arc.on() && !(arc.furnace().contents().isEmpty() && arc.outputs().isEmpty());
                electrode = arc.electrodeSeconds();
                places = arc.ladlePlaces();
                kelvin = arc.temperature();
            }
            case ConverterBlockEntity converter -> {
                bath = new SteelTrial.Converter(converter.inside().copy(), converter.blowing() ? converter.blastRatio() : 1, converter.lining());
                working = converter.blowing();
                pours = converter.canPour();
                lining = converter.liningLeft();
                places = converter.ladlePlaces();
                kelvin = converter.temperature();
            }
            default -> throw new IllegalArgumentException("no bath in " + furnace);
        }
        LadleBlockEntity ladle = null;
        for (BlockPos at : places) if (ladle == null && level.isLoaded(at) && level.getBlockEntity(at) instanceof LadleBlockEntity found) ladle = found;
        Describing.FireReading reading = com.trtr.knowledge.Senses.fire(viewer, kelvin);
        boolean read = reading.kind() != Describing.FireKind.COLOUR;
        return new BathState(kindOf(furnace), bath, working, on, pours, stoves, electrode, lining, ladle != null, ladle == null ? NOTHING : ladle.melt(), ladle == null ? ambient : ladle.temperatureK(), ladle != null && !ladle.hotTops().isEmpty(),
                ladle == null ? null : StrandRollsBlockEntity.under(level, ladle.getBlockPos()), ambient, kindOf(furnace) == Kind.ARC ? com.trtr.heat.Lagging.share(level, furnace.getBlockPos(), kelvin) : 0, read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    // ---- 标签

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("kind", kind.ordinal());
        switch (bath) {
            case SteelTrial.Puddling puddling -> {
                SteelNbt.write(puddling.inside(), tag);
                fire(tag, puddling.furnace(), puddling.params());
            }
            case SteelTrial.OpenHearth hearth -> {
                SteelNbt.write(hearth.inside(), tag);
                fire(tag, hearth.furnace(), hearth.params());
                tag.putInt("lining", hearth.lining().ordinal());
            }
            case SteelTrial.Converter converter -> {
                SteelNbt.write(converter.inside(), tag);
                tag.putDouble("ratio", converter.ratio());
                tag.putInt("lining", converter.lining().ordinal());
            }
            case SteelTrial.Arc arc -> {
                fire(tag, arc.furnace(), arc.params());
                tag.put("beside", new net.minecraft.nbt.LongArrayTag(arc.beside().stream().flatMapToLong(warm -> java.util.stream.LongStream.of(Math.round(warm.joules()), Math.round(warm.kelvin()))).toArray()));
                if (!arc.blown().isEmpty()) tag.put("blown", MixtureNbt.write(arc.blown()));
                tag.putDouble("set", arc.setK());
                tag.putDouble("ratio", arc.ratio());
            }
            default -> throw new IllegalArgumentException("no such bath: " + bath);
        }
        tag.putBoolean("working", working);
        tag.putBoolean("on", on);
        tag.putBoolean("pours", pours);
        tag.putInt("stoves", stoves);
        tag.putInt("electrode", electrode);
        tag.putDouble("lining_left", lining);
        tag.putBoolean("ladle", ladle);
        tag.put("held", MixtureNbt.write(held));
        tag.putDouble("held_k", heldK);
        tag.putBoolean("hot_tops", hotTops);
        if (caster != null) {
            tag.putInt("guides", caster.guides());
            tag.putDouble("speed", caster.speed());
            tag.putDouble("water", caster.water());
        }
        tag.putDouble("ambient", ambientK);
        tag.putDouble("lagged", lagged);
        tag.putInt("low", lowK);
        tag.putInt("high", highK);
        return tag;
    }

    private static void fire(CompoundTag tag, FurnaceModel furnace, FurnaceParams params) {
        tag.put("furnace", FurnaceNbt.write(furnace));
        tag.put("params", FurnaceNbt.write(params));
    }

    public static BathState read(CompoundTag tag) {
        if (tag.isEmpty()) return NONE;
        Kind kind = Kind.values()[tag.getInt("kind")];
        Cell.Lining lining = Cell.Lining.values()[tag.getInt("lining")];
        FurnaceModel furnace = new FurnaceModel();
        FurnaceParams.Builder params = null;
        if (tag.contains("furnace")) {
            FurnaceNbt.read(tag.getCompound("furnace"), furnace);
            params = FurnaceNbt.params(tag.getCompound("params"));
        }
        SteelTrial.Bath bath = switch (kind) {
            case PUDDLING -> {
                PuddleBath inside = new PuddleBath();
                SteelNbt.read(tag, inside);
                yield new SteelTrial.Puddling(inside, furnace, params.build());
            }
            case OPEN_HEARTH -> {
                OpenHearthBath inside = new OpenHearthBath();
                SteelNbt.read(tag, inside);
                yield new SteelTrial.OpenHearth(inside, furnace, params.build(), lining);
            }
            case CONVERTER -> {
                ConverterBath inside = new ConverterBath();
                SteelNbt.read(tag, inside);
                yield new SteelTrial.Converter(inside, tag.getDouble("ratio"), lining);
            }
            case ARC -> {
                List<ArcBath.Warm> beside = new java.util.ArrayList<>();
                long[] warms = tag.getLongArray("beside");
                for (int i = 0; i + 1 < warms.length; i += 2) beside.add(new ArcBath.Warm(warms[i], warms[i + 1]));
                yield new SteelTrial.Arc(furnace, params.reactions(ElectricHeat.ARC.reactions()).build(), tag.getDouble("set"), tag.getDouble("ratio"), tag.getInt("electrode"), beside, tag.contains("blown") ? MixtureNbt.read(tag.getCompound("blown")) : NOTHING);
            }
        };
        return new BathState(kind, bath, tag.getBoolean("working"), tag.getBoolean("on"), tag.getBoolean("pours"), tag.getInt("stoves"), tag.getInt("electrode"), tag.getDouble("lining_left"),
                tag.getBoolean("ladle"), MixtureNbt.read(tag.getCompound("held")), tag.getDouble("held_k"), tag.getBoolean("hot_tops"),
                tag.contains("guides") ? new LadleTrial.Caster(tag.getInt("guides"), tag.getDouble("speed"), tag.getDouble("water")) : null, tag.getDouble("ambient"), tag.getDouble("lagged"), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 读出来的

    /** 烧火的炉子、电弧炉的炉膛；转炉没有，是 null。 */
    public FurnaceModel furnace() {
        return switch (bath) {
            case SteelTrial.Puddling puddling -> puddling.furnace();
            case SteelTrial.OpenHearth hearth -> hearth.furnace();
            case SteelTrial.Arc arc -> arc.furnace();
            default -> null;
        };
    }

    /** 有炉排、要添燃料的炉子的参数；没有是 null。 */
    public FurnaceParams grate() {
        return bath instanceof SteelTrial.Puddling puddling ? puddling.params() : bath instanceof SteelTrial.OpenHearth hearth ? hearth.params() : null;
    }

    public double setK() {
        return bath instanceof SteelTrial.Arc arc ? arc.setK() : 0;
    }

    /** 倒出来以后会怎样。 */
    public LadleTrial.Plan ladle(SteelTrial.Moment moment) {
        return LadleTrial.plan(moment.steel(), moment.kelvin(), ladle, held, heldK, hotTops, caster, ambientK);
    }

    /** 把拿着的这一摞先加进去的样子：加多少、怎么加和真的一样；加不进去返回自己。now 是世界时间，刚出炉的料还带着热。 */
    public BathState with(ItemStack stack, long now) {
        if (stack.isEmpty()) return this;
        SteelTrial.Bath more = bath.copy();
        int rods = electrode;
        boolean added = switch (more) {
            case SteelTrial.Converter converter -> ConverterBlockEntity.add(converter.inside(), stack) > 0;
            case SteelTrial.OpenHearth hearth -> {
                int moved = 0;
                while (moved < stack.getCount() && OpenHearthBlockEntity.add(hearth.inside(), stack)) moved++;
                yield moved > 0;
            }
            case SteelTrial.Puddling puddling -> {
                Mixture each = IronworksModule.isPig(stack) ? IronworksModule.freeCarbon(Compositions.of(stack)) : NOTHING;
                int moved = 0;
                for (; !each.isEmpty() && moved < stack.getCount() && puddling.inside().takes(each); moved++) puddling.inside().charge(each);
                yield moved > 0;
            }
            case SteelTrial.Arc arc -> {
                if (stack.is(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get())) {
                    for (int i = 0; i < stack.getCount() && rods <= (ElectricFurnaceBlockEntity.MAX_ELECTRODES - 1) * ElectricHeat.ELECTRODE_SECONDS; i++) rods += ElectricHeat.ELECTRODE_SECONDS;
                    more = arc.withElectrode(rods);
                    yield rods > electrode;
                }
                if (stack.is(IronworksModule.RABBLE.get())) yield !ArcBath.rake(arc.furnace()).isEmpty();
                Mixture each = com.trtr.steel.Scrap.refusal(stack) == null ? ElectricFurnaceBlockEntity.charge(stack) : NOTHING;
                int moved = 0;
                while (!each.isEmpty() && moved < stack.getCount() && arc.furnace().charge(each, arc.params())) moved++;
                if (moved > 0) arc.furnace().heat(com.trtr.multiblock.FurnaceBlockEntity.brought(stack.copyWithCount(moved), now, ambientK));
                yield moved > 0;
            }
            default -> false;
        };
        return added ? new BathState(kind, more, working, on, pours, stoves, rods, lining, ladle, held, heldK, hotTops, caster, ambientK, lagged, lowK, highK) : this;
    }
}
