package com.trtr.lime;

import com.trtr.crafting.KnappingMenu;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceParams;
import com.trtr.process.GlassRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 退火窑（docs/013 玻璃）：单方块，通用炉窑模型的固定参数特例。火膛小、窑室大，最高只到 900 K；
 * 制品在 800 K 以上保温 60 秒即退火。圆筒在这里摊平成窗玻璃。
 */
public class AnnealingOvenBlockEntity extends FurnaceBlockEntity implements FurnaceStation {
    public static final int SLOTS = 8;
    public static final int SLOT_LIMIT = 16;
    public static final double MAX_K = 900;
    public static final FurnaceParams PARAMS = FurnaceParams.builder().maxTarget(MAX_K).build();

    private static final com.trtr.process.WareFiring.Wares<ItemStack> ANNEALING = new com.trtr.process.WareFiring.Wares<>() {
        @Override
        public ItemStack fired(ItemStack glass, double kelvin, boolean smothered) {
            return GlassRules.annealing(kelvin) && Glassware.unannealed(glass) ? Glassware.annealed(glass) : null;
        }

        @Override
        public int soakSeconds(ItemStack glass) {
            return GlassRules.ANNEAL_SECONDS;
        }

        @Override
        public boolean finished(ItemStack glass, boolean smothered) {
            return !Glassware.unannealed(glass);
        }

        @Override
        public boolean same(ItemStack a, ItemStack b) {
            return ItemStack.matches(a, b);
        }
    };

    private final WareSlots ware = new WareSlots(SLOTS, SLOT_LIMIT);

    public AnnealingOvenBlockEntity(BlockPos pos, BlockState state) {
        super(LimeModule.ANNEALING_OVEN_ENTITY.get(), pos, state);
    }

    @Override
    public FurnaceParams params() {
        return PARAMS;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return ware.heatLoad();
    }

    @Override
    protected void process() {
        ware.step(furnace, slot -> 0, false, ANNEALING, (before, after) -> {});
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return Glassware.unannealed(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        boolean moved = ware.insert(stack, SLOTS) > 0;
        if (moved) setChanged();
        return moved;
    }

    public ItemStack takeOut() {
        setChanged();
        return ware.takeOut(stack -> !Glassware.unannealed(stack));
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack taken = takeOut();
        if (!taken.isEmpty()) {
            KnappingMenu.give(player, taken);
        }
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.kiln_status", fireColorText(), fuelCount(), ware.count());
    }

    @Override
    public void dropContents() {
        ware.removeAll().forEach(this::drop);
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ware.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ware.load(tag, registries);
    }
}
