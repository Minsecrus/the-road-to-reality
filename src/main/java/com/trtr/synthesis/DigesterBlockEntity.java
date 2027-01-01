package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.heat.Fires;
import com.trtr.process.Bayer;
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
 * 溶出器（docs/014 拜耳法）：钢制压力容器。倒进浓碱液、投进铝土矿，下面生火；密闭所以能热过沸点，
 * 到 420 K 氢氧化铝溶成铝酸钠，铁和硅留成赤泥悬在液里。放料时闪蒸到 365 K。有红石信号时把料浆放进出口那一面的容器
 * （每秒 100 mB），也可以用手持容器舀。之后的过滤、降温加晶种析出都在普通容器里。
 */
public class DigesterBlockEntity extends SynthesisBlockEntity implements com.trtr.fluid.LiquidPort, com.trtr.fluid.ItemPort.Device, com.trtr.measure.Filled, com.trtr.heat.Away.Cools {
    public static final double CAPACITY_MB = 4000;
    public static final double DISCHARGE_MB = 100;
    /** 放料时闪蒸：出来的料浆略低于沸点，木槽木架受得住。 */
    public static final double DISCHARGE_MAX_K = 365;
    /** 漏斗往里添矿粉，没溶的固体存到这么多 mol 为止。 */
    public static final double SOLIDS_PORT_MOL = 60;

    private Solution solution = Solution.EMPTY;
    private Mixture solids = Mixture.empty(Heat.AMBIENT_K);

    public DigesterBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.DIGESTER_ENTITY.get(), pos, state);
    }

    public Solution solution() {
        return solution;
    }

    public Mixture solids() {
        return solids;
    }

    public double fill(Solution incoming) {
        double free = Math.max(0, CAPACITY_MB - solution.volumeMb());
        if (incoming.isEmpty() || free <= 1e-6) {
            return 0;
        }
        double volume = incoming.volumeMb();
        double temperature = solution.isEmpty() ? incoming.temperatureK() : solution.temperatureK();
        solution = solution.plus(volume <= free ? incoming : incoming.portion(free)).atTemperature(temperature);
        setChanged();
        return Math.min(volume, free);
    }

    // —— 液口（docs/027 LiquidPort）：碱液随来随收；和原来一样，通了红石信号才放料 ——

    @Override
    public double freeMb() {
        return Math.max(0, CAPACITY_MB - solution.volumeMb());
    }

    @Override
    public double outflowMb() {
        return level != null && level.hasNeighborSignal(worldPosition) ? solution.volumeMb() : 0;
    }

    /** 漏斗口：带成分的固体料（铝土矿粉）。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        Mixture added = solidsOf(one);
        if (added.isEmpty() || solids.totalMoles() + added.totalMoles() > SOLIDS_PORT_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            addSolids(added);
        }
        return true;
    }

    /** 放出至多 mB 的料浆；出容器时闪蒸降到 365 K 以下。 */
    public Solution drain(double milliBuckets) {
        return take(peek(milliBuckets));
    }

    /** 将要放出的那一份（已按闪蒸后的温度计）。 */
    public Solution peek(double milliBuckets) {
        Solution part = solution.portion(milliBuckets);
        return part.atTemperature(Math.min(part.temperatureK(), DISCHARGE_MAX_K));
    }

    private Solution take(Solution taken) {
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
        if (level == null) {
            return;
        }
        if (!solution.isEmpty()) {
            solution = solution.atTemperature(Math.max(Math.min(solution.temperatureK(), Atmosphere.liquorK(level, worldPosition)),
                    Fires.warm(level, worldPosition, solution.temperatureK(), solids, Fires.BODY_J_PER_K + Solutions.heatCapacity(solution), Bayer.DIGESTER_MAX_K)));
            Bayer.Digestion digestion = Bayer.digest(solution, solids);
            solution = digestion.liquor();
            solids = digestion.solids();
            if (solution.temperatureK() < Solutions.BOILING_K && !solids.isEmpty()) {
                Solutions.Separation dissolved = Solutions.dissolve(solution, solids);
                solution = dissolved.solution();
                solids = dissolved.solids();
            }
        }
        if (level.hasNeighborSignal(worldPosition) && !solution.isEmpty()
                && level.getBlockEntity(worldPosition.relative(facing())) instanceof VesselBlockEntity vessel) {
            drain(vessel.fill(peek(DISCHARGE_MB)));
        } else {
            com.trtr.fluid.FluidTransport.push(this);
        }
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

    /** 潜行空手掏出没溶的固体。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !solids.isEmpty()) {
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
        MutableComponent text = Component.translatable("message.trtr.digester", Math.round(solution.volumeMb()),
                Math.round(CAPACITY_MB), com.trtr.knowledge.Senses.heat(this, solution.temperatureK()));
        top(text, solution.solutes());
        if (!solution.suspended().isEmpty()) {
            text.append(" · ").append(Component.translatable("message.trtr.red_mud", number(solution.suspended().totalMoles())));
        }
        if (!solids.isEmpty()) {
            text.append(" · ").append(Component.translatable("message.trtr.vessel_sediment", number(solids.totalMoles())));
        }
        return text;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("solution", writeSolution(solution));
        tag.put("solids", MixtureNbt.write(solids));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        solution = tag.contains("solution") ? readSolution(tag.getCompound("solution")) : Solution.EMPTY;
        solids = MixtureNbt.read(tag.getCompound("solids"));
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
