package com.trtr.power;

import com.trtr.process.Vibration;
import com.trtr.process.Vibration.Loudness;
import com.trtr.process.Vibration.Sound;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * 听棒（docs/018 听音与振动）：一根铁棍，一头抵着轴承座，木头的那一头贴着耳朵。转着的时候就听得出里面有什么毛病，
 * 比站在旁边听见早得多。铁传声，隔壁的也顺着轴传过来，隔一格轻一半：挨个抵一遍，最响的那一副才是病根。
 */
public final class ListeningRodItem extends Item {
    public ListeningRodItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** 机器自己也接右键，会抢在 useOn 前面。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof MechanicalBlockEntity machine)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        Vibration heard = machine.heard();
        for (Sound sound : heard.heard()) {
            float loud = (float) Math.min(1, 0.25 + heard.level(sound) / 6);
            level.playSound(null, context.getClickedPos(), noise(sound), SoundSource.BLOCKS, loud, pitch(sound));
        }
        if (context.getPlayer() != null) {
            // What is heard may have come along the shaft; what is to be done is for this one alone, and it is not the rod that judges.
            com.trtr.upkeep.Fault due = com.trtr.upkeep.Upkeep.due(machine);
            MutableComponent said = tell(machine, heard).copy();
            if (due != null) said.append(" · ").append(Component.translatable("message.trtr.listen.due", due.sign(), due.task()));
            context.getPlayer().displayClientMessage(said, true);
        }
        return InteractionResult.CONSUME;
    }

    private static SoundEvent noise(Sound sound) {
        return switch (sound) {
            case HUM -> SoundEvents.BEACON_AMBIENT;
            case WOBBLE -> SoundEvents.MINECART_RIDING;
            case KNOCK -> SoundEvents.CHAIN_PLACE;
            case SCREECH -> SoundEvents.ARMOR_STAND_HIT;
            case BEAT -> SoundEvents.PISTON_EXTEND;
        };
    }

    private static float pitch(Sound sound) {
        return switch (sound) {
            case HUM -> 0.8F;
            case WOBBLE -> 0.7F;
            case KNOCK -> 0.6F;
            case SCREECH -> 1.9F;
            case BEAT -> 0.6F;
        };
    }

    /** 听见了什么，响的在前；都轻得听不出来，就是好的。 */
    static Component tell(MechanicalBlockEntity machine, Vibration heard) {
        if (machine.speed() <= 0 && heard.heard().isEmpty()) return Component.translatable("message.trtr.listen.still");
        if (heard.heard().isEmpty()) return Component.translatable("message.trtr.listen.smooth");
        MutableComponent line = Component.empty();
        for (Sound sound : heard.heard()) {
            if (!line.getSiblings().isEmpty()) line.append(" · ");
            line.append(Component.translatable("message.trtr.listen." + sound.name().toLowerCase(java.util.Locale.ROOT),
                    Component.translatable("message.trtr.listen.loud." + Loudness.of(heard.level(sound)).name().toLowerCase(java.util.Locale.ROOT))));
        }
        return line;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.listening_rod").withStyle(ChatFormatting.GRAY));
    }
}
