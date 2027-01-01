package com.trtr.electric;

import com.trtr.fluid.ItemPort;
import com.trtr.haulage.Carried;
import com.trtr.power.MechanicalBlockEntity;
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
 * 汞柱真空泵（斯普伦格泵，docs/014 M4c）：汞一滴一滴落下细玻璃管，把灯泡里的空气夹在两滴之间带走；
 * 轴只管把落下来的汞再提回上面的球里。汞装在泵里，不消耗。没抽气的碳丝灯进去，抽好气封了口的出来。
 */
public class VacuumPumpBlockEntity extends MechanicalBlockEntity implements ItemPort.Device {
    public static final double WATTS = 60;
    public static final double SECONDS_PER_LAMP = 30;
    public static final int CAPACITY = 16;

    /** 抽得了的毛坯 → 抽好封口以后的东西。 */
    private static final java.util.Map<java.util.function.Supplier<? extends net.minecraft.world.item.Item>,
            java.util.function.Supplier<? extends net.minecraft.world.item.Item>> BLANKS = new java.util.LinkedHashMap<>();

    /** 扩展点：别的一抽一封就成的玻璃器（钨丝灯、杜瓦瓶，见 vacuum 模块）。 */
    public static void registerBlank(java.util.function.Supplier<? extends net.minecraft.world.item.Item> blank,
            java.util.function.Supplier<? extends net.minecraft.world.item.Item> product) {
        BLANKS.put(blank, product);
    }

    static {
        registerBlank(ElectricModule.AIR_FILLED_LAMP::asItem, ElectricModule.INCANDESCENT_LAMP::asItem);
    }

    private static net.minecraft.world.item.Item product(net.minecraft.world.item.Item blank) {
        for (var entry : BLANKS.entrySet()) if (entry.getKey().get() == blank) return entry.getValue().get();
        return null;
    }

    /** 这一批抽的是什么；一批只抽一样。 */
    private net.minecraft.world.item.Item blank;

    private net.minecraft.world.item.Item blank() {
        return blank == null ? ElectricModule.AIR_FILLED_LAMP.asItem() : blank;
    }

    private int waiting;
    private int done;
    private double progress;

    public VacuumPumpBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.VACUUM_PUMP_ENTITY.get(), pos, state);
    }

    /** 一圈圈提汞柱，手摇的。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return waiting > 0 && done < CAPACITY ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && demandWatts() > 0;
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || demandWatts() <= 0) return;
        progress += ratio / SECONDS_PER_LAMP;
        if (progress >= 1) {
            progress = 0;
            waiting--;
            done++;
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5F, 1.4F);
        }
        setChanged();
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (product(one.getItem()) == null || waiting >= CAPACITY || waiting + done > 0 && !one.is(blank())) return false;
        if (!simulate) {
            blank = one.getItem();
            waiting++;
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        int taken = Math.min(max, done);
        if (!simulate && taken > 0) {
            done -= taken;
            setChanged();
        }
        return taken <= 0 ? ItemStack.EMPTY : new ItemStack(product(blank()), taken);
    }

    @Override
    public boolean wants(ItemStack held) {
        return product(held.getItem()) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        while (!held.isEmpty() && insertItem(held, false)) held.consume(1, player);
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack lamps = extractItem(CAPACITY, false);
        if (!lamps.isEmpty()) Carried.give(player, lamps);
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.vacuum_pump", waiting, Math.round(progress * 100), done).append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        if (waiting > 0) drop(new ItemStack(blank(), waiting));
        drop(extractItem(CAPACITY, false));
        waiting = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("waiting", waiting);
        tag.putString("blank", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(blank()).toString());
        tag.putInt("done", done);
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        waiting = tag.getInt("waiting");
        blank = tag.contains("blank") ? net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(tag.getString("blank"))) : null;
        done = tag.getInt("done");
        progress = tag.getDouble("progress");
    }
}
