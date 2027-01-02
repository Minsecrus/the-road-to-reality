package com.trtr.reactor;

import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.knowledge.Milestones;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.PileControl;
import com.trtr.process.PileRules;
import com.trtr.process.PileTrial;
import com.trtr.process.RadiationRules;
import com.trtr.radiation.Contamination;
import com.trtr.radiation.RadiationField;
import com.trtr.radiation.RadiationModule;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 控制台：认出旁边那座堆，每秒替它算一步（规则在 {@link PileRules}），按定好的功率提放控制棒。
 * 倍增太快、燃料太热、功率冲过头就自动停堆；它自己断了电，控制棒没人管，也会落下去。
 */
public class PileConsoleBlockEntity extends ElectricBlockEntity implements com.trtr.measure.Heated, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    public enum Kind { CONSOLE }

    public static final double WATTS = 200;
    /** 控制台到堆至多几格；堆一边至多几格。 */
    public static final int RANGE = 10;
    public static final int MAX_SPAN = 24;
    private static final int MAX_BLOCKS = 6000;
    private static final int SURVEY_SECONDS = 5;
    private final PileRules.Core core = new PileRules.Core();
    private int setting;
    private boolean tripped;
    private String tripReason = "";
    private boolean source;
    private boolean powered;
    private boolean critical;
    private boolean nuclear;
    /** 气动管里正照着的样品，和它受了多少 MW·s。 */
    private ItemStack sample = ItemStack.EMPTY;
    private double irradiated;
    private int seconds;
    private double inserted;
    private double rodBlocks;

    // the pile as last surveyed; not saved
    private PileRules.Lattice lattice = new PileRules.Lattice(0, 0, 0, 0, 1, 0, 0, 0, 1, 1, 1);
    private List<BlockPos> channels = List.of();
    private List<BlockPos> drives = List.of();
    private List<BlockPos> circulators = List.of();

    public PileConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(ReactorModule.CONSOLE_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return WATTS;
    }

    public PileRules.Core core() {
        return core;
    }

    public PileRules.Lattice lattice() {
        return lattice;
    }

    public boolean tripped() {
        return tripped;
    }

    /** 停堆是人按的，不是它自己跳的。 */
    public boolean trippedByHand() {
        return tripped && tripReason.equals("hand");
    }

    public double target() {
        return PileControl.watts(setting);
    }

    public int setting() {
        return setting;
    }

    public List<BlockPos> channels() {
        return channels;
    }

    public boolean powered() {
        return powered;
    }

    /** 自动停堆的缘由；没停是空的。 */
    public String tripReason() {
        return tripped ? tripReason : "";
    }

    /** 气动管里照着的样品，和照到几成。 */
    public ItemStack sample() {
        return sample;
    }

    public double irradiated() {
        return irradiated / IsotopeItem.MEGAWATT_SECONDS;
    }

    /** 堆、棒、风机、锅炉此刻的样子，抄出来的一份，试算拿去往前推。 */
    public PileTrial.Pile now() {
        List<PileTrial.Rod> rods = new ArrayList<>();
        for (BlockPos at : drives) if (level.isLoaded(at) && level.getBlockEntity(at) instanceof RodDriveBlockEntity drive) rods.add(new PileTrial.Rod(drive.withdrawn(), drive.reach(), drive.permitted() ? drive.told() : 0));
        List<PileTrial.Fan> fans = new ArrayList<>();
        for (BlockPos at : circulators) {
            if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof CirculatorBlockEntity fan)) continue;
            BoilerBlockEntity boiler = fan.boiler();
            fans.add(new PileTrial.Fan(fan.speed(), fan.taken(), boiler == null ? null : boiler.boiler().copy(), boiler != null && boiler.hasFeedPump() && !boiler.badWater()));
        }
        return new PileTrial.Pile(core.copy(), lattice, rods, fans, source, powered, target(), tripped);
    }

    public void setSource(boolean fitted) {
        source = fitted;
        setChanged();
    }

    public boolean hasSource() {
        return source;
    }

    public void set(int to) {
        change(to - setting);
    }

    public void change(int by) {
        setting = PileControl.clamp(setting + by);
        setChanged();
    }

    /** 手按的停堆，或者复位。 */
    public void scram() {
        if (tripped) {
            tripped = false;
            setting = Math.min(setting, 1);
            setChanged();
        } else {
            trip("hand");
        }
    }

    private void trip(String reason) {
        if (tripped) return;
        tripped = true;
        tripReason = reason;
        level.playSound(null, worldPosition, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 2.0F, 0.8F);
        setChanged();
    }

    // ---- 认堆

    /** 找到堆，数清楚它。测试直接调用。 */
    public void survey() {
        BlockPos seed = channels.isEmpty() ? null : channels.getFirst();
        if (seed == null || !(level.getBlockEntity(seed) instanceof FuelChannelBlockEntity)) {
            seed = BlockPos.findClosestMatch(worldPosition, RANGE, RANGE, pos -> level.isLoaded(pos) && level.getBlockState(pos).is(ReactorModule.FUEL_CHANNEL.get())).orElse(null);
        }
        List<BlockPos> found = new ArrayList<>(), rods = new ArrayList<>(), fans = new ArrayList<>();
        int solid = 0, heavy = 0, slugs = 0, metal = 0, rodCells = 0;
        double dirt = 0, fuelDirt = 0, burned = 0;
        BlockPos.MutableBlockPos low = new BlockPos.MutableBlockPos(), high = new BlockPos.MutableBlockPos();
        if (seed != null) {
            low.set(seed);
            high.set(seed);
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            seen.add(seed);
            queue.add(seed);
            while (!queue.isEmpty() && seen.size() < MAX_BLOCKS * 2) {
                BlockPos at = queue.poll();
                BlockState state = level.getBlockState(at);
                if (state.is(ReactorModule.CIRCULATOR.get())) {
                    fans.add(at);
                    continue;
                }
                if (state.is(ReactorModule.ROD_DRIVE.get())) {
                    rods.add(at);
                    continue;
                }
                if (!state.is(ReactorModule.PILE)) continue;
                low.set(Math.min(low.getX(), at.getX()), Math.min(low.getY(), at.getY()), Math.min(low.getZ(), at.getZ()));
                high.set(Math.max(high.getX(), at.getX()), Math.max(high.getY(), at.getY()), Math.max(high.getZ(), at.getZ()));
                if (state.is(ReactorModule.HEAVY_WATER_TANK.get())) {
                    heavy++;
                } else if (state.is(ReactorModule.FUEL_CHANNEL.get()) && level.getBlockEntity(at) instanceof FuelChannelBlockEntity channel) {
                    found.add(at);
                    for (FuelChannelBlockEntity.Slug slug : channel.slugs()) {
                        slugs++;
                        if (slug.metal()) metal++;
                        fuelDirt += slug.poison();
                        burned += slug.burned;
                    }
                } else {
                    solid++;
                    if (state.is(ReactorModule.ROD_CHANNEL.get())) rodCells++;
                    if (state.is(ReactorModule.GRAPHITE_BLOCK.get())) dirt += ReactorModule.ELECTRODE_POISON;
                }
                for (Direction side : Direction.values()) {
                    BlockPos next = at.relative(side);
                    if (Math.abs(next.getX() - seed.getX()) < MAX_SPAN && Math.abs(next.getY() - seed.getY()) < MAX_SPAN
                            && Math.abs(next.getZ() - seed.getZ()) < MAX_SPAN && level.isLoaded(next) && seen.add(next)) queue.add(next);
                }
            }
        }
        channels = List.copyOf(found);
        drives = List.copyOf(rods);
        circulators = List.copyOf(fans);
        rodBlocks = rodCells;
        lattice = new PileRules.Lattice(solid, heavy, found.size(), slugs, slugs == 0 ? 1 : metal / (double) slugs, dirt / Math.max(1, solid + found.size()),
                slugs == 0 ? 0 : fuelDirt / slugs, slugs == 0 ? 0 : burned / slugs, high.getX() - low.getX() + 1, high.getY() - low.getY() + 1, high.getZ() - low.getZ() + 1);
        if (seed != null && core.watts <= 0 && level.getBlockEntity(seed) instanceof FuelChannelBlockEntity channel && channel.core.length > 0) {
            core.load(channel.core); // an earlier console left the pile's state here
            channel.core = new double[0];
        }
    }

    // ---- 每秒

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        if (!(level instanceof ServerLevel server)) return;
        powered = ratio > 0.5 && result.demand() > 0;
        second(server);
    }

    /** 过一秒。测试直接调用。 */
    public void second(ServerLevel server) {
        if (seconds++ % SURVEY_SECONDS == 0) survey();
        if (channels.isEmpty()) return;
        inserted = rods(server);
        double pull = 0, cold = 0;
        List<CirculatorBlockEntity> fans = new ArrayList<>();
        for (BlockPos at : circulators) {
            if (!(level.getBlockEntity(at) instanceof CirculatorBlockEntity fan)) continue;
            fans.add(fan);
            pull += fan.wattsPerK();
            cold += fan.wattsPerK() * fan.coldK();
        }
        double around = com.trtr.fluid.Atmosphere.ambientK(server, worldPosition);
        double heat = PileRules.step(core, lattice, inserted, source, pull, pull <= 0 ? around : cold / pull, around);
        for (CirculatorBlockEntity fan : fans) {
            double share = fan.wattsPerK() * Math.max(0, core.fuelK - fan.coldK());
            double accepted = fan.deliver(pull <= 0 ? 0 : Math.min(heat, share));
            if (accepted > 0 && !nuclear && core.watts > 1000) milestone(server, fan);
        }
        if (!critical && core.watts > 100 && core.reactivity > -0.0005) {
            critical = true;
            Milestones.awardNear(server, worldPosition, 32, "nuclear/critical");
        }
        guard();
        fuel(server);
        irradiate(server);
        Looks.show(this, Looks.RUNNING, powered && core.watts > PileRules.VISIBLE_WATTS);
        setChanged();
    }

    /** 控制棒：停堆、没电就放手，否则按定值提放。返回插在堆里的格数。 */
    private double rods(ServerLevel server) {
        double total = 0, change = PileControl.order(core, target(), !tripped && powered);
        for (BlockPos at : drives) {
            if (!(level.getBlockEntity(at) instanceof RodDriveBlockEntity drive)) continue;
            drive.order(change);
            total += drive.insertedBlocks();
        }
        return total;
    }

    private void guard() {
        String reason = powered ? PileControl.trips(core, target()) : "";
        if (!reason.isEmpty()) trip(reason);
    }

    /** 燃耗、包壳，和它漏出来的东西；顺便把射线报上去。 */
    private void fuel(ServerLevel server) {
        double burn = PileRules.burnPerSecond(core.watts, lattice.slugs());
        double broken = PileRules.damage(core.fuelK);
        double shine = PileRules.RUNNING_PER_MW * (core.watts + 5 * core.decayWatts()) / 1e6 / Math.max(1, channels.size());
        boolean hot = core.fuelK > 450;
        double leaking = 0;
        for (BlockPos at : channels) {
            if (!(level.getBlockEntity(at) instanceof FuelChannelBlockEntity channel)) continue;
            for (FuelChannelBlockEntity.Slug slug : channel.slugs()) {
                slug.burned += burn;
                if (!slug.burst && (broken > 0 && server.random.nextDouble() < broken || slug.leaky && hot && server.random.nextInt(1800) == 0)) {
                    slug.burst = true;
                    leaking += 2 + 6 * slug.burned / PileRules.SLUG_LIFE;
                } else if (slug.burst && hot) {
                    leaking += 0.005;
                }
            }
            if (seconds % 2 == 0) RadiationField.report(server, at, shine, 60);
        }
        if (leaking > 0) escape(server, leaking);
    }

    /** 包壳破了：脏东西跟着冷却气走，从风机的缝里、孔口漏到堆的周围。 */
    private void escape(ServerLevel server, double megaBecquerels) {
        BlockPos from = circulators.isEmpty() ? channels.get(server.random.nextInt(channels.size())) : circulators.get(server.random.nextInt(circulators.size()));
        if (megaBecquerels > 0.5 || server.random.nextInt(10) == 0) Contamination.scatter(server, from, megaBecquerels > 0.5 ? megaBecquerels : megaBecquerels * 10, 4);
    }

    /** 样品照够了，气动管把它吹回控制台上。 */
    private void irradiate(ServerLevel server) {
        if (sample.isEmpty()) return;
        irradiated += core.watts / 1e6;
        if (irradiated < IsotopeItem.MEGAWATT_SECONDS) return;
        net.minecraft.world.level.block.Block.popResource(server, worldPosition.above(), IsotopeItem.activated(server.getGameTime()));
        sample = ItemStack.EMPTY;
        irradiated = 0;
        level.playSound(null, worldPosition, SoundEvents.DISPENSER_DISPENSE, SoundSource.BLOCKS, 1.0F, 1.6F);
    }

    private void milestone(ServerLevel server, CirculatorBlockEntity fan) {
        BoilerBlockEntity boiler = fan.boiler();
        if (boiler == null || boiler.boiler().fireWatts() > 0) return;
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(boiler.getBlockPos().relative(side)) instanceof SteamEngineBlockEntity engine && engine.drivesGenerator()) {
                nuclear = true;
                Civilization.reach(server, Milestone.NUCLEAR);
                Milestones.awardNear(server, worldPosition, 32, "nuclear/electricity");
                return;
            }
        }
    }

    // ---- 看

    private static String power(double watts) {
        return watts >= 1e6 ? String.format(Locale.ROOT, "%.2f MW", watts / 1e6) : watts >= 1000 ? String.format(Locale.ROOT, "%.1f kW", watts / 1000)
                : watts >= 0.1 ? String.format(Locale.ROOT, "%.1f W", watts) : String.format(Locale.ROOT, "%.0f mW", watts * 1000);
    }

    /** 控制台上读得出来的：功率、快慢、温度、控制棒、氙。 */
    public Component reading() {
        if (channels.isEmpty()) return Component.translatable("message.trtr.pile.none", RANGE);
        if (!powered) return Component.translatable("message.trtr.pile.no_current");
        double period = core.period();
        MutableComponent text = Component.translatable("message.trtr.pile." + (tripped ? "tripped" : "running"), target() <= 0 ? "0" : power(target()),
                core.watts < PileRules.VISIBLE_WATTS ? Component.translatable("message.trtr.pile.blind") : Component.literal(power(core.watts)),
                com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, core.fuelK, 1500), Math.round(100 * (1 - (inserted / Math.max(1, rodBlocks)))));
        if (tripped) text.append(Component.translatable("message.trtr.pile.trip." + tripReason));
        else if (period < 500) text.append(Component.translatable("message.trtr.pile.period", Math.round(period)));
        return text;
    }

    /** 这座堆行不行、差在哪。 */
    public List<Component> verdict() {
        if (channels.isEmpty()) return List.of(Component.translatable("message.trtr.pile.none", RANGE));
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.trtr.pile.lattice", lattice.dx(), lattice.dy(), lattice.dz(), lattice.slugs(),
                lattice.channels() * PileRules.SLUGS_PER_CHANNEL, String.format(Locale.ROOT, "%.3f", lattice.cold())));
        lines.add(Component.translatable("message.trtr.pile.verdict." + lattice.weakness()));
        double rods = PileRules.rodWorth(rodBlocks, lattice.blocks());
        if (lattice.cold() > 1) {
            lines.add(Component.translatable("message.trtr.pile." + (rods < lattice.cold() - 1 + 0.005 ? "few_rods" : "rods"), drives.size(), String.format(Locale.ROOT, "%.3f", rods)));
            double poison = PileRules.xenonWorth(core.xenon);
            if (poison > 0.001) lines.add(Component.translatable("message.trtr.pile.xenon", String.format(Locale.ROOT, "%.3f", poison)));
        }
        if (!source) lines.add(Component.translatable("message.trtr.pile.no_source"));
        return lines;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(ReactorModule.NEUTRON_SOURCE.get()) && !source || held.is(ReactorModule.SULFUR_CAPSULE.get()) && sample.isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(ReactorModule.SULFUR_CAPSULE.get())) {
            if (!sample.isEmpty()) return;
            sample = held.copyWithCount(1);
            held.consume(1, player);
            setChanged();
            player.displayClientMessage(Component.translatable("message.trtr.pile.sample_in"), true);
            return;
        }
        if (source) return;
        held.consume(1, player);
        setSource(true);
        player.displayClientMessage(Component.translatable("message.trtr.pile.source_in"), true);
    }

    @Override
    public Component status() {
        return reading();
    }

    /** 比较器：功率占满功率的几成。 */
    @Override
    public int analogSignal() {
        return (int) Math.max(core.watts > PileRules.VISIBLE_WATTS ? 1 : 0, Math.min(15, Math.round(15 * core.watts / Math.max(1, lattice.slugs() * PileRules.RATED_SLUG_WATTS))));
    }

    @Override
    public void dropContents() {
        if (source) drop(new ItemStack(ReactorModule.NEUTRON_SOURCE.get()));
        source = false;
        drop(sample);
        sample = ItemStack.EMPTY;
        if (!channels.isEmpty() && level.getBlockEntity(channels.getFirst()) instanceof FuelChannelBlockEntity channel) {
            channel.core = core.save();
            channel.setChanged();
        }
    }

    static void write(CompoundTag tag, String key, double[] values) {
        long[] bits = new long[values.length];
        for (int i = 0; i < bits.length; i++) bits[i] = Double.doubleToRawLongBits(values[i]);
        tag.putLongArray(key, bits);
    }

    static double[] read(CompoundTag tag, String key) {
        long[] bits = tag.getLongArray(key);
        double[] values = new double[bits.length];
        for (int i = 0; i < bits.length; i++) values[i] = Double.longBitsToDouble(bits[i]);
        return values;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        write(tag, "core", core.save());
        tag.putInt("setting", setting);
        tag.putBoolean("tripped", tripped);
        tag.putString("reason", tripReason);
        tag.putBoolean("source", source);
        tag.putBoolean("nuclear", nuclear);
        tag.put("sample", sample.saveOptional(registries));
        tag.putDouble("irradiated", irradiated);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        core.load(read(tag, "core"));
        setting = PileControl.clamp(tag.getInt("setting"));
        tripped = tag.getBoolean("tripped");
        tripReason = tag.getString("reason");
        source = tag.getBoolean("source");
        nuclear = tag.getBoolean("nuclear");
        sample = ItemStack.parseOptional(registries, tag.getCompound("sample"));
        irradiated = tag.getDouble("irradiated");
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return core.fuelK;
    }
}
