package com.trtr.mineworks;

import java.util.Locale;

import com.mojang.serialization.MapCodec;
import com.trtr.TRTRItems;
import com.trtr.block.FacingShapes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.life.LifeBlocks;
import com.trtr.process.MechanicalPower;
import com.trtr.process.MineAir;
import com.trtr.process.Muscle;
import com.trtr.rockbreak.DrillHoleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** 井巷模块的方块。外形以朝北为准，与 scripts/generate_x_mineworks_data.py 里的模型一致。 */
public final class MineBlocks {
    private static InteractionResult done(Level level) {
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static ItemInteractionResult itemDone(Level level) {
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.1f", fraction * 100);
    }

    /** 通风炉：井底烧火拔风。添一份柴或炭烧 5 分钟。是明火，瓦斯矿禁用。 */
    public static final class VentilationFurnaceBlock extends Block {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        /** 炉口的一面，放下时朝着玩家。 */
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final int BURN_TICKS = 6000;
        private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 13, 16), Block.box(3, 13, 3, 13, 16, 13));

        public VentilationFurnaceBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT, FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        public static boolean isFuel(ItemStack stack) {
            return stack.is(ItemTags.LOGS_THAT_BURN) || stack.is(ItemTags.COALS) || stack.is(TRTRItems.FIREWOOD.get());
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (state.getValue(LIT) || !isFuel(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (level instanceof ServerLevel server) {
                if (MineAtmosphere.oxygenAt(server, pos.above()) < MineAir.DIM_OXYGEN) {
                    player.displayClientMessage(Component.translatable("message.trtr.no_air_to_burn"), true);
                    return ItemInteractionResult.CONSUME;
                }
                stack.consume(1, player);
                level.setBlock(pos, state.setValue(LIT, true), 3);
                level.scheduleTick(pos, this, BURN_TICKS);
                level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6F, 1.0F);
            }
            return itemDone(level);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, false), 3);
        }
    }

    /** 安全灯：铜网罩着火焰，不引爆瓦斯；焰高指示瓦斯浓度。添一份油脂亮一个游戏日（同油灯）。 */
    public static final class SafetyLampBlock extends LifeBlocks.SmallBlock {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        /** 0 正常，1 有瓦斯，2 爆炸限内，3 超过上限（蓝色长焰）。 */
        public static final IntegerProperty FLAME = IntegerProperty.create("flame", 0, 3);

        public SafetyLampBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(4.5, 0, 4.5, 11.5, 10, 11.5), Block.box(6, 10, 6, 10, 13.7, 10)));
            registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(FLAME, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT, FLAME);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (state.getValue(LIT) || !LifeBlocks.OilLampBlock.isOil(stack)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                stack.consume(1, player);
                level.setBlock(pos, state.setValue(LIT, true), 3);
                level.scheduleTick(pos, this, LifeBlocks.OilLampBlock.BURN_TICKS);
            }
            return itemDone(level);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) {
                if (!state.getValue(LIT)) {
                    player.displayClientMessage(Component.translatable("message.trtr.safety_lamp_unlit"), true);
                } else {
                    int height = MineAir.flameHeight(MineAtmosphere.methaneAt(server, pos));
                    player.displayClientMessage(Component.translatable("message.trtr.safety_lamp_flame_" + height), true);
                }
            }
            return done(level);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, false), 3);
        }
    }

    /** 笼中鸟：CO、缺氧时比人先倒下。 */
    public static final class CagedBirdBlock extends LifeBlocks.SmallBlock {
        public static final BooleanProperty ALIVE = BooleanProperty.create("alive");

        public CagedBirdBlock(Properties properties) {
            super(properties, Block.box(3.5, 0, 3.5, 12.5, 11.6, 12.5));
            registerDefaultState(stateDefinition.any().setValue(ALIVE, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(ALIVE);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide()) {
                boolean alive = state.getValue(ALIVE);
                player.displayClientMessage(Component.translatable(alive ? "message.trtr.caged_bird_alive" : "message.trtr.caged_bird_dead"), true);
                if (alive) level.playSound(null, pos, SoundEvents.PARROT_AMBIENT, SoundSource.BLOCKS, 0.6F, 1.6F);
            }
            return done(level);
        }
    }

    /** 水位标尺：读出附近的渗水量、水面、要提的高度和所需的排水功率，停了泵多久淹到它这里；立在井边、地上，读地下水面有多深。 */
    public static final class SumpGaugeBlock extends LifeBlocks.SmallBlock {
        private static String number(double value) {
            return String.format(Locale.ROOT, Math.abs(value) < 10 ? "%.1f" : "%.0f", value);
        }

        /** 水面、地下水面离标尺脚下多远。 */
        private static Component below(BlockPos pos, double height) {
            double down = pos.getY() - height;
            return Component.translatable(down >= 0 ? "message.trtr.sump_gauge.below" : "message.trtr.sump_gauge.above", number(Math.abs(down)));
        }

        /** 附近抽水，地下水面比天然的低了多少；低得不多不说。 */
        private static Component lowered(ServerLevel level, BlockPos pos) {
            double lowered = com.trtr.water.Waters.naturalTable(level, pos) - com.trtr.water.Waters.table(level, pos);
            return lowered < 0.3 ? Component.empty() : Component.translatable("message.trtr.sump_gauge.lowered", number(lowered));
        }

        /** 立在河边、海边这么多格以内，读得到水面。 */
        private static final int SHORE = 6;

        /** 河水离漫岸还差多少，在涨还是在退，照眼下的雨几分钟后漫上来。附近没有河、海返回 null。 */
        private static Component river(ServerLevel level, BlockPos pos) {
            BlockPos water = null;
            for (BlockPos near : BlockPos.withinManhattan(pos, SHORE, 3, SHORE)) {
                if (!com.trtr.water.Waters.living(level, near)) continue;
                water = near.immutable();
                break;
            }
            var outlook = water == null ? null : com.trtr.water.Waters.outlook(level, water);
            if (outlook == null) return null;
            String what = com.trtr.water.Waters.salty(level, water) ? "sea" : "river", trend = Math.abs(outlook.change()) < 0.01 ? "steady" : outlook.change() > 0 ? "rising" : "falling";
            var line = Component.translatable("sense.trtr." + what + (outlook.stage() < 0 ? ".below" : ".above"), number(Math.abs(outlook.stage())))
                    .append(Component.translatable("sense.trtr.river." + trend, String.format(Locale.ROOT, "%.2f", Math.abs(outlook.change()))));
            if (outlook.stage() >= 0) return outlook.change() > 0 ? line.append(Component.translatable("sense.trtr.river.crest", number(outlook.highest()))) : line;
            return outlook.seconds() < 1e9 ? line.append(Component.translatable("sense.trtr.river.coming", (int) Math.ceil(outlook.seconds() / 60), number(outlook.highest()))) : line;
        }

        private static Component table(ServerLevel level, BlockPos pos) {
            double table = com.trtr.water.Waters.table(level, pos);
            if (Double.isInfinite(table)) return Component.translatable("message.trtr.sump_gauge_dry");
            var line = Component.translatable("message.trtr.sump_gauge.table", below(pos, table)).append(lowered(level, pos));
            BlockPos well = com.trtr.water.Waters.beside(level, pos);
            double seconds = well == null ? Double.NaN : com.trtr.water.Waters.refillSeconds(level, well);
            return seconds > 0 && !Double.isInfinite(seconds) ? line.append(Component.translatable("message.trtr.sump_gauge.refill", number(seconds / 60))) : line;
        }

        private static Component mine(ServerLevel level, BlockPos pos, MineDrainage.Reading reading) {
            if (reading.inflow() <= 0.05) return Component.translatable("message.trtr.sump_gauge.full", below(pos, reading.water())).append(lowered(level, pos));
            String inflow = number(reading.inflow());
            if (reading.drained()) return Component.translatable("message.trtr.sump_gauge_drained", inflow).append(lowered(level, pos));
            return Component.translatable("message.trtr.sump_gauge", inflow, below(pos, reading.water()), number(reading.lift()), number(reading.watts()))
                    .append(Double.isInfinite(reading.floodSeconds()) ? Component.translatable("message.trtr.sump_gauge.never")
                            : reading.floodSeconds() <= 0 ? Component.empty()
                            : Component.translatable("message.trtr.sump_gauge.flood", number(reading.floodSeconds() / 60)))
                    .append(lowered(level, pos));
        }

        public SumpGaugeBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(4, 0, 4, 12, 5.4, 12), Block.box(5.6, 5.4, 5.6, 10.4, 16, 10.4)));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) {
                MineDrainage.Reading reading = MineDrainage.reading(server, pos);
                if (reading != null && reading.watts() > com.trtr.process.MechanicalPower.CRANK_WATTS
                        && player instanceof net.minecraft.server.level.ServerPlayer reader) {
                    // 要的排水功率超过一个人摇曲柄的出力：深处的水（docs/019 排水）。
                    com.trtr.knowledge.Milestones.award(reader, "steam/deep_water");
                }
                Component river = river(server, pos);
                if (river != null) player.displayClientMessage(river, false);
                player.displayClientMessage(reading == null ? table(server, pos) : mine(server, pos, reading), false);
                player.displayClientMessage(Component.translatable("message.trtr.mine_air",
                        percent(MineAtmosphere.oxygenAt(server, pos))), false);
            }
            return done(level);
        }
    }

    /** 燃尽（或缺氧熄灭）的火把：不发光，用火把、打火石重新点着。 */
    public static final class SpentTorchBlock extends TorchBlock {
        public SpentTorchBlock(Properties properties) {
            super(ParticleTypes.SMOKE, properties);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            return relight(stack, level, pos, player);
        }
    }

    public static final class SpentWallTorchBlock extends WallTorchBlock {
        public SpentWallTorchBlock(Properties properties) {
            super(ParticleTypes.SMOKE, properties);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            return relight(stack, level, pos, player);
        }
    }

    private static ItemInteractionResult relight(ItemStack stack, Level level, BlockPos pos, Player player) {
        if (!DrillHoleBlock.isIgniter(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server) {
            if (!MineLighting.relight(server, pos)) {
                player.displayClientMessage(Component.translatable("message.trtr.no_air_to_burn"), true);
            } else if (stack.isDamageableItem()) {
                stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(player.getUsedItemHand()));
            }
        }
        return itemDone(level);
    }

    /** 木轨：便宜，矿车在上面只有铁轨一半的速度。 */
    public static final class WoodenRailBlock extends RailBlock {
        public static final MapCodec<WoodenRailBlock> CODEC = simpleCodec(WoodenRailBlock::new);

        public WoodenRailBlock(Properties properties) {
            super(properties);
        }

        @Override
        public MapCodec<RailBlock> codec() {
            return RailBlock.CODEC;
        }

        @Override
        public float getRailMaxSpeed(BlockState state, Level level, BlockPos pos, AbstractMinecart cart) {
            return cart.isInWater() ? 0.1F : 0.2F;
        }
    }

    /**
     * 辘轳：架在井口，人力，最深 10 格。空手摇一次从井底的容器里提上来至多 4 件；
     * 拿空桶摇一次从井底提一桶水（井下那格水源被提走）。
     */
    public static final class WindlassBlock extends Block {
        public static final int MAX_DEPTH = 10;
        public static final int ITEMS_PER_TURN = 4;
        /** 吊桶的一面，放下时朝着玩家；摇把在玩家右手边。 */
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final FacingShapes SHAPES = FacingShapes.of(Shapes.or(Block.box(0.5, 0, 0.5, 3.5, 9, 15.5),
                Block.box(12.5, 0, 0.5, 15.5, 9, 15.5), Block.box(0.4, 7.5, 4, 15.6, 15.5, 12), Block.box(5.6, 0, 2.1, 10.4, 4, 6.9)));

        public WindlassBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        /** 井底的容器；中间被挡住或超过 10 格返回 null。 */
        public static BlockPos containerBelow(Level level, BlockPos pos) {
            BlockPos.MutableBlockPos cursor = pos.mutable();
            for (int depth = 1; depth <= MAX_DEPTH; depth++) {
                cursor.move(Direction.DOWN);
                if (!level.isLoaded(cursor)) return null;
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, cursor, Direction.UP) != null) return cursor.immutable();
                if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return null;
                if (!level.getFluidState(cursor).isEmpty()) return null;
            }
            return null;
        }

        /** 井底的水。 */
        public static BlockPos waterBelow(Level level, BlockPos pos) {
            return com.trtr.power.ChainPumpBlockEntity.intake(level, pos, MAX_DEPTH);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (!com.trtr.fluid.WaterPails.empty(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!level.isClientSide()) {
                BlockPos water = waterBelow(level, pos);
                com.trtr.chem.Solution drawn = water == null ? com.trtr.chem.Solution.EMPTY
                        : com.trtr.water.Waters.scoop((ServerLevel) level, water, com.trtr.fluid.WaterPails.BUCKET_MB);
                if (drawn.isEmpty() || !com.trtr.fluid.WaterPails.isWooden(stack) && drawn.waterMb() < com.trtr.fluid.WaterPails.BUCKET_MB - 1) {
                    if (!drawn.isEmpty()) com.trtr.water.Waters.discharge((ServerLevel) level, water, drawn); // not enough left for an iron pail
                    player.displayClientMessage(Component.translatable("message.trtr.windlass_no_water"), true);
                } else {
                    player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, com.trtr.fluid.WaterPails.filled(stack, drawn)));
                    turn(level, pos, player, com.trtr.component.Weights.kg(player.getItemInHand(hand)), pos.getY() - water.getY());
                }
            }
            return itemDone(level);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            if (!level.isClientSide()) {
                BlockPos bottom = containerBelow(level, pos);
                IItemHandler source = bottom == null ? null : level.getCapability(Capabilities.ItemHandler.BLOCK, bottom, Direction.UP);
                if (source == null) {
                    player.displayClientMessage(Component.translatable("message.trtr.windlass_nothing"), true);
                    return InteractionResult.CONSUME;
                }
                int lifted = 0;
                double kg = 0;
                for (int slot = 0; slot < source.getSlots() && lifted < ITEMS_PER_TURN; slot++) {
                    ItemStack taken = source.extractItem(slot, ITEMS_PER_TURN - lifted, false);
                    if (taken.isEmpty()) continue;
                    lifted += taken.getCount();
                    kg += com.trtr.component.Weights.kg(taken);
                    KnappingMenu.give(player, taken);
                }
                if (lifted > 0) turn(level, pos, player, kg, pos.getY() - bottom.getY());
            }
            return done(level);
        }

        /** 摇上来一趟：吊桶和货的重量乘井深。 */
        private static void turn(Level level, BlockPos pos, Player player, double kg, int depth) {
            player.causeFoodExhaustion(Muscle.exhaustion(Muscle.hoisting(MechanicalPower.HOIST_BUCKET_KG + kg, depth, MechanicalPower.HOIST_EFFICIENCY), Muscle.Limb.ARMS));
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 0.7F);
        }
    }

    /**
     * 溜槽：靠重力送料。FACING 是料去的方向，料只往下走：先给前下方（下一节溜槽或坡脚的容器），
     * 再给正前方的容器，再给正下方；都没有而前方是空的就抛出去。上面掉进来的东西它自己会接。
     */
    public static final class ChuteBlock extends Block implements EntityBlock {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        /** 槽往 FACING 一侧斜下去，一格降一格；碰撞按四级台阶算。 */
        private static final FacingShapes SHAPES = FacingShapes.of(Shapes.or(Block.box(0, 0, 0, 16, 4, 4), Block.box(0, 0, 4, 16, 8, 8),
                Block.box(0, 3, 8, 16, 12, 12), Block.box(0, 7, 12, 16, 16, 16)));

        public ChuteBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new MineBlockEntities.ChuteBlockEntity(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide() || type != MineWorksModule.ORE_CHUTE_ENTITY.get()) return null;
            return (tickLevel, pos, tickState, entity) -> {
                if ((tickLevel.getGameTime() + pos.asLong()) % MineBlockEntities.ChuteBlockEntity.INTERVAL == 0) {
                    ((MineBlockEntities.ChuteBlockEntity) entity).serverStep();
                }
            };
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof MineBlockEntities.ChuteBlockEntity chute)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                ItemStack rest = chute.buffer().insertItem(0, stack.copy(), false);
                if (!player.hasInfiniteMaterials()) stack.setCount(rest.getCount());
            }
            return itemDone(level);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MineBlockEntities.ChuteBlockEntity chute) {
                Block.popResource(level, pos, chute.buffer().getStackInSlot(0));
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /** 手推车：18 格的容器，连货一起拆走、一起放下；装着货带在身上走不快（{@link com.trtr.haulage.HaulageEvents#carrySpares}）。 */
    public static final class WheelbarrowBlock extends Block implements EntityBlock {
        /** 车轮的一头；放下时轮子在前、车把朝着玩家。 */
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final FacingShapes SHAPES = FacingShapes.of(Shapes.or(Block.box(1.4, 6, 4.6, 14.6, 11.5, 15),
                Block.box(4, 4.6, 0, 12, 6, 16), Block.box(4, 0, 11, 12, 4.6, 12.5), Block.box(7, 0, 0, 9, 8, 6)));

        public WheelbarrowBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new MineBlockEntities.WheelbarrowBlockEntity(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MineBlockEntities.WheelbarrowBlockEntity barrow) {
                player.openMenu(new SimpleMenuProvider((id, inventory, opener) ->
                        new ChestMenu(MenuType.GENERIC_9x2, id, inventory, barrow.container(), 2),
                        Component.translatable("block.trtr.wheelbarrow")));
            }
            return done(level);
        }
    }

    private MineBlocks() {}
}
