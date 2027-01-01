package com.trtr.fluid;

import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 容器方块（docs/018）。没有界面，全部是世界内交互：
 * 拿水桶、陶罐、木桶右键是倒入或舀出；拿带成分的固体右键浸出槽是投料；拿滤布右键滤布架是铺布；
 * 空手右键取走沉淀并显示状态。
 */
public class VesselBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
    private final VesselKind kind;
    private final VoxelShape shape;

    public VesselBlock(VesselKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.Looks.FILL, 0)
                .setValue(com.trtr.block.Looks.LIQUID, com.trtr.block.Looks.Liquid.WATER));
        this.shape = switch (kind) {
            case EARTHEN_JAR, GLAZED_JAR -> box(3, 0, 3, 13, 10, 13);
            case WOODEN_BUCKET -> box(3, 0, 3, 13, 12, 13);
            case STONEWARE_VAT, LEACHING_TANK -> box(0, 0, 0, 16, 14, 16);
            case EVAPORATING_PAN, LEAD_EVAPORATING_PAN -> box(0, 0, 0, 16, 5, 16);
            case CAST_IRON_POT -> box(2, 0, 2, 14, 10, 14);
            case CRYSTALLISING_POND -> box(0, 0, 0, 16, 8, 16);
            case SETTLING_TANK -> box(0, 0, 0, 16, 12, 16);
            case RETORT -> box(2, 0, 2, 14, 15, 14);
            case PLASTIC_PAIL -> box(3, 0, 3, 13, 11, 13);
            case PLASTIC_DRUM -> box(3, 0, 3, 13, 14, 13);
            case LARGE_BARREL, LEAD_TANK, IRON_TANK, STAINLESS_TANK, ENAMELLED_TANK, FILTER_RACK, ABSORPTION_TOWER,
                    PLASTIC_TANK, PTFE_LINED_TANK, HDPE_TANK -> Shapes.block();
        };
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(com.trtr.block.Looks.FILL, com.trtr.block.Looks.LIQUID);
    }

    /** 外观：液位三档、液体的颜色类别；空的时候颜色类别归回清水，免得留下看不出差别的状态。 */
    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        if (!(entity instanceof VesselBlockEntity vessel)) {
            return state;
        }
        int fill = com.trtr.block.Looks.fill(vessel.volumeMb(), vessel.capacityMb());
        return state.setValue(com.trtr.block.Looks.FILL, fill).setValue(com.trtr.block.Looks.LIQUID,
                fill == 0 ? com.trtr.block.Looks.Liquid.WATER : com.trtr.block.Looks.Liquid.of(vessel.solution()));
    }

    /** 外轮廓，里面不掏空：人不会掉进缸里。 */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    public VesselKind kind() {
        return kind;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VesselBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != FluidModule.VESSEL.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<VesselBlockEntity>) VesselBlockEntity::serverTick;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof VesselBlockEntity vessel)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        boolean bucket = stack.is(Items.WATER_BUCKET);
        boolean container = FluidItems.capacity(stack) > 0;
        if (stack.is(Items.GLASS_BOTTLE)) {
            return bottle(stack, level, pos, player, hand, vessel);
        }
        boolean cloth = stack.is(FluidModule.FILTER_CLOTH.get()) && kind.role() == VesselKind.Role.FILTER;
        Mixture solids = kind.role() == VesselKind.Role.DISSOLVER && !container && !stack.isDamageableItem()
                ? Compositions.of(stack) : Mixture.empty(293);
        if (!bucket && !container && !cloth && solids.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (bucket) {
            if (vessel.freeMb() < 1000) {
                player.displayClientMessage(Component.translatable("message.trtr.vessel_full"), true);
                return ItemInteractionResult.CONSUME;
            }
            vessel.fill(Solution.water(1000));
            if (!player.hasInfiniteMaterials()) {
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
            }
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8F, 1.0F);
        } else if (container) {
            pourOrScoop(stack, level, pos, player, hand, vessel);
        } else if (cloth) {
            if (vessel.installCloth()) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else {
            vessel.addSolids(solids);
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        player.displayClientMessage(vessel.status(com.trtr.knowledge.Descriptor.instruments(player)), true);
        return ItemInteractionResult.CONSUME;
    }

    /** 玻璃瓶灌一瓶清水；是别的液体就不灌（酸不能拿水瓶装）。 */
    private static ItemInteractionResult bottle(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand,
            VesselBlockEntity vessel) {
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        ItemStack filled = com.trtr.leadsilver.LeadWater.bottle(level, pos, vessel);
        if (!filled.isEmpty()) {
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled));
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        player.displayClientMessage(vessel.status(com.trtr.knowledge.Descriptor.instruments(player)), true);
        return ItemInteractionResult.CONSUME;
    }

    private static void pourOrScoop(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand,
            VesselBlockEntity vessel) {
        Solution held = FluidItems.content(stack);
        if (!held.isEmpty()) {
            double accepted = vessel.fill(held);
            double volume = held.volumeMb();
            if (accepted <= 0) {
                return;
            }
            Solution rest = accepted >= volume - 1e-6 ? Solution.EMPTY : held.scaled(1 - accepted / volume);
            if (!player.hasInfiniteMaterials()) {
                FluidItems.setContent(stack, rest);
            }
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.2F);
            return;
        }
        Solution taken = vessel.drain(FluidItems.capacity(stack));
        if (taken.isEmpty()) {
            return;
        }
        ItemStack filled = stack.copyWithCount(1);
        FluidItems.setContent(filled, taken);
        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled));
        level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof VesselBlockEntity vessel) {
            ItemStack crystals = vessel.scrape();
            if (!crystals.isEmpty()) {
                KnappingMenu.give(player, crystals);
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.0F);
            }
            player.displayClientMessage(vessel.status(com.trtr.knowledge.Descriptor.instruments(player)), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof VesselBlockEntity vessel) {
            ItemStack crystals = vessel.scrape();
            if (!crystals.isEmpty()) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), crystals);
            }
            if (vessel.cloth() > 0) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(FluidModule.FILTER_CLOTH.get()));
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        if (kind == VesselKind.EARTHEN_JAR) return new ItemStack(BronzeModule.JAR.get());
        if (kind == VesselKind.CAST_IRON_POT) return new ItemStack(com.trtr.ironworks.IronworksModule.CAST_IRON_POT.get());
        return super.getCloneItemStack(level, pos, state);
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
