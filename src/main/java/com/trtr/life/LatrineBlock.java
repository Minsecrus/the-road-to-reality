package com.trtr.life;

import com.trtr.block.Looks;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.ItemPort;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import com.trtr.process.SoilRules.Dose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 茅厕：人吃下去的氮磷钾都在这里（成年人不长个，吃进多少排出多少）。攒够了起出来就是粪肥，下田、下硝田都行。
 * 东亚的田种了四千年没瘦，靠的是它（King 1911《四千年农夫》）。没有茅厕，这些就落在聚落当中的地上，雨一来进井、进河。
 */
public final class LatrineBlock extends Block implements EntityBlock, Looks.Source {
    /** 这么远以内的人用它。 */
    public static final int RANGE = 32;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 8, 16);

    public LatrineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(Looks.FILL, 0));
    }

    /** 粪坑。 */
    public static final class Pit extends BlockEntity implements ItemPort.Device {
        /** 坑里装得下的粪，件；再多就漫到地上。 */
        public static final int HOLDS = 64;
        private Nutrients pool = Nutrients.NONE;

        public Pit(BlockPos pos, BlockState state) {
            super(LifeModule.LATRINE_PIT.get(), pos, state);
        }

        public Nutrients pool() {
            return pool;
        }

        private void gather(ServerLevel level, Nutrients waste) {
            pool = pool.plus(waste);
            double over = pool.n() - HOLDS * PlantMatter.DUNG_N;
            if (over > 0) {
                Nutrients spilt = pool.times(over / pool.n());
                pool = pool.minus(spilt);
                Soils.add(level, worldPosition.below(), new Dose(spilt, 0, 0, 0));
            }
            setChanged();
        }

        public int dung() {
            return PlantMatter.dungItems(pool);
        }

        public ItemStack muck(int max, boolean simulate) {
            int count = Math.min(Math.min(max, 64), dung());
            if (count <= 0) return ItemStack.EMPTY;
            Nutrients each = PlantMatter.dungEach(pool);
            if (!simulate) {
                pool = pool.minus(each.times(count)).positive();
                setChanged();
            }
            return PlantFood.dung(each, count);
        }

        @Override
        public boolean insertItem(ItemStack one, boolean simulate) {
            return false;
        }

        @Override
        public ItemStack extractItem(int max, boolean simulate) {
            return muck(max, simulate);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            Looks.refresh(this);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putDouble("n", pool.n());
            tag.putDouble("p", pool.p());
            tag.putDouble("k", pool.k());
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            pool = new Nutrients(tag.getDouble("n"), tag.getDouble("p"), tag.getDouble("k"));
        }
    }

    /** pos 附近最近的茅厕；没有返回 null。 */
    public static Pit near(ServerLevel level, BlockPos pos, int range) {
        Pit best = null;
        for (int x = pos.getX() - range >> 4; x <= pos.getX() + range >> 4; x++) {
            for (int z = pos.getZ() - range >> 4; z <= pos.getZ() + range >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof Pit pit && pit.getBlockPos().closerThan(pos, range)
                            && (best == null || pit.getBlockPos().distSqr(pos) < best.getBlockPos().distSqr(pos))) best = pit;
                }
            }
        }
        return best;
    }

    /** 一个人在 pos 吃下了 food。住在附近的去茅厕；settled 是聚落里的人，没有茅厕就落在当中的地上。 */
    public static void eaten(ServerLevel level, BlockPos pos, ItemStack food, boolean settled) {
        Nutrients waste = PlantFood.eaten(food);
        if (waste.isEmpty()) return;
        Pit pit = near(level, pos, RANGE);
        if (pit != null) pit.gather(level, waste);
        else if (settled && level.isLoaded(pos)) {
            Soils.add(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos).below(), new Dose(waste, 0, 0, 0));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(Looks.FILL);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof Pit pit ? state.setValue(Looks.FILL, Looks.fill(pit.dung(), 16)) : state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Pit(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof Pit pit)) return InteractionResult.SUCCESS;
        ItemStack dung = pit.muck(Integer.MAX_VALUE, false);
        if (dung.isEmpty()) LifeBlocks.say(player, "pen_nothing_yet");
        else KnappingMenu.give(player, dung);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof Pit pit) {
            Block.popResource(level, pos, pit.muck(Integer.MAX_VALUE, false));
            Soils.add(server, pos.below(), new Dose(pit.pool(), 0, 0, 0));
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
