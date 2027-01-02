package com.trtr.fluid;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.chem.Solution;
import com.trtr.crafting.KnappingMenu;
import com.trtr.haulage.Carried;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 能拿在手里的容器（木桶、釉陶罐）：空着对水右键是舀满，舀起来的带着那里的成分和冷热（{@link com.trtr.water.Waters#scoop}）；
 * 釉陶罐（特别是开片/剥釉的漏水罐，docs/055 第 54 条）空着液体时还能潜行右键装干料（生石灰、面粉、盐、草木灰等），避雨防潮；
 * 其余情况照常放置成方块，里面的液体跟着走。
 */
public class VesselBlockItem extends BlockItem {
    /** 漏水罐或空釉陶罐可装的干散料标签。 */
    public static final TagKey<Item> DRY_GOODS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "jar_dry_goods"));
    public static final int DRY_CAPACITY = 16;

    public VesselBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static boolean acceptsDry(ItemStack stack) {
        return !stack.isEmpty() && stack.is(DRY_GOODS) && stack.canFitInsideContainerItems();
    }

    /** 罐里装着的干料（空返回 EMPTY）。 */
    public static ItemStack dryContents(ItemStack jar) {
        if (!(jar.getItem() instanceof VesselBlockItem item) || !(item.getBlock() instanceof GlazedJarBlock)) return ItemStack.EMPTY;
        return jar.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
    }

    public static void setDryContents(ItemStack jar, ItemStack dry) {
        if (dry.isEmpty()) {
            jar.remove(DataComponents.CONTAINER);
            if (FluidItems.content(jar).isEmpty()) {
                jar.set(DataComponents.MAX_STACK_SIZE, jar.getItem().getDefaultMaxStackSize());
            }
        } else {
            jar.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(dry.copyWithCount(Math.min(DRY_CAPACITY, dry.getCount())))));
            jar.set(DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    /** 从随身把一种干料装进这只空釉陶罐（最多 16 份）；返回装进去的件数。 */
    public static int packDry(Player player, ItemStack jar, ItemStack preferred) {
        ItemStack template = acceptsDry(preferred) ? preferred.copyWithCount(1) : ItemStack.EMPTY;
        Container carried = Carried.of(player);
        if (template.isEmpty()) {
            for (int slot = 0; slot < carried.getContainerSize(); slot++) {
                ItemStack candidate = carried.getItem(slot);
                if (acceptsDry(candidate)) {
                    template = candidate.copyWithCount(1);
                    break;
                }
            }
        }
        if (template.isEmpty()) return 0;
        int packed = 0;
        for (int slot = 0; slot < carried.getContainerSize() && packed < DRY_CAPACITY; slot++) {
            ItemStack here = carried.getItem(slot);
            if (ItemStack.isSameItemSameComponents(here, template)) {
                packed += carried.removeItem(slot, DRY_CAPACITY - packed).getCount();
            }
        }
        if (packed > 0) {
            carried.setChanged();
            setDryContents(jar, template.copyWithCount(packed));
        }
        return packed;
    }

    private boolean isGlazedJar() {
        return getBlock() instanceof GlazedJarBlock;
    }

    private ItemStack scoop(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!FluidItems.content(held).isEmpty() || !dryContents(held).isEmpty()) {
            return null;
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)
                || !level.mayInteract(player, hit.getBlockPos())) {
            return null;
        }
        if (level.isClientSide()) {
            return held;
        }
        Solution scooped = com.trtr.water.Waters.scoop((net.minecraft.server.level.ServerLevel) level, hit.getBlockPos(), FluidItems.capacity(held));
        if (scooped.isEmpty()) {
            return null;
        }
        ItemStack filled = held.copyWithCount(1);
        FluidItems.setContent(filled, scooped);
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
        return ItemUtils.createFilledResult(held, player, filled);
    }

    /** 装着整桶清水的木桶用在合成里，空桶留下（{@link WaterPails}）。 */
    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return WaterPails.isWooden(stack) && WaterPails.full(stack);
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return hasCraftingRemainingItem(stack) ? WaterPails.emptied(stack) : ItemStack.EMPTY;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (!dryContents(context.getItemInHand()).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player != null && !player.isShiftKeyDown()) {
            ItemStack result = scoop(context.getLevel(), player, context.getHand());
            if (result != null) {
                player.setItemInHand(context.getHand(), result);
                return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
            }
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (isGlazedJar() && FluidItems.content(held).isEmpty()) {
            ItemStack dry = dryContents(held);
            InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack other = player.getItemInHand(otherHand);
            if (!dry.isEmpty() && player.isSecondaryUseActive()) {
                if (level.isClientSide()) return InteractionResultHolder.success(held);
                setDryContents(held, ItemStack.EMPTY);
                KnappingMenu.give(player, dry);
                level.playSound(null, player.blockPosition(), SoundEvents.DECORATED_POT_INSERT, SoundSource.PLAYERS, 0.8F, 0.9F);
                return InteractionResultHolder.consume(held);
            }
            if (dry.isEmpty() && (player.isSecondaryUseActive() || acceptsDry(other))) {
                if (level.isClientSide()) return InteractionResultHolder.success(held);
                ItemStack one = held.split(1);
                if (packDry(player, one, other) == 0) {
                    held.grow(1);
                    return InteractionResultHolder.pass(held);
                }
                if (held.isEmpty()) player.setItemInHand(hand, one);
                else KnappingMenu.give(player, one);
                level.playSound(null, player.blockPosition(), SoundEvents.DECORATED_POT_INSERT, SoundSource.PLAYERS, 0.8F, 1.1F);
                return InteractionResultHolder.consume(player.getItemInHand(hand));
            }
        }
        ItemStack result = scoop(level, player, hand);
        return result == null ? InteractionResultHolder.pass(player.getItemInHand(hand))
                : InteractionResultHolder.sidedSuccess(result, level.isClientSide());
    }
}
