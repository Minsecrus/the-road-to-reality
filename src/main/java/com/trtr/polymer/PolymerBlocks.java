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
     * 割了口的丛林原木：斜割一刀，胶乳顺着口流进接着的罐里。真实一棵橡胶树隔天割一刀、
     * 一刀几十毫升；这里割口攒满一分钟，拿着能装液体的容器右键接走。
     */
    public static final class TappedJungleLogBlock extends Block {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty READY = BooleanProperty.create("ready");

        public TappedJungleLogBlock(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(READY, false).setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, READY);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (!state.getValue(READY)) level.scheduleTick(pos, this, PolymerRules.TAP_TICKS);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!state.getValue(READY)) level.setBlock(pos, state.setValue(READY, true), 3);
        }

        /** 一次接到的胶乳：水里悬着橡胶微粒，静置不沉，见酸才凝。 */
        public static Solution latex() {
            return Solution.of(PolymerRules.TAP_MB - PolymerRules.TAP_RUBBER_MOL
                            * PolymerSubstances.LATEX_RUBBER.molarMass() / 0.92,
                    Mixture.of(Heat.AMBIENT_K, PolymerSubstances.LATEX_RUBBER, PolymerRules.TAP_RUBBER_MOL),
                    Heat.AMBIENT_K);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!state.getValue(READY) || FluidItems.capacity(stack) <= 0) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                Solution held = FluidItems.content(stack);
                Solution latex = latex();
                if (held.volumeMb() + latex.volumeMb() > FluidItems.capacity(stack)) {
                    return ItemInteractionResult.sidedSuccess(false);
                }
                FluidItems.setContent(stack, held.plus(latex));
                level.setBlock(pos, state.setValue(READY, false), 3);
                level.scheduleTick(pos, this, PolymerRules.TAP_TICKS);
                level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 1.1F);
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
