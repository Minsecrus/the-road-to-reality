package com.trtr.block.entity;

import com.trtr.TRTRItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** 坩埚炉边摆着的三只陶范（docs/056 第三步）：玩家放下的那一只，连同它的耐久；浇进去的铸件凝住以后留在范里等人取。 */
public final class CastingDies {
    public static final int COUNT = 3;
    /**
     * 铸件凝住要的秒数。Chvorinov 定则 t = C·(V/A)²：铜倒进常温的陶范，C = (π/4)·(ρL/ΔT)²/(kρc)，
     * 铜 ρL ≈ 8000 kg/m³ × 205 kJ/kg、ΔT ≈ 1060 K，陶 kρc ≈ 0.9 × 1800 × 1000，约合每平方厘米 2 分钟。
     * 工具头、剑条厚 7 毫米上下，V/A 约 0.35 cm，得 15 秒。
     */
    public static final int SETTING_SECONDS = 15;

    /** 一处放范的位置。范用到最后一次就碎在浇铸那一下，铸件还留在原地，所以形状单独记着。 */
    public static final class Die {
        private ItemStack mold = ItemStack.EMPTY;
        private ItemStack casting = ItemStack.EMPTY;
        private TRTRItems.CastShape shape;
        private int setting;

        public ItemStack mold() {
            return mold;
        }

        public ItemStack casting() {
            return casting;
        }

        /** 放着的范的形状；范碎了就是铸件的形状，都没有返回 null。 */
        public TRTRItems.CastShape shape() {
            return mold.isEmpty() ? shape : TRTRItems.CastShape.ofMold(mold);
        }

        /** 还有几秒凝住。 */
        public int setting() {
            return setting;
        }
    }

    private final Die[] dies = {new Die(), new Die(), new Die()};

    public Die get(int index) {
        return dies[index];
    }

    /** 放上一只范，换下原来那只；范里还有铸件就不收，返回 null。 */
    public ItemStack place(int index, ItemStack mold) {
        Die die = dies[index];
        if (!die.casting.isEmpty() || !mold.isEmpty() && TRTRItems.CastShape.ofMold(mold) == null) return null;
        ItemStack before = die.mold;
        die.mold = mold;
        return before;
    }

    /** 金属液进了范。 */
    void fill(int index, ItemStack casting) {
        Die die = dies[index];
        die.shape = TRTRItems.CastShape.ofMold(die.mold);
        die.casting = casting;
        die.setting = SETTING_SECONDS;
    }

    /** 取走凝住的铸件；没凝住、没有都返回空。 */
    public ItemStack takeCasting(int index) {
        Die die = dies[index];
        if (die.setting > 0) return ItemStack.EMPTY;
        ItemStack casting = die.casting;
        die.casting = ItemStack.EMPTY;
        die.shape = null;
        return casting;
    }

    /** 又过了一秒。 */
    void cool() {
        for (Die die : dies) if (die.setting > 0) die.setting--;
    }

    /** 炉子没了：范和铸件都交出去。 */
    void empty(java.util.function.Consumer<ItemStack> out) {
        for (Die die : dies) {
            out.accept(die.mold);
            out.accept(die.casting);
            die.mold = die.casting = ItemStack.EMPTY;
            die.shape = null;
            die.setting = 0;
        }
    }

    ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Die die : dies) {
            CompoundTag tag = new CompoundTag();
            if (!die.mold.isEmpty()) tag.put("mold", die.mold.save(registries));
            if (!die.casting.isEmpty()) {
                tag.put("casting", die.casting.save(registries));
                if (die.shape != null) tag.putString("shape", die.shape.key());
                tag.putInt("setting", die.setting);
            }
            list.add(tag);
        }
        return list;
    }

    void load(ListTag list, HolderLookup.Provider registries) {
        for (int i = 0; i < COUNT; i++) {
            Die die = dies[i];
            CompoundTag tag = i < list.size() ? list.getCompound(i) : new CompoundTag();
            die.mold = tag.contains("mold", Tag.TAG_COMPOUND) ? ItemStack.parseOptional(registries, tag.getCompound("mold")) : ItemStack.EMPTY;
            die.casting = tag.contains("casting", Tag.TAG_COMPOUND) ? ItemStack.parseOptional(registries, tag.getCompound("casting")) : ItemStack.EMPTY;
            die.setting = die.casting.isEmpty() ? 0 : tag.getInt("setting");
            die.shape = null;
            for (TRTRItems.CastShape shape : TRTRItems.CastShape.values()) if (shape.key().equals(tag.getString("shape"))) die.shape = shape;
        }
    }
}
