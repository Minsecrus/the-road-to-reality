package com.trtr.forge;

import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.process.ForgeHeat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 锻炉（docs/013 锻打·设备）：烧木炭的浅炉膛，接受鼓风。炉里最多三件工件，每秒向火温升温。
 * 不鼓风 1300 K（锻造温度）；鼓风 1550 K（焊合温度）；风箱连压（相隔不到 2 秒）是猛吹，1750 K，烧得坏铁。
 */
public class ForgeHearthBlockEntity extends ThermalBlockEntity implements BlastTarget {
    public static final int SLOTS = 3;
    public static final int BLAST_PER_PUMP = 5;
    public static final int BLAST_LIMIT = 10;

    private final NonNullList<ItemStack> pieces = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private int blast;
    private int hardBlast;
    private int sincePump = Integer.MAX_VALUE / 2;

    public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeModule.FORGE_HEARTH_ENTITY.get(), pos, state);
    }

    @Override
    public boolean blast() {
        pump();
        return true;
    }

    /** 风箱压一次：5 秒鼓风，最多积累 10 秒。 */
    public void pump() {
        if (ForgeHeat.hardPump(sincePump)) {
            hardBlast = BLAST_PER_PUMP;
        }
        sincePump = 0;
        blast = Math.min(BLAST_LIMIT, blast + BLAST_PER_PUMP);
        setChanged();
    }

    public int blastSeconds() {
        return blast;
    }

    /** 是否在猛吹：两次压风箱相隔不到 2 秒，之后 5 秒内算猛吹。 */
    public boolean blowingHard() {
        return hardBlast > 0 && blast > 0;
    }

    @Override
    protected double targetTemperature(Heat.Fuel burning) {
        return ForgeHeat.hearthTarget(burning, blast > 0, blowingHard());
    }

    @Override
    protected void process() {
        if (blast > 0) {
            blast--;
        }
        if (hardBlast > 0) {
            hardBlast--;
        }
        if (sincePump < Integer.MAX_VALUE / 2) {
            sincePump++;
        }
        long now = gameTime();
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!pieces.get(slot).isEmpty()) {
                pieces.set(slot, Workpieces.heatStep(pieces.get(slot), temperature, now));
            }
        }
    }

    private long gameTime() {
        return level == null ? 0 : level.getGameTime();
    }

    /** 放进一件（整叠）；炉里满了返回 false。 */
    public boolean insert(ItemStack piece) {
        for (int slot = 0; slot < SLOTS; slot++) {
            if (pieces.get(slot).isEmpty()) {
                pieces.set(slot, piece);
                setChanged();
                return true;
            }
        }
        return false;
    }

    /** 炉里最热的一件所在的格；空炉返回 −1。 */
    public int hottestSlot() {
        int chosen = -1;
        double best = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (pieces.get(slot).isEmpty()) continue;
            double temperature = Workpieces.temperature(pieces.get(slot), gameTime());
            if (temperature > best) {
                best = temperature;
                chosen = slot;
            }
        }
        return chosen;
    }

    public ItemStack getPiece(int slot) {
        return pieces.get(slot);
    }

    public ItemStack take(int slot) {
        ItemStack taken = pieces.get(slot);
        pieces.set(slot, ItemStack.EMPTY);
        setChanged();
        return taken;
    }

    public boolean isEmpty() {
        return pieces.stream().allMatch(ItemStack::isEmpty);
    }

    /** 一件工件此刻的样子：烧红了报火色，淬过的报回火色，否则说还没红。 */
    public static Component glow(ItemStack piece, long gameTime) {
        double temperature = Workpieces.temperature(piece, gameTime);
        Heat.FireColor color = Heat.FireColor.of(temperature);
        Treatment treatment = Workpieces.treatment(piece);
        if (color == Heat.FireColor.NONE && treatment.hardened() && treatment.temper() != Temper.NONE) {
            return Component.translatable("temper.trtr." + treatment.temper().key());
        }
        return Component.translatable("fire.trtr." + color.key());
    }

    @Override
    public Component status() {
        MutableComponent list = Component.empty();
        boolean any = false;
        for (ItemStack piece : pieces) {
            if (piece.isEmpty()) continue;
            if (any) list.append(Component.literal("、"));
            list.append(Component.translatable("message.trtr.forge.piece_glow", piece.getHoverName(), glow(piece, gameTime())));
            any = true;
        }
        return Component.translatable("message.trtr.forge.hearth_status", fireColorText(), fuelCount(),
                any ? list : Component.translatable("message.trtr.forge.hearth_empty"));
    }

    public void dropContents() {
        pieces.forEach(this::drop);
        pieces.clear();
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, pieces, registries);
        tag.putInt("blast", blast);
        tag.putInt("hard_blast", hardBlast);
        tag.putInt("since_pump", sincePump);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pieces.clear();
        ContainerHelper.loadAllItems(tag, pieces, registries);
        blast = tag.getInt("blast");
        hardBlast = tag.getInt("hard_blast");
        sincePump = tag.contains("since_pump") ? tag.getInt("since_pump") : Integer.MAX_VALUE / 2;
    }
}
