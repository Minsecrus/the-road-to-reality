package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.LiquidPort;
import com.trtr.fluid.WaterPails;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.process.PileRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 重水电解槽组：一串电解槽，水不断补进来，氢氧不断跑掉，氘比氕难跑，越留越浓；攒够一格（一立方米按一桶算）就能装瓶。
 * 要直流电，吃多少电就电解多少水；氢从左手边跑掉，氧从右手边，接上气管就能收走。
 */
public class HeavyWaterCellBlockEntity extends ElectricBlockEntity implements LiquidPort, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.CELL;
    }

    public enum Kind { HEAVY_WATER }

    public static final double WATTS = 60_000;
    public static final double WATER_MB = 4000;
    /** 出满一瓶要分解多少 mB 水。 */
    public static final double PER_FLASK = 1000 * PileRules.WATER_PER_HEAVY;

    private double water;
    private double split;

    public HeavyWaterCellBlockEntity(BlockPos pos, BlockState state) {
        super(ReactorModule.HEAVY_WATER_CELL_ENTITY.get(), pos, state);
    }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return super.accepts(supply) && !supply.alternating();
    }

    @Override
    public double demandWatts() {
        return water > 0 && split < 4 * PER_FLASK ? WATTS : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        double mb = demandWatts() <= 0 || result.demand() <= 0 ? 0 : Math.min(water, WATTS * ratio / PileRules.JOULES_PER_WATER_MB);
        Looks.show(this, Looks.RUNNING, mb > 0);
        if (mb <= 0) return;
        water -= mb;
        split += mb;
        double mol = mb / 18.015;
        if (level instanceof ServerLevel server) {
            Direction left = getBlockState().getValue(ElectricBlock.FACING).getClockWise(); // the cathode, as on every cell
            vent(server, worldPosition.relative(left), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, mol));
            vent(server, worldPosition.relative(left.getOpposite()), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.OXYGEN, mol / 2));
        }
        setChanged();
    }

    /** 出口是储气柜就先装它，装不下的沿气路走，或散到空气里。 */
    private static void vent(ServerLevel level, BlockPos outlet, Mixture gas) {
        Mixture rest = level.getBlockEntity(outlet) instanceof GasHolderBlockEntity holder && !holder.isDischarging() ? holder.accept(gas) : gas;
        if (!rest.isEmpty()) Atmosphere.release(level, outlet, rest);
    }

    public int flasks() {
        return (int) Math.floor(split / PER_FLASK + 1e-9);
    }

    @Override
    public boolean wants(ItemStack held) {
        return WaterPails.full(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (freeMb() >= WaterPails.BUCKET_MB) {
            water += WaterPails.BUCKET_MB;
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, WaterPails.emptied(held));
            setChanged();
        }
        useEmpty(player);
    }

    @Override
    public void useEmpty(Player player) {
        if (flasks() > 0) {
            split -= PER_FLASK;
            KnappingMenu.give(player, new ItemStack(ReactorModule.HEAVY_WATER_FLASK.get()));
            setChanged();
        }
        super.useEmpty(player);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.heavy_water_cell", Math.round(100 * split / PER_FLASK), Math.round(water));
    }

    @Override
    public double freeMb() {
        return Math.max(0, WATER_MB - water);
    }

    /** 只收清水。 */
    @Override
    public double fill(Solution incoming) {
        if (!incoming.solutes().isEmpty() || !incoming.suspended().isEmpty()) return 0;
        double taken = Math.min(freeMb(), incoming.waterMb());
        water += taken;
        if (taken > 0) setChanged();
        return taken;
    }

    @Override
    public void dropContents() {
        if (flasks() > 0) drop(new ItemStack(ReactorModule.HEAVY_WATER_FLASK.get(), flasks()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", water);
        tag.putDouble("split", split);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        water = tag.getDouble("water");
        split = tag.getDouble("split");
    }
}
