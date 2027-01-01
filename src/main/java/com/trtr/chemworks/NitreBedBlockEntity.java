package com.trtr.chemworks;

import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.FluidModule;
import com.trtr.life.LifeModule;
import com.trtr.life.PlantFood;
import com.trtr.lime.FurnaceStation;
import com.trtr.lime.LimeModule;
import com.trtr.process.NitreRules;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 硝田（docs/013 M3 支线）：2 粪 + 1 石灰 + 1 草木灰堆进床里，沤 3 个游戏日成硝土。
 * 只记装满的时刻（惰性求值），空手一挖出 4 块硝土。
 */
public class NitreBedBlockEntity extends net.minecraft.world.level.block.entity.BlockEntity
        implements FurnaceStation, DeviceBlock.Steppable, com.trtr.fluid.ItemPort.Device {
    private int manure;
    /** 投进来的粪里有什么；拆了床，粪照原样还。 */
    private Nutrients dung = Nutrients.NONE;
    private int lime;
    private int ash;
    private long chargedAt = Long.MIN_VALUE;
    /** 熟了被漏斗吸走时拆成的零头。 */
    private int pendingDirt;

    public NitreBedBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.NITRE_BED_ENTITY.get(), pos, state);
    }

    private boolean charged() {
        return chargedAt != Long.MIN_VALUE;
    }

    public boolean ripe() {
        return charged() && level != null && NitreRules.ripe(chargedAt, level.getGameTime());
    }

    /** 测试：把装料时刻拨早。 */
    public void advance(long ticks) {
        if (charged()) {
            chargedAt -= ticks;
        }
    }

    private static boolean isManure(ItemStack stack) {
        return stack.is(LifeModule.MANURE.get());
    }

    private static boolean isLime(ItemStack stack) {
        return stack.is(LimeModule.SLAKED_LIME.get()) || stack.is(LifeModule.AGRICULTURAL_LIME.get());
    }

    private static boolean isAsh(ItemStack stack) {
        return stack.is(LimeModule.WOOD_ASH.get()) || stack.is(FluidModule.HEARTH_ASH.get());
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return isManure(stack) || isLime(stack) || isAsh(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (charged()) {
            return false;
        }
        if (isManure(stack) && manure < NitreRules.MANURE_ITEMS) {
            manure++;
            dung = dung.plus(PlantFood.of(stack));
        } else if (isLime(stack) && lime < NitreRules.LIME_ITEMS) {
            lime++;
        } else if (isAsh(stack) && ash < NitreRules.ASH_ITEMS) {
            ash++;
        } else {
            return false;
        }
        stack.consume(1, player);
        if (manure >= NitreRules.MANURE_ITEMS && lime >= NitreRules.LIME_ITEMS && ash >= NitreRules.ASH_ITEMS && level != null) {
            chargedAt = level.getGameTime();
        }
        setChanged();
        return true;
    }

    @Override
    public void useEmpty(Player player) {
        if (!ripe()) {
            return;
        }
        KnappingMenu.give(player, new ItemStack(ChemWorksModule.NITRE_DIRT.get(), NitreRules.DIRT_PER_BED));
        manure = 0;
        dung = Nutrients.NONE;
        lime = 0;
        ash = 0;
        chargedAt = Long.MIN_VALUE;
        setChanged();
    }

    @Override
    public void stepSecond() {
        // 熟成只看时间戳，不需要步进。
    }

    /** 漏斗口：投粪、石灰、草木灰，熟了从下面接硝土。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (charged()) return false;
        boolean fits = isManure(one) ? manure < NitreRules.MANURE_ITEMS
                : isLime(one) ? lime < NitreRules.LIME_ITEMS
                : isAsh(one) && ash < NitreRules.ASH_ITEMS;
        if (!fits) return false;
        if (!simulate) {
            if (isManure(one)) {
                manure++;
                dung = dung.plus(PlantFood.of(one));
            } else if (isLime(one)) lime++;
            else ash++;
            if (manure >= NitreRules.MANURE_ITEMS && lime >= NitreRules.LIME_ITEMS && ash >= NitreRules.ASH_ITEMS && level != null) {
                chargedAt = level.getGameTime();
            }
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (pendingDirt == 0 && ripe()) {
            if (simulate) return new ItemStack(ChemWorksModule.NITRE_DIRT.get(), Math.min(max, NitreRules.DIRT_PER_BED));
            pendingDirt = NitreRules.DIRT_PER_BED;
            manure = 0;
            dung = Nutrients.NONE;
            lime = 0;
            ash = 0;
            chargedAt = Long.MIN_VALUE;
        }
        if (pendingDirt <= 0) return ItemStack.EMPTY;
        int taken = Math.min(max, pendingDirt);
        if (!simulate) {
            pendingDirt -= taken;
            setChanged();
        }
        return new ItemStack(ChemWorksModule.NITRE_DIRT.get(), taken);
    }

    @Override
    public Component status() {
        if (!charged()) {
            return Component.translatable("message.trtr.nitre_bed.charging", manure, NitreRules.MANURE_ITEMS,
                    lime, NitreRules.LIME_ITEMS, ash, NitreRules.ASH_ITEMS);
        }
        if (ripe()) {
            return Component.translatable("message.trtr.nitre_bed.ripe");
        }
        long seconds = level == null ? 0 : NitreRules.ticksLeft(chargedAt, level.getGameTime()) / 20;
        return Component.translatable("message.trtr.nitre_bed.ripening", seconds);
    }

    @Override
    public void dropContents() {
        if (level == null) {
            return;
        }
        if (ripe()) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    new ItemStack(ChemWorksModule.NITRE_DIRT.get(), NitreRules.DIRT_PER_BED));
        } else if (manure > 0) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    PlantFood.dung(dung.times(1.0 / manure), manure));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("manure", manure);
        tag.putDouble("dung_p", dung.p());
        tag.putDouble("dung_k", dung.k());
        tag.putInt("lime", lime);
        tag.putInt("ash", ash);
        tag.putLong("charged_at", chargedAt);
        tag.putInt("pending_dirt", pendingDirt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        manure = tag.getInt("manure");
        Nutrients plain = PlantMatter.DUNG.times(manure); // beds filled before dung had a composition
        dung = new Nutrients(plain.n(), tag.contains("dung_p") ? tag.getDouble("dung_p") : plain.p(), tag.contains("dung_k") ? tag.getDouble("dung_k") : plain.k());
        lime = tag.getInt("lime");
        ash = tag.getInt("ash");
        chargedAt = tag.contains("charged_at") ? tag.getLong("charged_at") : Long.MIN_VALUE;
        pendingDirt = tag.getInt("pending_dirt");
    }

    /** 外观：0 空，1 在装料，2 料齐了。 */
    public int shownFill() {
        return charged() ? 2 : manure + lime + ash > 0 ? 1 : 0;
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
