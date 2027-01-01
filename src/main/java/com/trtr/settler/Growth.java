package com.trtr.settler;

import java.util.List;

import com.trtr.process.HouseholdRules;
import com.trtr.process.SettlerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 聚落成长里"居民自己会做的事"（docs/021 聚落成长"5+：居民自己修补住所、在住所旁开小菜地"；"30+：集市"）。
 * 每天结算时做一轮，不占任何人的工位，材料都从公共仓库出：
 *
 * <ul>
 * <li><b>修补住所</b>：一张床头顶上漏了天，就取一块木板，照着旁边屋顶的高度补上；一天补一处。</li>
 * <li><b>小菜地</b>：每五口人一畦，开在床位 {@value #GARDEN_RANGE} 格内露天的泥土上：翻成耕地，
 * 种下仓库里的一粒种子。菜地里熟了的作物当天收进仓库，原地用收下的种子补种。菜地不耗谁的工，也就那么几畦——
 * 它不顶替农夫。收成和地力照田里的规矩算（{@link com.trtr.life.SoilEvents#settleHarvest}）。</li>
 * <li><b>集市</b>（30+，有摊位）：每 10 人·日有一件日用品被居民从仓库买走，它的本地价记回聚落账上——
 * 发出去的工钱就这样流回来。买什么轮着来（{@link HouseholdRules#ROUND}）：好吃的、灯火、衣物、陶器、盐、药、工具；
 * 轮到的没货就买下一类。买得到，当天人人 +5，有四类以上可买再 +5。</li>
 * </ul>
 */
public final class Growth {
    public static final int GARDEN_RANGE = 3;
    public static final int PEOPLE_PER_PLOT = 5;
    private static final int HIGHEST_CEILING = 5;

    /** 一天的自助：返回修补了几处、新开了几畦、收了几畦（测试看）。 */
    public record Chores(int repaired, int planted, int reaped) {}

    public static Chores daily(ServerLevel level, Settlement settlement) {
        if (settlement.population() < SettlerRules.SELF_HELP_POPULATION) return new Chores(0, 0, 0);
        List<BlockPos> allBeds = bedHeads(level, settlement);
        int repaired = repair(level, settlement, allBeds);
        int[] garden = garden(level, settlement, allBeds);
        return new Chores(repaired, garden[0], garden[1]);
    }

    /** 范围内全部床头，不管有没有顶。 */
    private static List<BlockPos> bedHeads(ServerLevel level, Settlement settlement) {
        List<BlockPos> beds = new java.util.ArrayList<>();
        BlockPos center = settlement.center();
        int radius = settlement.radius();
        int height = Math.min(radius, 8);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock
                    && state.getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD) {
                beds.add(pos.immutable());
            }
        }
        return beds;
    }

    private static int repair(ServerLevel level, Settlement settlement, List<BlockPos> beds) {
        for (BlockPos bed : beds) {
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, bed.getX(), bed.getZ()) > bed.getY() + 1) continue;
            BlockPos roof = hole(level, bed);
            if (!level.getBlockState(roof).canBeReplaced()) continue;
            List<ItemStack> plank = settlement.store(level).take(stack -> stack.is(ItemTags.PLANKS) && stack.getItem() instanceof BlockItem, 1);
            if (plank.isEmpty()) return 0;
            level.setBlock(roof, ((BlockItem) plank.get(0).getItem()).getBlock().defaultBlockState(), 3);
            return 1;
        }
        return 0;
    }

    /** 床头上方屋顶破口的那一格：周围最封得严的一层；什么屋顶都没有就在床头上方第二格搭一块。 */
    private static BlockPos hole(ServerLevel level, BlockPos bed) {
        BlockPos best = bed.above(2);
        int most = 0;
        for (int up = 2; up <= HIGHEST_CEILING; up++) {
            BlockPos cell = bed.above(up);
            int solid = 0;
            for (BlockPos near : BlockPos.betweenClosed(cell.offset(-1, 0, -1), cell.offset(1, 0, 1))) {
                if (level.getBlockState(near).blocksMotion()) solid++;
            }
            if (solid > most) {
                most = solid;
                best = cell;
            }
        }
        return best;
    }

    private static boolean isSeed(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof CropBlock;
    }

    /** 菜地：先收熟的，再开新的。返回 {新种, 收获}。 */
    private static int[] garden(ServerLevel level, Settlement settlement, List<BlockPos> beds) {
        int plots = 0;
        int reaped = 0;
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        BlockPos free = null;
        for (BlockPos bed : beds) {
            for (BlockPos pos : BlockPos.betweenClosed(bed.offset(-GARDEN_RANGE, -1, -GARDEN_RANGE), bed.offset(GARDEN_RANGE, 0, GARDEN_RANGE))) {
                if (!level.isLoaded(pos) || !seen.add(pos.immutable())) continue;
                BlockState soil = level.getBlockState(pos);
                BlockState above = level.getBlockState(pos.above());
                if (soil.getBlock() instanceof FarmBlock && above.getBlock() instanceof CropBlock crop) {
                    plots++;
                    if (crop.isMaxAge(above)) {
                        // Reap into the store and sow one of the seeds straight back.
                        boolean resown = false;
                        ItemStack kept = ItemStack.EMPTY;
                        for (ItemStack drop : com.trtr.life.SoilEvents.settleHarvest(level, pos.above(), above,
                                net.minecraft.world.level.block.Block.getDrops(above, level, pos.above(), null))) {
                            if (!resown && isSeed(drop) && ((BlockItem) drop.getItem()).getBlock() == crop) {
                                kept = drop.split(1);
                                resown = true;
                            }
                            if (!drop.isEmpty()) {
                                ItemStack rest = settlement.store(level).insert(drop);
                                if (!rest.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, pos.above(), rest);
                            }
                        }
                        level.setBlock(pos.above(), resown ? crop.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
                        com.trtr.life.SoilEvents.sown(level, pos.above(), kept);
                        reaped++;
                    }
                } else if (free == null && (soil.is(BlockTags.DIRT) || soil.getBlock() instanceof FarmBlock) && above.isAir()
                        && level.canSeeSky(pos.above())) {
                    free = pos.immutable();
                }
            }
        }
        int planted = 0;
        if (free != null && plots < Math.max(1, settlement.population() / PEOPLE_PER_PLOT)) {
            List<ItemStack> seed = settlement.store(level).take(Growth::isSeed, 1);
            if (!seed.isEmpty()) {
                level.setBlock(free, Blocks.FARMLAND.defaultBlockState(), 3);
                level.setBlock(free.above(), ((BlockItem) seed.get(0).getItem()).getBlock().defaultBlockState(), 3);
                com.trtr.life.SoilEvents.sown(level, free.above(), seed.get(0));
                planted = 1;
            }
        }
        return new int[] {planted, reaped};
    }

    /**
     * 集市的一天：人口够、有摊位时，按人·日累计应买走的日用品件数，够一件就从仓库取一件，把它的本地价记回账上。
     * 返回今天集市上是否买得到东西。
     */
    public static boolean market(ServerLevel level, Settlement settlement, Facilities.Survey survey, int residents) {
        if (settlement.population() < SettlerRules.MARKET_POPULATION || !survey.stall()) {
            return false;
        }
        double debt = settlement.marketDebt() + residents * SettlerRules.MARKET_GOODS_PER_PERSON_DAY;
        boolean supplied = settlement.marketSupplied();
        while (debt >= 1 - 1e-9) {
            int turn = HouseholdRules.next(settlement.marketTurn(), want -> !onSale(level, settlement, want).isEmpty());
            ItemStack probe = turn < 0 ? ItemStack.EMPTY : onSale(level, settlement, HouseholdRules.ROUND.get(turn));
            if (probe.isEmpty()) {
                supplied = false;
                debt = Math.min(debt, 1);
                break;
            }
            double value = Prices.local(level, settlement, probe);
            settlement.store(level).take(stack -> ItemStack.isSameItemSameComponents(stack, probe), 1);
            if (Double.isFinite(value)) settlement.addCredit(value);
            settlement.setMarketTurn(turn + 1);
            supplied = true;
            debt -= 1;
        }
        settlement.setMarket(debt, supplied);
        return supplied;
    }

    /** 每一类日用品的物品标签，别的模块往里加自己的东西。 */
    private static net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag(HouseholdRules.Want want) {
        return switch (want) {
            case CLOTHING -> SettlerModule.CLOTHING;
            case POTTERY -> SettlerModule.POTTERY;
            case SALT -> SettlerModule.SALT;
            default -> net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    com.trtr.TRTR.MODID, "settler/market/" + want.key()));
        };
    }

    /**
     * 集市上这一类能卖的一件（不取出）；没有返回空。工人要用的留着：工具、药、盐各留几件，余粮不多时食物不卖；
     * 没人知道值多少的也不卖。
     */
    static ItemStack onSale(ServerLevel level, Settlement settlement, HouseholdRules.Want want) {
        if (want == HouseholdRules.Want.FOOD
                && settlement.rationDays(level) < settlement.population() * HouseholdRules.FOOD_KEEP_DAYS) {
            return ItemStack.EMPTY;
        }
        var tag = tag(want);
        int civ = Settlements.civLevel(level, settlement);
        Store store = settlement.store(level);
        ItemStack found = store.peek(stack -> stack.is(tag) && Double.isFinite(Prices.base(stack, civ)) && !com.trtr.life.Perishables.spoiled(stack, level));
        return found.isEmpty() || want.reserve() > 0 && store.count(stack -> stack.is(tag)) <= want.reserve()
                ? ItemStack.EMPTY : found.copyWithCount(1);
    }

    /** 居民想买、集市上却没有的几类。 */
    public static List<HouseholdRules.Want> missing(ServerLevel level, Settlement settlement) {
        return java.util.Arrays.stream(HouseholdRules.Want.values()).filter(want -> onSale(level, settlement, want).isEmpty()).toList();
    }

    private Growth() {}
}
