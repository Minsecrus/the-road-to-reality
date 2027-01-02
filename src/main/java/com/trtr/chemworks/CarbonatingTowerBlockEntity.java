package com.trtr.chemworks;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.SodaRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 碳化塔（docs/014 M4b 索尔维循环）：氨盐水吸收气路送来的 CO2，低于 310 K 析出碳酸氢钠，
 * 母液（氯化铵）舀去蒸氨塔。液温高了什么也不析出——塔要晾凉，
 * 贴一台蒸发器盘管（docs/051）就不必等它自己凉。
 */
public class CarbonatingTowerBlockEntity extends BlockEntity
        implements FurnaceStation, DeviceBlock.Steppable, com.trtr.fluid.GasReceiver,
        com.trtr.fluid.LiquidPort, com.trtr.fluid.ItemPort.Device, com.trtr.measure.Filled, com.trtr.heat.Away.Cools {
    public static final double CAPACITY_MB = 2000;
    /** 铸铁塔身自己散的；塔下半截有一排横穿的冷却管，管里走凉水（挨着河、池、冷却塔才有得走）。 */
    private static final double SHELL_W_PER_K = 60, TUBES_W_PER_K = 800;

    private double capacity() {
        return com.trtr.process.Solutions.heatCapacity(liquor) + com.trtr.heat.Fires.BODY_J_PER_K;
    }

    @Override
    public double keptEachSecond() {
        return com.trtr.heat.Fires.kept(level, worldPosition, liquor.temperatureK(), capacity(), SHELL_W_PER_K);
    }

    public static final double CO2_CAP_MOL = 80;
    /** 管道送来的盐水，氨与盐的摩尔比至少这么多才收：没氨化的盐水进了塔只会原样流走。 */
    public static final double AMMONIATION_RATIO = 0.8;
    /** 盐或氨剩到这么少 mol，塔里的液体算碳化完了，母液沿管道放出去。 */
    public static final double SPENT_MOL = 0.01;
    /** 析出的碳酸氢钠攒够这么多 mol，下面的漏斗取走一份。 */
    public static final double CROP_MOL = 1;

    private Solution liquor = Solution.EMPTY;
    private Mixture sediment = Mixture.empty(Heat.AMBIENT_K);
    private double co2;

    public CarbonatingTowerBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.CARBONATING_TOWER_ENTITY.get(), pos, state);
    }

    public Solution liquor() {
        return liquor;
    }

    public Mixture sediment() {
        return sediment;
    }

    public double co2() {
        return co2;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double taken = Math.min(gas.amountOf(TRTRSubstances.CARBON_DIOXIDE), Math.max(0, CO2_CAP_MOL - co2));
        if (taken <= 0) {
            return gas;
        }
        co2 += taken;
        setChanged();
        return gas.plus(TRTRSubstances.CARBON_DIOXIDE, -taken);
    }

    // —— 液口（docs/027 LiquidPort）：进氨盐水，放出碳化完的母液 ——

    @Override
    public double freeMb() {
        return Math.max(0, CAPACITY_MB - liquor.volumeMb());
    }

    @Override
    public double fill(Solution incoming) {
        double free = freeMb();
        if (incoming.isEmpty() || free <= 1e-6 || incoming.solutes().amountOf(com.trtr.chem.FluidSubstances.AMMONIA)
                < AMMONIATION_RATIO * incoming.solutes().amountOf(com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE) - 1e-9) {
            return 0;
        }
        double volume = incoming.volumeMb();
        Solution part = volume <= free ? incoming : incoming.portion(free);
        // 管道带来的悬浮物在塔里沉底（塔的存档只记清液）。
        sediment = sediment.plusAll(part.suspended());
        liquor = liquor.plus(part.withSuspended(Mixture.empty(part.temperatureK())));
        setChanged();
        return Math.min(volume, free);
    }

    @Override
    public double outflowMb() {
        boolean spent = liquor.solutes().amountOf(com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE) <= SPENT_MOL
                || liquor.solutes().amountOf(com.trtr.chem.FluidSubstances.AMMONIA) <= SPENT_MOL;
        return spent ? liquor.volumeMb() : 0;
    }

    @Override
    public Solution peek(double milliBuckets) {
        return liquor.portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = liquor.portion(milliBuckets);
        double volume = liquor.volumeMb();
        liquor = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6
                ? Solution.EMPTY.atTemperature(liquor.temperatureK()) : liquor.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    /** 漏斗口：不收料。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        return false;
    }

    /** 漏斗口：析出的碳酸氢钠够一份就整份取走。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (sediment.totalMoles() < CROP_MOL) {
            return ItemStack.EMPTY;
        }
        ItemStack crop = FluidItems.crystals(sediment);
        if (!simulate) {
            sediment = Mixture.empty(Heat.AMBIENT_K);
            setChanged();
        }
        return crop;
    }

    @Override
    public void stepSecond() {
        com.trtr.fluid.FluidTransport.push(this);
        if (!liquor.isEmpty()) {
            double capacity = capacity(), kelvin = com.trtr.heat.Fires.cool(level, worldPosition, liquor.temperatureK(), capacity, SHELL_W_PER_K, Atmosphere.liquorK(level, worldPosition));
            if (level instanceof net.minecraft.server.level.ServerLevel server) kelvin -= com.trtr.heat.WasteHeat.chill(server, worldPosition, kelvin, capacity, TUBES_W_PER_K) / capacity;
            liquor = liquor.atTemperature(kelvin);
        }
        if (co2 > 1e-9 && !liquor.isEmpty()) {
            SodaRules.Carbonation step = SodaRules.carbonate(liquor, co2);
            if (step.co2UsedMol() > 0) {
                liquor = step.liquor();
                liquor = liquor.atTemperature(liquor.temperatureK() + step.co2UsedMol() * SodaRules.CARBONATION_J_PER_MOL / capacity());
                co2 -= step.co2UsedMol();
                sediment = sediment.plusAll(step.crystals());
                com.trtr.integration.ProgressLinks.solvayBicarbonate(level, worldPosition);
            }
        }
        setChanged();
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return ChemFluids.isFluidItem(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        boolean moved = ChemFluids.useFluidItem(stack, player, CAPACITY_MB, () -> liquor, next -> liquor = next);
        if (moved) {
            setChanged();
        }
        return moved;
    }

    /** 空手刮出析出的碳酸氢钠。 */
    @Override
    public void useEmpty(Player player) {
        if (sediment.isEmpty()) {
            return;
        }
        KnappingMenu.give(player, FluidItems.crystals(sediment));
        sediment = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.carbonating_tower.status",
                Math.round(liquor.volumeMb()), Math.round(CAPACITY_MB), com.trtr.knowledge.Senses.heat(this, liquor.temperatureK()),
                String.format(java.util.Locale.ROOT, "%.1f", co2),
                String.format(java.util.Locale.ROOT, "%.1f", sediment.totalMoles()));
    }

    @Override
    public void dropContents() {
        if (level != null && !sediment.isEmpty()) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition, FluidItems.crystals(sediment));
            sediment = Mixture.empty(Heat.AMBIENT_K);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", liquor.waterMb());
        tag.putDouble("temperature", liquor.temperatureK());
        tag.put("solutes", MixtureNbt.write(liquor.solutes()));
        tag.put("sediment", MixtureNbt.write(sediment));
        tag.putDouble("co2", co2);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        liquor = Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")),
                tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
        sediment = MixtureNbt.read(tag.getCompound("sediment"));
        co2 = tag.getDouble("co2");
    }

    // ---- 测点：液面、液温、比重、酸碱

    @Override
    public Solution measuredLiquor() {
        return liquor;
    }

    @Override
    public double measuredCapacityMb() {
        return CAPACITY_MB;
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return liquor.temperatureK();
    }

    @Override
    public void holdK(double kelvin) {
        liquor = liquor.atTemperature(kelvin);
    }

    @Override
    public double restK() {
        return liquor.waterMb() > 0 ? com.trtr.fluid.Atmosphere.liquorK(level, worldPosition) : com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
    }
}
