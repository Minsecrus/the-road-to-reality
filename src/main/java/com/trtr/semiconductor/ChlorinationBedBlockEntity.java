package com.trtr.semiconductor;

import static com.trtr.semiconductor.SemiconductorSubstances.SILICON;
import static com.trtr.semiconductor.SemiconductorSubstances.SILICON_TETRACHLORIDE;
import static com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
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
import net.minecraft.world.phys.BlockHitResult;

/**
 * 氯化床：碾碎的冶金硅铺在炉算上，下面通干的氯化氢，三百来度就着，出三氯氢硅和四氯化硅，冷凝在自带的罐里，
 * 沿管道往低处流；氢和没用完的氯化氢从出气口走。冷凝下来的四氯化硅、西门子炉的尾液可以从管道倒回来，
 * 床烧到 800 K、有氢就再变回三氯氢硅。
 */
public class ChlorinationBedBlockEntity extends LabBlockEntity implements GasReceiver, LiquidPort {
    public static final double WATTS = 3000;
    public static final double SILICON_CAPACITY = 80;
    public static final double TANK_MB = 4000;
    private static final double HYDROGEN_CHLORIDE_PER_SECOND = 4;
    private static final double TETRACHLORIDE_PER_SECOND = 0.15;

    private double silicon;
    private int level_ = 0;
    private Mixture gas = Mixture.empty(Heat.AMBIENT_K);
    /** 冷凝下来、等着流走的。 */
    private Mixture product = Mixture.empty(Heat.AMBIENT_K);
    /** 倒回来的四氯化硅。 */
    private double recycled;

    public ChlorinationBedBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.CHLORINATION_BED_ENTITY.get(), pos, state);
    }

    public double silicon() { return silicon; }
    public Mixture product() { return product; }
    public double setpoint() { return Chlorosilanes.BED_LEVELS[level_]; }

    public void setLevel(int level) {
        level_ = Math.floorMod(level, Chlorosilanes.BED_LEVELS.length);
        setChanged();
    }

    @Override
    protected double watts() {
        return silicon > 0 ? WATTS : 0;
    }

    @Override
    protected boolean fitted() {
        return silicon > 0;
    }

    @Override
    protected boolean takes(ItemStack held) {
        return isContainer(held) || siliconIn(held) > 0;
    }

    private static double siliconIn(ItemStack stack) {
        Mixture solids = solidsOf(stack);
        double amount = solids.amountOf(SILICON);
        return amount >= 0.95 * solids.totalMoles() ? amount : 0;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        double added = siliconIn(one);
        if (added <= 0 || silicon + added > SILICON_CAPACITY + 1e-6) return false;
        if (!simulate) {
            silicon += added;
            setChanged();
        }
        return true;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (isContainer(held)) {
            Solution content = held(held);
            if (content.isEmpty()) {
                Solution taken = drain(com.trtr.fluid.FluidItems.capacity(held));
                if (!taken.isEmpty()) afterScooping(player, hand, held, taken);
            } else {
                afterPouring(player, hand, held, content, fill(content));
            }
            player.displayClientMessage(status(), true);
            return;
        }
        super.use(player, hand, held);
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
        heat(setpoint());
        double hot = temperature;
        double before = product.totalMoles();
        if (hot >= Chlorosilanes.BED_MIN_K && silicon > 1e-9 && Oils.volumeMb(product) < TANK_MB) {
            double chloride = Math.min(gas.amountOf(FluidSubstances.HYDROCHLORIC_ACID), HYDROGEN_CHLORIDE_PER_SECOND);
            double share = Chlorosilanes.selectivity(hot);
            // Of one mole of silicon, `share` takes three of hydrogen chloride and the rest four.
            double extent = Math.min(silicon, chloride / (3 * share + 4 * (1 - share)));
            run(SemiconductorReactions.TRICHLOROSILANE_SYNTHESIS, hot, extent * share);
            run(SemiconductorReactions.TETRACHLORIDE_SYNTHESIS, hot, extent * (1 - share));
            if (hot >= Chlorosilanes.HYDROGENATION_K) {
                run(SemiconductorReactions.TETRACHLORIDE_HYDROGENATION, hot, Math.min(recycled, TETRACHLORIDE_PER_SECOND) / 3);
            }
        }
        if (product.totalMoles() > before + 1e-9 && before <= 1e-9) SemiconductorModule.milestone(this, "chlorosilane");
        send(gas.scaled(0.2));
        gas = gas.scaled(0.8);
        FluidTransport.push(this);
    }

    /** 按程度推进一条反应：原料从床里、气里扣，产物进罐或进气。 */
    private void run(Reaction reaction, double kelvin, double extent) {
        if (extent <= 1e-9) return;
        Mixture charge = Mixture.empty(kelvin);
        for (var reactant : reaction.reactants().entrySet()) charge = charge.plus(reactant.getKey(), reactant.getValue() * extent);
        double hydrogen = charge.amountOf(TRTRSubstances.HYDROGEN);
        if (hydrogen > gas.amountOf(TRTRSubstances.HYDROGEN) + 1e-9) return;
        silicon = Math.max(0, silicon - charge.amountOf(SILICON));
        recycled = Math.max(0, recycled - charge.amountOf(SILICON_TETRACHLORIDE));
        gas = gas.plus(FluidSubstances.HYDROCHLORIC_ACID, -charge.amountOf(FluidSubstances.HYDROCHLORIC_ACID)).plus(TRTRSubstances.HYDROGEN, -hydrogen);
        Mixture made = reaction.solve(charge).output();
        gas = gas.plus(TRTRSubstances.HYDROGEN, made.amountOf(TRTRSubstances.HYDROGEN));
        product = product.plus(TRICHLOROSILANE, made.amountOf(TRICHLOROSILANE)).plus(SILICON_TETRACHLORIDE, made.amountOf(SILICON_TETRACHLORIDE));
    }

    // —— 液口：进的是回炉的氯硅烷，出的是冷凝液 ——

    @Override
    public double freeMb() {
        return Math.max(0, TANK_MB / 4 - Oils.volumeMb(Mixture.of(Heat.AMBIENT_K, SILICON_TETRACHLORIDE, recycled)));
    }

    /** 只收不带水的氯硅烷；三氯氢硅进来过一遍又冷凝，原样进罐。 */
    @Override
    public double fill(Solution incoming) {
        Mixture liquid = incoming.solutes();
        if (!RectifyingColumnBlockEntity.dryChlorides(incoming) || liquid.amountOf(SILICON_TETRACHLORIDE) <= 0) return 0;
        double volume = incoming.volumeMb();
        double taken = Math.min(volume, freeMb());
        Mixture part = liquid.scaled(volume <= 0 ? 0 : taken / volume);
        recycled += part.amountOf(SILICON_TETRACHLORIDE);
        product = product.plusAll(part.plus(SILICON_TETRACHLORIDE, -part.amountOf(SILICON_TETRACHLORIDE)));
        setChanged();
        return taken;
    }

    @Override
    public double outflowMb() {
        return Oils.volumeMb(product);
    }

    @Override
    public Solution peek(double milliBuckets) {
        return Oils.of(product).portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = peek(milliBuckets);
        double volume = Oils.volumeMb(product);
        product = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6 ? Mixture.empty(Heat.AMBIENT_K) : product.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    @Override
    protected boolean touch(Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return false;
        setLevel(level_ + 1);
        player.displayClientMessage(status(), true);
        return true;
    }

    @Override
    public Component status() {
        return top(Component.translatable("message.trtr.chlorination_bed", kelvin(temperature), kelvin(setpoint()), number(silicon),
                Math.round(Oils.volumeMb(product))), product.plus(SILICON_TETRACHLORIDE, recycled));
    }

    @Override
    public void dropContents() {
        if (silicon >= 0.01) drop(com.trtr.electric.ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, SILICON, silicon)));
        spillChlorides(product.totalMoles() + recycled);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("silicon", silicon);
        tag.putInt("level", level_);
        tag.putDouble("recycled", recycled);
        tag.put("gas", MixtureNbt.write(gas));
        tag.put("product", MixtureNbt.write(product));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        silicon = tag.getDouble("silicon");
        level_ = Math.floorMod(tag.getInt("level"), Chlorosilanes.BED_LEVELS.length);
        recycled = tag.getDouble("recycled");
        gas = MixtureNbt.read(tag.getCompound("gas"));
        product = MixtureNbt.read(tag.getCompound("product"));
    }
}
