package com.trtr.vacuum;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.ItemPort;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.synthesis.GasRouting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 旋锻拉丝机：烧结条在煤气火焰里烧红，先进旋锻的四块小锤，每分钟上万下打成细杆，再一道一道穿过钻石拉模。
 * 钨在四百度以下是脆的，凉着一打就碎；打到够细、晶粒拉成了纤维，凉了反而弯得动——这就是 Coolidge 花了四年的发现。
 * 机器自己看火：煤气没了就停下等着。
 */
public class SwagingMachineBlockEntity extends MechanicalBlockEntity implements GasReceiver, ItemPort.Device {
    public static final double WATTS = 3_000;
    public static final int SECONDS = 60;
    /** 一根 5 mol 的条拉出的丝，卷。为玩法取的：真的一根条够做几万只灯。 */
    public static final int COILS = 16;
    public static final double FLAME_MOL_PER_SECOND = 0.1;
    private static final double GAS_CAPACITY = 20;

    private ItemStack bar = ItemStack.EMPTY;
    private ItemStack done = ItemStack.EMPTY;
    private ItemStack die = ItemStack.EMPTY;
    private double flame;
    private double progress;

    public SwagingMachineBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.SWAGING_MACHINE_ENTITY.get(), pos, state);
    }

    public ItemStack bar() { return bar; }
    public ItemStack done() { return done; }

    private boolean ready() {
        return !bar.isEmpty() && !die.isEmpty() && flame >= FLAME_MOL_PER_SECOND
                && (done.isEmpty() || done.getCount() + COILS <= done.getMaxStackSize() && ItemStack.isSameItemSameComponents(done, wire()));
    }

    private ItemStack wire() {
        return Compositions.with(VacuumModule.FINE_WIRE.get(), Compositions.of(bar).scaled(1.0 / COILS));
    }

    @Override
    public double demandWatts() {
        return ready() ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && ready();
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !ready()) return;
        flame -= FLAME_MOL_PER_SECOND;
        progress += ratio / SECONDS;
        if (progress >= 1) {
            progress = 0;
            ItemStack made = wire().copyWithCount(COILS);
            if (done.isEmpty()) done = made;
            else done.grow(COILS);
            bar = ItemStack.EMPTY;
            // The die wears with every pass; a diamond lasts for many bars.
            die.setDamageValue(die.getDamageValue() + 1);
            if (die.getDamageValue() >= die.getMaxDamage()) die = ItemStack.EMPTY;
            level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8F, 1.5F);
        }
        setChanged();
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double fuel = VacuumChemistry.fuel(gas), room = GAS_CAPACITY - flame;
        if (GasRouting.busy(this) || fuel < 0.4 * gas.totalMoles() || fuel <= 0 || room <= 1e-6) return gas;
        double part = Math.min(1, room / fuel);
        flame += fuel * part;
        setChanged();
        return gas.scaled(1 - part);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        boolean isDie = one.is(VacuumModule.DIAMOND_DIE.get());
        if (isDie ? !die.isEmpty() : !one.is(VacuumModule.SINTERED_BAR.get()) || !bar.isEmpty()) return false;
        if (!simulate) {
            if (isDie) die = one.copyWithCount(1);
            else bar = one.copyWithCount(1);
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (done.isEmpty() || max < 1) return ItemStack.EMPTY;
        ItemStack taken = done.copyWithCount(Math.min(max, done.getCount()));
        if (!simulate) {
            done.shrink(taken.getCount());
            if (done.isEmpty()) done = ItemStack.EMPTY;
            setChanged();
        }
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(VacuumModule.DIAMOND_DIE.get()) || held.is(VacuumModule.SINTERED_BAR.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (insertItem(held, false)) held.consume(1, player);
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack taken = extractItem(64, false);
        if (!taken.isEmpty()) KnappingMenu.give(player, taken);
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        Component text = die.isEmpty() ? Component.translatable("message.trtr.swaging.no_die")
                : flame < FLAME_MOL_PER_SECOND ? Component.translatable("message.trtr.swaging.no_gas")
                : bar.isEmpty() ? Component.translatable("message.trtr.swaging.empty", done.getCount())
                : Component.translatable("message.trtr.swaging.running", Math.round(progress * 100), done.getCount());
        return text.copy().append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        drop(bar);
        drop(done);
        drop(die);
        bar = done = die = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!bar.isEmpty()) tag.put("bar", bar.save(registries));
        if (!done.isEmpty()) tag.put("done", done.save(registries));
        if (!die.isEmpty()) tag.put("die", die.save(registries));
        tag.putDouble("flame", flame);
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bar = ItemStack.parseOptional(registries, tag.getCompound("bar"));
        done = ItemStack.parseOptional(registries, tag.getCompound("done"));
        die = ItemStack.parseOptional(registries, tag.getCompound("die"));
        flame = tag.getDouble("flame");
        progress = tag.getDouble("progress");
    }
}
