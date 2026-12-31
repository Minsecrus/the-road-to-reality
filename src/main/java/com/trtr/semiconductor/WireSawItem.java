package com.trtr.semiconductor;

import com.trtr.crafting.KnappingMenu;
import com.trtr.life.LifeItems;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 线锯：一根绷着的钢丝，蘸碳化硅来回拉。一只手拿锯右键，另一只手拿棒：锯下更脏的那一头的四分之一，两截都还给你。
 * 蹲着锯是切籽晶：从干净的那头切一段，挑晶粒最大的地方切成四粒。
 */
public class WireSawItem extends LifeItems.PlainTool {
    public static final int SEEDS = 4;

    public WireSawItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack saw = player.getItemInHand(hand);
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack held = player.getItemInHand(other);
        Crystal crystal = held.get(Samples.CRYSTAL.get());
        if (crystal == null) return InteractionResultHolder.pass(saw);
        if (level.isClientSide()) return InteractionResultHolder.success(saw);
        boolean seeds = player.isShiftKeyDown();
        String refusal = seeds && !crystal.single() && crystal.dislocations() > Crystal.COARSE ? "message.trtr.wire_saw.fine_grain"
                : crystal.length() < 2 ? "message.trtr.wire_saw.too_short" : null;
        if (refusal != null) {
            player.displayClientMessage(Component.translatable(refusal), true);
            return InteractionResultHolder.fail(saw);
        }
        Crystal[] halves = cut(crystal, seeds ? 1 : Math.max(1, crystal.length() / 4), seeds != crystal.dirtierAtTail());
        held.shrink(1);
        KnappingMenu.give(player, SemiconductorModule.stack(halves[0]));
        KnappingMenu.give(player, seeds ? SemiconductorModule.seed(crystal.material(), crystal.dislocations(), SEEDS) : SemiconductorModule.stack(halves[1]));
        saw.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        level.playSound(null, player.blockPosition(), SoundEvents.AXE_SCRAPE, SoundSource.PLAYERS, 0.7F, 1.6F);
        return InteractionResultHolder.sidedSuccess(saw, false);
    }

    /** 从一头锯下 cells 段：{留下的, 锯下的}。 */
    static Crystal[] cut(Crystal crystal, int cells, boolean tail) {
        int length = crystal.length();
        return tail ? new Crystal[] {crystal.part(0, length - cells), crystal.part(length - cells, length)}
                : new Crystal[] {crystal.part(cells, length), crystal.part(0, cells)};
    }
}
