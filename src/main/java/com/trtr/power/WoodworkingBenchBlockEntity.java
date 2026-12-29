package com.trtr.power;

import java.util.List;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 木工台：记住当前选中的样板。 */
public class WoodworkingBenchBlockEntity extends BlockEntity {
    private String selected = "";

    public WoodworkingBenchBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.WOODWORKING_BENCH_ENTITY.get(), pos, state);
    }

    public WoodworkingRecipes.Recipe recipe() {
        WoodworkingRecipes.Recipe recipe = WoodworkingRecipes.byId(selected);
        return recipe != null ? recipe : WoodworkingRecipes.all().getFirst();
    }

    public void select(String id) {
        selected = id;
        setChanged();
    }

    public void cycle(int step) {
        List<WoodworkingRecipes.Recipe> all = WoodworkingRecipes.all();
        select(all.get(Math.floorMod(all.indexOf(recipe()) + step, all.size())).id());
    }

    /** "样板：木齿轮 ×1 ← 木板 ×4、木棍 ×1" */
    public Component describe() {
        WoodworkingRecipes.Recipe recipe = recipe();
        ItemStack output = recipe.output().get();
        MutableComponent needs = Component.empty();
        boolean first = true;
        for (WoodworkingRecipes.Input input : recipe.inputs()) {
            if (!first) needs.append(Component.translatable("message.trtr.woodworking_separator"));
            first = false;
            ItemStack[] options = input.ingredient().getItems();
            Component name = options.length == 0 ? Component.literal("?") : options[0].getHoverName();
            needs.append(Component.translatable("message.trtr.woodworking_item", name, input.count()));
        }
        return Component.translatable("message.trtr.woodworking_pattern",
                Component.translatable("message.trtr.woodworking_item", output.getHoverName(), output.getCount()), needs);
    }

    /** 按当前样板做一件，材料从玩家背包里扣。 */
    public boolean craft(Player player) {
        ItemStack made = recipe().craft(player.getInventory());
        if (made.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.woodworking_missing", describe()), true);
            return false;
        }
        KnappingMenu.give(player, made);
        level.playSound(null, worldPosition, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.8F, 1.0F);
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("selected", selected);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        selected = tag.getString("selected");
    }
}
