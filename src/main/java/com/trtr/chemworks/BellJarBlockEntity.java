package com.trtr.chemworks;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.AcidRules;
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
 * 玻璃钟罩（docs/014 M4b 硫酸表：钟罩法）。架在一座盛水的容器正上方：装进硫磺和硝石，
 * 点着烧 10 秒，水封里得 2 mol 稀酸；下面没有足够的水封就只剩一股 SO2。实验规模。
 */
public class BellJarBlockEntity extends BlockEntity implements FurnaceStation, DeviceBlock.Steppable,
        com.trtr.fluid.ItemPort.Device {
    private double sulfurMol;
    private double nitreMol;
    private int burnLeft;

    public BellJarBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.BELL_JAR_ENTITY.get(), pos, state);
    }

    public double sulfurMol() {
        return sulfurMol;
    }

    private VesselBlockEntity seal() {
        return level != null && level.getBlockEntity(worldPosition.below()) instanceof VesselBlockEntity vessel
                ? vessel : null;
    }

    private boolean sealed() {
        VesselBlockEntity vessel = seal();
        return vessel != null && vessel.solution().waterMb() >= AcidRules.BELL_MIN_WATER_MB;
    }

    private boolean chargedEnough() {
        return sulfurMol >= AcidRules.BELL_SULFUR_MOL && nitreMol >= AcidRules.BELL_NITRE_MOL;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(LeadSilverModule.SULFUR.get()) || stack.is(ChemWorksModule.SALTPETER.get())
                || FirewoodStackBlock.isTorch(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (FirewoodStackBlock.isTorch(stack)) {
            if (burnLeft > 0 || !chargedEnough() || !sealed()) {
                return false;
            }
            burnLeft = AcidRules.BELL_SECONDS;
            setChanged();
            return true;
        }
        if (burnLeft > 0) {
            return false;
        }
        if (stack.is(LeadSilverModule.SULFUR.get())) {
            if (sulfurMol >= AcidRules.BELL_SULFUR_MOL) {
                return false;
            }
            sulfurMol += LeadSilverModule.SULFUR_MOL;
        } else {
            if (nitreMol >= AcidRules.BELL_NITRE_MOL) {
                return false;
            }
            nitreMol += com.trtr.process.NitreRules.SALTPETER_MOL;
        }
        stack.consume(1, player);
        setChanged();
        return true;
    }

    @Override
    public void stepSecond() {
        if (burnLeft <= 0) {
            return;
        }
        if (--burnLeft == 0) {
            finish();
        }
        setChanged();
    }

    /** 漏斗口（docs/014 的产线预期连续运转）：投硫磺和硝石；料齐、有水封时自动点着。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (burnLeft > 0) return false;
        boolean sulfur = one.is(LeadSilverModule.SULFUR.get());
        boolean nitre = one.is(ChemWorksModule.SALTPETER.get());
        if (sulfur ? sulfurMol >= AcidRules.BELL_SULFUR_MOL : !nitre || nitreMol >= AcidRules.BELL_NITRE_MOL) {
            return false;
        }
        if (!simulate) {
            if (sulfur) sulfurMol += LeadSilverModule.SULFUR_MOL;
            else nitreMol += com.trtr.process.NitreRules.SALTPETER_MOL;
            if (chargedEnough() && sealed()) burnLeft = AcidRules.BELL_SECONDS;
            setChanged();
        }
        return true;
    }

    private void finish() {
        double sulfur = sulfurMol;
        sulfurMol = 0;
        nitreMol = 0;
        VesselBlockEntity vessel = sealed() ? seal() : null;
        if (vessel != null) {
            vessel.fill(Solution.of(0, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID,
                    AcidRules.BELL_ACID_MOL), Heat.AMBIENT_K));
            sulfur -= AcidRules.BELL_ACID_MOL;
        }
        if (sulfur > 1e-9 && level instanceof ServerLevel server) {
            Atmosphere.release(server, worldPosition, TRTRSubstances.SULFUR_DIOXIDE, sulfur);
        }
    }

    @Override
    public void useEmpty(Player player) {
        // 没有可取的成品：酸在下面的水封里。
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.bell_jar.status",
                String.format(java.util.Locale.ROOT, "%.0f", sulfurMol),
                String.format(java.util.Locale.ROOT, "%.0f", nitreMol),
                Component.translatable(sealed() ? "message.trtr.bell_jar.sealed" : "message.trtr.bell_jar.dry"));
    }

    @Override
    public void dropContents() {
        if (level == null) {
            return;
        }
        int sulfur = (int) Math.floor(sulfurMol / LeadSilverModule.SULFUR_MOL + 1e-9);
        if (sulfur > 0) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    new ItemStack(LeadSilverModule.SULFUR.get(), sulfur));
        }
        int nitre = (int) Math.floor(nitreMol / com.trtr.process.NitreRules.SALTPETER_MOL + 1e-9);
        if (nitre > 0) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    new ItemStack(ChemWorksModule.SALTPETER.get(), nitre));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("sulfur", sulfurMol);
        tag.putDouble("nitre", nitreMol);
        tag.putInt("burn_left", burnLeft);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        sulfurMol = tag.getDouble("sulfur");
        nitreMol = tag.getDouble("nitre");
        burnLeft = tag.getInt("burn_left");
    }
}
