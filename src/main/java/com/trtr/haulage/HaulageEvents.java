package com.trtr.haulage;

import com.trtr.TRTR;
import com.trtr.component.Weights;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.process.EngineRules;
import com.trtr.process.HaulageRules;
import com.trtr.process.Muscle;
import com.trtr.settler.Facilities;
import net.minecraft.network.chat.Component;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 背包跟着玩家走的那些事：捡东西、背着时里面照样变化、死亡、老存档。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class HaulageEvents {
    /** 以前背篓按占用格数减速，用的是这个修正。 */
    private static final ResourceLocation OLD_BURDEN = HaulageModule.id("back_basket");
    private static final ResourceLocation SPARE_LOAD = HaulageModule.id("spare_load");
    private static final ResourceLocation BARROW = HaulageModule.id("wheelbarrow");
    /** 揣着的每占一格慢多少，最多慢到几成。两个数都是为玩法定的。 */
    public static final double SLOWED_PER_SLOT = 0.0005, MOST_SLOWED = 0.95;
    /** 一丛叶子里挑得出合用嫩枝的机会。 */
    private static final float TWIG_CHANCE = 0.25F;

    /** 背着包时整次拾取由这里做：先补同类的堆，再占新格，物品栏满了进背包。做完的事和原版一样报给统计、进度和别的模组。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        Player player = event.getPlayer();
        ItemEntity entity = event.getItemEntity();
        if (!(player instanceof ServerPlayer server) || WornPack.get(player).isEmpty() || event.canPickup() == TriState.FALSE) return;
        if (event.canPickup() != TriState.TRUE
                && (entity.hasPickUpDelay() || entity.getTarget() != null && !entity.getTarget().equals(player.getUUID()))) {
            return;
        }
        ItemStack all = entity.getItem().copy();
        ItemStack left = all.copy();
        if (!entity.isRemoved()) Carried.stow(player, left);
        int taken = all.getCount() - left.getCount();
        if (taken == 0 && !entity.isRemoved()) return;
        event.setCanPickup(TriState.FALSE);
        if (taken == 0) return;
        player.onItemPickup(entity);
        entity.setItem(left);
        EventHooks.fireItemPickupPost(entity, player, all);
        player.take(entity, taken);
        if (entity.getItem().isEmpty()) entity.discard();
        player.awardStat(Stats.ITEM_PICKED_UP.get(all.getItem()), taken);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(server, player.getInventory(), all);
    }

    /** 背包里的东西和揣在身上的一样过日子：生石灰淋雨、铁件变凉。只管本模组的物品；别处就地改过、忘了写回的也在这里写回。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % BARROW_TICKS == 0) {
            carrySpares(player);
            pushBarrow(player);
        }
        int index = player.getInventory().getContainerSize();
        for (PackContainer pack : Carried.packs(player)) {
            for (int slot = 0; slot < pack.getContainerSize(); slot++) {
                ItemStack stack = pack.getItem(slot);
                if (ours(stack)) stack.inventoryTick(player.level(), player, index, false);
                index++;
            }
            pack.setChanged();
        }
        for (ToolPouchContainer pouch : Carried.pouches(player)) {
            for (int slot = 0; slot < pouch.getContainerSize(); slot++) {
                ItemStack stack = pouch.getItem(slot);
                if (ours(stack)) stack.inventoryTick(player.level(), player, index, false);
                index++;
            }
            pouch.setChanged();
        }
    }

    /**
     * 背上只背得下一只。另外揣着的背包、手推车装了货，就得抱着走，按里面占了几格减速；多带几只不碍事，揣满一身就挪不动了，
     * 搬大宗要靠车和轨道。空的不算；背上那只和物品栏里散放的东西都不减速。
     */
    public static void carrySpares(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        slow(speed, SPARE_LOAD, -Math.min(MOST_SLOWED, SLOWED_PER_SLOT * spareSlots(player)));
    }

    /** 有人闯进了单线区间，两头的铃每秒响一声。 */
    @SubscribeEvent
    public static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) || level.getGameTime() % 20 != 0) return;
        Sections sections = Sections.get(level);
        if (!sections.isEmpty()) sections.second(level);
    }

    private static final int BARROW_TICKS = 10;
    /** 推得只剩空手的这么几成，就说一声是太重了。 */
    private static final double LABOURED = 0.3;

    /** 手里推着的手推车：货多重、路多烂就推多慢（{@link HaulageRules#barrowPace}），推一路花一路的力气。 */
    private static void pushBarrow(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double kg = 0;
        boolean pushing = false;
        for (ItemStack held : player.getHandSlots()) {
            if (!held.is(MineWorksModule.WHEELBARROW_ITEM.get())) continue;
            for (ItemStack inside : held.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
                kg += Weights.kg(inside);
                pushing = true;
            }
        }
        if (!pushing || player.isPassenger()) {
            slow(speed, BARROW, 0);
            return;
        }
        double rolling = EngineRules.rolling(Facilities.ground(player.serverLevel(), player.blockPosition())), pace = HaulageRules.barrowPace(rolling, kg);
        slow(speed, BARROW, pace - 1);
        double metres = player.onGround() ? player.getKnownMovement().horizontalDistance() * BARROW_TICKS : 0;
        if (metres < 0.05) return;
        player.causeFoodExhaustion(Muscle.exhaustion(HaulageRules.barrowJoules(rolling, kg) * metres, Muscle.Limb.LEGS));
        if (pace < LABOURED && player.tickCount % (6 * BARROW_TICKS) == 0) player.displayClientMessage(Component.translatable("message.trtr.barrow_heavy", Math.round(kg)), true);
    }

    private static void slow(AttributeInstance speed, ResourceLocation why, double amount) {
        AttributeModifier current = speed.getModifier(why);
        if ((current == null ? 0 : current.amount()) == amount) return;
        speed.removeModifier(why);
        if (amount != 0) speed.addTransientModifier(new AttributeModifier(why, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** 没背在背上的装货家什里一共占了几格。一格放一件还是一组都算一格，数格子就知道会慢多少。 */
    private static int spareSlots(Player player) {
        int slots = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty() || stack.canFitInsideContainerItems() || !ours(stack)) continue;
            for (ItemStack inside : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
                slots++;
            }
        }
        return slots;
    }

    private static boolean ours(ItemStack stack) {
        return stack.getItem().builtInRegistryHolder().key().location().getNamespace().equals(TRTR.MODID);
    }

    /** 死了背包连同里面的东西一起落地，和盔甲一样；死亡不掉落时跟到重生的身上。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemStack pack = WornPack.get(player);
        if (pack.isEmpty()) return;
        WornPack.wear(player, ItemStack.EMPTY);
        ItemEntity dropped = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), pack);
        dropped.setPickUpDelay(40);
        event.getDrops().add(dropped);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        settle(event.getEntity());
    }

    /** 老存档里的玩家：胸甲栏里的背篓挪到背上，减速去掉。 */
    public static void settle(Player player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(OLD_BURDEN);
        ItemStack old = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(old.getItem() instanceof PackItem)) return;
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        if (WornPack.get(player).isEmpty()) WornPack.wear(player, old);
        else Carried.give(player, old);
    }

    /** 折下来的嫩枝能编筐，什么树都行；剪刀剪的是整片叶子。 */
    @SubscribeEvent
    public static void onLeavesBroken(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || player.isCreative() || !event.getState().is(BlockTags.LEAVES)
                || event.getTool().getItem() instanceof ShearsItem || event.getLevel().random.nextFloat() >= TWIG_CHANCE) {
            return;
        }
        var at = event.getPos().getCenter();
        event.getDrops().add(new ItemEntity(event.getLevel(), at.x, at.y, at.z, new ItemStack(HaulageModule.PLIANT_TWIG.get())));
    }

    private HaulageEvents() {}
}
