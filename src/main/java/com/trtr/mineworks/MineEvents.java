package com.trtr.mineworks;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RubbleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** 井巷模块的事件接线：每秒步进、采空区登记、火把时间戳、炮烟、把碎石铲进车和筐、帽上蜡烛。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class MineEvents {
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        MineAtmosphere.step(level);
        MineDrainage.step(level);
        if (MineLighting.burnoutEnabled(level)) MineLighting.burnOut(level, level.getGameTime());
    }

    /** 挖掉地下水位以下的岩石：登记采空区。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (RockBreak.isNaturalRock(event.getState()) || event.getState().is(MineWorksModule.FIREDAMP_SOURCE)) {
            MineDrainage.registerWorking(level, event.getPos());
        }
    }

    /** 火把燃尽开着时，放下的火把记时间戳。 */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && MineLighting.isTorch(event.getPlacedBlock())
                && MineLighting.burnoutEnabled(level)) {
            MineLighting.track(level, event.getPos(), level.getGameTime());
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            MineAtmosphere.onExplosion(level, BlockPos.containing(event.getExplosion().center()), event.getExplosion().radius());
        }
    }

    /** 碎石堆旁边有车或筐时，一铲直接装进去（docs/019：直接进手里的筐或旁边的矿车）。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = event.getItemStack();
        if (!state.is(RockBreakModule.RUBBLE.get()) || !RubbleBlock.isShovel(stack)) return;
        Player player = event.getEntity();
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return;
        if (!shovelInto(level, pos, state, player, stack, event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND, level.isClientSide())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
    }

    /** 碎石堆旁边装得下这件东西的容器：相邻的容器方块，或一格半以内带货舱的车。 */
    public static IItemHandler loadingTarget(Level level, BlockPos rubble, ItemStack load) {
        for (Direction direction : Direction.values()) {
            BlockPos beside = rubble.relative(direction);
            if (!level.isLoaded(beside)) continue;
            IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, beside, direction.getOpposite());
            if (handler != null && ItemHandlerHelper.insertItemStacked(handler, load, true).isEmpty()) return handler;
        }
        for (Entity entity : level.getEntities((Entity) null, new AABB(rubble).inflate(1.5), entity -> !(entity instanceof LivingEntity))) {
            IItemHandler handler = entity.getCapability(Capabilities.ItemHandler.ENTITY);
            if (handler != null && ItemHandlerHelper.insertItemStacked(handler, load, true).isEmpty()) return handler;
        }
        return null;
    }

    /** 铲一层碎石装进旁边的车或筐；旁边没有、或装不下返回 false（照常进手里）。 */
    public static boolean shovelInto(Level level, BlockPos pos, BlockState state, Player player, ItemStack shovel,
            net.minecraft.world.entity.EquipmentSlot slot, boolean simulate) {
        ItemStack stone = new ItemStack(TRTRItems.LOOSE_STONE.get());
        IItemHandler target = loadingTarget(level, pos, stone);
        if (target == null) return false;
        if (simulate) return true;
        RubbleBlock.removeLayer(level, pos, state);
        ItemHandlerHelper.insertItemStacked(target, stone, false);
        shovel.hurtAndBreak(1, player, slot);
        level.playSound(null, pos, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.8F, 0.9F);
        return true;
    }

    /** 帽上蜡烛的光跟着人走；装着货的手推车拿在手里走不快。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 == 0 && (MineLighting.wearsCap(player) || MineLighting.lightOf(player) != null
                || !com.trtr.electric.HandLampItem.lit(player).isEmpty())) {
            MineLighting.carryLight(player);
        }
        if (player.tickCount % 20 != 0) return;
        MineLighting.burnCandle(player);
        com.trtr.electric.HandLampItem.burn(player);
        if (loaded(player.getMainHandItem()) || loaded(player.getOffhandItem())) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, true, false));
        }
    }

    private static boolean loaded(ItemStack stack) {
        return stack.is(MineWorksModule.WHEELBARROW_ITEM.get())
                && stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) MineLighting.dropLight(player);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) MineLighting.dropLight(player);
    }

    private MineEvents() {}
}
