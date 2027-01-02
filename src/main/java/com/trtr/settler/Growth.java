package com.trtr.settler;

import java.util.List;

import com.trtr.process.HouseholdRules;
import com.trtr.process.HouseholdRules.Need;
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
 * <li><b>用度</b>（{@link #household}）：衣服穿破了、罐子打了、灯油点完了、天冷了，才去仓库里取。
 * 集市开张以后（30+，有摊位）这些东西要花工钱买，发出去的铸币就这样一枚一枚回来。买得到，当天人人 +5，有四类以上可买再 +5。</li>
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

    /** 一天的用度算下来：集市上买得到东西没有、货色全不全、天冷的时候有没有柴、夜里有没有灯。 */
    public record Household(boolean market, boolean choice, boolean warm, boolean lit) {}

    /** 在家用掉的几项；口粮、盐按人发，药归医馆，工具谁用坏了谁去仓库换。 */
    private static final List<Need> AT_HOME = List.of(Need.WARMTH, Need.LIGHT, Need.CLOTHING, Need.POTTERY, Need.REPAIR);

    /**
     * 过一天日子：柴、灯烛、衣服、陶罐、补房子的料，按人用掉多少就从仓库里补多少（{@link HouseholdRules}），用掉才补，够用就不取。
     * 集市开张以后，这些东西是大家花工钱买的：钱从他们手里回到仓库；没钱、没货就短着。手里有富余才买点好吃的。
     */
    public static Household household(ServerLevel level, Settlement settlement, Facilities.Survey survey, int residents) {
        boolean open = settlement.population() >= SettlerRules.MARKET_POPULATION && survey.stall();
        settlement.setMarketOpen(open);
        int civ = Settlements.civLevel(level, settlement);
        double outdoorK = com.trtr.fluid.Atmosphere.meanK(level, settlement.center());
        boolean warm = true, lit = true;
        for (Need need : AT_HOME) {
            double today = residents * Uses.perPersonDay(need, outdoorK, civ);
            today *= 1 - served(level, settlement, survey, need, today, civ);
            double due = settlement.used(need) + today;
            // A fire has to burn tonight; a coat is replaced when it is worn through.
            while (need == Need.WARMTH ? due > 1e-9 : due > 0) {
                Ware ware = cheapest(level, settlement, need, civ);
                if (ware == null || need != Need.WARMTH && ware.worth() > due || !take(level, settlement, ware.stack(), open, civ)) {
                    if (need == Need.WARMTH) {
                        warm = false;
                        due = 0;
                    } else if (need == Need.LIGHT && ware == null) {
                        lit = false;
                    }
                    break;
                }
                due -= ware.worth();
            }
            settlement.setUsed(need, Math.min(due, Math.max(today, 30 * today)));
        }
        if (!open) return new Household(false, false, warm, lit);
        treats(level, settlement, residents, civ);
        int kinds = HouseholdRules.Need.values().length - missing(level, settlement).size();
        return new Household(kinds > 0, kinds >= HouseholdRules.GOOD_CHOICE, warm, lit);
    }

    /**
     * 这一项用度里，线和管子已经送到家的那几成，用不着再买：点着电灯的床位不点灯烛，暖气片散出来的热顶柴。
     * today 是没有它们时一天要用掉的价值。
     */
    private static double served(ServerLevel level, Settlement settlement, Facilities.Survey survey, Need need, double today, int civ) {
        return switch (need) {
            case LIGHT -> survey.electricLight();
            case WARMTH -> {
                double joules = 0;
                for (com.trtr.heat.RoomHeater heater : com.trtr.heat.RoomHeater.around(level, settlement.center(), settlement.radius())) joules += heater.collect();
                yield today <= 0 ? 0 : Math.min(1, HouseholdRules.firewoodSpared(joules) * Uses.perMegajoule(civ) / today);
            }
            default -> 0;
        };
    }

    /**
     * 居民洗手（life.Soapworks.Hygiene）：仓库里有好肥皂（不腻）且镇上有水时，全镇按当天水硬度折算的皂量洗手。
     * 硬水耗皂更多（Saponification.soapGrams）。返回今天洗上皂没有。
     */
    static boolean wash(ServerLevel level, Settlement settlement, int residents, boolean hasWater) {
        if (!hasWater || residents <= 0) return false;
        Store store = settlement.store(level);
        java.util.function.Predicate<ItemStack> goodSoap = stack -> stack.is(com.trtr.life.Soapworks.SOAP.get())
                && !com.trtr.process.Saponification.greasy(com.trtr.component.Compositions.of(stack));
        if (!store.has(goodSoap)) return false;
        double hardness = com.trtr.life.Soapworks.hardness(level, settlement.center());
        double cakes = com.trtr.process.Saponification.soapGrams(residents * com.trtr.life.Soapworks.Hygiene.WASH_LITRES, hardness)
                / com.trtr.life.Soapworks.SOAP_GRAMS;
        double due = settlement.soapDebt() + cakes;
        int whole = (int) Math.floor(due + 1e-9);
        if (whole > 0) {
            int taken = store.take(goodSoap, whole).stream().mapToInt(ItemStack::getCount).sum();
            due -= taken;
            if (taken < whole) {
                settlement.setSoapDebt(Math.min(due, 1));
                return false;
            }
        }
        settlement.setSoapDebt(due);
        return true;
    }

    private record Ware(ItemStack stack, double worth, double rate) {}

    /** 仓库里顶得上这一项的东西里最省钱的一件；没有返回 null。 */
    @org.jetbrains.annotations.Nullable
    private static Ware cheapest(ServerLevel level, Settlement settlement, Need need, int civ) {
        java.util.Map<net.minecraft.world.item.Item, Ware> seen = new java.util.HashMap<>();
        settlement.store(level).stacks().forEach(stack -> seen.computeIfAbsent(stack.getItem(), item -> {
            for (var use : Uses.of(stack, civ)) {
                if (use.need() == need) return new Ware(stack.copyWithCount(1), use.worth(), Prices.base(stack, civ) / use.worth());
            }
            return null;
        }));
        return seen.values().stream().filter(ware -> Double.isFinite(ware.rate())).min(java.util.Comparator.comparingDouble(Ware::rate)).orElse(null);
    }

    /** 从仓库里拿一件去用。集市开着就要付钱；付不起返回 false。 */
    private static boolean take(ServerLevel level, Settlement settlement, ItemStack sample, boolean paid, int civ) {
        double price = paid ? Prices.local(level, settlement, sample) : 0;
        if (price > 0 && Double.isFinite(price) && !Coins.spend(level, settlement, price, civ)) return false;
        return !settlement.store(level).take(stack -> ItemStack.isSameItemSameComponents(stack, sample), 1).isEmpty();
    }

    /** 手里攒着好几天工钱的，拿多出来的一小份买好吃的。余粮不多时仓库不卖。 */
    private static void treats(ServerLevel level, Settlement settlement, int residents, int civ) {
        double spare = Coins.savings(settlement, civ) - residents * HouseholdRules.SAVINGS_DAYS * SettlerRules.DAILY_WAGE;
        for (double budget = spare * HouseholdRules.TREAT_SHARE; budget > 0;) {
            ItemStack treat = onSale(level, settlement, Need.FOOD);
            double price = treat.isEmpty() ? Double.NaN : Prices.local(level, settlement, treat);
            if (!(price > 0) || price > budget || !take(level, settlement, treat, true, civ)) return;
            com.trtr.life.LatrineBlock.eaten(level, settlement.center(), treat, true);
            budget -= price;
        }
    }

    /** 集市上这一类能卖的一件（不取出）；没有返回空。好吃的要等余粮充足才卖；没人知道值多少的不卖。 */
    private static ItemStack onSale(ServerLevel level, Settlement settlement, Need need) {
        int civ = Settlements.civLevel(level, settlement);
        if (need == Need.FOOD) {
            return settlement.rationDays(level) < settlement.population() * HouseholdRules.FOOD_KEEP_DAYS ? ItemStack.EMPTY
                    : settlement.store(level).peek(stack -> stack.is(TREATS) && Double.isFinite(Prices.base(stack, civ)) && !com.trtr.life.Perishables.spoiled(stack, level)).copyWithCount(1);
        }
        Ware ware = cheapest(level, settlement, need, civ);
        return ware == null ? ItemStack.EMPTY : ware.stack();
    }

    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> TREATS = Uses.tag("settler/market/food");

    /** 居民想买、仓库里却没有的几类。 */
    public static List<Need> missing(ServerLevel level, Settlement settlement) {
        return java.util.Arrays.stream(Need.values()).filter(need -> onSale(level, settlement, need).isEmpty()).toList();
    }

    private Growth() {}
}
