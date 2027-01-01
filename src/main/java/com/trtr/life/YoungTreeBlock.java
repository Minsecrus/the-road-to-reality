package com.trtr.life;

import com.trtr.process.Forestry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 小树：栽下的树苗过了头几年，长成一人来高、两人来高的一根苗子，到了年头才是一棵树（{@link Forestry#saplingYears}）。
 * 树苗本身的样子原版只有一种，看不出栽了几年；换成这一块，个头就是年纪。四棵凑成一方的大树不走这一步，还是树苗等着。
 */
public final class YoungTreeBlock extends Block {
    public enum Wood implements StringRepresentable {
        OAK(Blocks.OAK_SAPLING, TreeGrower.OAK), BIRCH(Blocks.BIRCH_SAPLING, TreeGrower.BIRCH), SPRUCE(Blocks.SPRUCE_SAPLING, TreeGrower.SPRUCE),
        JUNGLE(Blocks.JUNGLE_SAPLING, TreeGrower.JUNGLE), ACACIA(Blocks.ACACIA_SAPLING, TreeGrower.ACACIA), CHERRY(Blocks.CHERRY_SAPLING, TreeGrower.CHERRY),
        MANGROVE(Blocks.MANGROVE_PROPAGULE, TreeGrower.MANGROVE);

        private final Block sapling;
        private final TreeGrower grower;

        Wood(Block sapling, TreeGrower grower) {
            this.sapling = sapling;
            this.grower = grower;
        }

        public Block sapling() {
            return sapling;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Wood of(BlockState sapling) {
            for (Wood wood : values()) if (sapling.is(wood.sapling)) return wood;
            return null;
        }
    }

    public static final EnumProperty<Wood> WOOD = EnumProperty.create("wood", Wood.class);
    /** 长到了几成：1 齐腰，2 过人头，3 两人高。 */
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 1, 3);
    private static final VoxelShape STEM = Block.box(6, 0, 6, 10, 16, 10);

    public YoungTreeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WOOD, Wood.OAK).setValue(SIZE, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WOOD, SIZE);
    }

    /** 栽下这么多年，个头到了哪一档；还没到小树那么高是 0。 */
    public static int size(double years, double toTree) {
        double grown = years / toTree;
        return grown < 0.25 ? 0 : grown < 0.5 ? 1 : grown < 0.75 ? 2 : 3;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return STEM;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(BlockTags.DIRT) || level.getBlockState(pos.below()).is(Blocks.MUD);
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.core.Direction side, BlockState other, net.minecraft.world.level.LevelAccessor level,
            BlockPos pos, BlockPos otherPos) {
        return side == net.minecraft.core.Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, side, other, level, pos, otherPos);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    /** 隔多久回来，看到的都是栽下以后这些年该长成的样子；到了年头长成一棵树，年纪接着算。 */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Wood wood = state.getValue(WOOD);
        double years = Woodland.stoolYears(level, pos), toTree = Forestry.saplingYears(Woodland.species(wood.sapling().defaultBlockState()));
        if (years >= toTree) {
            if (!level.isAreaLoaded(pos, 8)) return; // a crown reaching into a chunk that is not there would pull it in
            long planted = Woodland.bornAt(level, pos);
            // Growing clears the spot first; grown or not (no room), the age stays with it.
            wood.grower.growTree(level, level.getChunkSource().getGenerator(), pos, state, random);
            Woodland.regrown(level, pos, planted);
            return;
        }
        int size = Math.max(1, size(years, toTree));
        if (size != state.getValue(SIZE)) level.setBlock(pos, state.setValue(SIZE, size), 3);
    }

    /** 挖走了（掉回一株树苗）：这一处的年纪不作数了。 */
    @Override
    protected void onRemove(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server && !newState.is(BlockTags.LOGS)) Woodland.forget(server, pos);
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
