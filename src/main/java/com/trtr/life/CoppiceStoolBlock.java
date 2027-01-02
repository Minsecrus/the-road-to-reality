package com.trtr.life;

import com.trtr.TRTRItems;
import com.trtr.process.Forestry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 树桩（矮林作业，docs/020 林木）：阔叶树砍断了根还活着，树桩上冒出一丛萌条。萌条一年是柳条，三年是棍子，
 * 七年是椽子，十二年又长成一棵树。什么时候砍，看要什么：砍得勤得的是编筐的条子，等得久得的木头多。
 * 砍萌条不伤树桩；挖掉树桩（刚砍过、还没发枝的时候再砍一下）这一处就不再长。
 */
public final class CoppiceStoolBlock extends Block {
    /** 会发枝的几种阔叶树。云杉砍了不发。 */
    public enum Wood implements StringRepresentable {
        OAK(Blocks.OAK_LOG, TreeGrower.OAK, true), BIRCH(Blocks.BIRCH_LOG, TreeGrower.BIRCH, false),
        ACACIA(Blocks.ACACIA_LOG, TreeGrower.ACACIA, false), DARK_OAK(Blocks.DARK_OAK_LOG, TreeGrower.DARK_OAK, true),
        CHERRY(Blocks.CHERRY_LOG, TreeGrower.CHERRY, false), JUNGLE(Blocks.JUNGLE_LOG, TreeGrower.JUNGLE, false),
        MANGROVE(Blocks.MANGROVE_LOG, TreeGrower.MANGROVE, false);

        private final Block log;
        private final TreeGrower grower;
        /** 栎树的皮含单宁，是鞣革的料。 */
        private final boolean tanbark;

        Wood(Block log, TreeGrower grower, boolean tanbark) {
            this.log = log;
            this.grower = grower;
            this.tanbark = tanbark;
        }

        public Block log() {
            return log;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 这段原木是哪种会发枝的树；不发的是 null。 */
        public static Wood of(BlockState log) {
            for (Wood wood : values()) if (log.is(wood.log)) return wood;
            return null;
        }
    }

    public static final EnumProperty<Wood> WOOD = EnumProperty.create("wood", Wood.class);
    /** 萌条长到了哪一阶段（{@link Forestry#shootStage}）。 */
    public static final IntegerProperty SHOOTS = IntegerProperty.create("shoots", 0, Forestry.SHOOT_YEARS.length - 1);
    private static final VoxelShape STUMP = Block.box(2, 0, 2, 14, 6, 14);

    public CoppiceStoolBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WOOD, Wood.OAK).setValue(SHOOTS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WOOD, SHOOTS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return STUMP;
    }

    /** 一年到头按过了几年长；隔很久回来，看到的就是这些年该长成的样子。 */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        double years = Woodland.stoolYears(level, pos);
        if (years >= Forestry.REGROWN_YEARS && level.isAreaLoaded(pos, 8) && regrow(level, pos, state, random)) return;
        int stage = Forestry.shootStage(years);
        if (stage != state.getValue(SHOOTS)) level.setBlock(pos, state.setValue(SHOOTS, stage), 3);
    }

    /** 萌条长成一棵树。黑橡要四棵凑一方才长得成，长不成就一直是一丛。 */
    private static boolean regrow(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        long cut = Woodland.bornAt(level, pos);
        if (!state.getValue(WOOD).grower.growTree(level, level.getChunkSource().getGenerator(), pos, state, random)) return false;
        Woodland.regrown(level, pos, cut);
        return true;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    /** 砍萌条：树桩留着从头发；光秃秃的树桩再砍就是挖掉它。 */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (!(level instanceof ServerLevel server)) return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        int stage = Forestry.shootStage(Woodland.stoolYears(server, pos));
        if (stage == 0) {
            Woodland.forget(server, pos);
            if (!player.isCreative()) Block.popResource(level, pos, new ItemStack(TRTRItems.FIREWOOD.get(), Forestry.GRUBBED_FIREWOOD));
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        int[] got = Forestry.shootHarvest(stage, state.getValue(WOOD).tanbark);
        if (!player.isCreative()) {
            drop(level, pos, new ItemStack(LifeModule.WITHE.get(), got[0]));
            drop(level, pos, new ItemStack(Items.STICK, got[1]));
            drop(level, pos, new ItemStack(TRTRItems.FIREWOOD.get(), got[2]));
            drop(level, pos, new ItemStack(LifeModule.BARK.get(), got[3]));
        }
        Woodland.recut(server, pos);
        level.setBlock(pos, state.setValue(SHOOTS, 0), 3);
        level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 0.8F, 1.1F);
        return false;
    }

    private static void drop(Level level, BlockPos pos, ItemStack stack) {
        if (!stack.isEmpty()) Block.popResource(level, pos, stack);
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影。 */
    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
