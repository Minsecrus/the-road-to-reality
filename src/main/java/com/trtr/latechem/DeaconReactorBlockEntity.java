package com.trtr.latechem;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.DeviceBlock;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.GasReceiver;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.Deacon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 迪肯炉（docs/014 M4e，规则在 process.Deacon）：下面架火，床里装氯化铜。氯化氢从气路进来（盐饼锅、盐饼炉的那两股），
 * 氧也可以从气路进（电解水的氧、液态空气的氧）；不够的氧自己吸空气补。650～750 K 时按平衡转化成氯和水汽，
 * 出口气（氯、没反应的氯化氢、余氧、氮）沿气路送走：先过水洗塔收回盐酸，再去漂白粉室。
 */
public class DeaconReactorBlockEntity extends BlockEntity implements FurnaceStation, DeviceBlock.Steppable, GasReceiver, com.trtr.measure.Heated {
    public static final double GAS_CAP_MOL = 40;

    private double temperature = Heat.AMBIENT_K;
    private double catalyst;
    private double hcl;
    private double oxygen;
    private double chlorineMade;

    public DeaconReactorBlockEntity(BlockPos pos, BlockState state) {
        super(LateChemModule.DEACON_REACTOR_ENTITY.get(), pos, state);
    }

    public double temperature() { return temperature; }
    public double catalystMol() { return catalyst; }
    public double hclMol() { return hcl; }
    public double oxygenMol() { return oxygen; }
    /** 累计出的氯，mol（状态栏和测试用）。 */
    public double chlorineMade() { return chlorineMade; }

    /** 测试用：直接设床温。 */
    public void setTemperature(double kelvin) {
        temperature = kelvin;
        setChanged();
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        Mixture rest = gas;
        double acid = Math.min(rest.amountOf(FluidSubstances.HYDROCHLORIC_ACID), Math.max(0, GAS_CAP_MOL - hcl));
        if (acid > 0) {
            hcl += acid;
            rest = rest.plus(FluidSubstances.HYDROCHLORIC_ACID, -acid);
        }
        double air = Math.min(rest.amountOf(TRTRSubstances.OXYGEN), Math.max(0, GAS_CAP_MOL - oxygen));
        if (air > 0) {
            oxygen += air;
            rest = rest.plus(TRTRSubstances.OXYGEN, -air);
        }
        if (acid > 0 || air > 0) setChanged();
        return rest;
    }

    @Override
    public void stepSecond() {
        if (level == null) {
            return;
        }
        double source = DeviceBlock.heatBelowK(level, worldPosition);
        double converted = 0;
        if (hcl > 1e-9 && level instanceof ServerLevel server) {
            double acid = Math.min(hcl, Deacon.MAX_HCL_PER_SECOND);
            double own = Math.min(oxygen, acid / 4);
            Mixture feed = Mixture.of(temperature, FluidSubstances.HYDROCHLORIC_ACID, acid).plus(TRTRSubstances.OXYGEN, own)
                    .plusAll(Deacon.airFor(acid, own));
            Deacon.Pass pass = Deacon.step(feed, temperature, catalyst);
            hcl -= acid;
            oxygen -= own;
            converted = pass.convertedHcl();
            chlorineMade += pass.chlorine();
            if (pass.chlorine() > 1e-9) com.trtr.integration.ProgressLinks.near(level, worldPosition, "acid/chlorine");
            // The steam condenses in the first cold pipe; the rest goes down the gas line.
            Mixture out = pass.out().plus(TRTRSubstances.WATER, -pass.out().amountOf(TRTRSubstances.WATER));
            Atmosphere.release(server, worldPosition, out.atTemperature(Heat.AMBIENT_K));
        }
        catalyst = Deacon.catalystAfter(catalyst, temperature);
        if (catalyst < 1e-6) catalyst = 0;
        temperature = Deacon.bedTemperature(temperature, source, converted, Atmosphere.ambientK(level, worldPosition));
        setChanged();
    }

    private static double cupricChloride(ItemStack stack) {
        if (FluidItems.capacity(stack) > 0 || stack.isDamageableItem()) return 0;
        Mixture mixture = Compositions.of(stack);
        double salt = mixture.amountOf(FluidSubstances.CUPRIC_CHLORIDE);
        return salt > 0 && salt >= 0.9 * mixture.totalMoles() ? salt : 0;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return cupricChloride(stack) > 0;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        double salt = cupricChloride(stack);
        if (salt <= 0 || catalyst + salt > Deacon.CATALYST_CAPACITY_MOL + 1e-9) {
            return false;
        }
        catalyst += salt;
        stack.consume(1, player);
        setChanged();
        return true;
    }

    private ItemStack takeCatalyst() {
        if (catalyst < 0.001) return ItemStack.EMPTY;
        ItemStack crystals = FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, FluidSubstances.CUPRIC_CHLORIDE, catalyst));
        catalyst = 0;
        setChanged();
        return crystals;
    }

    /** 空手取回催化剂。 */
    @Override
    public void useEmpty(Player player) {
        ItemStack crystals = takeCatalyst();
        if (!crystals.isEmpty()) KnappingMenu.give(player, crystals);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.deacon_reactor.status", com.trtr.knowledge.Senses.heat(this, temperature),
                String.format(java.util.Locale.ROOT, "%.2f", catalyst), String.format(java.util.Locale.ROOT, "%.1f", hcl),
                Component.translatable(Deacon.inWindow(temperature) ? "message.trtr.deacon_reactor.in_window"
                        : temperature > Deacon.MAX_K ? "message.trtr.deacon_reactor.too_hot" : "message.trtr.deacon_reactor.too_cold"));
    }

    @Override
    public void dropContents() {
        ItemStack crystals = takeCatalyst();
        if (level != null && !crystals.isEmpty()) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition, crystals);
        }
    }

    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("temperature", temperature);
        tag.putDouble("catalyst", catalyst);
        tag.putDouble("hcl", hcl);
        tag.putDouble("oxygen", oxygen);
        tag.putDouble("chlorine", chlorineMade);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        catalyst = tag.getDouble("catalyst");
        hcl = tag.getDouble("hcl");
        oxygen = tag.getDouble("oxygen");
        chlorineMade = tag.getDouble("chlorine");
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }
}
