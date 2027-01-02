package com.trtr.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.component.FurnaceNbt;
import com.trtr.crafting.KilnWares;
import com.trtr.furnacegear.DamperBlock;
import com.trtr.process.Describing;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.WareFiring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 陶窑此刻的样子：界面画它，试算从它往下推。服务端从方块实体取，写成标签发给看着的人，客户端再读出来。
 * 窑口里的坯另有一份发给所有人（{@link KilnBlockEntity#shown()}），那份只为画在世界里，没有件数、保温进度和炉膛。
 *
 * @param furnace 炉膛，抄出来的一份，不要改它
 * @param ambient 窑周围的气温，K
 * @param bare    窑壁散的热还剩几成：贴着保温砖的那几面几乎不散
 * @param damper  风门在哪一档，{@link KilnScene#NO_DAMPER} 是没装
 * @param load    四格，空格是 {@link ItemStack#EMPTY}
 * @param armed   点过一下、再点就硬掏的那一格，没有是 −1。每个人各记各的
 * @param shards  刚才硬掏裂了砖的那一格，没有是 −1
 * @param lowK    手边的仪器读出的窑温，没有仪器是 0；火色卡只给得出一段，highK 是上头
 */
public record KilnState(FurnaceModel furnace, double ambient, int chimney, double air, double bare, int damper, List<ItemStack> load, double[] soaked, int armed, int shards, int lowK, int highK) {
    public static final KilnState COLD = new KilnState(new FurnaceModel(), Heat.AMBIENT_K, 0, 1, 1, KilnScene.NO_DAMPER,
            List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), new double[KilnBlockEntity.SLOTS], -1, -1, 0, 0);

    public static KilnState of(KilnBlockEntity kiln, Player viewer, double ambient, int armed, int shards) {
        FurnaceParams here = kiln.stepParams();
        List<ItemStack> load = new ArrayList<>();
        double[] soaked = new double[KilnBlockEntity.SLOTS];
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            load.add(kiln.getItem(slot).copy());
            soaked[slot] = kiln.soaked(slot);
        }
        BlockPos plate = kiln.narrowestDamper();
        Describing.FireReading reading = com.trtr.knowledge.Senses.fire(viewer, kiln.temperature());
        boolean read = reading.kind() != Describing.FireKind.COLOUR;
        return new KilnState(kiln.furnace().copy(), ambient, here.stackCells(), here.damper(), here.lossWattsPerK() / kiln.params().lossWattsPerK(),
                plate == null ? KilnScene.NO_DAMPER : kiln.getLevel().getBlockState(plate).getValue(DamperBlock.SETTING),
                load, soaked, armed, shards, read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    // ---- 标签

    public CompoundTag write(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("furnace", FurnaceNbt.write(furnace));
        tag.putDouble("ambient", ambient);
        tag.putInt("chimney", chimney);
        tag.putDouble("air", air);
        tag.putDouble("bare", bare);
        tag.putInt("damper", damper);
        ListTag items = new ListTag();
        for (ItemStack stack : load) items.add(stack.saveOptional(registries));
        tag.put("load", items);
        tag.putIntArray("soaked", WareFiring.milliseconds(soaked));
        tag.putInt("armed", armed);
        tag.putInt("shards", shards);
        tag.putInt("low", lowK);
        tag.putInt("high", highK);
        return tag;
    }

    public static KilnState read(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.isEmpty()) return COLD;
        FurnaceModel furnace = new FurnaceModel();
        FurnaceNbt.read(tag.getCompound("furnace"), furnace);
        List<ItemStack> load = new ArrayList<>();
        for (Tag item : tag.getList("load", Tag.TAG_COMPOUND)) load.add(ItemStack.parseOptional(registries, (CompoundTag) item));
        while (load.size() < KilnBlockEntity.SLOTS) load.add(ItemStack.EMPTY);
        double[] soaked = new double[KilnBlockEntity.SLOTS];
        WareFiring.recall(soaked, tag.getIntArray("soaked"), new int[0]);
        return new KilnState(furnace, tag.getDouble("ambient"), tag.getInt("chimney"), tag.getDouble("air"), tag.getDouble("bare"), tag.getInt("damper"), load,
                soaked, tag.getInt("armed"), tag.getInt("shards"), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 读出来的

    public double kelvin() {
        return furnace.temperature();
    }

    /** 攒下的灰，按份算，可以是小数。 */
    public double ash() {
        return SmallFurnaceBlockEntity.woodLit(furnace) / (double) SmallFurnaceBlockEntity.FIREWOOD_PER_ASH;
    }

    /** 有东西可烧：点得着，或者正烧着。 */
    public boolean fuelled() {
        return furnace.burning() != null || furnace.fuelCount() > 0;
    }

    /** 没有指明时按哪种燃料算：火膛里最旺的那种，什么都没有就是木柴。 */
    public FurnaceFuel fuel() {
        return furnace.fuelBed().keySet().stream().max(Comparator.comparingDouble(FurnaceFuel::flameK))
                .orElse(furnace.burning() != null ? furnace.burning() : FurnaceFuel.FIREWOOD);
    }

    /** 照现在这样烧下去会怎样。fuel 是缺燃料时补哪种，moreChimney 是假设再砌几节烟囱。 */
    public KilnBlockEntity.Trial trial(WareFiring<ItemStack> firing, FurnaceFuel fuel, int moreChimney) {
        FurnaceParams kiln = FurnaceParams.potteryKiln(chimney + moreChimney), params = kiln.toBuilder().ambient(ambient).damper(air).loss(kiln.lossWattsPerK() * bare).build();
        return KilnBlockEntity.trial(firing, furnace, params, load, soaked, fuel);
    }

    /** 这一格热着掏会裂。 */
    public boolean cracks(int slot) {
        return furnace.temperature(KilnBlockEntity.tierOf(slot)) > KilnWares.RULES.shockK(load.get(slot));
    }
}
