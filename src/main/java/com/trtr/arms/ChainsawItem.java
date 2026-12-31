package com.trtr.arms;

import java.util.List;
import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.LiquidPort;
import com.trtr.process.ArmsRules;
import com.trtr.process.EngineRules;
import com.trtr.settler.WoodcutterJob;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

/**
 * 油锯（docs/047）：锯断树脚，整棵树跟着倒；蹲下只锯一段。烧汽油，每段原木 10 mB，尾气放在原地。
 * 对着装油的容器右键灌，或者把油罐拿在另一只手里右键。没油的油锯只是一块铁。
 */
public final class ChainsawItem extends AxeItem {
    /** 一棵树的原木由玩家的破坏流程一段段拆，那也会回到 {@link #mineBlock}：正在放倒时不再认新的树。 */
    private static boolean felling;

    public ChainsawItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    private static Mixture fuel(ItemStack saw) {
        FluidContent content = saw.get(FluidModule.FLUID.get());
        return content == null ? Mixture.empty(Heat.AMBIENT_K) : Oils.layer(content.toSolution());
    }

    public static double fuelMb(ItemStack saw) {
        return Oils.volumeMb(fuel(saw));
    }

    public static void setFuel(ItemStack saw, Mixture petrol) {
        saw.set(FluidModule.FLUID.get(), FluidContent.of(Oils.of(petrol)));
    }

    /** 点火花的发动机点得着的油：汽油，掺一点别的不要紧。 */
    private static boolean burns(Mixture oil) {
        return !oil.isEmpty() && oil.components().stream().allMatch(EngineRules::isFuel)
                && EngineRules.unsuited(EngineRules.Cycle.SPARK, oil) < EngineRules.REFUSED;
    }

    private static Component level(ItemStack saw) {
        return Component.translatable("message.trtr.chainsaw.fuel", String.format(Locale.ROOT, "%.0f", fuelMb(saw)), String.format(Locale.ROOT, "%.0f", ArmsRules.SAW_TANK_MB));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof LiquidPort port)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        ItemStack saw = context.getItemInHand();
        Player player = context.getPlayer();
        double room = ArmsRules.SAW_TANK_MB - fuelMb(saw);
        if (room >= 1) {
            if (burns(Oils.layer(port.peek(room)))) {
                setFuel(saw, fuel(saw).plusAll(Oils.layer(port.drain(room))));
                level.playSound(null, context.getClickedPos(), SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 0.9F);
            } else if (player != null) {
                player.displayClientMessage(Component.translatable("message.trtr.chainsaw.not_petrol"), true);
                return InteractionResult.CONSUME;
            }
        }
        if (player != null) player.displayClientMessage(level(saw), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack saw = player.getItemInHand(hand);
        ItemStack can = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        Solution carried = FluidItems.capacity(can) > 0 && can.getCount() == 1 ? FluidItems.content(can) : Solution.EMPTY;
        if (carried.isEmpty()) return InteractionResultHolder.pass(saw);
        if (level.isClientSide()) return InteractionResultHolder.success(saw);
        Mixture petrol = Oils.layer(carried);
        double room = ArmsRules.SAW_TANK_MB - fuelMb(saw);
        if (carried.waterMb() > 0.01 * carried.volumeMb() || !burns(petrol)) {
            player.displayClientMessage(Component.translatable("message.trtr.chainsaw.not_petrol"), true);
        } else {
            double part = Math.min(1, room / Oils.volumeMb(petrol));
            setFuel(saw, fuel(saw).plusAll(petrol.scaled(part)));
            if (!player.hasInfiniteMaterials()) FluidItems.setContent(can, part >= 1 - 1e-6 ? Solution.EMPTY : carried.scaled(1 - part));
            level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8F, 0.9F);
            player.displayClientMessage(level(saw), true);
        }
        return InteractionResultHolder.consume(saw);
    }

    private static boolean runs(ItemStack saw) {
        return fuelMb(saw) >= ArmsRules.SAW_MB_PER_LOG - 1e-6;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return !runs(stack) ? 1 : state.is(BlockTags.LEAVES) ? ArmsRules.SAW_SPEED : super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        boolean ran = runs(stack);
        super.mineBlock(stack, level, state, pos, miner);
        if (ran && level instanceof ServerLevel server && state.is(BlockTags.LOGS)) {
            burn(stack, server, pos);
            if (!felling && miner instanceof ServerPlayer player && !player.isShiftKeyDown()) fell(server, pos, player, stack);
        }
        return true;
    }

    private static void burn(ItemStack saw, ServerLevel level, BlockPos pos) {
        Mixture petrol = fuel(saw);
        double part = Math.min(1, ArmsRules.SAW_MB_PER_LOG / Oils.volumeMb(petrol));
        setFuel(saw, petrol.scaled(1 - part));
        Atmosphere.release(level, pos, EngineRules.exhaust(EngineRules.Cycle.SPARK, petrol.scaled(part)));
    }

    /** 从断口往上连着的原木一段段落下来；油尽或锯坏了就停在那里。 */
    private static void fell(ServerLevel level, BlockPos stump, ServerPlayer player, ItemStack saw) {
        List<BlockPos> logs = WoodcutterJob.tree(level, stump, true);
        if (logs == null) return;
        level.playSound(null, stump, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.0F, 0.5F);
        felling = true;
        try {
            for (BlockPos log : logs) {
                if (log.equals(stump) || !level.getBlockState(log).is(BlockTags.LOGS)) continue;
                if (player.getMainHandItem() != saw || !runs(saw)) {
                    player.displayClientMessage(Component.translatable("message.trtr.chainsaw.empty"), true);
                    return;
                }
                player.gameMode.destroyBlock(log);
            }
        } finally {
            felling = false;
        }
        player.displayClientMessage(level(saw), true);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return ability == ItemAbilities.AXE_DIG;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(level(stack).copy().withStyle(runs(stack) ? ChatFormatting.DARK_GREEN : ChatFormatting.RED));
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return Upkeep.enchantability(stack);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack material) {
        return Upkeep.repairs(stack, material);
    }
}
