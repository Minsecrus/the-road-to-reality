package com.trtr.electric;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.trtr.block.RunningState;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.SeriesCellGroup;
import com.trtr.process.Electrolysis;
import com.trtr.process.Electrolysis.Process;
import com.trtr.process.Plating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电解槽（docs/014 M4c 电解表的每一行各一种，外加电镀槽）。
 *
 * <p>水溶液槽是一副电极，架在一只流体容器（docs/027）上面：电解液就是下面容器里的溶液，可以用管道进出；
 * 气体从两侧出来，面对槽子时阴极气体在左、阳极气体在右，那一侧接储气柜或气管就收得住。
 * 熔盐槽自己就是锅：投料进去，靠自己的电流保持熔化。
 *
 * <p>相邻的同种槽串成一个槽组，对着 110 V 母线（network.SeriesCellGroup）：槽数 × 槽压正好 110 V 时不浪费，
 * 少了多出的电压耗在电阻上，多了一个也不通电。没料可电解的槽被短接，不算在槽组里。
 * 额定电流潜行空手右键调节，整组一起改。
 */
public class CellBlockEntity extends ElectricBlockEntity implements ElectricNode.CellGroup, com.trtr.fluid.LiquidPort.Gate,
        com.trtr.fluid.ItemPort.Device, com.trtr.measure.Heated, Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.CELL;
    }

    public enum Kind {
        /** 一块是 20 只小槽串联（6 V），18 块吃满母线。 */
        COPPER_REFINING(Process.COPPER_REFINING, 20),
        ZINC_WINNING(Process.ZINC_WINNING, 1),
        WATER(Process.WATER_SPLITTING, 1),
        DIAPHRAGM(Process.DIAPHRAGM, 1),
        MERCURY(Process.MERCURY_CELL, 1),
        DOWNS(Process.DOWNS, 1),
        MAGNESIUM(Process.MAGNESIUM_CELL, 1),
        HALL_HEROULT(Process.HALL_HEROULT, 1),
        PLATING(null, 1);

        private final Process process;
        private final int tanks;

        Kind(Process process, int tanks) {
            this.process = process;
            this.tanks = tanks;
        }

        public Process process() { return process; }

        /** 一块方块里串联的小槽数。 */
        public int tanks() { return tanks; }

        public boolean molten() { return process != null && process.molten(); }
    }

    public static final double PLATING_VOLTS = 2.0;
    public static final double[] RATINGS = {10, 30, 100, 300, 1000};
    public static final double ANODE_CAPACITY_MOL = 200;
    public static final double BATH_CAPACITY_MOL = 400;
    public static final double MERCURY_CAPACITY_MOL = 20;
    /** 漏斗口：铝槽里氧化铝低于这个质量分数才添；别的熔盐槽、粗铜阳极添到容量的一半。 */
    public static final double ALUMINA_PORT_FRACTION = 0.10;
    /** 阴极产物攒够这么多 mol，下面的漏斗才取走一份。 */
    public static final double DEPOSIT_PORT_MOL = 1;
    /** 熔盐到这个温度看得见红光。 */
    public static final double RED_HEAT_K = 800;
    private static final int MAX_GROUP = 512;
    private static final int MAX_DUCT = 64;

    /** 一次结算里的槽组：members 是通电的槽，leader 代表整组向电网要电。 */
    private record Group(int epoch, List<CellBlockEntity> members, CellBlockEntity leader, SeriesCellGroup cells) {}

    private static final SeriesCellGroup NO_CELLS = new SeriesCellGroup(1, 0, 0);

    private Mixture anode = Mixture.empty(Heat.AMBIENT_K);
    private Mixture bath = Mixture.empty(Heat.AMBIENT_K);
    private final com.trtr.chem.Portions cathode = new com.trtr.chem.Portions();
    private Mixture deposit = Mixture.empty(Heat.AMBIENT_K);
    private Mixture slime = Mixture.empty(Heat.AMBIENT_K);
    private double temperature = Heat.AMBIENT_K;
    private double caustic;
    private double mercury;
    private ItemStack workpiece = ItemStack.EMPTY;
    private double plated;
    private int rating;
    private double cellAmperes;
    private boolean anodeEffect;
    private boolean reached;
    private Group group;

    public CellBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.CELL_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ElectricBlock block ? block.kind() : Kind.WATER;
    }

    public Mixture anode() { return anode; }
    public Mixture bath() { return bath; }
    public Mixture deposit() { return deposit; }
    public Mixture slime() { return slime; }
    public double temperature() { return temperature; }
    public double causticMol() { return caustic; }
    public double mercuryMol() { return mercury; }
    public boolean anodeEffect() { return anodeEffect; }
    /** 上次结算时每只小槽里的电流，A。 */
    public double cellAmperes() { return cellAmperes; }
    public double ratedAmperes() { return RATINGS[rating]; }

    public void setRating(int index) {
        rating = Math.max(0, Math.min(RATINGS.length - 1, index));
        setChanged();
    }

    /** 下面的流体容器；水溶液槽没有它就没有电解液。 */
    public VesselBlockEntity vessel() {
        return level != null && level.getBlockEntity(worldPosition.below()) instanceof VesselBlockEntity vessel ? vessel : null;
    }

    private Solution electrolyte() {
        VesselBlockEntity vessel = vessel();
        return vessel == null ? Solution.EMPTY : vessel.solution();
    }

    private Direction facing() {
        return getBlockState().hasProperty(ElectricBlock.FACING) ? getBlockState().getValue(ElectricBlock.FACING) : Direction.NORTH;
    }

    /** 阴极气体（氢）的出口：面对槽子时的左手边。 */
    public BlockPos cathodeOutlet() {
        return worldPosition.relative(facing().getClockWise());
    }

    /** 阳极气体（氧、氯、二氧化碳）的出口：右手边。 */
    public BlockPos anodeOutlet() {
        return worldPosition.relative(facing().getCounterClockWise());
    }

    /**
     * 管道化（docs/027 LiquidPort.Gate）：还有料可电解时，下面的容器不往管道里放液；
     * 电解完了（隔膜槽转化到一半、电积锌的锌出尽……）废液才放走，新液随之进来。
     */
    /** 电解要电流一直朝一个方向走：交流来回倒，析出的又溶回去。 */
    @Override
    public boolean accepts(com.trtr.network.ElectricSupply supply) {
        return !supply.alternating() && super.accepts(supply);
    }

    @Override
    public boolean holdsLiquor(VesselBlockEntity vessel) {
        return !kind().molten() && ready();
    }

    /** 汞阴极槽的解汞器：槽背面那一格是流体容器时，纯烧碱直接落进去（有水就溶成碱液，可以接管道）。 */
    private void dischargeCaustic() {
        if (caustic > 1e-9 && level != null
                && level.getBlockEntity(worldPosition.relative(facing().getOpposite())) instanceof VesselBlockEntity soda) {
            soda.addSolids(Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, caustic));
            caustic = 0;
        }
    }

    // ---- can this cell pass current right now?

    public boolean ready() {
        Kind kind = kind();
        if (kind.molten()) {
            return switch (kind) {
                case DOWNS -> bath.contains(FluidSubstances.SODIUM_CHLORIDE);
                case MAGNESIUM -> bath.contains(FluidSubstances.MAGNESIUM_CHLORIDE);
                default -> bath.contains(ElectricSubstances.CRYOLITE) && anode.amountOf(TRTRSubstances.CARBON) > 1e-6;
            };
        }
        Solution solution = electrolyte();
        if (solution.isEmpty()) return false;
        Mixture solutes = solution.solutes();
        return switch (kind) {
            case COPPER_REFINING -> !anode.isEmpty() && Electrolysis.refiningElectrolyte(solution);
            case ZINC_WINNING -> solutes.amountOf(ElectricSubstances.ZINC_SULFATE) > 1e-6;
            case WATER -> solution.concentration(FluidSubstances.POTASSIUM_HYDROXIDE)
                    + solution.concentration(FluidSubstances.SODIUM_HYDROXIDE) >= Electrolysis.MIN_LYE;
            case DIAPHRAGM -> solutes.amountOf(FluidSubstances.SODIUM_CHLORIDE) * Electrolysis.DIAPHRAGM_CONVERSION
                    - solutes.amountOf(FluidSubstances.SODIUM_HYDROXIDE) * (1 - Electrolysis.DIAPHRAGM_CONVERSION) > 1e-6;
            // A mercury cell is fed strong brine and sends it back depleted, not exhausted: below half the
            // reference strength the IR drop would boil the cell (process.CellVoltage), so it stops and lets the brine go.
            case MERCURY -> mercury > 1e-6 && solution.concentration(FluidSubstances.SODIUM_CHLORIDE) >= Electrolysis.MERCURY_SPENT_BRINE;
            case PLATING -> !workpiece.isEmpty() && plated < Plating.COAT_MOL - 1e-9 && Plating.bathMetal(solution) != null;
            default -> false;
        };
    }

    /** 这一块此刻两端的电压。 */
    public double blockVolts() {
        Kind kind = kind();
        // Decomposition voltage plus the IR drop at the rated current in this electrolyte (process.CellVoltage).
        double cell = kind == Kind.PLATING ? PLATING_VOLTS
                : com.trtr.process.CellVoltage.volts(kind.process(), bath, electrolyte(), ratedAmperes());
        return cell * kind.tanks();
    }

    // ---- series group

    private Group group() {
        int epoch = ElectricNetwork.epoch();
        if (group != null && group.epoch() == epoch) return group;
        Kind kind = kind();
        List<CellBlockEntity> all = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<CellBlockEntity> queue = new ArrayDeque<>();
        queue.add(this);
        seen.add(worldPosition);
        while (!queue.isEmpty() && all.size() < MAX_GROUP) {
            CellBlockEntity cell = queue.poll();
            all.add(cell);
            for (Direction side : Direction.values()) {
                BlockPos next = cell.worldPosition.relative(side);
                if (seen.add(next) && level.isLoaded(next) && level.getBlockEntity(next) instanceof CellBlockEntity other
                        && other.kind() == kind) {
                    queue.add(other);
                }
            }
        }
        List<CellBlockEntity> members = new ArrayList<>();
        CellBlockEntity leader = null;
        double volts = 0;
        for (CellBlockEntity cell : all) {
            if (!cell.ready()) continue;
            members.add(cell);
            volts += cell.blockVolts();
            if (leader == null || cell.worldPosition.compareTo(leader.worldPosition) < 0) leader = cell;
        }
        int tanks = members.size() * kind.tanks();
        SeriesCellGroup cells = leader == null ? NO_CELLS : new SeriesCellGroup(volts / tanks, tanks, leader.ratedAmperes());
        Group made = new Group(epoch, members, leader, cells);
        for (CellBlockEntity cell : all) cell.group = made;
        return made;
    }

    /** 所在槽组里通电的槽数（方块数）。 */
    public int groupSize() {
        return group().members().size();
    }

    @Override
    public SeriesCellGroup cells() {
        Group current = group();
        return current.leader() == this ? current.cells() : NO_CELLS;
    }

    /** 所在槽组的串联参数（不论自己是不是代表）。 */
    public SeriesCellGroup groupCells() {
        return group().cells();
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        Group current = group();
        if (current.leader() == this) {
            double each = current.cells().cellAmperes(ratio);
            for (CellBlockEntity cell : List.copyOf(current.members())) {
                if (!cell.isRemoved()) cell.electrolyse(each, each / ratedAmperes());
            }
        } else if (!current.members().contains(this)) {
            electrolyse(0, 0);
        }
    }

    // ---- one second of current

    /**
     * 通一秒的电。amperes 是每只小槽里的电流，load 是它与额定电流之比（熔盐槽靠它保温）。
     * 游戏测试直接调用它来跳过等待。
     */
    public void electrolyse(double amperes, double load) {
        if (level == null) return;
        com.trtr.integration.ReactionWatch.step(this, () -> electrolyseInner(amperes, load));
    }

    private void electrolyseInner(double amperes, double load) {
        if (level == null) return;
        cellAmperes = amperes;
        Kind kind = kind();
        double electrons = Electrolysis.electronMol(amperes, 1) * kind.tanks();
        boolean made = kind.molten() ? molten(kind, electrons, load) : electrons > 0 && aqueous(kind, electrons);
        // Capped at the rating: tests skip time by passing a whole faraday in one call, which is not a real current.
        if (made && kind.process() != null && !kind.molten()) warmElectrolyte(kind, Math.min(amperes, ratedAmperes()));
        if (made) {
            String node = switch (kind) {
                case WATER -> "electric/water_two_gases";
                case DIAPHRAGM, MERCURY -> "electric/brine_three";
                default -> null;
            };
            if (node != null) com.trtr.integration.ProgressLinks.near(level, worldPosition, node);
            if (kind == Kind.DIAPHRAGM || kind == Kind.MERCURY) com.trtr.integration.ProgressLinks.near(level, worldPosition, "acid/chlorine");
            if (kind == Kind.HALL_HEROULT && ElectricNetwork.dynamoFed()) {
                com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/waterfall_factory");
            }
            if (!reached && ElectricNetwork.dynamoFed() && level instanceof ServerLevel server) {
                reached = true;
                Civilization.reach(server, Milestone.ELECTROLYSIS);
            }
            setChanged();
        }
    }

    /** The IR drop ends up as heat in the electrolyte; past the boiling point it boils water off. */
    private void warmElectrolyte(Kind kind, double amperes) {
        VesselBlockEntity vessel = vessel();
        if (vessel == null || vessel.solution().isEmpty()) return;
        vessel.setSolution(com.trtr.process.CellVoltage.warm(kind.process(), vessel.solution(), amperes));
    }

    private boolean aqueous(Kind kind, double electrons) {
        VesselBlockEntity vessel = vessel();
        if (vessel == null || vessel.solution().isEmpty()) return false;
        Solution solution = vessel.solution();
        switch (kind) {
            case COPPER_REFINING -> {
                Electrolysis.Refining step = Electrolysis.refineCopper(anode, solution, electrons);
                if (!step.ran()) return false;
                anode = step.anode();
                deposit = deposit.plusAll(step.cathode());
                slime = slime.plusAll(step.slime());
                vessel.setSolution(step.electrolyte());
                return true;
            }
            case DIAPHRAGM, MERCURY -> {
                Electrolysis.ChlorAlkali step = kind == Kind.DIAPHRAGM ? Electrolysis.diaphragm(solution, electrons)
                        : Electrolysis.mercury(solution, mercury, electrons);
                if (!step.ran()) return false;
                Mixture chlorine = com.trtr.fluid.WetChlorine.moist(step.anodeGas()); // 盐水里出来的氯带水汽
                vessel.setSolution(com.trtr.fluid.WetChlorine.after(step.brine(), step.anodeGas(), chlorine));
                caustic += step.causticMol();
                dischargeCaustic();
                mercury = Math.max(0, mercury - step.mercuryLost());
                // It leaves with the caustic and the wash water, and ends in the stream.
                if (level instanceof ServerLevel server) com.trtr.environment.Pollution.addMercury(server, worldPosition, step.mercuryLost());
                vent(cathodeOutlet(), step.cathodeGas());
                vent(anodeOutlet(), chlorine);
                return true;
            }
            case PLATING -> {
                Plating.Metal metal = Plating.bathMetal(solution);
                if (metal == null || workpiece.isEmpty() || plated >= Plating.COAT_MOL - 1e-9) return false;
                double limit = (Plating.COAT_MOL - plated) * metal.electronsPerMol();
                Electrolysis.Aqueous step = Plating.step(metal, solution, Math.min(electrons, limit));
                if (!step.ran()) return false;
                vessel.setSolution(step.solution());
                plated += step.deposit().totalMoles();
                vent(anodeOutlet(), step.anodeGas());
                if (plated >= Plating.COAT_MOL - 1e-9) {
                    workpiece.set(ElectricModule.PLATING.get(), metal.id());
                    level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6F, 1.4F);
                }
                return true;
            }
            default -> {
                Electrolysis.Aqueous step = kind == Kind.WATER ? Electrolysis.water(solution, electrons)
                        : Electrolysis.zinc(solution, electrons);
                if (!step.ran()) return false;
                vessel.setSolution(step.solution());
                deposit = deposit.plusAll(step.deposit());
                vent(cathodeOutlet(), step.cathodeGas());
                vent(anodeOutlet(), step.anodeGas());
                return !step.deposit().isEmpty() || kind == Kind.WATER;
            }
        }
    }

    private boolean molten(Kind kind, double electrons, double load) {
        double before = temperature;
        temperature = Electrolysis.potTemperature(kind.process(), temperature, load, Atmosphere.ambientK(level, worldPosition));
        if (Math.abs(before - temperature) > 0.01) setChanged();
        RunningState.show(this, temperature >= RED_HEAT_K && !bath.isEmpty());
        boolean starved = kind == Kind.HALL_HEROULT && Electrolysis.anodeEffect(bath);
        if (starved && electrons > 0 && !anodeEffect) {
            // The pot lights up and growls: break the crust and feed it.
            level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F, 0.5F);
        }
        if (starved && electrons > 0 && level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.FLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1,
                    worldPosition.getZ() + 0.5, 1, 0, 0, 0, 0);
        }
        anodeEffect = starved;
        if (electrons <= 0) return false;
        Electrolysis.Molten step = Electrolysis.molten(kind.process(), bath, anode.amountOf(TRTRSubstances.CARBON),
                temperature, electrons);
        if (!step.ran()) return false;
        bath = step.bath();
        deposit = deposit.plus(kind.process().product(), step.metal());
        if (step.carbonUsed() > 0) anode = anode.plus(TRTRSubstances.CARBON, -step.carbonUsed());
        vent(anodeOutlet(), step.gas());
        return true;
    }

    // ---- gases

    private static boolean isDuct(BlockState state) {
        return state.is(FluidModule.GAS_PIPE.get()) || state.is(FluidModule.FLUE.get());
    }

    /** 气体从出口出去：出口是储气柜就先装它，其余沿气路走或散到空气里。之后查一遍有没有混成爆鸣气。 */
    private void vent(BlockPos outlet, Mixture gas) {
        if (gas.isEmpty() || !(level instanceof ServerLevel server)) return;
        Mixture rest = gas;
        if (server.getBlockEntity(outlet) instanceof GasHolderBlockEntity holder && !holder.isDischarging()) {
            rest = holder.accept(rest);
        }
        if (!rest.isEmpty()) Atmosphere.release(server, outlet, rest);
        detonateMixed(server, outlet);
    }

    /** 氢和氧（或氯）进了同一只储气柜：爆鸣气，炸。沿出口的气路把够得着的储气柜都看一遍。 */
    private static void detonateMixed(ServerLevel level, BlockPos outlet) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(outlet);
        seen.add(outlet);
        List<BlockPos> holders = new ArrayList<>();
        while (!queue.isEmpty() && seen.size() < MAX_DUCT) {
            BlockPos current = queue.poll();
            if (level.getBlockEntity(current) instanceof GasHolderBlockEntity) {
                holders.add(current);
                continue;
            }
            if (!isDuct(level.getBlockState(current))) continue;
            for (Direction side : Direction.values()) {
                BlockPos next = current.relative(side);
                if (level.isLoaded(next) && seen.add(next)) queue.add(next);
            }
        }
        for (BlockPos pos : holders) {
            if (level.getBlockEntity(pos) instanceof GasHolderBlockEntity holder && explosive(holder.gas())) {
                level.removeBlock(pos, false);
                level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.BLOCK);
            }
        }
    }

    /** 氢里混进了氧或氯。 */
    public static boolean explosive(Mixture gas) {
        return gas.amountOf(TRTRSubstances.HYDROGEN) >= 0.5
                && gas.amountOf(TRTRSubstances.OXYGEN) + gas.amountOf(FluidSubstances.CHLORINE) >= 0.25;
    }

    // ---- interaction

    private static double share(Mixture mixture, Substance... allowed) {
        double total = mixture.totalMoles();
        if (total <= 0) return 0;
        double sum = 0;
        for (Substance substance : allowed) sum += mixture.amountOf(substance);
        return sum / total;
    }

    private static boolean isCarbon(Mixture mixture) {
        return share(mixture, TRTRSubstances.CARBON, ElectricSubstances.GRAPHITE) >= 0.9;
    }

    private boolean isCharge(Mixture mixture) {
        return switch (kind()) {
            case DOWNS -> share(mixture, FluidSubstances.SODIUM_CHLORIDE, FluidSubstances.CALCIUM_CHLORIDE) >= 0.8;
            case MAGNESIUM -> share(mixture, FluidSubstances.MAGNESIUM_CHLORIDE, FluidSubstances.SODIUM_CHLORIDE,
                    FluidSubstances.CALCIUM_CHLORIDE) >= 0.8;
            case HALL_HEROULT -> share(mixture, ElectricSubstances.CRYOLITE, ElectricSubstances.ALUMINA) >= 0.8;
            default -> false;
        };
    }

    @Override
    public boolean wants(ItemStack held) {
        Mixture mixture = Compositions.of(held);
        return switch (kind()) {
            case COPPER_REFINING -> mixture.weightPercent(com.trtr.chem.Element.CU) >= 50
                    && !held.is(ElectricModule.OVERHEAD_WIRE.asItem()) && !held.is(ElectricModule.BUSBAR.asItem());
            case MERCURY -> share(mixture, ElectricSubstances.MERCURY) >= 0.9;
            case HALL_HEROULT -> isCarbon(mixture) || isCharge(mixture);
            case DOWNS, MAGNESIUM -> isCharge(mixture);
            case PLATING -> workpiece.isEmpty() && !held.has(ElectricModule.PLATING.get()) && FluidItems.capacity(held) == 0;
            default -> false;
        };
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        Mixture mixture = Compositions.of(held);
        boolean taken = switch (kind()) {
            case COPPER_REFINING -> addAnode(mixture);
            case MERCURY -> addMercury(mixture.amountOf(ElectricSubstances.MERCURY)) > 0;
            case HALL_HEROULT -> isCarbon(mixture) ? addAnode(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, mixture.totalMoles()))
                    : charge(mixture);
            case DOWNS, MAGNESIUM -> charge(mixture);
            case PLATING -> setWorkpiece(held.copyWithCount(1));
            default -> false;
        };
        if (taken) {
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7F, 0.9F);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.cell_full"), true);
        }
    }

    /** 漏斗口：熔盐槽的盐、氧化铝、碳阳极，铜精炼槽的粗铜阳极。汞和工件留给手。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        Kind kind = kind();
        if ((!kind.molten() && kind != Kind.COPPER_REFINING) || one.isDamageableItem() || FluidItems.capacity(one) > 0 || !wants(one)) {
            return false;
        }
        Mixture mixture = Compositions.of(one);
        if (kind == Kind.COPPER_REFINING || (kind == Kind.HALL_HEROULT && isCarbon(mixture))) {
            Mixture metal = kind == Kind.COPPER_REFINING ? mixture : Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, mixture.totalMoles());
            return !metal.isEmpty() && anode.totalMoles() < ANODE_CAPACITY_MOL / 2
                    && anode.totalMoles() + metal.totalMoles() <= ANODE_CAPACITY_MOL && (simulate || addAnode(metal));
        }
        boolean hungry = kind == Kind.HALL_HEROULT && mixture.contains(ElectricSubstances.ALUMINA)
                ? !bath.isEmpty() && Electrolysis.aluminaFraction(bath) < ALUMINA_PORT_FRACTION
                : bath.totalMoles() < BATH_CAPACITY_MOL / 2;
        return hungry && bath.totalMoles() + mixture.totalMoles() <= BATH_CAPACITY_MOL && (simulate || charge(mixture));
    }

    /** 漏斗口：阴极上攒够一份的金属（铜按整锭）、阳极泥、烧碱从下面接走；电镀的工件留给手。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        Mixture metal = deposit;
        Mixture mud = slime;
        double soda = caustic;
        ItemStack out = ItemStack.EMPTY;
        if (kind() == Kind.COPPER_REFINING && deposit.totalMoles() >= Compositions.INGOT_MOL) {
            Mixture sheet = cathode.pour(deposit, Compositions.INGOT_MOL);
            out = Compositions.ingot(Items.COPPER_INGOT, sheet);
            deposit = deposit.minus(sheet);
        } else if (kind() != Kind.COPPER_REFINING && deposit.totalMoles() >= DEPOSIT_PORT_MOL) {
            out = ElectricModule.metal(deposit);
            deposit = Mixture.empty(Heat.AMBIENT_K);
        } else if (slime.totalMoles() >= DEPOSIT_PORT_MOL) {
            out = Compositions.with(ElectricModule.ANODE_SLIME.get(), slime);
            slime = Mixture.empty(Heat.AMBIENT_K);
        } else if (caustic >= DEPOSIT_PORT_MOL) {
            out = FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, caustic));
            caustic = 0;
        }
        if (simulate) {
            deposit = metal;
            slime = mud;
            caustic = soda;
        } else if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    /** 挂上阳极（粗铜，或铝槽的碳阳极）；装不下返回 false。 */
    public boolean addAnode(Mixture metal) {
        if (metal.isEmpty() || anode.totalMoles() + metal.totalMoles() > ANODE_CAPACITY_MOL + 1e-6) return false;
        anode = anode.plusAll(metal.atTemperature(Heat.AMBIENT_K));
        setChanged();
        return true;
    }

    /** 往熔盐槽里投料；装不下返回 false。 */
    public boolean charge(Mixture salts) {
        if (salts.isEmpty() || bath.totalMoles() + salts.totalMoles() > BATH_CAPACITY_MOL + 1e-6) return false;
        bath = bath.plusAll(salts.atTemperature(Heat.AMBIENT_K));
        setChanged();
        return true;
    }

    /** 往汞阴极槽里加汞；返回收下的量。 */
    public double addMercury(double mol) {
        double taken = Math.max(0, Math.min(mol, MERCURY_CAPACITY_MOL - mercury));
        mercury += taken;
        setChanged();
        return taken;
    }

    /** 把工件挂进电镀槽。 */
    public boolean setWorkpiece(ItemStack stack) {
        if (!workpiece.isEmpty() || stack.isEmpty()) return false;
        workpiece = stack;
        plated = 0;
        setChanged();
        return true;
    }

    /** 阴极上够一锭（10 mol）的铜就取成铜锭，带着它的成分；不够的留在槽里。 */
    private List<ItemStack> takeProducts() {
        List<ItemStack> out = new ArrayList<>();
        if (kind() == Kind.COPPER_REFINING) {
            while (deposit.totalMoles() >= Compositions.INGOT_MOL - 1e-9) {
                Mixture sheet = cathode.pour(deposit, Compositions.INGOT_MOL);
                ItemStack ingot = Compositions.ingot(Items.COPPER_INGOT, sheet);
                deposit = deposit.minus(sheet);
                if (!out.isEmpty() && ItemStack.isSameItemSameComponents(out.getLast(), ingot) && out.getLast().getCount() < ingot.getMaxStackSize()) out.getLast().grow(1);
                else out.add(ingot);
            }
        } else if (deposit.totalMoles() >= 0.01) {
            ItemStack metal = ElectricModule.metal(deposit);
            out.add(kind().molten() ? com.trtr.forge.Workpieces.hot(metal, temperature, level, worldPosition) : metal); // 熔盐槽里舀出来的是烫的
            deposit = Mixture.empty(Heat.AMBIENT_K);
        }
        if (slime.totalMoles() >= 0.01) {
            out.add(Compositions.with(ElectricModule.ANODE_SLIME.get(), slime));
            slime = Mixture.empty(Heat.AMBIENT_K);
        }
        if (caustic >= 0.01) {
            out.add(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, caustic)));
            caustic = 0;
        }
        if (!workpiece.isEmpty()) {
            out.add(workpiece);
            workpiece = ItemStack.EMPTY;
            plated = 0;
        }
        return out;
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            int next = (rating + 1) % RATINGS.length;
            for (CellBlockEntity cell : wholeGroup()) cell.setRating(next);
            player.displayClientMessage(Component.translatable("message.trtr.cell_rating", number(RATINGS[next])), true);
            return;
        }
        List<ItemStack> products = takeProducts();
        if (!products.isEmpty()) {
            products.forEach(stack -> KnappingMenu.give(player, stack));
            setChanged();
            return;
        }
        player.displayClientMessage(status(), true);
    }

    private List<CellBlockEntity> wholeGroup() {
        List<CellBlockEntity> all = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<CellBlockEntity> queue = new ArrayDeque<>();
        queue.add(this);
        seen.add(worldPosition);
        while (!queue.isEmpty() && all.size() < MAX_GROUP) {
            CellBlockEntity cell = queue.poll();
            all.add(cell);
            for (Direction side : Direction.values()) {
                BlockPos next = cell.worldPosition.relative(side);
                if (seen.add(next) && level.getBlockEntity(next) instanceof CellBlockEntity other && other.kind() == kind()) {
                    queue.add(other);
                }
            }
        }
        return all;
    }

    @Override
    public Component status() {
        Kind kind = kind();
        if (anodeEffect) return Component.translatable("message.trtr.anode_effect");
        if (!kind.molten() && vessel() == null) return Component.translatable("message.trtr.cell_no_vessel");
        SeriesCellGroup cells = groupCells();
        int ideal = (int) Math.floor(ElectricSettlement.BUS_VOLTS / blockVolts() + 1e-9);
        // 电流大不大看极板上冒泡、出料快不快；带着电流表的人读得到数。
        double load = cellAmperes / Math.max(1e-9, ratedAmperes());
        var text = Component.translatable("message.trtr.cell_status", groupSize(), ideal,
                Component.translatable("sense.trtr.cell." + (load <= 0 ? "still" : load < 0.3 ? "slow" : load < 0.85 ? "steady" : "full")));
        Component current = com.trtr.knowledge.Senses.current(this, cellAmperes, cells.stackVolts());
        if (!current.getString().isEmpty()) text.append(" · ").append(current);
        if (cells.cells() > 0 && !cells.runs()) text.append(" · ").append(Component.translatable("message.trtr.cell_too_many"));
        if (!ready()) text.append(" · ").append(Component.translatable("message.trtr.cell_not_ready"));
        if (kind.molten()) text.append(" · ").append(Component.translatable("message.trtr.cell_pot", com.trtr.knowledge.Senses.heat(this, temperature),
                number(bath.totalMoles())));
        if (!deposit.isEmpty()) text.append(" · ").append(Component.translatable("message.trtr.cell_deposit", number(deposit.totalMoles())));
        return text;
    }

    @Override
    public int analogSignal() {
        return anodeEffect ? 15 : cellAmperes > 0 ? 1 + (int) Math.min(13, 13 * cellAmperes / ratedAmperes()) : 0;
    }

    @Override
    public void dropContents() {
        Kind kind = kind();
        if (!anode.isEmpty()) {
            drop(kind == Kind.HALL_HEROULT ? FluidItems.crystals(anode) : Compositions.with(com.trtr.TRTRItems.CRUDE_COPPER.get(), anode));
        }
        if (!bath.isEmpty()) drop(FluidItems.crystals(bath));
        if (mercury >= 0.01) drop(ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.MERCURY, mercury)));
        if (kind == Kind.COPPER_REFINING && deposit.totalMoles() >= 0.01) {
            drop(Compositions.with(com.trtr.TRTRItems.CRUDE_COPPER.get(), deposit));
            deposit = Mixture.empty(Heat.AMBIENT_K);
        }
        takeProducts().forEach(this::drop);
        anode = Mixture.empty(Heat.AMBIENT_K);
        bath = Mixture.empty(Heat.AMBIENT_K);
        mercury = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("anode", MixtureNbt.write(anode));
        tag.put("bath", MixtureNbt.write(bath));
        tag.put("deposit", MixtureNbt.write(deposit));
        tag.put("slime", MixtureNbt.write(slime));
        tag.putDouble("temperature", temperature);
        tag.putDouble("caustic", caustic);
        tag.putDouble("mercury", mercury);
        tag.putDouble("plated", plated);
        tag.putInt("rating", rating);
        if (!workpiece.isEmpty()) tag.put("workpiece", workpiece.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        anode = MixtureNbt.read(tag.getCompound("anode"));
        bath = MixtureNbt.read(tag.getCompound("bath"));
        deposit = MixtureNbt.read(tag.getCompound("deposit"));
        slime = MixtureNbt.read(tag.getCompound("slime"));
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        caustic = tag.getDouble("caustic");
        mercury = tag.getDouble("mercury");
        plated = tag.getDouble("plated");
        rating = Math.max(0, Math.min(RATINGS.length - 1, tag.getInt("rating")));
        workpiece = tag.contains("workpiece") ? ItemStack.parseOptional(registries, tag.getCompound("workpiece")) : ItemStack.EMPTY;
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return kind().molten() ? temperature : Double.NaN;
    }
}
