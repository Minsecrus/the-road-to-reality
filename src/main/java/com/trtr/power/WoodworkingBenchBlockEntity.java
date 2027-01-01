package com.trtr.power;

import java.util.List;
import com.trtr.crafting.KnappingMenu;
import com.trtr.storage.Nearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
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

    // ---- 工具：挂在台子上的三件（锯、刨、凿），做一件各磨损一点

    private final java.util.Map<String, ItemStack> rack = new java.util.LinkedHashMap<>();

    /** 台子上挂着的某种工具；没有返回空物品。 */
    public ItemStack tool(String kind) {
        return rack.getOrDefault(kind, ItemStack.EMPTY);
    }

    /** 把一件工具挂到台子上；不是木工工具，或这一种已经挂着，返回 false。 */
    public boolean hang(ItemStack stack) {
        String kind = WoodworkingRecipes.toolKind(stack);
        if (kind == null || !tool(kind).isEmpty()) return false;
        rack.put(kind, stack.copyWithCount(1));
        stack.shrink(1);
        setChanged();
        return true;
    }

    /** 取下全部工具。 */
    public List<ItemStack> takeTools() {
        List<ItemStack> tools = new java.util.ArrayList<>(rack.values());
        rack.clear();
        setChanged();
        return tools;
    }

    private static ItemStack carried(Container items, String kind) {
        for (int slot = 0; slot < items.getContainerSize(); slot++) {
            ItemStack stack = items.getItem(slot);
            if (stack.is(WoodworkingRecipes.toolTag(kind))) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** 当前样板还缺哪一种工具（台子上和身上都没有）；不缺返回 null。 */
    public String missingTool(Player player) {
        for (String kind : recipe().tools()) {
            if (tool(kind).isEmpty() && carried(Nearby.of(player, worldPosition), kind).isEmpty()) return kind;
        }
        return null;
    }

    private void wear(Player player) {
        Container items = Nearby.of(player, worldPosition);
        for (String kind : recipe().tools()) {
            ItemStack onRack = tool(kind);
            ItemStack used = onRack.isEmpty() ? carried(items, kind) : onRack;
            if (used.isEmpty() || !used.isDamageableItem()) continue;
            used.setDamageValue(used.getDamageValue() + 1);
            if (used.getDamageValue() >= used.getMaxDamage()) {
                if (!onRack.isEmpty()) rack.remove(kind);
                else used.shrink(1);
                level.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        }
        items.setChanged();
        setChanged();
    }

    /** 按当前样板做一件，材料从玩家背包里扣。 */
    public boolean craft(Player player) {
        String lacking = missingTool(player);
        if (lacking != null) {
            player.displayClientMessage(Component.translatable("message.trtr.woodworking_needs_tool",
                    Component.translatable("message.trtr.woodworking_tool." + lacking)), true);
            return false;
        }
        ItemStack made = recipe().craft(Nearby.of(player, worldPosition));
        if (made.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.woodworking_missing", describe()), true);
            return false;
        }
        wear(player);
        KnappingMenu.give(player, made);
        level.playSound(null, worldPosition, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.8F, 1.0F);
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("selected", selected);
        CompoundTag tools = new CompoundTag();
        rack.forEach((kind, stack) -> {
            if (!stack.isEmpty()) tools.put(kind, stack.save(registries));
        });
        tag.put("tools", tools);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        selected = tag.getString("selected");
        rack.clear();
        CompoundTag tools = tag.getCompound("tools");
        for (String kind : tools.getAllKeys()) {
            ItemStack stack = ItemStack.parseOptional(registries, tools.getCompound(kind));
            if (!stack.isEmpty()) rack.put(kind, stack);
        }
    }
}
