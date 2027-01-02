package com.trtr.radiation;

import com.trtr.process.RadiationRules;
import com.trtr.settler.SettlerEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 封好的源：玻璃和铂里的一毫克镭，或者堆里照出来的钴。另一只手拿着铸件右键，照一张相（{@link Radiography}）；
 * 在医馆里对着病倒的居民右键，贴着病灶放一阵，他少躺一天，一天一次。
 */
public class SealedSourceItem extends Item {
    private static final String TREATED = "trtr_radium_day";

    public SealedSourceItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack source = player.getItemInHand(hand);
        ItemStack piece = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!Radiography.canExpose(piece)) return InteractionResultHolder.pass(source);
        if (!level.isClientSide() && Radiography.expose(player, piece)) {
            level.playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.5F, 1.2F);
        }
        return InteractionResultHolder.sidedSuccess(source, level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof SettlerEntity settler)) return InteractionResult.PASS;
        if (player.level() instanceof ServerLevel level) {
            String outcome = treat(level, settler);
            player.displayClientMessage(outcome.equals("not_infirmary") ? Exposure.notNursed(level, settler)
                    : Component.translatable("message.trtr.radium_treatment." + outcome, settler.getName()), true);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    /** 给一个病人贴一次；返回结果的译文键后缀。 */
    public static String treat(ServerLevel level, SettlerEntity settler) {
        if (settler.offWorkDays() <= 0) return "healthy";
        if (!Exposure.nursed(level, settler)) return "not_infirmary";
        long day = level.getDayTime() / 24000;
        if (settler.getPersistentData().contains(TREATED) && settler.getPersistentData().getLong(TREATED) == day) return "again";
        settler.getPersistentData().putLong(TREATED, day);
        settler.setOffWorkDays(settler.offWorkDays() - 1);
        Exposure.dose(settler, 20, true); // aimed at the sore, but the rest of him gets a share
        return "done";
    }
}
