package com.trtr.electric;

import java.util.ArrayList;
import java.util.List;
import com.trtr.TRTRItems;
import com.trtr.block.RunningState;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.ElectricHeat;
import com.trtr.process.FurnaceParams;
import com.trtr.process.Plating;
import com.trtr.synthesis.LadleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电炉（docs/014 M4c 电热与电弧），记在通用炉窑模型的焦耳账上：调温器按差多少热要多少电，得多少电就进多少热。
 * 装得越多、设得越高，热得越慢；炉料反应要吸的热也从电里来。
 *
 * <pre>
 * 电阻炉  设定 400～1500 K，设多少保持多少。处理阳极泥（≥1300 K：银、金、少量铂，硒进相邻有水的容器）；
 *         装的全是生电极时改作石墨化炉，60 kW、2800 K，保持 60 秒成石墨电极
 * 电弧炉  要石墨电极（一根烧 10 分钟）；设定 1500～3300 K；炉料按成分装入，
 *         铬、锰、镍、铁的矿和磷灰石在里面被碳还原，炭给够了硅石也还原（硅铁）；CO 排到空气里，
 *         磷蒸气进相邻有水的容器冷凝。正下方放着钢包时，出炉的金属直接流进钢包
 * </pre>
 *
 * 电弧炉里的料化成一池钢以后，就是精炼（{@link com.trtr.process.Refining}）：氧从气管吹进来，或者投矿石；搅棒扒渣，取样勺舀样，
 * 石灰、焦炭、硅铁照样往里投。
 *
 * 空手右键：有成品先取成品，否则开关电源。潜行空手右键：把设定温度调高一档（到头回到最低）。
 */
public class ElectricFurnaceBlockEntity extends FurnaceBlockEntity implements ElectricEndpoint, ElectricBlock.Handler,
        com.trtr.fluid.ItemPort.Device, com.trtr.heat.WasteHeat.Taker, com.trtr.fluid.GasReceiver, com.trtr.steel.SteelBath, com.trtr.upkeep.Serviced {
    public enum Kind { RESISTANCE, ARC }

    public static final int SLOTS = 4;
    public static final int MAX_ELECTRODES = 3;
    /** 漏斗口：阿奇逊炉一炉至多添这么多 mol 二氧化硅，炭按 1:3 跟上；电弧炉添到容量的一半。 */
    public static final double SILICA_PORT_MOL = 40;
    /** 漏斗口：阳极泥和生电极一次至多存这么多件。冷料堆满了，这点功率半天也烧不热。 */
    public static final int PORT_PIECES = 16;

    private final DeviceInsulation skin = new DeviceInsulation(com.trtr.process.Insulation.Kind.HEATER);

    private final class Node implements Insulated {
        @Override
        public DeviceInsulation skin() {
            return skin;
        }

        @Override
        public double demandWatts() {
            return wantedWatts();
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            powerRatio = ratio;
            skin.settled(level, worldPosition, result, wantedWatts() > 0 ? ratio : 0);
        }
    }

    private final Node node = new Node();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    private final List<ItemStack> inputs = new ArrayList<>();
    private final List<ItemStack> outputs = new ArrayList<>();
    private boolean on;
    private double setpoint;
    private double powerRatio;
    private int electrodeSeconds;
    /** 电极烧掉的零头，秒：弧小的时候烧得慢。 */
    private double electrodeWear;
    /** 电阻炉炉膛里立着几根石墨棒。 */
    private int rods;
    private double soak;
    private boolean running;
    /** 氧枪这一秒接到的气，和上一次接到气是什么时候。 */
    private Mixture lance = Mixture.empty(Heat.AMBIENT_K);
    /** 上一秒吹进池子的气；试算当它一直这样吹。 */
    private Mixture blown = lance;
    private long lanced = Long.MIN_VALUE / 2;

    public ElectricFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.FURNACE_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ElectricBlock block ? block.kind() : Kind.RESISTANCE;
    }

    public double setpoint() { return setpoint > 0 ? setpoint : kind() == Kind.ARC ? ElectricHeat.ARC_DEFAULT_K : ElectricHeat.SLIME_HOLD_K; }
    public List<ItemStack> inputs() { return inputs; }
    public List<ItemStack> outputs() { return outputs; }

    /** 电极烧得只剩这么一截，弧就要断了。 */
    private static final double STUB = 0.15;

    /** 电弧炉的电极烧短了：开着炉也从上头接得上一根。没开过的空炉不算。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        if (kind() != Kind.ARC || electrodeSeconds > STUB * ElectricHeat.ELECTRODE_SECONDS || !on && furnace.contents().isEmpty()) return null;
        var rod = com.trtr.upkeep.Upkeep.just(ElectricModule.GRAPHITE_ELECTRODE.get(), 1);
        return com.trtr.upkeep.Fault.of(this, electrodeSeconds <= 0 ? "electrode.gone" : "electrode.short", "electrode", electrodeSeconds <= 0 ? com.trtr.upkeep.Fault.Urgency.STOPPED : com.trtr.upkeep.Fault.Urgency.BAD,
                com.trtr.upkeep.Fault.First.NOTHING, 100, List.of(rod), who -> who.click(worldPosition, rod.part()));
    }

    public void setOn(boolean value) {
        on = value;
        setChanged();
    }

    public void setSetpoint(double kelvin) {
        setpoint = kind() == Kind.ARC ? ElectricHeat.clampArc(kelvin) : ElectricHeat.clampSetpoint(kelvin);
        setChanged();
    }

    /** 电阻炉里装的全是生电极：石墨化。 */
    public boolean graphitising() {
        return kind() == Kind.RESISTANCE && !inputs.isEmpty()
                && inputs.stream().allMatch(stack -> stack.is(ElectricModule.GREEN_ELECTRODE.get()));
    }

    /** 阿奇逊炉（docs/014 M4e）：电阻炉里砂和焦炭都有，2500 K 保温烧碳化硅。 */
    public boolean acheson() {
        if (kind() != Kind.RESISTANCE || graphitising() || inputs.isEmpty()) return false;
        Mixture all = chargeMixture();
        return all.amountOf(TRTRSubstances.SILICA) > 1e-9 && all.amountOf(TRTRSubstances.CARBON) > 1e-9;
    }

    /** 扩展点：电阻炉里又一种"装齐了烧到某个温度、保温一分钟"的活（石英砂化成石英玻璃）。先登记的先认。 */
    public record Soak(java.util.function.Predicate<Mixture> charge, double kelvin, java.util.function.Function<Mixture, ItemStack> product) {}

    private static final List<Soak> SOAKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerSoak(Soak soak) {
        SOAKS.add(soak);
    }

    private record Firing(java.util.function.Supplier<? extends net.minecraft.world.item.Item> green, double kelvin,
            java.util.function.Supplier<? extends net.minecraft.world.item.Item> fired) {}

    private static final List<Firing> FIRINGS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：压好的坯在电阻炉里烧成，一件换一件（碳化硅插板）。炉里只能装这一种。 */
    public static void registerFiring(java.util.function.Supplier<? extends net.minecraft.world.item.Item> green, double kelvin,
            java.util.function.Supplier<? extends net.minecraft.world.item.Item> fired) {
        FIRINGS.add(new Firing(green, kelvin, fired));
    }

    /** 单独装一整叠这种料，会不会是登记过的活（聚四氟乙烯树脂、压好的坯）。 */
    private static boolean forSoak(ItemStack held) {
        if (FIRINGS.stream().anyMatch(firing -> held.is(firing.green().get()))) return true;
        Mixture stack = Compositions.of(held).scaled(64);
        return !stack.isEmpty() && SOAKS.stream().anyMatch(soak -> soak.charge().test(stack));
    }

    private Soak registered() {
        if (kind() != Kind.RESISTANCE || inputs.isEmpty() || graphitising() || acheson()) return null;
        for (Firing firing : FIRINGS) {
            if (inputs.stream().allMatch(stack -> stack.is(firing.green().get()))) {
                int count = inputs.stream().mapToInt(ItemStack::getCount).sum();
                boolean carry = inputs.stream().anyMatch(stack -> stack.has(com.trtr.TRTRComponents.COMPOSITION.get()));
                return new Soak(charge -> true, firing.kelvin(), charge -> {
                    ItemStack made = new ItemStack(firing.fired().get(), count);
                    if (carry && !charge.isEmpty()) {
                        made.set(com.trtr.TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(charge.scaled(1.0 / count)));
                    }
                    return made;
                });
            }
        }
        Mixture all = chargeMixture();
        for (Soak soak : SOAKS) if (soak.charge().test(all)) return soak;
        return null;
    }

    private Mixture chargeMixture() {
        Mixture all = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : inputs) all = all.plusAll(Compositions.of(stack).scaled(stack.getCount()));
        return all;
    }

    private double fullK() {
        if (graphitising()) return ElectricHeat.GRAPHITISING_K;
        Soak soaking = registered();
        return acheson() ? ElectricHeat.CARBORUNDUM_K : soaking != null ? soaking.kelvin() : setpoint();
    }

    /** 调温器此刻要多少瓦：把炉子连料顶到设定温度还差的热，炉壁散的也补上，不超过电阻丝、电弧的额定。 */
    private double wantedWatts() {
        if (!on || kind() == Kind.ARC && electrodeSeconds <= 0) return 0;
        return com.trtr.process.ArcBath.wantedWatts(furnace, stepParams(), ratedWatts(), fullK());
    }

    /** 这座炉子最多吃多少瓦：电弧炉看插着几根电极，电阻炉看炉膛里有几根石墨棒；料自己当电阻的活，电从料里走。 */
    public double ratedWatts() {
        if (kind() == Kind.ARC) return com.trtr.process.ArcBath.ratedWatts(electrodeSeconds);
        double elements = ElectricHeat.RESISTANCE_WATTS + rods * ElectricHeat.ROD_WATTS;
        return graphitising() || acheson() || registered() != null ? Math.max(ElectricHeat.GRAPHITISING_WATTS, elements) : elements;
    }

    /** 手插了几根。漏斗只管烧短了补上，不替人多起一个弧：多一个弧要多六十千瓦。 */
    private int arcsSet;

    private int arcs() {
        return com.trtr.process.ArcBath.arcs(electrodeSeconds);
    }

    public int rods() {
        return rods;
    }

    public boolean on() {
        return on;
    }

    /** 上次结算时电网给了要的几成。 */
    public double powerRatio() {
        return powerRatio;
    }

    /** 电极还烧得几秒。 */
    public int electrodeSeconds() {
        return electrodeSeconds;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    @Override
    protected double bare() {
        return com.trtr.heat.Lagging.bare(level, worldPosition, temperature());
    }

    /** 这一秒、上一秒，旁边的设备各拿多热的多少热来问过。 */
    private final List<com.trtr.process.ArcBath.Warm> asked = new ArrayList<>();
    private List<com.trtr.process.ArcBath.Warm> beside = List.of();

    /** 上一秒旁边给过来的余热；试算当它们一直这样给。 */
    public List<com.trtr.process.ArcBath.Warm> beside() {
        return beside;
    }

    /** 挨着别的炉子、烟囱、汽管：它们不要的热先把料烘起来，剩下的才用电。 */
    @Override
    public double takeHeat(double joules, double kelvin) {
        com.trtr.process.ArcBath.Warm warm = new com.trtr.process.ArcBath.Warm(joules, kelvin);
        asked.add(warm);
        double taken = warm.taken(temperature());
        if (taken > 0) furnace.heat(taken);
        return taken;
    }

    /** 电炉不烧东西，风门管不着。 */
    @Override
    public double air() {
        return 1;
    }

    /** 电炉给的热按设定温度算了电，炉顶不再另给。 */
    @Override
    public com.trtr.process.Flame flame() {
        return null;
    }

    @Override
    public FurnaceParams params() {
        return kind() != Kind.ARC ? ElectricHeat.RESISTANCE : com.trtr.process.ArcBath.params(furnace);
    }

    /** 电阻炉里装着的一件件料也要跟着热；电弧炉的料在炉膛里，另算。 */
    @Override
    protected Mixture ware() {
        return com.trtr.component.HeatLoad.of(inputs);
    }

    @Override
    public boolean isLit() {
        return running;
    }

    @Override
    protected boolean isOpen() {
        return false;
    }

    /** 让电网给的比例立即生效（测试用：不接电网直接给电）。 */
    public void supply(double ratio) {
        powerRatio = ratio;
    }

    @Override
    public void stepSecond() {
        beside = List.copyOf(asked);
        asked.clear();
        double watts = wantedWatts() * Math.max(0, Math.min(1, powerRatio));
        running = watts > 0;
        furnace.heat(watts);
        if (kind() == Kind.ARC) {
            electrodeWear += watts / ElectricHeat.ARC_WATTS;
            electrodeSeconds -= (int) electrodeWear;
            electrodeWear -= (int) electrodeWear;
        }
        super.stepSecond();
        RunningState.show(this, running);
    }

    @Override
    protected void process() {
        if (kind() == Kind.ARC) {
            Mixture gas = furnace.offGas();
            if (!gas.isEmpty() && level instanceof ServerLevel server) {
                double phosphorus = gas.amountOf(ElectricSubstances.PHOSPHORUS);
                VesselBlockEntity condenser = phosphorus > 0 ? waterNearby() : null;
                if (condenser != null) {
                    condenser.addSolids(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.PHOSPHORUS, phosphorus));
                    gas = gas.plus(ElectricSubstances.PHOSPHORUS, -phosphorus);
                }
                Atmosphere.release(server, worldPosition, gas.atTemperature(Heat.AMBIENT_K));
            }
            refine();
            return;
        }
        if (graphitising()) {
            soak = temperature() >= ElectricHeat.GRAPHITISING_K - 50 ? soak + 1 : 0;
            if (soak >= ElectricHeat.GRAPHITISING_SECONDS) {
                for (ItemStack stack : inputs) outputs.add(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get(), stack.getCount()));
                inputs.clear();
                soak = 0;
            }
            return;
        }
        if (acheson()) {
            Mixture charge = chargeMixture().atTemperature(ElectricHeat.CARBORUNDUM_K);
            double floor = ElectricHeat.CARBORUNDUM_K - 50;
            if (temperature() >= floor) {
                // The reaction drinks heat: it goes on only as fast as the current brings it.
                double wanted = com.trtr.chem.Enthalpies.absorbed(charge, CARBORUNDUM.settle(charge)) / ElectricHeat.GRAPHITISING_SECONDS;
                soak += wanted <= 0 ? 1 : furnace.draw(wanted, floor) / wanted;
            }
            if (soak >= ElectricHeat.GRAPHITISING_SECONDS) {
                Mixture settled = CARBORUNDUM.settle(charge);
                Mixture grit = settled.withoutGases().atTemperature(Heat.AMBIENT_K);
                if (!grit.isEmpty()) outputs.add(com.trtr.fluid.FluidItems.crystals(grit));
                Mixture gas = settled.filter(s -> s.phaseAt(ElectricHeat.CARBORUNDUM_K) == Substance.Phase.GAS);
                if (!gas.isEmpty() && level instanceof ServerLevel server) {
                    Atmosphere.release(server, worldPosition, gas.atTemperature(Heat.AMBIENT_K));
                }
                inputs.clear();
                soak = 0;
            }
            return;
        }
        Soak soaking = registered();
        if (soaking != null) {
            soak = temperature() >= soaking.kelvin() - 50 ? soak + 1 : 0;
            if (soak >= ElectricHeat.GRAPHITISING_SECONDS) {
                outputs.add(soaking.product().apply(chargeMixture()));
                inputs.clear();
                soak = 0;
            }
            return;
        }
        soak = 0;
        if (temperature() < Plating.SLIME_ROAST_K) return;
        // One lot of slime a second: silver, gold, a little platinum, and the rest as slag.
        for (int i = 0; i < inputs.size(); i++) {
            ItemStack stack = inputs.get(i);
            if (!stack.is(ElectricModule.ANODE_SLIME.get())) continue;
            Plating.Parted parted = Plating.partSlime(Compositions.of(stack));
            addMetal(ElectricSubstances.SILVER, parted.silver());
            addMetal(ElectricSubstances.GOLD, parted.gold());
            addMetal(ElectricSubstances.PLATINUM, parted.platinum());
            Plating.Roasted roasted = Plating.burnSelenium(parted.residue(), temperature());
            if (!roasted.residue().isEmpty()) outputs.add(Compositions.with(TRTRItems.SLAG.get(), roasted.residue()));
            // The selenium leaves as its oxide: a vessel of water beside the furnace takes it up.
            VesselBlockEntity trap = roasted.gas().isEmpty() ? null : waterNearby();
            if (trap != null) {
                trap.addSolids(roasted.gas());
            } else if (!roasted.gas().isEmpty() && level instanceof ServerLevel server) {
                Atmosphere.release(server, worldPosition, roasted.gas());
            }
            stack.shrink(1);
            if (stack.isEmpty()) inputs.remove(i);
            break;
        }
    }

    private static final com.trtr.chem.ReactionRegistry CARBORUNDUM = new com.trtr.chem.ReactionRegistry().register(com.trtr.chem.LateChemReactions.CARBORUNDUM);

    // ---- 一池钢（steel.SteelBath）

    @Override
    public Mixture bath() {
        return kind() == Kind.ARC ? furnace.contents() : Mixture.empty(Heat.AMBIENT_K);
    }

    @Override
    public double bathK() {
        return temperature();
    }

    @Override
    public boolean fluid() {
        return kind() == Kind.ARC && com.trtr.process.ArcBath.steel(furnace);
    }

    /** 精炼一秒，再把冒出来的气放掉。 */
    private void refine() {
        blown = lance;
        lance = Mixture.empty(Heat.AMBIENT_K);
        Mixture gas = com.trtr.process.ArcBath.refine(furnace, blown).atTemperature(Heat.AMBIENT_K);
        if (!(level instanceof ServerLevel server) || gas.isEmpty()) return;
        // The pipe at its side brings the oxygen: what boils off leaves by the roof.
        if (level.getGameTime() - lanced < 20 * 60) Atmosphere.releaseUp(server, worldPosition, gas);
        else Atmosphere.release(server, worldPosition, gas);
        if (gas.amountOf(TRTRSubstances.CARBON_MONOXIDE) > 0.02) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05, worldPosition.getZ() + 0.5, 3, 0.2, 0.1, 0.2, 0.02);
        }
    }

    /** 氧枪里掺的氩至多是氧的这么多倍：氩氧炉吹到最后也就是一份氧三四份氩。 */
    private static final double MOST_ARGON = 4;

    /** 炉边的气管：化平了的钢收氧和氩，氧一秒至多和转炉吹得一样猛。掺着别的气（空气里的氮）不收，钢会吸进去发脆。 */
    @Override
    public Mixture receiveGas(Mixture gas) {
        double oxygen = gas.amountOf(TRTRSubstances.OXYGEN), argon = gas.amountOf(com.trtr.vacuum.VacuumChemistry.ARGON);
        if (!fluid() || oxygen + argon < 0.98 * gas.totalMoles() || oxygen + argon <= 0) return gas;
        double most = com.trtr.process.Steelmaking.blowOxygen(furnace.contents(), 1);
        double share = oxygen <= 0 ? 1 : Math.clamp((most - lance.amountOf(TRTRSubstances.OXYGEN)) / oxygen, 0, 1);
        if (argon > 0) share = Math.min(share, Math.clamp((MOST_ARGON * most - lance.amountOf(com.trtr.vacuum.VacuumChemistry.ARGON)) / argon, 0, 1));
        if (share <= 0) return gas;
        lance = lance.plusAll(gas.scaled(share).atTemperature(Heat.AMBIENT_K));
        if (level != null) lanced = level.getGameTime();
        return share >= 1 ? Mixture.empty(Heat.AMBIENT_K) : gas.scaled(1 - share);
    }

    /** 上一秒氧枪吹进去的气。 */
    public Mixture blown() {
        return blown;
    }

    /** 扒渣：返回扒出来的一块块渣。 */
    public List<ItemStack> rakeSlag() {
        Mixture slag = com.trtr.process.ArcBath.rake(furnace);
        if (slag.isEmpty()) return List.of();
        setChanged();
        return com.trtr.ironworks.IronworksModule.slagPieces(slag, temperature(), level, worldPosition);
    }

    private void addMetal(Substance metal, double mol) {
        if (mol >= 0.001) outputs.add(ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, metal, mol)));
    }

    /** 相邻的、装着水的流体容器：磷蒸气、二氧化硒通进水里收住。 */
    private VesselBlockEntity waterNearby() {
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof VesselBlockEntity vessel
                    && vessel.solution().waterMb() >= 100) {
                return vessel;
            }
        }
        return null;
    }

    // ---- interaction

    private boolean accepts(ItemStack held) {
        if (kind() == Kind.RESISTANCE) {
            if (held.is(ElectricModule.ANODE_SLIME.get()) || held.is(ElectricModule.GREEN_ELECTRODE.get()) || held.is(ElectricModule.GRAPHITE_ELECTRODE.get())
                    || FIRINGS.stream().anyMatch(firing -> held.is(firing.green().get()))) return true;
            // Acheson charge: anything that is mostly silica or mostly carbon (sand, quartz, coke, charcoal).
            Mixture mixture = Compositions.of(held);
            if (mixture.isEmpty() || held.isDamageableItem() || com.trtr.fluid.FluidItems.capacity(held) > 0) return false;
            double silica = mixture.amountOf(TRTRSubstances.SILICA);
            double carbon = mixture.amountOf(TRTRSubstances.CARBON);
            return silica >= 0.5 * mixture.totalMoles() || carbon >= 0.5 * mixture.totalMoles() || forSoak(held);
        }
        return held.is(ElectricModule.GRAPHITE_ELECTRODE.get()) || com.trtr.steel.Scrap.refusal(held) == null && !charge(held).isEmpty();
    }

    /** 一件料带进去什么：金属件连镀层，旧工具少掉磨去的；别的照成分。 */
    public static Mixture charge(ItemStack stack) {
        Mixture metal = com.trtr.steel.Scrap.charge(stack);
        return metal != null ? metal : Compositions.of(stack);
    }

    @Override
    public boolean wants(ItemStack held) {
        return accepts(held) || kind() == Kind.ARC && (held.is(com.trtr.ironworks.IronworksModule.RABBLE.get()) || held.is(com.trtr.ironworks.IronworksModule.SAMPLING_SPOON.get())
                || com.trtr.steel.Scrap.refusal(held) != null);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (kind() == Kind.ARC && held.is(com.trtr.ironworks.IronworksModule.SAMPLING_SPOON.get())) {
            furnace.setContents(com.trtr.ironworks.Samples.scoop(player, this, furnace.contents(), fluid()));
            setChanged();
            return;
        }
        if (kind() == Kind.ARC && held.is(com.trtr.ironworks.IronworksModule.RABBLE.get())) {
            List<ItemStack> slag = fluid() ? rakeSlag() : List.of();
            if (slag.isEmpty()) {
                player.displayClientMessage(Component.translatable(fluid() ? "message.trtr.arc.no_slag" : "message.trtr.sample.nothing"), true);
                return;
            }
            slag.forEach(this::drop);
            held.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            player.causeFoodExhaustion(com.trtr.process.Muscle.exhaustion(2000, com.trtr.process.Muscle.Limb.ARMS)); // a few kilograms drawn over the sill, a dozen pulls
            level.playSound(null, worldPosition, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1, 0.6F);
            player.displayClientMessage(status(), true);
            return;
        }
        Component refusal = kind() == Kind.ARC ? com.trtr.steel.Scrap.refusal(held) : null;
        if (refusal != null) {
            player.displayClientMessage(refusal, true);
            return;
        }
        if (insert(held.copyWithCount(1))) {
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7F, 0.8F);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.cell_full"), true);
        }
    }

    /** 装一件料；装不下或不收返回 false。 */
    public boolean insert(ItemStack stack) {
        if (stack.isEmpty() || !accepts(stack)) return false;
        if (kind() == Kind.ARC) {
            if (stack.is(ElectricModule.GRAPHITE_ELECTRODE.get())) {
                if (electrodeSeconds > (MAX_ELECTRODES - 1) * ElectricHeat.ELECTRODE_SECONDS) return false;
                electrodeSeconds += ElectricHeat.ELECTRODE_SECONDS;
                arcsSet = Math.max(arcsSet, arcs());
            } else if (!furnace.charge(charge(stack), params())) {
                return false;
            } else {
                broughtIn(stack.copyWithCount(1));
            }
            setChanged();
            return true;
        }
        if (stack.is(ElectricModule.GRAPHITE_ELECTRODE.get())) {
            if (rods >= ElectricHeat.RODS) return false;
            rods++;
            setChanged();
            return true;
        }
        broughtIn(stack.copyWithCount(1));
        stack = stack.copy();
        stack.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        for (ItemStack slot : inputs) {
            if (ItemStack.isSameItemSameComponents(slot, stack) && slot.getCount() < slot.getMaxStackSize()) {
                slot.grow(1);
                setChanged();
                return true;
            }
        }
        if (inputs.size() >= SLOTS) return false;
        inputs.add(stack.copyWithCount(1));
        setChanged();
        return true;
    }

    /** 漏斗口：玩家能投的都收。砂和炭两样各走各的漏斗也行，按 SiO2 : C = 1 : 3 配着收。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!accepts(one) || one.isDamageableItem() || com.trtr.fluid.FluidItems.capacity(one) > 0) return false;
        if (kind() == Kind.ARC) {
            if (!one.is(ElectricModule.GRAPHITE_ELECTRODE.get()) && furnace.contents().totalMoles() > ElectricHeat.ARC_CAPACITY_MOL / 2) return false;
        } else if (one.is(ElectricModule.GRAPHITE_ELECTRODE.get())) {
            return false; // the rods are set by hand
        } else if (one.is(ElectricModule.ANODE_SLIME.get()) || one.is(ElectricModule.GREEN_ELECTRODE.get())) {
            if (inputs.stream().mapToInt(ItemStack::getCount).sum() >= PORT_PIECES) return false;
        } else {
            Mixture charge = chargeMixture();
            Mixture added = Compositions.of(one);
            double silica = charge.amountOf(TRTRSubstances.SILICA);
            double carbon = charge.amountOf(TRTRSubstances.CARBON);
            if (added.amountOf(TRTRSubstances.CARBON) >= 0.5 * added.totalMoles()) {
                if (carbon >= 3 * silica - 1e-9) return false;
            } else if (silica >= SILICA_PORT_MOL || carbon < 3 * silica - 1e-9) {
                return false;
            }
        }
        return simulate || one.is(ElectricModule.GRAPHITE_ELECTRODE.get()) && !hasRoomFor(one) ? hasRoomFor(one) : insert(one.copyWithCount(1));
    }

    private boolean hasRoomFor(ItemStack one) {
        if (kind() == Kind.ARC) {
            return one.is(ElectricModule.GRAPHITE_ELECTRODE.get()) ? electrodeSeconds <= (Math.max(1, arcsSet) - 1) * ElectricHeat.ELECTRODE_SECONDS
                    : furnace.fits(charge(one), params());
        }
        return inputs.size() < SLOTS || inputs.stream().anyMatch(slot -> ItemStack.isSameItemSameComponents(slot, one)
                && slot.getCount() < slot.getMaxStackSize());
    }

    /** 漏斗口：电阻炉的成品随出随取；电弧炉和手一样，断了电才出炉。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (outputs.isEmpty() && kind() == Kind.ARC && !on && !furnace.contents().isEmpty()) {
            List<ItemStack> heat = poured(furnace.contents(), temperature());
            if (simulate && ladleBelow() != null) heat = poured(without(furnace.contents(), com.trtr.process.ArcBath.metal(furnace.contents(), temperature())), temperature());
            if (simulate) return heat.isEmpty() ? ItemStack.EMPTY : heat.get(0);
            outputs.addAll(tap());
        }
        if (outputs.isEmpty()) return ItemStack.EMPTY;
        ItemStack first = outputs.get(0);
        if (simulate) return first.copyWithCount(Math.min(max, first.getCount()));
        ItemStack taken = first.split(max);
        if (first.isEmpty()) outputs.remove(0);
        setChanged();
        return taken;
    }

    /** 出炉：金属相成一块合金，其余成渣。 */
    public List<ItemStack> tap() {
        List<ItemStack> out = new ArrayList<>(outputs);
        outputs.clear();
        if (kind() == Kind.ARC && !furnace.contents().isEmpty()) {
            double hearthK = temperature();
            Mixture all = furnace.dump();
            LadleBlockEntity ladle = ladleBelow();
            Mixture metal = com.trtr.process.ArcBath.metal(all, hearthK);
            if (ladle != null && metal.totalMoles() >= 0.01) {
                double left = metal.totalMoles() - ladle.pour(metal, hearthK);
                out.addAll(poured(without(all, metal), hearthK));
                if (left >= 0.01) out.addAll(solid(metal.scaled(left / metal.totalMoles()), hearthK));
            } else {
                out.addAll(poured(all, hearthK));
            }
            if (all.filter(com.trtr.process.ArcBath::isMetal).totalMoles() >= 0.01) {
                com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/arc_furnace");
            }
            for (ItemStack made : out) com.trtr.forge.Workpieces.hot(made, Math.min(hearthK, MAX_SOLID_K), level, worldPosition);
        }
        setChanged();
        return out;
    }

    /** 出钢时钢包放在哪一格接得住。 */
    public List<BlockPos> ladlePlaces() {
        return List.of(worldPosition.below());
    }

    private LadleBlockEntity ladleBelow() {
        return level != null && level.getBlockEntity(worldPosition.below()) instanceof LadleBlockEntity ladle ? ladle : null;
    }

    /** 倒出来凝住的那一块至多这么热：炉里三千多度，离了弧很快就不那么白了。 */
    private static final double MAX_SOLID_K = 1800;

    private static Mixture without(Mixture all, Mixture part) {
        Mixture rest = all;
        for (var entry : part.asMap().entrySet()) rest = rest.plus(entry.getKey(), -entry.getValue());
        return rest;
    }

    /** 没进钢包的金属：碳钢浇成钢条，带着锭头；合金、别的金属凝成一块。 */
    private List<ItemStack> solid(Mixture metal, double kelvin) {
        Mixture cold = metal.atTemperature(Heat.AMBIENT_K);
        boolean plain = com.trtr.chem.IronProperties.ironMol(cold) >= 0.9 * cold.totalMoles() && com.trtr.chem.IronProperties.ironMol(cold) >= Compositions.INGOT_MOL
                && com.trtr.chem.IronProperties.carbonPercent(cold) < 2 && !com.trtr.chem.AlloySteel.isAlloySteel(cold);
        return plain ? com.trtr.ironworks.IronworksModule.steelBars(cold, Math.min(kelvin, MAX_SOLID_K), level == null ? 0 : level.getGameTime(), ambientK())
                : List.of(ElectricModule.metal(cold.withoutGases()));
    }

    /** 炉里这些东西倒出来是哪几件：一块合金、一份渣。 */
    private List<ItemStack> poured(Mixture contents, double kelvin) {
        List<ItemStack> out = new ArrayList<>();
        Mixture all = contents.atTemperature(Heat.AMBIENT_K);
        Mixture metal = com.trtr.process.ArcBath.metal(all, kelvin);
        Mixture rest = without(all, metal);
        if (metal.totalMoles() >= 0.01) out.addAll(solid(metal, kelvin));
        if (rest.totalMoles() >= 0.01) out.add(Compositions.with(TRTRItems.SLAG.get(), rest));
        return out;
    }

    @Override
    public void useEmpty(Player player) {
        port.refresh();
        if (kind() == Kind.ARC && !player.isShiftKeyDown() && com.trtr.scene.BathMenu.open(player, this)) return;
        if (player.isShiftKeyDown()) {
            double step = kind() == Kind.ARC ? ElectricHeat.ARC_STEP_K : ElectricHeat.SETPOINT_STEP_K;
            double top = kind() == Kind.ARC ? ElectricHeat.ARC_K : ElectricHeat.RESISTANCE_MAX_K;
            double low = kind() == Kind.ARC ? ElectricHeat.ARC_MIN_K : ElectricHeat.SETPOINT_MIN_K;
            setSetpoint(setpoint() + step > top + 1e-6 ? low : setpoint() + step);
            player.displayClientMessage(status(), true);
            return;
        }
        boolean hasProduct = !outputs.isEmpty() || (kind() == Kind.ARC && !on && !furnace.contents().isEmpty());
        if (hasProduct) {
            tap().forEach(stack -> KnappingMenu.give(player, stack));
            return;
        }
        setOn(!on);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, on ? 0.7F : 0.5F);
        player.displayClientMessage(status(), true);
    }

    public Component status() {
        net.minecraft.network.chat.MutableComponent line = Component.translatable(on ? "message.trtr.electric_furnace_on" : "message.trtr.electric_furnace_off",
                com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, temperature(), fullK()), String.format(java.util.Locale.ROOT, "%.0f", fullK()),
                ElectricBlockEntity.gridStatus(this, electric), kind() == Kind.ARC ? Component.translatable("message.trtr.electric_furnace_electrodes", arcs(), electrodeSeconds)
                        : Component.translatable("message.trtr.electric_furnace_rods", rods, Math.round(ratedWatts() / 1000)));
        if (!fluid()) return line;
        com.trtr.process.Refining.Reading bath = reading();
        return line.append(" · ").append(Component.translatable("sense.trtr.bath." + bath.look().key())).append(" · ")
                .append(Component.translatable("sense.trtr.bath_slag." + bath.slag().key()));
    }

    @Override
    public int analogSignal() {
        return (int) Math.min(15, Math.round(15 * (temperature() - Heat.AMBIENT_K) / (ElectricHeat.ARC_K - Heat.AMBIENT_K)));
    }

    @Override
    public void neighbourChanged() {
        port.refresh();
    }

    @Override
    public void dropContents() {
        inputs.forEach(this::drop);
        inputs.clear();
        tap().forEach(this::drop);
        int electrodes = electrodeSeconds / ElectricHeat.ELECTRODE_SECONDS;
        if (electrodes + rods > 0) drop(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get(), electrodes + rods));
        electrodeSeconds = 0;
        rods = 0;
        arcsSet = 0;
    }

    // ---- electric side

    @Override
    public ElectricNode electricNode() {
        return node;
    }

    @Override
    public boolean ensureElectricJoined() {
        return port.join();
    }

    @Override
    public void refreshElectricLinks() {
        port.refresh();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        port.join();
    }

    @Override
    public void setRemoved() {
        port.leave();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        port.leave();
        super.onChunkUnloaded();
    }

    private static ListTag save(List<ItemStack> stacks, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack stack : stacks) if (!stack.isEmpty()) list.add(stack.save(registries));
        return list;
    }

    private static void load(List<ItemStack> into, ListTag list, HolderLookup.Provider registries) {
        into.clear();
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(registries, list.getCompound(i));
            if (!stack.isEmpty()) into.add(stack);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        skin.save(tag);
        tag.put("inputs", save(inputs, registries));
        tag.put("outputs", save(outputs, registries));
        tag.putBoolean("on", on);
        tag.putDouble("setpoint", setpoint);
        tag.putInt("electrode", electrodeSeconds);
        tag.putInt("rods", rods);
        tag.putInt("arcs", arcsSet);
        tag.putDouble("soak", soak);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        skin.load(tag);
        load(inputs, tag.getList("inputs", Tag.TAG_COMPOUND), registries);
        load(outputs, tag.getList("outputs", Tag.TAG_COMPOUND), registries);
        on = tag.getBoolean("on");
        setpoint = tag.getDouble("setpoint");
        electrodeSeconds = tag.getInt("electrode");
        rods = tag.getInt("rods");
        arcsSet = tag.contains("arcs") ? tag.getInt("arcs") : arcs();
        soak = tag.getDouble("soak");
    }
}
