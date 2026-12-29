package com.trtr.knowledge;

import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 化验台（docs/022 化验）：手持带成分的物品右键，消耗背包里的一份试剂，给出化验单，
 * 并把手里这一叠标为已化验，此后提示直接显示完整成分。化验过的物质，笔记本里显示化学式。
 */
public class AssayBenchBlock extends Block {
    public enum Result { ASSAYED, NO_SAMPLE, ALREADY_ASSAYED, NO_REAGENT }

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

    public AssayBenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    private static int reagentSlot(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(KnowledgeModule.ASSAY_REAGENT.get())) return slot;
        }
        return -1;
    }

    /** 化验一叠物品：消耗一份试剂，标记这一叠，化验单进背包。服务端调用。 */
    public static Result assay(ServerPlayer player, ItemStack sample) {
        Mixture mixture = Compositions.of(sample);
        if (sample.isEmpty() || mixture.isEmpty()) {
            return Result.NO_SAMPLE;
        }
        if (Descriptor.assayed(sample)) {
            return Result.ALREADY_ASSAYED;
        }
        int slot = reagentSlot(player.getInventory());
        if (slot < 0) {
            return Result.NO_REAGENT;
        }
        if (!player.hasInfiniteMaterials()) {
            player.getInventory().getItem(slot).shrink(1);
        }
        sample.set(KnowledgeModule.ASSAY.get(), true);
        Composition composition = Composition.of(mixture);
        KnappingMenu.give(player, AssaySlipItem.of(new AssayReport(sample.getDescriptionId(), composition)));
        composition.amounts().keySet().forEach(id -> Notebook.learnFormula(player, id));
        Notebook.reading(player, "assay_bench", "message.trtr.knowledge.assayed", "#" + sample.getDescriptionId());
        return Result.ASSAYED;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer server) {
            Result result = assay(server, stack);
            if (result == Result.ASSAYED) {
                level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.6F, 1.2F);
                server.displayClientMessage(Component.translatable("message.trtr.knowledge.assayed", stack.getHoverName()), true);
            } else {
                server.displayClientMessage(Component.translatable("message.trtr.knowledge.assay."
                        + result.name().toLowerCase(java.util.Locale.ROOT)), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            player.displayClientMessage(Component.translatable("message.trtr.knowledge.assay.no_sample"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
