package com.trtr.control;

import java.util.List;

import com.trtr.TRTRComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 示教盒：先点机械手，再照顺序点它要去的地方，头一处是取、下一处是放，轮着来；蹲着点是空手按一下。最后再点一次机械手，它就开始做。
 * 撞歪了、打过人停下来的，拿它点一下找正。
 */
public class TeachPendantItem extends Item {
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> ARM = TRTRComponents.COMPONENTS.registerComponentType("taught_arm",
            builder -> builder.persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC));

    static void register() {
        ARM.getId();
    }

    public TeachPendantItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.teach_pendant").withStyle(ChatFormatting.GRAY));
    }

    /** 抢在设备自己的右键前面。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.getAbilities().mayBuild) return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Component says;
        if (level.getBlockEntity(context.getClickedPos()) instanceof RobotArmBlockEntity arm) {
            stack.set(ARM.get(), GlobalPos.of(level.dimension(), context.getClickedPos()));
            says = arm.pendant();
        } else {
            GlobalPos taught = stack.get(ARM.get());
            if (taught == null || !taught.dimension().equals(level.dimension()) || !level.isLoaded(taught.pos()) || !(level.getBlockEntity(taught.pos()) instanceof RobotArmBlockEntity arm)) {
                says = Component.translatable("message.trtr.robot_arm.which");
            } else {
                says = arm.teach(context.getClickedPos(), context.getClickedFace(), player.isShiftKeyDown());
            }
        }
        level.playSound(null, context.getClickedPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.25F, 1.6F);
        player.displayClientMessage(says, true);
        return InteractionResult.CONSUME;
    }
}
