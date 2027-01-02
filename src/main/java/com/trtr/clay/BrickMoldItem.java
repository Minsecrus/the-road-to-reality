package com.trtr.clay;

import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.block.DryingRackBlock;
import com.trtr.crafting.KnappingMenu;
import com.trtr.haulage.Carried;
import com.trtr.process.ClayBody;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 连排砖模（docs/055 第 49 条）：空模右键从随身取泥压满一板，装满后对着空晾架右键整板脱模上架，
 * 或对着空中右键脱模收进身上晾干。模具尺寸（4 连或 6 连）决定每板用泥和产量。
 */
public class BrickMoldItem extends Item {
    private final int cavities;

    public BrickMoldItem(Properties properties, int cavities) {
        super(properties);
        this.cavities = cavities;
    }

    public int cavities() {
        return cavities;
    }

    public static int loaded(ItemStack stack) {
        return stack.getOrDefault(ClayModule.MOLD_LOAD.get(), 0);
    }

    public static boolean isFilled(ItemStack stack) {
        return loaded(stack) > 0;
    }

    /** 尝试从玩家身上凑齐 cavities 份拌好的陶泥（优先）或原黏土球压入模中。 */
    private boolean fill(Player player, ItemStack mold) {
        if (fillFrom(player, mold, TRTRItems.TEMPERED_CLAY.get())) return true;
        return fillFrom(player, mold, Items.CLAY_BALL);
    }

    private boolean fillFrom(Player player, ItemStack mold, Item clayItem) {
        Container carried = Carried.of(player);
        int available = 0;
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (stack.is(clayItem)) available += stack.getCount();
        }
        if (available < cavities) return false;
        int need = cavities;
        ClayBody body = null;
        int lumps = 0;
        for (int slot = 0; slot < carried.getContainerSize() && need > 0; slot++) {
            ItemStack stack = carried.getItem(slot);
            if (!stack.is(clayItem)) continue;
            int take = Math.min(need, stack.getCount());
            ClayBody pieceBody = clayItem == Items.CLAY_BALL
                    ? new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.SAND, 0, ClayBody.Wall.COILED)
                    : Clays.body(stack);
            for (int i = 0; i < take; i++) {
                lumps++;
                body = body == null ? pieceBody : body.kneadedWith(pieceBody, 1.0 - 1.0 / lumps);
            }
            if (!player.hasInfiniteMaterials()) carried.removeItem(slot, take);
            need -= take;
        }
        carried.setChanged();
        mold.set(ClayModule.MOLD_LOAD.get(), cavities);
        if (body != null) Clays.with(mold, body);
        return true;
    }

    private void clear(ItemStack mold) {
        mold.remove(ClayModule.MOLD_LOAD.get());
        mold.remove(ClayModule.BODY.get());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        ItemStack mold = context.getItemInHand();
        if (!isFilled(mold) || !(state.getBlock() instanceof DryingRackBlock) || state.getValue(DryingRackBlock.STAGE) != 0) {
            return InteractionResult.PASS;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        int count = loaded(mold);
        ClayBody body = Clays.body(mold);
        if (!DryingRackBlock.placeBricks(level, pos, state, count, body)) return InteractionResult.PASS;
        clear(mold);
        mold.hurtAndBreak(1, player, LivingEntity.getSlotForHand(context.getHand()));
        level.playSound(null, pos, SoundEvents.MUD_STEP, SoundSource.BLOCKS, 0.8F, 0.9F);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack mold = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(mold);
        if (!isFilled(mold)) {
            if (!fill(player, mold)) {
                player.displayClientMessage(Component.translatable("message.trtr.brick_mold.needs_clay", cavities), true);
                return InteractionResultHolder.consume(mold);
            }
            level.playSound(null, player.blockPosition(), SoundEvents.MUD_PLACE, SoundSource.PLAYERS, 0.8F, 1.0F);
            player.displayClientMessage(Component.translatable("message.trtr.brick_mold.filled", cavities), true);
            return InteractionResultHolder.consume(mold);
        }
        int count = loaded(mold);
        ClayBody body = Clays.body(mold);
        clear(mold);
        mold.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        ItemStack bricks = new ItemStack(ClayModule.RAW_BRICK.get(), count);
        Clays.with(bricks, body);
        Clays.freshlyMade(bricks);
        Clays.startDrying(bricks, level, player.blockPosition());
        KnappingMenu.give(player, bricks);
        level.playSound(null, player.blockPosition(), SoundEvents.MUD_STEP, SoundSource.PLAYERS, 0.8F, 1.0F);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.brick_mold", cavities).withStyle(ChatFormatting.GRAY));
        if (isFilled(stack)) {
            lines.add(Component.translatable("tooltip.trtr.brick_mold.filled", loaded(stack)).withStyle(ChatFormatting.GOLD));
        }
    }
}
