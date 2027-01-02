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
        if (context.getPlayer() != null && machine.speed() <= 0 && Journal.isHammer(context.getPlayer().getOffhandItem())) {
            level.playSound(null, context.getClickedPos(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 0.6F, 0.5F);
            context.getPlayer().displayClientMessage(ring(machine), true);
            return InteractionResult.CONSUME;
        }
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
            case SHUDDER -> SoundEvents.CHAIN_STEP;
            case RATTLE -> SoundEvents.WOODEN_TRAPDOOR_CLOSE;
        };
    }

    private static float pitch(Sound sound) {
        return switch (sound) {
            case HUM -> 0.8F;
            case WOBBLE -> 0.7F;
            case KNOCK -> 0.6F;
            case SCREECH -> 1.9F;
            case BEAT -> 0.6F;
            case SHUDDER -> 0.5F;
            case RATTLE -> 1.4F;
        };
    }

    /** 耳朵数得出来的快慢，差不到一成：取两位有效数字。 */
    private static long roughly(double perMinute) {
        long step = (long) Math.max(1, Math.pow(10, Math.floor(Math.log10(perMinute)) - 1));
        return Math.round(perMinute / step) * step;
    }

    /**
     * 停着的时候敲一锤，听它自己一秒哆嗦几下：整根轴自己的快慢，连同带上活塞机以后哪几档转速会抖。轴上还没接动力机也敲得出来，
     * 所以装之前就知道该把快慢定在哪儿。高过 {@link #TOP_RPM} 的转速这些轴到不了，不说。
     */
    static Component ring(MechanicalBlockEntity machine) {
        java.util.List<Double> natural = machine.ring(com.trtr.process.Shafting.rpm(TOP_RPM * 2));
        if (natural.isEmpty()) return Component.translatable("message.trtr.listen.ring.stiff");
        MutableComponent line = Component.empty();
        for (double own : natural.subList(0, Math.min(2, natural.size()))) {
            double perMinute = com.trtr.process.Shafting.toRpm(own);
            if (!line.getSiblings().isEmpty()) line.append("；");
            line.append(Component.translatable("message.trtr.listen.ring", roughly(perMinute), roughly(perMinute / 2), roughly(perMinute), roughly(perMinute * 2)));
        }
        return line;
    }

    private static final double TOP_RPM = 1000;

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
