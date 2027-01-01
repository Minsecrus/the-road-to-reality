package com.trtr.life;

import com.trtr.block.Looks;
import com.trtr.fluid.ItemPort;
import com.trtr.process.Freshness;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import com.trtr.process.SoilRules.Dose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 粪槽（docs/020 畜栏）：一头添料，一头起粪。附近的牲口从槽里吃，吃进去多少氮磷钾，就攒下多少粪，一点不多。
 * 没有料就没有粪。
 *
 * <p>只记上次算到什么时候、那会儿有多大的胃口（头数和个头）。隔多久算都按那时的胃口和槽里的料，
 * 所以临时赶一群牲口来领不到旧账，人走开了圈里照样吃、照样攒。
 */
public final class PenBlockEntity extends BlockEntity implements ItemPort.Device {
    /** 牲口吃的：谷物、干草、豆、块根、种子、秸秆。 */
    public static final TagKey<Item> FODDER = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trtr", "fodder"));
    public static final int SLOTS = 4;
    /** 槽里堆得下的粪：0.34 m³ 合三百多公斤。再多就漫到地上，雨一来进河。 */
    public static final int HOLDS = 64;

    private final NonNullList<ItemStack> fodder = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private Nutrients pool = Nutrients.NONE;
    /** 上次算到的时刻（一天里的时间，睡过去的也算）。 */
    private long settled = Long.MIN_VALUE;
    /** 那会儿圈里的牲口一天吃多少干料，kg。 */
    private double appetite;
    /** 已经吞下、还没到点的料（负）或者还欠着的（正），kg。 */
    private double hungry;

    public PenBlockEntity(BlockPos pos, BlockState state) {
        super(LifeModule.PEN.get(), pos, state);
    }

    public NonNullList<ItemStack> fodder() {
        return fodder;
    }

    public Nutrients pool() {
        return pool;
    }

    public boolean hasFodder() {
        return fodder.stream().anyMatch(stack -> !stack.isEmpty());
    }

    /** 剩下的料不够圈里的牲口吃一天。 */
    public boolean shortOfFodder() {
        double left = 0;
        for (ItemStack stack : fodder) if (!stack.isEmpty()) left += PlantFood.matter(stack).dryKg() * stack.getCount();
        return left < appetite;
    }

    /** 起得出几件粪。 */
    public int dung() {
        return PlantMatter.dungItems(pool);
    }

    private static double appetiteNow(ServerLevel level, BlockPos pos) {
        double sum = 0;
        for (Animal animal : level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(LifeBlocks.PenBlock.RANGE), Animal::isAlive)) {
            sum += PlantMatter.feedPerDay(animal.getBbWidth() * animal.getBbWidth() * animal.getBbHeight());
        }
        return sum;
    }

    /** 把上次以来的日子算上，再点一遍现在的牲口。 */
    public void settle() {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getDayTime();
        if (settled != Long.MIN_VALUE && now > settled) eat(server, (now - settled) / (double) Freshness.TICKS_PER_DAY * appetite);
        settled = now;
        appetite = appetiteNow(server, worldPosition);
        setChanged();
    }

    /** 吃掉 kg 公斤干料；槽空了，差的那些就是饿着，不记账。 */
    private void eat(ServerLevel server, double kg) {
        hungry += kg;
        for (int slot = 0; slot < SLOTS && hungry > 0; slot++) {
            ItemStack stack = fodder.get(slot);
            if (stack.isEmpty()) continue;
            double each = PlantFood.matter(stack).dryKg();
            int eaten = (int) Math.min(stack.getCount(), Math.ceil(hungry / each));
            pool = pool.plus(PlantFood.of(stack).times(eaten));
            hungry -= eaten * each;
            stack.shrink(eaten);
        }
        hungry = Math.min(0, hungry);
        double over = pool.n() - HOLDS * PlantMatter.DUNG_N;
        if (over > 0) {
            Nutrients spilt = pool.times(over / pool.n());
            pool = pool.minus(spilt);
            Soils.add(server, worldPosition.below(), new Dose(spilt, 0, 0));
        }
    }

    public static boolean isFodder(ItemStack stack) {
        return stack.is(FODDER) && PlantFood.matter(stack) != null;
    }

    /** 槽里添进这么多粪。 */
    void gather(Nutrients dung) {
        pool = pool.plus(dung);
        setChanged();
    }

    /** 添料，返回添不下的。 */
    public ItemStack feed(ItemStack stack, boolean simulate) {
        if (!isFodder(stack)) return stack;
        if (!simulate) settle();
        ItemStack rest = stack.copy();
        for (int slot = 0; slot < SLOTS && !rest.isEmpty(); slot++) {
            ItemStack here = fodder.get(slot);
            if (!here.isEmpty() && !ItemStack.isSameItemSameComponents(here, rest)) continue;
            int put = Math.min(rest.getCount(), rest.getMaxStackSize() - here.getCount());
            if (put <= 0) continue;
            if (!simulate) fodder.set(slot, rest.copyWithCount(here.getCount() + put));
            rest.shrink(put);
        }
        if (!simulate) setChanged();
        return rest;
    }

    /** 起粪，最多 max 件。 */
    public ItemStack muck(int max, boolean simulate) {
        int count = Math.min(Math.min(max, 64), dung());
        if (count <= 0) return ItemStack.EMPTY;
        Nutrients each = PlantMatter.dungEach(pool);
        if (!simulate) {
            pool = pool.minus(each.times(count)).positive();
            setChanged();
        }
        return PlantFood.dung(each, count);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        return feed(one, simulate).isEmpty();
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        return muck(max, simulate);
    }

    /** 测试：把上次结算的时刻往前拨。 */
    public void backdate(long ticks) {
        settled -= ticks;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.refresh(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fodder.clear();
        ContainerHelper.loadAllItems(tag, fodder, registries);
        pool = new Nutrients(tag.getDouble("n"), tag.getDouble("p"), tag.getDouble("k"));
        settled = tag.contains("settled") ? tag.getLong("settled") : Long.MIN_VALUE;
        appetite = tag.getDouble("appetite");
        hungry = tag.getDouble("hungry");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, fodder, registries);
        tag.putDouble("n", pool.n());
        tag.putDouble("p", pool.p());
        tag.putDouble("k", pool.k());
        if (settled != Long.MIN_VALUE) tag.putLong("settled", settled);
        tag.putDouble("appetite", appetite);
        tag.putDouble("hungry", hungry);
    }
}
