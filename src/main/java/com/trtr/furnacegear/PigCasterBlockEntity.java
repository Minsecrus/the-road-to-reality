package com.trtr.furnacegear;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.ironworks.HotMetalReceiver;
import com.trtr.ironworks.IronworksModule;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.CastIron;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 铸铁机（Uehling，1890 年代）：一串铁锭模挂在链上，在铁水槽下接满，淋水冷透，转到头翻出锭来。
 * 放在砂沟尽头，省掉在砂床上敲断、搬走生铁的人。要转轴，也要水：挨着水，或者挨着装水的容器。
 */
public class PigCasterBlockEntity extends MechanicalBlockEntity implements HotMetalReceiver {
    public static final double WATTS = 1500;
    /** 铁水槽，mol 铁。 */
    public static final double TROUGH_MOL = 10 * BlastFurnaceRules.INGOT_FE_MOL;
    public static final int INGOTS_PER_SECOND = 2;
    /** 冷透一锭淋掉的水，mB。 */
    public static final double WATER_MB = 50;

    private Mixture metal = Mixture.empty(Heat.AMBIENT_K);
    /** 铁水在槽里停了几秒没有浇走。 */
    private int idle;
    private boolean frozen;

    public PigCasterBlockEntity(BlockPos pos, BlockState state) {
        super(FurnaceGearModule.PIG_CASTER_ENTITY.get(), pos, state);
    }

    private double ironMol() {
        return IronProperties.ironMol(metal);
    }

    private int ingots() {
        return (int) Math.floor(ironMol() / BlastFurnaceRules.INGOT_FE_MOL + 1e-9);
    }

    /** 有没有水淋；take 时从容器里真的取走。 */
    private boolean water(double milliBuckets, boolean take) {
        BlockPos open = com.trtr.water.Waters.beside(level, worldPosition);
        if (open != null) {
            return !take || !(level instanceof net.minecraft.server.level.ServerLevel server)
                    || com.trtr.water.Waters.draw(server, open, milliBuckets, worldPosition).waterMb() > milliBuckets / 2;
        }
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (!level.isLoaded(next)) continue;
            if (level.getBlockEntity(next) instanceof VesselBlockEntity vessel && vessel.solution().waterMb() >= milliBuckets) {
                if (take) vessel.drain(milliBuckets);
                return true;
            }
        }
        return false;
    }

    @Override
    public double accept(Mixture hotMetal) {
        double taken = Math.min(TROUGH_MOL - ironMol(), IronProperties.ironMol(hotMetal));
        if (level == null || frozen || taken <= 1e-6 || ratio() <= 0 || !water(WATER_MB, false)) return 0;
        metal = metal.plusAll(CastIron.portion(hotMetal, taken)).atTemperature(Heat.AMBIENT_K);
        setChanged();
        return taken;
    }

    @Override
    public double demandWatts() {
        return ingots() > 0 && !frozen ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && ingots() > 0 && !frozen;
    }

    @Override
    protected void work(double ratio) {
        if (frozen || ingots() <= 0) return;
        BlockPos front = worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
        int cast = 0;
        while (ratio > 0 && cast < Math.ceil(INGOTS_PER_SECOND * ratio) && ingots() > 0 && water(WATER_MB, true)) {
            Outlet.give(level, front, front, takePig());
            cast++;
        }
        if (cast > 0) {
            idle = 0;
            level.playSound(null, worldPosition, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.3F);
        } else if (++idle >= com.trtr.process.CastForm.PIG.solidifySeconds()) {
            frozen = true; // no shaft or no water: the metal sets in the trough
        }
        setChanged();
    }

    private ItemStack takePig() {
        Mixture each = CastIron.portion(metal, BlastFurnaceRules.INGOT_FE_MOL);
        metal = metal.minus(each);
        return IronworksModule.pigIngot(each);
    }

    /** 槽里的铁冻住了：空手敲出来。 */
    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
        if (!frozen) return;
        dropContents();
        frozen = false;
        idle = 0;
        setChanged();
    }

    @Override
    public Component status() {
        if (networkRefused()) return super.status();
        return Component.translatable("message.trtr.pig_caster." + (frozen ? "frozen" : ratio() <= 0 ? "no_power"
                : !water(WATER_MB, false) ? "no_water" : ingots() > 0 ? "casting" : "waiting"));
    }

    @Override
    public void dropContents() {
        IronworksModule.pigs(metal).forEach(this::drop);
        metal = Mixture.empty(Heat.AMBIENT_K);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("metal", MixtureNbt.write(metal));
        tag.putInt("idle", idle);
        tag.putBoolean("frozen", frozen);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        metal = MixtureNbt.read(tag.getCompound("metal"));
        idle = tag.getInt("idle");
        frozen = tag.getBoolean("frozen");
    }
}
