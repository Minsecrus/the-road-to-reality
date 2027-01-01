package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.AirBag;
import com.trtr.process.SynGas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水煤气发生炉（docs/014 合成氨）。装焦炭或木炭，打火点着；风箱对着它鼓风时升温并出发生炉煤气（氮源），
 * 停风后自动通蒸汽出水煤气，床温掉到 1100 K 就停，得再鼓风。水煤气从出口那一面送出；
 * 鼓风气从炉顶走：上面接气管、储气柜就收下来当氮源，什么都不接就放空。
 */
public class GasProducerBlockEntity extends SynthesisBlockEntity
        implements com.trtr.forge.BlastTarget, com.trtr.fluid.LiquidPort, com.trtr.fluid.ItemPort.Device, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double MAX_CARBON_MOL = 640;
    public static final double MAX_WATER_MB = 4000;

    private double carbon;
    private double sulfur;
    private double waterMb;
    private double temperature = Heat.AMBIENT_K;
    private final AirBag blast = new AirBag();

    public GasProducerBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.PRODUCER_ENTITY.get(), pos, state);
    }

    public double carbonMol() {
        return carbon;
    }

    public double waterMb() {
        return waterMb;
    }

    public double temperatureK() {
        return temperature;
    }

    /** 手拉风箱（forge.BlastTarget）用：床是不是烧着。 */
    @Override
    public boolean isLit() {
        return temperature >= SynGas.IGNITION_K;
    }

    public boolean blowing() {
        return blast.mol() > 0;
    }

    /** 装燃料：只算其中的碳和硫，其余成灰。返回装没装进去。 */
    public boolean charge(Mixture fuel) {
        double added = fuel.amountOf(TRTRSubstances.CARBON);
        if (added <= 0 || carbon + added > MAX_CARBON_MOL + 1e-9) {
            return false;
        }
        carbon += added;
        sulfur += fuel.amountOf(SynthesisSubstances.SULFUR);
        setChanged();
        return true;
    }

    public double addWater(double milliBuckets) {
        double accepted = Math.max(0, Math.min(milliBuckets, MAX_WATER_MB - waterMb));
        waterMb += accepted;
        setChanged();
        return accepted;
    }

    // —— 液口（docs/027 LiquidPort）：只进清水 ——

    @Override
    public double freeMb() {
        return Math.max(0, MAX_WATER_MB - waterMb);
    }

    @Override
    public double fill(Solution incoming) {
        if (!incoming.solutes().isEmpty() || !incoming.suspended().isEmpty()) {
            return 0;
        }
        return addWater(incoming.waterMb());
    }

    /** 漏斗口：焦炭、木炭（含碳的固体料）；装满为止。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        Mixture fuel = solidsOf(one);
        double added = fuel.amountOf(TRTRSubstances.CARBON);
        if (added <= 0 || carbon + added > MAX_CARBON_MOL + 1e-9) {
            return false;
        }
        return simulate || charge(fuel);
    }

    /** 点火。 */
    public boolean ignite() {
        if (carbon <= 0 || temperature >= SynGas.IGNITION_K) {
            return false;
        }
        temperature = SynGas.IGNITION_K + 50;
        setChanged();
        return true;
    }

    @Override
    public boolean blow(double mol, double kelvin) {
        blast.blow(mol, kelvin);
        setChanged();
        return true;
    }

    @Override
    protected boolean showsRunning() {
        return carbon > 0 && temperature >= SynGas.IGNITION_K;
    }

    @Override
    public void stepSecond() {
        double water = waterMb / Solution.WATER_MOLAR_MASS;
        SynGas.Producer step;
        boolean blown = false;
        double around = com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
        if (blast.mol() > 0) {
            step = SynGas.blow(carbon, sulfur, water, temperature, blast.release(), around);
            blown = true;
        } else {
            step = SynGas.steam(carbon, sulfur, water, temperature, around);
        }
        carbon = step.carbonMol();
        sulfur = step.sulfurMol();
        waterMb = step.waterMol() * Solution.WATER_MOLAR_MASS;
        temperature = step.temperatureK();
        if (blown && level != null) {
            boolean piped = level.getBlockEntity(worldPosition.above()) != null
                    || level.getBlockState(worldPosition.above()).is(com.trtr.fluid.Atmosphere.CHIMNEY)
                    || level.getBlockState(worldPosition.above()).is(com.trtr.fluid.FluidModule.GAS_PIPE.get())
                    || level.getBlockState(worldPosition.above()).is(com.trtr.fluid.FluidModule.FLUE.get());
            GasRouting.send(level, worldPosition, net.minecraft.core.Direction.UP, step.gas(), this,
                    piped ? worldPosition : worldPosition.above());
        } else {
            send(step.gas());
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(Items.FLINT_AND_STEEL) || isContainer(held) || solidsOf(held).contains(TRTRSubstances.CARBON);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(Items.FLINT_AND_STEEL)) {
            if (ignite()) {
                held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                sound(SoundEvents.FLINTANDSTEEL_USE, 1.0F);
            }
        } else if (isContainer(held)) {
            Solution content = held(held);
            if (content.solutes().isEmpty() && content.suspended().isEmpty() && content.waterMb() > 0) {
                afterPouring(player, hand, held, content, addWater(content.waterMb()));
                sound(SoundEvents.BUCKET_EMPTY, 1.0F);
            }
        } else if (charge(solidsOf(held))) {
            held.consume(1, player);
            sound(SoundEvents.GRAVEL_PLACE, 0.8F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        String mode = blowing() ? "blow" : temperature >= com.trtr.chem.SynthesisReactions.WATER_GAS_K && waterMb > 0 && carbon > 0
                ? "steam" : temperature >= SynGas.IGNITION_K ? "idle" : "cold";
        return Component.translatable("message.trtr.gas_producer", com.trtr.knowledge.Senses.heat(this, temperature), number(carbon), Math.round(waterMb),
                Component.translatable("message.trtr.gas_producer." + mode));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("carbon", carbon);
        tag.putDouble("sulfur", sulfur);
        tag.putDouble("water", waterMb);
        tag.putDouble("temperature", temperature);
        tag.putDouble("wind", blast.mol());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        carbon = tag.getDouble("carbon");
        sulfur = tag.getDouble("sulfur");
        waterMb = tag.getDouble("water");
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        blast.set(tag.contains("wind") ? tag.getDouble("wind") : tag.getInt("blast") * com.trtr.process.FurnaceModel.STROKE_MOL / com.trtr.process.FurnaceModel.BLAST_PER_PUMP);
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return temperature;
    }

    @Override
    public void holdK(double kelvin) {
        temperature = kelvin;
    }

    @Override
    public double keptEachSecond() {
        return 1 - SynGas.BED_LOSS / SynGas.BED_KJ_PER_K;
    }
}
