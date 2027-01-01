package com.trtr.life;

import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.trtr.TRTR;
import com.trtr.fluid.WaterPails;
import com.trtr.process.Freshness;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 木桶装的奶（docs/020）：空木桶对着成年的牛、山羊右键挤满；能喝、会酸，做黄油和奶酪时桶留在格子里。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class MilkPails {
    /** 合成原料 trtr:milk_pail：一桶没酸的奶，原版奶桶或木桶。 */
    public static final DeferredHolder<IngredientType<?>, IngredientType<Pail>> PAIL =
            WaterPails.TYPES.register("milk_pail", () -> new IngredientType<>(MapCodec.unit(Pail.INSTANCE)));

    static void init() {
        Perishables.register(() -> LifeGaps.WOODEN_MILK_BUCKET.get(), Freshness.Kind.FRESH);
    }

    public static boolean isMilk(ItemStack stack) {
        return stack.is(Items.MILK_BUCKET) || stack.is(LifeGaps.WOODEN_MILK_BUCKET.get());
    }

    /** 用这只空桶挤满一桶。 */
    public static ItemStack milked(ItemStack pail) {
        return new ItemStack(WaterPails.isWooden(pail) ? LifeGaps.WOODEN_MILK_BUCKET.get() : Items.MILK_BUCKET);
    }

    @SubscribeEvent
    public static void onMilk(PlayerInteractEvent.EntityInteract event) {
        ItemStack held = event.getItemStack();
        if (!WaterPails.isWooden(held) || !WaterPails.empty(held) || !(event.getTarget() instanceof Animal animal)
                || animal.isBaby() || !(animal instanceof Cow || animal instanceof Goat)) {
            return;
        }
        Player player = event.getEntity();
        player.playSound(animal instanceof Goat ? SoundEvents.GOAT_MILK : SoundEvents.COW_MILK, 1.0F, 1.0F);
        if (!event.getLevel().isClientSide()) {
            player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(held, player, milked(held)));
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
    }

    /** 喝法和原版奶桶一样，喝完剩木桶。 */
    public static final class MilkItem extends MilkBucketItem {
        public MilkItem(Properties properties) {
            super(properties);
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity drinker) {
            if (drinker instanceof net.minecraft.server.level.ServerPlayer player) {
                net.minecraft.advancements.CriteriaTriggers.CONSUME_ITEM.trigger(player, stack);
                player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
            }
            if (!level.isClientSide()) drinker.removeEffectsCuredBy(net.neoforged.neoforge.common.EffectCures.MILK);
            if (drinker instanceof Player player) return ItemUtils.createFilledResult(stack, player, WaterPails.emptyWooden(), false);
            stack.consume(1, drinker);
            return stack;
        }

        @Override
        public boolean hasCraftingRemainingItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getCraftingRemainingItem(ItemStack stack) {
            return WaterPails.emptyWooden();
        }
    }

    public enum Pail implements ICustomIngredient {
        INSTANCE;

        @Override
        public boolean test(ItemStack stack) {
            return isMilk(stack) && !Perishables.spoiledNow(stack);
        }

        @Override
        public Stream<ItemStack> getItems() {
            return Stream.of(new ItemStack(LifeGaps.WOODEN_MILK_BUCKET.get()), new ItemStack(Items.MILK_BUCKET));
        }

        /** 酸没酸看的是物品上的日子，不只是哪种物品。 */
        @Override
        public boolean isSimple() {
            return false;
        }

        @Override
        public IngredientType<?> getType() {
            return PAIL.get();
        }
    }

    private MilkPails() {}
}
