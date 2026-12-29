package com.trtr.lime;

import com.trtr.chem.Mixture;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.KilnRules;
import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 窑膛：自由砌筑窑的核心（docs/013 石灰、耐火材料、釉）。砖砌的竖井或封闭窑室都可以，
 * 内膛越高抽风越强；石灰窑、烧耐火砖和炻器的大窑是同一个东西。
 * 每格内膛 3 个格位、每格位 16 件；石灰岩保温 60 秒成生石灰，其余物品走陶窑的规则（30 秒）。
 */
public class KilnHearthBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation {
    public static final int MAX_SLOTS = 27;
    public static final int SLOTS_PER_CELL = 3;
    public static final int SLOT_LIMIT = 16;
    private static final double[] PROBES_K = {1300, 1500, 1850};

    private final WareSlots ware = new WareSlots(MAX_SLOTS, SLOT_LIMIT);
    private int ash;

    public KilnHearthBlockEntity(BlockPos pos, BlockState state) {
        super(LimeModule.KILN_HEARTH_ENTITY.get(), pos, state);
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.shaft();
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.blast(true).air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL).build();
    }

    public int slots() {
        MasonryScan current = scan();
        return current != null && current.valid() ? Math.min(MAX_SLOTS, current.volume() * SLOTS_PER_CELL) : 0;
    }

    @Override
    protected void onRescan(MasonryScan scan) {
        ware.removeBeyond(scan.valid() ? Math.min(MAX_SLOTS, scan.volume() * SLOTS_PER_CELL) : 0).forEach(this::drop);
    }

    /** 该窑温下保温后会变成什么；没有变化返回 null。 */
    public static ItemStack result(ItemStack stack, double temperatureK) {
        Mixture stone = LimeModule.stoneOf(stack);
        if (stone != null) {
            return switch (LimeRules.product(stone, temperatureK)) {
                case QUICKLIME -> new ItemStack(LimeModule.QUICKLIME.get(), stack.getCount());
                case HYDRAULIC_LIME -> new ItemStack(LimeModule.HYDRAULIC_LIME.get(), stack.getCount());
                default -> null;
            };
        }
        return KilnRecipes.result(stack, temperatureK);
    }

    public static int soakSeconds(ItemStack stack) {
        return LimeModule.stoneOf(stack) != null ? LimeRules.CALCINE_SECONDS : KilnRules.SOAK_SECONDS;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return LimeModule.stoneOf(stack) != null || KilnRecipes.accepts(stack);
    }

    @Override
    protected void process() {
        double temperature = furnace.temperature();
        ware.step(stack -> result(stack, temperature), KilnHearthBlockEntity::soakSeconds);
        while (furnace.burntCount(FurnaceFuel.FIREWOOD) >= LimeRules.FIREWOOD_PER_ASH) {
            furnace.takeBurnt(FurnaceFuel.FIREWOOD, LimeRules.FIREWOOD_PER_ASH);
            ash++;
        }
        furnace.takeBurnt(FurnaceFuel.CHARCOAL, Integer.MAX_VALUE);
    }

    public int insert(ItemStack stack) {
        int moved = accepts(stack) ? ware.insert(stack, slots()) : 0;
        if (moved > 0) setChanged();
        return moved;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        return insert(stack) > 0;
    }

    /** 再热也不会变的物品算成品。 */
    public static boolean finished(ItemStack stack) {
        for (double probe : PROBES_K) {
            if (result(stack, probe) != null) return false;
        }
        return true;
    }

    /** 取出一格：先成品，再草木灰，最后是没烧好的。 */
    public ItemStack takeOut() {
        ItemStack taken;
        if (!ware.any(KilnHearthBlockEntity::finished) && ash > 0) {
            taken = new ItemStack(LimeModule.WOOD_ASH.get(), ash);
            ash = 0;
        } else {
            taken = ware.takeOut(KilnHearthBlockEntity::finished);
        }
        setChanged();
        return taken;
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack taken = takeOut();
        if (!taken.isEmpty()) {
            KnappingMenu.give(player, taken);
        }
    }

    public int ash() {
        return ash;
    }

    public boolean isEmpty() {
        return ware.isEmpty();
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.hearth_status", fireColorText(), fuelCount(), ware.count(), structureStatus());
    }

    @Override
    protected void spill() {
        ware.removeAll().forEach(this::drop);
    }

    @Override
    public void dropContents() {
        spill();
        drop(new ItemStack(LimeModule.WOOD_ASH.get(), ash));
        ash = 0;
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ware.save(tag, registries);
        tag.putInt("ash", ash);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ware.load(tag, registries);
        ash = tag.getInt("ash");
    }
}
