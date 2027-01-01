package com.trtr.life;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.process.CropNeeds;
import com.trtr.process.Nutrients;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Needs;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.Strain;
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
import net.neoforged.neoforge.event.level.block.CropGrowEvent;

/**
 * 土壤肥力接到世界里的地方（docs/020 第三节）：收获按产量系数折算，拿走多少扣多少，种子带着养分落土，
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
        Soil soil = Soils.get(level, cropPos.below());
        return SoilRules.yieldFactor(soil, needsOf(level.getBlockState(cropPos)).of(Strain.parse(soil.strain())))
                * Soils.yieldMultiplier(level, cropPos.below());
    }

    /** 沼泽地的水就在脚下，不挖沟，根沤着，只剩这么多。水稻不怕。 */
    private static final double SODDEN = 0.5;

    static double soddenFactor(Level level, BlockPos farmland, BlockState crop) {
        if (crop.is(LifeGaps.RICE_CROP.get()) || !level.getBiome(farmland).is(net.neoforged.neoforge.common.Tags.Biomes.IS_SWAMP)) return 1;
        return new Drains(level).outlet(farmland) == null ? SODDEN : 1;
    }

    /** 这粒种子是什么品种。寻常的种子没有这一项。 */
    public static Strain strainOf(ItemStack seed) {
        return Strain.parse(seed.getOrDefault(LifeModule.STRAIN.get(), ""));
    }

    private static ItemStack ofStrain(ItemStack seed, Strain strain) {
        if (!strain.common()) seed.set(LifeModule.STRAIN.get(), strain.code());
        return seed;
    }

    /** 一次收获落在哪块土上、按哪种作物结算、熟了没有。 */
    private record Plot(BlockPos ground, Needs needs, boolean ripe) {}

    /**
     * 掉下来的这一方块从哪块地里长出来（不是地里长的返回 null）：作物记在脚下的耕地；西瓜、南瓜记在旁边熟透的藤脚下的耕地；
     * 甘蔗每一节记在根下那块土。瓜被挖掉的那一刻，连着的藤已经变回熟透的普通藤，所以两种藤都认。
     */
    private static Plot plot(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return tilled(level, pos.below()) ? new Plot(pos.below(), needsOf(state), crop.isMaxAge(state)) : null;
        }
        if (state.getBlock() instanceof StemBlock) {
            return tilled(level, pos.below()) ? new Plot(pos.below(), needsOf(state), false) : null;
        }
        if (state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) {
            var stem = state.is(Blocks.MELON) ? Blocks.MELON_STEM : Blocks.PUMPKIN_STEM;
            var attached = state.is(Blocks.MELON) ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM;
            for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos vine = pos.relative(side);
                BlockState at = level.getBlockState(vine);
                boolean bearing = at.is(attached) && at.getValue(net.minecraft.world.level.block.AttachedStemBlock.FACING) == side.getOpposite()
                        || at.is(stem) && at.getValue(StemBlock.AGE) == StemBlock.MAX_AGE;
                if (bearing && tilled(level, vine.below())) return new Plot(vine.below(), needsOf(stem.defaultBlockState()), true);
            }
            return null;
        }
        if (state.is(Blocks.SUGAR_CANE)) {
            BlockPos ground = caneGround(level, pos);
            return ground == null ? null : new Plot(ground, CropNeeds.SUGAR_CANE, true);
        }
        return null;
    }

    /** 耕地；刚被踩回泥土的那一块也算，账还在。 */
    private static boolean tilled(Level level, BlockPos ground) {
        BlockState soil = level.getBlockState(ground);
        return soil.is(Blocks.FARMLAND) || soil.is(Blocks.DIRT) && Soils.hasRecord(level, ground);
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

    /** 一茬麦子的秸秆，折成植物纤维。 */
    private static final int STRAW = 2;

    /**
     * 结算一次收获：收成按产量系数折算，拿走的每一件里有多少氮磷钾，地里就少多少。玩家、居民、机器、菜园收的走同一条。
     * 没熟就拔的，把带下去的种子连同里面的养分拿回来。不在地里、规则关着时只加上秸秆。
     */
    public static List<ItemStack> settleHarvest(ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> found) {
        List<ItemStack> drops = new ArrayList<>(found);
        if (state.is(Blocks.WHEAT) && ((CropBlock) state.getBlock()).isMaxAge(state)) drops.add(new ItemStack(TRTRItems.PLANT_FIBER.get(), STRAW));
        Plot plot = Soils.enabled(level) ? plot(level, pos, state) : null;
        if (plot == null) return drops;
        Soil soil = Soils.get(level, plot.ground());
        if (!plot.ripe()) {
            Soils.set(level, plot.ground(), soil.with(soil.store().minus(PlantFood.ofAll(drops)).positive()).sownWith(Strain.COMMON));
            Strain strain = Strain.parse(soil.strain());
            if (!strain.common()) for (ItemStack stack : drops) if (isSeedOf(level, pos, state, stack)) ofStrain(stack, strain);
            return drops;
        }
        Strain strain = state.getBlock() instanceof CropBlock ? Strain.parse(soil.strain()) : Strain.COMMON;
        Needs needs = plot.needs().of(strain);
        double grown = SoilRules.yieldFactor(soil, needs) * Soils.yieldMultiplier(level, plot.ground());
        double factor = grown * strain.bears();
        Item seed = state.getBlock() instanceof CropBlock crop ? crop.getCloneItemStack(level, pos, state).getItem() : Items.AIR;
        List<ItemStack> kept = reaped(drops, seed, state.is(Blocks.SUGAR_CANE), factor, level.random::nextDouble);
        // 庄稼要的总是比带走的多，平常够；零头进位进出来的、时运多掉出来的，以地里除了那一粒种子真还有的为限。
        Nutrients one = drops.stream().anyMatch(stack -> stack.is(seed)) ? PlantFood.of(new ItemStack(seed)) : Nutrients.NONE;
        double share = SoilRules.affords(soil.with(soil.store().minus(one).positive()), needs, PlantFood.ofAll(kept).minus(one).positive());
        if (share < 1) kept = reaped(kept, seed, state.is(Blocks.SUGAR_CANE), share, () -> 1);
        FieldStake.record(level, plot.ground(), state, kept, grown);
        Soils.set(level, plot.ground(), SoilRules.harvest(soil, needs, PlantFood.ofAll(kept), grown).sownWith(Strain.COMMON));
        for (ItemStack stack : kept) if (stack.is(seed)) ofStrain(stack, strain);
        return kept;
    }

    /** 掉落物按 factor 折算。种下去的那一粒总收得回来；地再贫，砍下的这一节甘蔗也还在手里（它的肥一半来自水边的水）。 */
    private static List<ItemStack> reaped(List<ItemStack> drops, Item seed, boolean cane, double factor, java.util.function.DoubleSupplier roll) {
        List<ItemStack> kept = new ArrayList<>();
        boolean sown = false;
        for (ItemStack stack : drops) {
            int sure = cane || stack.is(seed) && !sown ? 1 : 0;
            sown |= stack.is(seed);
            int count = sure + SoilRules.scaledCount(stack.getCount() - sure, factor, roll.getAsDouble());
            if (count > 0) kept.add(stack.copyWithCount(count));
        }
        return kept;
    }

    @SubscribeEvent
    public static void onHarvest(BlockDropsEvent event) {
        ServerLevel level = event.getLevel();
        BlockState state = event.getState();
        BlockPos pos = event.getPos();
        if (!isCrop(state) && !state.is(Blocks.MELON) && !state.is(Blocks.PUMPKIN) && !state.is(Blocks.SUGAR_CANE)) return;
        var settled = settleHarvest(level, pos, state, event.getDrops().stream().map(ItemEntity::getItem).toList());
        event.getDrops().clear();
        for (ItemStack stack : settled) {
            ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            drop.setDefaultPickUpDelay();
            event.getDrops().add(drop);
        }
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) return;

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
        // The event hands over the block, not the seed: it is still in the hand of whoever planted it.
        ItemStack seed = ItemStack.EMPTY;
        if (event.getEntity() instanceof net.minecraft.world.entity.LivingEntity planter) {
            for (InteractionHand hand : InteractionHand.values()) {
                if (seed.isEmpty() && isSeedOf(level, event.getPos(), event.getPlacedBlock(), planter.getItemInHand(hand))) seed = planter.getItemInHand(hand);
            }
        }
        sown(level, event.getPos(), seed, event.getEntity() instanceof Player);
    }

    private static boolean isSeedOf(ServerLevel level, BlockPos pos, BlockState crop, ItemStack stack) {
        return !stack.isEmpty() && stack.is(crop.getBlock().getCloneItemStack(level, pos, crop).getItem());
    }

    /**
     * pos 刚种上 seed：种子里的养分回到地里，长出来的是它的品种。居民和机器种的也要说一声。
     *
     * @param watched 亲手种、亲手收的田里，偶尔有一株和邻居不一样，留得下来；居民和机器混着收，不挑
     */
    public static void sown(ServerLevel level, BlockPos pos, ItemStack seed, boolean watched) {
        BlockState crop = level.getBlockState(pos);
        BlockPos ground = pos.below();
        if (!isCrop(crop) || !level.getBlockState(ground).is(Blocks.FARMLAND) || !Soils.enabled(level)) return;
        ItemStack one = crop.getBlock().getCloneItemStack(level, pos, crop);
        Strain strain = crop.getBlock() instanceof CropBlock ? strainOf(seed) : Strain.COMMON;
        if (watched && crop.getBlock() instanceof CropBlock) strain = strain.sprout(level.random.nextDouble(), level.random.nextDouble());
        Soils.set(level, ground, SoilRules.apply(Soils.get(level, ground), PlantFood.dose(one)).sownWith(strain));
    }

    public static void sown(ServerLevel level, BlockPos pos, ItemStack seed) {
        sown(level, pos, seed, false);
    }

    /** 同上，种的是寻常的种子。 */
    public static void sown(ServerLevel level, BlockPos pos) {
        sown(level, pos, ItemStack.EMPTY, false);
    }

    /** 这个品种长什么样：叶上挂蜡粉的耐盐，苗贴着地长的耐寒，抽穗早的早熟，秆矮穗大的多产。寻常的返回 null。 */
    public static net.minecraft.network.chat.MutableComponent describe(Strain strain) {
        if (strain.common()) return null;
        var text = net.minecraft.network.chat.Component.empty();
        for (Strain.Trait trait : Strain.Trait.values()) {
            if (strain.of(trait) == 0) continue;
            if (!text.getSiblings().isEmpty()) text.append(net.minecraft.network.chat.Component.translatable("describe.trtr.separator"));
            text.append(net.minecraft.network.chat.Component.translatable("strain.trtr." + trait.name().toLowerCase(java.util.Locale.ROOT)));
            if (strain.of(trait) > 1) text.append(" ×" + strain.of(trait));
        }
        return text;
    }

    /** 冷了长得慢，冷到头就不长；早熟的品种、暖和的地方快一点。 */
    @SubscribeEvent
    public static void onGrow(CropGrowEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isCrop(event.getState()) || !Soils.enabled(level)) return;
        if (level.random.nextDouble() >= pace(level, event.getPos(), event.getState())) event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
    }

    @SubscribeEvent
    public static void onGrown(CropGrowEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Soils.enabled(level)) return;
        BlockState grown = level.getBlockState(event.getPos());
        if (!(grown.getBlock() instanceof CropBlock crop) || crop.isMaxAge(grown)) return;
        if (level.random.nextDouble() < pace(level, event.getPos(), grown) - 1) level.setBlock(event.getPos(), crop.getStateForAge(crop.getAge(grown) + 1), 2);
    }

    /** 这一株此刻长得多快，平原上寻常的品种是 1。 */
    static double pace(ServerLevel level, BlockPos pos, BlockState crop) {
        Strain strain = crop.getBlock() instanceof CropBlock ? Strain.parse(Soils.get(level, pos.below()).strain()) : Strain.COMMON;
        return SoilRules.warmthFactor(com.trtr.fluid.Atmosphere.dailyK(level, pos), needsOf(crop).of(strain)) * strain.hurries() * Greenhouses.paceFactor(level, pos);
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
            Soils.fertilize(server, pos.below(), event.getStack());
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

        if (held.getItem() instanceof LifeItems.SickleItem sickle && (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS))) {
            // 拿镰刀割草：一下一片，留着茬
            if (level instanceof ServerLevel server) {
                ItemStack hay = Pasture.mow(server, state.is(Blocks.GRASS_BLOCK) ? pos : pos.below(), sickle.radius());
                if (hay.isEmpty()) return;
                cancel(event);
                com.trtr.crafting.KnappingMenu.give(player, hay);
                held.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(event.getHand()));
                player.swing(event.getHand(), true);
                server.playSound(null, pos, SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 1.0F, 0.9F);
            }
            return;
        }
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
        // 骨粉施在作物上走 BonemealEvent（发射器也走那里），这里只管直接施在耕地上的。
        if (Soils.isFertilizer(held) && !(held.is(Items.BONE_MEAL) && !farmland.equals(pos))) {
            cancel(event);
            if (level instanceof ServerLevel server) {
                Soils.fertilize(server, farmland, held);
                held.consume(1, player);
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER, farmland.getX() + 0.5, farmland.getY() + 1.1,
                        farmland.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0);
                server.playSound(null, farmland, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
                player.displayClientMessage(SoilSample.feel(server, farmland), true);
            }
        } else if (held.is(net.minecraft.tags.ItemTags.SHOVELS) && player.isShiftKeyDown() && level.getBlockState(farmland).is(Blocks.FARMLAND)) {
            // 蹲下拿锹铲一袋土样
            cancel(event);
            if (level instanceof ServerLevel server) {
                com.trtr.crafting.KnappingMenu.give(player, SoilSample.dug(server, farmland));
                held.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(event.getHand()));
                server.playSound(null, farmland, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else if (held.isEmpty() && player.isShiftKeyDown() && event.getHand() == InteractionHand.MAIN_HAND) {
            // 蹲下空手抓一把土，翻翻叶子
            cancel(event);
            if (level instanceof ServerLevel server) player.displayClientMessage(SoilSample.feel(server, farmland), true);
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
