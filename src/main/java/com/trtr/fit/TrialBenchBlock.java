package com.trtr.fit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.serialization.MapCodec;
import com.trtr.fit.Parts.Feature;
import com.trtr.process.Fits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 试装台（docs/014 两座厂各做一半）：从左右两只箱子里随手抽轴和轴瓦，一副一副试着装，报出多少副一装就转、多少副要锉、多少副旷。
 * 只是试，东西原样放回去。1820 年代哈珀斯费里的枪厂就是这样证明零件能互换的：一百支枪拆开，混在一起，随手装回去。
 */
public class TrialBenchBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<TrialBenchBlock> CODEC = simpleCodec(TrialBenchBlock::new);
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 14, 16);
    /** 一次抽这么多副：够看出毛病，也不用装一上午。 */
    public static final int PAIRS = 12;

    public TrialBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<TrialBenchBlock> codec() {
        return CODEC;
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
        return SHAPE;
    }

    /** 试出来的：每种松紧各几副，要锉的一共要锉几把。 */
    public record Trial(Map<String, Integer> feels, int strokes) {
        public int of(String feel) {
            return feels.getOrDefault(feel, 0);
        }
    }

    /** 四周箱子里的轴和瓦，抽 {@link #PAIRS} 副试装；缺了哪样返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static Trial trial(Level level, BlockPos pos, RandomSource random) {
        List<ItemStack> shafts = new ArrayList<>(), seats = new ArrayList<>();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            IItemHandler box = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.relative(side), side.getOpposite());
            for (int slot = 0; box != null && slot < box.getSlots(); slot++) {
                Feature feature = Parts.feature(box.getStackInSlot(slot));
                if (feature == Feature.JOURNAL) shafts.add(box.getStackInSlot(slot));
                else if (feature == Feature.SEAT) seats.add(box.getStackInSlot(slot));
            }
        }
        if (shafts.isEmpty() || seats.isEmpty()) return null;
        Map<String, Integer> feels = new TreeMap<>();
        int strokes = 0;
        for (int pair = 0; pair < PAIRS; pair++) {
            var shaft = Parts.size(drawn(shafts, random));
            var seat = Parts.size(drawn(seats, random));
            Fits.Running fit = Fits.running(shaft.spare(), seat.spare(), shaft.form() + seat.form());
            feels.merge(FitModule.feel(fit, Fits.WORN_OUT), 1, Integer::sum);
            for (Fits.Running filed = fit.filed(); !filed.equals(fit); filed = fit.filed()) {
                fit = filed;
                strokes++;
            }
        }
        return new Trial(feels, strokes);
    }

    /** 一箱里随手摸一件：哪一摞多，哪一摞就容易摸着。 */
    private static ItemStack drawn(List<ItemStack> stacks, RandomSource random) {
        int at = random.nextInt(stacks.stream().mapToInt(ItemStack::getCount).sum());
        for (ItemStack stack : stacks) {
            at -= stack.getCount();
            if (at < 0) return stack;
        }
        return stacks.getFirst();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        Trial trial = trial(level, pos, level.getRandom());
        if (trial == null) {
            player.displayClientMessage(Component.translatable("message.trtr.trial_bench.empty"), true);
            return InteractionResult.CONSUME;
        }
        MutableComponent said = Component.translatable("message.trtr.trial_bench.drawn", PAIRS);
        trial.feels().forEach((feel, count) -> said.append(Component.translatable("message.trtr.trial_bench.line", count, Component.translatable("sense.trtr.fit." + feel))));
        if (trial.strokes() > 0) said.append(Component.translatable("message.trtr.trial_bench.filing", trial.strokes()));
        player.displayClientMessage(said, false);
        level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.7F, 1.2F);
        return InteractionResult.CONSUME;
    }
}
