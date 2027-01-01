package com.trtr.polymer;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Solution;
import com.trtr.fluid.FluidItems;
import com.trtr.life.LifeBlocks;
import com.trtr.process.PolymerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/** 橡胶与塑料模块的方块类（docs/046）。行为在方块实体里；这里只有割胶口和橡胶蒲公英两样"活的"。 */
public final class PolymerBlocks {

    /**
     * 割了口的丛林原木，当橡胶树用：拿刀新割一刀，胶乳几个钟头就滴满杯，拿能装液体的容器接走。乳管要两三天才涨回来，
     * 所以两三天割一刀最合算；天天割一刀比一刀少，割面干了（死皮）就该歇，再割下去树就枯死。凉、潮的清晨流得最多。
     * 和云杉割脂是同一条规律（{@link com.trtr.process.Tapping}，账在 {@link com.trtr.life.Woodland}）。
     */
    public static final class TappedJungleLogBlock extends Block {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty READY = BooleanProperty.create("ready");
        /** 割面干了：死皮，割下去不出胶。 */
        public static final BooleanProperty DRY = BooleanProperty.create("dry");
        private static final com.trtr.process.Tapping.Kind KIND = com.trtr.process.Tapping.Kind.LATEX;

        public TappedJungleLogBlock(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(READY, false).setValue(DRY, false).setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, READY, DRY);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (level instanceof ServerLevel server && !old.is(this)) {
                if (com.trtr.life.Woodland.inCup(server, pos, KIND) <= 0) com.trtr.life.Woodland.cut(server, pos, KIND);
                level.scheduleTick(pos, this, 1);
            }
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) com.trtr.life.Woodland.removed(server, pos);
            super.onRemove(state, level, pos, newState, moved);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            var panel = com.trtr.life.Woodland.look(level, pos, KIND, this, state.getValue(READY));
            BlockState now = state.setValue(READY, panel.ready()).setValue(DRY, panel.dry());
            if (now != state) level.setBlock(pos, now, 3);
        }

        /** mb 毫升胶乳：水里悬着橡胶微粒，静置不沉，见酸才凝。田间胶乳三成多是橡胶（每 50 mL 0.25 mol 链节）。 */
        public static Solution latex(double mb) {
            double rubber = PolymerRules.TAP_RUBBER_MOL * mb / PolymerRules.TAP_MB;
            return Solution.of(mb - rubber * PolymerSubstances.LATEX_RUBBER.molarMass() / 0.92,
                    Mixture.of(Heat.AMBIENT_K, PolymerSubstances.LATEX_RUBBER, rubber), Heat.AMBIENT_K);
        }

        /** 一杯的胶乳（测试、查看器用）。 */
        public static Solution latex() {
            return latex(PolymerRules.TAP_MB);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (com.trtr.life.LifeEvents.isCutter(stack)) {
                if (level instanceof ServerLevel server && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                    com.trtr.life.Woodland.cut(server, pos, KIND);
                    stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
                    player.getCooldowns().addCooldown(stack.getItem(), 10);
                    level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 0.8F, 1.2F);
                    tick(level.getBlockState(pos), server, pos, server.random);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
            if (!state.getValue(READY) || FluidItems.capacity(stack) <= 0) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (level instanceof ServerLevel server) {
                com.trtr.life.Woodland.look(server, pos, KIND, this, true); // a cut from before the ledger keeps its cupful
                Solution held = FluidItems.content(stack);
                double room = FluidItems.capacity(stack) - held.volumeMb();
                double taken = com.trtr.life.Woodland.take(server, pos, KIND, Math.max(0, room));
                if (taken <= 0) return ItemInteractionResult.sidedSuccess(false);
                FluidItems.setContent(stack, held.plus(latex(taken)));
                level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 1.1F);
                tick(level.getBlockState(pos), server, pos, server.random);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
    }

    /**
     * 橡胶蒲公英（Taraxacum kok-saghyz）：真实的战备胶源，根里含 8～14% 橡胶。
     * 从普通蒲公英里一代代挑乳汁多的选出来；只认凉快的地方（炎热群系里长不大，像真实的它）。
     */
    public static final class KokSaghyzCropBlock extends LifeBlocks.LifeCropBlock {
        /** 年均温到这里就长不大：它是西北天山的草，热带种不活。 */
        public static final double TOO_WARM_K = 296;

        public KokSaghyzCropBlock(Properties properties, java.util.function.Supplier<Item> seed) {
            super(properties, seed);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (com.trtr.fluid.Atmosphere.dailyK(level, pos) >= TOO_WARM_K) return;
            super.randomTick(state, level, pos, random);
        }
    }

    /** 这件东西的成分里有多少某种物质。 */
    static double molOf(ItemStack stack, com.trtr.chem.Substance substance) {
        return stack.isEmpty() ? 0 : com.trtr.component.Compositions.of(stack).amountOf(substance) * stack.getCount();
    }

    static net.minecraft.world.phys.shapes.VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return Block.box(x0, y0, z0, x1, y1, z1);
    }

    static net.minecraft.world.phys.shapes.VoxelShape or(net.minecraft.world.phys.shapes.VoxelShape a,
            net.minecraft.world.phys.shapes.VoxelShape b) {
        return Shapes.or(a, b);
    }

    private PolymerBlocks() {}
}
