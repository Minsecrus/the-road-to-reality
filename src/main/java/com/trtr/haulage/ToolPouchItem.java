package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.item.HammerItem;
import com.trtr.item.SieveItem;
import com.trtr.forge.TongsItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * 工具袋（docs/053、054 第 05 条）：收各类手工工具（刀、锤、钳、锯、刨、凿、斧、镐等），
 * 只占一个快捷栏位，用 Shift+滚轮或快捷键即可循环切换手里的工具；袋里的工具照常被木工台等设备通过 {@link Carried} 认出并磨损。
 */
public final class ToolPouchItem extends Item {
    public static final int SLOTS = 9;

    public ToolPouchItem(Properties properties) {
        super(properties);
    }

    /** 工具袋只收工具，不收普通物料、背包或另一只工具袋。 */
    public static boolean accepts(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof PackItem || stack.getItem() instanceof ToolPouchItem
                || !stack.canFitInsideContainerItems()) {
            return false;
        }
        return stack.isDamageableItem()
                || stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS)
                || stack.is(ItemTags.HOES) || stack.is(ItemTags.SWORDS)
                || stack.getItem() instanceof HammerItem || stack.getItem() instanceof SieveItem
                || stack.getItem() instanceof TongsItem
                || com.trtr.power.WoodworkingRecipes.toolKind(stack) != null;
    }

    public static NonNullList<ItemStack> readItems(ItemStack pouch) {
        NonNullList<ItemStack> list = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        pouch.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return list;
    }

    public static void writeItems(ItemStack pouch, NonNullList<ItemStack> items) {
        pouch.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        clampActive(pouch, items);
    }

    public static int activeIndex(ItemStack pouch) {
        return Math.clamp(pouch.getOrDefault(HaulageModule.TOOL_POUCH_ACTIVE.get(), 0), 0, SLOTS - 1);
    }

    public static void setActive(ItemStack pouch, int index) {
        pouch.set(HaulageModule.TOOL_POUCH_ACTIVE.get(), Math.clamp(index, 0, SLOTS - 1));
    }

    static void clampActive(ItemStack pouch, NonNullList<ItemStack> items) {
        int active = activeIndex(pouch);
        if (!items.get(active).isEmpty()) return;
        for (int i = 0; i < SLOTS; i++) {
            if (!items.get(i).isEmpty()) {
                setActive(pouch, i);
                return;
            }
        }
        pouch.remove(HaulageModule.TOOL_POUCH_ACTIVE.get());
    }

    /** 袋口露出的那件当前工具；空袋返回空。 */
    public static ItemStack activeTool(ItemStack pouch) {
        NonNullList<ItemStack> items = readItems(pouch);
        ItemStack at = items.get(activeIndex(pouch));
        if (!at.isEmpty()) return at;
        for (ItemStack stack : items) if (!stack.isEmpty()) return stack;
        return ItemStack.EMPTY;
    }

    /** 袋口露出哪一类柄：0 空袋，0.25 刀/剑，0.5 斧/锄，0.75 镐/铲，1.0 锤/钳/其他。 */
    public static float handleModel(ItemStack pouch) {
        ItemStack tool = activeTool(pouch);
        if (tool.isEmpty()) return 0.0F;
        if (tool.getItem() instanceof SwordItem || TRTRItems.isKnife(tool)) return 0.25F;
        if (tool.getItem() instanceof AxeItem || tool.getItem() instanceof HoeItem) return 0.50F;
        if (tool.getItem() instanceof PickaxeItem || tool.getItem() instanceof ShovelItem) return 0.75F;
        return 1.0F;
    }

    /**
     * 滚轮或快捷键切换工具（服务端）：
     * <ul>
     * <li>手里正拿着工具袋：把当前露出的工具顺/逆时针换下一件，方便随后抽出。</li>
     * <li>手里拿着工具或空手、身上（物品栏或背着的包）带着工具袋：把主手工具收进袋里，把袋里下一件工具直接换进当前快捷栏位。</li>
     * </ul>
     */
    public static boolean cycle(ServerPlayer player, int delta) {
        int step = delta < 0 ? -1 : 1;
        Inventory inv = player.getInventory();
        ItemStack main = inv.getSelected();
        if (main.getItem() instanceof ToolPouchItem) {
            return cycleInside(player, main, step);
        }
        if (!main.isEmpty() && !accepts(main)) return false;

        PouchRef found = findCarriedPouch(player);
        if (found == null) return false;
        NonNullList<ItemStack> items = readItems(found.stack);
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) if (!items.get(i).isEmpty()) filled.add(i);
        if (filled.isEmpty()) {
            // 袋子是空的，手里拿着工具时顺手收进去。
            if (main.isEmpty()) return false;
            items.set(0, main.copy());
            inv.setItem(inv.selected, ItemStack.EMPTY);
            writeItems(found.stack, items);
            setActive(found.stack, 0);
            found.save();
            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.7F, 1.1F);
            player.displayClientMessage(Component.translatable("message.trtr.tool_pouch.stowed", items.get(0).getHoverName()), true);
            return true;
        }
        int cur = activeIndex(found.stack);
        int pick;
        if (main.isEmpty()) {
            pick = !items.get(cur).isEmpty() ? cur : filled.getFirst();
        } else {
            // 找当前 active 之后（或之前）的下一个非空格
            int pos = filled.indexOf(cur);
            if (pos >= 0) {
                pick = filled.get(Math.floorMod(pos + step, filled.size()));
            } else {
                pick = step > 0 ? filled.getFirst() : filled.getLast();
            }
        }
        ItemStack drawn = items.get(pick).copy();
        items.set(pick, main.isEmpty() ? ItemStack.EMPTY : main.copy());
        inv.setItem(inv.selected, drawn);
        writeItems(found.stack, items);
        setActive(found.stack, pick);
        found.save();
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.7F, 1.2F);
        player.displayClientMessage(Component.translatable("message.trtr.tool_pouch.switched", drawn.getHoverName()), true);
        return true;
    }

    private static boolean cycleInside(ServerPlayer player, ItemStack pouch, int step) {
        NonNullList<ItemStack> items = readItems(pouch);
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) if (!items.get(i).isEmpty()) filled.add(i);
        if (filled.isEmpty()) return false;
        int cur = activeIndex(pouch);
        int pos = filled.indexOf(cur);
        int next = filled.get(pos < 0 ? 0 : Math.floorMod(pos + step, filled.size()));
        setActive(pouch, next);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.6F, 1.3F);
        player.displayClientMessage(Component.translatable("message.trtr.tool_pouch.selected", items.get(next).getHoverName()), true);
        return true;
    }

    /** 潜行拿着工具袋右键：把袋里露出的那件工具直接抽到当前快捷栏位，工具袋收进物品栏或背着的包里。 */
    public static boolean drawToHand(ServerPlayer player, InteractionHand hand) {
        ItemStack pouch = player.getItemInHand(hand);
        if (!(pouch.getItem() instanceof ToolPouchItem)) return false;
        NonNullList<ItemStack> items = readItems(pouch);
        int pick = activeIndex(pouch);
        if (items.get(pick).isEmpty()) {
            pick = -1;
            for (int i = 0; i < SLOTS; i++) {
                if (!items.get(i).isEmpty()) {
                    pick = i;
                    break;
                }
            }
        }
        if (pick < 0) return false;
        ItemStack drawn = items.get(pick).copy();
        items.set(pick, ItemStack.EMPTY);
        writeItems(pouch, items);
        ItemStack stowed = pouch.copy();
        // 先找主物品栏（非快捷栏优先），再找背着的包
        Inventory inv = player.getInventory();
        int dest = -1;
        for (int slot = 9; slot < 36; slot++) {
            if (inv.getItem(slot).isEmpty()) {
                dest = slot;
                break;
            }
        }
        if (dest >= 0) {
            inv.setItem(dest, stowed);
            player.setItemInHand(hand, drawn);
        } else {
            PackContainer pack = PackContainer.of(player);
            ItemStack leftover = stowed.copy();
            if (pack.take(leftover, true) > 0 && leftover.isEmpty()) {
                player.setItemInHand(hand, drawn);
            } else {
                // 没空位可放袋子：恢复工具袋
                items.set(pick, drawn);
                writeItems(pouch, items);
                return false;
            }
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.7F, 1.2F);
        player.displayClientMessage(Component.translatable("message.trtr.tool_pouch.switched", drawn.getHoverName()), true);
        return true;
    }

    private record PouchRef(ItemStack stack, Runnable onSave) {
        void save() {
            if (onSave != null) onSave.run();
        }
    }

    private static PouchRef findCarriedPouch(Player player) {
        Inventory inv = player.getInventory();
        PouchRef emptyFallback = null;
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!(stack.getItem() instanceof ToolPouchItem)) continue;
            if (!activeTool(stack).isEmpty()) return new PouchRef(stack, null);
            if (emptyFallback == null) emptyFallback = new PouchRef(stack, null);
        }
        PackContainer worn = PackContainer.of(player);
        for (int slot = 0; slot < worn.getContainerSize(); slot++) {
            ItemStack stack = worn.getItem(slot);
            if (!(stack.getItem() instanceof ToolPouchItem)) continue;
            if (!activeTool(stack).isEmpty()) return new PouchRef(stack, worn::setChanged);
            if (emptyFallback == null) emptyFallback = new PouchRef(stack, worn::setChanged);
        }
        return emptyFallback;
    }

    /** 玩家身上有没有带着装着工具的工具袋（客户端滚轮拦截用）。 */
    public static boolean hasLoadedPouch(Player player) {
        PouchRef ref = findCarriedPouch(player);
        return ref != null && !activeTool(ref.stack).isEmpty();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer server)) return InteractionResultHolder.success(held);
        if (player.isSecondaryUseActive() && drawToHand(server, hand)) {
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        ToolPouchMenu.open(server, hand);
        return InteractionResultHolder.consume(held);
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemContainerContents inside = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (inside != null) ItemUtils.onContainerDestroyed(entity, inside.nonEmptyItemsCopy());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.tool_pouch").withStyle(ChatFormatting.GRAY));
        ItemStack active = activeTool(stack);
        if (!active.isEmpty()) {
            lines.add(Component.translatable("tooltip.trtr.tool_pouch.active", active.getHoverName()).withStyle(ChatFormatting.GOLD));
        }
        int count = 0;
        for (ItemStack inside : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
            count++;
            if (count <= 5) {
                lines.add(Component.literal("· ").append(inside.getHoverName()).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        if (count > 5) {
            lines.add(Component.translatable("container.shulkerBox.more", count - 5).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }
}
