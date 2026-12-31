package com.trtr.life;

import java.util.Set;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.ProtectionRules.Hazard;
import com.trtr.process.StoneAge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 石器时代补全的手上工序、动物和植物的额外掉落、篝火添柴规则、防护装备对原版伤害的减免（docs/020）。
 * 右键事件用高优先级，排在 M0 的 SurvivalInteractions 之前，这样"潜行 + 刮刀割口""潜行 + 木棍烤尖"
 * 不会被它的去皮、点火把抢走；不潜行时它的行为不变。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LifeEvents {
    private static final int COOLDOWN = 10;
    private static final Set<Block> GRASSES = Set.of(Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN);
    /** 刀耕火种能烧掉的植被。 */
    private static final Set<Block> BRUSH = Set.of(Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN,
            Blocks.DEAD_BUSH, Blocks.SWEET_BERRY_BUSH);
    private static final int FUEL_SCAN_INTERVAL = 100;
    private static final int FUEL_SCAN_CHUNKS = 3;

    public static boolean isCutter(ItemStack stack) {
        return TRTRItems.isKnife(stack) || LifeModule.isScraper(stack);
    }

    private static void consume(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        ItemStack held = event.getItemStack();
        BlockState state = level.getBlockState(pos);
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return;
        boolean ready = !player.getCooldowns().isOnCooldown(held.getItem());

        if (isCutter(held) && player.isShiftKeyDown() && state.is(Blocks.SPRUCE_LOG)
                && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y) {
            // 割口取树脂
            consume(event);
            if (level instanceof ServerLevel && ready) {
                Direction cut = event.getFace() != null && event.getFace().getAxis().isHorizontal()
                        ? event.getFace() : player.getDirection().getOpposite();
                level.setBlock(pos, LifeModule.TAPPED_LOG.get().defaultBlockState().setValue(FacingBlock.FACING, cut), 3);
                held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
                player.getCooldowns().addCooldown(held.getItem(), COOLDOWN);
                level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1.0F, 0.8F);
            }
        } else if (TRTRItems.isKnife(held) && state.is(BlockTags.LOGS)) {
            // 去皮时顺带得到树皮；去皮本身仍由 SurvivalInteractions 完成，这里不取消事件。
            if (level instanceof ServerLevel && ready && !player.hasInfiniteMaterials()
                    && state.getToolModifiedState(new UseOnContext(player, event.getHand(), event.getHitVec()),
                            ItemAbilities.AXE_STRIP, true) != null) {
                KnappingMenu.give(player, new ItemStack(LifeModule.BARK.get()));
            }
        } else if (held.is(Items.STICK) && player.isShiftKeyDown() && LifeItems.isLitCampfire(state)) {
            // 木棍烤硬尖端
            consume(event);
            if (level instanceof ServerLevel && ready) {
                held.consume(1, player);
                KnappingMenu.give(player, new ItemStack(LifeModule.DIGGING_STICK.get()));
                player.getCooldowns().addCooldown(Items.STICK, COOLDOWN);
            }
        } else if (held.is(TRTRItems.LOOSE_STONE.get()) && LifeItems.isLitCampfire(state)) {
            // 烧石头：石煮法用
            consume(event);
            if (level instanceof ServerLevel && ready) {
                held.consume(1, player);
                ItemStack stone = new ItemStack(LifeModule.HOT_STONE.get());
                stone.set(LifeModule.HOT_UNTIL.get(), level.getGameTime() + StoneAge.HOT_STONE_TICKS);
                KnappingMenu.give(player, stone);
                player.getCooldowns().addCooldown(held.getItem(), COOLDOWN);
            }
        } else if (isCampfireFuel(held) && state.is(Blocks.CAMPFIRE)
                && level.getGameRules().getBoolean(LifeModule.RULE_CAMPFIRE_FUEL)) {
            if (level instanceof ServerLevel server ? addFuel(server, pos, state, held, player) : true) {
                consume(event);
            }
        }
    }

    public static boolean isCampfireFuel(ItemStack stack) {
        return stack.is(TRTRItems.FIREWOOD.get()) || stack.is(ItemTags.LOGS_THAT_BURN);
    }

    /** 添柴规则：燃着的篝火顺延 5 分钟；灰烬里还有火种的，添柴即复燃。返回是否用掉了柴。 */
    public static boolean addFuel(ServerLevel level, BlockPos pos, BlockState state, ItemStack fuel, Player player) {
        BlockEntity campfire = level.getBlockEntity(pos);
        if (campfire == null) return false;
        long now = level.getGameTime();
        long record = campfire.getData(LifeModule.CAMPFIRE_FUEL.get());
        if (state.getValue(CampfireBlock.LIT)) {
            campfire.setData(LifeModule.CAMPFIRE_FUEL.get(), StoneAge.refuel(record > 0 ? record : now, now));
        } else if (record < 0 && StoneAge.embersAlive(-record, now) && !state.getValue(CampfireBlock.WATERLOGGED)) {
            level.setBlock(pos, state.setValue(CampfireBlock.LIT, true), 3);
            campfire.setData(LifeModule.CAMPFIRE_FUEL.get(), now + StoneAge.FUEL_TICKS);
            level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.7F, 1.0F);
        } else {
            return false;
        }
        fuel.consume(1, player);
        return true;
    }

    /** 添柴规则的一步：燃着而没有记录的篝火从现在起算一份柴；烧完的熄灭，留下灰烬和一份草木灰。 */
    public static void stepCampfire(ServerLevel level, BlockPos pos, BlockEntity campfire) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.CAMPFIRE) || !state.getValue(CampfireBlock.LIT)) return;
        long now = level.getGameTime();
        long record = campfire.getData(LifeModule.CAMPFIRE_FUEL.get());
        if (record <= 0) {
            campfire.setData(LifeModule.CAMPFIRE_FUEL.get(), now + StoneAge.FUEL_TICKS);
        } else if (StoneAge.burnedOut(record, now)) {
            level.setBlock(pos, state.setValue(CampfireBlock.LIT, false), 3);
            campfire.setData(LifeModule.CAMPFIRE_FUEL.get(), -now);
            Block.popResource(level, pos, new ItemStack(LifeModule.WOOD_ASH.get()));
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.0F);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % FUEL_SCAN_INTERVAL != 0
                || !level.getGameRules().getBoolean(LifeModule.RULE_CAMPFIRE_FUEL)) {
            return;
        }
        Set<Long> seen = new java.util.HashSet<>();
        for (ServerPlayer player : level.players()) {
            int cx = player.chunkPosition().x;
            int cz = player.chunkPosition().z;
            for (int x = cx - FUEL_SCAN_CHUNKS; x <= cx + FUEL_SCAN_CHUNKS; x++) {
                for (int z = cz - FUEL_SCAN_CHUNKS; z <= cz + FUEL_SCAN_CHUNKS; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null || !seen.add(chunk.getPos().toLong())) continue;
                    for (BlockEntity entity : java.util.List.copyOf(chunk.getBlockEntities().values())) {
                        if (entity instanceof CampfireBlockEntity) stepCampfire(level, entity.getBlockPos(), entity);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack tool = event.getItemStack();
        if (!isCutter(tool)) return;
        ItemStack other = player.getItemInHand(LifeItems.other(event.getHand()));
        ItemStack result;
        if (other.is(Items.BONE)) {
            result = new ItemStack(LifeModule.BONE_NEEDLE.get());
        } else if (other.is(TRTRItems.HIDE.get()) && LifeModule.isScraper(tool)) {
            result = new ItemStack(TRTRItems.SCRAPED_HIDE.get()); // 刮刀刮皮由 SurvivalInteractions 处理
        } else {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!player.level().isClientSide() && !player.getCooldowns().isOnCooldown(tool.getItem())) {
            other.consume(1, player);
            KnappingMenu.give(player, result);
            net.minecraft.world.item.Item used = tool.getItem();
            tool.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
            // 黑曜石片比燧石锋利：快一倍（docs/020 材料）。
            player.getCooldowns().addCooldown(used, used == LifeGaps.OBSIDIAN_FLAKE.get() ? COOLDOWN / 2 : COOLDOWN);
        }
    }

    @SubscribeEvent
    public static void onAnimalDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || entity.getType().is(EntityTypeTags.UNDEAD)
                || (entity instanceof AgeableMob mob && mob.isBaby())) {
            return;
        }
        boolean large = entity instanceof Cow || entity instanceof AbstractHorse || entity instanceof Hoglin
                || entity instanceof PolarBear;
        boolean fatty = entity instanceof Cow || entity instanceof Pig || entity instanceof Sheep
                || entity instanceof Hoglin || entity instanceof PolarBear;
        if (large) drop(event, LifeModule.SINEW.get(), 1 + level.random.nextInt(2));
        if (entity instanceof Cow && level.random.nextBoolean()) drop(event, LifeModule.HORN.get(), 1);
        if (fatty) drop(event, LifeModule.RAW_FAT.get(), 1);
    }

    private static void drop(LivingDropsEvent event, Item item, int count) {
        LivingEntity entity = event.getEntity();
        event.getDrops().add(new ItemEntity(entity.level(), entity.getX(), entity.getY(), entity.getZ(),
                new ItemStack(item, count)));
    }

    /** 赭石的正经出处：铁帽和红土。 */
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> OCHRE_EARTH = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "ochre_earth"));

    @SubscribeEvent
    public static void onPlantDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || player.isCreative()) return;
        ServerLevel level = event.getLevel();
        BlockState state = event.getState();
        var random = level.random;
        if ((state.is(Blocks.RED_SAND) || state.is(Blocks.TERRACOTTA) || state.is(OCHRE_EARTH)) && random.nextFloat() < 0.25F) {
            add(event, LifeModule.OCHRE.get());
        }
        if (event.getTool().getItem() instanceof ShearsItem) return;
        if ((state.is(Blocks.VINE) || state.is(Blocks.DEAD_BUSH)) && random.nextFloat() < 0.5F) {
            add(event, LifeModule.WITHE.get());
        }
        if (GRASSES.contains(state.getBlock())) {
            float roll = random.nextFloat();
            if (roll < 0.03F) add(event, LifeModule.BARLEY.get());
            else if (roll < 0.05F) add(event, LifeModule.BEAN.get());
            else if (roll < 0.07F) add(event, LifeModule.FLAX_SEEDS.get());
            else if (roll < 0.09F) add(event, LifeModule.HEMP_SEEDS.get());
            else if (roll < 0.10F) add(event, LifeModule.GOURD_SEEDS.get());
        }
    }

    private static void add(BlockDropsEvent event, Item item) {
        BlockPos pos = event.getPos();
        event.getDrops().add(new ItemEntity(event.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                new ItemStack(item)));
    }

    /** 草铺能睡但不设重生点。 */
    @SubscribeEvent
    public static void onSetSpawn(PlayerSetSpawnEvent event) {
        BlockPos pos = event.getNewSpawn();
        if (pos != null && event.getEntity().level().getBlockState(pos).is(LifeModule.GRASS_BED.get())) {
            event.setCanceled(true);
        }
    }

    /** 原版伤害里对应工业危害的那几种；别的模块的危害自己调用 Protection.reduces。 */
    public static Hazard hazardOf(DamageSource source) {
        if (source.is(DamageTypes.HOT_FLOOR)) return Hazard.HOT_GROUND;
        if (source.is(DamageTypes.FALLING_BLOCK) || source.is(DamageTypes.FALLING_STALACTITE)
                || source.is(DamageTypes.FALLING_ANVIL)) {
            return Hazard.FALLING_ROCK;
        }
        return null;
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Hazard hazard = hazardOf(event.getSource());
        if (hazard == null) return;
        double reduced = Protection.reduces(player, hazard);
        if (reduced <= 0) return;
        Protection.wear(player, hazard);
        if (reduced >= 1) {
            event.setCanceled(true);
        } else {
            event.setAmount((float) (event.getAmount() * (1 - reduced)));
        }
    }

    /** 刀耕火种（由 SoilEvents 调用）：烧掉这格植被，冒烟。 */
    static boolean isBrush(BlockState state) {
        return BRUSH.contains(state.getBlock()) || state.is(BlockTags.SAPLINGS);
    }

    static void burnEffects(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.01);
        level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0.01);
        level.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    static Component soilReport(com.trtr.process.SoilRules.Soil soil) {
        return Component.translatable("message.trtr.soil", Math.round(soil.n()), Math.round(soil.p()), Math.round(soil.k()),
                String.format(java.util.Locale.ROOT, "%.1f", soil.ph()));
    }

    private LifeEvents() {}
}
