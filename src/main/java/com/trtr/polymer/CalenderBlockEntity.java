package com.trtr.polymer;

import java.util.Locale;

import com.trtr.fluid.ItemPort;
import com.trtr.haulage.Carried;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.PolymerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 压延机（docs/046）：一叠铁辊。生胶块轧成胶片；胶片贴着布再过一道就是胶布——
 * 雨衣、传动带、帘布层都从这里出。轴带动；辊子是冷的也轧得动生胶。
 */
public class CalenderBlockEntity extends MechanicalBlockEntity implements ItemPort.Device {
    public static final int CAP = 16;

    private int coagulum;
    private int sheets;
    private int cloth;
    private ItemStack out = ItemStack.EMPTY;
    private double progress;

    public CalenderBlockEntity(BlockPos pos, BlockState state) {
        super(PolymerModule.CALENDER_ENTITY.get(), pos, state);
    }

    private static boolean isSheetStock(ItemStack held) {
        return held.is(PolymerModule.RUBBER_SHEET.get()) || held.is(PolymerModule.BUNA_RUBBER.get());
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(PolymerModule.RUBBER_COAGULUM.get()) || isSheetStock(held)
                || held.is(com.trtr.life.LifeModule.CLOTH.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!insertItem(held.copyWithCount(1), false)) {
            player.displayClientMessage(status(), true);
            return;
        }
        if (!player.hasInfiniteMaterials()) held.shrink(1);
        player.displayClientMessage(status(), true);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (one.is(PolymerModule.RUBBER_COAGULUM.get())) {
            if (coagulum >= CAP) return false;
            if (!simulate) coagulum++;
        } else if (isSheetStock(one)) {
            if (sheets >= CAP) return false;
            if (!simulate) sheets++;
        } else if (one.is(com.trtr.life.LifeModule.CLOTH.get())) {
            if (cloth >= CAP) return false;
            if (!simulate) cloth++;
        } else {
            return false;
        }
        if (!simulate) setChanged();
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (out.isEmpty()) return ItemStack.EMPTY;
        ItemStack taken = out.copyWithCount(Math.min(max, out.getCount()));
        if (!simulate) {
            out.shrink(taken.getCount());
            setChanged();
        }
        return taken;
    }

    private boolean canWork() {
        if (!out.isEmpty() && out.getCount() >= out.getMaxStackSize()) return false;
        return coagulum > 0 || (sheets > 0 && cloth > 0);
    }

    @Override
    public double demandWatts() {
        return canWork() ? PolymerRules.CALENDER_WATTS : 0;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !canWork()) {
            progress = 0;
            return;
        }
        progress += ratio;
        if (progress < PolymerRules.CALENDER_SECONDS) {
            setChanged();
            return;
        }
        progress = 0;
        // 先把生胶轧成片——帘布要等有片有布
        if (coagulum > 0) {
            coagulum--;
            give(new ItemStack(PolymerModule.RUBBER_SHEET.get()));
        } else {
            sheets--;
            cloth--;
            give(new ItemStack(PolymerModule.RUBBERISED_FABRIC.get()));
        }
        setChanged();
    }

    private void give(ItemStack made) {
        if (out.isEmpty()) {
            out = made;
        } else if (ItemStack.isSameItemSameComponents(out, made)) {
            out.grow(made.getCount());
        } else {
            drop(made);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (!out.isEmpty()) {
            Carried.give(player, extractItem(64, false));
            return;
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.calender", coagulum, sheets, cloth,
                String.format(Locale.ROOT, "%.0f", progress)).append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        drop(out);
        for (int i = 0; i < coagulum; i++) drop(new ItemStack(PolymerModule.RUBBER_COAGULUM.get()));
        for (int i = 0; i < sheets; i++) drop(new ItemStack(PolymerModule.RUBBER_SHEET.get()));
        for (int i = 0; i < cloth; i++) drop(new ItemStack(com.trtr.life.LifeModule.CLOTH.get()));
        out = ItemStack.EMPTY;
        coagulum = sheets = cloth = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("coagulum", coagulum);
        tag.putInt("sheets", sheets);
        tag.putInt("cloth", cloth);
        tag.putDouble("progress", progress);
        if (!out.isEmpty()) tag.put("out", out.save(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        coagulum = tag.getInt("coagulum");
        sheets = tag.getInt("sheets");
        cloth = tag.getInt("cloth");
        progress = tag.getDouble("progress");
        out = tag.contains("out") ? ItemStack.parse(registries, tag.getCompound("out")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
    }
}
