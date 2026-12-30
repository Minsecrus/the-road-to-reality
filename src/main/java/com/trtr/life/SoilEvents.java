package com.trtr.life;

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

    /** 一次收获落在哪块土上、按哪种作物结算。 */
    private record Plot(BlockPos ground, Needs needs) {}

    /**
     * 掉下来的这一方块算不算收成（不算返回 null）：熟了的作物记在脚下的耕地；西瓜、南瓜记在旁边熟透的藤脚下的耕地；
     * 甘蔗每一节记在根下那块土。瓜被挖掉的那一刻，连着的藤已经变回熟透的普通藤，所以两种藤都认。
     */
    private static Plot plot(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state) && level.getBlockState(pos.below()).is(Blocks.FARMLAND) ? new Plot(pos.below(), needsOf(state)) : null;
        }
        if (state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) {
            var stem = state.is(Blocks.MELON) ? Blocks.MELON_STEM : Blocks.PUMPKIN_STEM;
            var attached = state.is(Blocks.MELON) ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM;
            for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos vine = pos.relative(side);
                BlockState at = level.getBlockState(vine);
                boolean bearing = at.is(attached) && at.getValue(net.minecraft.world.level.block.AttachedStemBlock.FACING) == side.getOpposite()
                        || at.is(stem) && at.getValue(StemBlock.AGE) == StemBlock.MAX_AGE;
                if (bearing && level.getBlockState(vine.below()).is(Blocks.FARMLAND)) return new Plot(vine.below(), needsOf(stem.defaultBlockState()));
            }
            return null;
        }
        if (state.is(Blocks.SUGAR_CANE)) {
            BlockPos ground = caneGround(level, pos);
            return ground == null ? null : new Plot(ground, CropNeeds.SUGAR_CANE);
        }
        return null;
    }

    /** 甘蔗根下的土；下面的几节可能刚被挖掉。 */
    private static BlockPos caneGround(Level level, BlockPos cane) {
        BlockPos below = cane.below();
        for (int i = 0; i < 4; i++, below = below.below()) {
            BlockState at = level.getBlockState(below);
            if (!at.is(Blocks.SUGAR_CANE) && !at.isAir()) return isCaneSoil(at) ? below : null;
        }
        return null;
    }

    private static boolean isCaneSoil(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND);
    }

    /**
     * 结算一次收获：收成按产量系数折算，土壤扣掉这一茬带走的。玩家、居民、机器收的走同一条。
     * 不是收成（没熟、不在耕地上、规则关着）时原样返回。
     */
    public static java.util.List<ItemStack> settleHarvest(ServerLevel level, BlockPos pos, BlockState state, java.util.List<ItemStack> drops) {
        Plot plot = Soils.enabled(level) ? plot(level, pos, state) : null;
        if (plot == null) return drops;
        Soil soil = Soils.get(level, plot.ground());
        double factor = SoilRules.yieldFactor(soil, plot.needs()) * Soils.yieldMultiplier(level, plot.ground());
        Item seed = state.getBlock() instanceof CropBlock crop ? crop.getCloneItemStack(level, pos, state).getItem() : Items.AIR;
        boolean seedIsProduce = drops.stream().allMatch(stack -> stack.is(seed));
        boolean keptOne = false;
        java.util.List<ItemStack> kept = new java.util.ArrayList<>();
        for (ItemStack stack : drops) {
            if (stack.is(seed) && !seedIsProduce) { // 种子照常，减的是收成
                kept.add(stack);
                continue;
            }
            int count = SoilRules.scaledCount(stack.getCount(), factor, level.random.nextDouble());
            if (stack.is(seed) && !keptOne) {
                count = Math.max(1, count); // 至少留一份种
                keptOne = true;
            }
            if (state.is(Blocks.SUGAR_CANE)) count = Math.max(1, count); // 地再贫，砍下的这一节也还在手里
            if (count > 0) kept.add(stack.copyWithCount(count));
        }
        Soils.set(level, plot.ground(), SoilRules.harvest(soil, plot.needs(), Perishables.today(level)));
        return kept;
    }

    @SubscribeEvent
    public static void onHarvest(BlockDropsEvent event) {
        ServerLevel level = event.getLevel();
        BlockState state = event.getState();
        BlockPos pos = event.getPos();
        if (!Soils.enabled(level) || plot(level, pos, state) == null) return;
        var settled = settleHarvest(level, pos, state, event.getDrops().stream().map(ItemEntity::getItem).toList());
        event.getDrops().clear();
        for (ItemStack stack : settled) {
            ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            drop.setDefaultPickUpDelay();
            event.getDrops().add(drop);
        }
        if (!(state.getBlock() instanceof CropBlock)) return;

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
        if (level.getBlockState(pos).is(Blocks.SUGAR_CANE)) return caneGround(level, pos); // 甘蔗的肥施在根下的土里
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
