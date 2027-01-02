package com.trtr.scene;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.CellNbt;
import com.trtr.electric.CellBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.process.CellTrial;
import com.trtr.process.CellVoltage;
import com.trtr.process.Electrolysis;
import com.trtr.process.ElectrolyticCell;
import com.trtr.process.Plating;
import com.trtr.process.Solutions;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 电解槽此刻的样子：界面画它，试算从它往下推。服务端从方块实体取，写成标签发给看着的人，客户端再读出来。
 *
 * @param cell    槽里的一切，抄出来的一份，不要改它
 * @param liquor  下面容器里的电解液
 * @param level   容器装到几成；熔盐槽是熔体占容量的几成；没有容器是 −1
 * @param rating  额定电流在第几档；cells 是一排串着几块
 * @param ratio   电网此刻给得出几成；没电是 0
 * @param liquorK 液凉下去会到几度，lossWattsPerK 是盛液的缸每热 1 K 散多少瓦，ambientK 是周围的气温
 * @param amperes 上一秒每只小槽里真的通了多少
 * @param work    电镀槽里挂着的工件
 * @param heat    说它几度，带着仪器的人看得到数；current 是电流表读出的，没带表是空的
 */
public record CellState(CellBlockEntity.Kind kind, ElectrolyticCell cell, Solution liquor, double level, int rating, int cells, double ratio, double liquorK, double lossWattsPerK, double ambientK, double amperes, ItemStack work,
        Component heat, Component current) {
    public static final CellState NONE = new CellState(CellBlockEntity.Kind.WATER, new ElectrolyticCell(Electrolysis.Process.WATER_SPLITTING, 1), Solution.EMPTY, -1, 0, 1, 0, Heat.AMBIENT_K, 0, Heat.AMBIENT_K, 0,
            ItemStack.EMPTY, Component.empty(), Component.empty());
    /** 极板那一道推子画到几块槽：母线上串得最多的电解水也就五十几只。 */
    private static final double MOST_CELLS = 60;
    /** 温度那一道：水溶液从室温到烧开，熔盐从五百到一千四。 */
    private static final double COOL_K = 273, MELT_LOW_K = 500, MELT_SPAN_K = 900;

    public static CellState of(CellBlockEntity cell, Player viewer) {
        boolean molten = cell.kind().molten();
        VesselBlockEntity vessel = molten ? null : cell.vessel();
        Solution liquor = vessel == null ? Solution.EMPTY : vessel.solution();
        double level = molten ? cell.bath().totalMoles() / CellBlockEntity.BATH_CAPACITY_MOL : vessel == null ? -1 : Math.min(1, liquor.volumeMb() / vessel.capacityMb());
        double kelvin = molten ? cell.temperature() : liquor.temperatureK(), ambient = tenth(Atmosphere.ambientK(cell.getLevel(), cell.getBlockPos()));
        var grid = cell.lastResult();
        return new CellState(cell.kind(), cell.inside().copy(), liquor, level, cell.rating(), cell.rowLength(), grid.live() && cell.accepts(grid.supply()) ? grid.demand() > 0 ? grid.ratio() : 1 : 0,
                vessel == null ? ambient : tenth(Atmosphere.liquorK(cell.getLevel(), vessel.getBlockPos())), vessel == null ? 0 : tenth(vessel.lossWattsPerK()), ambient, cell.cellAmperes(), cell.workpiece().copy(),
                com.trtr.knowledge.Senses.heat(cell, kelvin), com.trtr.knowledge.Senses.current(cell, cell.cellAmperes(), cell.groupCells().stackVolts()));
    }

    /** 天光一点点变，不值得每刻发一包。 */
    private static double tenth(double kelvin) {
        return Math.round(kelvin * 10) / 10.0;
    }

    // ---- 标签

    public CompoundTag write(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("kind", kind.ordinal());
        CellNbt.write(cell, tag);
        tag.put("liquor", VesselBlockEntity.write(liquor));
        tag.putDouble("level", level);
        tag.putInt("rating", rating);
        tag.putInt("cells", cells);
        tag.putDouble("ratio", ratio);
        tag.putDouble("liquor_k", liquorK);
        tag.putDouble("loss", lossWattsPerK);
        tag.putDouble("ambient", ambientK);
        tag.putDouble("amperes", amperes);
        tag.put("work", work.saveOptional(registries));
        tag.putString("heat", Component.Serializer.toJson(heat, registries));
        tag.putString("current", Component.Serializer.toJson(current, registries));
        return tag;
    }

    public static CellState read(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.isEmpty()) return NONE;
        CellBlockEntity.Kind kind = CellBlockEntity.Kind.values()[tag.getInt("kind")];
        ElectrolyticCell cell = new ElectrolyticCell(kind.process(), kind.tanks());
        ItemStack work = ItemStack.parseOptional(registries, tag.getCompound("work"));
        CellNbt.read(tag, cell, !work.isEmpty());
        Component heat = Component.Serializer.fromJson(tag.getString("heat"), registries), current = Component.Serializer.fromJson(tag.getString("current"), registries);
        return new CellState(kind, cell, VesselBlockEntity.read(tag.getCompound("liquor")), tag.getDouble("level"), tag.getInt("rating"), tag.getInt("cells"), tag.getDouble("ratio"), tag.getDouble("liquor_k"),
                tag.getDouble("loss"), tag.getDouble("ambient"), tag.getDouble("amperes"), work, heat == null ? Component.empty() : heat, current == null ? Component.empty() : current);
    }

    // ---- 读出来的

    public double rated() {
        return CellBlockEntity.RATINGS[rating];
    }

    public double kelvin() {
        return cell.molten() ? cell.temperatureK() : liquor.temperatureK();
    }

    /** 没电的时候照有电来推：先看得到接上以后会怎样。 */
    public CellTrial.Plan trial() {
        return CellTrial.plan(cell, liquor, new CellTrial.Setup(rated(), ratio > 0 ? ratio : 1, cells, liquorK, lossWattsPerK, ambientK));
    }

    public com.trtr.network.SeriesCellGroup group() {
        return CellTrial.group(cell, liquor, new CellTrial.Setup(rated(), ratio, cells, liquorK, lossWattsPerK, ambientK));
    }

    // ---- 四道推子：电流、槽温、浓度、极板，都折成 0～1

    public static final int CURRENT = 0, HEAT = 1, STRENGTH = 2, PLATES = 3;

    public double heatShare(double kelvin) {
        return cell.molten() ? (kelvin - MELT_LOW_K) / MELT_SPAN_K : (kelvin - COOL_K) / (Solutions.BOILING_K - COOL_K);
    }

    /** 浓度画到多浓算满。 */
    private double full() {
        if (cell.process() == null) return 1;
        return switch (cell.process()) {
            case DOWNS, MAGNESIUM_CELL -> 1;
            case HALL_HEROULT -> 0.2; // a Hall pot is never fed beyond a few per cent of alumina
            default -> 1.25 * CellVoltage.cell(cell.process()).referenceMolPerL();
        };
    }

    public double strengthShare(double strength) {
        return strength / full();
    }

    /** 淡过这里就通不了电、不出东西；没有这条线的是 0。钠槽是反过来：食盐多过这里，助熔的氯化钙就不够。 */
    public double strengthMark() {
        if (cell.process() == null) return Plating.MIN_BATH / full();
        return switch (cell.process()) {
            case COPPER_REFINING -> 2 * Electrolysis.MIN_REFINING_SALT / full();
            case WATER_SPLITTING -> Electrolysis.MIN_LYE / full();
            case MERCURY_CELL -> Electrolysis.MERCURY_SPENT_BRINE / full();
            case DOWNS -> 1 - Electrolysis.DOWNS_FLUX_FRACTION;
            case HALL_HEROULT -> Electrolysis.ANODE_EFFECT_ALUMINA / full();
            default -> 0;
        };
    }

    /** 极板那一道说的是什么：会吃掉的阳极、汞、镀层；都没有的是一排串几块。 */
    public enum Plates { ANODE, MERCURY, COAT, ROW }

    public Plates plates() {
        return switch (kind) {
            case COPPER_REFINING, HALL_HEROULT -> Plates.ANODE;
            case MERCURY -> Plates.MERCURY;
            case PLATING -> Plates.COAT;
            default -> Plates.ROW;
        };
    }

    public double platesShare() {
        return switch (plates()) {
            case ANODE -> cell.anode().totalMoles() / CellBlockEntity.ANODE_CAPACITY_MOL;
            case MERCURY -> cell.mercury() / CellBlockEntity.MERCURY_CAPACITY_MOL;
            case COAT -> cell.plated() / Plating.COAT_MOL;
            case ROW -> cells / MOST_CELLS;
        };
    }

    /** 照试算走完以后，极板到哪里。 */
    public double platesLater(CellTrial.Plan plan) {
        return switch (plates()) {
            case ANODE -> plan.last().anodeMol() / CellBlockEntity.ANODE_CAPACITY_MOL;
            case MERCURY -> (cell.mercury() - plan.last().madeMol() * Electrolysis.MERCURY_LOSS_PER_MOL) / CellBlockEntity.MERCURY_CAPACITY_MOL;
            case COAT -> (cell.plated() + plan.last().madeMol()) / Plating.COAT_MOL;
            case ROW -> platesShare();
        };
    }

    /** 母线上正好串得下几块。 */
    public int ideal() {
        return (int) Math.floor(com.trtr.network.ElectricSettlement.BUS_VOLTS / Math.max(1e-6, cell.volts(liquor, rated())) + 1e-9);
    }

    public double[] platesMarks() {
        return plates() == Plates.ROW ? new double[] {Math.min(1, ideal() / MOST_CELLS)} : new double[0];
    }

    /** 把一道推子拖到 share 的样子：只是试，世界里什么也没动。电流那一道试的就是松手以后真换的那一档。 */
    public CellState tried(int slide, double share) {
        ElectrolyticCell other = cell.copy();
        Solution mixed = liquor;
        int taps = rating, row = cells;
        switch (slide) {
            case CURRENT -> taps = tap(share);
            case HEAT -> {
                if (cell.molten()) other.setTemperature(MELT_LOW_K + share * MELT_SPAN_K);
                else mixed = liquor.atTemperature(COOL_K + share * (Solutions.BOILING_K - COOL_K));
            }
            case STRENGTH -> {
                if (cell.molten()) other.setBath(melt(share * full()));
                else if (!liquor.isEmpty()) mixed = liquor.withSolutes(solutes(share * full()));
            }
            default -> {
                switch (plates()) {
                    case ANODE -> {
                        double mol = share * CellBlockEntity.ANODE_CAPACITY_MOL;
                        other.setAnode(cell.anode().totalMoles() > 1e-6 ? cell.anode().scaled(mol / cell.anode().totalMoles())
                                : Mixture.of(Heat.AMBIENT_K, kind == CellBlockEntity.Kind.HALL_HEROULT ? TRTRSubstances.CARBON : TRTRSubstances.COPPER, mol));
                    }
                    case MERCURY -> other.setMercury(share * CellBlockEntity.MERCURY_CAPACITY_MOL);
                    case ROW -> row = (int) Math.max(1, Math.round(share * MOST_CELLS));
                    default -> { }
                }
            }
        }
        return new CellState(kind, other, mixed, level, taps, row, ratio, liquorK, lossWattsPerK, ambientK, amperes, work, heat, current);
    }

    public static int tap(double share) {
        return (int) Math.clamp(Math.round(share * (CellBlockEntity.RATINGS.length - 1)), 0, CellBlockEntity.RATINGS.length - 1);
    }

    private Mixture solutes(double wanted) {
        double now = cell.strength(liquor);
        if (now > 1e-6) return liquor.solutes().scaled(wanted / now);
        Substance salt = cell.process() == null ? FluidSubstances.COPPER_SULFATE : switch (cell.process()) {
            case COPPER_REFINING -> FluidSubstances.COPPER_SULFATE;
            case ZINC_WINNING -> ElectricSubstances.ZINC_SULFATE;
            case WATER_SPLITTING -> FluidSubstances.SODIUM_HYDROXIDE;
            default -> FluidSubstances.SODIUM_CHLORIDE;
        };
        return liquor.solutes().plus(salt, wanted * liquor.volumeMb() / 1000);
    }

    /** 熔体里要紧的那样料占到 share：别的不动，只添减它。 */
    private Mixture melt(double share) {
        Substance salt = switch (cell.process()) {
            case DOWNS -> FluidSubstances.SODIUM_CHLORIDE;
            case MAGNESIUM_CELL -> FluidSubstances.MAGNESIUM_CHLORIDE;
            default -> ElectricSubstances.ALUMINA;
        };
        Mixture rest = cell.bath().plus(salt, -cell.bath().amountOf(salt));
        double most = Math.min(.999, share), others = cell.process() == Electrolysis.Process.HALL_HEROULT ? rest.totalMass() / salt.molarMass() : rest.totalMoles();
        return rest.isEmpty() ? cell.bath() : rest.plus(salt, most / (1 - most) * others);
    }

    /** 放上拿着的这一件以后；放不进槽里返回自己。 */
    public CellState with(ItemStack stack) {
        ElectrolyticCell more = cell.copy();
        return !stack.isEmpty() && CellBlockEntity.offer(more, kind, stack) ? new CellState(kind, more, liquor, level, rating, cells, ratio, liquorK, lossWattsPerK, ambientK, amperes, work, heat, current) : this;
    }

    /** 液、熔体的颜色：越浓越深。 */
    public int colour() {
        int full = switch (kind) {
            case COPPER_REFINING -> 0x2472d4;
            case ZINC_WINNING -> 0xc3d2d4;
            case WATER -> 0xa9bfcc;
            case DIAPHRAGM, MERCURY -> 0xa6cbaa;
            case PLATING -> {
                Plating.Metal metal = Plating.bathMetal(liquor);
                yield metal == null ? 0x9fb4c0 : switch (metal) {
                    case COPPER -> 0x2472d4;
                    case NICKEL -> 0x3fa070;
                    case SILVER -> 0xd6dfe0;
                    case GOLD -> 0xd8b23c;
                    case ZINC -> 0xc3d2d4;
                };
            }
            default -> 0xf3e7d0;
        };
        return cell.molten() ? full : Pal.mix(0x4f6f86, full, Math.clamp(.25 + .9 * strengthShare(cell.strength(liquor)), 0, 1));
    }
}
