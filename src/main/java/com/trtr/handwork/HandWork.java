package com.trtr.handwork;

import java.util.function.Consumer;

import com.trtr.TRTRItems;
import com.trtr.dressing.DressingEvents;
import com.trtr.dressing.Grains;
import com.trtr.item.HammerItem;
import com.trtr.item.SieveItem;
import com.trtr.life.LifeEvents;
import com.trtr.life.LifeGaps;
import com.trtr.process.GrainSize;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 开局的三样手工活：碎矿、淘洗、刮皮（docs/056）。一手拿料一手拿工具，和放在工位上一下一下做，走的是同一份计算：
 * 产物和磨损都出自 {@link #finish}，工夫都出自 {@link #ticks}。
 */
public enum HandWork {
    CRUSH(SoundEvents.STONE_BREAK, 0.8F, 0.9F),
    WASH(SoundEvents.BUCKET_FILL, 0.5F, 1.3F),
    SCRAPE(SoundEvents.BRUSH_GENERIC, 0.8F, 0.9F),
    CHOP(SoundEvents.WOOD_BREAK, 0.9F, 0.9F);

    /** 工位上一件料分几下做完。按住右键时客户端每 4 刻点一次，三下 12 刻，正好是双手按住时隔 10 刻冷却做一件的快慢。 */
    public static final int PARTS = 3;
    private static final int TICKS = 10;

    private final SoundEvent sound;
    private final float volume, pitch;

    HandWork(SoundEvent sound, float volume, float pitch) {
        this.sound = sound;
        this.volume = volume;
        this.pitch = pitch;
    }

    /** 这门活收的料。 */
    public boolean takes(ItemStack stack) {
        return switch (this) {
            case CRUSH -> Grains.isChunk(stack);
            case WASH -> stack.is(TRTRItems.CRUSHED_ORE.get()) || Grains.isTailings(stack);
            case SCRAPE -> stack.is(TRTRItems.HIDE.get());
            case CHOP -> stack.is(net.minecraft.tags.ItemTags.LOGS);
        };
    }

    public boolean isTool(ItemStack stack) {
        return switch (this) {
            case CRUSH -> stack.getItem() instanceof HammerItem;
            case WASH -> stack.getItem() instanceof SieveItem;
            case SCRAPE -> LifeEvents.isCutter(stack);
            case CHOP -> stack.getItem() instanceof net.minecraft.world.item.AxeItem;
        };
    }

    /** 一件料做出什么。洗尾矿可能什么也留不下，返回空物品。 */
    public ItemStack product(ItemStack piece) {
        return switch (this) {
            case CRUSH -> Grains.crushed(piece, GrainSize.COARSE);
            case WASH -> DressingEvents.sieved(piece);
            case SCRAPE -> new ItemStack(TRTRItems.SCRAPED_HIDE.get());
            case CHOP -> new ItemStack(com.trtr.heat.HeatModule.GREEN_FIREWOOD.get(),
                    com.trtr.interaction.SurvivalInteractions.FIREWOOD_PER_LOG);
        };
    }

    /** 一件料做完还剩下什么：淘出来的尾矿，没拿到的铜都在里面。别的活不剩。 */
    public ItemStack leavings(ItemStack piece) {
        return this == WASH ? DressingEvents.washedOut(piece) : ItemStack.EMPTY;
    }

    /** 黑曜石片比燧石锋利：快一倍（docs/020 材料）。 */
    private static boolean keen(Item tool) {
        return tool == LifeGaps.OBSIDIAN_FLAKE.get();
    }

    /** 做一件料的工夫，刻。 */
    public static int ticks(Item tool) {
        return keen(tool) ? TICKS / 2 : TICKS;
    }

    /** 工位上一下做掉几份。 */
    static int reach(Item tool) {
        return keen(tool) ? 2 : 1;
    }

    /** 工位上从做完 before 份到做完 after 份的工夫；一件料的几下加起来正好是 {@link #ticks}。 */
    static int ticks(Item tool, int before, int after) {
        return ticks(tool) * after / PARTS - ticks(tool) * before / PARTS;
    }

    /** 做完一件：工具磨一下，返回产物。料由调用的一方扣掉。 */
    ItemStack finish(ItemStack piece, ItemStack tool, Player player, Consumer<Item> broken) {
        ItemStack made = product(piece);
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
        tool.hurtAndBreak(1, (ServerLevel) player.level(), player, broken);
        if (this == CHOP) player.causeFoodExhaustion(0.1F);
        return made;
    }

    /** 工具在 hand 上、料在另一只手上，做一件。两只手拿的不是这门活返回 PASS。 */
    public InteractionResult byHand(Player player, InteractionHand hand) {
        ItemStack tool = player.getItemInHand(hand);
        ItemStack material = player.getItemInHand(other(hand));
        if (!isTool(tool) || !takes(material)) return InteractionResult.PASS;
        if (player.level().isClientSide()) return InteractionResult.SUCCESS;
        Item item = tool.getItem();
        if (player.getCooldowns().isOnCooldown(item)) return InteractionResult.CONSUME;
        ItemStack piece = material.consumeAndReturn(1, player);
        ItemStack left = leavings(piece);
        ItemStack made = finish(piece, tool, player, broken -> player.onEquippedItemBroken(broken, LivingEntity.getSlotForHand(hand)));
        if (!made.isEmpty()) com.trtr.crafting.KnappingMenu.give(player, made);
        if (!left.isEmpty()) com.trtr.crafting.KnappingMenu.give(player, left);
        player.getCooldowns().addCooldown(item, ticks(item));
        return InteractionResult.CONSUME;
    }

    public static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }
}
