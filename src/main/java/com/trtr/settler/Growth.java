package com.trtr.settler;

import java.util.List;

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
 * <li><b>修补住所</b>：一张床头顶上漏了天，就取一块木板补上（床头上方第二格）；一天补一处。</li>
 * <li><b>小菜地</b>：每五口人一畦，开在床位 {@value #GARDEN_RANGE} 格内露天的泥土上：翻成耕地，
 * 种下仓库里的一粒种子。菜地里熟了的作物当天收进仓库，原地用收下的种子补种。菜地不耗谁的工，也就那么几畦——
 * 它不顶替农夫。</li>
 * <li><b>集市</b>（30+，有摊位）：每 10 人·日有一件日用品（衣物或陶器）被居民从仓库买走，它的本地价记回聚落账上——
 * 发出去的工钱就这样流回来。买得到，当天人人 +5；仓库里没有可买的，这 +5 就没有。</li>
 * </ul>
 */
public final class Growth {
    public static final int GARDEN_RANGE = 3;
    public static final int PEOPLE_PER_PLOT = 5;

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
            BlockPos roof = bed.above(2);
            if (!level.getBlockState(roof).canBeReplaced()) continue;
            List<ItemStack> plank = Store.take(level, settlement, stack -> stack.is(ItemTags.PLANKS) && stack.getItem() instanceof BlockItem, 1);
            if (plank.isEmpty()) return 0;
            level.setBlock(roof, ((BlockItem) plank.get(0).getItem()).getBlock().defaultBlockState(), 3);
            return 1;
        }
        return 0;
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
                        for (ItemStack drop : net.minecraft.world.level.block.Block.getDrops(above, level, pos.above(), null)) {
                            if (!resown && isSeed(drop) && ((BlockItem) drop.getItem()).getBlock() == crop) {
                                drop.shrink(1);
                                resown = true;
                            }
                            if (!drop.isEmpty()) {
                                ItemStack rest = Store.insert(level, settlement, drop);
                                if (!rest.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, pos.above(), rest);
                            }
                        }
                        level.setBlock(pos.above(), resown ? crop.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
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
            List<ItemStack> seed = Store.take(level, settlement, Growth::isSeed, 1);
            if (!seed.isEmpty()) {
                level.setBlock(free, Blocks.FARMLAND.defaultBlockState(), 3);
                level.setBlock(free.above(), ((BlockItem) seed.get(0).getItem()).getBlock().defaultBlockState(), 3);
                planted = 1;
            }
        }
        return new int[] {planted, reaped};
    }

    /**
     * 集市的一天：人口够、有摊位时，按人·日累计应买走的日用品件数，够一件就从仓库取一件衣物或陶器，把它的本地价记回账上。
     * 返回今天集市上是否买得到东西。
     */
    public static boolean market(ServerLevel level, Settlement settlement, Facilities.Survey survey, int residents) {
        if (settlement.population() < SettlerRules.MARKET_POPULATION || !survey.stall()) {
            return false;
        }
        double debt = settlement.marketDebt() + residents * SettlerRules.MARKET_GOODS_PER_PERSON_DAY;
        boolean supplied = settlement.marketSupplied();
        while (debt >= 1 - 1e-9) {
            ItemStack probe = Store.peek(level, settlement, stack -> stack.is(SettlerModule.CLOTHING) || stack.is(SettlerModule.POTTERY));
            if (probe.isEmpty()) {
                supplied = false;
                debt = Math.min(debt, 1);
                break;
            }
            double value = Prices.local(level, settlement, probe);
            Store.take(level, settlement, stack -> ItemStack.isSameItemSameComponents(stack, probe), 1);
            if (Double.isFinite(value)) settlement.addCredit(value);
            supplied = true;
            debt -= 1;
        }
        settlement.setMarket(debt, supplied);
        return supplied;
    }

    private Growth() {}
}
