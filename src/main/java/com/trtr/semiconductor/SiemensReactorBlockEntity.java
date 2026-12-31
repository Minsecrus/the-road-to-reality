package com.trtr.semiconductor;

import static com.trtr.semiconductor.SemiconductorSubstances.SILICON;
import static com.trtr.semiconductor.SemiconductorSubstances.SILICON_TETRACHLORIDE;
import static com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.LiquidPort;
import com.trtr.synthesis.GasRouting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 西门子炉：石英钟罩里两根细硅芯通电烧到 1100 ℃，三氯氢硅和氢气吹过去，硅一层层长在棒上。
 * 过一遍只有三成多变成硅，其余出来冷凝成尾液，从管道回去；氢和氯化氢从出气口走，正好回氯化床。
 */
public class SiemensReactorBlockEntity extends LabBlockEntity implements GasReceiver, LiquidPort {
    /** 棒是靠自己的电阻热着的，热全辐射掉了：真实里一公斤硅要一百多度电，这里连同时间一起压缩。 */
    public static final double WATTS = 20_000;
    private static final double SILANE_PER_SECOND = 0.025;
    private static final double TANK_MB = 4000;
    private static final int BOTTLES = 6;

    private final List<ItemStack> bottles = new ArrayList<>();
    private final List<ItemStack> out = new ArrayList<>();
    private Mixture gas = Mixture.empty(Heat.AMBIENT_K);
    private Mixture tails = Mixture.empty(Heat.AMBIENT_K);
    private double feed;
    private Trace feedTrace = Trace.NONE;
    private double rod;
    private double[] atoms = new double[Dopant.values().length];

    public SiemensReactorBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.SIEMENS_REACTOR_ENTITY.get(), pos, state);
    }

    public double rodMol() { return rod; }

    private boolean hasFeed() {
        return feed > 1e-6 || !bottles.isEmpty();
    }

    /** 缺什么（译文键的末段）；什么都不缺返回 null。 */
    private String lacking() {
        if (!hasFeed()) return "siemens_no_feed";
        if (gas.amountOf(TRTRSubstances.HYDROGEN) < 0.01) return "siemens_no_hydrogen";
        return Oils.volumeMb(tails) >= TANK_MB ? "siemens_tails_full" : null;
    }

    @Override
    protected double watts() {
        return hasFeed() && Oils.volumeMb(tails) < TANK_MB ? WATTS : 0;
    }

    @Override
    protected boolean fitted() {
        return rod > 0.5;
    }

    @Override
    public Mixture receiveGas(Mixture incoming) {
        if (GasRouting.busy(this)) return incoming;
        Mixture[] result = accept(gas, incoming, BUFFER_MOL);
        gas = result[0];
        setChanged();
        return result[1];
    }

    @Override
    public void stepSecond() {
        heat(Chlorosilanes.ROD_K);
        if (temperature >= Chlorosilanes.ROD_MIN_K && hasFeed() && Oils.volumeMb(tails) < TANK_MB) {
            if (feed <= 1e-6) {
                ItemStack bottle = bottles.removeFirst();
                feed = Lab.SILANE_BOTTLE_MOL;
                feedTrace = bottle.getOrDefault(SemiconductorModule.TRACE.get(), Trace.NONE);
                stow(out, new ItemStack(SemiconductorModule.REAGENT_BOTTLE.get()));
            }
            double hydrogen = gas.amountOf(TRTRSubstances.HYDROGEN);
            double silane = Math.min(Math.min(feed, SILANE_PER_SECOND), hydrogen / Chlorosilanes.HYDROGEN_RATIO);
            if (silane > 1e-9) {
                double before = rod;
                feed -= silane;
                Mixture stream = Mixture.of(Chlorosilanes.ROD_K, TRICHLOROSILANE, silane * Chlorosilanes.REDUCED)
                        .plus(TRTRSubstances.HYDROGEN, silane * Chlorosilanes.REDUCED);
                Mixture reduced = solve(SemiconductorReactions.SIEMENS_DEPOSITION, stream);
                Mixture side = solve(SemiconductorReactions.SIEMENS_SIDE,
                        Mixture.of(Chlorosilanes.ROD_K, TRICHLOROSILANE, silane * Chlorosilanes.DISPROPORTIONED));
                gas = gas.plus(TRTRSubstances.HYDROGEN, side.amountOf(TRTRSubstances.HYDROGEN) - silane * Chlorosilanes.REDUCED)
                        .plus(FluidSubstances.HYDROCHLORIC_ACID, reduced.amountOf(FluidSubstances.HYDROCHLORIC_ACID));
                tails = tails.plus(SILICON_TETRACHLORIDE, side.amountOf(SILICON_TETRACHLORIDE))
                        .plus(TRICHLOROSILANE, silane * (1 - Chlorosilanes.REDUCED - Chlorosilanes.DISPROPORTIONED));
                rod += reduced.amountOf(SILICON) + side.amountOf(SILICON);
                for (Dopant dopant : Dopant.values()) atoms[dopant.ordinal()] += feedTrace.of(dopant) * (rod - before);
                double whole = Crystal.LENGTH * Crystal.SILICON_CELL_MOL;
                if (rod >= whole) {
                    double[] mean = new double[atoms.length];
                    for (int i = 0; i < mean.length; i++) {
                        mean[i] = atoms[i] / rod;
                        atoms[i] = mean[i] * (rod - whole);
                    }
                    rod -= whole;
                    // The quartz bell and the steel plate give the rod back a little of what the still took out.
                    Trace trace = Trace.of(mean).plus(Trace.of(Dopant.BORON, 1e12, Dopant.PHOSPHORUS, 3e12, Dopant.METAL, 1e12));
                    stow(out, SemiconductorModule.stack(Crystal.even(Semiconductor.SILICON, trace, Crystal.LENGTH)));
                    SemiconductorModule.milestone(this, "semiconductor/pure_silicon");
                }
            }
        }
        // What the rods have not used goes on: hydrogen chloride and hydrogen, back to the bed.
        double spent = gas.amountOf(FluidSubstances.HYDROCHLORIC_ACID);
        if (spent > 0) {
            Mixture leaving = Mixture.of(Heat.AMBIENT_K, FluidSubstances.HYDROCHLORIC_ACID, spent).plus(TRTRSubstances.HYDROGEN, Math.min(spent, 0.2 * gas.amountOf(TRTRSubstances.HYDROGEN)));
            for (var part : leaving.asMap().entrySet()) gas = gas.plus(part.getKey(), -part.getValue());
            send(leaving);
        }
        FluidTransport.push(this);
    }

    private static Mixture solve(Reaction reaction, Mixture charge) {
        return reaction.solve(charge).output();
    }

    @Override
    protected boolean takes(ItemStack held) {
        return held.is(SemiconductorModule.TRICHLOROSILANE_BOTTLE.get()) || FluidItems.capacity(held) > 0;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!one.is(SemiconductorModule.TRICHLOROSILANE_BOTTLE.get()) || bottles.size() >= BOTTLES) return false;
        if (!simulate) {
            bottles.add(one.copyWithCount(1));
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        return unstow(out, max, simulate);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (FluidItems.capacity(held) > 0) {
            if (FluidItems.content(held).isEmpty()) {
                Solution taken = drain(FluidItems.capacity(held));
                if (!taken.isEmpty()) afterScooping(player, hand, held, taken);
            }
            player.displayClientMessage(status(), true);
            return;
        }
        super.use(player, hand, held);
    }

    @Override
    public void useEmpty(Player player) {
        if (!out.isEmpty()) giveAll(player, out);
        super.useEmpty(player);
    }

    @Override
    public Component status() {
        var text = Component.translatable("message.trtr.siemens_reactor", kelvin(temperature),
                Math.round(100 * rod / (Crystal.LENGTH * Crystal.SILICON_CELL_MOL)), bottles.size(), Math.round(Oils.volumeMb(tails)));
        String lacking = lacking();
        return lacking == null ? text : text.append(" · ").append(Component.translatable("message.trtr." + lacking));
    }

    // —— 液口：只出不进 ——

    @Override
    public double freeMb() {
        return 0;
    }

    @Override
    public double fill(Solution incoming) {
        return 0;
    }

    @Override
    public double outflowMb() {
        return Oils.volumeMb(tails);
    }

    @Override
    public Solution peek(double milliBuckets) {
        return Oils.of(tails).portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = peek(milliBuckets);
        double volume = Oils.volumeMb(tails);
        tails = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6 ? Mixture.empty(Heat.AMBIENT_K) : tails.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    @Override
    public void dropContents() {
        out.forEach(this::drop);
        bottles.forEach(this::drop);
        int cells = (int) (rod / Crystal.SILICON_CELL_MOL);
        if (cells > 0) {
            double[] mean = new double[atoms.length];
            for (int i = 0; i < mean.length; i++) mean[i] = atoms[i] / rod;
            drop(SemiconductorModule.stack(Crystal.even(Semiconductor.SILICON, Trace.of(mean), cells)));
        }
        spillChlorides(feed + tails.totalMoles());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveStacks(tag, "bottles", bottles, registries);
        saveStacks(tag, "out", out, registries);
        tag.put("gas", MixtureNbt.write(gas));
        tag.put("tails", MixtureNbt.write(tails));
        tag.putDouble("feed", feed);
        tag.putDouble("rod", rod);
        CompoundTag trace = new CompoundTag();
        CompoundTag grown = new CompoundTag();
        for (Dopant dopant : Dopant.values()) {
            trace.putDouble(dopant.id(), feedTrace.of(dopant));
            grown.putDouble(dopant.id(), atoms[dopant.ordinal()]);
        }
        tag.put("feed_trace", trace);
        tag.put("atoms", grown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadStacks(tag, "bottles", bottles, registries);
        loadStacks(tag, "out", out, registries);
        gas = MixtureNbt.read(tag.getCompound("gas"));
        tails = MixtureNbt.read(tag.getCompound("tails"));
        feed = tag.getDouble("feed");
        rod = tag.getDouble("rod");
        double[] trace = new double[atoms.length];
        for (Dopant dopant : Dopant.values()) {
            trace[dopant.ordinal()] = tag.getCompound("feed_trace").getDouble(dopant.id());
            atoms[dopant.ordinal()] = tag.getCompound("atoms").getDouble(dopant.id());
        }
        feedTrace = Trace.of(trace);
    }
}
