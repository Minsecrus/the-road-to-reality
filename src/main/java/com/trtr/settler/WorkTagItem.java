package com.trtr.settler;

import java.util.List;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 工牌（docs/021 职业）：右键居民把他写上工牌（见 {@link SettlerEntity#mobInteract}），再右键工位指派。
 * 指派要过三道门槛：工位认得出职业、文明等级够、聚落主人亲手做成过这道工序。
 * 工牌不消耗，指派后擦掉名字可以再用。起了名字的工牌会把名字给居民。
 */
public class WorkTagItem extends Item {
    public WorkTagItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(SettlerModule.SETTLER_REF.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(stack.has(SettlerModule.SETTLER_REF.get()) ? "tooltip.trtr.work_tag.bound"
                : "tooltip.trtr.work_tag").withStyle(ChatFormatting.GRAY));
    }

    /** 写了名字的工牌先于方块自己的右键：钟、窑、机床空手右键都有话说，轮到 {@link #useOn} 就太晚了。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return stack.has(SettlerModule.SETTLER_REF.get()) && context.getLevel() instanceof ServerLevel level
                && Professions.forWorkstation(level, context.getClickedPos(), level.getBlockState(context.getClickedPos())) != null ? useOn(context) : InteractionResult.PASS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) {
            return InteractionResult.SUCCESS;
        }
        Player player = context.getPlayer();
        Component problem = assign(level, player, context.getItemInHand(), context.getClickedPos());
        if (problem != null) player.displayClientMessage(problem, true);
        return InteractionResult.CONSUME;
    }

    /**
     * 用工牌指派。成功返回 null 并擦掉工牌上的名字；否则返回原因。
     */
    @Nullable
    public static Component assign(ServerLevel level, Player player, ItemStack tag, BlockPos pos) {
        UUID ref = tag.get(SettlerModule.SETTLER_REF.get());
        if (ref == null) {
            return Component.translatable("message.trtr.tag_no_settler");
        }
        if (!(level.getEntity(ref) instanceof SettlerEntity settler) || !settler.isAlive() || settler.isTrader()) {
            tag.remove(SettlerModule.SETTLER_REF.get());
            return Component.translatable("message.trtr.tag_settler_gone");
        }
        Settlement settlement = settler.settlement();
        if (settlement == null || !settlement.canManage(player)) {
            return Component.translatable("message.trtr.not_your_settler");
        }
        BlockState state = level.getBlockState(pos);
        Profession profession = Professions.forWorkstation(level, pos, state);
        if (profession == null) {
            return Component.translatable("message.trtr.not_a_workstation");
        }
        // docs/021 六：工位落在别人的聚落里、而这个玩家在那边没有授权，就不能把自己的工人派去用人家的设备和仓库。
        Settlement there = SettlementData.get(level).at(pos);
        if (there != null && there != settlement && !there.canManage(player)) {
            return Component.translatable("message.trtr.station_not_yours");
        }
        if (Settlements.civLevel(level, settlement) < profession.minLevel()) {
            return Component.translatable("message.trtr.profession_level", profession.name(), profession.minLevel());
        }
        if (!profession.mastered(level, settlement)) {
            return Component.translatable("message.trtr.profession_not_mastered", profession.name());
        }
        Component objection = profession.objection(level, settlement, pos);
        if (objection != null) return objection;
        settler.assign(profession, pos);
        settlement.rememberStation(pos);
        tag.remove(SettlerModule.SETTLER_REF.get());
        player.displayClientMessage(Component.translatable("message.trtr.assigned", settler.getName(), profession.name()), true);
        return null;
    }
}
