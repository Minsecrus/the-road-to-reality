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
import com.trtr.process.Combustion;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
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
    /** 进的风只够烧自己干馏出来的气：一格炉排抽的风的一半。 */
    private static final double AIR_SHARE = 0.5;
    /** 焦炉一座挨一座砌在土里，装好煤就把门封死：散的热是一样大的敞口炉子的三分之一。 */
    private static final double BANKED = 1 / 3.0;

    private int coal;
    private int coke;
    private int seconds;
    /** 这一炉已经烧掉多少来热炉子，J：先是煤气，不够就是焦。 */
    private double burntGas;
    private boolean coking;
    /** 这一炉装的是洗煤（docs/019 洗煤）：一炉只装一种煤；洗煤出的焦硫和灰都低，带成分。 */
    private boolean washedCharge;
    private int cleanCoke;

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
        // It lets in only the air its own gas needs, and it is banked in earth on every side but the door.
        return fromGeometry.grate(AIR_SHARE * scan.crossSection()).loss(BANKED * FurnaceParams.HEARTH_LOSS_W_PER_K * scan.crossSection()).build();
    }

    public int capacity() {
        MasonryScan scan = scan();
        return scan != null && scan.valid() ? scan.volume() * Coking.COAL_PER_CELL : 0;
    }

    public int coal() {
        return coal;
    }

    public int coke() {
        return coke + cleanCoke;
    }

    /** 其中洗煤炼的低硫焦。 */
    public int cleanCoke() {
        return cleanCoke;
    }

    public boolean washedCharge() {
        return washedCharge;
    }

    /** 洗煤炼的焦：成分随洗煤，硫和灰比标准焦低。 */
    public static ItemStack cleanCokeItem(int count) {
        return com.trtr.component.Compositions.with(IronworksModule.COKE.get(),
                Coking.coke(com.trtr.process.CoalWashing.washedCoal(), Coking.Method.BEEHIVE)).copyWithCount(count);
    }

    /** 漏斗口：闷好的焦炭（焖着时不给）。 */
    public ItemStack takeCoke(int max, boolean simulate) {
        if (coking || max <= 0) return ItemStack.EMPTY;
        if (coke > 0) {
            int taken = Math.min(max, Math.min(64, coke));
            if (!simulate) {
                coke -= taken;
                setChanged();
            }
            return new ItemStack(IronworksModule.COKE.get(), taken);
        }
        if (cleanCoke > 0) {
            int taken = Math.min(max, Math.min(64, cleanCoke));
            if (!simulate) {
                cleanCoke -= taken;
                setChanged();
            }
            return cleanCokeItem(taken);
        }
        return ItemStack.EMPTY;
    }

    /** 装一块洗煤或原煤；一炉里不混装。 */
    public boolean chargeCoal(boolean washed) {
        if (coal > 0 && washed != washedCharge) {
            return false;
        }
        if (!chargeCoal()) {
            return false;
        }
        washedCharge = washed;
        return true;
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

    /** 此刻收不收这一块煤（漏斗先问再给）。 */
    public boolean wouldTake(FurnaceFuel fuel) {
        com.trtr.process.CoalGrades.Grade grade = com.trtr.process.CoalGrades.gradeOf(fuel);
        return grade != null && com.trtr.process.CoalGrades.cakes(grade) && !coking && coal < capacity()
                && (coal <= 0 || washedCharge == (grade == com.trtr.process.CoalGrades.Grade.WASHED));
    }

    /** 右键的煤是炉料，不是燃料：煤自己的挥发分就是热源。 */
    @Override
    public boolean addFuel(FurnaceFuel fuel) {
        // only caking coal makes coke: lignite crumbles, anthracite does not soften (process.CoalGrades)
        com.trtr.process.CoalGrades.Grade grade = com.trtr.process.CoalGrades.gradeOf(fuel);
        return grade != null && com.trtr.process.CoalGrades.cakes(grade)
                && chargeCoal(grade == com.trtr.process.CoalGrades.Grade.WASHED);
    }

    @Override
    public boolean ignite() {
        if (coking || coal <= 0 || !structureValid()) {
            return false;
        }
        coking = true;
        seconds = 0;
        burntGas = 0;
        syncLit();
        setChanged();
        return true;
    }

    @Override
    public boolean isLit() {
        return coking;
    }

    /** 炭化室自己烧自己的气，封着顶，架不了锅。 */
    @Override
    public com.trtr.process.Flame flame() {
        return null;
    }

    /** 装着的煤、焖好的焦也要跟着热。 */
    @Override
    protected Mixture ware() {
        return Coking.coal().scaled(coal).plusAll(Coking.coke().scaled(coke + cleanCoke));
    }

    /**
     * 炉子烧自己干馏出来的气：从装煤口底下那一层先热，气一路放，一路烧。蜂窝炉的气全在炉里烧掉；
     * 副产焦炉只烧够保住炉温的那些，剩下的送走。气不够，烧掉的就是焦：小炉子冷着装一炉煤，要赔进去一些。
     */
    private void fire() {
        double joules = Math.min(Coking.gasJoules(coal) / Coking.COKING_SECONDS, furnace.wantedJoules(stepParams(), Coking.COKING_K));
        burntGas += joules;
        furnace.heat(joules);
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
        fire();
        if (temperature() >= Coking.CAKING_K) seconds++;
        if (seconds >= Coking.COKING_SECONDS) finish();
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
        Coking.Batch batch = washedCharge ? Coking.batch(coal, method(), com.trtr.process.CoalWashing.washedCoal())
                : Coking.batch(coal, method());
        double all = Coking.gasJoules(coal), sent = 1 - Math.min(1, burntGas / Math.max(1, all));
        int made = Math.max(0, batch.coke() - (int) Math.round(Math.max(0, burntGas - all) / FurnaceFuel.COKE.joules()));
        if (washedCharge) cleanCoke += made; else coke += made;
        washedCharge = false;
        coal = 0;
        coking = false;
        seconds = 0;
        burntGas = 0;
        transformed();
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Mixture sulfur = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SULFUR_DIOXIDE, batch.sulfurToAirMol());
        BlockPos condenser = method().recovers() ? condenser() : null;
        if (condenser == null) {
            Atmosphere.release(server, worldPosition,
                    Combustion.burnGas(batch.gas(), 1 - sent).plusAll(sulfur).plus(IronworksChemistry.AMMONIA, batch.ammoniaMol()));
        } else {
            Solution liquor = Solution.of(batch.ammoniaMol() * Coking.LIQUOR_WATER_MB_PER_MOL,
                    Mixture.of(Heat.AMBIENT_K, IronworksChemistry.AMMONIA, batch.ammoniaMol())
                            .plusAll(batch.tar()), Heat.AMBIENT_K);
            Mixture uncondensed = Combustion.burnGas(batch.gas(), 1 - sent).plusAll(sulfur);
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
        } else if (cleanCoke > 0 && !coking) {
            int taken = Math.min(64, cleanCoke);
            cleanCoke -= taken;
            KnappingMenu.give(player, cleanCokeItem(taken));
            setChanged();
        }
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.coke_oven.status", coal, capacity(), coke + cleanCoke,
                coking ? Coking.COKING_SECONDS - seconds : 0);
    }

    @Override
    protected void spill() {
        for (int left = coke; left > 0; left -= 64) drop(new ItemStack(IronworksModule.COKE.get(), Math.min(64, left)));
        for (int left = cleanCoke; left > 0; left -= 64) drop(cleanCokeItem(Math.min(64, left)));
        if (!coking) {
            for (int left = coal; left > 0; left -= 64) {
                drop(new ItemStack(washedCharge ? IronworksModule.WASHED_COAL.get() : Items.COAL, Math.min(64, left)));
            }
        }
        cleanCoke = 0;
        washedCharge = false;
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
        tag.putDouble("burnt_gas", burntGas);
        tag.putBoolean("coking", coking);
        tag.putBoolean("washed", washedCharge);
        tag.putInt("clean_coke", cleanCoke);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        coal = tag.getInt("coal");
        coke = tag.getInt("coke");
        seconds = tag.getInt("seconds");
        burntGas = tag.getDouble("burnt_gas");
        coking = tag.getBoolean("coking");
        washedCharge = tag.getBoolean("washed");
        cleanCoke = tag.getInt("clean_coke");
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
