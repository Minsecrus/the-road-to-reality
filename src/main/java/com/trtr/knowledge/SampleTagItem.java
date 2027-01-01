package com.trtr.knowledge;

import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.measure.Stamps;
import com.trtr.process.NotebookData.Stamp;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 料签：对着炉子、矿脉、料堆或者空处右键，写下来历；另一只手拿着料，写好就系在那一叠上，一叠一张。
 * 拿空白签对着系了签的料潜行右键，把旧签解下来。写什么见 {@link Stamps}。
 */
public class SampleTagItem extends Item {
    public SampleTagItem(Properties properties) {
        super(properties);
    }

    /** 抢在方块自己的右键之前：对着坩埚炉写签，不该把炉盖掀了。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() == null) return InteractionResult.PASS;
        return tag(context.getLevel(), context.getPlayer(), context.getHand(), context.getClickedPos());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        InteractionResult result = tag(level, player, hand, null);
        return new InteractionResultHolder<>(result, player.getItemInHand(hand));
    }

    private static InteractionResult tag(Level level, Player player, InteractionHand hand, @Nullable BlockPos at) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        ItemStack tags = player.getItemInHand(hand);
        ItemStack goods = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        Stamp worn = goods.get(KnowledgeModule.SAMPLED.get());
        if (player.isSecondaryUseActive()) {
            if (worn == null || goods.getItem() instanceof SampleTagItem) return InteractionResult.PASS;
            goods.remove(KnowledgeModule.SAMPLED.get());
            KnappingMenu.give(player, written(worn));
            say(player, "removed");
            return InteractionResult.CONSUME;
        }
        Stamp label = tags.get(KnowledgeModule.SAMPLED.get());
        boolean fresh = label == null;
        if (fresh) label = at == null ? Stamps.spot(level, player.blockPosition()) : Stamps.at(level, at);
        level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, 0.4F, 1.4F);
        if (Compositions.of(goods).isEmpty()) { // 手里没有要贴的料：只写好，留着回头系
            if (!fresh) return InteractionResult.PASS;
            tags.consume(1, player);
            KnappingMenu.give(player, written(label));
            say(player, "written");
            return InteractionResult.CONSUME;
        }
        if (label.equals(worn)) return InteractionResult.PASS;
        goods.set(KnowledgeModule.SAMPLED.get(), label);
        tags.consume(1, player);
        if (worn != null) KnappingMenu.give(player, written(worn));
        say(player, "tied");
        return InteractionResult.CONSUME;
    }

    private static ItemStack written(Stamp label) {
        ItemStack tag = new ItemStack(KnowledgeModule.SAMPLE_TAG.get());
        tag.set(KnowledgeModule.SAMPLED.get(), label);
        return tag;
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.trtr.sample_tag." + key), true);
    }
}
