package com.trtr.forge;

import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.process.ForgeHeat;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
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
 * 不鼓风是锻造温度，不紧不慢地鼓风是焊合温度，风箱连着压是猛吹，烧得坏铁：都由风量算出来，没有单独的档。
 */
public class ForgeHearthBlockEntity extends SmallFurnaceBlockEntity {
    public static final int SLOTS = 3;

    private final NonNullList<ItemStack> pieces = NonNullList.withSize(SLOTS, ItemStack.EMPTY);

    public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeModule.FORGE_HEARTH_ENTITY.get(), pos, state);
    }

    public int blastSeconds() {
        return furnace.blastSeconds();
    }

    /** 是否在猛吹：攒着的风比不紧不慢一下一下压的多出一截。 */
    public boolean blowingHard() {
        return furnace.blastMol() > 1.3 * FurnaceModel.STROKE_MOL;
    }

    @Override
    public FurnaceParams params() {
        return FurnaceParams.forgeHearth();
    }

    @Override
    protected void process() {
        long now = gameTime();
        double ambient = ambientK();
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack piece = pieces.get(slot);
            if (piece.isEmpty()) continue;
            double before = piece.has(ForgeComponents.TEMPERATURE.get()) ? Workpieces.temperature(piece, now - ForgeHeat.STEP_TICKS) : ambient;
            ItemStack heated = Workpieces.heatStep(piece, temperature(), now, ambient);
            pieces.set(slot, heated);
            // 工件吃进去的热是火里的热。
            furnace.draw(com.trtr.component.HeatLoad.of(heated).heatCapacity() * (Workpieces.temperature(heated, now) - before), ambient);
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
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pieces.clear();
        ContainerHelper.loadAllItems(tag, pieces, registries);
    }
}
