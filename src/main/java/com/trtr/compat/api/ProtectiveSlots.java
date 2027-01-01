package com.trtr.compat.api;

import java.util.List;
import java.util.Objects;

import com.google.common.collect.Iterables;
import com.trtr.haulage.WornPack;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 防护装备接缝（docs/020 四 衣与防护）：玩家身上"穿着"的全部物品。
 * 默认只有四个盔甲栏；饰品栏模组接入后把它的栏位也算进来。背包有自己的背部栏（{@link WornPack}），不归饰品栏管，
 * 两种情形都在这里补上，只出现一次。
 * 防护物品由物品标签认定，本类不依赖任何具体物品类。
 */
public final class ProtectiveSlots {
    public interface Service {
        Iterable<ItemStack> worn(Player player);

        default String name() {
            return "default";
        }
    }

    public static final TagKey<Item> GOGGLES = tag("protective/goggles");
    public static final TagKey<Item> MASK = tag("protective/mask");
    public static final TagKey<Item> GLOVES = tag("protective/gloves");
    public static final TagKey<Item> APRON = tag("protective/apron");

    public static final Service DEFAULT = Player::getArmorSlots;

    private static volatile Service service = DEFAULT;

    /** 玩家穿着的全部物品（含空栏位的空堆）。 */
    public static Iterable<ItemStack> worn(Player player) {
        ItemStack pack = WornPack.get(player);
        return pack.isEmpty() ? service.worn(player) : Iterables.concat(service.worn(player), List.of(pack));
    }

    /** 玩家是否穿着带该标签的物品。 */
    public static boolean wearing(Player player, TagKey<Item> tag) {
        for (ItemStack stack : worn(player)) {
            if (!stack.isEmpty() && stack.is(tag)) return true;
        }
        return false;
    }

    public static Service get() {
        return service;
    }

    public static void set(Service replacement) {
        service = Objects.requireNonNull(replacement);
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trtr", path));
    }

    private ProtectiveSlots() {}
}
