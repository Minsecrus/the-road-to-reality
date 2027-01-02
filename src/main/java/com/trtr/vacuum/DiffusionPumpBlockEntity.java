package com.trtr.vacuum;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 汞扩散泵（Gaede 1915，Langmuir 1916）：烧开的汞喷成一股往下的蒸气，气体分子撞进去就出不来。没有会动的件。
 * 它自己的汞蒸气会倒流进管子，口上要一只冷阱：右键放冰，或倒一瓶液态空气。
 */
public class DiffusionPumpBlockEntity extends ElectricBlockEntity implements VacuumPart, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.HEATER;
    }

    private static final int WARM_UP_SECONDS = 20;
    /** 一份冷剂顶多久，秒。为玩法取的：真的冷阱几小时添一次。 */
    public static final int COOLANT_SECONDS = 600;

    private double warmth;
    private int coolant;
    private boolean liquidAir;

    public DiffusionPumpBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.DIFFUSION_PUMP_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return level != null && VacuumLine.at(level, worldPosition).pumping() ? VacuumRules.DIFFUSION_WATTS : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        double target = demandWatts() > 0 ? ratio : 0;
        double before = warmth;
        warmth += Math.max(-1.0 / WARM_UP_SECONDS, Math.min(1.0 / WARM_UP_SECONDS, target - warmth));
        if (boiling() && coolant > 0) coolant--;
        if (warmth != before || boiling()) setChanged();
        VacuumDeviceBlock.show(this, (boiling() ? 1 : 0) + (coolant > 0 ? 2 : 0));
    }

    @Override
    public boolean boiling() {
        return warmth >= 0.8;
    }

    public double trapK() {
        return coolant <= 0 ? VacuumRules.WARM_K : liquidAir ? VacuumRules.LIQUID_AIR_K : VacuumRules.ICE_K;
    }

    @Override
    public double boosterPa() {
        return VacuumRules.diffusionPa(trapK());
    }

    static boolean isIce(ItemStack stack) {
        return stack.is(Items.ICE) || stack.is(Items.PACKED_ICE) || stack.is(Items.BLUE_ICE);
    }

    @Override
    public boolean wants(ItemStack held) {
        return isIce(held) || held.is(VacuumModule.LIQUID_AIR_FLASK.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        boolean air = held.is(VacuumModule.LIQUID_AIR_FLASK.get());
        if (coolant < COOLANT_SECONDS - 60 || air && !liquidAir) {
            liquidAir = air;
            coolant = COOLANT_SECONDS;
            held.consume(1, player);
            if (air && !player.hasInfiniteMaterials()) KnappingMenu.give(player, new ItemStack(VacuumModule.DEWAR_FLASK.get()));
            level.playSound(null, worldPosition, SoundEvents.POWDER_SNOW_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        MutableComponent text = Component.translatable(boiling() ? "message.trtr.diffusion_pump.on" : warmth > 0 ? "message.trtr.diffusion_pump.heating"
                : "message.trtr.diffusion_pump.off");
        text.append(" · ").append(Component.translatable(coolant <= 0 ? "message.trtr.diffusion_pump.no_trap" : liquidAir ? "message.trtr.diffusion_pump.air"
                : "message.trtr.diffusion_pump.ice", coolant));
        return text.append(" · ").append(Component.translatable("message.trtr.diffusion_pump.floor", ExhaustBenchBlockEntity.pascal(boosterPa())));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("warmth", warmth);
        tag.putInt("coolant", coolant);
        tag.putBoolean("liquid_air", liquidAir);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        warmth = tag.getDouble("warmth");
        coolant = tag.getInt("coolant");
        liquidAir = tag.getBoolean("liquid_air");
    }
}
