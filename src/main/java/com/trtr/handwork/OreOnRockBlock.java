package com.trtr.handwork;

import com.mojang.serialization.MapCodec;
import com.trtr.item.HammerItem;
import com.trtr.mining.RockHardness;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 石面上的矿（docs/056）：拿着矿块右键随便哪块硬石头的顶面就放上去，拿石锤敲开，碎矿留在石面上。
 * 没有物品形态，料取空了就没有。不另做一件“平石”：最早的选矿就在露头的岩面上砸，脚边的石头已经够平。
 */
public class OreOnRockBlock extends HandworkBlock {
    public static final MapCodec<OreOnRockBlock> CODEC = simpleCodec(OreOnRockBlock::new);
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 3, 15);
    private static final VoxelShape STRUCK = Block.box(4.5, 0, 4.5, 11.5, 3, 11.5);
    private static final VoxelShape CRUSHED = Block.box(10, 0, 2, 15, 3, 14);

    public OreOnRockBlock(Properties properties) {
        super(properties);
    }

    /** 顶面平整的石头。有方块实体的是设备，不算。 */
    private static boolean isStone(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.hasBlockEntity() && state.isFaceSturdy(level, pos, Direction.UP);
    }

    /** 垫在底下的石头不能比要砸的矿软，否则先碎的是它：按最软的铜矿物孔雀石算。 */
    public static boolean isHard(BlockGetter level, BlockPos pos) {
        return RockHardness.of(level.getBlockState(pos), level, pos) >= RockHardness.H_MALACHITE;
    }

    /** 这只手里的矿是要放到 rock 的顶面上；够不够硬另看 {@link #isHard}。另一只手拿着石锤时不放，照旧双手敲。 */
    public static boolean putting(Level level, BlockPos rock, @Nullable Direction face, Player player, InteractionHand hand) {
        BlockState above = level.getBlockState(rock.above());
        return face == Direction.UP && !player.isSecondaryUseActive() && HandWork.CRUSH.takes(player.getItemInHand(hand))
                && !(player.getItemInHand(HandWork.other(hand)).getItem() instanceof HammerItem)
                && above.canBeReplaced() && above.getFluidState().isEmpty() && isStone(level, rock);
    }

    static void put(Level level, BlockPos rock, Player player, ItemStack held) {
        BlockPos pos = rock.above();
        level.setBlock(pos, HandworkModule.ORE_ON_ROCK.get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof HandworkBlockEntity bench) bench.put(player, held);
    }

    @Override
    protected MapCodec<OreOnRockBlock> codec() {
        return CODEC;
    }

    @Override
    public HandWork work() {
        return HandWork.CRUSH;
    }

    @Override
    VoxelShape spot(BlockState state, HandworkBlockEntity bench, HandworkBlockEntity.Act act, @Nullable Vec3 aim) {
        return switch (act) {
            case WORK -> STRUCK;
            case TAKE -> CRUSHED;
            default -> SHAPE;
        };
    }

    /** 左键也是敲：拿着锤子对着石头上的矿，谁都会先这么试。 */
    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide() && hammering(level, pos, player) && player.getAbilities().mayBuild && level.mayInteract(player, pos)) {
            ((HandworkBlockEntity) level.getBlockEntity(pos)).stroke(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
        }
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return hammering(level, pos, player) ? 0 : super.getDestroyProgress(state, player, level, pos);
    }

    private static boolean hammering(BlockGetter level, BlockPos pos, Player player) {
        return player.getMainHandItem().getItem() instanceof HammerItem && level.getBlockEntity(pos) instanceof HandworkBlockEntity bench
                && !bench.raw().isEmpty();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return isStone(level, pos.below()) && isHard(level, pos.below());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos,
            BlockPos neighborPos) {
        return direction == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof HandworkBlockEntity bench)) return ItemStack.EMPTY;
        return !bench.raw().isEmpty() ? bench.raw().getFirst().copyWithCount(1)
                : bench.done().isEmpty() ? ItemStack.EMPTY : bench.done().getFirst().copyWithCount(1);
    }
}
