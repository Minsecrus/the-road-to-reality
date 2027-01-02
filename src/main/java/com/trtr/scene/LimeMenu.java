package com.trtr.scene;

import com.trtr.block.Bellows;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KilnWares;
import com.trtr.life.LifeModule;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimePieces;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.LimeRules;
import com.trtr.process.LimeTrial;
import com.trtr.process.MechanicalPower;
import com.trtr.process.WareFiring;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 砌筑竖窑界面的服务端一半。手法：
 * <ul>
 * <li>架子：一格一格，和陶窑一样。
 * <li>料柱：拿着石灰岩或炭，左键照一块石头两块炭的比例尽量多码，右键不管比例码一件；窑凉着，空手点一下拿回最顶上那件。
 * <li>火膛：燃料左键尽量多添、右键添一份；火把点火；窑够热了投盐。Shift 点格子里的炭，正好补上试算说缺的几块。
 * <li>窑底的石灰、灰堆点一下取走；风箱按住就压。
 * </ul>
 */
public final class LimeMenu extends SceneMenu {
    /** 部件 0～26 是架子的格。 */
    public static final int COLUMN = KilnHearthBlockEntity.MAX_SLOTS, FIRE = COLUMN + 1, LIME = COLUMN + 2, ASH = COLUMN + 3, BELLOWS = COLUMN + 4, SCALE = COLUMN + 5, BOARD = COLUMN + 6;

    private static final int GLANCE_TICKS = 5;

    private final KilnHearthBlockEntity kiln;
    private LimeState seen = LimeState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals, refused;
    private LimeTrial<ItemStack> trial;
    private WareFiring<ItemStack> firing;

    /** 客户端：窑在哪里由服务端管，这里只有发过来的状态。 */
    public LimeMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public LimeMenu(int id, Inventory inventory, KilnHearthBlockEntity kiln) {
        super(ShaftModule.LIME_KILN.get(), id, inventory);
        this.kiln = kiln;
    }

    public static boolean open(Player player, KilnHearthBlockEntity kiln) {
        ServerPlayer server = viewer(player);
        if (server == null) return false;
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new LimeMenu(id, inventory, kiln), Component.translatable("block.trtr.kiln_hearth")));
        return true;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = LimeState.of(kiln, player).write(player.registryAccess());
            written.putInt("refusals", refusals);
            written.putInt("refused", refused);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = LimeState.read(state(), player.registryAccess());
    }

    public LimeState lime() {
        return kiln == null ? seen : LimeState.of(kiln, player);
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    @Override
    public boolean stillValid(Player who) {
        return kiln == null || !kiln.isRemoved() && kiln.getLevel() == who.level() && who.canInteractWithBlock(kiln.getBlockPos(), 4) && kiln.structureValid();
    }

    // ---- 动作

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, kiln.getBlockPos());
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who)) return;
        ItemStack held = getCarried();
        boolean one = act.button() == 1;
        switch (act.part()) {
            case COLUMN -> {
                if (held.isEmpty()) {
                    ItemStack top = kiln.takeTop();
                    give(who, top);
                    if (!top.isEmpty()) sound(SoundEvents.ITEM_PICKUP, 0.4F, 1.0F);
                } else if (lay(held, one) == 0) {
                    refuse(COLUMN);
                }
            }
            case FIRE -> {
                FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(held);
                if (fuel != null) stoke(fuel, held, one ? 1 : held.getCount());
                else if (held.is(LifeModule.SALT.get())) inWorld(who, held);
                else light(who, held.isEmpty() ? find(FirewoodStackBlock::isTorch) : held);
            }
            case LIME -> {
                for (ItemStack each : kiln.takeDrawn()) give(who, each);
                sound(SoundEvents.ITEM_PICKUP, 0.4F, 1.0F);
            }
            case ASH -> {
                give(who, kiln.takeAsh());
                sound(SoundEvents.ITEM_PICKUP, 0.4F, 1.0F);
            }
            case BELLOWS -> pump(who);
            default -> {
                if (act.part() >= 0 && act.part() < kiln.slots()) shelf(who, act.part(), held, one, act.shift());
            }
        }
    }

    private void shelf(ServerPlayer who, int slot, ItemStack held, boolean one, boolean shift) {
        if (!held.isEmpty()) {
            if (kiln.insertAt(slot, held, one ? 1 : held.getCount()) > 0) sound(SoundEvents.ITEM_PICKUP, 0.4F, 0.8F);
        } else if (shift) {
            for (int each = 0; each < kiln.slots(); each++) {
                if (!kiln.wareAt(each).isEmpty() && KilnHearthBlockEntity.finished(kiln.wareAt(each))) give(who, kiln.takeWare(each, Integer.MAX_VALUE));
            }
        } else if (!kiln.wareAt(slot).isEmpty()) {
            give(who, kiln.takeWare(slot, one ? 1 : Integer.MAX_VALUE));
        }
    }

    /** 往料柱上码，返回码了几件。 */
    private int lay(ItemStack stack, boolean one) {
        int wanted = one ? 1 : LimeState.wanted(kiln.columnCopy(), kiln.hasMouth() ? kiln.columnCapacity() : 0, kiln.fuelCount(), stack), laid = 0;
        for (; laid < wanted && !stack.isEmpty() && kiln.chargeColumn(stack); laid++) stack.shrink(1);
        if (laid > 0) sound(LimePieces.RULES.stone(stack) ? SoundEvents.STONE_PLACE : SoundEvents.GRAVEL_PLACE, 0.6F, 0.9F);
        return laid;
    }

    private int stoke(FurnaceFuel fuel, ItemStack stack, int wanted) {
        int added = 0;
        while (added < wanted && !stack.isEmpty() && kiln.addFuel(fuel)) {
            stack.shrink(1);
            added++;
        }
        if (added > 0) sound(SoundEvents.WOOD_PLACE, 0.6F, 1.0F); else refuse(FIRE);
        return added;
    }

    private void inWorld(ServerPlayer who, ItemStack stack) {
        int had = stack.getCount();
        useInWorld(who, stack, kiln.getBlockPos(), kiln.getBlockState().getValue(FurnaceCoreBlock.FACING));
        if (stack.getCount() == had && stack.is(LifeModule.SALT.get()) && !who.hasInfiniteMaterials()) refuse(SCALE); // not hot enough yet for the salt to go off
    }

    private void light(ServerPlayer who, ItemStack torch) {
        if (kiln.isLit() || !FirewoodStackBlock.isTorch(torch)) return;
        inWorld(who, torch);
        if (!kiln.isLit()) refuse(FIRE);
    }

    private void pump(ServerPlayer who) {
        BlockPos at = Bellows.against(who.serverLevel(), kiln.getBlockPos());
        if (at != null && who.serverLevel().mayInteract(who, at) && CrucibleMenu.pressable(who.serverLevel().getBlockState(at))) {
            Bellows.stroke(who.serverLevel(), at, who, MechanicalPower.BELLOWS_HAND_EXHAUSTION);
        }
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || FurnaceBlockEntity.fuelOf(stack) != null || LimePieces.RULES.stone(stack) || KilnRecipes.accepts(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        if (!mayWork(who)) return 0;
        if (FirewoodStackBlock.isTorch(stack)) {
            light(who, stack);
            return 0;
        }
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(stack);
        if (LimePieces.RULES.takes(stack)) {
            int laid = lay(stack, false);
            if (laid > 0) return laid;
        }
        if (fuel != null) return stoke(fuel, stack, Math.max(1, missing(fuel)));
        if (!kiln.accepts(stack) || stack.is(LifeModule.SALT.get())) return 0;
        int moved = kiln.insert(stack);
        if (moved > 0) sound(SoundEvents.ITEM_PICKUP, 0.4F, 0.8F);
        return moved;
    }

    /** 试算说还缺几份。料柱里有石头就按料柱算。 */
    private int missing(FurnaceFuel fuel) {
        LimeState now = LimeState.of(kiln, player);
        if (now.column().stones() > 0) return fuel.wood() ? 1 : now.column(trial == null ? trial = LimePieces.trial() : trial).missing();
        return now.shelf(firing == null ? firing = new WareFiring<>(KilnWares.RULES) : firing, fuel).missing();
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        kiln.getLevel().playSound(null, kiln.getBlockPos(), sound, SoundSource.BLOCKS, volume, pitch);
    }

    /** 灰攒到几份才掏得出一份，界面里要说。 */
    public static int woodPerAsh() {
        return LimeRules.FIREWOOD_PER_ASH;
    }
}
