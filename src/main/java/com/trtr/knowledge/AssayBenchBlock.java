package com.trtr.knowledge;

import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.storage.Nearby;
import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

/**
 * 化验台（docs/022 化验）：手持带成分的物品右键，消耗背包里的一份试剂，给出化验单，
 * 并把手里这一叠标为已化验，此后提示直接显示完整成分。化验过的物质，笔记本里显示化学式。
 */
public class AssayBenchBlock extends FacingBlock {
    public enum Result { ASSAYED, NO_SAMPLE, ALREADY_ASSAYED, NO_REAGENT }

    public AssayBenchBlock(Properties properties) {
        super(properties, Shapes.or(box(0, 0, 0, 16, 11, 16), box(0.5, 11, 8, 15.5, 15, 14))); // the table; balance and bottles
    }

    private static int reagentSlot(Container inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(KnowledgeModule.ASSAY_REAGENT.get())) return slot;
        }
        return -1;
    }

    /** 用掉身上的一份试剂；没有返回 false。 */
    private static boolean spendReagent(ServerPlayer player, @Nullable BlockPos bench) {
        Container carried = Nearby.of(player, bench);
        int slot = reagentSlot(carried);
        if (slot >= 0 && !player.hasInfiniteMaterials()) carried.removeItem(slot, 1);
        return slot >= 0;
    }

    /** 化验一袋土样：数写在袋子上。 */
    private static void soil(ServerPlayer player, ItemStack bag, BlockPos bench) {
        boolean spent = spendReagent(player, bench);
        player.displayClientMessage(spent ? com.trtr.life.SoilSample.test(player, bag) : Component.translatable("message.trtr.knowledge.assay.no_reagent"), true);
        if (spent) player.level().playSound(null, bench, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    /** 化验一叠物品：消耗一份试剂，标记这一叠，化验单进背包。服务端调用。 */
    public static Result assay(ServerPlayer player, ItemStack sample) {
        return assay(player, sample, null);
    }

    /** 同上，试剂也可以从 bench 旁边的架上箱里拿。 */
    private static Result assay(ServerPlayer player, ItemStack sample, @Nullable BlockPos bench) {
        Mixture mixture = Compositions.of(sample);
        if (sample.isEmpty() || mixture.isEmpty()) {
            return Result.NO_SAMPLE;
        }
        if (Descriptor.assayed(sample)) {
            return Result.ALREADY_ASSAYED;
        }
        if (!spendReagent(player, bench)) {
            return Result.NO_REAGENT;
        }
        sample.set(KnowledgeModule.ASSAY.get(), true);
        Composition composition = Composition.of(mixture);
        KnappingMenu.give(player, AssaySlipItem.of(AssayReport.of(sample, composition, player.level(), player.blockPosition())));
        composition.amounts().keySet().forEach(id -> Notebook.learnFormula(player, id));
        Notebook.reading(player, stamp(player, sample), "assay_bench", "message.trtr.knowledge.assayed", "#" + sample.getDescriptionId());
        return Result.ASSAYED;
    }

    private static com.trtr.process.NotebookData.Stamp stamp(ServerPlayer player, ItemStack sample) {
        return AssayReport.stamp(sample, player.level(), player.blockPosition());
    }

    /** 分项化验：另一只手拿着那一项的试剂，用掉一份，只报那一种元素。不标记样品，也不出化验单。 */
    private static boolean itemised(ServerPlayer player, ItemStack sample, ItemStack reagent) {
        LabReadings.Test test = LabReadings.Test.of(reagent);
        if (test == null || Compositions.of(sample).isEmpty()) return false;
        InstrumentItem.Reading reading = LabReadings.itemised(test, sample);
        reagent.consume(1, player);
        player.displayClientMessage(reading.text(), true);
        Notebook.reading(player, stamp(player, sample), "assay_bench", reading.key(), reading.args().toArray(String[]::new));
        return true;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (com.trtr.life.SoilSample.untested(stack)) {
            if (player instanceof ServerPlayer server) soil(server, stack, pos);
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (player instanceof ServerPlayer server) {
            if (hand == InteractionHand.MAIN_HAND && itemised(server, stack, player.getOffhandItem())) {
                level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.4F, 1.5F);
                return ItemInteractionResult.CONSUME;
            }
            Result result = assay(server, stack, pos);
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
