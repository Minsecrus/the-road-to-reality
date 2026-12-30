package com.trtr.life;

import java.util.Iterator;

import com.trtr.TRTR;
import com.trtr.process.CropNeeds;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Fertilizer;
import com.trtr.process.SoilRules.Needs;
import com.trtr.process.SoilRules.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 土壤肥力接到世界里的地方（docs/020 第三节）：收获按产量系数折算并耗肥，种下时结算休耕，
 * 施肥，骨粉改为补磷，刀耕火种，镰刀范围收割。规则在 process.SoilRules。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class SoilEvents {
    public static boolean isCrop(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof StemBlock;
    }

    public static Needs needsOf(BlockState crop) {
        return CropNeeds.of(BuiltInRegistries.BLOCK.getKey(crop.getBlock()).toString());
    }

    /** 这株作物现在收获能有几成。 */
    public static double yieldFactor(Level level, BlockPos cropPos) {
        return SoilRules.yieldFactor(Soils.get(level, cropPos.below()), needsOf(level.getBlockState(cropPos)))
                * Soils.yieldMultiplier(level, cropPos.below());
    }

    @SubscribeEvent
    public static void onHarvest(BlockDropsEvent event) {
        ServerLevel level = event.getLevel();
        BlockState state = event.getState();
        BlockPos pos = event.getPos();
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state) || !Soils.enabled(level)
                || !level.getBlockState(pos.below()).is(Blocks.FARMLAND)) {
            return;
        }
        Needs needs = needsOf(state);
        Soil soil = Soils.get(level, pos.below());
        double factor = SoilRules.yieldFactor(soil, needs) * Soils.yieldMultiplier(level, pos.below());
        Item seed = crop.getCloneItemStack(level, pos, state).getItem();
        boolean seedIsProduce = event.getDrops().stream().allMatch(drop -> drop.getItem().is(seed));
        boolean keptOne = false;
        for (Iterator<ItemEntity> drops = event.getDrops().iterator(); drops.hasNext();) {
            ItemEntity drop = drops.next();
            ItemStack stack = drop.getItem();
            if (stack.is(seed) && !seedIsProduce) continue; // 种子照常，减的是收成
            int count = SoilRules.scaledCount(stack.getCount(), factor, level.random.nextDouble());
            if (stack.is(seed) && !keptOne) {
                count = Math.max(1, count); // 至少留一份种
                keptOne = true;
            }
            if (count <= 0) {
                drops.remove();
            } else if (count != stack.getCount()) {
                drop.setItem(stack.copyWithCount(count));
            }
        }
        Soils.set(level, pos.below(), SoilRules.harvest(soil, needs, Perishables.today(level)));

        if (event.getBreaker() instanceof Player player && event.getTool().getItem() instanceof LifeItems.SickleItem) {
            ItemStack sickle = player.getMainHandItem();
            int reach = event.getTool().getItem() instanceof LifeItems.SickleItem reaper ? reaper.radius() : 1;
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-reach, 0, -reach), pos.offset(reach, 0, reach))) {
                BlockState other = level.getBlockState(near);
                if (near.equals(pos) || !(other.getBlock() instanceof CropBlock ripe) || !ripe.isMaxAge(other)) continue;
                // 掉落事件里的工具是空手，所以不会再往外扩一圈。
                level.destroyBlock(near.immutable(), true, player);
                if (sickle.getItem() instanceof LifeItems.SickleItem) sickle.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
        }
    }

    @SubscribeEvent
    public static void onPlanted(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isCrop(event.getPlacedBlock())) return;
        BlockPos ground = event.getPos().below();
        if (!level.getBlockState(ground).is(Blocks.FARMLAND) || !Soils.hasRecord(level, ground)) return;
        Soil soil = Soils.get(level, ground);
        Soil planted = SoilRules.plant(soil, Perishables.today(level));
        if (!planted.equals(soil)) Soils.set(level, ground, planted);
    }

    /** 骨粉对耕地上的作物不再催熟，改为给土壤补磷。 */
    @SubscribeEvent
    public static void onBonemeal(BonemealEvent event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!isCrop(event.getState()) || !level.getBlockState(pos.below()).is(Blocks.FARMLAND) || !Soils.enabled(level)) {
            return;
        }
        if (level instanceof ServerLevel server) {
            Soils.fertilize(server, pos.below(), Fertilizer.BONE_MEAL);
            event.getStack().shrink(1);
        }
        event.setSuccessful(true);
    }

    private static BlockPos farmlandAt(Level level, BlockPos pos) {
        if (level.getBlockState(pos).is(Blocks.FARMLAND)) return pos;
        return isCrop(level.getBlockState(pos)) && level.getBlockState(pos.below()).is(Blocks.FARMLAND) ? pos.below() : null;
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        ItemStack held = event.getItemStack();
        if (!Soils.enabled(level) || !player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return;
        BlockState state = level.getBlockState(pos);

        if (held.is(Items.TORCH) && LifeEvents.isBrush(state) && isSoil(level.getBlockState(pos.below()))) {
            // 刀耕火种
            cancel(event);
            if (level instanceof ServerLevel server) {
                server.removeBlock(pos, false);
                LifeEvents.burnEffects(server, pos);
                if (!Soils.slashAndBurn(server, pos.below())) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.already_burned"), true);
                }
            }
            return;
        }
        BlockPos farmland = farmlandAt(level, pos);
        if (farmland == null) return;
        Fertilizer fertilizer = Soils.fertilizerOf(held);
        // 骨粉施在作物上走 BonemealEvent（发射器也走那里），这里只管直接施在耕地上的。
        if (fertilizer != null && !(held.is(Items.BONE_MEAL) && !farmland.equals(pos))) {
            cancel(event);
            if (level instanceof ServerLevel server) {
                Soils.fertilize(server, farmland, fertilizer);
                held.consume(1, player);
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER, farmland.getX() + 0.5, farmland.getY() + 1.1,
                        farmland.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0);
                server.playSound(null, farmland, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
                player.displayClientMessage(LifeEvents.soilReport(Soils.get(level, farmland)), true);
            }
        } else if (held.isEmpty() && player.isShiftKeyDown() && event.getHand() == InteractionHand.MAIN_HAND) {
            // 蹲下空手摸一把土，看看肥力
            cancel(event);
            if (!level.isClientSide()) {
                player.displayClientMessage(LifeEvents.soilReport(Soils.get(level, farmland)), true);
            }
        }
    }

    private static boolean isSoil(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(Blocks.FARMLAND);
    }

    private static void cancel(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
    }

    private SoilEvents() {}
}
