package com.trtr.geology;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.item.HammerItem;
import com.trtr.item.SieveItem;
import com.trtr.process.Ores;
import com.trtr.process.geo.Assay;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** 地质模块的事件接线：数据加载、出生点校正、原版矿石的品位掉落、敲样、淘砂。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class GeologyEvents {
    private static final int COOLDOWN = 10;

    @SubscribeEvent
    public static void onReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new DepositLoader());
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            GeologyWorld.reset();
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            GeologyWorld.setForced(level.dimension(), GeologyData.get(level).forced());
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        SpawnCorrection.run(event.getServer().overworld());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        GeologyWorld.clearForced();
    }

    /** 复用的原版矿石方块没有品位状态：掉落的粗矿按方块在矿床里的位置带上成分。 */
    @SubscribeEvent
    public static void onDrops(BlockDropsEvent event) {
        String block = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).toString();
        OreType type = block.startsWith("minecraft:") ? OreType.ofBlock(block) : null;
        if (type == null) {
            return;
        }
        Ores.Grade grade = GeologyWorld.of(event.getLevel()).gradeAt(event.getPos(), block);
        for (ItemEntity drop : event.getDrops()) {
            if (GeoOres.typeOfRaw(drop.getItem()) == type) {
                drop.setItem(GeoOres.vanillaRaw(drop.getItem().copy(), type, grade));
            }
        }
    }

    /**
     * 石锤 + 另一只手的矿块。潜行：敲样看断口，报矿物名和估计品位，不消耗矿块。
     * 不潜行：把 M2 石锤不认识的矿块（通用矿块、粗铁、粗金）敲成碎矿。
     */
    @SubscribeEvent
    public static void onHammer(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getItemStack().getItem() instanceof HammerItem hammer)) {
            return;
        }
        Player player = event.getEntity();
        InteractionHand otherHand = event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        boolean assay = player.isShiftKeyDown() && Prospecting.isSample(other);
        boolean crush = !assay && Prospecting.isNewCrushable(other);
        if (!assay && !crush) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (event.getLevel().isClientSide() || player.getCooldowns().isOnCooldown(hammer)) {
            return;
        }
        if (assay) {
            player.displayClientMessage(assayMessage(other), true);
            event.getLevel().playSound(null, player.blockPosition(), SoundEvents.STONE_HIT, SoundSource.PLAYERS, 0.8F, 1.4F);
        } else {
            Mixture composition = Compositions.of(other);
            other.consume(1, player);
            KnappingMenu.give(player, Compositions.with(TRTRItems.CRUSHED_ORE.get(), composition));
            event.getLevel().playSound(null, player.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8F, 0.9F);
            event.getItemStack().hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        }
        player.getCooldowns().addCooldown(hammer, COOLDOWN);
    }

    public static Component assayMessage(ItemStack sample) {
        Assay.Result result = Prospecting.assay(sample).orElse(null);
        if (result == null) {
            return Component.translatable("message.trtr.assay_unknown");
        }
        Component mineral = Component.translatable("substance.trtr." + result.mineral());
        return result.type().graded()
                ? Component.translatable("message.trtr.assay", mineral, Component.translatable("grade.trtr." + result.grade().key()))
                : Component.translatable("message.trtr.assay_plain", mineral);
    }

    /** 挖石棉脉扬起纤维粉尘：没戴口罩的咳一阵（虚弱一分钟），戴了的口罩掉一点耐久。 */
    @SubscribeEvent
    public static void onBreakAsbestos(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (player.level().isClientSide() || player.isCreative() || !event.getState().is(GeologyModule.ASBESTOS_VEIN.get())) return;
        if (com.trtr.life.Protection.reduces(player, com.trtr.process.ProtectionRules.Hazard.DUST) <= 0) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 1200, 0));
            player.displayClientMessage(Component.translatable("message.trtr.asbestos_dust"), true);
        } else {
            com.trtr.life.Protection.wear(player, com.trtr.process.ProtectionRules.Hazard.DUST);
        }
    }

    @SubscribeEvent
    public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        if (event.getItemStack().is(GeologyModule.ASBESTOS_VEIN.get().asItem())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.asbestos_vein").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    /** 筛子对着水边的沙砾：看重砂。只给信息，不产出物品（砂矿的产出归选矿模块，见 Prospecting.panSample）。 */
    @SubscribeEvent
    public static void onPan(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getItemStack().getItem() instanceof SieveItem sieve)) {
            return;
        }
        Player player = event.getEntity();
        InteractionHand otherHand = event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (player.getItemInHand(otherHand).is(TRTRItems.CRUSHED_ORE.get()) || !isWetGravel(event.getLevel(), event.getPos())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (!(event.getLevel() instanceof ServerLevel level) || player.getCooldowns().isOnCooldown(sieve)) {
            return;
        }
        player.displayClientMessage(panMessage(Prospecting.heavyMinerals(level, event.getPos())), true);
        level.playSound(null, event.getPos(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.5F, 1.3F);
        event.getItemStack().hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        player.getCooldowns().addCooldown(sieve, COOLDOWN * 2);
    }

    public static Component panMessage(List<Prospecting.HeavyMineral> minerals) {
        if (minerals.isEmpty() || minerals.getFirst().abundance() < 0.05) {
            return Component.translatable("message.trtr.pan_nothing");
        }
        Prospecting.HeavyMineral top = minerals.getFirst();
        String amount = top.abundance() > 0.6 ? "much" : top.abundance() > 0.25 ? "some" : "trace";
        return Component.translatable("message.trtr.pan_" + amount,
                Component.translatable("sand.trtr." + top.color().name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** 沙或沙砾，且上方或四周有水。 */
    public static boolean isWetGravel(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.GRAVEL) && !state.is(BlockTags.SAND)) {
            return false;
        }
        for (Direction direction : Direction.values()) {
            if (direction != Direction.DOWN && level.getFluidState(pos.relative(direction)).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    private GeologyEvents() {}
}
