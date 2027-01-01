package com.trtr.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KilnWares;
import com.trtr.furnacegear.DamperBlock;
import com.trtr.knowledge.Descriptor;
import com.trtr.process.Describing;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.KilnTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 陶窑此刻的样子：界面画它，试算从它往下推。服务端从方块实体取，写成标签发给看着的人，客户端再读出来。
 *
 * @param fire    炉膛
 * @param ash     攒下的灰，按份算，可以是小数
 * @param damper  风门在哪一档，{@link KilnScene#NO_DAMPER} 是没装
 * @param load    四格，空格是 {@link ItemStack#EMPTY}
 * @param armed   点过一下、再点就硬掏的那一格，没有是 −1。每个人各记各的
 * @param shards  刚才硬掏裂了砖的那一格，没有是 −1
 * @param lowK    手边的仪器读出的窑温，没有仪器是 0；火色卡只给得出一段，highK 是上头
 */
public record KilnState(KilnTrial.Fire fire, double ash, int chimney, double air, int damper, List<ItemStack> load, int[] soaked,
        int armed, int shards, int lowK, int highK) {
    public static final KilnState COLD = new KilnState(new KilnTrial.Fire(Heat.AMBIENT_K, Map.of(), null, 0, 0, false), 0, 0, 1,
            KilnScene.NO_DAMPER, List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), new int[KilnBlockEntity.SLOTS], -1, -1, 0, 0);

    public static KilnState of(KilnBlockEntity kiln, Player viewer, int armed, int shards) {
        List<ItemStack> load = new ArrayList<>();
        int[] soaked = new int[KilnBlockEntity.SLOTS];
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            load.add(kiln.getItem(slot).copy());
            soaked[slot] = kiln.soaked(slot);
        }
        BlockPos plate = kiln.narrowestDamper();
        Describing.FireReading reading = Describing.fire(kiln.temperature(), Descriptor.instruments(viewer));
        boolean read = reading.kind() != Describing.FireKind.COLOUR;
        return new KilnState(KilnTrial.Fire.of(kiln.furnace()), kiln.furnace().litCount(FurnaceFuel.FIREWOOD) / (double) SmallFurnaceBlockEntity.FIREWOOD_PER_ASH,
                kiln.chimneyHeight(), kiln.air(), plate == null ? KilnScene.NO_DAMPER : kiln.getLevel().getBlockState(plate).getValue(DamperBlock.SETTING),
                load, soaked, armed, shards, read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    /** 和另一刻的样子没有差别：不用再发一遍。 */
    boolean same(KilnState other) {
        for (int slot = 0; slot < load.size(); slot++) if (!ItemStack.matches(load.get(slot), other.load.get(slot))) return false;
        return fire.equals(other.fire) && ash == other.ash && chimney == other.chimney && air == other.air && damper == other.damper
                && java.util.Arrays.equals(soaked, other.soaked) && armed == other.armed && shards == other.shards && lowK == other.lowK && highK == other.highK;
    }

    // ---- 标签

    public CompoundTag write(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("temperature", fire.temperatureK());
        CompoundTag bed = new CompoundTag();
        fire.bed().forEach((fuel, count) -> bed.putInt(fuel.id(), count));
        tag.put("bed", bed);
        if (fire.burning() != null) tag.putString("burning", fire.burning().id());
        tag.putInt("burn_left", fire.burnLeft());
        tag.putDouble("burn_share", fire.burnShare());
        tag.putBoolean("lit", fire.lit());
        tag.putDouble("ash", ash);
        tag.putInt("chimney", chimney);
        tag.putDouble("air", air);
        tag.putInt("damper", damper);
        ListTag items = new ListTag();
        for (ItemStack stack : load) items.add(stack.saveOptional(registries));
        tag.put("load", items);
        tag.putIntArray("soaked", soaked);
        tag.putInt("armed", armed);
        tag.putInt("shards", shards);
        tag.putInt("low", lowK);
        tag.putInt("high", highK);
        return tag;
    }

    public static KilnState read(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.isEmpty()) return COLD;
        Map<FurnaceFuel, Integer> bed = new LinkedHashMap<>();
        CompoundTag fuels = tag.getCompound("bed");
        for (String id : fuels.getAllKeys()) {
            FurnaceFuel fuel = FurnaceFuel.byId(id);
            if (fuel != null) bed.put(fuel, fuels.getInt(id));
        }
        List<ItemStack> load = new ArrayList<>();
        for (Tag item : tag.getList("load", Tag.TAG_COMPOUND)) load.add(ItemStack.parseOptional(registries, (CompoundTag) item));
        while (load.size() < KilnBlockEntity.SLOTS) load.add(ItemStack.EMPTY);
        int[] soaked = java.util.Arrays.copyOf(tag.getIntArray("soaked"), KilnBlockEntity.SLOTS);
        return new KilnState(new KilnTrial.Fire(tag.getDouble("temperature"), bed, tag.contains("burning") ? FurnaceFuel.byId(tag.getString("burning")) : null,
                tag.getInt("burn_left"), tag.getDouble("burn_share"), tag.getBoolean("lit")), tag.getDouble("ash"), tag.getInt("chimney"), tag.getDouble("air"),
                tag.getInt("damper"), load, soaked, tag.getInt("armed"), tag.getInt("shards"), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 试算

    /** 没有指明时按哪种燃料算：火膛里最旺的那种，什么都没有就是木柴。 */
    public FurnaceFuel fuel() {
        return fire.bed().keySet().stream().max(Comparator.comparingDouble(FurnaceFuel::flameK))
                .orElse(fire.burning() != null ? fire.burning() : FurnaceFuel.FIREWOOD);
    }

    /** 照现在这样烧下去会怎样。fuel 是缺燃料时补哪种，moreChimney 是假设再砌几节烟囱。 */
    public KilnTrial.Plan plan(KilnTrial<ItemStack> trial, FurnaceFuel fuel, int moreChimney) {
        List<ItemStack> wares = new ArrayList<>();
        for (ItemStack stack : load) wares.add(stack.isEmpty() ? null : stack);
        return trial.plan(fire, new KilnTrial.Kiln(params(chimney + moreChimney, air), params(Heat.MAX_CHIMNEY, DamperBlock.air(KilnScene.WIDE_OPEN)),
                FurnaceFuel.CHARCOAL), wares, soaked, fuel);
    }

    public static KilnTrial<ItemStack> trial() {
        return new KilnTrial<>(KilnWares.RULES, KilnBlockEntity.FINE_CLAY_SHOCK_K);
    }

    /** 和 {@code FurnaceBlockEntity.stepSecond} 用的是同一份参数。 */
    private static FurnaceParams params(int chimney, double air) {
        return FurnaceParams.potteryKiln(Math.min(chimney, Heat.MAX_CHIMNEY)).toBuilder().damper(air).build();
    }

    /** 窑里有砖，或者有会烧成砖的：只有它怕热着掏。 */
    public boolean bricks() {
        for (ItemStack stack : load) {
            ItemStack fired = stack.isEmpty() ? null : KilnRecipes.result(stack, KilnTrial.HOTTEST_K);
            if (stack.is(Items.BRICK) || fired != null && fired.is(Items.BRICK)) return true;
        }
        return false;
    }

    /** 这一格热着掏会裂。 */
    public boolean cracks(int slot) {
        return fire.temperatureK() > KilnBlockEntity.FINE_CLAY_SHOCK_K && load.get(slot).is(Items.BRICK);
    }
}
