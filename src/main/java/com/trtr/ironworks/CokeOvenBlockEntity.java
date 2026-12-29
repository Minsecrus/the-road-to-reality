package com.trtr.ironworks;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.knowledge.Milestones;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.Coking;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.IronworksFuels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 焦炉（docs/014 焦炭）：砖砌的封闭炉室，每格内膛装 10 块烟煤，点着后闷两分钟。
 * 蜂窝焦炉把挥发分烧掉；副产焦炉要砂浆砌筑，旁边接一只冷凝器：焦油和粗氨水落进冷凝器正下方的容器，
 * 煤气从冷凝器沿气管进储气柜。没接冷凝器，副产品全从炉顶跑掉。
 */
public class CokeOvenBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation {
    private int coal;
    private int coke;
    private int seconds;
    private boolean coking;

    public CokeOvenBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.COKE_OVEN_ENTITY.get(), pos, state);
    }

    public Coking.Method method() {
        return getBlockState().is(IronworksModule.BYPRODUCT_OVEN.get()) ? Coking.Method.BYPRODUCT : Coking.Method.BEEHIVE;
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.closed().withMortarRequired(method().recovers());
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.build();
    }

    public int capacity() {
        MasonryScan scan = scan();
        return scan != null && scan.valid() ? scan.volume() * Coking.COAL_PER_CELL : 0;
    }

    public int coal() {
        return coal;
    }

    public int coke() {
        return coke;
    }

    public boolean coking() {
        return coking;
    }

    /** 装一块煤；装满了或正在炼返回 false。 */
    public boolean chargeCoal() {
        if (coking || coal >= capacity()) {
            return false;
        }
        coal++;
        setChanged();
        return true;
    }

    /** 右键的煤是炉料，不是燃料：煤自己的挥发分就是热源。 */
    @Override
    public boolean addFuel(FurnaceFuel fuel) {
        return fuel == IronworksFuels.COAL && chargeCoal();
    }

    @Override
    public boolean ignite() {
        if (coking || coal <= 0 || !structureValid()) {
            return false;
        }
        coking = true;
        seconds = 0;
        syncLit();
        setChanged();
        return true;
    }

    @Override
    public boolean isLit() {
        return coking;
    }

    @Override
    public double temperature() {
        return coking ? Coking.COKING_K : Heat.AMBIENT_K;
    }

    @Override
    protected void syncLit() {
        if (level != null && getBlockState().getValue(BlockStateProperties.LIT) != coking) {
            level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, coking), 3);
        }
    }

    @Override
    protected void process() {
        if (!coking) {
            return;
        }
        if (!structureValid()) {
            coking = false; // the charge goes out; it can be lit again once the oven is whole
            return;
        }
        if (++seconds >= Coking.COKING_SECONDS) {
            finish();
        }
    }

    private BlockPos condenser() {
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.getBlockState(next).is(FluidModule.CONDENSER.get())) {
                return next;
            }
        }
        return null;
    }

    private void finish() {
        Coking.Batch batch = Coking.batch(coal, method());
        coke += batch.coke();
        coal = 0;
        coking = false;
        seconds = 0;
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Mixture sulfur = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SULFUR_DIOXIDE, batch.sulfurToAirMol());
        BlockPos condenser = method().recovers() ? condenser() : null;
        if (condenser == null) {
            Atmosphere.release(server, worldPosition,
                    batch.gas().plusAll(sulfur).plus(IronworksChemistry.AMMONIA, batch.ammoniaMol()));
        } else {
            Solution liquor = Solution.of(batch.ammoniaMol() * Coking.LIQUOR_WATER_MB_PER_MOL,
                    Mixture.of(Heat.AMBIENT_K, IronworksChemistry.AMMONIA, batch.ammoniaMol())
                            .plus(IronworksChemistry.COAL_TAR, batch.tarMol()), Heat.AMBIENT_K);
            Mixture uncondensed = batch.gas().plusAll(sulfur);
            if (level.getBlockEntity(condenser.below()) instanceof VesselBlockEntity vessel) {
                vessel.fill(liquor);
            } else {
                uncondensed = uncondensed.plus(IronworksChemistry.AMMONIA, batch.ammoniaMol());
            }
            Atmosphere.release(server, IronworksModule.gasOutlet(server, condenser), uncondensed);
        }
        if (batch.coke() > 0) {
            Milestones.awardNear(server, worldPosition, 16, "steam/coke");
        }
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return false;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        return false;
    }

    @Override
    public void useEmpty(Player player) {
        if (coke > 0 && !coking) {
            int taken = Math.min(64, coke);
            coke -= taken;
            KnappingMenu.give(player, new ItemStack(IronworksModule.COKE.get(), taken));
            setChanged();
        }
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.coke_oven.status", coal, capacity(), coke,
                coking ? Coking.COKING_SECONDS - seconds : 0);
    }

    @Override
    protected void spill() {
        for (int left = coke; left > 0; left -= 64) drop(new ItemStack(IronworksModule.COKE.get(), Math.min(64, left)));
        if (!coking) {
            for (int left = coal; left > 0; left -= 64) drop(new ItemStack(Items.COAL, Math.min(64, left)));
        }
        coke = 0;
        coal = 0;
        coking = false;
    }

    @Override
    public void dropContents() {
        spill();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("coal", coal);
        tag.putInt("coke", coke);
        tag.putInt("seconds", seconds);
        tag.putBoolean("coking", coking);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        coal = tag.getInt("coal");
        coke = tag.getInt("coke");
        seconds = tag.getInt("seconds");
        coking = tag.getBoolean("coking");
    }

    /** 状态变了就把外观属性对上（docs/033）；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
