package com.trtr.chemworks;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.heat.Fires;
import com.trtr.lime.FurnaceStation;
import com.trtr.lime.LimeModule;
import com.trtr.process.SodaRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 漂白粉室（docs/014 M4b 烧碱、氯与漂白）：摊开的熟石灰吸收气路送来的氯气，低于 320 K 成漂白粉。
 * 石灰用光或室温太高时氯气收不住，往低处漏——氯是第一种会主动杀人的产品。
 */
public class BleachChamberBlockEntity extends BlockEntity
        implements FurnaceStation, DeviceBlock.Steppable, com.trtr.fluid.GasReceiver, com.trtr.fluid.ItemPort.Device, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double CHLORINE_CAP_MOL = 40;
    /** 每秒转化的"反应次数"上限。 */
    public static final double RATE_PER_SECOND = 1;
    /** 收不住的氯每秒漏出的比例。 */
    public static final double LEAK_FRACTION = 0.25;
    /** 漏斗往里添熟石灰，摊到这么多 mol 为止。 */
    public static final double LIME_HOPPER_MOL = 40;

    private double temperature = Heat.AMBIENT_K;
    private double lime;
    private double chlorine;
    private double powder;

    public BleachChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.BLEACH_CHAMBER_ENTITY.get(), pos, state);
    }

    public double lime() {
        return lime;
    }

    public double chlorine() {
        return chlorine;
    }

    public double powder() {
        return powder;
    }

    public double temperature() {
        return temperature;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double taken = Math.min(gas.amountOf(FluidSubstances.CHLORINE), Math.max(0, CHLORINE_CAP_MOL - chlorine));
        if (taken <= 0) {
            return gas;
        }
        chlorine += taken;
        setChanged();
        return gas.plus(FluidSubstances.CHLORINE, -taken);
    }

    /** 漏斗口：只收熟石灰。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        double added = one.is(LimeModule.SLAKED_LIME.get()) ? Compositions.of(one).amountOf(TRTRSubstances.CALCIUM_HYDROXIDE) : 0;
        if (added <= 0 || lime + added > LIME_HOPPER_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            lime += added;
            setChanged();
        }
        return true;
    }

    /** 漏斗口：攒够整件的漂白粉。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        int items = Math.min(max, (int) Math.floor(powder / SodaRules.BLEACH_MOL + 1e-9));
        if (items <= 0) {
            return ItemStack.EMPTY;
        }
        if (!simulate) {
            powder -= items * SodaRules.BLEACH_MOL;
            setChanged();
        }
        return new ItemStack(ChemWorksModule.BLEACHING_POWDER.get(), items);
    }

    @Override
    public void stepSecond() {
        if (level == null) {
            return;
        }
        temperature = Fires.warm(level, worldPosition, temperature, Mixture.empty(Heat.AMBIENT_K));
        double extent = Math.min(SodaRules.bleach(lime, chlorine, temperature), RATE_PER_SECOND);
        if (extent > 1e-9) {
            lime -= 2 * extent;
            chlorine -= 2 * extent;
            powder += extent;
            com.trtr.integration.ProgressLinks.bleachMade(level, worldPosition);
        } else if (chlorine > 1e-6 && level instanceof ServerLevel server) {
            double leak = chlorine * LEAK_FRACTION;
            chlorine -= leak;
            Atmosphere.release(server, worldPosition, FluidSubstances.CHLORINE, leak);
        }
        setChanged();
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(LimeModule.SLAKED_LIME.get());
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        double added = Compositions.of(stack).amountOf(TRTRSubstances.CALCIUM_HYDROXIDE);
        if (added <= 0) {
            return false;
        }
        lime += added;
        stack.consume(1, player);
        setChanged();
        return true;
    }

    /** 空手取出攒好的漂白粉。 */
    @Override
    public void useEmpty(Player player) {
        int items = (int) Math.floor(powder / SodaRules.BLEACH_MOL + 1e-9);
        if (items <= 0) {
            return;
        }
        powder -= items * SodaRules.BLEACH_MOL;
        KnappingMenu.give(player, new ItemStack(ChemWorksModule.BLEACHING_POWDER.get(), items));
        setChanged();
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.bleach_chamber.status", com.trtr.knowledge.Senses.heat(this, temperature),
                String.format(java.util.Locale.ROOT, "%.1f", lime),
                String.format(java.util.Locale.ROOT, "%.1f", chlorine),
                String.format(java.util.Locale.ROOT, "%.1f", powder));
    }

    @Override
    public void dropContents() {
        if (level == null) {
            return;
        }
        int items = (int) Math.floor(powder / SodaRules.BLEACH_MOL + 1e-9);
        if (items > 0) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    new ItemStack(ChemWorksModule.BLEACHING_POWDER.get(), items));
        }
        int limeItems = (int) Math.floor(lime / 18 + 1e-9);
        if (limeItems > 0) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    new ItemStack(LimeModule.SLAKED_LIME.get(), limeItems));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("temperature", temperature);
        tag.putDouble("lime", lime);
        tag.putDouble("chlorine", chlorine);
        tag.putDouble("powder", powder);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        lime = tag.getDouble("lime");
        chlorine = tag.getDouble("chlorine");
        powder = tag.getDouble("powder");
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
}
