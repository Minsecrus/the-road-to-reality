package com.trtr.rockbreak;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.handwork.HandWork;
import com.trtr.item.HammerItem;
import com.trtr.process.RockDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 破岩模块的事件接线：采掘速度、岩面上的右键作用、水与火的邻接、挖掘触发的顶板判定、每秒步进。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class RockBreakEvents {
    private static final int HAMMER_COOLDOWN = 10;
    /** 手打钢钎一秒一锤（4/击）；风钻不靠冷却，按住右键每 4 刻一击（20/秒）。 */
    private static final int DRILL_COOLDOWN = 20;
    private static final int CRACK_REFRESH_TICKS = 100;

    /** 损伤越高挖得越快：速度再乘 1 + D ÷ 50。客户端用同步过来的损伤值，两边一致。 */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        event.getPosition().ifPresent(pos -> {
            float damage = RockBreak.damageAt(event.getEntity().level(), pos);
            if (damage > 0) {
                event.setNewSpeed(event.getNewSpeed() * (float) RockDamage.speedMultiplier(damage));
            }
        });
    }

    private static boolean isWaterBottle(ItemStack stack) {
        return stack.is(Items.POTION)
                && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
    }

    private static boolean otherHandIsHammerWork(Player player, InteractionHand hand) {
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        return HandWork.CRUSH.takes(other) || TRTRItems.CastShape.ofHead(other) != null;
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!RockBreak.isNaturalRock(state)) return;
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        Direction face = event.getFace() == null ? player.getDirection().getOpposite() : event.getFace();
        boolean hammer = stack.getItem() instanceof HammerItem && !otherHandIsHammerWork(player, event.getHand());
        boolean wedge = stack.is(RockBreakModule.WOODEN_WEDGE.get()) && RockBreak.isLayered(state);
        boolean bottle = isWaterBottle(stack);
        boolean drill = RockBreakModule.isDrill(stack);
        boolean pneumatic = stack.is(RockBreakModule.PNEUMATIC_DRILLS);
        if (!hammer && !wedge && !bottle && !drill && !pneumatic) return;
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (!(level instanceof ServerLevel server)) return;

        if (hammer) {
            // 石锤敲击岩面：强度 0.5，慢
            if (player.getCooldowns().isOnCooldown(stack.getItem())) return;
            RockBreak.damage(server, pos, RockDamage.HAMMER_STRIKE, RockBreak.Cause.HAMMER);
            chips(server, pos, state);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
            player.getCooldowns().addCooldown(stack.getItem(), HAMMER_COOLDOWN);
        } else if (wedge) {
            // 干木楔打进裂纹，等水来
            if (!RockBreak.insertWedge(server, pos)) {
                player.displayClientMessage(Component.translatable(RockBreak.isWedged(server, pos)
                        ? "message.trtr.wedge_already" : "message.trtr.wedge_needs_crack"), true);
                return;
            }
            stack.consume(1, player);
            server.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8F, 1.3F);
            if (RockBreak.touchesWater(server, pos)) RockBreak.quench(server, pos);
        } else if (bottle) {
            if (RockBreak.quench(server, pos)) {
                player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE)));
                server.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else if (pneumatic) {
            // 风钻：20/秒，每击耗压缩空气；不潜行打炮眼（一秒一个），潜行直接破岩
            if (!RockBreak.drawAir(server, player, RockDamage.PNEUMATIC_AIR_PER_STRIKE)) {
                player.displayClientMessage(Component.translatable("message.trtr.pneumatic_no_air"), true);
                return;
            }
            if (player.isSecondaryUseActive()) {
                RockBreak.damage(server, pos, RockDamage.PNEUMATIC_STRIKE, RockBreak.Cause.PNEUMATIC);
            } else {
                RockBreak.drillStrike(server, pos, face, RockDamage.DRILL_HOLE_STRIKES / RockDamage.PNEUMATIC_HOLE_STRIKES);
            }
            chips(server, pos, state);
            server.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.4F, 1.8F);
            if (stack.isDamageableItem()) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        } else {
            if (player.getCooldowns().isOnCooldown(stack.getItem())) return;
            if (stack.is(RockBreakModule.CREATIVE_ROCK_DRILL.get())) {
                RockBreak.makeDrillHole(server, pos, face);
            } else if (player.isSecondaryUseActive()) {
                // 潜行：钢钎直接破岩，4/击
                RockBreak.damage(server, pos, RockDamage.DRILL_STRIKE, RockBreak.Cause.DRILL);
            } else {
                RockBreak.drillStrike(server, pos, face);
            }
            chips(server, pos, state);
            if (stack.isDamageableItem()) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
            player.getCooldowns().addCooldown(stack.getItem(), stack.is(RockBreakModule.CREATIVE_ROCK_DRILL.get()) ? 4 : DRILL_COOLDOWN);
        }
    }

    private static void chips(ServerLevel level, BlockPos pos, BlockState state) {
        level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.9F, 0.8F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.05);
    }

    /** 火源点着了就登记；水到了哪里，旁边的热岩、木楔、炮眼就淬到哪里。 */
    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockState state = event.getState();
        if (RockBreak.isHeatSource(state)) {
            RockBreak.registerHeatSource(level, event.getPos());
        } else if (state.getFluidState().is(FluidTags.WATER)) {
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (Direction side : Direction.values()) {
                cursor.setWithOffset(event.getPos(), side);
                if (!level.isLoaded(cursor)) continue;
                RockData.Cell cell = RockBreak.cell(level, cursor);
                if ((cell != null && (cell.hot() || cell.wedged))
                        || level.getBlockState(cursor).is(RockBreakModule.DRILL_HOLE.get())) {
                    RockBreak.quench(level, cursor);
                }
            }
        }
    }

    /** 方块被玩家挖掉：清掉它的记录，并在下一刻判定周围的顶板。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        RockBreak.clear(level, event.getPos());
        if (RoofCollapse.enabled(level)) RoofCollapse.queueScan(level, event.getPos());
    }

    /** 玩家放下的岩石不参与塌落。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && RockBreak.isNaturalRock(event.getPlacedBlock())) {
            RockBreak.markPlaced(level, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        RoofCollapse.runPendingScans(level);
        long time = level.getGameTime();
        if (time % 20 == 0) {
            RockBreak.stepSecond(level);
            RoofCollapse.tick(level);
        }
        if (time % CRACK_REFRESH_TICKS == 0) RockBreak.refreshCracks(level);
        RockBreak.flushSync(level);
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            RockBreak.chunkLoaded(level, chunk);
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            RockBreak.chunkUnloaded(level, chunk);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) RockBreak.forget(level);
    }

    private RockBreakEvents() {}
}
