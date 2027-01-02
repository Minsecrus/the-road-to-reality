package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.DryingRackBlock;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.LifeBlocks.TanningPitBlock;
import com.trtr.life.LifeModule;
import com.trtr.life.WaterVessels;
import com.trtr.process.TanningRules;
import com.trtr.process.TanningRules.Hide;
import com.trtr.process.TanningRules.Liquor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 皮匠（docs/021 职业表；docs/020 鞣制）：工位是一个晾架或一口鞣池。
 *
 * <ul>
 * <li>晾架：从仓库取生皮，刮净（和玩家一样一张一张刮，不要刀），挂上晾架，晾成皮革后取下交货。</li>
 * <li>鞣池：照鞣池自己的规矩走完整条链：刮净的皮进石灰水（水 + 一份石灰，3 日），浸灰皮进清水脱灰，
 * 脱灰皮进鞣液（4 份树皮，10 日）或明矾液（明矾配盐，1 日）。每一步都是工人的"手"去点鞣池，
 * 所以配比、容量、时间和玩家完全一样。池里没水时，旁边 {@value #WATER_RANGE} 格内有水就舀水，
 * 否则从仓库拿一件盛着水的容器。</li>
 * </ul>
 * "带徒弟"的凭据：主人背包里有过皮革（晾成的或鞣成的）。
 */
public final class TannerJob extends Profession {
    public static final int WATER_RANGE = 4;
    private static final Predicate<ItemStack> RAW = stack -> stack.is(TRTRItems.HIDE.get());
    private static final Predicate<ItemStack> SCRAPED = stack -> stack.is(TRTRItems.SCRAPED_HIDE.get());
    private static final Predicate<ItemStack> LIME = stack -> stack.is(LifeModule.AGRICULTURAL_LIME.get());
    private static final Predicate<ItemStack> BARK = stack -> stack.is(LifeModule.BARK.get());
    private static final Predicate<ItemStack> ALUM = stack -> stack.is(LifeModule.ALUM.get());
    private static final Predicate<ItemStack> SALT = stack -> stack.is(LifeModule.SALT.get());
    private static final Predicate<ItemStack> WATER = WaterVessels::holdsWater;
    /** 鞣池工序里留在身上不交仓库的东西。 */
    private static final Predicate<ItemStack> PIT_KEEP = RAW.or(SCRAPED).or(LIME).or(BARK).or(ALUM).or(SALT).or(WATER)
            .or(stack -> stack.is(LifeModule.LIMED_HIDE.get()) || stack.is(LifeModule.DELIMED_HIDE.get()));

    TannerJob() {
        super("tanner");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(TRTRBlocks.DRYING_RACK.get()) || state.is(LifeModule.TANNING_PIT.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(Items.LEATHER) || stack.is(LifeModule.TANNED_LEATHER.get()) || stack.is(LifeModule.TAWED_LEATHER.get());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return level.getBlockState(station).is(TRTRBlocks.DRYING_RACK.get()) ? rack(worker, level, station)
                : pit(worker, level, station);
    }

    private static Task scrape(SettlerEntity worker, BlockPos station) {
        return new Task(station, 10, () -> {
            if (!worker.takeCarried(RAW).isEmpty()) worker.carry(new ItemStack(TRTRItems.SCRAPED_HIDE.get()));
        });
    }

    @Nullable
    private Task rack(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (level.getBlockState(station).getValue(DryingRackBlock.WOOD)
                || level.getBlockState(station).getValue(DryingRackBlock.BRICKS) > 0) return null; // somebody's firewood or bricks are drying on it
        int stage = level.getBlockState(station).getValue(DryingRackBlock.STAGE);
        if (stage == 3) {
            return new Task(station, 10, () -> Hands.click(worker, level, station, null));
        }
        if (worker.carried(RAW.or(SCRAPED).negate()) > 0) {
            Task deposit = deposit(worker, level, RAW.or(SCRAPED));
            if (deposit != null) return deposit;
        }
        if (stage != 0) return null; // drying
        if (worker.carried(SCRAPED) > 0) {
            return new Task(station, 10, () -> Hands.click(worker, level, station, SCRAPED));
        }
        if (worker.carried(RAW) > 0) return scrape(worker, station);
        Task scraped = fetch(worker, level, SCRAPED, 1);
        return scraped != null ? scraped : fetch(worker, level, RAW, 1);
    }

    private static boolean available(SettlerEntity worker, ServerLevel level, Predicate<ItemStack> filter, int count) {
        return available(worker, level, new Need(filter, count));
    }

    /** 几步之内舀得到的清水；没有返回 null。 */
    @Nullable
    private static BlockPos waterNearby(ServerLevel level, BlockPos pit) {
        return Work.nearest(level, pit, WATER_RANGE, 2, pit, (pos, state) -> state.getFluidState().is(FluidTags.WATER)
                && com.trtr.water.Waters.has(level, pos) && com.trtr.water.Waters.fresh(level, pos));
    }

    @Nullable
    private Task pit(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof VatBlockEntity vat)) return null;
        Liquor liquor = TanningPitBlock.liquor(vat);
        ItemStack soaking = vat.items().get(0);
        if (!soaking.isEmpty()) {
            Hide hide = TanningPitBlock.hideOf(soaking);
            if (hide == null || TanningRules.result(liquor, hide, vat.elapsed()) == hide) return null; // soaking
            return new Task(station, 20, () -> Hands.click(worker, level, station, null));
        }
        if (worker.carried(PIT_KEEP.negate()) > 0) {
            Task deposit = deposit(worker, level, PIT_KEEP);
            if (deposit != null) return deposit;
        }
        if (worker.carried(RAW) > 0) return scrape(worker, station);
        // The furthest-along hides go first, so a batch moves through the whole chain before the next is started.
        Predicate<ItemStack> delimed = stack -> stack.is(LifeModule.DELIMED_HIDE.get());
        Predicate<ItemStack> limed = stack -> stack.is(LifeModule.LIMED_HIDE.get());
        if (available(worker, level, delimed, 1)) {
            if (liquor == Liquor.BARK || liquor == Liquor.ALUM || liquor == Liquor.CHROME) return soak(worker, level, station, delimed);
            Predicate<ItemStack> chrome = stack -> stack.is(com.trtr.chemworks.ChromeSalts.CHROME_SALT.get());
            if (available(worker, level, chrome, 1)) return bath(worker, level, station, vat, liquor, chrome, null, 1);
            if (available(worker, level, BARK, TanningPitBlock.BARK_PER_BATH)) {
                return bath(worker, level, station, vat, liquor, BARK, null, TanningPitBlock.BARK_PER_BATH);
            }
            if (available(worker, level, ALUM, 1) && available(worker, level, SALT, 1)) {
                return bath(worker, level, station, vat, liquor, ALUM, SALT, 1);
            }
        }
        if (available(worker, level, limed, 1)) {
            Task delime = liquor == Liquor.WATER ? soak(worker, level, station, limed)
                    : bath(worker, level, station, vat, liquor, null, null, 0);
            if (delime != null) return delime;
        }
        if (available(worker, level, SCRAPED, 1)) {
            if (liquor == Liquor.LIME) return soak(worker, level, station, SCRAPED);
            if (available(worker, level, LIME, 1)) return bath(worker, level, station, vat, liquor, LIME, null, 1);
        }
        return fetch(worker, level, RAW, TanningPitBlock.CAPACITY);
    }

    /** 把一种皮放进配好的池子：身上有就一张张放（最多一池），没有就去取。 */
    @Nullable
    private Task soak(SettlerEntity worker, ServerLevel level, BlockPos station, Predicate<ItemStack> hides) {
        if (worker.carried(hides) == 0) return fetch(worker, level, hides, TanningPitBlock.CAPACITY);
        return new Task(station, 20, () -> {
            for (int i = 0; i < TanningPitBlock.CAPACITY && worker.carried(hides) > 0; i++) {
                if (!Hands.click(worker, level, station, hides)) break;
            }
        });
    }

    /** 配池子：先有水，再加料（reagent 为 null 表示只要清水）。 */
    @Nullable
    private Task bath(SettlerEntity worker, ServerLevel level, BlockPos station, VatBlockEntity vat, Liquor liquor,
            @Nullable Predicate<ItemStack> reagent, @Nullable Predicate<ItemStack> second, int count) {
        if (liquor == Liquor.NONE) {
            BlockPos water = waterNearby(level, station);
            if (water != null) {
                return new Task(station, 20, () -> {
                    if (!com.trtr.water.Waters.scoop(level, water, com.trtr.life.WaterVessels.PORTION_MB).isEmpty()) vat.setMode(Liquor.WATER.name());
                });
            }
            if (worker.carried(WATER) > 0) {
                return new Task(station, 20, () -> Hands.click(worker, level, station, WATER));
            }
            return fetch(worker, level, WATER, 1);
        }
        if (liquor != Liquor.WATER || reagent == null) return null; // a bath of something else: wait for the player
        if (worker.carried(reagent) < count) return fetch(worker, level, reagent, count - worker.carried(reagent));
        if (second != null && worker.carried(second) == 0) return fetch(worker, level, second, 1);
        return new Task(station, 20, () -> Hands.click(worker, level, station, Direction.UP, reagent, second, false, 0.5, 0.5));
    }
}
