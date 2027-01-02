package com.trtr.radiation;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.DryCells;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.RadiationRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 固定式辐射监测仪：一只计数管常年开着，接电网，停了电用盒里那节干电池。没到定值时给一路红石信号，
 * 过了定值响铃、断掉信号；没电同样断。把控制棒的电接在这路信号后面，出了事、断了线都会自己落棒。
 */
public class MonitorBlockEntity extends ElectricBlockEntity implements DryCells.Holder, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    public enum Kind { MONITOR }

    public static final double WATTS = 10;
    /** 报警的定值，mSv/h，潜行空手换档。 */
    public static final double[] SET_POINTS = {0.01, 0.1, 1, 10, 100};

    private int setting = 1;
    private double rate;
    private ItemStack cell = ItemStack.EMPTY;
    private double owed;

    public MonitorBlockEntity(BlockPos pos, BlockState state) {
        super(RadiationModule.MONITOR_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return WATTS;
    }

    public double rate() {
        return rate;
    }

    public int statusLook() {
        return getBlockState().getValue(MonitorBlock.STATUS);
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        if (!(level instanceof ServerLevel server)) return;
        boolean powered = ratio > 0.5 && result.demand() > 0 || DryCells.draw(this, WATTS) > 0;
        rate = powered ? RadiationRules.fromCounts(RadiationRules.counts(RadiationField.measure(server, worldPosition))) : 0;
        int status = !powered ? 0 : rate >= SET_POINTS[setting] ? 2 : 1;
        if (status == 2 && server.getGameTime() % 60 < 20) {
            server.playSound(null, worldPosition, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5F, 1.4F);
        }
        BlockState state = getBlockState();
        if (state.getValue(MonitorBlock.STATUS) != status) server.setBlock(worldPosition, state.setValue(MonitorBlock.STATUS, status), 3);
    }

    /** 比较器：0.001 mSv/h 起，每十倍三格。 */
    @Override
    public int analogSignal() {
        return rate <= 0 ? 0 : (int) Math.max(0, Math.min(15, 1 + Math.round(3 * Math.log10(rate / 0.001))));
    }

    @Override
    public ItemStack cell() {
        return cell;
    }

    @Override
    public void setCell(ItemStack cell) {
        this.cell = cell;
        setChanged();
    }

    @Override
    public double owed() {
        return owed;
    }

    @Override
    public void setOwed(double joules) {
        owed = joules;
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(ElectricModule.DRY_CELL.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        ItemStack old = cell;
        setCell(held.copyWithCount(1));
        held.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        player.displayClientMessage(Component.translatable("message.trtr.dry_cell.fitted", DryCells.percent(cell)), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            setting = (setting + 1) % SET_POINTS.length;
            setChanged();
        }
        super.useEmpty(player);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.monitor." + statusLook(), RadiationModule.rate(rate), RadiationModule.rate(SET_POINTS[setting]));
    }

    @Override
    public void dropContents() {
        drop(cell);
        cell = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("setting", setting);
        tag.put("cell", cell.saveOptional(registries));
        tag.putDouble("owed", owed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("setting")) setting = Math.floorMod(tag.getInt("setting"), SET_POINTS.length);
        cell = ItemStack.parseOptional(registries, tag.getCompound("cell"));
        owed = tag.getDouble("owed");
    }
}
