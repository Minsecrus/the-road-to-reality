package com.trtr.latechem;

import com.trtr.haulage.Carried;
import com.trtr.process.LateHazards;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.Level;

/**
 * 油罐：一罐植物油，只装钠，浸在油里的钠碰不到水（{@link HazardEvents#sodiumIn} 不看罐里的）。
 * 背包里像收纳袋一样用右键放进、取出；拿在手里右键把身上的钠全收进来，潜行右键取回背包。
 */
public class OilJarItem extends BundleItem {
    public OilJarItem(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
    }

    private static boolean sodium(ItemStack stack) {
        return HazardEvents.sodiumIn(stack) >= LateHazards.SODIUM_MIN_MOL;
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack jar, Slot slot, ClickAction action, Player player) {
        return (slot.getItem().isEmpty() || sodium(slot.getItem())) && super.overrideStackedOnOther(jar, slot, action, player);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack jar, ItemStack carried, Slot slot, ClickAction action, Player player, SlotAccess access) {
        return (carried.isEmpty() || sodium(carried)) && super.overrideOtherStackedOnMe(jar, carried, slot, action, player, access);
    }

    /** 把背包里散着的钠收进罐里，返回收了几件。 */
    public static int pack(ItemStack jar, Container inventory) {
        BundleContents.Mutable contents = new BundleContents.Mutable(jar.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
        int packed = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (sodium(inventory.getItem(slot))) packed += contents.tryInsert(inventory.getItem(slot));
        }
        inventory.setChanged();
        jar.set(DataComponents.BUNDLE_CONTENTS, contents.toImmutable());
        return packed;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack jar = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(jar);
        if (player.isSecondaryUseActive()) {
            BundleContents contents = jar.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            if (contents.isEmpty()) return InteractionResultHolder.fail(jar);
            jar.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            contents.itemsCopy().forEach(stack -> Carried.give(player, stack));
        } else {
            int packed = pack(jar, Carried.of(player));
            player.displayClientMessage(packed > 0 ? Component.translatable("message.trtr.oil_jar_packed", packed)
                    : Component.translatable("message.trtr.oil_jar_nothing"), true);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, player.getSoundSource(), 0.7F, 0.8F);
        return InteractionResultHolder.success(jar);
    }
}
