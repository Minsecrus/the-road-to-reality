package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.forge.Workpieces;
import com.trtr.lime.Glassware;
import com.trtr.process.Forging;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 订单（docs/021 职业表"按订单锻打""加工零件"）：一张写着"做什么"的单子，交给锻工、玻璃匠或机工
 * （右键居民，和配料单占同一只手）。对着空气右键换下一种产品，潜行右键换上一种。
 *
 * <p>产品 id 有三类：{@code forge/<锻件>}（{@link Forging.Product}）、{@code glass/<器形>}（{@link Glassware.Shape}）、
 * {@code machine/<零件物品 id 的路径>}（机床出的零件）。订单不消耗，做完一件接着做下一件，直到原料用完。
 */
public class WorkOrderItem extends Item {
    private static final String[] MACHINED = {"turned_bushing", "crude_lead_screw", "lead_screw", "precision_lead_screw",
            "steel_shaft", "steel_spring", "bored_cylinder", "cut_gear", "machined_frame", "bearing", "valve_gear"};

    public WorkOrderItem(Properties properties) {
        super(properties);
    }

    /** 全部可下单的产品 id，顺序固定。 */
    public static List<String> products() {
        List<String> ids = new ArrayList<>();
        for (Forging.Product product : Forging.Product.values()) ids.add("forge/" + product.name().toLowerCase(Locale.ROOT));
        for (Glassware.Shape shape : Glassware.Shape.values()) ids.add("glass/" + shape.key());
        for (String part : MACHINED) ids.add("machine/" + part);
        return ids;
    }

    public static ItemStack of(String product) {
        ItemStack order = new ItemStack(SettlerModule.WORK_ORDER.get());
        order.set(SettlerModule.ORDER.get(), product);
        return order;
    }

    public static String product(ItemStack order) {
        return order.getOrDefault(SettlerModule.ORDER.get(), "");
    }

    /** 订单上的锻件；不是锻件订单返回 null。 */
    @Nullable
    public static Forging.Product forge(ItemStack order) {
        String id = product(order);
        if (!id.startsWith("forge/")) return null;
        try {
            return Forging.Product.valueOf(id.substring(6).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    @Nullable
    public static Glassware.Shape glass(ItemStack order) {
        String id = product(order);
        if (!id.startsWith("glass/")) return null;
        for (Glassware.Shape shape : Glassware.Shape.values()) {
            if (shape.key().equals(id.substring(6))) return shape;
        }
        return null;
    }

    /** 订单上的机加工零件；不是机加工订单返回 null。 */
    @Nullable
    public static Item machined(ItemStack order) {
        String id = product(order);
        if (!id.startsWith("machine/")) return null;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("trtr", id.substring(8)));
        return item == Items.AIR ? null : item;
    }

    /** 这张订单的产品长什么样（提示里显示它的名字）。 */
    public static ItemStack icon(ItemStack order) {
        Forging.Product forged = forge(order);
        if (forged != null) return new ItemStack(Workpieces.itemOf(forged));
        Glassware.Shape shape = glass(order);
        if (shape != null) return new ItemStack(shape.item());
        Item part = machined(order);
        return part == null ? ItemStack.EMPTY : new ItemStack(part);
    }

    /** 机床出的零件里有没有这一件（"带徒弟"的凭据）。 */
    public static boolean isMachined(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("trtr") && List.of(MACHINED).contains(id.getPath());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack order = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            List<String> ids = products();
            int index = ids.indexOf(product(order));
            int next = Math.floorMod(index + (player.isShiftKeyDown() ? -1 : 1), ids.size());
            order.set(SettlerModule.ORDER.get(), ids.get(next));
            player.displayClientMessage(Component.translatable("message.trtr.order_set", icon(order).getHoverName()), true);
        }
        return InteractionResultHolder.sidedSuccess(order, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        ItemStack icon = icon(stack);
        lines.add((icon.isEmpty() ? Component.translatable("tooltip.trtr.work_order.blank")
                : Component.translatable("tooltip.trtr.work_order", icon.getHoverName())).withStyle(ChatFormatting.GRAY));
    }
}
