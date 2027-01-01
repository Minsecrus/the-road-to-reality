package com.trtr.clay;

import java.util.List;
import java.util.function.Supplier;

import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.FluidModule;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.ClayBody;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 陶轮（docs/055 第 50 条）：下面一只重轮，脚一蹬转好一阵，也能接作坊的轴。轮上拉出来的壁薄而匀：省泥，干得快，不容易裂；
 * 可是泥要肥，掺料一多就撕开，大缸也拉不动。同一种器形一只接一只地拉，不用再挑。
 */
public class PottersWheelBlockEntity extends MechanicalBlockEntity {
    /** 轮上拉的一种器形：坯，用几份泥，一次几件。手捏的配方里同样的坯多用一两份泥。 */
    public record Pot(Supplier<Item> raw, int clay, int count) {}

    public static final List<Pot> POTS = List.of(new Pot(BronzeModule.RAW_JAR, 2, 1), new Pot(LimeModule.RAW_CROCK, 2, 1), new Pot(LifeModule.RAW_CLAY_POT, 3, 1),
            new Pot(LifeModule.RAW_STEAMER, 3, 1), new Pot(TRTRItems.RAW_CRUCIBLE, 2, 1), new Pot(FluidModule.RAW_CERAMIC_PIPE, 2, 2));
    /** 拉一件多少秒；熟手一两分钟一只，照别的手工活压缩。 */
    public static final double SECONDS = 6;
    /** 重轮蹬一脚转多少秒。 */
    public static final int KICK_SECONDS = 5;
    /** 拉坯的手劲加上轴承，不到一百瓦。 */
    private static final double WATTS = 60;

    private ItemStack clay = ItemStack.EMPTY;
    private ItemStack made = ItemStack.EMPTY;
    private int chosen;
    private double progress;
    private long spinsUntil = Long.MIN_VALUE;

    public PottersWheelBlockEntity(BlockPos pos, BlockState state) {
        super(ClayModule.WHEEL_ENTITY.get(), pos, state);
    }

    public Pot pot() {
        return POTS.get(chosen);
    }

    public ItemStack clay() {
        return clay;
    }

    public ItemStack made() {
        return made;
    }

    public void choose(int pot) {
        chosen = Math.floorMod(pot, POTS.size());
        progress = 0;
        setChanged();
    }

    private ItemStack thrown() {
        ItemStack raw = new ItemStack(pot().raw().get(), pot().count());
        return Clays.freshlyMade(Clays.with(raw, Clays.body(clay).withWall(ClayBody.Wall.THROWN)));
    }

    /** 这一摞还接不接得上：料性一样的才摞在一起。 */
    private boolean canWork() {
        if (clay.getCount() < pot().clay() || !Clays.body(clay).throwable()) return false;
        if (made.isEmpty()) return true;
        ItemStack next = thrown();
        return made.is(next.getItem()) && Clays.body(made).equals(Clays.body(next)) && made.getCount() + next.getCount() <= made.getMaxStackSize();
    }

    @Override
    public double ratedSpeed() {
        return Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return canWork() ? WATTS : 0;
    }

    private boolean kicked() {
        return level != null && level.getGameTime() <= spinsUntil;
    }

    /** 蹬一脚。 */
    public void kick() {
        spinsUntil = level.getGameTime() + 20L * KICK_SECONDS;
        level.playSound(null, worldPosition, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.3F, 0.6F);
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return canWork() && (ratio > 0 || kicked()); // the running model has a pot on the wheel
    }

    @Override
    protected void work(double ratio) {
        double speed = Math.max(ratio, kicked() ? 1 : 0);
        if (speed <= 0 || !canWork()) return;
        double[] step = MechanicalPower.advance(progress, speed, SECONDS);
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            ItemStack raw = thrown();
            Clays.startDrying(raw, level, worldPosition);
            clay.shrink(pot().clay());
            if (made.isEmpty()) made = raw; else made.grow(raw.getCount()); // dries with the first of them: a minute either way
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, SoundEvents.MUD_STEP, SoundSource.BLOCKS, 0.4F, 1.3F);
        setChanged();
    }

    /** 放泥，返回收下几份；料性不同的不往一起放。 */
    public int insert(ItemStack stack) {
        if (!stack.is(TRTRItems.TEMPERED_CLAY.get()) || !clay.isEmpty() && !ItemStack.isSameItemSameComponents(clay, stack)) return 0;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - clay.getCount());
        if (moved <= 0) return 0;
        if (clay.isEmpty()) clay = stack.copyWithCount(moved); else clay.grow(moved);
        stack.shrink(moved);
        setChanged();
        return moved;
    }

    public ItemStack takeMade() {
        ItemStack taken = made;
        made = ItemStack.EMPTY;
        setChanged();
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(TRTRItems.TEMPERED_CLAY.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!Clays.body(held).throwable()) {
            player.displayClientMessage(Component.translatable("message.trtr.potters_wheel.lean"), true);
            return;
        }
        insert(held);
        player.displayClientMessage(wheelStatus(), true);
    }

    /** 空手：取坯，没有就蹬一脚，泥不够了取回剩泥；潜行换一种器形。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            choose(chosen + 1);
        } else if (!made.isEmpty()) {
            KnappingMenu.give(player, takeMade());
            if (canWork()) kick();
        } else if (canWork()) {
            kick();
        } else if (!clay.isEmpty()) {
            KnappingMenu.give(player, clay);
            clay = ItemStack.EMPTY;
            setChanged();
        }
        player.displayClientMessage(wheelStatus(), true);
    }

    public Component wheelStatus() {
        return Component.translatable("message.trtr.potters_wheel.status", pot().raw().get().getDescription(), pot().clay(), clay.getCount(), made.getCount());
    }

    @Override
    public void dropContents() {
        drop(clay);
        drop(made);
        clay = made = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!clay.isEmpty()) tag.put("clay", clay.save(registries));
        if (!made.isEmpty()) tag.put("made", made.save(registries));
        tag.putInt("pot", chosen);
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        clay = ItemStack.parseOptional(registries, tag.getCompound("clay"));
        made = ItemStack.parseOptional(registries, tag.getCompound("made"));
        chosen = Math.floorMod(tag.getInt("pot"), POTS.size());
        progress = tag.getDouble("progress");
    }
}
