package com.trtr.fluid;

import com.trtr.chem.GasMixture;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 储气柜里的气体。 */
public class GasHolderBlockEntity extends BlockEntity implements com.trtr.measure.Measured {
    /** 常压。 */
    public static final double MAX_PRESSURE_ATM = 1.0;
    public static final double DISCHARGE_MOL = 2;

    private Mixture gas = Mixture.empty(Heat.AMBIENT_K);

    public GasHolderBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.GAS_HOLDER_ENTITY.get(), pos, state);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, GasHolderBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), VesselBlockEntity.STEP_TICKS) == 0) {
            long sample = com.trtr.integration.StepProbe.enter();
            entity.stepSecond();
            com.trtr.integration.StepProbe.exit(entity, sample);
        }
    }

    public Mixture gas() {
        return gas;
    }

    public GasMixture contents() {
        return new GasMixture(gas, 1, Heat.AMBIENT_K);
    }

    public boolean isDischarging() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    /** 收气：装到常压为止，返回装不下的部分。 */
    public Mixture accept(Mixture incoming) {
        double total = incoming.totalMoles();
        double room = contents().room(MAX_PRESSURE_ATM);
        if (total <= 0 || room <= 1e-9) {
            return incoming;
        }
        double fraction = Math.min(1, room / total);
        gas = gas.plusAll(incoming.scaled(fraction));
        setChanged();
        return incoming.scaled(1 - fraction);
    }

    public void stepSecond() {
        if (!(level instanceof ServerLevel server) || gas.isEmpty()) {
            return;
        }
        WetChlorine.attack(server, java.util.List.of(worldPosition), gas);
        if (isRemoved() || !isDischarging()) {
            return;
        }
        GasMixture contents = contents();
        Mixture out = contents.take(DISCHARGE_MOL);
        gas = contents.minus(out).gases();
        setChanged();
        // 管路末端接着收气设备时是封闭管线：对方收不下的留在柜里，不放空。
        Mixture back = Atmosphere.offer(server, worldPosition, out);
        if (!back.isEmpty()) {
            gas = gas.plusAll(back);
        }
    }

    public Component status() {
        MutableComponent text = Component.translatable("message.trtr.gas_holder",
                Math.round(10 * Math.min(1, contents().pressureAtm() / MAX_PRESSURE_ATM)));
        gas.asMap().entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(3)
                .forEach(entry -> text.append(" · ").append(VesselBlockEntity.name(entry.getKey())));
        return text;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("gas", MixtureNbt.write(gas));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gas = MixtureNbt.read(tag.getCompound("gas"));
    }

    // ---- 测点

    @Override
    public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
        return java.util.Set.of(com.trtr.measure.Quantity.LEVEL, com.trtr.measure.Quantity.PRESSURE);
    }

    @Override
    public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
        return switch (quantity) {
            case LEVEL -> 100 * Math.min(1, contents().pressureAtm() / MAX_PRESSURE_ATM);
            case PRESSURE -> // 柜子从抽空的算起：装满是一个大气压。
                    com.trtr.measure.Quantity.ATM_KPA * contents().pressureAtm();
            default -> Double.NaN;
        };
    }
}
