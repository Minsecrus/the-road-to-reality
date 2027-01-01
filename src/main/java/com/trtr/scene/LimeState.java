package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.trtr.block.Bellows;
import com.trtr.component.FurnaceNbt;
import com.trtr.crafting.KilnWares;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimePieces;
import com.trtr.process.Describing;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.FurnaceTrial;
import com.trtr.process.LimeRules;
import com.trtr.process.LimeShaft;
import com.trtr.process.LimeTrial;
import com.trtr.process.WareFiring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 砌筑的竖窑此刻的样子：界面画它，试算从它往下推。服务端从方块实体取，写成标签发给看着的人，客户端再读出来。
 *
 * @param furnace  窑膛，抄出来的一份，不要改它
 * @param params   这一秒用的参数，料柱盖着窑口的那一份没算进去
 * @param capacity 料柱码得下几件；0 是封着顶，没有窑口
 * @param shelf    架子的每一格，空格是 {@link ItemStack#EMPTY}；soaked 是每格保温了几秒
 * @param drawn    落到窑底的石灰
 * @param bellows  贴着窑膛的风箱在哪里
 * @param lowK     手边的仪器读出的窑温，没有仪器是 0
 */
public record LimeState(FurnaceModel furnace, FurnaceParams params, int capacity, List<ItemStack> shelf, double[] soaked, LimeShaft<ItemStack> column, List<ItemStack> drawn, int ash,
        Optional<BlockPos> bellows, int lowK, int highK) {
    public static final LimeState NONE = new LimeState(new FurnaceModel(), FurnaceParams.builder().build(), 0, List.of(), new double[0], new LimeShaft<>(LimePieces.RULES), List.of(), 0,
            Optional.empty(), 0, 0);

    public static LimeState of(KilnHearthBlockEntity kiln, Player viewer) {
        List<ItemStack> shelf = new ArrayList<>();
        double[] soaked = new double[kiln.slots()];
        for (int slot = 0; slot < soaked.length; slot++) {
            shelf.add(kiln.wareAt(slot).copy());
            soaked[slot] = kiln.soaked(slot);
        }
        Describing.FireReading reading = com.trtr.knowledge.Senses.fire(viewer, kiln.temperature());
        boolean read = reading.kind() != Describing.FireKind.COLOUR;
        return new LimeState(kiln.furnace().copy(), kiln.openParams(), kiln.hasMouth() ? kiln.columnCapacity() : 0, shelf, soaked, kiln.columnCopy(),
                kiln.drawn().stream().map(ItemStack::copy).toList(), kiln.ash(), Optional.ofNullable(Bellows.against(kiln.getLevel(), kiln.getBlockPos())),
                read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    // ---- 标签

    public CompoundTag write(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("furnace", FurnaceNbt.write(furnace));
        tag.put("params", FurnaceNbt.write(params));
        tag.putInt("capacity", capacity);
        tag.put("shelf", list(shelf, registries));
        tag.putIntArray("soaked", WareFiring.milliseconds(soaked));
        // A column is long and made of three or four kinds of thing: each kind once, and which of them lies where.
        List<ItemStack> kinds = new ArrayList<>();
        int[] which = new int[column.size()];
        for (int i = 0; i < which.length; i++) {
            ItemStack piece = column.pieces().get(i);
            while (which[i] < kinds.size() && !ItemStack.matches(kinds.get(which[i]), piece)) which[i]++;
            if (which[i] == kinds.size()) kinds.add(piece);
        }
        tag.put("kinds", list(kinds, registries));
        tag.putIntArray("column", which);
        tag.putIntArray("column_soaked", column.soakMs());
        tag.put("drawn", list(drawn, registries));
        tag.putInt("ash", ash);
        bellows.ifPresent(at -> tag.putLong("bellows", at.asLong()));
        tag.putInt("low", lowK);
        tag.putInt("high", highK);
        return tag;
    }

    private static ListTag list(List<ItemStack> stacks, HolderLookup.Provider registries) {
        ListTag out = new ListTag();
        for (ItemStack stack : stacks) out.add(stack.saveOptional(registries));
        return out;
    }

    private static List<ItemStack> stacks(CompoundTag tag, String key, HolderLookup.Provider registries) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag each : tag.getList(key, Tag.TAG_COMPOUND)) out.add(ItemStack.parseOptional(registries, (CompoundTag) each));
        return out;
    }

    public static LimeState read(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.isEmpty()) return NONE;
        FurnaceModel furnace = new FurnaceModel();
        FurnaceNbt.read(tag.getCompound("furnace"), furnace);
        List<ItemStack> shelf = stacks(tag, "shelf", registries), kinds = stacks(tag, "kinds", registries), pieces = new ArrayList<>();
        double[] soaked = new double[shelf.size()];
        WareFiring.recall(soaked, tag.getIntArray("soaked"), new int[0]);
        for (int which : tag.getIntArray("column")) pieces.add(kinds.get(which));
        LimeShaft<ItemStack> column = new LimeShaft<>(LimePieces.RULES);
        column.restore(pieces, tag.getIntArray("column_soaked"));
        return new LimeState(furnace, FurnaceNbt.params(tag.getCompound("params")).build(), tag.getInt("capacity"), shelf, soaked, column, stacks(tag, "drawn", registries), tag.getInt("ash"),
                tag.contains("bellows") ? Optional.of(BlockPos.of(tag.getLong("bellows"))) : Optional.empty(), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 读出来的

    public double kelvin() {
        return furnace.temperature();
    }

    public int tiers() {
        return params.tiers();
    }

    /** 窑膛各层的温度；刚砌好还没走过一秒的窑也照层数给。 */
    public double[] tierK() {
        double[] out = new double[tiers()];
        for (int tier = 0; tier < out.length; tier++) out[tier] = furnace.temperature(tier);
        return out;
    }

    public boolean fuelled() {
        return furnace.burning() != null || furnace.fuelCount() > 0 || column.pieces().stream().anyMatch(piece -> LimePieces.RULES.fuel(piece) != null);
    }

    /** 窑正热着：再往顶上添，石头接着就烧。 */
    public boolean going() {
        return furnace.isLit() && kelvin() >= LimeTrial.CALCINES_K - 1;
    }

    /** 这一份料还能往料柱上码几件。石头不占烧它的炭要占的位置；炭配够了就不再要。和窑口上架着的漏斗同一个规矩。 */
    public static int wanted(LimeShaft<ItemStack> column, int capacity, int hearthFuel, ItemStack stack) {
        int room = capacity - column.size(), stones = column.stones();
        if (room <= 0 || !LimePieces.RULES.takes(stack)) return 0;
        int most = LimePieces.RULES.stone(stack) ? Math.max(1, capacity / (1 + LimeRules.CHARCOAL_PER_STONE)) - stones
                : Math.max(1, stones * LimeRules.CHARCOAL_PER_STONE) - (column.size() - stones + hearthFuel);
        return Math.clamp(most, 0, Math.min(room, stack.getCount()));
    }

    public int wanted(ItemStack stack) {
        return wanted(column, capacity, furnace.fuelCount(), stack);
    }

    // ---- 试算

    private com.trtr.chem.Mixture[] loads() {
        com.trtr.chem.Mixture[] out = new com.trtr.chem.Mixture[tiers()];
        for (int tier = 0; tier < out.length; tier++) {
            List<ItemStack> here = new ArrayList<>();
            for (int slot = 0; slot < shelf.size(); slot++) if (KilnHearthBlockEntity.tierOf(slot, shelf.size(), out.length) == tier) here.add(shelf.get(slot));
            out[tier] = com.trtr.component.HeatLoad.of(here);
        }
        return out;
    }

    /** 料柱照现在这样烧下去会怎样。 */
    public LimeTrial.Plan column(LimeTrial<ItemStack> trial) {
        return trial.plan(furnace, column, capacity, params, loads());
    }

    /** 架子上的照现在这样烧下去会怎样；fuel 是缺燃料时补哪种。 */
    public FurnaceTrial.Plan shelf(WareFiring<ItemStack> firing, FurnaceFuel fuel) {
        FurnaceParams here = LimeShaft.covered(params, column.size(), capacity);
        FurnaceModel now = furnace.copy();
        now.divide(here);
        com.trtr.chem.Mixture[] loads = loads();
        for (int tier = 0; tier < now.tiers(); tier++) now.setWare(tier, loads[tier].plusAll(column.load(tier, now.tiers())), here.ambientK());
        List<ItemStack> wares = shelf.stream().map(stack -> stack.isEmpty() ? null : stack).toList();
        return FurnaceTrial.plan(now, FurnaceTrial.Setup.of(here), firing.load(wares, soaked, slot -> KilnHearthBlockEntity.tierOf(slot, shelf.size(), now.tiers()), here), fuel, null, null);
    }

    public double baked(int slot) {
        ItemStack stack = shelf.get(slot);
        return stack.isEmpty() ? 0 : Math.min(1, soaked[slot] / KilnWares.RULES.soakSeconds(stack));
    }

    /** 没有指明时按哪种燃料算：火膛里最旺的那种，什么都没有就是木炭。 */
    public FurnaceFuel fuel() {
        return furnace.fuelBed().keySet().stream().max(java.util.Comparator.comparingDouble(FurnaceFuel::flameK))
                .orElse(furnace.burning() != null ? furnace.burning() : FurnaceFuel.CHARCOAL);
    }
}
