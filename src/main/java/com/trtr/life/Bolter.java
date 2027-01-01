package com.trtr.life;

import com.trtr.block.Looks;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.ItemPort;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.process.Milling;
import com.trtr.process.Milling.Fraction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * 筛粉箱（docs/020 磨）：一只木箱里斜挂一只蒙着筛绢的筛筒，全麦粉从上头进，摇着筛筒，白面穿过绢落下，
 * 次粉从中段出，麸皮滚到头上。挨着一盘转着的水磨，磨盘的轴顺带摇它，磨出来的粉直接进箱；没有磨就手摇。
 * 没蒙筛绢的箱子什么也分不开。分法在 {@link Milling}。
 */
public final class Bolter extends FacingBlock implements EntityBlock, Looks.Source {
    /** 箱里装得下的全麦粉，件。 */
    public static final int HOLDS = 64;
    /** 手摇一下筛几件：一把一把地摇。 */
    public static final int BY_HAND = 4;

    public Bolter(Properties properties) {
        super(properties, Shapes.block());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FILL, Looks.FITTED, Looks.RUNNING);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        if (!(entity instanceof Box box)) return state;
        return state.setValue(Looks.FILL, Looks.fill(box.meal, HOLDS)).setValue(Looks.FITTED, box.cloth)
                .setValue(Looks.RUNNING, box.driven);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Box(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != LifeWorks.BOLTER_ENTITY.get() ? null
                : (world, pos, at, entity) -> ((Box) entity).tick((ServerLevel) world);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof Box box)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.is(LifeModule.CLOTH.get()) && !box.cloth) {
            if (!level.isClientSide()) {
                stack.consume(1, player);
                box.cloth = true;
                box.setChanged();
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (stack.is(LifeModule.FLOUR.get())) {
            if (!level.isClientSide()) {
                int moved = Math.min(stack.getCount(), HOLDS - box.meal);
                if (moved <= 0) LifeBlocks.say(player, "bolter_full");
                else {
                    stack.consume(moved, player);
                    box.meal += moved;
                    box.setChanged();
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** 空手：摇一阵，再把筛好的取走。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof Box box)) return InteractionResult.SUCCESS;
        if (box.meal > 0 && !box.cloth) LifeBlocks.say(player, "bolter_needs_cloth");
        else if (box.meal > 0) {
            box.sift(Math.min(BY_HAND, box.meal));
            level.playSound(null, pos, SoundEvents.SAND_STEP, SoundSource.BLOCKS, 0.6F, 1.4F);
        }
        for (Fraction fraction : Fraction.values()) {
            ItemStack out = box.take(fraction, Integer.MAX_VALUE, false);
            if (!out.isEmpty()) KnappingMenu.give(player, out);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Box box) {
            for (int left = box.meal; left > 0; left -= 64) Block.popResource(level, pos, new ItemStack(LifeModule.FLOUR.get(), Math.min(64, left)));
            for (Fraction fraction : Fraction.values()) {
                for (ItemStack out = box.take(fraction, 64, false); !out.isEmpty(); out = box.take(fraction, 64, false)) Block.popResource(level, pos, out);
            }
            if (box.cloth) Block.popResource(level, pos, new ItemStack(LifeModule.CLOTH.get()));
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }

    /** 一件筛出来的东西是哪件物品。 */
    static Item item(Fraction fraction) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(fraction.item()));
    }

    /** 箱子里的东西。 */
    public static final class Box extends BlockEntity implements ItemPort.Device {
        private int meal;
        private boolean cloth;
        private boolean driven;
        private final int[] ready = new int[Fraction.values().length];
        private Milling.Pools pools = Milling.Pools.empty();

        public Box(BlockPos pos, BlockState state) {
            super(LifeWorks.BOLTER_ENTITY.get(), pos, state);
        }

        /** 筛 count 件全麦粉。 */
        void sift(int count) {
            if (!cloth || count <= 0) return;
            count = Math.min(count, meal);
            meal -= count;
            // Crops and what is ground from them weigh what PlantMatter says, and all three siftings come in the same measure.
            int[] got = pools.sift(count * com.trtr.process.PlantMatter.of(Milling.MEAL).kg(), com.trtr.process.PlantMatter.of(Fraction.FLOUR.item()).kg());
            for (int i = 0; i < got.length; i++) ready[i] += got[i];
            setChanged();
        }

        /** 展览的记录：箱里还有多少全麦粉、筛好的各多少、是不是正被磨带着摇。 */
        public String reading() {
            return "meal " + meal + ", cloth " + cloth + ", driven by the mill " + driven + ", ready: white " + ready[0] + ", middlings " + ready[1] + ", bran " + ready[2];
        }

        ItemStack take(Fraction fraction, int max, boolean simulate) {
            int count = Math.min(Math.min(max, 64), ready[fraction.ordinal()]);
            if (count <= 0) return ItemStack.EMPTY;
            if (!simulate) {
                ready[fraction.ordinal()] -= count;
                setChanged();
            }
            return new ItemStack(item(fraction), count);
        }

        /** 挨着的水磨转着就顺带摇筛筒，磨出来的粉直接落进箱里。每秒看一回。 */
        void tick(ServerLevel level) {
            if (level.getGameTime() % 20 != Math.floorMod(worldPosition.asLong(), 20)) return;
            boolean turning = false;
            for (Direction side : Direction.values()) {
                if (!(level.getBlockEntity(worldPosition.relative(side)) instanceof ProcessorBlockEntity mill)
                        || mill.kind() != ProcessorBlockEntity.Kind.MILLSTONE || Math.abs(mill.speed()) < 1e-3) continue;
                turning = true;
                ItemStack ground = mill.extractItem(1, HOLDS - meal, true);
                if (ground.is(LifeModule.FLOUR.get())) {
                    meal += mill.extractItem(1, ground.getCount(), false).getCount();
                    setChanged();
                }
            }
            if (turning && cloth) sift(meal);
            if (turning != driven) {
                driven = turning;
                setChanged();
            }
        }

        @Override
        public boolean insertItem(ItemStack one, boolean simulate) {
            if (!one.is(LifeModule.FLOUR.get()) || meal >= HOLDS) return false;
            if (!simulate) {
                meal++;
                setChanged();
            }
            return true;
        }

        @Override
        public ItemStack extractItem(int max, boolean simulate) {
            for (Fraction fraction : Fraction.values()) {
                ItemStack out = take(fraction, max, simulate);
                if (!out.isEmpty()) return out;
            }
            return ItemStack.EMPTY;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            Looks.refresh(this);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putInt("meal", meal);
            tag.putBoolean("cloth", cloth);
            for (Fraction fraction : Fraction.values()) {
                tag.putInt("ready_" + fraction.name().toLowerCase(java.util.Locale.ROOT), ready[fraction.ordinal()]);
                tag.putDouble("kg_" + fraction.name().toLowerCase(java.util.Locale.ROOT), pools.kg()[fraction.ordinal()]);
            }
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            meal = tag.getInt("meal");
            cloth = tag.getBoolean("cloth");
            pools = Milling.Pools.empty();
            for (Fraction fraction : Fraction.values()) {
                ready[fraction.ordinal()] = tag.getInt("ready_" + fraction.name().toLowerCase(java.util.Locale.ROOT));
                pools.kg()[fraction.ordinal()] = tag.getDouble("kg_" + fraction.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
    }
}
