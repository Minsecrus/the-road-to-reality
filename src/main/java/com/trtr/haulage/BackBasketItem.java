package com.trtr.haulage;

import java.util.List;

import com.trtr.compat.api.ProtectiveSlots;
import com.trtr.component.Weights;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * 背篓（docs/018 固体物流）：九格。穿在胸甲栏，装了 Curios 时也能戴在背部栏。背着时捡东西装不下的部分进背篓，
 * 按键（默认 B）打开；拿在手里右键打开，潜行右键背上。身上的背篓不管背着还是带着，里面的货越重走得越慢，空的不减。
 */
public final class BackBasketItem extends Item implements Equipable {
    public static final int SLOTS = 9;

    public BackBasketItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }

    /** 玩家背着的背篓；没有返回空堆。 */
    public static ItemStack worn(Player player) {
        for (ItemStack stack : ProtectiveSlots.worn(player)) {
            if (stack.getItem() instanceof BackBasketItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    public static NonNullList<ItemStack> contents(ItemStack basket) {
        NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        basket.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items;
    }

    /** 往背篓里放，返回放不下的。 */
    public static ItemStack insert(ItemStack basket, ItemStack stack) {
        if (stack.isEmpty() || !stack.canFitInsideContainerItems()) return stack;
        SimpleContainer container = new SimpleContainer(contents(basket).toArray(ItemStack[]::new));
        ItemStack left = container.addItem(stack);
        if (left.getCount() != stack.getCount()) basket.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(container.getItems()));
        return left;
    }

    /** 一只背篓里的货，千克。 */
    private static double load(ItemStack basket) {
        return basket.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().mapToDouble(Weights::kg).sum();
    }

    /** 拖慢玩家的东西：背着的和另外带着的背篓里一共多少千克。 */
    public static double burden(Player player) {
        ItemStack worn = worn(player);
        double count = load(worn);
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != worn && stack.getItem() instanceof BackBasketItem) count += load(stack);
        }
        return count;
    }

    public static void open(Player player, ItemStack basket) {
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new Menu(id, inventory, basket), basket.getHoverName()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSecondaryUseActive()) return swapWithEquipmentSlot(this, level, player, hand);
        if (!level.isClientSide()) open(player, stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemContainerContents inside = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (inside != null) ItemUtils.onContainerDestroyed(entity, inside.nonEmptyItemsCopy());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (ItemStack inside : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
            lines.add(Component.translatable("container.shulkerBox.itemCount", inside.getHoverName(), inside.getCount()).withStyle(ChatFormatting.GRAY));
        }
    }

    /** 九格的界面。背篓离了背或手就关上，此后的点击一概不算，免得同一刻里把东西取两遍。 */
    static final class Menu extends ChestMenu {
        private final ItemStack basket;
        private final Player player;

        Menu(int id, Inventory inventory, ItemStack basket) {
            super(MenuType.GENERIC_9x1, id, inventory, new SimpleContainer(contents(basket).toArray(ItemStack[]::new)), 1);
            this.basket = basket;
            this.player = inventory.player;
            ((SimpleContainer) getContainer()).addListener(container -> save());
            for (int slot = 0; slot < SLOTS; slot++) {
                Slot old = slots.get(slot);
                Slot guarded = new Slot(getContainer(), slot, old.x, old.y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return stack.canFitInsideContainerItems();
                    }
                };
                guarded.index = slot;
                slots.set(slot, guarded);
            }
        }

        private void save() {
            if (!basket.isEmpty()) {
                basket.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(((SimpleContainer) getContainer()).getItems()));
            }
        }

        @Override
        public boolean stillValid(Player who) {
            return !basket.isEmpty() && (worn(who) == basket || who.getMainHandItem() == basket || who.getOffhandItem() == basket);
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player who) {
            if (stillValid(player)) super.clicked(slot, button, type, who);
        }
    }
}
