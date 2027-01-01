package com.trtr.environment;

import com.trtr.TRTR;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.civ.Civilization;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.knowledge.Milestones;
import com.trtr.process.PollutionRules;
import com.trtr.process.PollutionRules.Load;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3f;

/**
 * 污染模块的事件接线（docs/018「污染与环境」）。每刻开销有上限：只在整秒做事，而且按玩家人数计——
 * 每个玩家每秒至多清点 1 个区块、抽 {@link #CUE_SAMPLES} 个点放表现粒子；掉落物只有泡在水里的那一刻才查标签。
 * <p>
 * 表现全部由服务端发粒子（草叶上的枯黄碎屑、水面上的橙色或绿色浮沫），没有任何客户端代码：
 * 不改方块着色、不改世界里的方块，所以对专用服务端安全，污染散了粒子就停，不留痕迹。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class EnvironmentEvents {
    /** 每个玩家每秒抽几个点放表现粒子。 */
    public static final int CUE_SAMPLES = 6;
    public static final int CUE_RANGE = 12;
    /** 铅、砷负荷多久通知一次慢性中毒接口（秒）。 */
    public static final int EXPOSURE_SECONDS = 5;
    /** "无烟城"多久查一次（秒）。 */
    public static final int SMOKELESS_SECONDS = 60;
    /** 玩家周围清点的范围：5×5 个区块轮着来。 */
    private static final int SURVEY_SPAN = 5;

    private static final DustParticleOptions WITHERED = new DustParticleOptions(new Vector3f(0.78F, 0.66F, 0.22F), 1.0F);
    private static final DustParticleOptions ACID_WATER = new DustParticleOptions(new Vector3f(0.85F, 0.45F, 0.12F), 1.2F);
    /** 水面上银亮的汞珠。 */
    private static final DustParticleOptions QUICKSILVER = new DustParticleOptions(new Vector3f(0.86F, 0.89F, 0.93F), 0.7F);
    private static final DustParticleOptions ALGAE = new DustParticleOptions(new Vector3f(0.30F, 0.62F, 0.18F), 1.2F);

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0 || !Pollution.enabled(level)) {
            return;
        }
        long second = level.getGameTime() / 20;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) {
                continue;
            }
            ChunkPos centre = player.chunkPosition();
            int slot = (int) Math.floorMod(second + player.getId(), (long) SURVEY_SPAN * SURVEY_SPAN);
            Pollution.surveyIfDue(level, new ChunkPos(centre.x + slot % SURVEY_SPAN - SURVEY_SPAN / 2,
                    centre.z + slot / SURVEY_SPAN - SURVEY_SPAN / 2));
            Load load = Pollution.at(level, player.blockPosition());
            cues(level, player, load);
            if (second % EXPOSURE_SECONDS == 0) {
                Pollution.notifyMetalLoad(player);
            }
            if (second % SMOKELESS_SECONDS == 0) {
                checkSmokelessCity(player);
            }
        }
    }

    /** 隐藏成就"无烟城"的钩子：到了电气时代，而周围 5×5 个区块四个量都在起点以下。返回是否授予。 */
    public static boolean checkSmokelessCity(ServerPlayer player) {
        if (Civilization.level(player) < com.trtr.civ.Milestone.ELECTROLYSIS.level() || !Pollution.smokeless(player.serverLevel(), player.blockPosition())) {
            return false;
        }
        Milestones.award(player, SMOKELESS_CITY);
        return true;
    }

    /** 进度节点 trtr:trtr/electric/smokeless_city（知识模块生成）。 */
    public static final String SMOKELESS_CITY = "electric/smokeless_city";

    /** 表现：只发给这个玩家，只在他附近抽样。 */
    private static void cues(ServerLevel level, ServerPlayer player, Load load) {
        int foliage = PollutionRules.foliageStage(load);
        int tint = PollutionRules.waterTint(load);
        boolean stained = PollutionRules.dustSeverity(load) > 0;
        boolean mercury = PollutionRules.mercuryLevel(load) > 0;
        if (foliage == 0 && tint == 0 && !stained && !mercury) {
            return;
        }
        RandomSource random = level.random;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < CUE_SAMPLES; i++) {
            int x = player.getBlockX() + random.nextInt(2 * CUE_RANGE + 1) - CUE_RANGE;
            int z = player.getBlockZ() + random.nextInt(2 * CUE_RANGE + 1) - CUE_RANGE;
            if (!level.isLoaded(cursor.set(x, player.getBlockY(), z))) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            BlockState top = level.getBlockState(cursor.set(x, y - 1, z));
            if (mercury && i % 2 == 0 && top.getFluidState().is(FluidTags.WATER)) {
                level.sendParticles(player, QUICKSILVER, false, x + 0.5, y + 0.05, z + 0.5, 4, 0.3, 0.02, 0.3, 0);
            } else if (tint != 0 && top.getFluidState().is(FluidTags.WATER)) {
                level.sendParticles(player, tint == 1 ? ACID_WATER : ALGAE, false, x + 0.5, y + 0.05, z + 0.5, 3, 0.3, 0.02, 0.3, 0);
            } else if (foliage > 0 && (top.is(BlockTags.LEAVES) || top.is(BlockTags.DIRT) || top.is(BlockTags.CROPS))) {
                level.sendParticles(player, WITHERED, false, x + 0.5, y + 0.1, z + 0.5, foliage, 0.3, 0.1, 0.3, 0);
            } else if (stained && !top.getFluidState().is(FluidTags.WATER)) {
                level.sendParticles(player, ParticleTypes.ASH, false, x + 0.5, y + 0.2, z + 0.5, 2, 0.3, 0.1, 0.3, 0);
            }
        }
    }

    /** 尾矿（物品标签 trtr:waste/fouls_water）丢进水里：冲走了，水也脏了。 */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || item.tickCount % 20 != 0 || !item.isInWater()
                || !(item.level() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = item.getItem();
        if (stack.is(EnvironmentModule.FOULS_WATER) && Pollution.enabled(level)) {
            Pollution.addSludge(level, item.blockPosition(), solids(stack));
            level.sendParticles(ACID_WATER, item.getX(), item.getY() + 0.3, item.getZ(), 8, 0.3, 0.1, 0.3, 0);
            item.discard();
        }
    }

    /** 这一叠东西的全部固体。 */
    public static Mixture solids(ItemStack stack) {
        return Compositions.of(stack).scaled(stack.getCount());
    }

    /** 这一叠尾矿进了水算多少废水当量。 */
    public static double tailingsUnits(ItemStack stack) {
        Mixture solids = Compositions.of(stack);
        return stack.getCount() * PollutionRules.tailingsUnits(Pollution.heavyMetals(solids), solids.totalMoles());
    }

    /** 拿着装了废液的容器左键方块：倒掉。清水不管（陶罐泼水是右键）。 */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }
        if (!event.getLevel().isClientSide() && RedMudBlock.holdsBack(event.getLevel(), event.getPos())) {
            event.getEntity().displayClientMessage(Component.translatable("message.trtr.red_mud_behind"), true);
        }
        ItemStack held = event.getItemStack();
        if (FluidItems.capacity(held) <= 0) {
            return;
        }
        Solution content = FluidItems.content(held);
        if (content.isEmpty() || Pollution.wasteUnits(content) <= 0) {
            return;
        }
        event.setCanceled(true);
        if (event.getLevel() instanceof ServerLevel level) {
            dump(level, event.getEntity(), held, event.getFace() == null ? event.getPos() : event.getPos().relative(event.getFace()));
        }
    }

    /** 把手里容器的东西倒在 pos。返回倒掉的废水当量。 */
    public static double dump(ServerLevel level, Player player, ItemStack held, BlockPos pos) {
        Solution content = FluidItems.content(held);
        if (!player.hasInfiniteMaterials()) {
            FluidItems.setContent(held, Solution.EMPTY);
        }
        double units = Pollution.spill(level, pos, content);
        level.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 12, 0.25, 0.05, 0.25, 0.1);
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 0.9F);
        if (units >= PollutionRules.WATER_ONSET && Pollution.enabled(level)) {
            player.displayClientMessage(Component.translatable("message.trtr.waste_dumped"), true);
        }
        return units;
    }

    /** 拆掉装着液体、又带不走液体的容器：全洒在地上。 */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.getBlockEntity(event.getPos()) instanceof VesselBlockEntity vessel
                && !vessel.kind().portable() && !vessel.solution().isEmpty()) {
            Pollution.spill(level, event.getPos(), vessel.solution());
        }
    }

    /** 脏水里鱼少：自然生成的水生动物按鱼的存活系数抽签。 */
    @SubscribeEvent
    public static void onSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() == MobSpawnType.NATURAL && event.getEntity() instanceof WaterAnimal animal
                && animal.level() instanceof ServerLevel level) {
            double factor = Pollution.fishFactor(level, BlockPos.containing(event.getX(), event.getY(), event.getZ()));
            if (factor < 1 && level.random.nextDouble() >= factor) {
                event.setSpawnCancelled(true);
            }
        }
    }

    /** 钓鱼也一样：钩子所在的水越脏越钓不上来。 */
    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        if (event.getHookEntity().level() instanceof ServerLevel level) {
            double factor = Pollution.fishFactor(level, event.getHookEntity().blockPosition());
            if (factor < 1 && level.random.nextDouble() >= factor) {
                event.setCanceled(true);
                event.getEntity().displayClientMessage(Component.translatable("message.trtr.no_fish"), true);
            }
        }
    }

    private static final java.util.Set<String> HINTS = java.util.Set.of("neutralization_pond", "tailings_pond",
            "sulfide_waste", "ground_slag", "iron_red_pigment", "red_mud");

    @SubscribeEvent
    public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Math.min(1, event.getToolTip().size()),
                    Component.translatable("tooltip.trtr." + id.getPath()).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    private EnvironmentEvents() {}
}
