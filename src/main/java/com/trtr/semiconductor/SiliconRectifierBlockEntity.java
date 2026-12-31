package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.RunningState;
import com.trtr.electric.TransformerCoilBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 硅整流器：接法和汞弧整流器一样（和变压器线圈面对面，自带二次绕组），里面是四只功率二极管搭的桥。
 * 桥上只掉不到两伏，汞弧掉二十伏；没有玻璃泡，也不用预热。
 * 每只二极管要顶得住反向的峰值，√2 倍的交流电压：顶不住就当场击穿，四只一起报废。
 */
public class SiliconRectifierBlockEntity extends TransformerCoilBlockEntity {
    private static final double MEAN = 2 * Math.sqrt(2) / Math.PI;
    /** 电流同时穿过两只二极管，满载时每只掉约 0.9 V。 */
    public static final double BRIDGE_DROP = 1.8;
    public static final int DIODES = 4;

    private final List<ItemStack> diodes = new ArrayList<>();
    private double alternating;

    public SiliconRectifierBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.SILICON_RECTIFIER_ENTITY.get(), pos, state);
    }

    /** 四只里最不顶事的那只能顶几伏；没装齐是 0。 */
    public double reverseVolts() {
        return diodes.size() < DIODES ? 0 : diodes.stream().mapToDouble(stack -> stack.getOrDefault(SemiconductorModule.REVERSE_VOLTS.get(), 0.0)).min().orElse(0);
    }

    @Override
    protected ElectricSupply shaped(ElectricSupply coupled) {
        alternating = coupled.volts();
        double volts = MEAN * coupled.volts() - BRIDGE_DROP;
        return diodes.size() < DIODES || volts <= 0 ? null : new ElectricSupply(volts, 0);
    }

    @Override
    public double generationWatts() {
        ElectricSupply out = supply();
        return out == null ? 0 : super.generationWatts() * out.volts() / (out.volts() + BRIDGE_DROP);
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        super.work(result, ratio, amperes);
        if (supply() != null && Math.sqrt(2) * alternating > reverseVolts()) {
            diodes.clear();
            level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.8F, 1.7F);
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                        worldPosition.getZ() + 0.5, 12, 0.2, 0.2, 0.2, 0.01);
            }
            setChanged();
        }
        RunningState.show(this, generationWatts() > 0);
    }

    @Override
    protected boolean takesPrimary() {
        return false;
    }

    @Override
    public boolean wants(ItemStack held) {
        return super.wants(held) || held.is(SemiconductorModule.POWER_DIODE.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!held.is(SemiconductorModule.POWER_DIODE.get())) {
            super.use(player, hand, held);
            return;
        }
        while (diodes.size() < DIODES && !held.isEmpty()) {
            diodes.add(held.copyWithCount(1));
            held.consume(1, player);
        }
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7F, 1.1F);
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        Component bridge = diodes.size() < DIODES ? Component.translatable("message.trtr.silicon_rectifier.missing", DIODES - diodes.size())
                : Component.translatable("message.trtr.silicon_rectifier", number(reverseVolts() / Math.sqrt(2)));
        return super.status().copy().append(" · ").append(bridge);
    }

    @Override
    public void dropContents() {
        super.dropContents();
        diodes.forEach(this::drop);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        LabBlockEntity.saveStacks(tag, "diodes", diodes, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        LabBlockEntity.loadStacks(tag, "diodes", diodes, registries);
    }
}
