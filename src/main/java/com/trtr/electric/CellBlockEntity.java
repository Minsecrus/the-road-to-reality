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
import com.trtr.process.ElectrolyticCell;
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

    public static final double PLATING_VOLTS = ElectrolyticCell.PLATING_VOLTS;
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

    /** 槽里的一切；每秒一步，试算（{@link com.trtr.process.CellTrial}）走的也是它。 */
    private final ElectrolyticCell inside;
    private final com.trtr.chem.Portions cathode = new com.trtr.chem.Portions();
    private ItemStack workpiece = ItemStack.EMPTY;
    private int rating;
    private double cellAmperes;
    private boolean anodeEffect;
    private boolean reached;
    private Group group;

    public CellBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.CELL_ENTITY.get(), pos, state);
        inside = new ElectrolyticCell(kind().process(), kind().tanks());
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ElectricBlock block ? block.kind() : Kind.WATER;
    }

    /** 槽里的一切，别动它。 */
    public ElectrolyticCell inside() { return inside; }
    public Mixture anode() { return inside.anode(); }
    public Mixture bath() { return inside.bath(); }
    public Mixture deposit() { return inside.deposit(); }
    public Mixture slime() { return inside.slime(); }
    public double temperature() { return inside.temperatureK(); }
    public double causticMol() { return inside.caustic(); }
    public double mercuryMol() { return inside.mercury(); }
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

    /** 下面容器里的电解液；没有容器是空的。 */
    public Solution electrolyte() {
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
        if (causticMol() > 1e-9 && level != null
                && level.getBlockEntity(worldPosition.relative(facing().getOpposite())) instanceof VesselBlockEntity soda) {
            soda.addSolids(Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, causticMol()));
            inside.setCaustic(0);
        }
    }

    // ---- can this cell pass current right now?

    public boolean ready() {
        return inside.ready(electrolyte());
    }

    /** 这一块此刻两端的电压。 */
    public double blockVolts() {
        return inside.volts(electrolyte(), ratedAmperes()); // the decomposition voltage and the IR drop at the rated current (process.CellVoltage)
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
        VesselBlockEntity vessel = kind.molten() ? null : vessel();
        Solution before = vessel == null ? Solution.EMPTY : vessel.solution();
        double was = temperature();
        ElectrolyticCell.Second step = inside.second(before, amperes, load, ratedAmperes(), Atmosphere.ambientK(level, worldPosition));
        boolean made = step.made();
        if (vessel != null && !before.isEmpty() && amperes > 0) vessel.setSolution(step.electrolyte());
        if (kind.molten()) {
            if (Math.abs(was - temperature()) > 0.01) setChanged();
            RunningState.show(this, temperature() >= RED_HEAT_K && !bath().isEmpty());
            growl(step.starved(), amperes > 0);
        }
        if (step.coated()) {
            workpiece.set(ElectricModule.PLATING.get(), Plating.bathMetal(before).id());
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6F, 1.4F);
        }
        dischargeCaustic();
        // It leaves with the caustic and the wash water, and ends in the stream.
        if (step.mercuryLost() > 0 && level instanceof ServerLevel server) com.trtr.environment.Pollution.addMercury(server, worldPosition, step.mercuryLost());
        vent(cathodeOutlet(), step.cathodeGas());
        vent(anodeOutlet(), step.anodeGas());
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

    /** 铝槽缺料：槽亮起来、吼起来，该打壳加料了。 */
    private void growl(boolean starved, boolean live) {
        if (starved && live && !anodeEffect) level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F, 0.5F);
        if (starved && live && level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.FLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1,
                    worldPosition.getZ() + 0.5, 1, 0, 0, 0, 0);
        }
        anodeEffect = starved;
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
        boolean taken = kind() == Kind.PLATING ? setWorkpiece(held.copyWithCount(1)) : offer(inside, kind(), held);
        if (taken) {
            setChanged();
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
            return !metal.isEmpty() && anode().totalMoles() < ANODE_CAPACITY_MOL / 2
                    && anode().totalMoles() + metal.totalMoles() <= ANODE_CAPACITY_MOL && (simulate || addAnode(metal));
        }
        boolean hungry = kind == Kind.HALL_HEROULT && mixture.contains(ElectricSubstances.ALUMINA)
                ? !bath().isEmpty() && Electrolysis.aluminaFraction(bath()) < ALUMINA_PORT_FRACTION
                : bath().totalMoles() < BATH_CAPACITY_MOL / 2;
        return hungry && bath().totalMoles() + mixture.totalMoles() <= BATH_CAPACITY_MOL && (simulate || charge(mixture));
    }

    /** 漏斗口：阴极上攒够一份的金属（铜按整锭）、阳极泥、烧碱从下面接走；电镀的工件留给手。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        Mixture metal = deposit(), mud = slime();
        double soda = causticMol();
        ItemStack out = ItemStack.EMPTY;
        if (kind() == Kind.COPPER_REFINING && deposit().totalMoles() >= Compositions.INGOT_MOL) {
            Mixture sheet = cathode.pour(deposit(), Compositions.INGOT_MOL);
            out = Compositions.ingot(Items.COPPER_INGOT, sheet);
            inside.setDeposit(deposit().minus(sheet));
        } else if (kind() != Kind.COPPER_REFINING && deposit().totalMoles() >= DEPOSIT_PORT_MOL) {
            out = ElectricModule.metal(deposit());
            inside.setDeposit(Mixture.empty(Heat.AMBIENT_K));
        } else if (slime().totalMoles() >= DEPOSIT_PORT_MOL) {
            out = Compositions.with(ElectricModule.ANODE_SLIME.get(), slime());
            inside.setSlime(Mixture.empty(Heat.AMBIENT_K));
        } else if (causticMol() >= DEPOSIT_PORT_MOL) {
            out = FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, causticMol()));
            inside.setCaustic(0);
        }
        if (simulate) {
            inside.setDeposit(metal);
            inside.setSlime(mud);
            inside.setCaustic(soda);
        } else if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    /** 往槽里放一件：阳极、熔盐、汞、工件。不收、装不下返回 false。界面的试算先往抄出来的那份里放。 */
    public static boolean offer(ElectrolyticCell inside, Kind kind, ItemStack held) {
        Mixture mixture = Compositions.of(held);
        return switch (kind) {
            case COPPER_REFINING -> addAnode(inside, mixture);
            case MERCURY -> addMercury(inside, mixture.amountOf(ElectricSubstances.MERCURY)) > 0;
            case HALL_HEROULT -> isCarbon(mixture) ? addAnode(inside, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, mixture.totalMoles())) : charge(inside, mixture);
            case DOWNS, MAGNESIUM -> charge(inside, mixture);
            case PLATING -> {
                if (inside.hung()) yield false;
                inside.hang(true);
                yield true;
            }
            default -> false;
        };
    }

    private static boolean addAnode(ElectrolyticCell inside, Mixture metal) {
        if (metal.isEmpty() || inside.anode().totalMoles() + metal.totalMoles() > ANODE_CAPACITY_MOL + 1e-6) return false;
        inside.setAnode(inside.anode().plusAll(metal.atTemperature(Heat.AMBIENT_K)));
        return true;
    }

    private static boolean charge(ElectrolyticCell inside, Mixture salts) {
        if (salts.isEmpty() || inside.bath().totalMoles() + salts.totalMoles() > BATH_CAPACITY_MOL + 1e-6) return false;
        inside.setBath(inside.bath().plusAll(salts.atTemperature(Heat.AMBIENT_K)));
        return true;
    }

    private static double addMercury(ElectrolyticCell inside, double mol) {
        double taken = Math.max(0, Math.min(mol, MERCURY_CAPACITY_MOL - inside.mercury()));
        inside.setMercury(inside.mercury() + taken);
        return taken;
    }

    /** 挂上阳极（粗铜，或铝槽的碳阳极）；装不下返回 false。 */
    public boolean addAnode(Mixture metal) {
        boolean added = addAnode(inside, metal);
        if (added) setChanged();
        return added;
    }

    /** 往熔盐槽里投料；装不下返回 false。 */
    public boolean charge(Mixture salts) {
        boolean added = charge(inside, salts);
        if (added) setChanged();
        return added;
    }

    /** 往汞阴极槽里加汞；返回收下的量。 */
    public double addMercury(double mol) {
        double taken = addMercury(inside, mol);
        setChanged();
        return taken;
    }

    /** 把工件挂进电镀槽。 */
    public boolean setWorkpiece(ItemStack stack) {
        if (!workpiece.isEmpty() || stack.isEmpty()) return false;
        workpiece = stack;
        inside.hang(true);
        setChanged();
        return true;
    }

    /** 阴极上够一锭（10 mol）的铜就取成铜锭，带着它的成分；不够的留在槽里。 */
    private List<ItemStack> takeProducts() {
        List<ItemStack> out = new ArrayList<>();
        if (kind() == Kind.COPPER_REFINING) {
            while (deposit().totalMoles() >= Compositions.INGOT_MOL - 1e-9) {
                Mixture sheet = cathode.pour(deposit(), Compositions.INGOT_MOL);
                ItemStack ingot = Compositions.ingot(Items.COPPER_INGOT, sheet);
                inside.setDeposit(deposit().minus(sheet));
                if (!out.isEmpty() && ItemStack.isSameItemSameComponents(out.getLast(), ingot) && out.getLast().getCount() < ingot.getMaxStackSize()) out.getLast().grow(1);
                else out.add(ingot);
            }
        } else if (deposit().totalMoles() >= 0.01) {
            ItemStack metal = ElectricModule.metal(deposit());
            out.add(kind().molten() ? com.trtr.forge.Workpieces.hot(metal, temperature(), level, worldPosition) : metal); // 熔盐槽里舀出来的是烫的
            inside.setDeposit(Mixture.empty(Heat.AMBIENT_K));
        }
        if (slime().totalMoles() >= 0.01) {
            out.add(Compositions.with(ElectricModule.ANODE_SLIME.get(), slime()));
            inside.setSlime(Mixture.empty(Heat.AMBIENT_K));
        }
        if (causticMol() >= 0.01) {
            out.add(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, causticMol())));
            inside.setCaustic(0);
        }
        if (!workpiece.isEmpty()) {
            out.add(workpiece);
            workpiece = ItemStack.EMPTY;
            inside.hang(false);
        }
        return out;
    }

    @Override
    public void useEmpty(Player player) {
        if (!player.isShiftKeyDown() && com.trtr.scene.CellMenu.open(player, this)) return;
        if (!collect(player)) player.displayClientMessage(status(), true);
    }

    /** 把阴极上攒着的、落下来的都取走；没东西返回 false。 */
    public boolean collect(Player player) {
        List<ItemStack> products = takeProducts();
        if (products.isEmpty()) return false;
        products.forEach(stack -> KnappingMenu.give(player, stack));
        setChanged();
        return true;
    }

    public int rating() {
        return rating;
    }

    public ItemStack workpiece() {
        return workpiece;
    }

    /** 一排串着的槽额定电流是同一个：换一档，整排都换。 */
    public void setRowRating(int index) {
        for (CellBlockEntity cell : wholeGroup()) cell.setRating(index);
    }

    /** 一排串着几块，通不通电的都算。 */
    public int rowLength() {
        return wholeGroup().size();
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
        if (kind.molten()) text.append(" · ").append(Component.translatable("message.trtr.cell_pot", com.trtr.knowledge.Senses.heat(this, temperature()),
                number(bath().totalMoles())));
        if (!deposit().isEmpty()) text.append(" · ").append(Component.translatable("message.trtr.cell_deposit", number(deposit().totalMoles())));
        return text;
    }

    @Override
    public int analogSignal() {
        return anodeEffect ? 15 : cellAmperes > 0 ? 1 + (int) Math.min(13, 13 * cellAmperes / ratedAmperes()) : 0;
    }

    @Override
    public void dropContents() {
        Kind kind = kind();
        if (!anode().isEmpty()) {
            drop(kind == Kind.HALL_HEROULT ? FluidItems.crystals(anode()) : Compositions.with(com.trtr.TRTRItems.CRUDE_COPPER.get(), anode()));
        }
        if (!bath().isEmpty()) drop(FluidItems.crystals(bath()));
        if (mercuryMol() >= 0.01) drop(ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.MERCURY, mercuryMol())));
        if (kind == Kind.COPPER_REFINING && deposit().totalMoles() >= 0.01) {
            drop(Compositions.with(com.trtr.TRTRItems.CRUDE_COPPER.get(), deposit()));
            inside.setDeposit(Mixture.empty(Heat.AMBIENT_K));
        }
        takeProducts().forEach(this::drop);
        inside.setAnode(Mixture.empty(Heat.AMBIENT_K));
        inside.setBath(Mixture.empty(Heat.AMBIENT_K));
        inside.setMercury(0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        com.trtr.component.CellNbt.write(inside, tag);
        tag.putInt("rating", rating);
        if (!workpiece.isEmpty()) tag.put("workpiece", workpiece.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        rating = Math.max(0, Math.min(RATINGS.length - 1, tag.getInt("rating")));
        workpiece = tag.contains("workpiece") ? ItemStack.parseOptional(registries, tag.getCompound("workpiece")) : ItemStack.EMPTY;
        com.trtr.component.CellNbt.read(tag, inside, !workpiece.isEmpty());
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return kind().molten() ? temperature() : Double.NaN;
    }
}
