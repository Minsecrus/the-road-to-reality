package com.trtr.synthesis;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.heat.Fires;
import com.trtr.process.Corrosion;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.Solutions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 铅甑（docs/014：萤石加硫酸在铅器里制氢氟酸）。倒进硫酸、投进萤石，下面生火；料温到 450 K 起
 * CaF2 + H2SO4 → CaSO4 + 2HF，每秒至多 1 mol 萤石，氟化氢从出口那一面出去（接铅衬洗涤塔用水吸收）。
 * 有酸时料温停在 500 K，铅不会化。铅怕 78% 以上的浓硫酸，酸太浓甑会蚀穿。
 */
public class LeadRetortBlockEntity extends SynthesisBlockEntity implements com.trtr.fluid.LiquidPort, com.trtr.fluid.ItemPort.Device, com.trtr.measure.Filled, com.trtr.fluid.Patching.Walled, com.trtr.heat.Away.Cools {
    public static final double CAPACITY_MB = 1000;
    public static final double CHARGE_MAX_K = 500;
    public static final double FLUORITE_MOL_PER_SECOND = 1;
    /** 漏斗往里添萤石，甑底的固体存到这么多 mol 为止。 */
    public static final double SOLIDS_PORT_MOL = 40;

    private Solution solution = Solution.EMPTY;
    private Mixture solids = Mixture.empty(Heat.AMBIENT_K);
    private int integrity = Corrosion.FULL_INTEGRITY;
    private int corrosionClock;
    private double made;

    public LeadRetortBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.RETORT_ENTITY.get(), pos, state);
    }

    public Solution solution() {
        return solution;
    }

    public Mixture solids() {
        return solids;
    }

    @Override
    public MaterialCompatibility.Material wall() {
        return MaterialCompatibility.Material.LEAD;
    }

    @Override
    public boolean drained() {
        return solution.isEmpty();
    }

    @Override
    public void mend(int points) {
        integrity = Math.min(Corrosion.FULL_INTEGRITY, integrity + points);
        setChanged();
    }

    @Override
    public int integrity() {
        return integrity;
    }

    /** 累计放出的氟化氢 mol。 */
    public double made() {
        return made;
    }

    public double fill(Solution incoming) {
        double free = integrity <= 0 ? 0 : Math.max(0, CAPACITY_MB - solution.volumeMb());
        if (incoming.isEmpty() || free <= 1e-6) {
            return 0;
        }
        double volume = incoming.volumeMb();
        double temperature = solution.isEmpty() ? incoming.temperatureK() : solution.temperatureK();
        solution = solution.plus(volume <= free ? incoming : incoming.portion(free)).atTemperature(temperature);
        setChanged();
        return Math.min(volume, free);
    }

    /** 液口（docs/027 LiquidPort）：只进酸，不往管道里出液（残酸用容器舀）。 */
    @Override
    public double freeMb() {
        return integrity <= 0 ? 0 : Math.max(0, CAPACITY_MB - solution.volumeMb());
    }

    /** 漏斗口：含萤石的固体料。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        Mixture added = solidsOf(one);
        if (!added.contains(SynthesisSubstances.FLUORITE) || solids.totalMoles() + added.totalMoles() > SOLIDS_PORT_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            addSolids(added);
        }
        return true;
    }

    public Solution drain(double milliBuckets) {
        Solution taken = solution.portion(milliBuckets);
        double volume = solution.volumeMb();
        solution = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6 ? Solution.EMPTY : solution.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    public void addSolids(Mixture added) {
        solids = solids.plusAll(added);
        setChanged();
    }

    @Override
    public void stepSecond() {
        if (integrity <= 0 && !solution.isEmpty()) {
            drain(100);
        }
        if (!solution.isEmpty()) {
            double temperature = Math.max(Math.min(solution.temperatureK(), Atmosphere.liquorK(level, worldPosition)),
                    Fires.warm(level, worldPosition, solution.temperatureK(), solids, Fires.BODY_J_PER_K + Solutions.heatCapacity(solution), CHARGE_MAX_K));
            solution = solution.atTemperature(temperature);
            double batch = Math.min(FLUORITE_MOL_PER_SECOND, Math.min(solids.amountOf(SynthesisSubstances.FLUORITE),
                    solution.solutes().amountOf(FluidSubstances.SULFURIC_ACID)));
            if (batch > 1e-9) {
                var result = SynthesisReactions.HYDROFLUORIC_FROM_FLUORITE.solve(Mixture.of(temperature, SynthesisSubstances.FLUORITE, batch)
                        .plus(FluidSubstances.SULFURIC_ACID, batch));
                if (result.occurred()) {
                    Mixture out = result.output();
                    double fluoride = out.amountOf(SynthesisSubstances.HYDROFLUORIC_ACID);
                    solids = solids.plus(SynthesisSubstances.FLUORITE, -batch).plus(FluidSubstances.ANHYDRITE, out.amountOf(FluidSubstances.ANHYDRITE));
                    solution = solution.plusSolute(FluidSubstances.SULFURIC_ACID, -batch);
                    made += fluoride;
                    send(Mixture.of(Heat.AMBIENT_K, SynthesisSubstances.HYDROFLUORIC_ACID, fluoride));
                }
            }
        }
        if (++corrosionClock >= 60) {
            corrosionClock = 0;
            corrodeMinute();
        }
    }

    public void corrodeMinute() {
        if (solution.isEmpty()) {
            return;
        }
        // rated at room temperature: the table's column, not the hot-acid footnote, decides for lead
        Corrosion.Result result = Corrosion.minute(MaterialCompatibility.Material.LEAD, solution.atTemperature(Heat.AMBIENT_K));
        if (result.integrityLoss() > 0) {
            solution = result.solution().atTemperature(solution.temperatureK());
            integrity = Math.max(0, integrity - result.integrityLoss());
            if (integrity <= 0) {
                sound(SoundEvents.ITEM_BREAK, 0.7F);
            }
        }
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return isContainer(held) || !solidsOf(held).isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (isContainer(held)) {
            Solution content = held(held);
            if (!content.isEmpty()) {
                afterPouring(player, hand, held, content, fill(content));
                sound(SoundEvents.BUCKET_EMPTY, 1.0F);
            } else if (FluidItems.capacity(held) > 0) {
                Solution taken = drain(FluidItems.capacity(held));
                if (!taken.isEmpty()) {
                    afterScooping(player, hand, held, taken);
                }
            }
        } else {
            addSolids(solidsOf(held));
            held.consume(1, player);
            sound(SoundEvents.GRAVEL_PLACE, 1.0F);
        }
        player.displayClientMessage(status(), true);
    }

    /** 空手掏出残渣（石膏和没反应的料）。 */
    @Override
    public void useEmpty(Player player) {
        if (!solids.isEmpty()) {
            give(player, FluidItems.crystals(solids));
            solids = Mixture.empty(Heat.AMBIENT_K);
        }
        super.useEmpty(player);
    }

    @Override
    public void dropContents() {
        if (!solids.isEmpty()) {
            drop(FluidItems.crystals(solids));
        }
    }

    @Override
    public Component status() {
        MutableComponent text = Component.translatable("message.trtr.lead_retort", Math.round(solution.volumeMb()),
                com.trtr.knowledge.Senses.heat(this, solution.temperatureK()), integrity);
        top(text, solution.solutes());
        return top(text, solids);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("solution", writeSolution(solution));
        tag.put("solids", MixtureNbt.write(solids));
        tag.putInt("integrity", integrity);
        tag.putInt("corrosion_clock", corrosionClock);
        tag.putDouble("made", made);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        solution = tag.contains("solution") ? readSolution(tag.getCompound("solution")) : Solution.EMPTY;
        solids = MixtureNbt.read(tag.getCompound("solids"));
        integrity = tag.contains("integrity") ? tag.getInt("integrity") : Corrosion.FULL_INTEGRITY;
        corrosionClock = tag.getInt("corrosion_clock");
        made = tag.getDouble("made");
    }

    // ---- 测点：液面、液温、比重、酸碱

    @Override
    public Solution measuredLiquor() {
        return solution;
    }

    @Override
    public double measuredCapacityMb() {
        return CAPACITY_MB;
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return solution.temperatureK();
    }

    @Override
    public void holdK(double kelvin) {
        solution = solution.atTemperature(kelvin);
    }

    @Override
    public double restK() {
        return solution.waterMb() > 0 ? com.trtr.fluid.Atmosphere.liquorK(level, worldPosition) : com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
    }
}
