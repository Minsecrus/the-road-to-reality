package com.trtr.scene;

import com.trtr.TRTRMenus;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.crafting.KilnRecipes;
import com.trtr.furnacegear.DamperBlock;
import com.trtr.process.FurnaceFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 陶窑界面的服务端一半。部件 0～3 是窑位，其余见常量。手法：
 * <ul>
 * <li>窑位：拿着坯料左键尽量多放、右键放一件；空手左键整格取下、右键取一件，Shift 把烧成的全取下。
 * <li>火膛：燃料左键尽量多添、右键添一份，Shift 点物品格正好补上试算说缺的几份；拿着火把，或者空手而身上带着火把，左键就是点火。
 * 没点着的时候空手右键拿回一份。
 * <li>灰堆掏灰，烧坏的碎陶连着一起掏；风门拖到哪档，改的就是世界里关得最小的那一扇。
 * </ul>
 * 通红的砖第一下只记下来，界面露出裂纹；再点同一格才硬掏。
 */
public final class KilnMenu extends SceneMenu {
    public static final int FIRE = KilnBlockEntity.SLOTS, ASH = FIRE + 1, VENT = FIRE + 2, CHIMNEY = FIRE + 3, SCALE = FIRE + 4;

    private static final int GLANCE_TICKS = 5;

    private final KilnBlockEntity kiln;
    private int armed = -1, shards = -1;
    private KilnState seen = KilnState.COLD;
    private CompoundTag written;
    private double ambient = Double.NaN;
    private int sinceWritten;

    /** 客户端：窑在哪里由服务端管，这里只有发过来的状态。 */
    public KilnMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public KilnMenu(int id, Inventory inventory, KilnBlockEntity kiln) {
        super(TRTRMenus.KILN.get(), id, inventory);
        this.kiln = kiln;
    }

    public static MenuProvider of(KilnBlockEntity kiln) {
        return new SimpleMenuProvider((id, inventory, who) -> new KilnMenu(id, inventory, kiln), Component.translatable("block.trtr.kiln"));
    }

    // ---- 状态

    /** 自己动了手马上写一份；窑一秒才走一步，平时隔几刻看一眼就够。 */
    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = kiln().write(player.registryAccess());
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = KilnState.read(state(), player.registryAccess());
    }

    /** 客户端是最近收到的那一份，服务端是此刻。 */
    public KilnState kiln() {
        if (kiln == null) return seen;
        double now = kiln.ambientK();
        if (!(Math.abs(now - ambient) < 0.5)) ambient = now; // the passing day is not worth a packet every time
        return KilnState.of(kiln, player, ambient, armed, shards >= 0 ? shards : kiln.sherdSlot());
    }

    @Override
    public boolean stillValid(Player who) {
        return kiln == null || !kiln.isRemoved() && kiln.getLevel() == who.level() && who.canInteractWithBlock(kiln.getBlockPos(), 4);
    }

    /** 站得够近，也准动这一块地方。看着不算动手。 */
    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, kiln.getBlockPos());
    }

    // ---- 动作

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        int before = armed;
        armed = shards = -1;
        written = null;
        if (!mayWork(who)) return;
        boolean one = act.button() == 1;
        ItemStack held = getCarried();
        if (act.part() >= 0 && act.part() < KilnBlockEntity.SLOTS) {
            int slot = act.part();
            if (!held.isEmpty()) {
                if (kiln.insert(slot, held, one ? 1 : held.getCount()) > 0) sound(SoundEvents.ITEM_PICKUP, 0.4F, 0.8F);
            } else if (act.shift() && kiln.finished(kiln.getItem(slot)) && !kiln.cracksIfTaken(slot)) {
                takeFinished(who);
            } else if (kiln.cracksIfTaken(slot) && before != slot) {
                armed = slot;
            } else if (!kiln.getItem(slot).isEmpty()) {
                take(who, slot, one ? 1 : kiln.getItem(slot).getCount());
            } else {
                sweep(who);
            }
        } else if (act.part() == FIRE) {
            FurnaceFuel fuel = SmallFurnaceBlockEntity.smallFuelOf(held);
            if (fuel != null) stoke(fuel, held, one ? 1 : held.getCount());
            else if (held.isEmpty() && one) give(who, kiln.takeFuel());
            else light(who, held.isEmpty() ? find(FirewoodStackBlock::isTorch) : held);
        } else if (act.part() == ASH) {
            sweep(who);
            ItemStack ash = kiln.takeAsh();
            if (!ash.isEmpty()) {
                give(who, ash);
                sound(SoundEvents.ITEM_PICKUP, 0.4F, 1.0F);
            }
        } else if (act.part() == VENT) {
            BlockPos plate = kiln.narrowestDamper();
            if (plate != null && who.level().mayInteract(who, plate)) DamperBlock.set(who.level(), plate, act.arg());
        }
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || SmallFurnaceBlockEntity.smallFuelOf(stack) != null || KilnRecipes.accepts(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        armed = shards = -1;
        written = null;
        if (!mayWork(who)) return 0;
        if (FirewoodStackBlock.isTorch(stack)) return light(who, stack) ? 1 : 0;
        FurnaceFuel fuel = SmallFurnaceBlockEntity.smallFuelOf(stack);
        if (fuel != null) return kiln.fuelCount() >= SmallFurnaceBlockEntity.FUEL_CAPACITY ? 0 : stoke(fuel, stack, Math.max(1, kiln.trial(fuel).plan().missing()));
        int moved = KilnRecipes.accepts(stack) ? kiln.insert(stack) : 0;
        if (moved > 0) sound(SoundEvents.ITEM_PICKUP, 0.4F, 0.8F);
        return moved;
    }

    /** 掏出烧坏的碎陶。 */
    private void sweep(ServerPlayer who) {
        int lost = kiln.takeSherds();
        if (lost == 0) return;
        give(who, com.trtr.handwork.Sherds.pottery(lost));
        sound(SoundEvents.ITEM_PICKUP, 0.4F, 0.8F);
    }

    private void take(ServerPlayer who, int slot, int count) {
        int asked = Math.min(count, kiln.getItem(slot).getCount());
        KilnBlock.Pulled taken = KilnBlock.pull(kiln, slot, asked);
        if (taken.cracked() > 0) shards = slot;
        give(who, taken.whole());
        give(who, taken.sherds());
    }

    /** 烧成的全取下来；通红的砖留着，要掏得一格一格来。 */
    private void takeFinished(ServerPlayer who) {
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack present = kiln.getItem(slot);
            if (!present.isEmpty() && kiln.finished(present) && !kiln.cracksIfTaken(slot)) take(who, slot, present.getCount());
        }
    }

    /** 添燃料，从 stack 里扣，返回添了几份。 */
    private int stoke(FurnaceFuel fuel, ItemStack stack, int wanted) {
        int added = 0;
        while (added < wanted && !stack.isEmpty() && kiln.addFuel(fuel)) {
            stack.shrink(1);
            added++;
        }
        if (added > 0) sound(SoundEvents.WOOD_PLACE, 0.6F, 1.0F);
        return added;
    }

    /** 点火就是拿火把对着窑右键，照世界里那一套办。 */
    private boolean light(ServerPlayer who, ItemStack torch) {
        if (!FirewoodStackBlock.isTorch(torch) || kiln.isLit() || kiln.fuelCount() == 0 && kiln.furnace().burning() == null) return false;
        useInWorld(who, torch, kiln.getBlockPos(), kiln.getBlockState().getValue(KilnBlock.FACING));
        return kiln.isLit();
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        kiln.getLevel().playSound(null, kiln.getBlockPos(), sound, SoundSource.BLOCKS, volume, pitch);
    }
}
