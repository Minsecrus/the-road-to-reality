package com.trtr.environment;

import com.trtr.life.Soils;
import com.trtr.process.RedMudRules;
import com.trtr.process.SoilRules.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 赤泥（docs/018 废物）：带残碱的稀泥，1～4 层，自己会往低处摊。要在坑里或坝后面堆存：
 * 四面有挡的才待得住，坝被挖开就从缺口淌出去，盖掉田；堆得太深而坝太薄，坝先渗泥（{@link #SEEP}，附近的人看得见、
 * 收到提醒），几分钟里不加厚、不挖低就垮。一层就是一件，淌来淌去件数不变，铲回来还是那么多。
 */
public class RedMudBlock extends Block {
    public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, RedMudRules.MAX_LAYERS);
    /** 0 不漏；1～3 坝在渗，越大越险。 */
    public static final IntegerProperty SEEP = IntegerProperty.create("seep", 0, RedMudRules.SEEPS_BEFORE_BREACH);
    private static final int FLOW_TICKS = 12;
    /** 一层泥顺着泥面至多淌这么远，一次至多看这么多格。 */
    private static final int REACH = 12;
    private static final int SEARCH_CELLS = 200;
    private static final double TOLD_RANGE = 48;

    private static final VoxelShape[] SHAPES = new VoxelShape[RedMudRules.MAX_LAYERS + 1];
    static {
        for (int layers = 1; layers <= RedMudRules.MAX_LAYERS; layers++) SHAPES[layers] = Block.box(0, 0, 0, 16, layers * 4, 16);
    }

    public RedMudBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1).setValue(SEEP, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, SEEP);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    private BlockState layers(int layers) {
        return defaultBlockState().setValue(LAYERS, layers);
    }

    // ---- 堆放

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return state.getValue(LAYERS) < RedMudRules.MAX_LAYERS && context.getItemInHand().is(asItem())
                && (!context.replacingClickedOnBlock() || context.getClickedFace() == Direction.UP);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState there = context.getLevel().getBlockState(context.getClickedPos());
        return layers(there.is(this) ? Math.min(RedMudRules.MAX_LAYERS, there.getValue(LAYERS) + 1) : 1);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, FLOW_TICKS);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState beside, LevelAccessor level, BlockPos pos, BlockPos besidePos) {
        level.scheduleTick(pos, this, FLOW_TICKS);
        return state;
    }

    // ---- 流动

    /** 泥能淌进去的格子：空的、草、庄稼、火把这类挡不住的，还有水。 */
    private static boolean open(Level level, BlockPos pos) {
        if (!level.isLoaded(pos) || level.isOutsideBuildHeight(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.is(EnvironmentModule.RED_MUD.get()) || state.getFluidState().is(FluidTags.LAVA)) return false;
        return state.isAir() || state.canBeReplaced() || state.is(BlockTags.CROPS) || state.getCollisionShape(level, pos).isEmpty();
    }

    /** 泥到了 pos：冲掉那里的东西，压坏下面的田，进了水就弄脏水。 */
    private void arrive(ServerLevel level, BlockPos pos, int layers) {
        BlockState there = level.getBlockState(pos);
        if (there.is(this)) {
            level.setBlock(pos, layers(there.getValue(LAYERS) + layers), 3);
            return;
        }
        if (there.getFluidState().is(FluidTags.WATER)) Pollution.addWastewater(level, pos, layers * RedMudRules.WATER_UNITS_PER_LAYER);
        else if (!there.isAir()) level.destroyBlock(pos, false);
        level.setBlock(pos, layers(layers), 3);
        BlockPos ground = pos.below();
        if (level.getBlockState(ground).is(Blocks.FARMLAND)) {
            Soil soil = Soils.get(level, ground);
            if (Soils.enabled(level) && soil.ph() < RedMudRules.DROWNED_SOIL_PH) {
                Soils.set(level, ground, new Soil(soil.n(), soil.p(), soil.k(), RedMudRules.DROWNED_SOIL_PH, soil.leach(), soil.burned(), soil.fallowSince()));
            }
            level.setBlock(ground, Blocks.DIRT.defaultBlockState(), 3);
        }
    }

    private static void take(ServerLevel level, BlockPos pos, BlockState state, int layers) {
        int left = state.getValue(LAYERS) - layers;
        if (left <= 0) level.removeBlock(pos, false);
        else level.setBlock(pos, state.setValue(LAYERS, left).setValue(SEEP, 0), 3);
    }

    private static int room(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(EnvironmentModule.RED_MUD.get()) ? RedMudRules.MAX_LAYERS - state.getValue(LAYERS) : open(level, pos) ? RedMudRules.MAX_LAYERS : 0;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int layers = state.getValue(LAYERS);
        int room = room(level, pos.below());
        if (room > 0) {
            int falling = Math.min(room, layers);
            take(level, pos, state, falling);
            arrive(level, pos.below(), falling);
            return;
        }
        BlockPos lowest = outlet(level, pos, layers);
        if (lowest == null) return;
        take(level, pos, state, 1);
        arrive(level, lowest, 1);
        level.playSound(null, pos, SoundEvents.MUD_STEP, SoundSource.BLOCKS, 0.7F, 0.7F);
    }

    /**
     * 这一格的一层该往哪儿去：挨着的落差先漫下去；不然顺着连成片的泥（至多 {@link #REACH} 格）找最近的、低两层以上的地方。
     * 稀泥几乎不留坡，所以一处缺口能淌出很远，池子里的泥面也自己找平。
     */
    private static BlockPos outlet(Level level, BlockPos pos, int layers) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos beside = pos.relative(side);
            int room = room(level, beside);
            if (room > 0 && RedMudRules.spreads(layers, RedMudRules.MAX_LAYERS - room, room(level, beside.below()) > 0)) return beside;
        }
        if (layers < 2) return null;
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(java.util.Set.of(pos));
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>(java.util.List.of(pos));
        while (!queue.isEmpty() && seen.size() < SEARCH_CELLS) {
            BlockPos from = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos at = from.relative(side);
                if (at.distManhattan(pos) > REACH || !seen.add(at)) continue;
                int room = room(level, at);
                if (room > 0 && RedMudRules.spreads(layers, RedMudRules.MAX_LAYERS - room, false)) return at;
                if (level.getBlockState(at).is(EnvironmentModule.RED_MUD.get())) queue.add(at);
            }
        }
        return null;
    }

    // ---- 坝

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(LAYERS) == RedMudRules.MAX_LAYERS;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        inspect(level, pos);
    }

    /**
     * 看一遍挡着这块泥的坝：够厚就把渗漏清掉；不够就加重一档并提醒附近的人，渗满了还没修，坝就垮。
     * 返回这之后渗到第几档，垮了是 -1。随机刻调用（平均一分多钟一次），测试直接调用。
     */
    public static int inspect(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(EnvironmentModule.RED_MUD.get()) || state.getValue(LAYERS) < RedMudRules.MAX_LAYERS) return 0;
        Direction weak = weakSide(level, pos);
        int seep = state.getValue(SEEP);
        if (weak == null) {
            if (seep > 0) level.setBlock(pos, state.setValue(SEEP, 0), 2);
            return 0;
        }
        if (seep < RedMudRules.SEEPS_BEFORE_BREACH) {
            level.setBlock(pos, state.setValue(SEEP, seep + 1), 2);
            tell(level, pos, "message.trtr.red_mud_seeping");
            level.playSound(null, pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 1.5F, 0.6F);
            return seep + 1;
        }
        tell(level, pos, "message.trtr.red_mud_breach");
        level.playSound(null, pos, SoundEvents.MUD_BREAK, SoundSource.BLOCKS, 3.0F, 0.5F);
        int depth = depth(level, pos);
        for (int up = 0; up < depth; up++) {
            for (int i = 1; i <= RedMudRules.damThickness(depth, false); i++) {
                BlockPos wall = pos.above(up).relative(weak, i);
                if (level.getBlockState(wall).is(EnvironmentModule.RED_MUD.get()) || open(level, wall)) break;
                level.destroyBlock(wall, true);
            }
        }
        level.scheduleTick(pos, level.getBlockState(pos).getBlock(), 1);
        return -1;
    }

    private static int depth(Level level, BlockPos pos) {
        int depth = 1;
        while (depth < 64 && level.getBlockState(pos.above(depth)).is(EnvironmentModule.RED_MUD.get())) depth++;
        return depth;
    }

    /** 哪一面的坝太薄；都撑得住返回 null。露着的一面不算，那边的泥自己会淌。 */
    private static Direction weakSide(ServerLevel level, BlockPos pos) {
        int depth = depth(level, pos);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos wall = pos.relative(side);
            if (!level.isLoaded(wall) || level.getBlockState(wall).is(EnvironmentModule.RED_MUD.get()) || open(level, wall)) continue;
            boolean masonry = level.getBlockState(wall).is(BlockTags.MINEABLE_WITH_PICKAXE);
            int need = RedMudRules.damThickness(depth, masonry);
            for (int i = 1; i <= need; i++) {
                BlockPos at = pos.relative(side, i);
                if (!level.isLoaded(at)) break;
                BlockState block = level.getBlockState(at);
                if (block.is(EnvironmentModule.RED_MUD.get())) break; // another pond behind it leans back
                if (!block.isFaceSturdy(level, at, side.getOpposite())) return side;
            }
        }
        return null;
    }

    private static void tell(ServerLevel level, BlockPos pos, String key) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.getCenter()) <= TOLD_RANGE * TOLD_RANGE) {
                player.sendSystemMessage(Component.translatable(key, pos.getX(), pos.getY(), pos.getZ()));
            }
        }
    }

    /** 挖这一块会不会放出后面的泥：贴着它或压在它上面有泥。 */
    public static boolean holdsBack(Level level, BlockPos wall) {
        if (level.getBlockState(wall).is(EnvironmentModule.RED_MUD.get())) return false;
        for (Direction side : Direction.values()) {
            BlockState beside = side == Direction.DOWN ? Blocks.AIR.defaultBlockState() : level.getBlockState(wall.relative(side));
            if (beside.is(EnvironmentModule.RED_MUD.get()) && (side == Direction.UP || beside.getValue(LAYERS) > 1)) return true;
        }
        return false;
    }

    /** 渗漏看得见：泥水从坝外面滴下来。 */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(4) >= state.getValue(SEEP)) return;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= 3; i++) {
                BlockPos at = pos.relative(side, i);
                if (level.getBlockState(at).is(this)) break;
                if (!open(level, at)) continue;
                level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, state), at.getX() + 0.5 - 0.45 * side.getStepX() + (random.nextDouble() - 0.5) * 0.8 * side.getStepZ(),
                        at.getY() + random.nextDouble(), at.getZ() + 0.5 - 0.45 * side.getStepZ() + (random.nextDouble() - 0.5) * 0.8 * side.getStepX(), 0, 0, 0);
                break;
            }
        }
    }

    /** 残碱蚀脚：厚底靴挡得住（和热地面同一件）。 */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!level.isClientSide() && entity instanceof LivingEntity walker && entity.tickCount % 40 == 0
                && walker.hurt(level.damageSources().hotFloor(), 1.0F) && walker instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.trtr.red_mud_burns"), true);
        }
        super.stepOn(level, pos, state, entity);
    }
}
