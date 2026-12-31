package com.trtr.vacuum;

import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 麦氏真空计（1874）：抬起汞，把一大泡稀薄的气压进一截细管，压缩几万倍再读汞柱的高差，按波义耳定律倒算回去。
 * 不用校准，别的真空计都拿它当标准。比较器读得出：大气 0，1e-3 Pa 以下 15。
 */
public class McLeodGaugeBlockEntity extends BlockEntity implements ElectricBlock.Handler, VacuumPart, VacuumDeviceBlock.Stepper {
    private double reading = Double.NaN;

    public McLeodGaugeBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.MCLEOD_GAUGE_ENTITY.get(), pos, state);
    }

    @Override
    public boolean gauge() {
        return true;
    }

    /** 上一次读到的压力，Pa；没有在抽的是 NaN。 */
    public double reading() {
        return reading;
    }

    @Override
    public void stepSecond() {
        int before = analogSignal();
        reading = VacuumLine.at(level, worldPosition).pressure();
        int now = analogSignal();
        if (now != before) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        VacuumDeviceBlock.show(this, now == 0 ? 0 : now < 7 ? 1 : now < 13 ? 2 : 3);
    }

    @Override
    public int analogSignal() {
        return Double.isNaN(reading) ? 0 : VacuumRules.signal(reading);
    }

    @Override
    public boolean wants(ItemStack held) {
        return false;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
    }

    public Component status() {
        return Double.isNaN(reading) ? Component.translatable("message.trtr.mcleod_gauge.idle")
                : Component.translatable("message.trtr.mcleod_gauge", ExhaustBenchBlockEntity.pascal(reading));
    }
}
