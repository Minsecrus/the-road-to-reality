package com.trtr.semiconductor;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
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
 * 太阳电池板：一个框，平铺八份电池，占一平方米。功率 = 阳光 × 面积 × 电池的效率，晴天正午一百多瓦，直流，直接接在 110 V 的网上。
 * 早晚斜照弱，阴天只有两成，夜里没有。铺满一平方米真的要两百来片一英寸的硅片，这里八份就算铺满。
 */
public class SolarPanelBlockEntity extends ElectricBlockEntity implements com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    public static final int CELLS = 8;
    public static final double SUN_WATTS = 1000;

    private final java.util.List<ItemStack> cells = new java.util.ArrayList<>();
    private double watts;

    public SolarPanelBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.SOLAR_PANEL_ENTITY.get(), pos, state);
    }

    public double efficiency() {
        return cells.stream().mapToDouble(stack -> stack.getOrDefault(SemiconductorModule.EFFICIENCY.get(), 0.0)).sum() / CELLS;
    }

    /** 此刻落在板上的阳光，占晴天正午的几成。 */
    public double sun() {
        if (!(level instanceof ServerLevel) || !level.dimensionType().hasSkyLight() || !level.canSeeSky(worldPosition.above())) return 0;
        double height = Math.cos(level.getSunAngle(1));
        double cloud = level.isThundering() ? 0.1 : level.isRaining() ? 0.2 : 1;
        return Math.max(0, height) * cloud;
    }

    @Override
    public ElectricSupply supply() {
        return cells.isEmpty() ? null : ElectricSupply.DC;
    }

    @Override
    public double generationWatts() {
        return watts;
    }

    /** 太阳给多少就是多少，没有阀门可调；没人要的那一份当热晒在板上。 */
    @Override
    public boolean unregulated() {
        return true;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        watts = SUN_WATTS * efficiency() * sun();
        if (watts > 1 && result.demand() > 0) SemiconductorModule.milestone(this, "semiconductor/solar_power");
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(SemiconductorModule.SOLAR_CELL.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        while (cells.size() < CELLS && !held.isEmpty()) {
            cells.add(held.copyWithCount(1));
            held.consume(1, player);
        }
        level.playSound(null, worldPosition, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.6F, 1.3F);
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.solar_panel", cells.size(), CELLS, number(100 * efficiency()),
                Component.translatable("sense.trtr.sun." + (sun() <= 0 ? "dark" : sun() < 0.3 ? "dull" : sun() < 0.8 ? "slant" : "full")))
                .append(" · ").append(super.status());
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.show(this, Looks.FITTED, cells.size() >= CELLS);
    }

    @Override
    public void dropContents() {
        cells.forEach(this::drop);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        LabBlockEntity.saveStacks(tag, "cells", cells, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        LabBlockEntity.loadStacks(tag, "cells", cells, registries);
    }
}
