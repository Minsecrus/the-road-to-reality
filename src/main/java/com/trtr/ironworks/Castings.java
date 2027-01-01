package com.trtr.ironworks;

import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.ordnance.OrdnanceModule;
import com.trtr.process.CastForm;
import com.trtr.process.Flaw;
import com.trtr.process.Soundness;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 铸件里的空洞（{@link Soundness}）跟着铸件走，切削也切不掉；敲一敲听得出大的，照片子看得见全部。 */
public final class Castings {
    public static Flaw flaw(ItemStack stack) {
        return stack.getOrDefault(FitModule.FLAW.get(), Flaw.NONE);
    }

    public static ItemStack with(ItemStack stack, Flaw flaw) {
        if (flaw.equals(Flaw.NONE)) stack.remove(FitModule.FLAW.get());
        else stack.set(FitModule.FLAW.get(), flaw);
        return stack;
    }

    /** 铸件，和从铸件、钢锭做出来的东西：敲得出声音，照得出毛病。 */
    public static boolean isCast(ItemStack stack) {
        Parts.Feature feature = Parts.feature(stack);
        return stack.has(FitModule.FLAW.get()) || com.trtr.forge.Workpieces.isStock(stack) || IronworksModule.castingOf(stack) != null || stack.is(OrdnanceModule.CANNON_BARREL.get()) || stack.is(IronworksModule.BORED_CYLINDER.get())
                || feature == Parts.Feature.GEAR || feature == Parts.Feature.FRAME;
    }

    /** 砂型上扎着几只冒口。 */
    public static int risers(ItemStack mold) {
        return Math.clamp(mold.getOrDefault(IronworksModule.RISERS.get(), 0), 0, Soundness.MAX_RISERS);
    }

    /** 浇满这一型要多少 mol：铸件加冒口。 */
    public static double poured(CastForm form, int risers) {
        return form.mol() * (1 + Soundness.RISER * risers);
    }

    /** 一手锤子一手铸件，对着空中敲一下：实的清亮，空的发闷，裂了的沙哑。小的气孔听不出来。 */
    static void tap(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack hammer = event.getItemStack();
        ItemStack piece = player.getItemInHand(event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!ForgeAnvilBlock.isHammer(hammer) || !isCast(piece)) return;
        Level level = event.getLevel();
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (level.isClientSide()) return;
        Flaw flaw = flaw(piece);
        String heard = flaw.crack() >= 20 ? "cracked" : flaw.voids() >= Soundness.HEARD ? "dull" : "clear";
        level.playSound(null, player.blockPosition(), heard.equals("clear") ? SoundEvents.NOTE_BLOCK_BELL.value() : heard.equals("dull") ? SoundEvents.BASALT_BREAK : SoundEvents.CHAIN_BREAK,
                SoundSource.PLAYERS, 0.9F, heard.equals("clear") ? 0.9F : 0.5F);
        player.displayClientMessage(Component.translatable("message.trtr.casting.sounds_" + heard), true);
    }

    /** 片子上看得见的：缩孔一团黑，在最厚的地方；气孔是散着的小圆点；裂纹是一道细线。 */
    public static Component radiograph(ItemStack piece) {
        Flaw flaw = flaw(piece);
        if (flaw.voids() < 0.1 && flaw.crack() == 0) return Component.translatable("message.trtr.radiograph.sound");
        MutableComponent seen = Component.empty();
        if (flaw.shrink() > 0) seen.append(Component.translatable("message.trtr.radiograph.shrink", percent(flaw.shrink())));
        if (flaw.gas() > 0) seen.append(Component.translatable("message.trtr.radiograph.gas", percent(flaw.gas())));
        if (flaw.crack() > 0) seen.append(Component.translatable("message.trtr.radiograph.crack", flaw.crack()));
        return seen;
    }

    private static String percent(int thousandths) {
        return String.format(java.util.Locale.ROOT, "%.1f", thousandths / 10.0);
    }

    private Castings() {}
}
