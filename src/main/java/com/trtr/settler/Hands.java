package com.trtr.settler;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.jetbrains.annotations.Nullable;

/**
 * 工人的"手"：很多设备的操作只有"玩家右键"这一条路（铁砧的锤击、溜槽的投料、电解槽的出槽……），
 * 方块自己的代码里要一个 {@code Player}。工人借一个假玩家去点，走的是和玩家完全相同的代码
 * （交互事件、方块的 useItemOn、物品的 useOn），所以条件、消耗、产物都一样。
 *
 * <p>假玩家只在一次动作里存在：手里的东西来自工人身上，动作结束后手里和背包里的一切回到工人身上。
 * 它不是任何聚落的主人，也不在线上玩家名单里，所以不会被"带徒弟"的观察记成亲手做过。
 */
public final class Hands {
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("5e771e12-7a1d-4c0f-9d3b-0a5e771e1200"),
            "[trtr-settler]");

    /** 这个玩家是不是工人借来的手。 */
    public static boolean isBorrowed(net.minecraft.world.entity.player.Player player) {
        return PROFILE.getId().equals(player.getUUID());
    }

    /** 站在工人位置上的假玩家，背包是空的。 */
    public static FakePlayer of(SettlerEntity worker, ServerLevel level) {
        FakePlayer player = FakePlayerFactory.get(level, PROFILE);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = worker.position();
        player.setPos(at.x, at.y, at.z);
        player.setShiftKeyDown(false);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.setHealth(player.getMaxHealth());
        return player;
    }

    /** 把假玩家手里和背包里的东西全部交还工人。 */
    public static void collect(SettlerEntity worker, FakePlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.removeItemNoUpdate(slot);
            if (!stack.isEmpty()) worker.carry(stack);
        }
    }

    /**
     * 用工人身上第一叠符合 held 的东西（held 为 null 表示空手）右键一个方块的某一面。
     * offhand 不为 null 时另一只手拿着第一叠符合它的东西（鞣池的明矾配盐、铁砧的冲子）。
     *
     * @return 这一下有没有被方块或物品接受
     */
    public static boolean click(SettlerEntity worker, ServerLevel level, BlockPos pos, Direction face,
            @Nullable Predicate<ItemStack> held, @Nullable Predicate<ItemStack> offhand, boolean sneak, double hitX, double hitZ) {
        FakePlayer player = of(worker, level);
        ItemStack stack = held == null ? ItemStack.EMPTY : takeStack(worker, held);
        if (held != null && stack.isEmpty()) return false;
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        if (offhand != null) player.setItemInHand(InteractionHand.OFF_HAND, takeStack(worker, offhand));
        player.setShiftKeyDown(sneak);
        if (!stack.isEmpty()) player.getCooldowns().removeCooldown(stack.getItem());
        Vec3 where = new Vec3(pos.getX() + hitX, pos.getY() + (face == Direction.UP ? 1 : face == Direction.DOWN ? 0 : 0.5),
                pos.getZ() + hitZ);
        InteractionResult result = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(where, face, pos, false));
        player.setShiftKeyDown(false);
        collect(worker, player);
        return result.consumesAction();
    }

    public static boolean click(SettlerEntity worker, ServerLevel level, BlockPos pos, @Nullable Predicate<ItemStack> held) {
        return click(worker, level, pos, Direction.UP, held, null, false, 0.5, 0.5);
    }

    public static boolean click(SettlerEntity worker, ServerLevel level, BlockPos pos, Direction face,
            @Nullable Predicate<ItemStack> held, boolean sneak) {
        return click(worker, level, pos, face, held, null, sneak, 0.5, 0.5);
    }

    /** 借假玩家做一件别的事（调一个只收 Player 的方法），做完把他得到的东西交还工人。 */
    public static void with(SettlerEntity worker, ServerLevel level, Consumer<FakePlayer> action) {
        FakePlayer player = of(worker, level);
        action.accept(player);
        collect(worker, player);
    }

    /** 这个工人去修东西时的那双手（{@link com.trtr.upkeep.Mender}）。 */
    public static com.trtr.upkeep.Mender mender(SettlerEntity worker, ServerLevel level) {
        return new com.trtr.upkeep.Mender() {
            @Override
            public boolean click(BlockPos at, Direction face, @Nullable Predicate<ItemStack> held, @Nullable Predicate<ItemStack> offhand, boolean sneaking) {
                return Hands.click(worker, level, at, face, held, offhand, sneaking, 0.5, 0.5);
            }

            @Override
            public boolean click(net.minecraft.world.entity.Entity vehicle, Predicate<ItemStack> held) {
                ItemStack taken = takeStack(worker, held);
                if (taken.isEmpty()) return false;
                boolean[] done = new boolean[1];
                with(worker, level, hands -> {
                    hands.setItemInHand(InteractionHand.MAIN_HAND, taken);
                    done[0] = hands.interactOn(vehicle, InteractionHand.MAIN_HAND).consumesAction();
                });
                return done[0];
            }
        };
    }

    /** 从工人身上取出整叠符合条件的东西。 */
    static ItemStack takeStack(SettlerEntity worker, Predicate<ItemStack> filter) {
        var inventory = worker.inventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && filter.test(stack)) {
                return inventory.removeItemNoUpdate(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    private Hands() {}
}
