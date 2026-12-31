package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.component.Compositions;
import com.trtr.process.PileRules;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 一格孔道里的燃料棒，先进的先出。燃耗记在这里，出堆时才写回物品。 */
public class FuelChannelBlockEntity extends BlockEntity {
    /** 堆里的一根。 */
    public static final class Slug {
        final ItemStack item;
        double burned;
        /** 罐没封严：热起来迟早要漏。 */
        final boolean leaky;
        boolean burst;

        private Slug(ItemStack item, double burned, boolean leaky, boolean burst) {
            this.item = item;
            this.burned = burned;
            this.leaky = leaky;
            this.burst = burst;
        }

        static Slug of(ItemStack stack, RandomSource random) {
            Fuel fuel = Fuel.of(stack);
            return new Slug(stack.copyWithCount(1), fuel.burned(), !fuel.inspected() && fuel.burned() <= 0 && random.nextDouble() < Fuel.LEAKY, fuel.burst());
        }

        public boolean metal() {
            return item.is(ReactorModule.METAL_SLUG.get());
        }

        /** 当它已经烧到头（测试用）。 */
        public void wearOut() {
            burned = PileRules.SLUG_LIFE;
        }

        public double poison() {
            return PileRules.fuelPoison(Compositions.of(item));
        }

        ItemStack stack(long now) {
            return burned <= 0 && !burst ? item : new Fuel(Fuel.of(item).inspected(), burned, now, burst).on(item.copy());
        }
    }

    private final Deque<Slug> slugs = new ArrayDeque<>();
    /** 控制台没了的时候，堆的状态寄存在这里。 */
    double[] core = new double[0];

    public FuelChannelBlockEntity(BlockPos pos, BlockState state) {
        super(ReactorModule.FUEL_CHANNEL_ENTITY.get(), pos, state);
    }

    public Collection<Slug> slugs() {
        return slugs;
    }

    /** 塞进一根；满了就把最老的顶出来，没顶出来返回 null。 */
    Slug take(Slug slug) {
        Slug out = slugs.size() >= PileRules.SLUGS_PER_CHANNEL ? slugs.pollFirst() : null;
        slugs.addLast(slug);
        setChanged();
        return out;
    }

    void spill() {
        if (level == null) return;
        for (Slug slug : slugs) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), slug.stack(level.getGameTime()));
        slugs.clear();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.refresh(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (Slug slug : slugs) {
            CompoundTag one = new CompoundTag();
            one.put("item", slug.item.save(registries));
            one.putDouble("burned", slug.burned);
            one.putBoolean("leaky", slug.leaky);
            one.putBoolean("burst", slug.burst);
            list.add(one);
        }
        tag.put("slugs", list);
        PileConsoleBlockEntity.write(tag, "core", core);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        slugs.clear();
        for (Tag each : tag.getList("slugs", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            ItemStack item = ItemStack.parseOptional(registries, one.getCompound("item"));
            if (!item.isEmpty()) slugs.addLast(new Slug(item, one.getDouble("burned"), one.getBoolean("leaky"), one.getBoolean("burst")));
        }
        core = PileConsoleBlockEntity.read(tag, "core");
    }
}
