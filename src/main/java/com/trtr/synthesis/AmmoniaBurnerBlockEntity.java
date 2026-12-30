package com.trtr.synthesis;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.GasReceiver;
import com.trtr.process.NitricPlant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 氨氧化炉（docs/014 奥斯特瓦尔德法）。装铂网、打火点着；氨气进来与空气一起穿过红热的铂网成 NO，
 * 出炉即成 NO2，从出口那一面送去洗涤塔吸收成硝酸。断氨 10 秒铂网就凉了，要重新点。没点着时氨原样穿过。
 */
public class AmmoniaBurnerBlockEntity extends SynthesisBlockEntity implements GasReceiver, com.trtr.fluid.ItemPort.Device {
    private Mixture buffer = Mixture.empty(Heat.AMBIENT_K);
    private ItemStack gauze = ItemStack.EMPTY;
    private boolean lit;
    private int starved;

    public AmmoniaBurnerBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.BURNER_ENTITY.get(), pos, state);
    }

    public boolean isLit() {
        return lit;
    }

    public double gauzeLeft() {
        return gauze.isEmpty() ? 0 : SynthesisModule.activity(gauze);
    }

    /** 铂网在位且还有铂。 */
    public boolean gauzeOk() {
        return gauzeLeft() > 0;
    }

    public boolean install(ItemStack stack) {
        if (!gauze.isEmpty() || !stack.is(SynthesisModule.PLATINUM_GAUZE.get())) {
            return false;
        }
        gauze = stack.copyWithCount(1);
        setChanged();
        return true;
    }

    public boolean ignite() {
        if (lit || gauze.isEmpty()) {
            return false;
        }
        lit = true;
        starved = 0;
        setChanged();
        return true;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        if (GasRouting.busy(this)) {
            return gas;
        }
        Mixture[] result = accept(buffer, gas, BUFFER_MOL);
        buffer = result[0];
        setChanged();
        return result[1];
    }

    @Override
    protected boolean showsRunning() {
        return lit;
    }

    @Override
    public void stepSecond() {
        if (!lit || gauze.isEmpty()) {
            Mixture[] through = split(buffer, 10);
            buffer = through[1];
            send(through[0]);
            return;
        }
        // draw only as much gas as carries the ammonia the gauze can burn in a second
        double ammonia = buffer.amountOf(FluidSubstances.AMMONIA);
        double share = ammonia <= NitricPlant.BURN_MOL ? 1 : NitricPlant.BURN_MOL / ammonia;
        Mixture[] parts = split(buffer, buffer.totalMoles() * share);
        buffer = parts[1];
        Mixture batch = parts[0];
        if (batch.amountOf(FluidSubstances.AMMONIA) <= 1e-9) {
            if (++starved >= NitricPlant.FLAME_OUT_SECONDS) {
                lit = false;
            }
            send(batch);
            return;
        }
        starved = 0;
        NitricPlant.Burn burn = NitricPlant.burn(batch, gauzeLeft());
        SynthesisModule.setActivity(gauze, burn.gauze());
        send(burn.out());
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(SynthesisModule.PLATINUM_GAUZE.get()) || held.is(Items.FLINT_AND_STEEL);
    }

    /** 漏斗口（docs/014）：投新铂网，磨尽的旧网从下面接走。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!one.is(SynthesisModule.PLATINUM_GAUZE.get()) || !gauze.isEmpty()) return false;
        if (!simulate) install(one);
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (gauze.isEmpty() || gauzeOk()) return ItemStack.EMPTY;
        ItemStack worn = gauze.copy();
        if (!simulate) {
            gauze = ItemStack.EMPTY;
            lit = false;
            setChanged();
        }
        return worn;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(Items.FLINT_AND_STEEL)) {
            if (ignite()) {
                held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                sound(SoundEvents.FLINTANDSTEEL_USE, 1.0F);
            }
        } else if (install(held)) {
            held.consume(1, player);
            sound(SoundEvents.CHAIN_PLACE, 1.2F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !gauze.isEmpty()) {
            give(player, gauze);
            gauze = ItemStack.EMPTY;
            lit = false;
        }
        super.useEmpty(player);
    }

    @Override
    public void dropContents() {
        drop(gauze);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.ammonia_burner",
                Component.translatable(lit ? "message.trtr.lit" : "message.trtr.unlit"),
                String.format(java.util.Locale.ROOT, "%.2f", gauzeLeft() * 100));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("buffer", MixtureNbt.write(buffer));
        tag.putBoolean("lit", lit);
        tag.putInt("starved", starved);
        writeStack(tag, "gauze", gauze, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer = MixtureNbt.read(tag.getCompound("buffer"));
        lit = tag.getBoolean("lit");
        starved = tag.getInt("starved");
        gauze = readStack(tag, "gauze", registries);
    }
}
