package com.trtr.synthesis;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.heat.Fires;
import com.trtr.process.AmmoniaLoop;
import com.trtr.process.Sintering;
import com.trtr.process.SynGas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 合成塔（docs/014 合成氨）。压缩机把气体打进来，塔里是 200 atm 的回路：气体每秒过一次铁触媒床，
 * 氨到 15% 为止。出口那一面挨着氨冷器时，氨被冷凝分出、从氨冷器的另一侧送走，回路继续反应。
 * 下面垫篝火开车。普通碳钢壳体在高压热氢里 20 分钟后爆裂；装了软铁内衬或含铬钢内筒就没事。
 * 潜行空手放空回路（CO、CO2 这些惰性气只能这样排掉）。
 */
public class AmmoniaConverterBlockEntity extends SynthesisBlockEntity implements CatalystBlock.Holder, CompressorBlockEntity.Target, com.trtr.measure.Measured, com.trtr.heat.Away.Cools {
    private Mixture loop = Mixture.empty(Heat.AMBIENT_K);
    private double temperature = Heat.AMBIENT_K;
    private ItemStack catalyst = ItemStack.EMPTY;
    private ItemStack liner = ItemStack.EMPTY;
    private int attackedSeconds;
    private double ammoniaMade;

    public AmmoniaConverterBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.CONVERTER_ENTITY.get(), pos, state);
    }

    public Mixture loop() {
        return loop;
    }

    public double temperatureK() {
        return temperature;
    }

    public void setTemperatureK(double temperatureK) {
        temperature = temperatureK;
    }

    public double pressureAtm() {
        return AmmoniaLoop.pressureAtm(loop, temperature);
    }

    public double activity() {
        return catalyst.isEmpty() ? 0 : SynthesisModule.activity(catalyst);
    }

    public int attackedSeconds() {
        return attackedSeconds;
    }

    /** 累计出的氨 mol。 */
    public double ammoniaMade() {
        return ammoniaMade;
    }

    public AmmoniaLoop.Shell shell() {
        if (liner.isEmpty()) {
            return AmmoniaLoop.Shell.CARBON_STEEL;
        }
        return liner.is(SynthesisModule.SOFT_IRON_LINER.get()) ? AmmoniaLoop.Shell.LINED : AmmoniaLoop.Shell.CHROME_STEEL;
    }

    public boolean installCatalyst(ItemStack stack) {
        if (!catalyst.isEmpty() || !stack.is(SynthesisModule.IRON_CATALYST.get())) {
            return false;
        }
        catalyst = stack.copyWithCount(1);
        setChanged();
        return true;
    }

    private static boolean isLiner(ItemStack stack) {
        return stack.is(SynthesisModule.SOFT_IRON_LINER.get()) || AlloySteel.resistsHydrogen(solidsOf(stack));
    }

    /** 装内衬：软铁内衬，或铬钼钢锭（Cr ≥ 1%、Mo ≥ 0.2%）。回路有压力时装不了。 */
    public boolean installLiner(ItemStack stack) {
        if (!liner.isEmpty() || !isLiner(stack) || pressureAtm() > 2) {
            return false;
        }
        liner = stack.copyWithCount(1);
        setChanged();
        return true;
    }

    @Override
    public double roomMol() {
        return AmmoniaLoop.room(loop, temperature);
    }

    /** 压缩机往回路里打气：到 200 atm 为止，返回打不进去的。带进来的硫使触媒永久中毒。 */
    @Override
    public Mixture inject(Mixture gas) {
        double total = gas.totalMoles();
        double room = AmmoniaLoop.room(loop, temperature);
        if (total <= 0 || room <= 1e-9) {
            return gas;
        }
        double fraction = Math.min(1, room / total);
        Mixture taken = gas.scaled(fraction);
        if (!catalyst.isEmpty()) {
            SynthesisModule.setActivity(catalyst, AmmoniaLoop.poisoned(activity(), taken.amountOf(TRTRSubstances.SULFUR_DIOXIDE)));
        }
        loop = loop.plusAll(SynGas.dried(taken));
        setChanged();
        return gas.scaled(1 - fraction);
    }

    private AmmoniaCondenserBlockEntity condenser() {
        BlockPos pos = worldPosition.relative(facing());
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AmmoniaCondenserBlockEntity condenser ? condenser : null;
    }

    @Override
    public void stepSecond() {
        if (level == null) {
            return;
        }
        if (AmmoniaLoop.attacked(shell(), loop, temperature) && AmmoniaLoop.bursts(++attackedSeconds)) {
            burst();
            return;
        }
        AmmoniaLoop.Pass pass = AmmoniaLoop.pass(loop, temperature, activity());
        loop = pass.gas();
        temperature = SynGas.reactorStep(temperature, Fires.under(level, worldPosition), pass.heatKJ(), Atmosphere.ambientK(level, worldPosition));
        SynthesisModule.sinter(catalyst, temperature, Sintering.IRON_K);
        AmmoniaCondenserBlockEntity condenser = condenser();
        // How fast it condenses depends on what cools it; what it cannot take stays in the loop.
        double ammonia = condenser == null ? 0 : condenser.condense(loop.amountOf(FluidSubstances.AMMONIA));
        if (ammonia > 1e-9) {
            loop = loop.plus(FluidSubstances.AMMONIA, -ammonia);
            ammoniaMade += ammonia;
            com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/ammonia");
            GasRouting.send(level, condenser.getBlockPos(), facing(), Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, ammonia), this);
        }
    }

    /** 氢脆到头：壳体爆裂，回路里的气体全放出来。 */
    private void burst() {
        Level world = level;
        BlockPos pos = worldPosition;
        com.trtr.integration.ProgressLinks.near(world, pos, "electric/hydrogen_temper");
        Mixture released = loop;
        loop = Mixture.empty(Heat.AMBIENT_K);
        ItemStack lost = catalyst;
        catalyst = ItemStack.EMPTY;
        world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        if (world instanceof ServerLevel server) {
            Atmosphere.release(server, pos, released);
        }
        if (!lost.isEmpty()) {
            net.minecraft.world.Containers.dropItemStack(world, pos.getX(), pos.getY(), pos.getZ(), lost);
        }
        world.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, AmmoniaLoop.BURST_POWER,
                Level.ExplosionInteraction.BLOCK);
    }

    /** 放空。 */
    public void purge() {
        if (level instanceof ServerLevel server && !loop.isEmpty()) {
            Atmosphere.release(server, worldPosition, loop);
        }
        loop = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(SynthesisModule.IRON_CATALYST.get()) || isLiner(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(SynthesisModule.IRON_CATALYST.get()) ? installCatalyst(held) : installLiner(held)) {
            held.consume(1, player);
            sound(SoundEvents.ANVIL_PLACE, 1.4F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            purge();
            sound(SoundEvents.FIRE_EXTINGUISH, 1.6F);
            if (!catalyst.isEmpty()) {
                give(player, catalyst);
                catalyst = ItemStack.EMPTY;
            }
        }
        super.useEmpty(player);
    }

    @Override
    public void dropContents() {
        drop(catalyst);
        drop(liner);
        purge();
    }

    @Override
    public Component status() {
        return SynthesisModule.sinterWarning(top(Component.translatable("message.trtr.ammonia_converter", com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, temperature, Sintering.IRON_K), com.trtr.knowledge.Senses.atmDial(this, pressureAtm(), 200),
                Math.round(activity() * 100), Component.translatable("message.trtr.shell." + shell().name().toLowerCase(java.util.Locale.ROOT)),
                number(ammoniaMade)), loop), catalyst, temperature, Sintering.IRON_K);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("loop", MixtureNbt.write(loop));
        tag.putDouble("temperature", temperature);
        tag.putInt("attacked", attackedSeconds);
        tag.putDouble("made", ammoniaMade);
        writeStack(tag, "catalyst", catalyst, registries);
        writeStack(tag, "liner", liner, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loop = MixtureNbt.read(tag.getCompound("loop"));
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        attackedSeconds = tag.getInt("attacked");
        ammoniaMade = tag.getDouble("made");
        catalyst = readStack(tag, "catalyst", registries);
        liner = readStack(tag, "liner", registries);
    }

    @Override
    public boolean hasCatalyst() {
        return !catalyst.isEmpty();
    }

    // ---- 测点

    @Override
    public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
        return java.util.Set.of(com.trtr.measure.Quantity.TEMPERATURE, com.trtr.measure.Quantity.PRESSURE);
    }

    @Override
    public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
        return switch (quantity) {
            case TEMPERATURE -> temperature;
            case PRESSURE -> com.trtr.measure.Quantity.ATM_KPA * Math.max(0, pressureAtm() - 1);
            default -> Double.NaN;
        };
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return temperature;
    }

    @Override
    public void holdK(double kelvin) {
        temperature = kelvin;
    }

    @Override
    public double keptEachSecond() {
        return 1 - SynGas.REACTOR_LOSS / SynGas.REACTOR_KJ_PER_K;
    }
}
