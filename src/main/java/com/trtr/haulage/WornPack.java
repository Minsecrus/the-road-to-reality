package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 背在背上的那一只，同一时刻一只。它有自己的位置，不占盔甲栏，也不进饰品栏，所以装没装 Curios 都只算一次。
 * 里面的东西走 {@link PackContainer}，格子走 {@link PackSlot}。
 */
public final class WornPack {
    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);

    private static final DeferredHolder<AttachmentType<?>, AttachmentType<ItemStack>> WORN = ATTACHMENTS.register("worn_pack",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC, stack -> !stack.isEmpty())
                    .copyHandler((stack, holder, registries) -> stack.copy()).copyOnDeath().sync(new Looks()).build());
    /** 玩家随身各只背包的视图，每只只有一份，不存盘。 */
    static final DeferredHolder<AttachmentType<?>, AttachmentType<Views>> VIEWS = ATTACHMENTS.register("pack_views",
            () -> AttachmentType.builder(Views::new).build());

    static final class Views {
        PackContainer worn;
        final List<PackContainer> spares = new ArrayList<>();
    }

    /** 玩家背着的背包；没有返回空堆。 */
    public static ItemStack get(Player player) {
        ItemStack worn = player.getExistingDataOrNull(WORN);
        return worn == null ? ItemStack.EMPTY : worn;
    }

    /** 换上这一只，空堆是卸下。换下来的那只归调用的人管。 */
    public static void wear(Player player, ItemStack pack) {
        if (pack.isEmpty()) player.removeData(WORN);
        else player.setData(WORN, pack);
    }

    /** 背部栏本身：一格，只放背包。 */
    record Place(Player player) implements Container {
        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return get(player).isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return get(player);
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            ItemStack taken = get(player).split(count);
            if (get(player).isEmpty()) wear(player, ItemStack.EMPTY);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return removeItem(slot, 1);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            wear(player, stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return stack.getItem() instanceof PackItem;
        }

        @Override
        public void setChanged() {}

        @Override
        public boolean stillValid(Player who) {
            return who == player;
        }

        @Override
        public void clearContent() {
            wear(player, ItemStack.EMPTY);
        }
    }

    /** 此刻背着的那只里面：换了背包就跟着换。每次都落到同一份视图上，同一只背包不会有两本账。 */
    record Inside(Player player) implements Container {
        private PackContainer now() {
            return PackContainer.of(player);
        }

        @Override
        public int getContainerSize() {
            return now().getContainerSize();
        }

        @Override
        public boolean isEmpty() {
            return now().isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return now().getItem(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            return now().removeItem(slot, count);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return now().removeItemNoUpdate(slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            now().setItem(slot, stack);
        }

        @Override
        public void setChanged() {
            now().setChanged();
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return now().canPlaceItem(slot, stack);
        }

        @Override
        public boolean stillValid(Player who) {
            return who == player;
        }

        @Override
        public void clearContent() {
            now().clearContent();
        }
    }

    /** 旁人只需要知道背的是哪一种；自己那份连里面的东西一起由物品栏的格子同步。 */
    private static final class Looks implements AttachmentSyncHandler<ItemStack> {
        @Override
        public boolean sendToPlayer(IAttachmentHolder holder, ServerPlayer to) {
            return holder != to;
        }

        @Override
        public void write(RegistryFriendlyByteBuf buffer, ItemStack pack, boolean initial) {
            ItemStack bare = pack.copy();
            bare.remove(DataComponents.CONTAINER);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, bare);
        }

        @Override
        public ItemStack read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, ItemStack before) {
            ItemStack bare = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
            return holder instanceof Player self && self.isLocalPlayer() ? before : bare;
        }
    }

    private WornPack() {}
}
